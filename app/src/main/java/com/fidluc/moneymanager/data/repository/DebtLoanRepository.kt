package com.fidluc.moneymanager.data.repository

import com.fidluc.moneymanager.core.utils.toStandardizedName
import com.fidluc.moneymanager.data.database.dao.AccountDao
import com.fidluc.moneymanager.data.database.dao.DebtLoanDao
import com.fidluc.moneymanager.data.database.dao.LedgerDao
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.DebtLoanEntity
import com.fidluc.moneymanager.data.database.entity.JournalEntryEntity
import com.fidluc.moneymanager.data.database.entity.LedgerEntryEntity
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.DebtLoanSummaryTuple
import com.fidluc.moneymanager.data.database.model.DebtStatus
import com.fidluc.moneymanager.data.database.model.DebtType
import com.fidluc.moneymanager.data.database.model.EntryType
import com.fidluc.moneymanager.data.database.model.JournalWithLegs
import com.fidluc.moneymanager.data.database.model.SourceType
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

/**
 * Repository for friend loans, IOUs, personal credit, and EMI debt obligations.
 * Manages dedicated counterparty accounts per friend per the grill-me architectural decision,
 * ensuring seamless double-entry ledger settlement without distorting income/expense metrics.
 */
class DebtLoanRepository(
    private val debtLoanDao: DebtLoanDao,
    private val accountDao: AccountDao,
    private val ledgerDao: LedgerDao,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {

    fun observeAllDebts(): Flow<List<DebtLoanEntity>> =
        debtLoanDao.observeAllDebts()

    fun observeActiveDebts(): Flow<List<DebtLoanEntity>> =
        debtLoanDao.observeDebtsByStatus(DebtStatus.ACTIVE)

    fun observeDebtsByType(type: DebtType): Flow<List<DebtLoanEntity>> =
        debtLoanDao.observeDebtsByType(type, DebtStatus.ACTIVE)

    fun observeDebtLoanSummaries(): Flow<List<DebtLoanSummaryTuple>> =
        debtLoanDao.observeDebtLoanSummaries()

    fun observeOutstandingBalance(accountId: Long): Flow<Double> =
        debtLoanDao.observeOutstandingBalance(accountId)

    fun observeRepaymentHistory(accountId: Long): Flow<List<JournalWithLegs>> =
        ledgerDao.observeTransactionsForAccount(accountId)

    /**
     * Create a friend loan with an automatically provisioned dedicated counterparty account
     * (e.g. "Receivable: Rahul" or "Payable: Bob") and atomic double-entry ledger funding.
     */
    suspend fun createLoanWithLedgerEntry(
        counterpartyName: String,
        debtType: DebtType,
        amount: Double,
        bankAccountId: Long,
        startDate: Long = System.currentTimeMillis(),
        dueDate: Long? = null,
        interestRate: Double = 0.0,
        notes: String = "",
        existingAccountId: Long? = null
    ): Long = withContext(ioDispatcher) {
        require(amount > 0.0) { "Loan amount must be positive: $amount" }
        val nameTrimmed = counterpartyName.toStandardizedName()
        require(nameTrimmed.isNotEmpty()) { "Counterparty name must not be blank" }

        val accountType = when (debtType) {
            DebtType.LENT_TO_OTHER -> AccountType.ASSET
            DebtType.BORROWED_FROM_OTHER, DebtType.FORMAL_LOAN, DebtType.CREDIT_CARD -> AccountType.LIABILITY
        }
        val accountSubType = when (debtType) {
            DebtType.LENT_TO_OTHER -> AccountSubType.RECEIVABLE
            DebtType.BORROWED_FROM_OTHER -> AccountSubType.PAYABLE
            DebtType.FORMAL_LOAN -> AccountSubType.LOAN
            DebtType.CREDIT_CARD -> AccountSubType.CREDIT_CARD
        }
        val prefix = when (debtType) {
            DebtType.LENT_TO_OTHER -> "Receivable: "
            DebtType.BORROWED_FROM_OTHER -> "Payable: "
            DebtType.FORMAL_LOAN -> "Loan: "
            DebtType.CREDIT_CARD -> "Card: "
        }

        val accountName = "$prefix$nameTrimmed"

        // Reuse existing account or provision a new one
        val counterpartyAccountId = if (existingAccountId != null && existingAccountId > 0L) {
            existingAccountId
        } else {
            val existingAccount = accountDao.getAccountByName(accountName)
            existingAccount?.id ?: accountDao.insertAccount(
                AccountEntity(
                    name = accountName,
                    type = accountType,
                    subType = accountSubType
                )
            )
        }

        // Reuse existing debt loan record or insert new one
        val existingDebt = debtLoanDao.getDebtLoanByAccountId(counterpartyAccountId)
        val debtId = if (existingDebt != null) {
            val updated = existingDebt.copy(
                principalAmount = existingDebt.principalAmount + amount,
                status = DebtStatus.ACTIVE,
                dueDate = dueDate ?: existingDebt.dueDate,
                interestRate = if (interestRate > 0.0) interestRate else existingDebt.interestRate,
                notes = if (notes.isNotBlank()) notes.trim() else existingDebt.notes
            )
            debtLoanDao.updateDebtLoan(updated)
            existingDebt.id
        } else {
            debtLoanDao.insertDebtLoan(
                DebtLoanEntity(
                    accountId = counterpartyAccountId,
                    counterpartyName = nameTrimmed,
                    debtType = debtType,
                    principalAmount = amount,
                    interestRate = interestRate,
                    startDate = startDate,
                    dueDate = dueDate,
                    status = DebtStatus.ACTIVE,
                    notes = notes.trim()
                )
            )
        }

        // Post balanced initial funding transaction:
        // LENT_TO_OTHER: Debit Counterparty (Receivable Asset increases), Credit Bank (Bank Asset decreases)
        // BORROWED_FROM_OTHER / FORMAL_LOAN: Debit Bank (Bank Asset increases), Credit Counterparty (Liability increases)
        val description = when (debtType) {
            DebtType.LENT_TO_OTHER -> "Lent to $nameTrimmed"
            DebtType.FORMAL_LOAN -> "Loan disbursed from $nameTrimmed"
            else -> "Borrowed from $nameTrimmed"
        }

        val journal = JournalEntryEntity(
            timestamp = startDate,
            description = description,
            sourceType = SourceType.MANUAL
        )

        val legs = if (debtType == DebtType.LENT_TO_OTHER) {
            listOf(
                LedgerEntryEntity(journalId = 0, accountId = counterpartyAccountId, amount = amount, entryType = EntryType.DEBIT, notes = notes),
                LedgerEntryEntity(journalId = 0, accountId = bankAccountId, amount = amount, entryType = EntryType.CREDIT, notes = notes)
            )
        } else {
            listOf(
                LedgerEntryEntity(journalId = 0, accountId = bankAccountId, amount = amount, entryType = EntryType.DEBIT, notes = notes),
                LedgerEntryEntity(journalId = 0, accountId = counterpartyAccountId, amount = amount, entryType = EntryType.CREDIT, notes = notes)
            )
        }

        ledgerDao.insertBalancedTransaction(journal, legs)
        debtId
    }

    /**
     * Record a partial or full loan repayment with double-entry precision.
     * Transitions status to SETTLED if remaining balance reaches zero.
     */
    suspend fun recordRepayment(
        debtId: Long,
        accountId: Long,
        debtType: DebtType,
        repaymentAmount: Double,
        bankAccountId: Long,
        notes: String = "",
        timestamp: Long = System.currentTimeMillis()
    ): Long = withContext(ioDispatcher) {
        require(repaymentAmount > 0.0) { "Repayment amount must be positive: $repaymentAmount" }

        val debt = debtLoanDao.getDebtLoanById(debtId) ?: return@withContext 0L
        val description = if (debtType == DebtType.LENT_TO_OTHER) {
            "Repayment from ${debt.counterpartyName}"
        } else {
            "Repayment to ${debt.counterpartyName}"
        }

        val journal = JournalEntryEntity(
            timestamp = timestamp,
            description = description,
            sourceType = SourceType.MANUAL
        )

        // LENT repayment: Debit Bank (Receiving Cash), Credit Counterparty (Decreasing Receivable)
        // BORROWED repayment: Debit Counterparty (Decreasing Payable), Credit Bank (Paying Cash)
        val legs = if (debtType == DebtType.LENT_TO_OTHER) {
            listOf(
                LedgerEntryEntity(journalId = 0, accountId = bankAccountId, amount = repaymentAmount, entryType = EntryType.DEBIT, notes = notes),
                LedgerEntryEntity(journalId = 0, accountId = accountId, amount = repaymentAmount, entryType = EntryType.CREDIT, notes = notes)
            )
        } else {
            listOf(
                LedgerEntryEntity(journalId = 0, accountId = accountId, amount = repaymentAmount, entryType = EntryType.DEBIT, notes = notes),
                LedgerEntryEntity(journalId = 0, accountId = bankAccountId, amount = repaymentAmount, entryType = EntryType.CREDIT, notes = notes)
            )
        }

        val journalId = ledgerDao.insertBalancedTransaction(journal, legs)

        // Check current outstanding balance after repayment
        val currentBalance = debtLoanDao.getOutstandingBalance(accountId)
        if (currentBalance <= 0.001) {
            debtLoanDao.updateDebtStatus(debtId, DebtStatus.SETTLED)
        }

        journalId
    }

    suspend fun updateDebtStatus(debtId: Long, status: DebtStatus) = withContext(ioDispatcher) {
        debtLoanDao.updateDebtStatus(debtId, status)
    }

    suspend fun getDebtLoanById(id: Long): DebtLoanEntity? = withContext(ioDispatcher) {
        debtLoanDao.getDebtLoanById(id)
    }

    suspend fun getDebtLoanByAccountId(accountId: Long): DebtLoanEntity? =
        withContext(ioDispatcher) {
            debtLoanDao.getDebtLoanByAccountId(accountId)
        }

    suspend fun updateDebtLoanDetails(
        debtId: Long,
        counterpartyName: String,
        dueDate: Long?,
        interestRate: Double,
        notes: String
    ) = withContext(ioDispatcher) {
        val existing = debtLoanDao.getDebtLoanById(debtId) ?: return@withContext
        val nameTrimmed = counterpartyName.toStandardizedName()
        require(nameTrimmed.isNotEmpty()) { "Counterparty name must not be blank" }

        val updatedDebt = existing.copy(
            counterpartyName = nameTrimmed,
            dueDate = dueDate,
            interestRate = interestRate,
            notes = notes.trim()
        )
        debtLoanDao.updateDebtLoan(updatedDebt)

        val account = accountDao.getAccountById(existing.accountId)
        if (account != null) {
            val prefix =
                if (existing.debtType == DebtType.LENT_TO_OTHER) "Receivable: " else "Payable: "
            accountDao.updateAccount(
                account.copy(
                    name = "$prefix$nameTrimmed",
                    notes = notes.trim()
                )
            )
        }
    }
}
