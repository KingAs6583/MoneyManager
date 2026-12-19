package com.fidluc.moneymanager.data.repository

import androidx.room.withTransaction
import com.fidluc.moneymanager.core.utils.FinancialMathUtils
import com.fidluc.moneymanager.core.utils.toStandardizedName
import com.fidluc.moneymanager.data.database.MoneyManagerDatabase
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
import com.fidluc.moneymanager.data.database.model.DebtLoanSummaryTuple
import com.fidluc.moneymanager.data.database.model.DebtStatus
import com.fidluc.moneymanager.data.database.model.DebtType
import com.fidluc.moneymanager.data.database.model.EntryType
import com.fidluc.moneymanager.data.database.model.InterestCalculationType
import com.fidluc.moneymanager.data.database.model.JournalWithLegs
import com.fidluc.moneymanager.data.database.model.SourceType
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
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
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val database: MoneyManagerDatabase? = null
) {

    suspend fun runInTransaction(block: suspend () -> Unit) = withContext(ioDispatcher) {
        if (database != null) {
            database.withTransaction { block() }
        } else {
            block()
        }
    }

    private suspend fun <T> runInTransactionWithResult(block: suspend () -> T): T {
        return if (database != null) {
            database.withTransaction { block() }
        } else {
            block()
        }
    }

    private val transactionRunner = object : TransactionRunner {
        override suspend fun <T> run(block: suspend () -> T): T =
            runInTransactionWithResult(block)
    }

    private val personalDelegate = PersonalDebtLedgerDelegate(
        debtLoanDao = debtLoanDao,
        accountDao = accountDao,
        ledgerDao = ledgerDao,
        ioDispatcher = ioDispatcher,
        transactionRunner = transactionRunner
    )

    fun observeActiveDebts(): Flow<List<DebtLoanEntity>> =
        debtLoanDao.observeDebtsByStatus(DebtStatus.ACTIVE).distinctUntilChanged()

    fun observeDebtsByType(type: DebtType): Flow<List<DebtLoanEntity>> =
        debtLoanDao.observeDebtsByType(type, DebtStatus.ACTIVE).distinctUntilChanged()

    fun observeDebtLoanSummaries(): Flow<List<DebtLoanSummaryTuple>> =
        debtLoanDao.observeDebtLoanSummaries().distinctUntilChanged()

    fun observeOutstandingBalance(accountId: Long): Flow<Double> =
        debtLoanDao.observeOutstandingBalance(accountId).distinctUntilChanged()

    fun observeRepaymentHistory(accountId: Long): Flow<List<JournalWithLegs>> =
        ledgerDao.observeTransactionsForAccount(accountId).distinctUntilChanged()

    /**
     * Create a friend loan or formal bank loan with an automatically provisioned dedicated account
     * (e.g. "Receivable: Alex", "Payable: Sam", or "Loan: City Bank") and atomic double-entry ledger funding.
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
        openingRemainingAmount: Double? = null,
        interestType: InterestCalculationType = InterestCalculationType.REDUCING
    ): Long = withContext(ioDispatcher) {
        runInTransactionWithResult {
            val roundedAmount = FinancialMathUtils.roundFiat(amount)
            require(roundedAmount >= 0.0) { "Loan amount cannot be negative: $amount" }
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
                    principalAmount = FinancialMathUtils.roundFiat(existingDebt.principalAmount + roundedAmount),
                    status = DebtStatus.ACTIVE,
                    dueDate = dueDate ?: existingDebt.dueDate,
                    interestRate = if (interestRate > 0.0) interestRate else existingDebt.interestRate,
                    tenureMonths = tenureMonths ?: existingDebt.tenureMonths,
                    paymentDueDay = paymentDueDay ?: existingDebt.paymentDueDay,
                    emiAmount = emiAmount ?: existingDebt.emiAmount,
                    assetId = assetId ?: existingDebt.assetId,
                    notes = if (notes.isNotBlank()) notes.trim() else existingDebt.notes,
                    updatedAt = System.currentTimeMillis()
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
                        interestType = interestType,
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

            // Post balanced initial funding transaction only when opening/principal > 0.0:
            if (roundedAmount > 0.0) {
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
            }

            debtId
        }
    }

    suspend fun extendDueDate(debtId: Long, newDueDate: Long) = withContext(ioDispatcher) {
        val existing = debtLoanDao.getDebtLoanById(debtId) ?: return@withContext
        debtLoanDao.updateDebtLoan(
            existing.copy(
                dueDate = newDueDate,
                updatedAt = System.currentTimeMillis()
            )
        )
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
        runInTransactionWithResult {
            val roundedRepayment = FinancialMathUtils.roundFiat(repaymentAmount)
            require(roundedRepayment > 0.0) { "Repayment amount must be positive: $repaymentAmount" }

            val debt = debtLoanDao.getDebtLoanById(debtId) ?: return@runInTransactionWithResult 0L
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
        timestamp: Long = System.currentTimeMillis(),
        foreclosureCharges: Double = 0.0,
        foreclosureExpenseAccountId: Long? = null
    ): Long = withContext(ioDispatcher) {
        runInTransactionWithResult {
            val roundedPrincipal = FinancialMathUtils.roundFiat(principalAmount)
            val roundedInterest = FinancialMathUtils.roundFiat(interestAmount)
            val roundedCharges = FinancialMathUtils.roundFiat(foreclosureCharges)
            val totalPayment =
                FinancialMathUtils.roundFiat(roundedPrincipal + roundedInterest + roundedCharges)
            require(totalPayment > 0.0) { "Total payment must be positive: $totalPayment" }

            val debt = debtLoanDao.getDebtLoanById(debtId) ?: return@runInTransactionWithResult 0L
            val description = if (roundedCharges > 0.0) {
                "Prepayment / Foreclosure to ${debt.counterpartyName}"
            } else {
                "EMI Payment to ${debt.counterpartyName}"
            }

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
                }
                val resolvedExpenseId =
                    autoExpenseCategory?.id ?: SystemCategoryProvisioner.ensureSystemCategory(
                        accountDao = accountDao,
                        parentName = SystemCategoryProvisioner.PARENT_FINANCE_DEBT_EXPENSE,
                        childName = "Interest Expense",
                        type = AccountType.EXPENSE,
                        subType = AccountSubType.EXPENSE_CATEGORY,
                        existingAccounts = allAccounts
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

            // 2b. Foreclosure / Prepayment Charges Expense leg (P&L expense)
            if (roundedCharges > 0.0) {
                val resolvedChargeExpenseId =
                    if (foreclosureExpenseAccountId != null && foreclosureExpenseAccountId > 0L) {
                        foreclosureExpenseAccountId
                    } else {
                        val allAccounts = accountDao.getAllAccounts()
                        val autoChargeCategory = allAccounts.firstOrNull {
                            it.type == AccountType.EXPENSE && (
                                    it.name.contains("Foreclosure", ignoreCase = true) ||
                                            it.name.contains("Prepayment", ignoreCase = true) ||
                                            it.name.contains("Bank Charges", ignoreCase = true) ||
                                            it.name.contains("Finance", ignoreCase = true)
                                    )
                        }
                        autoChargeCategory?.id ?: SystemCategoryProvisioner.ensureSystemCategory(
                            accountDao = accountDao,
                            parentName = SystemCategoryProvisioner.PARENT_FINANCE_DEBT_EXPENSE,
                            childName = "Loan Foreclosure Charges",
                            type = AccountType.EXPENSE,
                            subType = AccountSubType.EXPENSE_CATEGORY,
                            existingAccounts = allAccounts
                        )
                    }
                legs.add(
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = resolvedChargeExpenseId,
                        amount = roundedCharges,
                        entryType = EntryType.DEBIT,
                        notes = if (notes.isNotBlank()) "$notes (Foreclosure Charges)" else "Loan Foreclosure / Prepayment Charges"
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

    suspend fun getJournalWithLegsById(journalId: Long): JournalWithLegs? =
        withContext(ioDispatcher) {
            ledgerDao.getJournalWithLegsById(journalId)
        }

    suspend fun updatePersonalIouTransaction(
        journalId: Long,
        counterpartyName: String,
        action: PersonalIouAction,
        amount: Double,
        bankAccountId: Long,
        notes: String = "",
        timestamp: Long = System.currentTimeMillis()
    ): Long = withContext(ioDispatcher) {
        runInTransactionWithResult {
            val roundedAmount = FinancialMathUtils.roundFiat(amount)
            require(roundedAmount > 0.0) { "Amount must be positive: $amount" }
            val normalizedName = counterpartyName.toStandardizedName()
            require(normalizedName.isNotBlank()) { "Person name is required." }

            val existing = ledgerDao.getJournalWithLegsById(journalId)
                ?: throw IllegalArgumentException("Transaction not found: $journalId")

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
        interestType: InterestCalculationType? = null
    ) = withContext(ioDispatcher) {
        val existing = debtLoanDao.getDebtLoanById(debtId) ?: return@withContext
        val nameTrimmed = counterpartyName.toStandardizedName()
        require(nameTrimmed.isNotEmpty()) { "Counterparty name must not be blank" }

        val updatedDebt = existing.copy(
            counterpartyName = nameTrimmed,
            dueDate = dueDate,
            interestRate = interestRate,
            interestType = interestType ?: existing.interestType,
            notes = notes.trim(),
            tenureMonths = tenureMonths ?: existing.tenureMonths,
            paymentDueDay = paymentDueDay ?: existing.paymentDueDay,
            emiAmount = emiAmount ?: existing.emiAmount,
            assetId = assetId ?: existing.assetId,
            updatedAt = System.currentTimeMillis()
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
                    notes = notes.trim(),
                    updatedAt = System.currentTimeMillis()
                )
            )
        }
    }

    /**
     * Writes off an unrecoverable LENT_TO_OTHER receivable as a Bad Debt Expense
     * without affecting bank/cash balances, and marks the debt as SETTLED.
     */
    suspend fun writeOffBadDebt(
        debtId: Long,
        amount: Double,
        notes: String = ""
    ): Long = personalDelegate.writeOffBadDebt(debtId, amount, notes)

    /**
     * Records recovery of a previously written-off bad debt as Income into the chosen Bank/Cash account.
     */
    suspend fun recoverBadDebt(
        debtId: Long,
        amount: Double,
        depositAccountId: Long,
        notes: String = ""
    ): Long = personalDelegate.recoverBadDebt(debtId, amount, depositAccountId, notes)

    /**
     * Records a loan top-up or additional disbursal into the selected Bank/Cash account.
     * Debits Bank (ASSET) and Credits Loan (LIABILITY), increasing the loan principal.
     */
    suspend fun recordLoanTopUp(
        debtId: Long,
        amount: Double,
        bankAccountId: Long,
        notes: String = "",
        timestamp: Long = System.currentTimeMillis()
    ): Long = withContext(ioDispatcher) {
        runInTransactionWithResult {
            val roundedAmount = FinancialMathUtils.roundFiat(amount)
            require(roundedAmount > 0.0) { "Top-up amount must be positive: $roundedAmount" }
            val debt = debtLoanDao.getDebtLoanById(debtId)
                ?: throw IllegalArgumentException("Loan not found: $debtId")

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

    /**
     * Records additional lending (Lend More) or additional borrowing (Borrow More)
     * against an existing personal IOU record.
     */
    suspend fun recordAdditionalPersonalPrincipal(
        debtId: Long,
        amount: Double,
        bankAccountId: Long,
        notes: String = "",
        timestamp: Long = System.currentTimeMillis(),
        dueDate: Long? = null
    ): Long = personalDelegate.recordAdditionalPersonalPrincipal(
        debtId = debtId,
        amount = amount,
        bankAccountId = bankAccountId,
        notes = notes,
        timestamp = timestamp,
        dueDate = dueDate
    )

    enum class PersonalIouAction {
        LEND,
        RECEIVE,
        BORROW,
        PAY_BACK
    }

    /**
     * Records a personal IOU transaction for a single counterparty with automatic Dr/Cr net offsetting:
     * - Lending to someone you currently owe (Cr) settles/reduces your Payable first, then adds any excess to Receivable (Dr).
     * - Borrowing from someone who currently owes you (Dr) settles/reduces their Receivable first, then adds any excess to Payable (Cr).
     * - Receive / Pay Back records repayment against the corresponding Dr / Cr balance.
     */
    suspend fun recordPersonalIouWithNetting(
        counterpartyName: String,
        action: PersonalIouAction,
        amount: Double,
        bankAccountId: Long,
        notes: String = "",
        timestamp: Long = System.currentTimeMillis(),
        dueDate: Long? = null
    ): Long = personalDelegate.recordPersonalIouWithNetting(
        counterpartyName = counterpartyName,
        action = action,
        amount = amount,
        bankAccountId = bankAccountId,
        notes = notes,
        timestamp = timestamp,
        dueDate = dueDate,
        onRecordRepayment = { debtId, accountId, debtType, repaymentAmount, bankId, txNotes, ts ->
            recordRepayment(
                debtId = debtId,
                accountId = accountId,
                debtType = debtType,
                repaymentAmount = repaymentAmount,
                bankAccountId = bankId,
                notes = txNotes,
                timestamp = ts
            )
        },
        onCreateNewPersonalDebt = { debtType, name, amt, bankId, startTs, dueTs, txNotes ->
            createLoanWithLedgerEntry(
                debtType = debtType,
                counterpartyName = name,
                amount = amt,
                bankAccountId = bankId,
                startDate = startTs,
                dueDate = dueTs,
                notes = txNotes,
                isOpeningBalance = false
            )
        }
    )
}
