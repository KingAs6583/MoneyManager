package com.fidluc.moneymanager.data.repository

import androidx.room.withTransaction
import com.fidluc.moneymanager.core.utils.DateUtils
import com.fidluc.moneymanager.core.utils.FinancialMathUtils
import com.fidluc.moneymanager.core.utils.toSentenceCase
import com.fidluc.moneymanager.core.utils.toStandardizedName
import com.fidluc.moneymanager.data.database.MoneyManagerDatabase
import com.fidluc.moneymanager.data.database.dao.AccountDao
import com.fidluc.moneymanager.data.database.dao.BankUncategorizedTuple
import com.fidluc.moneymanager.data.database.dao.BulkActionResult
import com.fidluc.moneymanager.data.database.dao.InvestmentDao
import com.fidluc.moneymanager.data.database.dao.InvestmentTradeDao
import com.fidluc.moneymanager.data.database.dao.LedgerAnalyticsDao
import com.fidluc.moneymanager.data.database.dao.LedgerDao
import com.fidluc.moneymanager.data.database.dao.SystemAccountResolver
import com.fidluc.moneymanager.data.database.entity.EnvelopeTransactionEntity
import com.fidluc.moneymanager.data.database.entity.JournalEntryEntity
import com.fidluc.moneymanager.data.database.entity.LedgerEntryEntity
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.CashDispositionTuple
import com.fidluc.moneymanager.data.database.model.CategoryMonthlyTuple
import com.fidluc.moneymanager.data.database.model.CategorySpendingTuple
import com.fidluc.moneymanager.data.database.model.DailyCashFlowTuple
import com.fidluc.moneymanager.data.database.model.DebtStatus
import com.fidluc.moneymanager.data.database.model.DebtType
import com.fidluc.moneymanager.data.database.model.EntryType
import com.fidluc.moneymanager.data.database.model.JournalWithLegs
import com.fidluc.moneymanager.data.database.model.MonthlyAggregationTuple
import com.fidluc.moneymanager.data.database.model.PrepaidTaxTotalsTuple
import com.fidluc.moneymanager.data.database.model.SourceType
import com.fidluc.moneymanager.data.database.model.TopExpenseDriverTuple
import com.fidluc.moneymanager.data.database.model.TradeStatus
import com.fidluc.moneymanager.domain.investment.TradeReversalAndEditEngine
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.withContext

/**
 * High-performance, clean repository for financial transactions.
 * Translates intuitive single-entry UI operations (Expense, Income, Contra Transfer)
 * into strict, atomic double-entry ledger legs and virtual envelope adjustments.
 */
