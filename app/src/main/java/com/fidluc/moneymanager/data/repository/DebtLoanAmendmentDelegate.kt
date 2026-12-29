package com.fidluc.moneymanager.data.repository

import android.database.sqlite.SQLiteConstraintException
import com.fidluc.moneymanager.core.utils.FinancialMathUtils
import com.fidluc.moneymanager.core.utils.toStandardizedName
import com.fidluc.moneymanager.data.database.TransactionRunner
import com.fidluc.moneymanager.data.database.dao.AccountDao
import com.fidluc.moneymanager.data.database.dao.DebtLoanDao
import com.fidluc.moneymanager.data.database.dao.LedgerDao
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.DebtLoanEntity
import com.fidluc.moneymanager.data.database.entity.JournalEntryEntity
import com.fidluc.moneymanager.data.database.entity.LedgerEntryEntity
import com.fidluc.moneymanager.data.database.entity.LedgerPostingTags
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.DebtStatus
import com.fidluc.moneymanager.data.database.model.DebtType
import com.fidluc.moneymanager.data.database.model.EntryType
import com.fidluc.moneymanager.data.database.model.InterestCalculationType
import com.fidluc.moneymanager.data.database.model.JournalWithLegs
import com.fidluc.moneymanager.data.database.model.SourceType
import com.fidluc.moneymanager.data.repository.DebtLoanRepository.PersonalIouAction
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import kotlin.math.abs

/**
 * Internal delegate handling personal IOU edits, debt/loan metadata updates,
 * and loan top-up disbursals extracted from [DebtLoanRepository].
 */
