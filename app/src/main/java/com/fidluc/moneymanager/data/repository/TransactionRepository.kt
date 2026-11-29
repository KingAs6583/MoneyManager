package com.fidluc.moneymanager.data.repository

import com.fidluc.moneymanager.core.utils.FinancialMathUtils
import com.fidluc.moneymanager.core.utils.toSentenceCase
import com.fidluc.moneymanager.core.utils.toStandardizedName
import com.fidluc.moneymanager.data.database.dao.AccountDao
import com.fidluc.moneymanager.data.database.dao.InvestmentDao
import com.fidluc.moneymanager.data.database.dao.InvestmentTradeDao
import com.fidluc.moneymanager.data.database.dao.LedgerDao
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.EnvelopeTransactionEntity
import com.fidluc.moneymanager.data.database.entity.JournalEntryEntity
import com.fidluc.moneymanager.data.database.entity.LedgerEntryEntity
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.CategorySpendingTuple
import com.fidluc.moneymanager.data.database.model.DailyCashFlowTuple
import com.fidluc.moneymanager.data.database.model.EntryType
import com.fidluc.moneymanager.data.database.model.JournalWithLegs
import com.fidluc.moneymanager.data.database.model.MonthlyAggregationTuple
import com.fidluc.moneymanager.data.database.model.PrepaidTaxTotalsTuple
import com.fidluc.moneymanager.data.database.model.SourceType
import com.fidluc.moneymanager.data.database.model.TradeStatus
import com.fidluc.moneymanager.data.database.model.TradeType
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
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

    fun observeTransactionCount(): Flow<Int> =
        try {
            ledgerDao.observeTransactionCount().catch { emit(0) }
        } catch (_: Exception) {
            flowOf(0)
        }

    fun observeCategorySpendingBetween(startTime: Long, endTime: Long): Flow<List<CategorySpendingTuple>> =
        ledgerDao.observeCategorySpendingBetween(startTime, endTime)

    fun observeCategoryIncomeBetween(startTime: Long, endTime: Long): Flow<List<CategorySpendingTuple>> =
        ledgerDao.observeCategoryIncomeBetween(startTime, endTime)

    fun observeMonthlySpendingBetween(
        startTime: Long,
        endTime: Long
    ): Flow<List<MonthlyAggregationTuple>> =
        ledgerDao.observeMonthlySpendingBetween(startTime, endTime)

    fun observeMonthlyIncomeBetween(
        startTime: Long,
        endTime: Long
    ): Flow<List<MonthlyAggregationTuple>> =
        ledgerDao.observeMonthlyIncomeBetween(startTime, endTime)

    fun observePrepaidTaxTotalsBetween(
        startTime: Long,
        endTime: Long
    ): Flow<PrepaidTaxTotalsTuple> =
        ledgerDao.observePrepaidTaxTotalsBetween(startTime, endTime)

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
        taxAccountId: Long? = null,
        timestamp: Long = System.currentTimeMillis()
    ): Long = withContext(ioDispatcher) {
        require(amount > 0.0) { "Expense amount must be positive: $amount" }
        val grossTotal = FinancialMathUtils.roundFiat(amount + taxAmount + frictionalCost)
        val sanitizedDesc = description.toSentenceCase().ifBlank { "Expense" }
        val sanitizedNotes = notes.trim()
        val sanitizedRefNo = referenceNo.trim()

        val journal = JournalEntryEntity(
            timestamp = timestamp,
            description = sanitizedDesc,
            referenceNo = sanitizedRefNo,
            sourceType = SourceType.MANUAL,
            linkedAssetId = linkedAssetId,
            taxAmount = taxAmount,
            frictionalCost = frictionalCost
        )

        val legs = buildExpenseLegs(
            journalId = 0L,
            amount = amount,
            grossTotal = grossTotal,
            fromAccountId = fromAccountId,
            categoryAccountId = categoryAccountId,
            envelopeId = envelopeId,
            sanitizedNotes = sanitizedNotes,
            taxAmount = taxAmount,
            frictionalCost = frictionalCost,
            taxAccountId = taxAccountId
        )

        val envelopeAllocations = if (envelopeId != null) {
            listOf(
                EnvelopeTransactionEntity(
                    envelopeId = envelopeId,
                    amount = -grossTotal,
                    timestamp = timestamp,
                    notes = sanitizedDesc
                )
            )
        } else {
            emptyList()
        }

        ledgerDao.insertBalancedTransaction(journal, legs, envelopeAllocations)
    }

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
        require(amount > 0.0) { "Income amount must be positive: $amount" }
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
                ?: accountDao?.getAccountById(9L)?.id
                ?: accountDao?.getAccountByName("Tax Withholding / Receivable")?.id
                ?: accountDao?.getAccountByName("TDS Receivable")?.id
                ?: accountDao?.getAccountByName("Tax Deducted at Source (TDS)")?.id
                ?: accountDao?.insertAccount(
                    AccountEntity(
                        name = "Tax Withholding / Receivable",
                        type = AccountType.ASSET,
                        subType = AccountSubType.RECEIVABLE
                    )
                )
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
            val feeAccountId = com.fidluc.moneymanager.data.database.dao.SystemAccountResolver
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
        timestamp: Long = System.currentTimeMillis()
    ): Long = withContext(ioDispatcher) {
        require(amount > 0.0) { "Income amount must be positive: $amount" }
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
                ?: accountDao?.getAccountById(9L)?.id
                ?: accountDao?.getAccountByName("Tax Withholding / Receivable")?.id
                ?: accountDao?.getAccountByName("TDS Receivable")?.id
                ?: accountDao?.getAccountByName("Tax Deducted at Source (TDS)")?.id
                ?: accountDao?.insertAccount(
                    AccountEntity(
                        name = "Tax Withholding / Receivable",
                        type = AccountType.ASSET,
                        subType = AccountSubType.RECEIVABLE
                    )
                )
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
            val feeAccountId = com.fidluc.moneymanager.data.database.dao.SystemAccountResolver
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

        val envAllocations = allocations.mapNotNull { (envelopeId, allocatedAmt) ->
            if (allocatedAmt > 0.0) {
                EnvelopeTransactionEntity(
                    envelopeId = envelopeId,
                    journalEntryId = null,
                    amount = allocatedAmt,
                    timestamp = timestamp,
                    notes = "Auto-allocation: $sanitizedDesc"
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
        require(amount > 0.0) { "Transfer amount must be positive: $amount" }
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
                amount = amount,
                entryType = EntryType.DEBIT,
                notes = sanitizedNotes
            ),
            LedgerEntryEntity(
                journalId = 0,
                accountId = fromAccountId,
                envelopeId = envelopeId,
                amount = amount,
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
        if (amount <= 0.0) return@withContext 0L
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
                    amount = amount,
                    entryType = EntryType.DEBIT,
                    notes = "Opening balance equity debit for liability"
                ),
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = accountId,
                    amount = amount,
                    entryType = EntryType.CREDIT,
                    notes = "Initial opening liability balance"
                )
            )
        } else {
            listOf(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = accountId,
                    amount = amount,
                    entryType = EntryType.DEBIT,
                    notes = "Initial opening asset balance"
                ),
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = openingEquityAccountId,
                    amount = amount,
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
        val existing = ledgerDao.getOpeningBalanceTransactionForAccount(accountId)
        if (existing != null) {
            if (amount <= 0.0) {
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
                            amount = amount,
                            entryType = EntryType.DEBIT,
                            notes = "Opening balance equity debit for liability"
                        ),
                        LedgerEntryEntity(
                            journalId = existing.journal.id,
                            accountId = accountId,
                            amount = amount,
                            entryType = EntryType.CREDIT,
                            notes = "Initial opening liability balance"
                        )
                    )
                } else {
                    listOf(
                        LedgerEntryEntity(
                            journalId = existing.journal.id,
                            accountId = accountId,
                            amount = amount,
                            entryType = EntryType.DEBIT,
                            notes = "Initial opening asset balance"
                        ),
                        LedgerEntryEntity(
                            journalId = existing.journal.id,
                            accountId = targetEquityId,
                            amount = amount,
                            entryType = EntryType.CREDIT,
                            notes = "Opening balance equity credit"
                        )
                    )
                }
                ledgerDao.updateBalancedTransaction(existing.journal.id, journal, legs, emptyList())
            }
        } else if (amount > 0.0) {
            recordOpeningBalance(
                amount = amount,
                accountId = accountId,
                openingEquityAccountId = openingEquityAccountId,
                accountName = accountName,
                accountType = accountType
            )
        }
    }

    /**
     * Formal void / reversal of an existing transaction for audit compliance.
     */
    suspend fun voidTransaction(journalId: Long, reason: String): Long = withContext(ioDispatcher) {
        val trade = investmentTradeDao?.getTradeByJournalId(journalId)
        if (trade != null) {
            val position = investmentDao?.getPositionBySymbolAndAccount(
                trade.symbol,
                trade.accountId,
                trade.intentTag
            )
            if (position != null) {
                if (trade.tradeType == TradeType.BUY) {
                    val newQty = (position.quantity - trade.quantity).coerceAtLeast(0.0)
                    if (newQty <= 0.0) {
                        investmentDao.deletePosition(position)
                    } else {
                        investmentDao.updatePosition(position.copy(quantity = newQty))
                    }
                } else if (trade.tradeType == TradeType.SELL) {
                    val newQty = position.quantity + trade.quantity
                    investmentDao.updatePosition(position.copy(quantity = newQty))
                }
            }
            investmentTradeDao.updateTrade(trade.copy(tradeStatus = TradeStatus.CANCELLED))
        }
        ledgerDao.voidTransaction(journalId, reason)
    }

    /**
     * Hard delete of an existing transaction with atomic cascade to legs and envelope allocations.
     */
    suspend fun deleteTransaction(journalId: Long) = withContext(ioDispatcher) {
        ledgerDao.deleteTransaction(journalId)
    }

    /**
     * Atomically update an existing expense transaction in place, preserving journal ID and all foreign references.
     */
    private suspend fun buildExpenseLegs(
        journalId: Long,
        amount: Double,
        grossTotal: Double,
        fromAccountId: Long,
        categoryAccountId: Long,
        envelopeId: Long?,
        sanitizedNotes: String,
        taxAmount: Double,
        frictionalCost: Double,
        taxAccountId: Long?
    ): List<LedgerEntryEntity> {
        if (taxAccountId != null && taxAmount > 0.0) {
            val list = mutableListOf(
                LedgerEntryEntity(
                    journalId = journalId,
                    accountId = categoryAccountId,
                    envelopeId = envelopeId,
                    amount = amount,
                    entryType = EntryType.DEBIT,
                    notes = sanitizedNotes
                ),
                LedgerEntryEntity(
                    journalId = journalId,
                    accountId = taxAccountId,
                    amount = taxAmount,
                    entryType = EntryType.DEBIT,
                    notes = "Tax split"
                )
            )
            if (frictionalCost > 0.0 && accountDao != null) {
                val feeAccountId = com.fidluc.moneymanager.data.database.dao.SystemAccountResolver
                    .getOrCreateBankingChargesAccountId(accountDao)
                list.add(
                    LedgerEntryEntity(
                        journalId = journalId,
                        accountId = feeAccountId,
                        amount = frictionalCost,
                        entryType = EntryType.DEBIT,
                        notes = "Transaction / Banking Sunk Fee"
                    )
                )
            }
            val totalDebits = FinancialMathUtils.roundFiat(list.sumOf { it.amount })
            list.add(
                LedgerEntryEntity(
                    journalId = journalId,
                    accountId = fromAccountId,
                    amount = totalDebits,
                    entryType = EntryType.CREDIT,
                    notes = sanitizedNotes
                )
            )
            return list
        }
        return listOf(
            LedgerEntryEntity(
                journalId = journalId,
                accountId = categoryAccountId,
                envelopeId = envelopeId,
                amount = grossTotal,
                entryType = EntryType.DEBIT,
                notes = sanitizedNotes
            ),
            LedgerEntryEntity(
                journalId = journalId,
                accountId = fromAccountId,
                amount = grossTotal,
                entryType = EntryType.CREDIT,
                notes = sanitizedNotes
            )
        )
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
        require(amount > 0.0) { "Expense amount must be positive: $amount" }
        val grossTotal = FinancialMathUtils.roundFiat(amount + taxAmount + frictionalCost)
        val sanitizedDesc = description.toSentenceCase().ifBlank { "Expense" }
        val sanitizedNotes = notes.trim()
        val sanitizedRefNo = referenceNo.trim()

        val existingJournal = ledgerDao.getJournalEntryById(journalId)
        val journal = JournalEntryEntity(
            id = journalId,
            timestamp = timestamp,
            description = sanitizedDesc,
            referenceNo = sanitizedRefNo,
            sourceType = existingJournal?.sourceType ?: SourceType.MANUAL,
            isVoided = existingJournal?.isVoided ?: false,
            linkedAssetId = linkedAssetId,
            taxAmount = taxAmount,
            frictionalCost = frictionalCost
        )

        val legs = buildExpenseLegs(
            journalId = journalId,
            amount = amount,
            grossTotal = grossTotal,
            fromAccountId = fromAccountId,
            categoryAccountId = categoryAccountId,
            envelopeId = envelopeId,
            sanitizedNotes = sanitizedNotes,
            taxAmount = taxAmount,
            frictionalCost = frictionalCost,
            taxAccountId = taxAccountId
        )

        val envelopeAllocations = if (envelopeId != null) {
            listOf(
                EnvelopeTransactionEntity(
                    envelopeId = envelopeId,
                    journalEntryId = journalId,
                    amount = -grossTotal,
                    timestamp = timestamp,
                    notes = sanitizedDesc
                )
            )
        } else {
            emptyList()
        }

        ledgerDao.updateBalancedTransaction(journalId, journal, legs, envelopeAllocations)
        journalId
    }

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
        frictionalCost: Double = 0.0,
        timestamp: Long = System.currentTimeMillis()
    ): Long = withContext(ioDispatcher) {
        require(amount > 0.0) { "Income amount must be positive: $amount" }
        val roundedGross = FinancialMathUtils.roundFiat(amount)
        val roundedTax = FinancialMathUtils.roundFiat(taxAmount)
        val roundedFriction = FinancialMathUtils.roundFiat(frictionalCost)
        val netDeposit = FinancialMathUtils.roundFiat(roundedGross - roundedTax - roundedFriction)
        require(netDeposit > 0.0) { "Net deposit after deductions must be positive: $netDeposit" }

        val sanitizedDesc = description.toSentenceCase().ifBlank { "Income" }
        val sanitizedNotes = notes.trim()
        val sanitizedRefNo = referenceNo.trim()

        val existingJournal = ledgerDao.getJournalEntryById(journalId)
        val journal = JournalEntryEntity(
            id = journalId,
            timestamp = timestamp,
            description = sanitizedDesc,
            referenceNo = sanitizedRefNo,
            sourceType = existingJournal?.sourceType ?: SourceType.MANUAL,
            isVoided = existingJournal?.isVoided ?: false,
            taxAmount = roundedTax,
            frictionalCost = roundedFriction
        )

        val legs = mutableListOf<LedgerEntryEntity>()
        legs.add(
            LedgerEntryEntity(
                journalId = journalId,
                accountId = toAccountId,
                amount = netDeposit,
                entryType = EntryType.DEBIT,
                notes = sanitizedNotes
            )
        )

        if (roundedTax > 0.0 && accountDao != null) {
            val tdsAccountId = com.fidluc.moneymanager.data.database.dao.SystemAccountResolver
                .getOrCreateTdsReceivableAccountId(accountDao)
            legs.add(
                LedgerEntryEntity(
                    journalId = journalId,
                    accountId = tdsAccountId,
                    amount = roundedTax,
                    entryType = EntryType.DEBIT,
                    notes = "TDS / Advance Tax Withholding"
                )
            )
        }

        if (roundedFriction > 0.0 && accountDao != null) {
            val feeAccountId = com.fidluc.moneymanager.data.database.dao.SystemAccountResolver
                .getOrCreateBankingChargesAccountId(accountDao)
            legs.add(
                LedgerEntryEntity(
                    journalId = journalId,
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
                journalId = journalId,
                accountId = categoryAccountId,
                amount = grossCredit,
                entryType = EntryType.CREDIT,
                notes = sanitizedNotes
            )
        )

        val existingAllocations = ledgerDao.getEnvelopeTransactionsByJournalId(journalId)
        ledgerDao.updateBalancedTransaction(journalId, journal, legs, existingAllocations)
        journalId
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
        require(amount > 0.0) { "Transfer amount must be positive: $amount" }
        require(fromAccountId != toAccountId) { "Source and destination accounts must be distinct." }

        val sanitizedDesc = description.toSentenceCase().ifBlank { "Self Transfer" }
        val sanitizedNotes = notes.trim()

        val existingJournal = ledgerDao.getJournalEntryById(journalId)
        val journal = JournalEntryEntity(
            id = journalId,
            timestamp = timestamp,
            description = sanitizedDesc,
            sourceType = existingJournal?.sourceType ?: SourceType.MANUAL,
            isVoided = existingJournal?.isVoided ?: false
        )

        val legs = listOf(
            LedgerEntryEntity(
                journalId = journalId,
                accountId = toAccountId,
                envelopeId = envelopeId,
                amount = amount,
                entryType = EntryType.DEBIT,
                notes = sanitizedNotes
            ),
            LedgerEntryEntity(
                journalId = journalId,
                accountId = fromAccountId,
                envelopeId = envelopeId,
                amount = amount,
                entryType = EntryType.CREDIT,
                notes = sanitizedNotes
            )
        )

        val existingAllocations = ledgerDao.getEnvelopeTransactionsByJournalId(journalId)
        ledgerDao.updateBalancedTransaction(journalId, journal, legs, existingAllocations)
        journalId
    }
}
