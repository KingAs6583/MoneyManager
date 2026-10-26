package com.fidluc.moneymanager.data.repository

import com.fidluc.moneymanager.data.database.dao.LedgerDao
import com.fidluc.moneymanager.data.database.entity.EnvelopeTransactionEntity
import com.fidluc.moneymanager.data.database.entity.JournalEntryEntity
import com.fidluc.moneymanager.data.database.entity.LedgerEntryEntity
import com.fidluc.moneymanager.data.database.model.CategorySpendingTuple
import com.fidluc.moneymanager.data.database.model.DailyCashFlowTuple
import com.fidluc.moneymanager.data.database.model.EntryType
import com.fidluc.moneymanager.data.database.model.JournalWithLegs
import com.fidluc.moneymanager.data.database.model.SourceType
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

/**
 * High-performance, clean repository for financial transactions.
 * Translates intuitive single-entry UI operations (Expense, Income, Contra Transfer)
 * into strict, atomic double-entry ledger legs and virtual envelope adjustments.
 */
class TransactionRepository(
    private val ledgerDao: LedgerDao,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {

    fun observeRecentTransactions(limit: Int = 50, offset: Int = 0): Flow<List<JournalWithLegs>> =
        ledgerDao.observeRecentTransactions(limit, offset)

    fun observeTransactionsForAccount(accountId: Long, limit: Int = 50, offset: Int = 0): Flow<List<JournalWithLegs>> =
        ledgerDao.observeTransactionsForAccount(accountId, limit, offset)

    fun observeTransactionsForAccounts(
        accountIds: List<Long>,
        limit: Int = 100,
        offset: Int = 0
    ): Flow<List<JournalWithLegs>> =
        if (accountIds.isEmpty()) kotlinx.coroutines.flow.flowOf(emptyList())
        else ledgerDao.observeTransactionsForAccounts(accountIds, limit, offset)

    fun observeTransactionsForAccountInRange(
        accountId: Long,
        startTime: Long,
        endTime: Long,
        limit: Int = 100,
        offset: Int = 0
    ): Flow<List<JournalWithLegs>> =
        ledgerDao.observeTransactionsForAccountInRange(accountId, startTime, endTime, limit, offset)

    fun observeAccountLegTotalInRange(
        accountId: Long,
        entryType: EntryType,
        startTime: Long,
        endTime: Long
    ): Flow<Double> =
        ledgerDao.observeAccountLegTotalInRange(accountId, entryType, startTime, endTime)

    fun observeTransactionById(journalId: Long): Flow<JournalWithLegs?> =
        ledgerDao.observeJournalWithLegs(journalId)

    fun searchTransactions(query: String, limit: Int = 50): Flow<List<JournalWithLegs>> =
        ledgerDao.searchTransactions(query, limit)

    fun observeTransactionCount(): Flow<Int> = ledgerDao.observeTransactionCount()

    fun observeCategorySpendingBetween(startTime: Long, endTime: Long): Flow<List<CategorySpendingTuple>> =
        ledgerDao.observeCategorySpendingBetween(startTime, endTime)

    fun observeCategoryIncomeBetween(startTime: Long, endTime: Long): Flow<List<CategorySpendingTuple>> =
        ledgerDao.observeCategoryIncomeBetween(startTime, endTime)

    fun observeTransactionsForDateRange(startTime: Long, endTime: Long): Flow<List<JournalWithLegs>> =
        ledgerDao.observeTransactionsForDateRange(startTime, endTime)

    suspend fun getTransactionsForDateRange(startTime: Long, endTime: Long): List<JournalWithLegs> =
        withContext(ioDispatcher) {
            ledgerDao.getTransactionsForDateRangeSync(startTime, endTime)
        }

    fun observeDailyCashFlowBetween(startTime: Long, endTime: Long): Flow<List<DailyCashFlowTuple>> =
        ledgerDao.observeDailyCashFlowBetween(startTime, endTime)

    fun observeTransactionsForAsset(assetId: Long): Flow<List<JournalWithLegs>> =
        ledgerDao.observeTransactionsForAsset(assetId)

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
        timestamp: Long = System.currentTimeMillis()
    ): Long = withContext(ioDispatcher) {
        require(amount > 0.0) { "Expense amount must be positive: $amount" }

        val journal = JournalEntryEntity(
            timestamp = timestamp,
            description = description.trim(),
            referenceNo = referenceNo.trim(),
            sourceType = SourceType.MANUAL,
            linkedAssetId = linkedAssetId,
            taxAmount = taxAmount,
            frictionalCost = frictionalCost
        )

        val legs = listOf(
            LedgerEntryEntity(
                journalId = 0,
                accountId = categoryAccountId,
                envelopeId = envelopeId,
                amount = amount,
                entryType = EntryType.DEBIT,
                notes = notes
            ),
            LedgerEntryEntity(journalId = 0, accountId = fromAccountId, amount = amount, entryType = EntryType.CREDIT, notes = notes)
        )

        val envelopeAllocations = if (envelopeId != null) {
            listOf(
                EnvelopeTransactionEntity(
                    envelopeId = envelopeId,
                    amount = -amount,
                    timestamp = timestamp,
                    notes = description.trim()
                )
            )
        } else {
            emptyList()
        }

        ledgerDao.insertBalancedTransaction(journal, legs, envelopeAllocations)
    }

    /**
     * Record income received:
     * - Debit: Receiving Asset Account (Bank, Cash)
     * - Credit: Income Category Account (Salary, Interest, Dividend)
     */
    suspend fun recordIncome(
        amount: Double,
        toAccountId: Long,
        categoryAccountId: Long,
        description: String,
        notes: String = "",
        referenceNo: String = "",
        timestamp: Long = System.currentTimeMillis()
    ): Long = withContext(ioDispatcher) {
        require(amount > 0.0) { "Income amount must be positive: $amount" }

        val journal = JournalEntryEntity(
            timestamp = timestamp,
            description = description.trim(),
            referenceNo = referenceNo.trim(),
            sourceType = SourceType.MANUAL
        )

        val legs = listOf(
            LedgerEntryEntity(journalId = 0, accountId = toAccountId, amount = amount, entryType = EntryType.DEBIT, notes = notes),
            LedgerEntryEntity(journalId = 0, accountId = categoryAccountId, amount = amount, entryType = EntryType.CREDIT, notes = notes)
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
        timestamp: Long = System.currentTimeMillis()
    ): Long = withContext(ioDispatcher) {
        require(amount > 0.0) { "Income amount must be positive: $amount" }

        val journal = JournalEntryEntity(
            timestamp = timestamp,
            description = description.trim(),
            sourceType = SourceType.MANUAL
        )

        val legs = listOf(
            LedgerEntryEntity(
                journalId = 0,
                accountId = toAccountId,
                amount = amount,
                entryType = EntryType.DEBIT,
                notes = notes
            ),
            LedgerEntryEntity(
                journalId = 0,
                accountId = categoryAccountId,
                amount = amount,
                entryType = EntryType.CREDIT,
                notes = notes
            )
        )

        val envAllocations =
            allocations.filter { it.second > 0.0 }.map { (envelopeId, allocatedAmt) ->
                EnvelopeTransactionEntity(
                    envelopeId = envelopeId,
                    journalEntryId = null,
                    amount = allocatedAmt,
                    timestamp = timestamp,
                    notes = "Auto-allocation: ${description.ifBlank { "Income" }}"
                )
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
        description: String = "Self Transfer",
        notes: String = "",
        timestamp: Long = System.currentTimeMillis()
    ): Long = withContext(ioDispatcher) {
        require(amount > 0.0) { "Transfer amount must be positive: $amount" }
        require(fromAccountId != toAccountId) { "Source and destination accounts must be distinct." }

        val journal = JournalEntryEntity(
            timestamp = timestamp,
            description = description.trim(),
            sourceType = SourceType.MANUAL
        )

        val legs = listOf(
            LedgerEntryEntity(journalId = 0, accountId = toAccountId, amount = amount, entryType = EntryType.DEBIT, notes = notes),
            LedgerEntryEntity(journalId = 0, accountId = fromAccountId, amount = amount, entryType = EntryType.CREDIT, notes = notes)
        )

        ledgerDao.insertBalancedTransaction(journal, legs)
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
        timestamp: Long = System.currentTimeMillis()
    ): Long = withContext(ioDispatcher) {
        if (amount <= 0.0) return@withContext 0L

        val journal = JournalEntryEntity(
            timestamp = timestamp,
            description = "Opening Balance: $accountName",
            sourceType = SourceType.MANUAL
        )

        val legs = listOf(
            LedgerEntryEntity(journalId = 0, accountId = accountId, amount = amount, entryType = EntryType.DEBIT, notes = "Initial opening balance"),
            LedgerEntryEntity(journalId = 0, accountId = openingEquityAccountId, amount = amount, entryType = EntryType.CREDIT, notes = "Opening balance equity credit")
        )

        ledgerDao.insertBalancedTransaction(journal, legs)
    }

    /**
     * Formal void / reversal of an existing transaction for audit compliance.
     */
    suspend fun voidTransaction(journalId: Long, reason: String): Long = withContext(ioDispatcher) {
        ledgerDao.voidTransaction(journalId, reason)
    }

    /**
     * Hard delete of an existing transaction with atomic cascade to legs and envelope allocations.
     */
    suspend fun deleteTransaction(journalId: Long) = withContext(ioDispatcher) {
        ledgerDao.deleteTransaction(journalId)
    }

    /**
     * Update an existing expense transaction by deleting the old entry and inserting updated balanced legs.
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
        timestamp: Long = System.currentTimeMillis()
    ): Long = withContext(ioDispatcher) {
        ledgerDao.deleteTransaction(journalId)
        recordExpense(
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
            timestamp = timestamp
        )
    }

    /**
     * Update an existing income transaction by deleting the old entry and inserting updated balanced legs.
     */
    suspend fun updateIncome(
        journalId: Long,
        amount: Double,
        toAccountId: Long,
        categoryAccountId: Long,
        description: String,
        notes: String = "",
        referenceNo: String = "",
        timestamp: Long = System.currentTimeMillis()
    ): Long = withContext(ioDispatcher) {
        ledgerDao.deleteTransaction(journalId)
        recordIncome(
            amount = amount,
            toAccountId = toAccountId,
            categoryAccountId = categoryAccountId,
            description = description,
            notes = notes,
            referenceNo = referenceNo,
            timestamp = timestamp
        )
    }

    /**
     * Update an existing transfer transaction by deleting the old entry and inserting updated balanced legs.
     */
    suspend fun updateTransfer(
        journalId: Long,
        amount: Double,
        fromAccountId: Long,
        toAccountId: Long,
        description: String = "Self Transfer",
        notes: String = "",
        timestamp: Long = System.currentTimeMillis()
    ): Long = withContext(ioDispatcher) {
        ledgerDao.deleteTransaction(journalId)
        recordTransfer(
            amount = amount,
            fromAccountId = fromAccountId,
            toAccountId = toAccountId,
            description = description,
            notes = notes,
            timestamp = timestamp
        )
    }
}
