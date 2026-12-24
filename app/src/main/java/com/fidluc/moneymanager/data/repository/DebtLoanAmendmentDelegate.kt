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
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.DebtStatus
import com.fidluc.moneymanager.data.database.model.DebtType
import com.fidluc.moneymanager.data.database.model.EntryType
import com.fidluc.moneymanager.data.database.model.InterestCalculationType
import com.fidluc.moneymanager.data.database.model.SourceType
import com.fidluc.moneymanager.data.repository.DebtLoanRepository.PersonalIouAction
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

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
        timestamp: Long = System.currentTimeMillis()
    ): Long = withContext(ioDispatcher) {
        transactionRunner.run {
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
            val targetDebt = allPersonal.firstOrNull { it.debtType == targetDebtType }
                ?: run {
                    val isLent = targetDebtType == DebtType.LENT_TO_OTHER
                    val newAccId = accountDao.insertAccount(
                        AccountEntity(
                            name = if (isLent) "Receivable: $normalizedName" else "Payable: $normalizedName",
                            type = if (isLent) AccountType.ASSET else AccountType.LIABILITY,
                            subType = if (isLent) AccountSubType.RECEIVABLE else AccountSubType.PAYABLE
                        )
                    )
                    val newDebtId = debtLoanDao.insertDebtLoan(
                        DebtLoanEntity(
                            accountId = newAccId,
                            counterpartyName = normalizedName,
                            debtType = targetDebtType,
                            principalAmount = roundedAmount,
                            startDate = timestamp,
                            notes = notes.trim()
                        )
                    )
                    debtLoanDao.getDebtLoanById(newDebtId)!!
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
                val bal = debtLoanDao.getOutstandingBalance(accId)
                debtLoanDao.updateDebtStatus(
                    debt.id,
                    if (bal <= 0.001) DebtStatus.SETTLED else DebtStatus.ACTIVE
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
        clearAssetLink: Boolean = false
    ) = withContext(ioDispatcher) {
        transactionRunner.run {
            val existing = debtLoanDao.getDebtLoanById(debtId) ?: return@run
            val nameTrimmed = counterpartyName.toStandardizedName()
            require(nameTrimmed.isNotEmpty()) { "Counterparty name must not be blank" }
            val now = System.currentTimeMillis()

            val updatedDebt = existing.copy(
                counterpartyName = nameTrimmed,
                dueDate = dueDate,
                interestRate = interestRate,
                interestType = interestType ?: existing.interestType,
                notes = notes.trim(),
                tenureMonths = tenureMonths ?: existing.tenureMonths,
                paymentDueDay = paymentDueDay ?: existing.paymentDueDay,
                emiAmount = emiAmount ?: existing.emiAmount,
                assetId = if (clearAssetLink) null else (assetId ?: existing.assetId),
                updatedAt = now
            )
            debtLoanDao.updateDebtLoan(updatedDebt)

            val account = accountDao.getAccountById(existing.accountId)
            if (account != null) {
                val prefix = when (existing.debtType) {
                    DebtType.LENT_TO_OTHER -> "Receivable: "
                    DebtType.FORMAL_LOAN -> "Loan: "
                    DebtType.CREDIT_CARD -> "Card: "
                    DebtType.BORROWED_FROM_OTHER -> "Payable: "
                }
                try {
                    accountDao.updateAccount(
                        account.copy(
                            name = "$prefix$nameTrimmed",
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
}