internal class DebtLoanAmendmentDelegate(
    private val debtLoanDao: DebtLoanDao,
    private val accountDao: AccountDao,
    private val ledgerDao: LedgerDao,
    private val ioDispatcher: CoroutineDispatcher,
    private val transactionRunner: TransactionRunner
) {

    suspend fun updatePersonalIouTransaction(
        journalId: Long,
        counterpartyName: String,
        action: PersonalIouAction,
        amount: Double,
        bankAccountId: Long,
        notes: String = "",
        timestamp: Long = System.currentTimeMillis(),
        dueDate: Long? = null
    ): Long = withContext(ioDispatcher) {
        transactionRunner.run {
            require(amount.isFinite() && amount > 0.0) { "Amount must be finite and positive: $amount" }
            val roundedAmount = FinancialMathUtils.roundFiat(amount)
            require(roundedAmount > 0.0) { "Amount must be positive: $amount" }
            val normalizedName = counterpartyName.toStandardizedName()
            require(normalizedName.isNotBlank()) { "Person name is required." }

            val existing = ledgerDao.getJournalWithLegsById(journalId)
                ?: throw IllegalArgumentException("Transaction not found: $journalId")
            require(!existing.journal.isVoided && existing.journal.reversalOfId == null) {
                "Voided or reversal transactions cannot be edited."
            }

            val targetDebtType = when (action) {
                PersonalIouAction.LEND, PersonalIouAction.RECEIVE -> DebtType.LENT_TO_OTHER
                PersonalIouAction.BORROW, PersonalIouAction.PAY_BACK -> DebtType.BORROWED_FROM_OTHER
            }

            val allPersonal = debtLoanDao.getAllDebts().filter {
                it.debtType != DebtType.FORMAL_LOAN &&
                        it.counterpartyName.trim().equals(normalizedName, ignoreCase = true)
            }
            var insertedNewTargetDebt = false
            val targetDebt = allPersonal.firstOrNull { it.debtType == targetDebtType }
                ?: run {
                    val isLent = targetDebtType == DebtType.LENT_TO_OTHER
                    val accountName =
                        if (isLent) "Lent: $normalizedName" else "Owe: $normalizedName"
                    val accountType = if (isLent) AccountType.ASSET else AccountType.LIABILITY
                    val existingAccount = accountDao.getAllAccounts().firstOrNull {
                        it.type == accountType && it.name.equals(accountName, ignoreCase = true)
                    }
                    val targetAccId = if (existingAccount != null) {
                        if (!existingAccount.isActive) {
                            throw IllegalArgumentException(
                                "An archived account named '$accountName' already exists. Restore it from Settings -> Archived Items first."
                            )
                        }
                        existingAccount.id
                    } else {
                        accountDao.insertAccount(
                            AccountEntity(
                                name = accountName,
                                type = accountType,
                                subType = if (isLent) AccountSubType.RECEIVABLE else AccountSubType.PAYABLE
                            )
                        )
                    }
                    debtLoanDao.getDebtLoanByAccountId(targetAccId) ?: run {
                        insertedNewTargetDebt = true
                        val newDebtId = debtLoanDao.insertDebtLoan(
                            DebtLoanEntity(
                                accountId = targetAccId,
                                counterpartyName = normalizedName,
                                debtType = targetDebtType,
                                principalAmount = if (action == PersonalIouAction.LEND || action == PersonalIouAction.BORROW) {
                                    roundedAmount
                                } else {
                                    0.0
                                },
                                startDate = timestamp,
                                dueDate = dueDate,
                                notes = notes.trim()
                            )
                        )
                        debtLoanDao.getDebtLoanById(newDebtId)!!
                    }
                }

            val resolvedTargetAccount = accountDao.getAccountById(targetDebt.accountId)
            if (resolvedTargetAccount != null && !resolvedTargetAccount.isActive) {
                throw IllegalArgumentException(
                    "An archived account named '${resolvedTargetAccount.name}' already exists. Restore it from Settings -> Archived Items first."
                )
            }

            val priorDebtLeg = existing.legs.firstOrNull {
                debtLoanDao.getDebtLoanByAccountId(it.accountId) != null
            }
            val priorDebt = priorDebtLeg?.let { debtLoanDao.getDebtLoanByAccountId(it.accountId) }
            val priorWasPrincipalIncrease = priorDebt != null && (
                    (priorDebt.debtType == DebtType.LENT_TO_OTHER && priorDebtLeg.entryType == EntryType.DEBIT) ||
                            (priorDebt.debtType == DebtType.BORROWED_FROM_OTHER && priorDebtLeg.entryType == EntryType.CREDIT)
                    )
            val newIsPrincipalIncrease =
                action == PersonalIouAction.LEND || action == PersonalIouAction.BORROW
            val now = System.currentTimeMillis()
            if (priorDebt != null && priorWasPrincipalIncrease && priorDebt.id != targetDebt.id) {
                debtLoanDao.updateDebtLoan(
                    priorDebt.copy(
                        principalAmount = FinancialMathUtils.roundFiat(
                            (priorDebt.principalAmount - priorDebtLeg.amount).coerceAtLeast(0.0)
                        ),
                        updatedAt = now
                    )
                )
            }
            if (!insertedNewTargetDebt) {
                val removeOld =
                    if (priorDebt != null && priorDebt.id == targetDebt.id && priorWasPrincipalIncrease) {
                        priorDebtLeg.amount
                    } else {
                        0.0
                    }
                val addNew = if (newIsPrincipalIncrease) roundedAmount else 0.0
                val delta = FinancialMathUtils.roundFiat(addNew - removeOld)
                if (abs(delta) > 0.0001 || (newIsPrincipalIncrease && dueDate != targetDebt.dueDate)) {
                    debtLoanDao.updateDebtLoan(
                        targetDebt.copy(
                            principalAmount = FinancialMathUtils.roundFiat(
                                (targetDebt.principalAmount + delta).coerceAtLeast(0.0)
                            ),
                            dueDate = if (newIsPrincipalIncrease) dueDate else targetDebt.dueDate,
                            updatedAt = now
                        )
                    )
                }
            }

            val description = when (action) {
                PersonalIouAction.LEND -> "Lent to $normalizedName"
                PersonalIouAction.RECEIVE -> "Received from $normalizedName"
                PersonalIouAction.BORROW -> "Borrowed from $normalizedName"
                PersonalIouAction.PAY_BACK -> "Paid back to $normalizedName"
            }
            val cleanNotes = notes.trim().ifBlank { description }

            val (debitAccountId, creditAccountId) = when (action) {
                PersonalIouAction.LEND -> targetDebt.accountId to bankAccountId
                PersonalIouAction.RECEIVE -> bankAccountId to targetDebt.accountId
                PersonalIouAction.BORROW -> bankAccountId to targetDebt.accountId
                PersonalIouAction.PAY_BACK -> targetDebt.accountId to bankAccountId
            }

            val legs = listOf(
                LedgerEntryEntity(
                    journalId = journalId,
                    accountId = debitAccountId,
                    amount = roundedAmount,
                    entryType = EntryType.DEBIT,
                    notes = cleanNotes
                ),
                LedgerEntryEntity(
                    journalId = journalId,
                    accountId = creditAccountId,
                    amount = roundedAmount,
                    entryType = EntryType.CREDIT,
                    notes = cleanNotes
                )
            )

            ledgerDao.updateBalancedTransaction(
                journalId = journalId,
                journal = existing.journal.copy(
                    timestamp = timestamp,
                    description = description
                ),
                legs = legs
            )

            // Sync status for target debt and any previously-linked debt account
            val affectedAccountIds =
                (existing.legs.map { it.accountId } + targetDebt.accountId).distinct()
            for (accId in affectedAccountIds) {
                val debt = debtLoanDao.getDebtLoanByAccountId(accId) ?: continue
                if (debt.status == DebtStatus.DEFAULTED) continue
                val bal = FinancialMathUtils.roundFiat(debtLoanDao.getOutstandingBalance(accId))
                debtLoanDao.updateDebtStatus(
                    debt.id,
                    if (abs(bal) <= 0.005) DebtStatus.SETTLED else DebtStatus.ACTIVE
                )
            }
            journalId
        }
    }

    suspend fun updateDebtLoanDetails(
        debtId: Long,
        counterpartyName: String,
        dueDate: Long?,
        interestRate: Double,
        notes: String,
        tenureMonths: Int? = null,
        paymentDueDay: Int? = null,
        emiAmount: Double? = null,
        assetId: Long? = null,
        interestType: InterestCalculationType? = null,
        clearAssetLink: Boolean = false,
        clearTenureMonths: Boolean = false,
        clearPaymentDueDay: Boolean = false,
        clearEmiAmount: Boolean = false
    ) = withContext(ioDispatcher) {
        transactionRunner.run {
            val existing = debtLoanDao.getDebtLoanById(debtId) ?: return@run
            val nameTrimmed = counterpartyName.toStandardizedName()
            require(nameTrimmed.isNotEmpty()) { "Counterparty name must not be blank" }
            require(interestRate.isFinite() && interestRate >= 0.0) {
                "Interest rate must be a finite non-negative number"
            }
            val now = System.currentTimeMillis()

            val updatedDebt = existing.copy(
                counterpartyName = nameTrimmed,
                dueDate = dueDate,
                interestRate = interestRate,
                interestType = interestType ?: existing.interestType,
                notes = notes.trim(),
                tenureMonths = if (clearTenureMonths) null else (tenureMonths
                    ?: existing.tenureMonths),
                paymentDueDay = if (clearPaymentDueDay) null else (paymentDueDay
                    ?: existing.paymentDueDay),
                emiAmount = if (clearEmiAmount) null else (emiAmount ?: existing.emiAmount),
                assetId = if (clearAssetLink) null else (assetId ?: existing.assetId),
                updatedAt = now
            )
            debtLoanDao.updateDebtLoan(updatedDebt)

            val account = accountDao.getAccountById(existing.accountId)
            if (account != null) {
                val lenderChanged =
                    !existing.counterpartyName.equals(nameTrimmed, ignoreCase = true)
                val targetName = if (!lenderChanged && existing.debtType == DebtType.FORMAL_LOAN) {
                    account.name
                } else {
                    val prefix = when (existing.debtType) {
                        DebtType.LENT_TO_OTHER -> "Lent: "
                        DebtType.FORMAL_LOAN -> "Loan: "
                        DebtType.CREDIT_CARD -> "Card: "
                        DebtType.BORROWED_FROM_OTHER -> "Owe: "
                    }
                    val baseName = "$prefix$nameTrimmed"
                    if (existing.debtType == DebtType.FORMAL_LOAN) {
                        val occupied = accountDao.getAllAccounts()
                            .filter { it.type == account.type && it.id != account.id }
                            .mapTo(mutableSetOf()) { it.name.lowercase() }
                        var candidate = baseName
                        var suffix = 2
                        while (candidate.lowercase() in occupied) {
                            candidate = "$baseName ($suffix)"
                            suffix++
                        }
                        candidate
                    } else {
                        baseName
                    }
                }
                try {
                    accountDao.updateAccount(
                        account.copy(
                            name = targetName,
                            notes = notes.trim(),
                            updatedAt = now
                        )
                    )
                } catch (e: SQLiteConstraintException) {
                    throw IllegalArgumentException("An account with this name already exists.", e)
                }
            }
        }
    }

    suspend fun recordLoanTopUp(
        debtId: Long,
        amount: Double,
        bankAccountId: Long,
        notes: String = "",
        timestamp: Long = System.currentTimeMillis()
    ): Long = withContext(ioDispatcher) {
        transactionRunner.run {
            require(amount.isFinite() && amount > 0.0) { "Top-up amount must be finite and positive: $amount" }
            val roundedAmount = FinancialMathUtils.roundFiat(amount)
            require(roundedAmount > 0.0) { "Top-up amount must be positive: $roundedAmount" }
            val debt = debtLoanDao.getDebtLoanById(debtId)
                ?: throw IllegalArgumentException("Loan not found: $debtId")
            require(debt.debtType != DebtType.LENT_TO_OTHER) {
                "Loan top-ups are not supported for money lent to others."
            }

            val cleanNotes =
                notes.trim().ifBlank { "Loan Top-Up / Disbursal: ${debt.counterpartyName}" }
            val journal = JournalEntryEntity(
                timestamp = timestamp,
                description = "Loan Top-Up: ${debt.counterpartyName}",
                sourceType = SourceType.MANUAL
            )
            val legs = listOf(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = bankAccountId,
                    amount = roundedAmount,
                    entryType = EntryType.DEBIT,
                    notes = cleanNotes,
                    postingTag = LedgerPostingTags.LOAN_TOP_UP
                ),
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = debt.accountId,
                    amount = roundedAmount,
                    entryType = EntryType.CREDIT,
                    notes = cleanNotes,
                    postingTag = LedgerPostingTags.LOAN_TOP_UP
                )
            )
            val journalId = ledgerDao.insertBalancedTransaction(journal, legs)
            debtLoanDao.updateDebtLoan(
                debt.copy(
                    principalAmount = FinancialMathUtils.roundFiat(debt.principalAmount + roundedAmount),
                    status = DebtStatus.ACTIVE,
                    updatedAt = System.currentTimeMillis()
                )
            )
            journalId
        }
    }

    suspend fun updateLoanTopUp(
        journalId: Long,
        debtId: Long,
        amount: Double,
        bankAccountId: Long,
        notes: String = "",
        timestamp: Long = System.currentTimeMillis()
    ): Long = withContext(ioDispatcher) {
        transactionRunner.run {
            require(amount.isFinite() && amount > 0.0) { "Top-up amount must be finite and positive: $amount" }
            val roundedAmount = FinancialMathUtils.roundFiat(amount)
            require(roundedAmount > 0.0) { "Top-up amount must be positive: $roundedAmount" }
            val debt = debtLoanDao.getDebtLoanById(debtId)
                ?: throw IllegalArgumentException("Loan not found: $debtId")
            require(debt.debtType != DebtType.LENT_TO_OTHER) {
                "Loan top-ups are not supported for money lent to others."
            }
            val existingWithLegs = ledgerDao.getJournalWithLegsById(journalId)
                ?: throw IllegalArgumentException("Transaction not found: $journalId")
            require(!existingWithLegs.journal.isVoided && existingWithLegs.journal.reversalOfId == null) {
                "Voided or reversal transactions cannot be edited."
            }

            require(isFormalLoanTopUpJournal(existingWithLegs, debt.accountId)) {
                "Selected transaction is not a top-up for this loan account."
            }
            val oldTopUpAmount = existingWithLegs.legs
                .filter { it.accountId == debt.accountId && it.entryType == EntryType.CREDIT }
                .sumOf { it.amount }
            val originalAccountIds = existingWithLegs.legs.map { it.accountId }.toSet()

            val cleanNotes =
                notes.trim().ifBlank { "Loan Top-Up / Disbursal: ${debt.counterpartyName}" }
            val updatedJournal = existingWithLegs.journal.copy(
                timestamp = timestamp,
                description = "Loan Top-Up: ${debt.counterpartyName}",
                updatedAt = System.currentTimeMillis()
            )
            val legs = listOf(
                LedgerEntryEntity(
                    journalId = journalId,
                    accountId = bankAccountId,
                    amount = roundedAmount,
                    entryType = EntryType.DEBIT,
                    notes = cleanNotes,
                    postingTag = LedgerPostingTags.LOAN_TOP_UP
                ),
                LedgerEntryEntity(
                    journalId = journalId,
                    accountId = debt.accountId,
                    amount = roundedAmount,
                    entryType = EntryType.CREDIT,
                    notes = cleanNotes,
                    postingTag = LedgerPostingTags.LOAN_TOP_UP
                )
            )
            ledgerDao.updateBalancedTransaction(journalId, updatedJournal, legs)

            val delta = FinancialMathUtils.roundFiat(roundedAmount - oldTopUpAmount)
            val updatedPrincipal = FinancialMathUtils.roundFiat(
                (debt.principalAmount + delta).coerceAtLeast(0.0)
            )
            debtLoanDao.updateDebtLoan(
                debt.copy(
                    principalAmount = updatedPrincipal,
                    updatedAt = System.currentTimeMillis()
                )
            )

            val affectedAccountIds = (originalAccountIds + debt.accountId).distinct()
            for (accId in affectedAccountIds) {
                val affectedDebt = debtLoanDao.getDebtLoanByAccountId(accId) ?: continue
                if (affectedDebt.status == DebtStatus.DEFAULTED) continue
                val liveBalance = FinancialMathUtils.roundFiat(
                    debtLoanDao.getOutstandingBalance(accId)
                )
                val targetStatus = if (abs(liveBalance) <= 0.005) {
                    DebtStatus.SETTLED
                } else {
                    DebtStatus.ACTIVE
                }
                if (affectedDebt.status != targetStatus) {
                    debtLoanDao.updateDebtStatus(affectedDebt.id, targetStatus)
                }
            }
            journalId
        }
    }
}

/**
 * Classifies whether a formal-loan journal is a Top-Up disbursal.
 * Prefers explicit [LedgerPostingTags.LOAN_TOP_UP]; for legacy untagged rows,
 * requires a strict 2-leg `Bank/Cash DEBIT -> Loan CREDIT` with a `"Loan Top-Up"` description
 * so multi-leg journals crediting the loan account are never overwritten by the Top-Up editor.
 */
internal fun isFormalLoanTopUpJournal(
    journalWithLegs: JournalWithLegs,
    loanAccountId: Long
): Boolean {
    val legs = journalWithLegs.legs
    if (legs.any { it.postingTag == LedgerPostingTags.LOAN_TOP_UP }) return true
    val isTwoLegCreditOnLoan = legs.size == 2 &&
            legs.any { it.accountId == loanAccountId && it.entryType == EntryType.CREDIT && it.postingTag == null } &&
            legs.any { it.accountId != loanAccountId && it.entryType == EntryType.DEBIT && it.postingTag == null }
    return isTwoLegCreditOnLoan &&
            journalWithLegs.journal.description.startsWith("Loan Top-Up", ignoreCase = true)
}
