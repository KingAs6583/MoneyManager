package com.fidluc.moneymanager.data.repository

import com.fidluc.moneymanager.core.utils.FinancialMathUtils
import com.fidluc.moneymanager.core.utils.toStandardizedName
import com.fidluc.moneymanager.data.database.TransactionRunner
import com.fidluc.moneymanager.data.database.dao.AccountDao
import com.fidluc.moneymanager.data.database.dao.DebtLoanDao
import com.fidluc.moneymanager.data.database.dao.LedgerDao
import com.fidluc.moneymanager.data.database.entity.JournalEntryEntity
import com.fidluc.moneymanager.data.database.entity.LedgerEntryEntity
import com.fidluc.moneymanager.data.database.entity.LedgerPostingTags
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.DebtStatus
import com.fidluc.moneymanager.data.database.model.DebtType
import com.fidluc.moneymanager.data.database.model.EntryType
import com.fidluc.moneymanager.data.database.model.SourceType
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import kotlin.math.abs

/**
 * Delegate encapsulating personal IOU netting, additional lending/borrowing principal,
 * and bad debt write-off / recovery ledger postings for [DebtLoanRepository].
 */
internal class PersonalDebtLedgerDelegate(
    private val debtLoanDao: DebtLoanDao,
    private val accountDao: AccountDao,
    private val ledgerDao: LedgerDao,
    private val ioDispatcher: CoroutineDispatcher,
    private val transactionRunner: TransactionRunner? = null
) {

    private suspend fun <T> runInTransaction(block: suspend () -> T): T =
        transactionRunner?.run(block) ?: block()

    suspend fun writeOffBadDebt(
        debtId: Long,
        amount: Double,
        notes: String = ""
    ): Long = withContext(ioDispatcher) {
        runInTransaction {
            require(amount.isFinite() && amount > 0.0) { "Write-off amount must be greater than zero" }
            val debt = debtLoanDao.getDebtLoanById(debtId)
                ?: throw IllegalArgumentException("Debt record not found: $debtId")
            require(debt.debtType == DebtType.LENT_TO_OTHER) {
                "Only lent receivables can be written off as bad debt"
            }

            val roundedAmount = FinancialMathUtils.roundFiat(amount)
            val badDebtExpenseId = SystemCategoryProvisioner.ensureSystemCategory(
                accountDao = accountDao,
                parentName = SystemCategoryProvisioner.PARENT_FINANCE_DEBT_EXPENSE,
                childName = "Bad Debt / Write-Off",
                type = AccountType.EXPENSE,
                subType = AccountSubType.EXPENSE_CATEGORY
            )

            val now = System.currentTimeMillis()
            val cleanNotes =
                notes.trim().ifBlank { "Written off as bad debt (${debt.counterpartyName})" }
            val journal = JournalEntryEntity(
                timestamp = now,
                description = "Bad Debt Write-Off: ${debt.counterpartyName}",
                sourceType = SourceType.MANUAL
            )
            val legs = listOf(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = badDebtExpenseId,
                    amount = roundedAmount,
                    entryType = EntryType.DEBIT,
                    notes = cleanNotes,
                    postingTag = LedgerPostingTags.BAD_DEBT_WRITE_OFF
                ),
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = debt.accountId,
                    amount = roundedAmount,
                    entryType = EntryType.CREDIT,
                    notes = cleanNotes
                )
            )

            val journalId = ledgerDao.insertBalancedTransaction(journal, legs)
            val liveBalance = FinancialMathUtils.roundFiat(
                debtLoanDao.getOutstandingBalance(debt.accountId)
            )
            if (abs(liveBalance) <= 0.005) {
                debtLoanDao.updateDebtStatus(debtId, DebtStatus.SETTLED)
            }
            journalId
        }
    }

    suspend fun recoverBadDebt(
        debtId: Long,
        amount: Double,
        depositAccountId: Long,
        notes: String = ""
    ): Long = withContext(ioDispatcher) {
        runInTransaction {
            require(amount.isFinite() && amount > 0.0) { "Recovery amount must be greater than zero" }
            val debt = debtLoanDao.getDebtLoanById(debtId)
                ?: throw IllegalArgumentException("Debt record not found: $debtId")
            require(debt.debtType == DebtType.LENT_TO_OTHER) {
                "Only lent receivables can record bad debt recovery."
            }

            val roundedAmount = FinancialMathUtils.roundFiat(amount)
            require(roundedAmount > 0.0) { "Recovery amount must be at least 0.01" }
            val unrecoveredWriteOff = FinancialMathUtils.roundFiat(
                debtLoanDao.getUnrecoveredBadDebtWriteOffSync(debt.accountId).coerceAtLeast(0.0)
            )
            require(unrecoveredWriteOff > 0.005) {
                "No prior bad debt write-off exists for this contact."
            }
            require(roundedAmount <= unrecoveredWriteOff + 0.005) {
                "Recovery amount (${FinancialMathUtils.formatCurrency(roundedAmount)}) exceeds unrecovered write-off (${
                    FinancialMathUtils.formatCurrency(
                        unrecoveredWriteOff
                    )
                })."
            }
            val recoveryIncomeId = SystemCategoryProvisioner.ensureSystemCategory(
                accountDao = accountDao,
                parentName = SystemCategoryProvisioner.PARENT_FINANCE_DEBT_INCOME,
                childName = "Bad Debt Recovery",
                type = AccountType.INCOME,
                subType = AccountSubType.INCOME_CATEGORY
            )

            val now = System.currentTimeMillis()
            val cleanNotes =
                notes.trim().ifBlank { "Bad debt recovered from ${debt.counterpartyName}" }
            val journal = JournalEntryEntity(
                timestamp = now,
                description = "Bad Debt Recovery: ${debt.counterpartyName}",
                sourceType = SourceType.MANUAL
            )
            val legs = listOf(
                // 1. Reinstate counterparty receivable against Bad Debt Recovery income
                // so the recovery appears in the person's P2P history and statement.
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = debt.accountId,
                    amount = roundedAmount,
                    entryType = EntryType.DEBIT,
                    notes = cleanNotes,
                    postingTag = LedgerPostingTags.BAD_DEBT_RECOVERY_REINSTATEMENT
                ),
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = recoveryIncomeId,
                    amount = roundedAmount,
                    entryType = EntryType.CREDIT,
                    notes = cleanNotes,
                    postingTag = LedgerPostingTags.BAD_DEBT_RECOVERY
                ),
                // 2. Receive cash/bank deposit and immediately settle the reinstated receivable.
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = depositAccountId,
                    amount = roundedAmount,
                    entryType = EntryType.DEBIT,
                    notes = cleanNotes
                ),
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = debt.accountId,
                    amount = roundedAmount,
                    entryType = EntryType.CREDIT,
                    notes = cleanNotes,
                    postingTag = LedgerPostingTags.BAD_DEBT_RECOVERY_REINSTATEMENT
                )
            )

            ledgerDao.insertBalancedTransaction(journal, legs)
        }
    }

    suspend fun recordAdditionalPersonalPrincipal(
        debtId: Long,
        amount: Double,
        bankAccountId: Long,
        notes: String = "",
        timestamp: Long = System.currentTimeMillis(),
        dueDate: Long? = null,
        linkedParentJournalId: Long? = null
    ): Long = withContext(ioDispatcher) {
        runInTransaction {
            require(amount.isFinite() && amount > 0.0) { "Amount must be finite and positive: $amount" }
            val roundedAmount = FinancialMathUtils.roundFiat(amount)
            require(roundedAmount > 0.0) { "Amount must be positive: $roundedAmount" }
            val debt = debtLoanDao.getDebtLoanById(debtId)
                ?: throw IllegalArgumentException("Debt record not found: $debtId")

            val isLent = debt.debtType == DebtType.LENT_TO_OTHER
            val cleanNotes = notes.trim().ifBlank {
                if (isLent) "Additional lending to ${debt.counterpartyName}" else "Additional borrowing from ${debt.counterpartyName}"
            }
            val journal = JournalEntryEntity(
                timestamp = timestamp,
                description = if (isLent) "Lent to ${debt.counterpartyName}" else "Borrowed from ${debt.counterpartyName}",
                sourceType = SourceType.MANUAL,
                linkedParentJournalId = linkedParentJournalId
            )
            val legs = if (isLent) {
                listOf(
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = debt.accountId,
                        amount = roundedAmount,
                        entryType = EntryType.DEBIT,
                        notes = cleanNotes
                    ),
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = bankAccountId,
                        amount = roundedAmount,
                        entryType = EntryType.CREDIT,
                        notes = cleanNotes
                    )
                )
            } else {
                listOf(
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = bankAccountId,
                        amount = roundedAmount,
                        entryType = EntryType.DEBIT,
                        notes = cleanNotes
                    ),
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = debt.accountId,
                        amount = roundedAmount,
                        entryType = EntryType.CREDIT,
                        notes = cleanNotes
                    )
                )
            }
            val journalId = ledgerDao.insertBalancedTransaction(journal, legs)
            debtLoanDao.updateDebtLoan(
                debt.copy(
                    principalAmount = FinancialMathUtils.roundFiat(debt.principalAmount + roundedAmount),
                    dueDate = dueDate ?: debt.dueDate,
                    status = DebtStatus.ACTIVE,
                    updatedAt = System.currentTimeMillis()
                )
            )
            journalId
        }
    }

    suspend fun recordPersonalIouWithNetting(
        counterpartyName: String,
        action: DebtLoanRepository.PersonalIouAction,
        amount: Double,
        bankAccountId: Long,
        notes: String = "",
        timestamp: Long = System.currentTimeMillis(),
        dueDate: Long? = null,
        linkedParentJournalId: Long? = null,
        onRecordRepayment: suspend (
            debtId: Long,
            accountId: Long,
            debtType: DebtType,
            repaymentAmount: Double,
            bankAccountId: Long,
            notes: String,
            timestamp: Long
        ) -> Long,
        onCreateNewPersonalDebt: suspend (
            debtType: DebtType,
            counterpartyName: String,
            amount: Double,
            bankAccountId: Long,
            startDate: Long,
            dueDate: Long?,
            notes: String
        ) -> Long
    ): Long = withContext(ioDispatcher) {
        runInTransaction {
            require(amount.isFinite() && amount > 0.0) { "Amount must be finite and positive: $amount" }
            val roundedAmount = FinancialMathUtils.roundFiat(amount)
            require(roundedAmount > 0.0) { "Amount must be positive: $amount" }
            val normalizedName = counterpartyName.toStandardizedName()
            require(normalizedName.isNotBlank()) { "Person name is required." }

            val allPersonal = debtLoanDao.getAllDebts().filter {
                it.debtType != DebtType.FORMAL_LOAN &&
                        it.counterpartyName.trim().equals(normalizedName, ignoreCase = true)
            }
            val lentRecord = allPersonal.firstOrNull { it.debtType == DebtType.LENT_TO_OTHER }
            val borrowedRecord =
                allPersonal.firstOrNull { it.debtType == DebtType.BORROWED_FROM_OTHER }

            when (action) {
                DebtLoanRepository.PersonalIouAction.RECEIVE -> {
                    val target = lentRecord
                        ?: throw IllegalArgumentException("No Receivable (Lent) record found for $normalizedName")
                    onRecordRepayment(
                        target.id, target.accountId, DebtType.LENT_TO_OTHER,
                        roundedAmount, bankAccountId, notes, timestamp
                    )
                }

                DebtLoanRepository.PersonalIouAction.PAY_BACK -> {
                    val target = borrowedRecord
                        ?: throw IllegalArgumentException("No Payable (Borrowed) record found for $normalizedName")
                    onRecordRepayment(
                        target.id, target.accountId, DebtType.BORROWED_FROM_OTHER,
                        roundedAmount, bankAccountId, notes, timestamp
                    )
                }

                DebtLoanRepository.PersonalIouAction.LEND -> {
                    var remaining = roundedAmount
                    var lastJournalId = 0L
                    var offsetOccurred = false

                    if (borrowedRecord != null && borrowedRecord.status == DebtStatus.ACTIVE) {
                        val payableBalance = FinancialMathUtils.roundFiat(
                            debtLoanDao.getOutstandingBalance(borrowedRecord.accountId)
                        )
                        if (payableBalance > 0.005) {
                            val offset =
                                FinancialMathUtils.roundFiat(minOf(remaining, payableBalance))
                            offsetOccurred = true
                            lastJournalId = onRecordRepayment(
                                borrowedRecord.id,
                                borrowedRecord.accountId,
                                DebtType.BORROWED_FROM_OTHER,
                                offset,
                                bankAccountId,
                                notes.ifBlank { "Offset against Payable ($normalizedName)" },
                                timestamp
                            )
                            remaining = FinancialMathUtils.roundFiat(remaining - offset)
                        }
                    }

                    if (remaining > 0.005) {
                        val excessNotes = if (offsetOccurred) {
                            val base = notes.trim()
                            if (base.isNotEmpty()) "$base (Netted with offset against Payable)"
                            else "Netted with offset against Payable ($normalizedName)"
                        } else {
                            notes
                        }
                        lastJournalId = if (lentRecord != null) {
                            recordAdditionalPersonalPrincipal(
                                lentRecord.id,
                                remaining,
                                bankAccountId,
                                excessNotes,
                                timestamp,
                                dueDate,
                                linkedParentJournalId = linkedParentJournalId
                            )
                        } else {
                            onCreateNewPersonalDebt(
                                DebtType.LENT_TO_OTHER, normalizedName, remaining,
                                bankAccountId, timestamp, dueDate, excessNotes
                            )
                        }
                    }
                    lastJournalId
                }

                DebtLoanRepository.PersonalIouAction.BORROW -> {
                    var remaining = roundedAmount
                    var lastJournalId = 0L
                    var offsetOccurred = false

                    if (lentRecord != null && lentRecord.status == DebtStatus.ACTIVE) {
                        val receivableBalance = FinancialMathUtils.roundFiat(
                            debtLoanDao.getOutstandingBalance(lentRecord.accountId)
                        )
                        if (receivableBalance > 0.005) {
                            val offset =
                                FinancialMathUtils.roundFiat(minOf(remaining, receivableBalance))
                            offsetOccurred = true
                            lastJournalId = onRecordRepayment(
                                lentRecord.id,
                                lentRecord.accountId,
                                DebtType.LENT_TO_OTHER,
                                offset,
                                bankAccountId,
                                notes.ifBlank { "Offset against Receivable ($normalizedName)" },
                                timestamp
                            )
                            remaining = FinancialMathUtils.roundFiat(remaining - offset)
                        }
                    }

                    if (remaining > 0.005) {
                        val excessNotes = if (offsetOccurred) {
                            val base = notes.trim()
                            if (base.isNotEmpty()) "$base (Netted with offset against Receivable)"
                            else "Netted with offset against Receivable ($normalizedName)"
                        } else {
                            notes
                        }
                        lastJournalId = if (borrowedRecord != null) {
                            recordAdditionalPersonalPrincipal(
                                borrowedRecord.id,
                                remaining,
                                bankAccountId,
                                excessNotes,
                                timestamp,
                                dueDate,
                                linkedParentJournalId = linkedParentJournalId
                            )
                        } else {
                            onCreateNewPersonalDebt(
                                DebtType.BORROWED_FROM_OTHER, normalizedName, remaining,
                                bankAccountId, timestamp, dueDate, excessNotes
                            )
                        }
                    }
                    lastJournalId
                }
            }
        }
    }
}