class TransactionRepository(
    private val ledgerDao: LedgerDao,
    private val accountDao: AccountDao? = null,
    private val investmentTradeDao: InvestmentTradeDao? = null,
    private val investmentDao: InvestmentDao? = null,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val ledgerAnalyticsDao: LedgerAnalyticsDao? = null,
    private val database: MoneyManagerDatabase? = null
) {

    suspend fun <T> runInTransaction(block: suspend () -> T): T {
        return if (database != null) {
            database.withTransaction { block() }
        } else {
            block()
        }
    }

    private val analyticsDao: LedgerAnalyticsDao
        get() = checkNotNull(ledgerAnalyticsDao) {
            "LedgerAnalyticsDao is required for analytics queries"
        }

    private val updateHelper = LedgerTransactionUpdateHelper(ledgerDao, accountDao)

    private val multiLegAndSplitDelegate = MultiLegAndSplitDelegate(
        ledgerDao = ledgerDao,
        updateHelper = updateHelper,
        ioDispatcher = ioDispatcher
    )

    fun observeRecentTransactions(limit: Int = 50, offset: Int = 0): Flow<List<JournalWithLegs>> =
        ledgerDao.observeRecentTransactions(limit, offset).distinctUntilChanged()

    fun observeTransactionsForAccount(
        accountId: Long,
        limit: Int = 50,
        offset: Int = 0
    ): Flow<List<JournalWithLegs>> =
        ledgerDao.observeTransactionsForAccount(accountId, limit, offset).distinctUntilChanged()

    fun observeTransactionsForAccounts(
        accountIds: List<Long>,
        limit: Int = 100,
        offset: Int = 0
    ): Flow<List<JournalWithLegs>> =
        if (accountIds.isEmpty()) flowOf(emptyList())
        else ledgerDao.observeTransactionsForAccounts(accountIds, limit, offset)
            .distinctUntilChanged()

    fun observeTransactionsForAccountsInRange(
        accountIds: List<Long>,
        startTime: Long,
        endTime: Long,
        limit: Int = 500,
        offset: Int = 0
    ): Flow<List<JournalWithLegs>> =
        if (accountIds.isEmpty()) flowOf(emptyList())
        else ledgerDao.observeTransactionsForAccountsInRange(
            accountIds = accountIds,
            startTime = startTime,
            endTime = endTime,
            limit = limit,
            offset = offset
        ).distinctUntilChanged()

    fun observeTransactionsForAccountInRange(
        accountId: Long,
        startTime: Long,
        endTime: Long,
        limit: Int = 100,
        offset: Int = 0
    ): Flow<List<JournalWithLegs>> =
        ledgerDao.observeTransactionsForAccountInRange(accountId, startTime, endTime, limit, offset)
            .distinctUntilChanged()

    fun observeLedgerCountForAccountInRange(
        accountId: Long,
        startTime: Long,
        endTime: Long
    ): Flow<Int> =
        ledgerDao.observeLedgerCountForAccountInRange(accountId, startTime, endTime)
            .distinctUntilChanged()

    fun observeAccountLegTotalInRange(
        accountId: Long,
        entryType: EntryType,
        startTime: Long,
        endTime: Long
    ): Flow<Double> =
        ledgerDao.observeAccountLegTotalInRange(accountId, entryType, startTime, endTime)
            .distinctUntilChanged()

    fun observeTransactionById(journalId: Long): Flow<JournalWithLegs?> =
        ledgerDao.observeJournalWithLegs(journalId).distinctUntilChanged()

    fun observeLinkedChildTransactions(parentJournalId: Long): Flow<List<JournalWithLegs>> =
        ledgerDao.observeLinkedChildTransactions(parentJournalId).distinctUntilChanged()

    fun searchTransactions(query: String, limit: Int = 50): Flow<List<JournalWithLegs>> =
        ledgerDao.searchTransactions(query, limit).distinctUntilChanged()

    fun observeTransactionCount(): Flow<Int> =
        try {
            ledgerDao.observeTransactionCount().distinctUntilChanged().catch { emit(0) }
        } catch (_: Exception) {
            flowOf(0)
        }

    fun observeCategorySpendingBetween(
        startTime: Long,
        endTime: Long
    ): Flow<List<CategorySpendingTuple>> =
        analyticsDao.observeCategorySpendingBetween(startTime, endTime).distinctUntilChanged()

    fun observeCategorySpendingExcludingTradingIntentBetween(
        startTime: Long,
        endTime: Long,
        excludedCategoryNames: List<String> =
            com.fidluc.moneymanager.domain.tax.FiscalYearTaxRunner.TRADING_EXPENSE_CATEGORY_NAMES
    ): Flow<List<CategorySpendingTuple>> =
        analyticsDao.observeCategorySpendingExcludingTradingIntentBetween(
            startTime = startTime,
            endTime = endTime,
            excludedCategoryNames = excludedCategoryNames
        ).distinctUntilChanged()

    fun observeCategoryIncomeBetween(
        startTime: Long,
        endTime: Long
    ): Flow<List<CategorySpendingTuple>> =
        analyticsDao.observeCategoryIncomeBetween(startTime, endTime).distinctUntilChanged()

    fun observeMonthlySpendingBetween(
        startTime: Long,
        endTime: Long
    ): Flow<List<MonthlyAggregationTuple>> =
        analyticsDao.observeMonthlySpendingBetween(startTime, endTime).distinctUntilChanged()

    fun observeMonthlyIncomeBetween(
        startTime: Long,
        endTime: Long
    ): Flow<List<MonthlyAggregationTuple>> =
        analyticsDao.observeMonthlyIncomeBetween(startTime, endTime).distinctUntilChanged()

    fun observeMonthlyNetWorthDeltaBetween(
        startTime: Long,
        endTime: Long
    ): Flow<List<MonthlyAggregationTuple>> =
        analyticsDao.observeMonthlyNetWorthDeltaBetween(startTime, endTime).distinctUntilChanged()

    fun observeTotalExpenseBetween(startTime: Long, endTime: Long): Flow<Double> =
        analyticsDao.observeTotalExpenseBetween(startTime, endTime).distinctUntilChanged()

    fun observeTotalIncomeBetween(startTime: Long, endTime: Long): Flow<Double> =
        analyticsDao.observeTotalIncomeBetween(startTime, endTime).distinctUntilChanged()

    fun observeCategoryMonthlyTotalsBetween(
        isExpense: Boolean,
        startTime: Long,
        endTime: Long
    ): Flow<List<CategoryMonthlyTuple>> =
        analyticsDao.observeCategoryMonthlyTotalsBetween(
            accountType = if (isExpense) "EXPENSE" else "INCOME",
            entryType = if (isExpense) "DEBIT" else "CREDIT",
            startTime = startTime,
            endTime = endTime
        ).distinctUntilChanged()

    fun observeSingleCategoryMonthlyTotalsBetween(
        categoryId: Long,
        isExpense: Boolean,
        startTime: Long,
        endTime: Long
    ): Flow<List<CategoryMonthlyTuple>> =
        analyticsDao.observeSingleCategoryMonthlyTotalsBetween(
            categoryId = categoryId,
            entryType = if (isExpense) "DEBIT" else "CREDIT",
            startTime = startTime,
            endTime = endTime
        ).distinctUntilChanged()

    fun observeCashDispositionBetween(
        startTime: Long,
        endTime: Long
    ): Flow<CashDispositionTuple> =
        analyticsDao.observeCashDispositionBetween(startTime, endTime).distinctUntilChanged()

    fun observeTopSingleExpenseBetween(
        startTime: Long,
        endTime: Long
    ): Flow<TopExpenseDriverTuple?> =
        analyticsDao.observeTopSingleExpenseBetween(startTime, endTime).distinctUntilChanged()

    fun observePrepaidTaxTotalsBetween(
        startTime: Long,
        endTime: Long
    ): Flow<PrepaidTaxTotalsTuple> =
        analyticsDao.observePrepaidTaxTotalsBetween(startTime, endTime).distinctUntilChanged()

    fun observeRecentTaxPaymentsBetween(
        startTime: Long,
        endTime: Long,
        limit: Int = 10
    ): Flow<List<TopExpenseDriverTuple>> =
        analyticsDao.observeRecentTaxPaymentsBetween(startTime, endTime, limit)
            .distinctUntilChanged()

    fun observeDepreciationTotalBetween(startTime: Long, endTime: Long): Flow<Double> =
        analyticsDao.observeDepreciationTotalBetween(startTime, endTime).distinctUntilChanged()

    fun observeOperatingExpenseTotalExcludingDepreciationBetween(
        startTime: Long,
        endTime: Long
    ): Flow<Double> =
        analyticsDao.observeOperatingExpenseTotalExcludingDepreciationBetween(startTime, endTime)
            .distinctUntilChanged()

    fun observeCategorySpendingExcludingDepreciationBetween(
        startTime: Long,
        endTime: Long
    ): Flow<List<CategorySpendingTuple>> =
        analyticsDao.observeCategorySpendingExcludingDepreciationBetween(startTime, endTime)
            .distinctUntilChanged()

    fun observeTransactionsForDateRange(
        startTime: Long,
        endTime: Long
    ): Flow<List<JournalWithLegs>> =
        ledgerDao.observeTransactionsForDateRange(startTime, endTime).distinctUntilChanged()

    fun observeVoidedTransactionsForDateRange(
        startTime: Long,
        endTime: Long
    ): Flow<List<JournalWithLegs>> =
        ledgerDao.observeVoidedTransactionsForDateRange(startTime, endTime).distinctUntilChanged()

    fun observeDailyCashFlowBetween(
        startTime: Long,
        endTime: Long
    ): Flow<List<DailyCashFlowTuple>> =
        analyticsDao.observeDailyCashFlowBetween(startTime, endTime).distinctUntilChanged()

    fun observeTransactionsForAsset(assetId: Long): Flow<List<JournalWithLegs>> =
        ledgerDao.observeTransactionsForAsset(assetId).distinctUntilChanged()

    /**
     * Record an everyday expense:
     * - Debit: Expense Category Account
     * - Credit: Payment Asset Account (Cash, Bank, Card)
     * - Optional: Virtual Envelope spending deduction
     * - Optional: Tax and frictional cost tracking
     * - Optional: Linked physical asset for lifetime maintenance & TCO
     */
    suspend fun recordExpense(
        amount: Double,
        fromAccountId: Long,
        categoryAccountId: Long,
        envelopeId: Long? = null,
        description: String,
        notes: String = "",
        referenceNo: String = "",
        linkedAssetId: Long? = null,
        taxAmount: Double = 0.0,
        frictionalCost: Double = 0.0,
        taxAccountId: Long? = null,
        timestamp: Long = System.currentTimeMillis(),
        sourceType: SourceType = SourceType.MANUAL
    ): Long = withContext(ioDispatcher) {
        require(amount.isFinite() && amount > 0.0) { "Expense amount must be positive: $amount" }
        require(taxAmount.isFinite() && taxAmount >= 0.0) { "Tax amount must be non-negative: $taxAmount" }
        require(frictionalCost.isFinite() && frictionalCost >= 0.0) { "Frictional cost must be non-negative: $frictionalCost" }
        val roundedAmount = FinancialMathUtils.roundFiat(amount)
        val roundedTax = FinancialMathUtils.roundFiat(taxAmount)
        val roundedFriction = FinancialMathUtils.roundFiat(frictionalCost)
        val grossTotal = FinancialMathUtils.roundFiat(roundedAmount + roundedTax + roundedFriction)
        val sanitizedDesc = description.toSentenceCase().ifBlank { "Expense" }
        val sanitizedNotes = notes.trim()
        val sanitizedRefNo = referenceNo.trim()

        val journal = JournalEntryEntity(
            timestamp = timestamp,
            description = sanitizedDesc,
            referenceNo = sanitizedRefNo,
            sourceType = sourceType,
            linkedAssetId = linkedAssetId,
            taxAmount = roundedTax,
            frictionalCost = roundedFriction
        )

        val legs = updateHelper.buildExpenseLegs(
            journalId = 0L,
            amount = roundedAmount,
            grossTotal = grossTotal,
            fromAccountId = fromAccountId,
            categoryAccountId = categoryAccountId,
            envelopeId = envelopeId,
            sanitizedNotes = sanitizedNotes,
            taxAmount = roundedTax,
            frictionalCost = roundedFriction,
            taxAccountId = taxAccountId
        )

        val envelopeAllocations = if (envelopeId != null) {
            listOf(
                EnvelopeTransactionEntity(
                    envelopeId = envelopeId,
                    amount = -grossTotal,
                    timestamp = timestamp,
                    notes = sanitizedDesc,
                    movementSource = EnvelopeTransactionEntity.SOURCE_EXPENSE_LINK
                )
            )
        } else {
            emptyList()
        }

        ledgerDao.insertBalancedTransaction(journal, legs, envelopeAllocations)
    }

    suspend fun isTradeLinkedJournal(journalId: Long): Boolean = withContext(ioDispatcher) {
        ledgerDao.findTradeLinkedJournalIds(listOf(journalId)).isNotEmpty()
    }

    suspend fun isDepreciationLinkedJournal(journalId: Long): Boolean = withContext(ioDispatcher) {
        ledgerDao.findDepreciationLinkedJournalIds(listOf(journalId)).isNotEmpty()
    }

    /**
     * Builds balanced multi-leg expense + P2P split entries and inserts them as a single
     * JournalEntryEntity so Edit, Void, and Delete operate atomically on one transaction.
     */
    suspend fun recordSplitExpense(
        myShare: Double,
        additionalDebitLegs: List<LedgerEntryEntity>,
        fromAccountId: Long,
        categoryAccountId: Long,
        envelopeId: Long? = null,
        description: String,
        notes: String = "",
        referenceNo: String = "",
        linkedAssetId: Long? = null,
        taxAmount: Double = 0.0,
        frictionalCost: Double = 0.0,
        taxAccountId: Long? = null,
        timestamp: Long = System.currentTimeMillis(),
        sourceType: SourceType = SourceType.MANUAL,
        grossTaxAmount: Double? = null,
        grossFrictionalCost: Double? = null
    ): Long = multiLegAndSplitDelegate.recordSplitExpense(
        myShare = myShare,
        additionalDebitLegs = additionalDebitLegs,
        fromAccountId = fromAccountId,
        categoryAccountId = categoryAccountId,
        envelopeId = envelopeId,
        description = description,
        notes = notes,
        referenceNo = referenceNo,
        linkedAssetId = linkedAssetId,
        taxAmount = taxAmount,
        frictionalCost = frictionalCost,
        taxAccountId = taxAccountId,
        timestamp = timestamp,
        sourceType = sourceType,
        grossTaxAmount = grossTaxAmount,
        grossFrictionalCost = grossFrictionalCost
    )

    /**
     * Atomically updates an existing split expense transaction in place on the same journalId.
     */
    suspend fun updateSplitExpense(
        journalId: Long,
        myShare: Double,
        additionalDebitLegs: List<LedgerEntryEntity>,
        fromAccountId: Long,
        categoryAccountId: Long,
        envelopeId: Long? = null,
        description: String,
        notes: String = "",
        referenceNo: String = "",
        linkedAssetId: Long? = null,
        taxAmount: Double = 0.0,
        frictionalCost: Double = 0.0,
        taxAccountId: Long? = null,
        timestamp: Long = System.currentTimeMillis(),
        grossTaxAmount: Double? = null,
        grossFrictionalCost: Double? = null
    ): Long = multiLegAndSplitDelegate.updateSplitExpense(
        journalId = journalId,
        myShare = myShare,
        additionalDebitLegs = additionalDebitLegs,
        fromAccountId = fromAccountId,
        categoryAccountId = categoryAccountId,
        envelopeId = envelopeId,
        description = description,
        notes = notes,
        referenceNo = referenceNo,
        linkedAssetId = linkedAssetId,
        taxAmount = taxAmount,
        frictionalCost = frictionalCost,
        taxAccountId = taxAccountId,
        timestamp = timestamp,
        grossTaxAmount = grossTaxAmount,
        grossFrictionalCost = grossFrictionalCost
    )

    /**
     * Record income received:
     * - Debit: Receiving Asset Account (Bank, Cash) for net deposit
     * - Debit: TDS Asset (if tax withheld)
     * - Debit: Sunk Fee Expense (if transaction fee deducted)
     * - Credit: Income Category Account (Salary, Interest, Dividend) for gross income
     */
    suspend fun recordIncome(
        amount: Double,
        toAccountId: Long,
        categoryAccountId: Long,
        description: String,
        notes: String = "",
        referenceNo: String = "",
        taxAmount: Double = 0.0,
        frictionalCost: Double = 0.0,
        taxAccountId: Long? = null,
        timestamp: Long = System.currentTimeMillis()
    ): Long = withContext(ioDispatcher) {
        require(amount.isFinite() && amount > 0.0) { "Income amount must be positive: $amount" }
        require(taxAmount.isFinite() && taxAmount >= 0.0) { "Tax amount must be finite and non-negative: $taxAmount" }
        require(frictionalCost.isFinite() && frictionalCost >= 0.0) { "Frictional cost must be finite and non-negative: $frictionalCost" }
        val roundedGross = FinancialMathUtils.roundFiat(amount)
        val roundedTax = FinancialMathUtils.roundFiat(taxAmount)
        val roundedFriction = FinancialMathUtils.roundFiat(frictionalCost)
        val netDeposit = FinancialMathUtils.roundFiat(roundedGross - roundedTax - roundedFriction)
        require(netDeposit > 0.0) { "Net deposit after deductions must be positive: $netDeposit" }

        val sanitizedDesc = description.toSentenceCase().ifBlank { "Income" }
        val sanitizedNotes = notes.trim()
        val sanitizedRefNo = referenceNo.trim()

        val journal = JournalEntryEntity(
            timestamp = timestamp,
            description = sanitizedDesc,
            referenceNo = sanitizedRefNo,
            sourceType = SourceType.MANUAL,
            taxAmount = roundedTax,
            frictionalCost = roundedFriction
        )

        val legs = mutableListOf<LedgerEntryEntity>()
        legs.add(
            LedgerEntryEntity(
                journalId = 0,
                accountId = toAccountId,
                amount = netDeposit,
                entryType = EntryType.DEBIT,
                notes = sanitizedNotes
            )
        )

        if (roundedTax > 0.0 && (taxAccountId != null || accountDao != null)) {
            val targetTaxAccountId = taxAccountId
                ?: accountDao?.let { SystemAccountResolver.getOrCreateTdsReceivableAccountId(it) }
            if (targetTaxAccountId != null) {
                legs.add(
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = targetTaxAccountId,
                        amount = roundedTax,
                        entryType = EntryType.DEBIT,
                        notes = "TDS / Advance Tax Withholding"
                    )
                )
            }
        }

        if (roundedFriction > 0.0 && accountDao != null) {
            val feeAccountId = SystemAccountResolver
                .getOrCreateBankingChargesAccountId(accountDao)
            legs.add(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = feeAccountId,
                    amount = roundedFriction,
                    entryType = EntryType.DEBIT,
                    notes = "Transaction / Banking Sunk Fee"
                )
            )
        }

        val totalDebited = legs.sumOf { it.amount }
        val grossCredit = FinancialMathUtils.roundFiat(totalDebited)
        legs.add(
            LedgerEntryEntity(
                journalId = 0,
                accountId = categoryAccountId,
                amount = grossCredit,
                entryType = EntryType.CREDIT,
                notes = sanitizedNotes
            )
        )

        ledgerDao.insertBalancedTransaction(journal, legs)
    }

    /**
     * Atomically record income and virtual envelope allocations in a single database transaction.
     */
    suspend fun recordIncomeWithAllocations(
        amount: Double,
        toAccountId: Long,
        categoryAccountId: Long,
        description: String,
        allocations: List<Pair<Long, Double>>,
        notes: String = "",
        taxAmount: Double = 0.0,
        frictionalCost: Double = 0.0,
        taxAccountId: Long? = null,
        timestamp: Long = System.currentTimeMillis(),
        spilloverFlags: List<Boolean> = emptyList()
    ): Long = withContext(ioDispatcher) {
        require(amount.isFinite() && amount > 0.0) { "Income amount must be positive: $amount" }
        require(taxAmount.isFinite() && taxAmount >= 0.0) { "Tax amount must be finite and non-negative: $taxAmount" }
        require(frictionalCost.isFinite() && frictionalCost >= 0.0) { "Frictional cost must be finite and non-negative: $frictionalCost" }
        val roundedGross = FinancialMathUtils.roundFiat(amount)
        val roundedTax = FinancialMathUtils.roundFiat(taxAmount)
        val roundedFriction = FinancialMathUtils.roundFiat(frictionalCost)
        val netDeposit = FinancialMathUtils.roundFiat(roundedGross - roundedTax - roundedFriction)
        require(netDeposit > 0.0) { "Net deposit after deductions must be positive: $netDeposit" }

        val sanitizedDesc = description.toSentenceCase().ifBlank { "Income" }
        val sanitizedNotes = notes.trim()

        val journal = JournalEntryEntity(
            timestamp = timestamp,
            description = sanitizedDesc,
            sourceType = SourceType.MANUAL,
            taxAmount = roundedTax,
            frictionalCost = roundedFriction
        )

        val legs = mutableListOf<LedgerEntryEntity>()
        legs.add(
            LedgerEntryEntity(
                journalId = 0,
                accountId = toAccountId,
                amount = netDeposit,
                entryType = EntryType.DEBIT,
                notes = sanitizedNotes
            )
        )

        if (roundedTax > 0.0 && (taxAccountId != null || accountDao != null)) {
            val targetTaxAccountId = taxAccountId
                ?: accountDao?.let { SystemAccountResolver.getOrCreateTdsReceivableAccountId(it) }
            if (targetTaxAccountId != null) {
                legs.add(
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = targetTaxAccountId,
                        amount = roundedTax,
                        entryType = EntryType.DEBIT,
                        notes = "TDS / Advance Tax Withholding"
                    )
                )
            }
        }

        if (roundedFriction > 0.0 && accountDao != null) {
            val feeAccountId = SystemAccountResolver
                .getOrCreateBankingChargesAccountId(accountDao)
            legs.add(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = feeAccountId,
                    amount = roundedFriction,
                    entryType = EntryType.DEBIT,
                    notes = "Transaction / Banking Sunk Fee"
                )
            )
        }

        val totalDebited = legs.sumOf { it.amount }
        val grossCredit = FinancialMathUtils.roundFiat(totalDebited)
        legs.add(
            LedgerEntryEntity(
                journalId = 0,
                accountId = categoryAccountId,
                amount = grossCredit,
                entryType = EntryType.CREDIT,
                notes = sanitizedNotes
            )
        )

        val envAllocations = allocations.mapIndexedNotNull { index, (envelopeId, allocatedAmt) ->
            require(allocatedAmt.isFinite() && allocatedAmt >= 0.0) {
                "Allocated envelope amount must be finite and non-negative: $allocatedAmt"
            }
            val roundedAllocated = FinancialMathUtils.roundFiat(allocatedAmt)
            if (roundedAllocated > 0.0) {
                val isSpillover = spilloverFlags.getOrNull(index) == true
                val notePrefix =
                    if (isSpillover) "Auto-allocation (Spillover)" else "Auto-allocation"
                EnvelopeTransactionEntity(
                    envelopeId = envelopeId,
                    journalEntryId = null,
                    amount = roundedAllocated,
                    timestamp = timestamp,
                    notes = "$notePrefix: $sanitizedDesc",
                    movementSource = EnvelopeTransactionEntity.SOURCE_INCOME_RULE
                )
            } else null
        }

        ledgerDao.insertBalancedTransaction(journal, legs, envAllocations)
    }

    /**
     * Record a contra entry (Self Transfer between accounts):
     * - Debit: Destination Asset Account
     * - Credit: Source Asset Account
     */
    suspend fun recordTransfer(
        amount: Double,
        fromAccountId: Long,
        toAccountId: Long,
        envelopeId: Long? = null,
        description: String = "Self Transfer",
        notes: String = "",
        timestamp: Long = System.currentTimeMillis()
    ): Long = withContext(ioDispatcher) {
        require(amount.isFinite() && amount > 0.0) { "Transfer amount must be positive: $amount" }
        val roundedAmount = FinancialMathUtils.roundFiat(amount)
        require(roundedAmount > 0.0) { "Transfer amount must be at least 0.01: $amount" }
        require(fromAccountId != toAccountId) { "Source and destination accounts must be distinct." }

        val sanitizedDesc = description.toSentenceCase().ifBlank { "Self Transfer" }
        val sanitizedNotes = notes.trim()

        val journal = JournalEntryEntity(
            timestamp = timestamp,
            description = sanitizedDesc,
            sourceType = SourceType.MANUAL
        )

        val legs = listOf(
            LedgerEntryEntity(
                journalId = 0,
                accountId = toAccountId,
                envelopeId = envelopeId,
                amount = roundedAmount,
                entryType = EntryType.DEBIT,
                notes = sanitizedNotes
            ),
            LedgerEntryEntity(
                journalId = 0,
                accountId = fromAccountId,
                envelopeId = envelopeId,
                amount = roundedAmount,
                entryType = EntryType.CREDIT,
                notes = sanitizedNotes
            )
        )

        ledgerDao.insertBalancedTransaction(journal, legs)
    }

    /**
     * Records a Challan 280 Advance Tax payment as an asset transfer from Bank Account to Advance Tax Paid:
     * - Debit: Advance Tax Paid (Asset)
     * - Credit: Bank Account (Asset)
     */
    suspend fun recordAdvanceTaxPayment(
        amount: Double,
        bankAccountId: Long,
        advanceTaxAccountId: Long,
        challanRef: String = "",
        labelPrefix: String = "Advance / Estimated Tax",
        timestamp: Long = System.currentTimeMillis()
    ): Long = withContext(ioDispatcher) {
        val roundedAmount = FinancialMathUtils.roundFiat(amount)
        val desc =
            if (challanRef.isNotBlank()) "$labelPrefix: $challanRef" else labelPrefix
        recordTransfer(
            amount = roundedAmount,
            fromAccountId = bankAccountId,
            toAccountId = advanceTaxAccountId,
            description = desc,
            notes = challanRef,
            timestamp = timestamp
        )
    }

    /**
     * Record an opening balance transaction for a newly created asset account or credit card:
     * - Debit: Asset Account (Bank, Cash) / Credit Card Liability Account
     * - Credit: System Opening Balances Equity Account
     */
    suspend fun recordOpeningBalance(
        amount: Double,
        accountId: Long,
        openingEquityAccountId: Long,
        accountName: String,
        accountType: AccountType = AccountType.ASSET,
        timestamp: Long = System.currentTimeMillis()
    ): Long = withContext(ioDispatcher) {
        require(amount.isFinite()) { "Opening balance must be finite: $amount" }
        val roundedAmount = FinancialMathUtils.roundFiat(amount)
        if (roundedAmount <= 0.0) return@withContext 0L
        val sanitizedName = accountName.toStandardizedName()

        val journal = JournalEntryEntity(
            timestamp = timestamp,
            description = "Opening Balance: $sanitizedName",
            sourceType = SourceType.MANUAL
        )

        val legs = if (accountType == AccountType.LIABILITY) {
            listOf(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = openingEquityAccountId,
                    amount = roundedAmount,
                    entryType = EntryType.DEBIT,
                    notes = "Opening balance equity debit for liability"
                ),
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = accountId,
                    amount = roundedAmount,
                    entryType = EntryType.CREDIT,
                    notes = "Initial opening liability balance"
                )
            )
        } else {
            listOf(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = accountId,
                    amount = roundedAmount,
                    entryType = EntryType.DEBIT,
                    notes = "Initial opening asset balance"
                ),
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = openingEquityAccountId,
                    amount = roundedAmount,
                    entryType = EntryType.CREDIT,
                    notes = "Opening balance equity credit"
                )
            )
        }

        ledgerDao.insertBalancedTransaction(journal, legs)
    }

    suspend fun getOpeningBalanceTransaction(accountId: Long): JournalWithLegs? =
        withContext(ioDispatcher) {
            ledgerDao.getOpeningBalanceTransactionForAccount(accountId)
        }

    suspend fun setOrUpdateOpeningBalance(
        accountId: Long,
        amount: Double,
        openingEquityAccountId: Long,
        accountName: String,
        accountType: AccountType = AccountType.ASSET
    ) = withContext(ioDispatcher) {
        require(amount.isFinite()) { "Opening balance must be finite: $amount" }
        val roundedAmount = FinancialMathUtils.roundFiat(amount)
        val existing = ledgerDao.getOpeningBalanceTransactionForAccount(accountId)
        if (existing != null) {
            if (roundedAmount <= 0.0) {
                ledgerDao.deleteTransaction(existing.journal.id)
            } else {
                val sanitizedName = accountName.toStandardizedName()
                val journal = existing.journal.copy(
                    description = "Opening Balance: $sanitizedName"
                )
                val equityLeg = existing.legs.firstOrNull { it.accountId != accountId }
                val targetEquityId = equityLeg?.accountId ?: openingEquityAccountId

                val legs = if (accountType == AccountType.LIABILITY) {
                    listOf(
                        LedgerEntryEntity(
                            journalId = existing.journal.id,
                            accountId = targetEquityId,
                            amount = roundedAmount,
                            entryType = EntryType.DEBIT,
                            notes = "Opening balance equity debit for liability"
                        ),
                        LedgerEntryEntity(
                            journalId = existing.journal.id,
                            accountId = accountId,
                            amount = roundedAmount,
                            entryType = EntryType.CREDIT,
                            notes = "Initial opening liability balance"
                        )
                    )
                } else {
                    listOf(
                        LedgerEntryEntity(
                            journalId = existing.journal.id,
                            accountId = accountId,
                            amount = roundedAmount,
                            entryType = EntryType.DEBIT,
                            notes = "Initial opening asset balance"
                        ),
                        LedgerEntryEntity(
                            journalId = existing.journal.id,
                            accountId = targetEquityId,
                            amount = roundedAmount,
                            entryType = EntryType.CREDIT,
                            notes = "Opening balance equity credit"
                        )
                    )
                }
                ledgerDao.updateBalancedTransaction(existing.journal.id, journal, legs, emptyList())
            }
        } else if (roundedAmount > 0.0) {
            recordOpeningBalance(
                amount = roundedAmount,
                accountId = accountId,
                openingEquityAccountId = openingEquityAccountId,
                accountName = accountName,
                accountType = accountType,
                timestamp = DateUtils.startOfTodayMillis() - 1L
            )
        }
    }

    /**
     * Formal void / reversal of an existing transaction for audit compliance.
     */
    suspend fun voidTransaction(journalId: Long, reason: String): Long = withContext(ioDispatcher) {
        runInTransaction {
            val trade = investmentTradeDao?.getTradeByJournalId(journalId)
            if (trade != null && trade.tradeStatus != TradeStatus.CANCELLED) {
                TradeReversalAndEditEngine.validateTradeEditable(trade)
                val iDao = investmentDao
                if (iDao != null) {
                    TradeReversalAndEditEngine.reversePositionForTrade(trade, iDao)
                }
                investmentTradeDao.updateTrade(trade.copy(tradeStatus = TradeStatus.CANCELLED))
            }
            val existingJournal = ledgerDao.getJournalEntryById(journalId)
            val existingLegs = ledgerDao.getLedgerEntriesByJournalId(journalId)
            val affectedAccountIds = existingLegs.map { it.accountId }.toSet()
            guardFinancedAssetVoidIfRepaymentsExist(existingJournal, existingLegs)
            val shouldReverseSplitPrincipal = existingJournal != null &&
                    !existingJournal.isVoided &&
                    existingJournal.reversalOfId == null &&
                    isSplitExpenseJournal(existingJournal) &&
                    existingLegs.any { it.entryType == EntryType.DEBIT }
            if (shouldReverseSplitPrincipal) {
                reverseSplitReceivablePrincipalForLegs(existingLegs)
            }
            if (existingJournal != null &&
                !existingJournal.isVoided &&
                existingJournal.reversalOfId == null
            ) {
                reverseTaggedLoanPrincipalForLegs(existingLegs)
            }
            val reversalId = if (trade != null) {
                ledgerDao.voidTradeLinkedTransaction(journalId, reason)
            } else {
                ledgerDao.voidTransaction(journalId, reason)
            }
            syncDebtStatusesForAccountIds(affectedAccountIds)
            reversalId
        }
    }

    private suspend fun guardFinancedAssetVoidIfRepaymentsExist(
        journal: JournalEntryEntity?,
        legs: List<LedgerEntryEntity>
    ) {
        if (journal == null || journal.isVoided || journal.reversalOfId != null) return
        if (journal.linkedAssetId == null) return
        val db = database ?: return
        val accDao = db.accountDao()
        val loanCreditAccountIds = legs
            .filter { it.entryType == EntryType.CREDIT }
            .mapNotNull { leg ->
                val acc = accDao.getAccountById(leg.accountId)
                if (acc?.subType == AccountSubType.LOAN) acc.id else null
            }
        for (loanAccountId in loanCreditAccountIds) {
            val paidPrincipal = ledgerDao.getPaidPrincipalForLoanAccount(
                loanAccountId = loanAccountId,
                excludeJournalId = journal.id
            )
            if (paidPrincipal > 0.005) {
                throw IllegalStateException(
                    "Cannot void this asset purchase because EMI repayments already exist for the linked loan. Void the loan repayments first."
                )
            }
        }
    }

    /**
     * Hard delete of an existing transaction with atomic cascade to legs and envelope allocations.
     */
    suspend fun deleteTransaction(journalId: Long) = withContext(ioDispatcher) {
        runInTransaction {
            val trade = investmentTradeDao?.getTradeByJournalId(journalId)
            if (trade != null) {
                if (trade.tradeStatus != TradeStatus.CANCELLED) {
                    TradeReversalAndEditEngine.validateTradeEditable(trade)
                    val iDao = investmentDao
                    if (iDao != null) {
                        TradeReversalAndEditEngine.reversePositionForTrade(trade, iDao)
                    }
                }
                investmentTradeDao.deleteTrade(trade)
            }
            val existingJournal = ledgerDao.getJournalEntryById(journalId)
            val existingLegs = ledgerDao.getLedgerEntriesByJournalId(journalId)
            val affectedAccountIds = existingLegs.map { it.accountId }.toSet()
            guardFinancedAssetVoidIfRepaymentsExist(existingJournal, existingLegs)
            // Avoid double-subtracting principal when deleting a split that was already voided.
            val shouldReverseSplitPrincipal = existingJournal != null &&
                    !existingJournal.isVoided &&
                    existingJournal.reversalOfId == null &&
                    isSplitExpenseJournal(existingJournal) &&
                    existingLegs.any { it.entryType == EntryType.DEBIT }
            if (shouldReverseSplitPrincipal) {
                reverseSplitReceivablePrincipalForLegs(existingLegs)
            }
            if (existingJournal != null &&
                !existingJournal.isVoided &&
                existingJournal.reversalOfId == null
            ) {
                reverseTaggedLoanPrincipalForLegs(existingLegs)
            }
            ledgerDao.deleteTransaction(journalId)
            syncDebtStatusesForAccountIds(affectedAccountIds)
        }
    }

    internal fun isSplitExpenseJournal(journal: JournalEntryEntity): Boolean {
        return journal.referenceNo == SPLIT_EXPENSE_REF ||
                journal.splitGrossTaxAmount != null ||
                journal.splitGrossFrictionAmount != null
    }

    private suspend fun reverseTaggedLoanPrincipalForLegs(legs: List<LedgerEntryEntity>) {
        val db = database ?: return
        val debtDao = db.debtLoanDao()
        val accDao = db.accountDao()
        for (leg in legs) {
            if (leg.entryType != EntryType.CREDIT ||
                (leg.postingTag != com.fidluc.moneymanager.data.database.entity.LedgerPostingTags.LOAN_TOP_UP &&
                        leg.postingTag != com.fidluc.moneymanager.data.database.entity.LedgerPostingTags.ASSET_FINANCED_LOAN_PRINCIPAL)
            ) continue
            val acc = accDao.getAccountById(leg.accountId) ?: continue
            if (acc.type != AccountType.LIABILITY) continue
            val debt = debtDao.getDebtLoanByAccountId(leg.accountId) ?: continue
            val adjusted = FinancialMathUtils.roundFiat(
                (debt.principalAmount - leg.amount).coerceAtLeast(0.0)
            )
            debtDao.updateDebtLoan(
                debt.copy(
                    principalAmount = adjusted,
                    updatedAt = System.currentTimeMillis()
                )
            )
        }
    }

    private suspend fun reverseSplitReceivablePrincipalForLegs(legs: List<LedgerEntryEntity>) {
        val db = database ?: return
        val debtDao = db.debtLoanDao()
        val debitLegs = legs.filter { it.entryType == EntryType.DEBIT }
        for (leg in debitLegs) {
            val debt = debtDao.getDebtLoanByAccountId(leg.accountId) ?: continue
            if (debt.debtType == DebtType.LENT_TO_OTHER) {
                val adjusted = FinancialMathUtils.roundFiat(
                    (debt.principalAmount - leg.amount).coerceAtLeast(0.0)
                )
                debtDao.updateDebtLoan(
                    debt.copy(
                        principalAmount = adjusted,
                        updatedAt = System.currentTimeMillis()
                    )
                )
            }
        }
    }

    private suspend fun syncDebtStatusesForAccountIds(accountIds: Set<Long>) {
        val debtDao = database?.debtLoanDao() ?: return
        for (accountId in accountIds) {
            val debt = debtDao.getDebtLoanByAccountId(accountId) ?: continue
            if (debt.status == DebtStatus.DEFAULTED) continue
            val liveBalance = FinancialMathUtils.roundFiat(debtDao.getOutstandingBalance(accountId))
            val targetStatus = if (kotlin.math.abs(liveBalance) <= 0.005) {
                DebtStatus.SETTLED
            } else {
                DebtStatus.ACTIVE
            }
            if (debt.status != targetStatus) {
                debtDao.updateDebtStatus(debt.id, targetStatus)
            }
        }
    }

    /**
     * Atomically update an existing expense transaction in place, preserving journal ID and all foreign references.
     */
    suspend fun updateExpense(
        journalId: Long,
        amount: Double,
        fromAccountId: Long,
        categoryAccountId: Long,
        envelopeId: Long? = null,
        description: String,
        notes: String = "",
        referenceNo: String = "",
        linkedAssetId: Long? = null,
        taxAmount: Double = 0.0,
        frictionalCost: Double = 0.0,
        taxAccountId: Long? = null,
        timestamp: Long = System.currentTimeMillis()
    ): Long = withContext(ioDispatcher) {
        updateHelper.updateExpense(
            journalId = journalId,
            amount = amount,
            fromAccountId = fromAccountId,
            categoryAccountId = categoryAccountId,
            envelopeId = envelopeId,
            description = description,
            notes = notes,
            referenceNo = referenceNo,
            linkedAssetId = linkedAssetId,
            taxAmount = taxAmount,
            frictionalCost = frictionalCost,
            taxAccountId = taxAccountId,
            timestamp = timestamp
        )
    }

    suspend fun linkJournalToParent(journalId: Long, parentJournalId: Long) =
        withContext(ioDispatcher) {
            ledgerDao.linkJournalToParent(journalId, parentJournalId)
        }

    fun observeLinkedChildJournals(parentJournalId: Long): Flow<List<JournalEntryEntity>> =
        ledgerDao.observeLinkedChildJournals(parentJournalId).distinctUntilChanged()

    /**
     * Atomically update an existing income transaction in place, preserving journal ID and all foreign references.
     */
    suspend fun updateIncome(
        journalId: Long,
        amount: Double,
        toAccountId: Long,
        categoryAccountId: Long,
        description: String,
        notes: String = "",
        referenceNo: String = "",
        taxAmount: Double = 0.0,
        taxAccountId: Long? = null,
        frictionalCost: Double = 0.0,
        timestamp: Long = System.currentTimeMillis()
    ): Long = withContext(ioDispatcher) {
        updateHelper.updateIncome(
            journalId = journalId,
            amount = amount,
            toAccountId = toAccountId,
            categoryAccountId = categoryAccountId,
            description = description,
            notes = notes,
            referenceNo = referenceNo,
            taxAmount = taxAmount,
            taxAccountId = taxAccountId,
            frictionalCost = frictionalCost,
            timestamp = timestamp
        )
    }

    /**
     * Atomically update an existing transfer transaction in place, preserving journal ID and all foreign references.
     */
    suspend fun updateTransfer(
        journalId: Long,
        amount: Double,
        fromAccountId: Long,
        toAccountId: Long,
        envelopeId: Long? = null,
        description: String = "Self Transfer",
        notes: String = "",
        timestamp: Long = System.currentTimeMillis()
    ): Long = withContext(ioDispatcher) {
        updateHelper.updateTransfer(
            journalId = journalId,
            amount = amount,
            fromAccountId = fromAccountId,
            toAccountId = toAccountId,
            envelopeId = envelopeId,
            description = description,
            notes = notes,
            timestamp = timestamp
        )
    }

    suspend fun voidTransactionsBulk(journalIds: List<Long>): BulkActionResult =
        withContext(ioDispatcher) {
            if (journalIds.isEmpty()) return@withContext BulkActionResult(0, 0)
            var affected = 0
            var skipped = 0
            for (chunk in journalIds.distinct().chunked(250)) {
                val entriesById = ledgerDao.getJournalEntriesByIds(chunk).associateBy { it.id }
                val protectedIds = (
                        ledgerDao.findTradeLinkedJournalIds(chunk) +
                                ledgerDao.findDepreciationLinkedJournalIds(chunk)
                        ).toSet()
                for (id in chunk) {
                    val entry = entriesById[id]
                    if (entry == null || entry.isVoided || entry.reversalOfId != null || id in protectedIds) {
                        skipped++
                    } else {
                        try {
                            voidTransaction(id, "Bulk Void")
                            affected++
                        } catch (_: IllegalStateException) {
                            skipped++
                        } catch (_: IllegalArgumentException) {
                            skipped++
                        }
                    }
                }
            }
            BulkActionResult(affected, skipped)
        }

    suspend fun deleteTransactionsBulk(journalIds: List<Long>): BulkActionResult =
        withContext(ioDispatcher) {
            if (journalIds.isEmpty()) return@withContext BulkActionResult(0, 0)
            var affected = 0
            var skipped = 0
            for (chunk in journalIds.distinct().chunked(250)) {
                val entriesById = ledgerDao.getJournalEntriesByIds(chunk).associateBy { it.id }
                val protectedIds = (
                        ledgerDao.findTradeLinkedJournalIds(chunk) +
                                ledgerDao.findDepreciationLinkedJournalIds(chunk)
                        ).toSet()
                for (id in chunk) {
                    val entry = entriesById[id]
                    if (entry == null || id in protectedIds) {
                        skipped++
                    } else {
                        try {
                            deleteTransaction(id)
                            affected++
                        } catch (_: IllegalStateException) {
                            skipped++
                        } catch (_: IllegalArgumentException) {
                            skipped++
                        }
                    }
                }
            }
            BulkActionResult(affected, skipped)
        }

    suspend fun recategorizeTransactionsBulk(
        journalIds: List<Long>,
        newCategoryId: Long,
        expectedType: AccountType
    ): BulkActionResult = withContext(ioDispatcher) {
        ledgerDao.recategorizeTransactionsBulk(journalIds, newCategoryId, expectedType)
    }

    suspend fun getDirectTransactionCountForCategory(categoryId: Long): Int =
        withContext(ioDispatcher) {
            ledgerDao.countDirectTransactionsForAccount(categoryId)
        }

    suspend fun reassignCategoryTransactions(
        fromCategoryId: Long,
        toCategoryId: Long
    ): Int = withContext(ioDispatcher) {
        ledgerDao.reassignCategoryTransactions(fromCategoryId, toCategoryId)
    }

    fun observeAccountSignedBalanceBefore(accountId: Long, beforeTimestamp: Long): Flow<Double> =
        analyticsDao.observeAccountSignedBalanceBefore(accountId, beforeTimestamp)
            .distinctUntilChanged()

    fun observeAccountSignedBalanceBefore(
        accountId: Long,
        beforeTimestamp: Long,
        beforeJournalId: Long
    ): Flow<Double> =
        analyticsDao.observeAccountSignedBalanceBefore(
            accountId,
            beforeTimestamp,
            beforeJournalId
        ).distinctUntilChanged()

    fun observeAccountCategorySlicesInRange(
        accountId: Long,
        startTime: Long,
        endTime: Long
    ): Flow<List<com.fidluc.moneymanager.data.database.dao.AccountCategorySliceTuple>> =
        analyticsDao.observeAccountCategorySlicesInRange(accountId, startTime, endTime)
            .distinctUntilChanged()

    fun observeAccountMonthlyFlowInRange(
        accountId: Long,
        startTime: Long,
        endTime: Long
    ): Flow<List<com.fidluc.moneymanager.data.database.dao.AccountMonthlyFlowTuple>> =
        analyticsDao.observeAccountMonthlyFlowInRange(accountId, startTime, endTime)
            .distinctUntilChanged()

    fun observeBadDebtRecoveryReinstatementDebitInRange(
        accountId: Long,
        startTime: Long,
        endTime: Long
    ): Flow<Double> =
        analyticsDao.observeBadDebtRecoveryReinstatementDebitInRange(accountId, startTime, endTime)
            .distinctUntilChanged()

    suspend fun getTransactionById(journalId: Long): JournalWithLegs? =
        withContext(ioDispatcher) {
            ledgerDao.getJournalWithLegsById(journalId)
        }

    /**
     * Records a balanced manual multi-leg journal entry (e.g. Food Dr 100, GST Dr 18, Bank Cr 118).
     * Delegates directly to [LedgerDao.insertBalancedTransaction] for atomic double-entry persistence.
     */
    suspend fun recordMultiLegJournal(
        description: String,
        timestamp: Long = System.currentTimeMillis(),
        legs: List<MultiLegInput>,
        referenceNo: String = MULTI_LEG_JOURNAL_REF
    ): Long = multiLegAndSplitDelegate.recordMultiLegJournal(
        description = description,
        timestamp = timestamp,
        legs = legs,
        referenceNo = referenceNo
    )

    /**
     * Atomically updates an existing manual multi-leg journal entry in place, preserving journalId.
     */
    suspend fun updateMultiLegJournal(
        journalId: Long,
        description: String,
        timestamp: Long,
        legs: List<MultiLegInput>,
        referenceNo: String? = null
    ) = multiLegAndSplitDelegate.updateMultiLegJournal(
        journalId = journalId,
        description = description,
        timestamp = timestamp,
        legs = legs,
        referenceNo = referenceNo
    )

    fun observeBankUncategorizedCount(): Flow<Int> =
        ledgerDao.observeBankUncategorizedCount().distinctUntilChanged()

    fun observeBankUncategorizedRows(): Flow<List<BankUncategorizedTuple>> =
        ledgerDao.observeBankUncategorizedRows().distinctUntilChanged()

    /**
     * Reclassifies only the Expense/Income suspense leg of a bank-imported transaction,
     * leaving the bank leg untouched to preserve verified closing balances.
     */
    suspend fun reclassifyBankSuspenseRow(
        journalId: Long,
        newCategoryId: Long,
        expectedType: AccountType
    ): Int = withContext(ioDispatcher) {
        runInTransaction {
            val updated = ledgerDao.updateBankSuspenseLegForJournal(
                journalId = journalId,
                newCategoryId = newCategoryId,
                expectedType = expectedType
            )
            if (updated > 0) {
                ledgerDao.touchJournalUpdatedAt(journalId, System.currentTimeMillis())
            }
            updated
        }
    }

    companion object {
        const val MULTI_LEG_JOURNAL_REF = "MULTI_LEG"
        const val SPLIT_EXPENSE_REF = "SPLIT_EXPENSE"
    }
}

data class MultiLegInput(
    val accountId: Long,
    val entryType: EntryType,
    val amount: Double,
    val notes: String = ""
)
