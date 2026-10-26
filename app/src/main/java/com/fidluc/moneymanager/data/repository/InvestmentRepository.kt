package com.fidluc.moneymanager.data.repository

import com.fidluc.moneymanager.data.database.dao.AccountDao
import com.fidluc.moneymanager.data.database.dao.InvestmentDao
import com.fidluc.moneymanager.data.database.dao.LedgerDao
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.CorporateActionEntity
import com.fidluc.moneymanager.data.database.entity.InvestmentPositionEntity
import com.fidluc.moneymanager.data.database.entity.JournalEntryEntity
import com.fidluc.moneymanager.data.database.entity.LedgerEntryEntity
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.EntryType
import com.fidluc.moneymanager.data.database.model.IntentTag
import com.fidluc.moneymanager.data.database.model.SourceType
import com.fidluc.moneymanager.data.database.dao.InvestmentTradeDao
import com.fidluc.moneymanager.data.database.entity.InvestmentTradeEntity
import com.fidluc.moneymanager.data.database.model.AggregatedHolding
import com.fidluc.moneymanager.data.database.model.BrokerLotBadge
import com.fidluc.moneymanager.data.database.model.TradeStatus
import com.fidluc.moneymanager.data.database.model.TradeType
import com.fidluc.moneymanager.core.utils.FinancialMathUtils
import com.fidluc.moneymanager.core.utils.TradingChargesCalculator
import com.fidluc.moneymanager.core.utils.toStandardizedName
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/**
 * Repository for investment positions with dual-intent isolation (LONG_TERM vs TRADING),
 * trade execution with itemized charges, and corporate actions.
 */
