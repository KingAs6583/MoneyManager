package com.fidluc.moneymanager.data.repository

import com.fidluc.moneymanager.core.utils.FinancialMathUtils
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
     * Create a friend loan or formal bank loan with an automatically provisioned dedicated account
     * (e.g. "Receivable: Rahul", "Payable: Bob", or "Loan: HDFC") and atomic double-entry ledger funding.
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
        existingAccountId: Long? = null,
        tenureMonths: Int? = null,
        emiAmount: Double? = null,
        paymentDueDay: Int? = null,
        assetId: Long? = null,
        isOpeningBalance: Boolean = false,
        openingRemainingAmount: Double? = null
    ): Long = withContext(ioDispatcher) {
        val roundedAmount = FinancialMathUtils.roundFiat(amount)
        require(roundedAmount > 0.0) { "Loan amount must be positive: $amount" }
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
                tenureMonths = tenureMonths ?: existingDebt.tenureMonths,
                paymentDueDay = paymentDueDay ?: existingDebt.paymentDueDay,
                emiAmount = emiAmount ?: existingDebt.emiAmount,
                assetId = assetId ?: existingDebt.assetId,
                notes = if (notes.isNotBlank()) notes.trim() else existingDebt.notes
            )
            debtLoanDao.updateDebtLoan(updated)
            existingDebt.id
        } else {
            debtLoanDao.insertDebtLoan(
                DebtLoanEntity(
                    accountId = counterpartyAccountId,
                    assetId = assetId,
                    counterpartyName = nameTrimmed,
                    debtType = debtType,
                    principalAmount = roundedAmount,
                    interestRate = interestRate,
                    tenureMonths = tenureMonths,
                    paymentDueDay = paymentDueDay,
                    startDate = startDate,
                    dueDate = dueDate,
                    emiAmount = emiAmount,
                    status = DebtStatus.ACTIVE,
                    notes = notes.trim()
                )
            )
        }

        // Post balanced initial funding transaction:
        if (isOpeningBalance) {
            val openingLedgerAmount = if (openingRemainingAmount != null) {
                val roundedRemaining = FinancialMathUtils.roundFiat(openingRemainingAmount)
                require(roundedRemaining > 0.0 && roundedRemaining <= roundedAmount) {
                    "Remaining balance must be positive and not exceed original amount"
                }
                roundedRemaining
            } else {
                roundedAmount
            }
            // Opening balance equity funding without touching bank accounts
            val allAccounts = accountDao.getAllAccounts()
            val equityAccount = allAccounts.firstOrNull {
                it.type == AccountType.EQUITY && it.name.contains(
                    "Opening Balances Equity",
                    ignoreCase = true
                )
            } ?: allAccounts.firstOrNull { it.type == AccountType.EQUITY }
            val equityAccountId = equityAccount?.id ?: accountDao.insertAccount(
                AccountEntity(
                    name = "Opening Balances Equity",
                    type = AccountType.EQUITY,
                    subType = AccountSubType.CAPITAL
                )
            )

            val journal = JournalEntryEntity(
                timestamp = startDate,
                description = "Opening Balance: $accountName",
                sourceType = SourceType.MANUAL
            )

            val legs = if (debtType == DebtType.LENT_TO_OTHER) {
                listOf(
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = counterpartyAccountId,
                        amount = openingLedgerAmount,
                        entryType = EntryType.DEBIT,
                        notes = "Opening balance receivable"
                    ),
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = equityAccountId,
                        amount = openingLedgerAmount,
                        entryType = EntryType.CREDIT,
                        notes = "Opening balance equity credit"
                    )
                )
            } else {
                listOf(
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = equityAccountId,
                        amount = openingLedgerAmount,
                        entryType = EntryType.DEBIT,
                        notes = "Opening balance equity debit"
                    ),
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = counterpartyAccountId,
                        amount = openingLedgerAmount,
                        entryType = EntryType.CREDIT,
                        notes = "Opening balance liability"
                    )
                )
            }
            ledgerDao.insertBalancedTransaction(journal, legs)
        } else {
            // Standard bank cash funding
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
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = counterpartyAccountId,
                        amount = roundedAmount,
                        entryType = EntryType.DEBIT,
                        notes = notes
                    ),
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = bankAccountId,
                        amount = roundedAmount,
                        entryType = EntryType.CREDIT,
                        notes = notes
                    )
                )
            } else {
                listOf(
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = bankAccountId,
                        amount = roundedAmount,
                        entryType = EntryType.DEBIT,
                        notes = notes
                    ),
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = counterpartyAccountId,
                        amount = roundedAmount,
                        entryType = EntryType.CREDIT,
                        notes = notes
                    )
                )
            }
            ledgerDao.insertBalancedTransaction(journal, legs)
        }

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
        val roundedRepayment = FinancialMathUtils.roundFiat(repaymentAmount)
        require(roundedRepayment > 0.0) { "Repayment amount must be positive: $repaymentAmount" }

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
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = bankAccountId,
                    amount = roundedRepayment,
                    entryType = EntryType.DEBIT,
                    notes = notes
                ),
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = accountId,
                    amount = roundedRepayment,
                    entryType = EntryType.CREDIT,
                    notes = notes
                )
            )
        } else {
            listOf(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = accountId,
                    amount = roundedRepayment,
                    entryType = EntryType.DEBIT,
                    notes = notes
                ),
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = bankAccountId,
                    amount = roundedRepayment,
                    entryType = EntryType.CREDIT,
                    notes = notes
                )
            )
        }

        val journalId = ledgerDao.insertBalancedTransaction(journal, legs)

        // Check current outstanding balance after repayment
        val currentBalance = debtLoanDao.getOutstandingBalance(accountId)
        if (currentBalance <= 0.001) {
            debtLoanDao.updateDebtStatus(debtId, DebtStatus.SETTLED)
        } else {
            debtLoanDao.updateDebtStatus(debtId, DebtStatus.ACTIVE)
        }

        journalId
    }

    /**
     * Record an institutional loan EMI repayment with split double-entry legs:
     * - Debit: Loan Liability Account (Principal reduction)
     * - Debit: Interest Expense Account (P&L finance cost)
     * - Credit: Bank Account (Total liquid cash outflow)
     */
    suspend fun recordLoanEmiRepayment(
        debtId: Long,
        loanAccountId: Long,
        principalAmount: Double,
        interestAmount: Double,
        interestExpenseAccountId: Long?,
        bankAccountId: Long,
        notes: String = "",
        timestamp: Long = System.currentTimeMillis()
    ): Long = withContext(ioDispatcher) {
        val roundedPrincipal = FinancialMathUtils.roundFiat(principalAmount)
        val roundedInterest = FinancialMathUtils.roundFiat(interestAmount)
        val totalPayment = FinancialMathUtils.roundFiat(roundedPrincipal + roundedInterest)
        require(totalPayment > 0.0) { "Total payment must be positive: $totalPayment" }

        val debt = debtLoanDao.getDebtLoanById(debtId) ?: return@withContext 0L
        val description = "EMI Payment to ${debt.counterpartyName}"

        val journal = JournalEntryEntity(
            timestamp = timestamp,
            description = description,
            sourceType = SourceType.MANUAL
        )

        val legs = mutableListOf<LedgerEntryEntity>()

        // 1. Principal leg (reduces liability)
        if (roundedPrincipal > 0.0) {
            legs.add(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = loanAccountId,
                    amount = roundedPrincipal,
                    entryType = EntryType.DEBIT,
                    notes = if (notes.isNotBlank()) "$notes (Principal)" else "EMI Principal"
                )
            )
        }

        // 2. Interest Expense leg (P&L expense)
        if (roundedInterest > 0.0 && interestExpenseAccountId != null && interestExpenseAccountId > 0L) {
            legs.add(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = interestExpenseAccountId,
                    amount = roundedInterest,
                    entryType = EntryType.DEBIT,
                    notes = if (notes.isNotBlank()) "$notes (Interest)" else "Loan Interest Expense"
                )
            )
        } else if (roundedInterest > 0.0) {
            // Auto-provision or find an "Interest Expense" category rather than reducing loan principal
            val allAccounts = accountDao.getAllAccounts()
            val autoExpenseCategory = allAccounts.firstOrNull {
                it.type == AccountType.EXPENSE && (it.name.contains(
                    "Interest",
                    ignoreCase = true
                ) || it.name.contains("Finance", ignoreCase = true))
            } ?: allAccounts.firstOrNull { it.type == AccountType.EXPENSE }
            val resolvedExpenseId = autoExpenseCategory?.id ?: accountDao.insertAccount(
                AccountEntity(
                    name = "Interest Expense",
                    type = AccountType.EXPENSE,
                    subType = AccountSubType.EXPENSE_CATEGORY
                )
            )
            legs.add(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = resolvedExpenseId,
                    amount = roundedInterest,
                    entryType = EntryType.DEBIT,
                    notes = if (notes.isNotBlank()) "$notes (Interest)" else "Loan Interest Expense"
                )
            )
        }

        // 3. Bank cash outflow leg
        legs.add(
            LedgerEntryEntity(
                journalId = 0,
                accountId = bankAccountId,
                amount = totalPayment,
                entryType = EntryType.CREDIT,
                notes = notes
            )
        )

        val journalId = ledgerDao.insertBalancedTransaction(journal, legs)

        // Sync outstanding balance and status
        val currentBalance = debtLoanDao.getOutstandingBalance(loanAccountId)
        if (currentBalance <= 0.001) {
            debtLoanDao.updateDebtStatus(debtId, DebtStatus.SETTLED)
        } else {
            debtLoanDao.updateDebtStatus(debtId, DebtStatus.ACTIVE)
        }

        journalId
    }

    suspend fun syncDebtStatus(debtId: Long): DebtStatus = withContext(ioDispatcher) {
        val debt = debtLoanDao.getDebtLoanById(debtId) ?: return@withContext DebtStatus.SETTLED
        val currentBalance = debtLoanDao.getOutstandingBalance(debt.accountId)
        val newStatus = if (currentBalance <= 0.001) DebtStatus.SETTLED else DebtStatus.ACTIVE
        if (debt.status != newStatus) {
            debtLoanDao.updateDebtStatus(debtId, newStatus)
        }
        newStatus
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
        notes: String,
        tenureMonths: Int? = null,
        paymentDueDay: Int? = null,
        emiAmount: Double? = null,
        assetId: Long? = null
    ) = withContext(ioDispatcher) {
        val existing = debtLoanDao.getDebtLoanById(debtId) ?: return@withContext
        val nameTrimmed = counterpartyName.toStandardizedName()
        require(nameTrimmed.isNotEmpty()) { "Counterparty name must not be blank" }

        val updatedDebt = existing.copy(
            counterpartyName = nameTrimmed,
            dueDate = dueDate,
            interestRate = interestRate,
            notes = notes.trim(),
            tenureMonths = tenureMonths ?: existing.tenureMonths,
            paymentDueDay = paymentDueDay ?: existing.paymentDueDay,
            emiAmount = emiAmount ?: existing.emiAmount,
            assetId = assetId ?: existing.assetId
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
            accountDao.updateAccount(
                account.copy(
                    name = "$prefix$nameTrimmed",
                    notes = notes.trim()
                )
            )
        }
    }
}