class InvestmentRepository(
    private val investmentDao: InvestmentDao,
    private val investmentTradeDao: InvestmentTradeDao? = null,
    private val ledgerDao: LedgerDao? = null,
    private val accountDao: AccountDao? = null,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {

    fun observeAllPositions(): Flow<List<InvestmentPositionEntity>> =
        investmentDao.observeAllPositions()

    fun observePositionsByIntent(intentTag: IntentTag): Flow<List<InvestmentPositionEntity>> =
        investmentDao.observePositionsByIntent(intentTag)

    fun observeTotalPortfolioValue(accountId: Long? = null): Flow<Double> =
        if (accountId == null) investmentDao.observeTotalPortfolioValue()
        else investmentDao.observeTotalPortfolioValueByAccount(accountId)

    fun observeTotalInvestedAmount(accountId: Long? = null): Flow<Double> =
        if (accountId == null) investmentDao.observeTotalInvestedAmount()
        else investmentDao.observeTotalInvestedAmountByAccount(accountId)

    fun observeTotalUnrealizedPnl(accountId: Long? = null): Flow<Double> =
        if (accountId == null) investmentDao.observeTotalUnrealizedPnl()
        else investmentDao.observeTotalUnrealizedPnlByAccount(accountId)

    fun observeCorporateActions(positionId: Long): Flow<List<CorporateActionEntity>> =
        investmentDao.observeCorporateActions(positionId)

    fun observeTrades(accountId: Long? = null): Flow<List<InvestmentTradeEntity>> =
        if (accountId == null) investmentTradeDao?.observeAllTrades() ?: flowOf(emptyList())
        else investmentTradeDao?.observeTradesByAccount(accountId) ?: flowOf(emptyList())

    fun observeSwingTrades(
        accountId: Long? = null,
        tradeStatus: TradeStatus? = null
    ): Flow<List<InvestmentTradeEntity>> =
        if (accountId == null) investmentTradeDao?.observeSwingTrades(tradeStatus) ?: flowOf(
            emptyList()
        )
        else investmentTradeDao?.observeSwingTradesByAccount(accountId, tradeStatus) ?: flowOf(
            emptyList()
        )

    fun observeSwingRealizedNetPnl(accountId: Long? = null): Flow<Double> =
        if (accountId == null) investmentTradeDao?.observeTotalRealizedNetPnl() ?: flowOf(0.0)
        else investmentTradeDao?.observeTotalRealizedNetPnlByAccount(accountId) ?: flowOf(0.0)

    fun observeTotalChargesPaid(accountId: Long? = null): Flow<Double> =
        if (accountId == null) investmentTradeDao?.observeTotalChargesPaid() ?: flowOf(0.0)
        else investmentTradeDao?.observeTotalChargesPaidByAccount(accountId) ?: flowOf(0.0)

    fun observeWinningTradesCount(): Flow<Int> =
        investmentTradeDao?.observeWinningTradesCount() ?: flowOf(0)

    fun observeLosingTradesCount(): Flow<Int> =
        investmentTradeDao?.observeLosingTradesCount() ?: flowOf(0)

    fun observeOpenSwingTradesCount(): Flow<Int> =
        investmentTradeDao?.observeOpenSwingTradesCount() ?: flowOf(0)

    /**
     * Aggregates identical stock holdings across multiple Demat accounts with weighted average buy price
     * and broker lot badges.
     */
    fun observeAggregatedHoldings(
        brokerAccountId: Long? = null,
        assetType: String = "EQUITY"
    ): Flow<List<AggregatedHolding>> {
        val positionsFlow = if (brokerAccountId == null) {
            investmentDao.observePositionsByAssetType(assetType, IntentTag.LONG_TERM)
        } else {
            investmentDao.observePositionsByAccountAndAssetType(
                brokerAccountId,
                assetType,
                IntentTag.LONG_TERM
            )
        }
        val accountsFlow = accountDao?.observeAllActiveAccounts() ?: flowOf(emptyList())

        return combine(positionsFlow, accountsFlow) { positions, accounts ->
            val accountNameMap = accounts.associate { it.id to it.name }
            positions.groupBy { it.symbol.trim().uppercase() }
                .map { (symbol, scripPositions) ->
                    val totalQty = scripPositions.sumOf { it.quantity }
                    val totalCost = scripPositions.sumOf { it.quantity * it.averageBuyPrice }
                    val weightedAvg = if (totalQty > 0.0) totalCost / totalQty else 0.0
                    val currentPrice = scripPositions.maxOfOrNull { it.currentPrice } ?: weightedAvg
                    val currentMarketValue = totalQty * currentPrice
                    val unrealizedPnl = currentMarketValue - totalCost
                    val returnPct =
                        if (totalCost > 0.0) (unrealizedPnl / totalCost) * 100.0 else 0.0

                    val badges = scripPositions.map { pos ->
                        BrokerLotBadge(
                            accountId = pos.accountId,
                            brokerName = accountNameMap[pos.accountId]
                                ?: "Broker #${pos.accountId}",
                            quantity = pos.quantity,
                            averageBuyPrice = pos.averageBuyPrice
                        )
                    }

                    AggregatedHolding(
                        symbol = symbol,
                        name = scripPositions.firstOrNull()?.name ?: symbol,
                        assetType = assetType,
                        totalQuantity = FinancialMathUtils.roundTo(totalQty, 4),
                        weightedAveragePrice = FinancialMathUtils.roundTo(weightedAvg, 2),
                        currentPrice = FinancialMathUtils.roundTo(currentPrice, 2),
                        totalInvestedAmount = FinancialMathUtils.roundTo(totalCost, 2),
                        currentMarketValue = FinancialMathUtils.roundTo(currentMarketValue, 2),
                        unrealizedPnl = FinancialMathUtils.roundTo(unrealizedPnl, 2),
                        returnPercentage = FinancialMathUtils.roundTo(returnPct, 2),
                        brokerBadges = badges
                    )
                }.sortedByDescending { it.currentMarketValue }
        }
    }

    suspend fun addPosition(
        accountId: Long,
        symbol: String,
        name: String,
        assetType: String = "EQUITY",
        intentTag: IntentTag = IntentTag.LONG_TERM,
        quantity: Double,
        averageBuyPrice: Double,
        currentPrice: Double,
        currency: String = "INR",
        notes: String = ""
    ): Long = withContext(ioDispatcher) {
        val unrealizedPnl = (currentPrice - averageBuyPrice) * quantity
        investmentDao.insertPosition(
            InvestmentPositionEntity(
                accountId = accountId,
                symbol = symbol.trim().uppercase(),
                name = name.toStandardizedName(),
                assetType = assetType,
                intentTag = intentTag,
                quantity = quantity,
                averageBuyPrice = averageBuyPrice,
                currentPrice = currentPrice,
                unrealizedPnl = unrealizedPnl,
                currency = currency,
                notes = notes
            )
        )
    }

    suspend fun updatePrice(positionId: Long, newPrice: Double) = withContext(ioDispatcher) {
        val pos = investmentDao.getPositionById(positionId) ?: return@withContext
        val updatedPnl = (newPrice - pos.averageBuyPrice) * pos.quantity
        investmentDao.updatePosition(pos.copy(currentPrice = newPrice, unrealizedPnl = updatedPnl, updatedAt = System.currentTimeMillis()))
    }

    suspend fun recordCorporateAction(action: CorporateActionEntity): Long = withContext(ioDispatcher) {
        investmentDao.insertCorporateAction(action)
    }

    /**
     * Buy a security from a Brokerage Cash Wallet, deducting commissions and STT/taxes,
     * posting balanced double-entry ledger legs, and updating weighted average cost basis.
     */
    suspend fun buySecurityFromBrokerageWallet(
        brokerageAccountId: Long,
        symbol: String,
        name: String,
        assetType: String = "EQUITY",
        intentTag: IntentTag = IntentTag.LONG_TERM,
        quantity: Double,
        buyPrice: Double,
        brokerageFee: Double = 0.0,
        taxes: Double = 0.0,
        currency: String = "INR",
        notes: String = "",
        isOpeningBalance: Boolean = false,
        purchaseDate: Long = System.currentTimeMillis()
    ): Long = withContext(ioDispatcher) {
        val sym = symbol.trim().uppercase()
        val existing =
            investmentDao.getPositionBySymbolAndAccount(sym, brokerageAccountId, intentTag)

        val positionId = if (existing != null) {
            val newQty = existing.quantity + quantity
            val newAvgBuyPrice = if (newQty > 0.0) {
                ((existing.quantity * existing.averageBuyPrice) + (quantity * buyPrice)) / newQty
            } else buyPrice
            val newPnl = (existing.currentPrice - newAvgBuyPrice) * newQty
            investmentDao.updatePosition(
                existing.copy(
                    quantity = newQty,
                    averageBuyPrice = newAvgBuyPrice,
                    unrealizedPnl = newPnl,
                    updatedAt = purchaseDate
                )
            )
            existing.id
        } else {
            val unrealizedPnl = 0.0
            investmentDao.insertPosition(
                InvestmentPositionEntity(
                    accountId = brokerageAccountId,
                    symbol = sym,
                    name = name.toStandardizedName(),
                    assetType = assetType,
                    intentTag = intentTag,
                    quantity = quantity,
                    averageBuyPrice = buyPrice,
                    currentPrice = buyPrice,
                    unrealizedPnl = unrealizedPnl,
                    currency = currency,
                    notes = notes
                )
            )
        }

        // Post Double-Entry Journal Entry if not opening balance
        if (!isOpeningBalance && ledgerDao != null && accountDao != null) {
            val baseCost = quantity * buyPrice
            val totalCashOutflow = baseCost + brokerageFee + taxes
            val legs = mutableListOf<LedgerEntryEntity>()

            // 1. Credit Brokerage Cash Account
            legs.add(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = brokerageAccountId,
                    amount = totalCashOutflow,
                    entryType = EntryType.CREDIT,
                    notes = "Stock Buy Outflow ($sym)"
                )
            )

            // 2. Debit Investment Holding Account
            val holdingAccName = "Portfolio: $sym"
            val holdingAccId = accountDao.getAccountByName(holdingAccName)?.id
                ?: accountDao.insertAccount(
                    AccountEntity(
                        name = holdingAccName,
                        type = AccountType.ASSET,
                        subType = AccountSubType.BROKERAGE
                    )
                )

            legs.add(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = holdingAccId,
                    amount = baseCost,
                    entryType = EntryType.DEBIT,
                    notes = "Cost Basis ($quantity @ $buyPrice)"
                )
            )

            // 3. Debit Brokerage Commission
            if (brokerageFee > 0.0) {
                val feeAccId = accountDao.getAccountByName("Brokerage Commissions")?.id
                    ?: accountDao.insertAccount(
                        AccountEntity(
                            name = "Brokerage Commissions",
                            type = AccountType.EXPENSE,
                            subType = AccountSubType.EXPENSE_CATEGORY
                        )
                    )
                legs.add(
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = feeAccId,
                        amount = brokerageFee,
                        entryType = EntryType.DEBIT,
                        notes = "Brokerage Fee"
                    )
                )
            }

            // 4. Debit STT / Taxes
            if (taxes > 0.0) {
                val taxAccId = accountDao.getAccountByName("Securities Transaction Tax & Cess")?.id
                    ?: accountDao.insertAccount(
                        AccountEntity(
                            name = "Securities Transaction Tax & Cess",
                            type = AccountType.EXPENSE,
                            subType = AccountSubType.EXPENSE_CATEGORY
                        )
                    )
                legs.add(
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = taxAccId,
                        amount = taxes,
                        entryType = EntryType.DEBIT,
                        notes = "STT & Regulatory Taxes"
                    )
                )
            }

            val journal = JournalEntryEntity(
                timestamp = purchaseDate,
                description = "Buy $quantity $sym @ $buyPrice",
                sourceType = SourceType.MANUAL
            )

            ledgerDao.insertBalancedTransaction(journal, legs)
        }

        positionId
    }

    /**
     * Sell or trim a security position, depositing net proceeds into the destination cash wallet,
     * recognizing realized capital gain or loss, and relieving proportional cost basis.
     */
    suspend fun sellSecurityToBrokerageWallet(
        positionId: Long,
        sharesToSell: Double,
        sellPrice: Double,
        brokerageFee: Double = 0.0,
        taxes: Double = 0.0,
        destinationAccountId: Long,
        notes: String = "",
        saleDate: Long = System.currentTimeMillis()
    ): Long = withContext(ioDispatcher) {
        val pos = investmentDao.getPositionById(positionId)
            ?: throw IllegalArgumentException("Position not found: $positionId")
        require(sharesToSell > 0.0 && sharesToSell <= pos.quantity) {
            "Invalid shares to sell: $sharesToSell (Held: ${pos.quantity})"
        }

        val lDao =
            ledgerDao ?: throw IllegalStateException("LedgerDao required for selling security")
        val accDao =
            accountDao ?: throw IllegalStateException("AccountDao required for selling security")

        val costBasisRelieved = sharesToSell * pos.averageBuyPrice
        val grossProceeds = sharesToSell * sellPrice
        val netProceeds = (grossProceeds - brokerageFee - taxes).coerceAtLeast(0.0)
        val realizedGainLoss = grossProceeds - costBasisRelieved

        val legs = mutableListOf<LedgerEntryEntity>()

        // 1. Debit Destination Cash Account (Net Proceeds)
        if (netProceeds > 0.0) {
            legs.add(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = destinationAccountId,
                    amount = netProceeds,
                    entryType = EntryType.DEBIT,
                    notes = "Net Sale Proceeds"
                )
            )
        }

        // 2. Debit Brokerage Commission
        if (brokerageFee > 0.0) {
            val feeAccId = accDao.getAccountByName("Brokerage Commissions")?.id
                ?: accDao.insertAccount(
                    AccountEntity(
                        name = "Brokerage Commissions",
                        type = AccountType.EXPENSE,
                        subType = AccountSubType.EXPENSE_CATEGORY
                    )
                )
            legs.add(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = feeAccId,
                    amount = brokerageFee,
                    entryType = EntryType.DEBIT,
                    notes = "Brokerage Fee"
                )
            )
        }

        // 3. Debit STT / Taxes
        if (taxes > 0.0) {
            val taxAccId = accDao.getAccountByName("Securities Transaction Tax & Cess")?.id
                ?: accDao.insertAccount(
                    AccountEntity(
                        name = "Securities Transaction Tax & Cess",
                        type = AccountType.EXPENSE,
                        subType = AccountSubType.EXPENSE_CATEGORY
                    )
                )
            legs.add(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = taxAccId,
                    amount = taxes,
                    entryType = EntryType.DEBIT,
                    notes = "STT & Regulatory Taxes"
                )
            )
        }

        // 4. Credit Portfolio Holdings Account
        val holdingAccName = "Portfolio: ${pos.symbol}"
        val holdingAccId = accDao.getAccountByName(holdingAccName)?.id
            ?: accDao.insertAccount(
                AccountEntity(
                    name = holdingAccName,
                    type = AccountType.ASSET,
                    subType = AccountSubType.BROKERAGE
                )
            )

        legs.add(
            LedgerEntryEntity(
                journalId = 0,
                accountId = holdingAccId,
                amount = costBasisRelieved,
                entryType = EntryType.CREDIT,
                notes = "Relieve Cost Basis ($sharesToSell shares)"
            )
        )

        // 5. Gain or Loss
        if (realizedGainLoss > 0.0001) {
            val gainAccId = accDao.getAccountByName("Realized Capital Gain")?.id
                ?: accDao.insertAccount(
                    AccountEntity(
                        name = "Realized Capital Gain",
                        type = AccountType.INCOME,
                        subType = AccountSubType.INCOME_CATEGORY
                    )
                )
            legs.add(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = gainAccId,
                    amount = realizedGainLoss,
                    entryType = EntryType.CREDIT,
                    notes = "Realized Capital Gain"
                )
            )
        } else if (realizedGainLoss < -0.0001) {
            val lossAccId = accDao.getAccountByName("Realized Capital Loss")?.id
                ?: accDao.insertAccount(
                    AccountEntity(
                        name = "Realized Capital Loss",
                        type = AccountType.EXPENSE,
                        subType = AccountSubType.EXPENSE_CATEGORY
                    )
                )
            legs.add(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = lossAccId,
                    amount = kotlin.math.abs(realizedGainLoss),
                    entryType = EntryType.DEBIT,
                    notes = "Realized Capital Loss"
                )
            )
        }

        val journal = JournalEntryEntity(
            timestamp = saleDate,
            description = "Sell $sharesToSell ${pos.symbol} @ $sellPrice",
            sourceType = SourceType.MANUAL
        )

        val journalId = lDao.insertBalancedTransaction(journal, legs)

        // Update or Delete Position
        val remainingQty = pos.quantity - sharesToSell
        if (remainingQty <= 0.000001) {
            investmentDao.deletePosition(pos)
        } else {
            val updatedPnl = (pos.currentPrice - pos.averageBuyPrice) * remainingQty
            investmentDao.updatePosition(
                pos.copy(
                    quantity = remainingQty,
                    unrealizedPnl = updatedPnl,
                    updatedAt = saleDate
                )
            )
        }

        journalId
    }

    suspend fun recordTradeWithDoubleEntry(
        brokerAccountId: Long,
        symbol: String,
        companyName: String,
        assetType: String = "EQUITY",
        intentTag: IntentTag = IntentTag.LONG_TERM,
        tradeType: TradeType,
        quantity: Double,
        price: Double,
        brokerageFee: Double = 0.0,
        stt: Double = 0.0,
        stampDuty: Double = 0.0,
        exchangeCharges: Double = 0.0,
        gst: Double = 0.0,
        dpCharges: Double = 0.0,
        tradeDate: Long = System.currentTimeMillis(),
        notes: String = ""
    ): Long = withContext(ioDispatcher) {
        val sym = symbol.trim().uppercase()
        val totalCharges = FinancialMathUtils.roundTo(
            brokerageFee + stt + stampDuty + exchangeCharges + gst + dpCharges,
            2
        )
        val lDao = ledgerDao ?: throw IllegalStateException("LedgerDao required")
        val accDao = accountDao ?: throw IllegalStateException("AccountDao required")
        val tDao = investmentTradeDao ?: throw IllegalStateException("InvestmentTradeDao required")

        if (tradeType == TradeType.BUY) {
            val baseCost = FinancialMathUtils.roundTo(quantity * price, 2)
            val totalCashOutflow = FinancialMathUtils.roundTo(baseCost + totalCharges, 2)

            val legs = mutableListOf<LedgerEntryEntity>()
            // 1. Credit Broker Cash Account
            legs.add(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = brokerAccountId,
                    amount = totalCashOutflow,
                    entryType = EntryType.CREDIT,
                    notes = "Buy $quantity $sym Outflow"
                )
            )

            // 2. Debit Portfolio Asset Account
            val holdingAccName = "Portfolio: $sym"
            val holdingAccId = accDao.getAccountByName(holdingAccName)?.id
                ?: accDao.insertAccount(
                    AccountEntity(
                        name = holdingAccName,
                        type = AccountType.ASSET,
                        subType = AccountSubType.BROKERAGE
                    )
                )
            legs.add(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = holdingAccId,
                    amount = baseCost,
                    entryType = EntryType.DEBIT,
                    notes = "Cost Basis ($quantity @ $price)"
                )
            )

            // 3. Debit Regulatory Charges
            if (brokerageFee > 0.0) {
                val feeAccId = accDao.getAccountByName("Brokerage Commissions")?.id
                    ?: accDao.insertAccount(
                        AccountEntity(
                            name = "Brokerage Commissions",
                            type = AccountType.EXPENSE,
                            subType = AccountSubType.EXPENSE_CATEGORY
                        )
                    )
                legs.add(
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = feeAccId,
                        amount = brokerageFee,
                        entryType = EntryType.DEBIT,
                        notes = "Brokerage Fee"
                    )
                )
            }
            if (stt > 0.0) {
                val sttAccId = accDao.getAccountByName("Securities Transaction Tax & Cess")?.id
                    ?: accDao.insertAccount(
                        AccountEntity(
                            name = "Securities Transaction Tax & Cess",
                            type = AccountType.EXPENSE,
                            subType = AccountSubType.EXPENSE_CATEGORY
                        )
                    )
                legs.add(
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = sttAccId,
                        amount = stt,
                        entryType = EntryType.DEBIT,
                        notes = "STT Tax"
                    )
                )
            }
            if (stampDuty > 0.0) {
                val stampAccId = accDao.getAccountByName("Stamp Duty")?.id
                    ?: accDao.insertAccount(
                        AccountEntity(
                            name = "Stamp Duty",
                            type = AccountType.EXPENSE,
                            subType = AccountSubType.EXPENSE_CATEGORY
                        )
                    )
                legs.add(
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = stampAccId,
                        amount = stampDuty,
                        entryType = EntryType.DEBIT,
                        notes = "Stamp Duty"
                    )
                )
            }
            val otherCharges = FinancialMathUtils.roundTo(exchangeCharges + gst + dpCharges, 2)
            if (otherCharges > 0.0) {
                val otherAccId = accDao.getAccountByName("Exchange & Regulatory Fees")?.id
                    ?: accDao.insertAccount(
                        AccountEntity(
                            name = "Exchange & Regulatory Fees",
                            type = AccountType.EXPENSE,
                            subType = AccountSubType.EXPENSE_CATEGORY
                        )
                    )
                legs.add(
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = otherAccId,
                        amount = otherCharges,
                        entryType = EntryType.DEBIT,
                        notes = "Exchange, SEBI & GST Fees"
                    )
                )
            }

            val journal = JournalEntryEntity(
                timestamp = tradeDate,
                description = "Buy $quantity $sym @ $price",
                sourceType = SourceType.MANUAL
            )
            val journalId = lDao.insertBalancedTransaction(journal, legs)

            // Update or Create Position
            val existing =
                investmentDao.getPositionBySymbolAndAccount(sym, brokerAccountId, intentTag)
            if (existing != null) {
                val newQty = existing.quantity + quantity
                val newAvgBuyPrice =
                    if (newQty > 0.0) ((existing.quantity * existing.averageBuyPrice) + baseCost) / newQty else price
                val newPnl = (price - newAvgBuyPrice) * newQty
                investmentDao.updatePosition(
                    existing.copy(
                        quantity = newQty,
                        averageBuyPrice = newAvgBuyPrice,
                        currentPrice = price,
                        unrealizedPnl = newPnl,
                        updatedAt = tradeDate
                    )
                )
            } else {
                investmentDao.insertPosition(
                    InvestmentPositionEntity(
                        accountId = brokerAccountId,
                        symbol = sym,
                        name = companyName.toStandardizedName(),
                        assetType = assetType,
                        intentTag = intentTag,
                        quantity = quantity,
                        averageBuyPrice = price,
                        currentPrice = price,
                        unrealizedPnl = 0.0,
                        updatedAt = tradeDate,
                        notes = notes
                    )
                )
            }

            // Record Trade
            val tradeEntity = InvestmentTradeEntity(
                accountId = brokerAccountId,
                symbol = sym,
                companyName = companyName,
                assetType = assetType,
                intentTag = intentTag,
                tradeType = TradeType.BUY,
                tradeTimestamp = tradeDate,
                quantity = quantity,
                entryPrice = price,
                brokerageFee = brokerageFee,
                stt = stt,
                stampDuty = stampDuty,
                exchangeTurnoverFee = exchangeCharges,
                gst = gst,
                dpCharges = dpCharges,
                totalCharges = totalCharges,
                tradeStatus = TradeStatus.CLOSED,
                journalId = journalId,
                notes = notes
            )
            tDao.insertTrade(tradeEntity)
        } else {
            // SELL trade
            val grossProceeds = FinancialMathUtils.roundTo(quantity * price, 2)
            val netProceeds =
                FinancialMathUtils.roundTo((grossProceeds - totalCharges).coerceAtLeast(0.0), 2)

            val existing =
                investmentDao.getPositionBySymbolAndAccount(sym, brokerAccountId, intentTag)
            val avgBuy = existing?.averageBuyPrice ?: price
            val costBasisRelieved = FinancialMathUtils.roundTo(quantity * avgBuy, 2)
            val grossPnl = FinancialMathUtils.roundTo(grossProceeds - costBasisRelieved, 2)
            val netPnl = FinancialMathUtils.roundTo(grossPnl - totalCharges, 2)

            val legs = mutableListOf<LedgerEntryEntity>()
            // 1. Debit Broker Cash (Net Proceeds)
            if (netProceeds > 0.0) {
                legs.add(
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = brokerAccountId,
                        amount = netProceeds,
                        entryType = EntryType.DEBIT,
                        notes = "Sell $quantity $sym Net Proceeds"
                    )
                )
            }

            // 2. Debit Charges
            if (brokerageFee > 0.0) {
                val feeAccId = accDao.getAccountByName("Brokerage Commissions")?.id
                    ?: accDao.insertAccount(
                        AccountEntity(
                            name = "Brokerage Commissions",
                            type = AccountType.EXPENSE,
                            subType = AccountSubType.EXPENSE_CATEGORY
                        )
                    )
                legs.add(
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = feeAccId,
                        amount = brokerageFee,
                        entryType = EntryType.DEBIT,
                        notes = "Brokerage Fee"
                    )
                )
            }
            if (stt > 0.0) {
                val sttAccId = accDao.getAccountByName("Securities Transaction Tax & Cess")?.id
                    ?: accDao.insertAccount(
                        AccountEntity(
                            name = "Securities Transaction Tax & Cess",
                            type = AccountType.EXPENSE,
                            subType = AccountSubType.EXPENSE_CATEGORY
                        )
                    )
                legs.add(
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = sttAccId,
                        amount = stt,
                        entryType = EntryType.DEBIT,
                        notes = "STT Tax"
                    )
                )
            }
            val otherCharges =
                FinancialMathUtils.roundTo(stampDuty + exchangeCharges + gst + dpCharges, 2)
            if (otherCharges > 0.0) {
                val otherAccId = accDao.getAccountByName("Exchange & Regulatory Fees")?.id
                    ?: accDao.insertAccount(
                        AccountEntity(
                            name = "Exchange & Regulatory Fees",
                            type = AccountType.EXPENSE,
                            subType = AccountSubType.EXPENSE_CATEGORY
                        )
                    )
                legs.add(
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = otherAccId,
                        amount = otherCharges,
                        entryType = EntryType.DEBIT,
                        notes = "Exchange, DP & GST Fees"
                    )
                )
            }

            // 3. Credit Portfolio Asset (Cost Basis Relieved)
            val holdingAccName = "Portfolio: $sym"
            val holdingAccId = accDao.getAccountByName(holdingAccName)?.id
                ?: accDao.insertAccount(
                    AccountEntity(
                        name = holdingAccName,
                        type = AccountType.ASSET,
                        subType = AccountSubType.BROKERAGE
                    )
                )
            legs.add(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = holdingAccId,
                    amount = costBasisRelieved,
                    entryType = EntryType.CREDIT,
                    notes = "Relieve Cost Basis ($quantity @ $avgBuy)"
                )
            )

            // 4. Gain or Loss
            if (grossPnl > 0.0001) {
                val gainAccId = accDao.getAccountByName("Realized Capital Gain")?.id
                    ?: accDao.insertAccount(
                        AccountEntity(
                            name = "Realized Capital Gain",
                            type = AccountType.INCOME,
                            subType = AccountSubType.INCOME_CATEGORY
                        )
                    )
                legs.add(
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = gainAccId,
                        amount = grossPnl,
                        entryType = EntryType.CREDIT,
                        notes = "Realized Capital Gain"
                    )
                )
            } else if (grossPnl < -0.0001) {
                val lossAccId = accDao.getAccountByName("Realized Capital Loss")?.id
                    ?: accDao.insertAccount(
                        AccountEntity(
                            name = "Realized Capital Loss",
                            type = AccountType.EXPENSE,
                            subType = AccountSubType.EXPENSE_CATEGORY
                        )
                    )
                legs.add(
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = lossAccId,
                        amount = kotlin.math.abs(grossPnl),
                        entryType = EntryType.DEBIT,
                        notes = "Realized Capital Loss"
                    )
                )
            }

            val journal = JournalEntryEntity(
                timestamp = tradeDate,
                description = "Sell $quantity $sym @ $price",
                sourceType = SourceType.MANUAL
            )
            val journalId = lDao.insertBalancedTransaction(journal, legs)

            // Update Position
            if (existing != null) {
                val remainingQty = existing.quantity - quantity
                if (remainingQty <= 0.0001) {
                    investmentDao.deletePosition(existing)
                } else {
                    val updatedPnl = (price - existing.averageBuyPrice) * remainingQty
                    investmentDao.updatePosition(
                        existing.copy(
                            quantity = remainingQty,
                            currentPrice = price,
                            unrealizedPnl = updatedPnl,
                            updatedAt = tradeDate
                        )
                    )
                }
            }

            // Record Trade
            val tradeEntity = InvestmentTradeEntity(
                accountId = brokerAccountId,
                symbol = sym,
                companyName = companyName,
                assetType = assetType,
                intentTag = intentTag,
                tradeType = TradeType.SELL,
                tradeTimestamp = tradeDate,
                quantity = quantity,
                entryPrice = avgBuy,
                exitPrice = price,
                brokerageFee = brokerageFee,
                stt = stt,
                stampDuty = stampDuty,
                exchangeTurnoverFee = exchangeCharges,
                gst = gst,
                dpCharges = dpCharges,
                totalCharges = totalCharges,
                grossPnl = grossPnl,
                netPnl = netPnl,
                tradeStatus = TradeStatus.CLOSED,
                journalId = journalId,
                notes = notes
            )
            tDao.insertTrade(tradeEntity)
        }
    }

    suspend fun recordOpenSwingTradeWithDoubleEntry(
        brokerAccountId: Long,
        symbol: String,
        companyName: String,
        quantity: Double,
        entryPrice: Double,
        brokerageFee: Double = 0.0,
        stt: Double = 0.0,
        stampDuty: Double = 0.0,
        exchangeCharges: Double = 0.0,
        gst: Double = 0.0,
        tradeDate: Long = System.currentTimeMillis(),
        notes: String = ""
    ): Long = withContext(ioDispatcher) {
        val sym = symbol.trim().uppercase()
        val totalCharges =
            FinancialMathUtils.roundTo(brokerageFee + stt + stampDuty + exchangeCharges + gst, 2)
        val lDao = ledgerDao ?: throw IllegalStateException("LedgerDao required")
        val accDao = accountDao ?: throw IllegalStateException("AccountDao required")
        val tDao = investmentTradeDao ?: throw IllegalStateException("InvestmentTradeDao required")

        val baseCost = FinancialMathUtils.roundTo(quantity * entryPrice, 2)
        val totalOutflow = FinancialMathUtils.roundTo(baseCost + totalCharges, 2)

        val legs = mutableListOf<LedgerEntryEntity>()
        legs.add(
            LedgerEntryEntity(
                journalId = 0,
                accountId = brokerAccountId,
                amount = totalOutflow,
                entryType = EntryType.CREDIT,
                notes = "Swing Trade Open: $quantity $sym"
            )
        )
        val tradingHoldingAccName = "Trading Asset: $sym"
        val tradingHoldingAccId = accDao.getAccountByName(tradingHoldingAccName)?.id
            ?: accDao.insertAccount(
                AccountEntity(
                    name = tradingHoldingAccName,
                    type = AccountType.ASSET,
                    subType = AccountSubType.BROKERAGE
                )
            )
        legs.add(
            LedgerEntryEntity(
                journalId = 0,
                accountId = tradingHoldingAccId,
                amount = baseCost,
                entryType = EntryType.DEBIT,
                notes = "Swing Basis ($quantity @ $entryPrice)"
            )
        )
        if (brokerageFee > 0.0) {
            val feeAccId = accDao.getAccountByName("Brokerage Commissions")?.id
                ?: accDao.insertAccount(
                    AccountEntity(
                        name = "Brokerage Commissions",
                        type = AccountType.EXPENSE,
                        subType = AccountSubType.EXPENSE_CATEGORY
                    )
                )
            legs.add(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = feeAccId,
                    amount = brokerageFee,
                    entryType = EntryType.DEBIT,
                    notes = "Brokerage Fee"
                )
            )
        }
        val otherTaxes = FinancialMathUtils.roundTo(stt + stampDuty + exchangeCharges + gst, 2)
        if (otherTaxes > 0.0) {
            val taxAccId = accDao.getAccountByName("Securities Transaction Tax & Cess")?.id
                ?: accDao.insertAccount(
                    AccountEntity(
                        name = "Securities Transaction Tax & Cess",
                        type = AccountType.EXPENSE,
                        subType = AccountSubType.EXPENSE_CATEGORY
                    )
                )
            legs.add(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = taxAccId,
                    amount = otherTaxes,
                    entryType = EntryType.DEBIT,
                    notes = "Trading Taxes & STT"
                )
            )
        }

        val journal = JournalEntryEntity(
            timestamp = tradeDate,
            description = "Swing Buy $quantity $sym @ $entryPrice",
            sourceType = SourceType.MANUAL
        )
        val journalId = lDao.insertBalancedTransaction(journal, legs)

        tDao.insertTrade(
            InvestmentTradeEntity(
                accountId = brokerAccountId,
                symbol = sym,
                companyName = companyName,
                assetType = "EQUITY",
                intentTag = IntentTag.TRADING,
                tradeType = TradeType.SWING,
                tradeTimestamp = tradeDate,
                quantity = quantity,
                entryPrice = entryPrice,
                brokerageFee = brokerageFee,
                stt = stt,
                stampDuty = stampDuty,
                exchangeTurnoverFee = exchangeCharges,
                gst = gst,
                totalCharges = totalCharges,
                tradeStatus = TradeStatus.OPEN,
                journalId = journalId,
                notes = notes
            )
        )
    }

    suspend fun closeSwingTradeWithDoubleEntry(
        tradeId: Long,
        exitPrice: Double,
        exitTimestamp: Long = System.currentTimeMillis(),
        exitBrokerage: Double = 0.0,
        exitStt: Double = 0.0,
        exitOtherCharges: Double = 0.0,
        destinationAccountId: Long? = null
    ): Long = withContext(ioDispatcher) {
        val tDao = investmentTradeDao ?: throw IllegalStateException("InvestmentTradeDao required")
        val trade = tDao.getTradeById(tradeId)
            ?: throw IllegalArgumentException("Trade not found: $tradeId")
        val destAccountId = destinationAccountId ?: trade.accountId
        val lDao = ledgerDao ?: throw IllegalStateException("LedgerDao required")
        val accDao = accountDao ?: throw IllegalStateException("AccountDao required")

        val exitChargesTotal =
            FinancialMathUtils.roundTo(exitBrokerage + exitStt + exitOtherCharges, 2)
        val grossProceeds = FinancialMathUtils.roundTo(trade.quantity * exitPrice, 2)
        val netProceeds =
            FinancialMathUtils.roundTo((grossProceeds - exitChargesTotal).coerceAtLeast(0.0), 2)
        val costBasis = FinancialMathUtils.roundTo(trade.quantity * trade.entryPrice, 2)
        val grossPnl = FinancialMathUtils.roundTo(grossProceeds - costBasis, 2)
        val allCharges = FinancialMathUtils.roundTo(trade.totalCharges + exitChargesTotal, 2)
        val netPnl = FinancialMathUtils.roundTo(grossPnl - allCharges, 2)

        val legs = mutableListOf<LedgerEntryEntity>()
        if (netProceeds > 0.0) {
            legs.add(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = destAccountId,
                    amount = netProceeds,
                    entryType = EntryType.DEBIT,
                    notes = "Close Swing Net Proceeds"
                )
            )
        }
        if (exitChargesTotal > 0.0) {
            val feeAccId = accDao.getAccountByName("Brokerage Commissions")?.id
                ?: accDao.insertAccount(
                    AccountEntity(
                        name = "Brokerage Commissions",
                        type = AccountType.EXPENSE,
                        subType = AccountSubType.EXPENSE_CATEGORY
                    )
                )
            legs.add(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = feeAccId,
                    amount = exitChargesTotal,
                    entryType = EntryType.DEBIT,
                    notes = "Exit Charges & Taxes"
                )
            )
        }
        val tradingHoldingAccName = "Trading Asset: ${trade.symbol}"
        val tradingHoldingAccId = accDao.getAccountByName(tradingHoldingAccName)?.id
            ?: accDao.insertAccount(
                AccountEntity(
                    name = tradingHoldingAccName,
                    type = AccountType.ASSET,
                    subType = AccountSubType.BROKERAGE
                )
            )
        legs.add(
            LedgerEntryEntity(
                journalId = 0,
                accountId = tradingHoldingAccId,
                amount = costBasis,
                entryType = EntryType.CREDIT,
                notes = "Relieve Swing Cost Basis"
            )
        )

        if (grossPnl > 0.0001) {
            val gainAccId = accDao.getAccountByName("Realized Capital Gain")?.id
                ?: accDao.insertAccount(
                    AccountEntity(
                        name = "Realized Capital Gain",
                        type = AccountType.INCOME,
                        subType = AccountSubType.INCOME_CATEGORY
                    )
                )
            legs.add(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = gainAccId,
                    amount = grossPnl,
                    entryType = EntryType.CREDIT,
                    notes = "Realized Swing Gain"
                )
            )
        } else if (grossPnl < -0.0001) {
            val lossAccId = accDao.getAccountByName("Realized Capital Loss")?.id
                ?: accDao.insertAccount(
                    AccountEntity(
                        name = "Realized Capital Loss",
                        type = AccountType.EXPENSE,
                        subType = AccountSubType.EXPENSE_CATEGORY
                    )
                )
            legs.add(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = lossAccId,
                    amount = kotlin.math.abs(grossPnl),
                    entryType = EntryType.DEBIT,
                    notes = "Realized Swing Loss"
                )
            )
        }

        val journal = JournalEntryEntity(
            timestamp = exitTimestamp,
            description = "Close Swing ${trade.quantity} ${trade.symbol} @ $exitPrice",
            sourceType = SourceType.MANUAL
        )
        val journalId = lDao.insertBalancedTransaction(journal, legs)

        tDao.updateTrade(
            trade.copy(
                exitPrice = exitPrice,
                exitTimestamp = exitTimestamp,
                brokerageFee = trade.brokerageFee + exitBrokerage,
                stt = trade.stt + exitStt,
                exchangeTurnoverFee = trade.exchangeTurnoverFee + exitOtherCharges,
                totalCharges = allCharges,
                grossPnl = grossPnl,
                netPnl = netPnl,
                tradeStatus = TradeStatus.CLOSED,
                journalId = journalId
            )
        )
        tradeId
    }

    suspend fun recordCompletedSwingTradeWithDoubleEntry(
        brokerAccountId: Long,
        symbol: String,
        companyName: String,
        quantity: Double,
        entryPrice: Double,
        exitPrice: Double,
        entryTimestamp: Long,
        exitTimestamp: Long = System.currentTimeMillis(),
        totalCharges: Double,
        notes: String = ""
    ): Long = withContext(ioDispatcher) {
        val sym = symbol.trim().uppercase()
        val lDao = ledgerDao ?: throw IllegalStateException("LedgerDao required")
        val accDao = accountDao ?: throw IllegalStateException("AccountDao required")
        val tDao = investmentTradeDao ?: throw IllegalStateException("InvestmentTradeDao required")

        val costBasis = FinancialMathUtils.roundTo(quantity * entryPrice, 2)
        val grossProceeds = FinancialMathUtils.roundTo(quantity * exitPrice, 2)
        val grossPnl = FinancialMathUtils.roundTo(grossProceeds - costBasis, 2)
        val netPnl = FinancialMathUtils.roundTo(grossPnl - totalCharges, 2)
        val netProceeds =
            FinancialMathUtils.roundTo((grossProceeds - totalCharges).coerceAtLeast(0.0), 2)

        val tradingHoldingAccName = "Trading Asset: $sym"
        val tradingHoldingAccId = accDao.getAccountByName(tradingHoldingAccName)?.id
            ?: accDao.insertAccount(
                AccountEntity(
                    name = tradingHoldingAccName,
                    type = AccountType.ASSET,
                    subType = AccountSubType.BROKERAGE
                )
            )

        // 1. Double-Entry Journal for Trade Entry (at entryTimestamp)
        // Deducts initial purchase cost from broker cash account and debits trading asset
        val entryJournal = JournalEntryEntity(
            timestamp = entryTimestamp,
            description = "Swing Buy $quantity $sym @ $entryPrice",
            sourceType = SourceType.MANUAL
        )
        val entryLegs = listOf(
            LedgerEntryEntity(
                journalId = 0,
                accountId = brokerAccountId,
                amount = costBasis,
                entryType = EntryType.CREDIT,
                notes = "Swing Entry Cash Outflow ($sym)"
            ),
            LedgerEntryEntity(
                journalId = 0,
                accountId = tradingHoldingAccId,
                amount = costBasis,
                entryType = EntryType.DEBIT,
                notes = "Swing Position Cost Basis ($sym)"
            )
        )
        lDao.insertBalancedTransaction(entryJournal, entryLegs)

        // 2. Double-Entry Journal for Trade Exit & Realized P&L (at exitTimestamp)
        // Deposits net proceeds to broker cash, relieves asset cost basis, logs fees & capital gain/loss
        val exitLegs = mutableListOf<LedgerEntryEntity>()
        if (netProceeds > 0.0) {
            exitLegs.add(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = brokerAccountId,
                    amount = netProceeds,
                    entryType = EntryType.DEBIT,
                    notes = "Swing Exit Net Proceeds ($sym)"
                )
            )
        }

        if (totalCharges > 0.0) {
            val feeAccId = accDao.getAccountByName("Brokerage & Trade Charges")?.id
                ?: accDao.insertAccount(
                    AccountEntity(
                        name = "Brokerage & Trade Charges",
                        type = AccountType.EXPENSE,
                        subType = AccountSubType.EXPENSE_CATEGORY
                    )
                )
            exitLegs.add(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = feeAccId,
                    amount = totalCharges,
                    entryType = EntryType.DEBIT,
                    notes = "Swing Roundtrip Charges & Taxes ($sym)"
                )
            )
        }

        exitLegs.add(
            LedgerEntryEntity(
                journalId = 0,
                accountId = tradingHoldingAccId,
                amount = costBasis,
                entryType = EntryType.CREDIT,
                notes = "Relieve Swing Cost Basis ($sym)"
            )
        )

        if (grossPnl > 0.0001) {
            val gainAccId = accDao.getAccountByName("Realized Capital Gain")?.id
                ?: accDao.insertAccount(
                    AccountEntity(
                        name = "Realized Capital Gain",
                        type = AccountType.INCOME,
                        subType = AccountSubType.INCOME_CATEGORY
                    )
                )
            exitLegs.add(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = gainAccId,
                    amount = grossPnl,
                    entryType = EntryType.CREDIT,
                    notes = "Realized Swing Gain ($sym)"
                )
            )
        } else if (grossPnl < -0.0001) {
            val lossAccId = accDao.getAccountByName("Realized Capital Loss")?.id
                ?: accDao.insertAccount(
                    AccountEntity(
                        name = "Realized Capital Loss",
                        type = AccountType.EXPENSE,
                        subType = AccountSubType.EXPENSE_CATEGORY
                    )
                )
            exitLegs.add(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = lossAccId,
                    amount = kotlin.math.abs(grossPnl),
                    entryType = EntryType.DEBIT,
                    notes = "Realized Swing Loss ($sym)"
                )
            )
        }

        val exitJournal = JournalEntryEntity(
            timestamp = exitTimestamp,
            description = "Swing Exit $quantity $sym @ $exitPrice",
            sourceType = SourceType.MANUAL
        )
        val journalId = lDao.insertBalancedTransaction(exitJournal, exitLegs)

        val trade = InvestmentTradeEntity(
            accountId = brokerAccountId,
            symbol = sym,
            companyName = companyName,
            assetType = "EQUITY",
            intentTag = IntentTag.TRADING,
            tradeType = TradeType.SWING,
            tradeTimestamp = entryTimestamp,
            exitTimestamp = exitTimestamp,
            quantity = quantity,
            entryPrice = entryPrice,
            exitPrice = exitPrice,
            totalCharges = totalCharges,
            grossPnl = grossPnl,
            netPnl = netPnl,
            tradeStatus = TradeStatus.CLOSED,
            journalId = journalId,
            notes = notes
        )
        tDao.insertTrade(trade)
    }
}
