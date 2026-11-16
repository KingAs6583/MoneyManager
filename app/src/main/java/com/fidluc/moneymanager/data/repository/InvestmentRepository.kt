package com.fidluc.moneymanager.data.repository

import com.fidluc.moneymanager.core.utils.FinancialMathUtils
import com.fidluc.moneymanager.core.utils.FixedIncomeCalculator
import com.fidluc.moneymanager.core.utils.toStandardizedName
import com.fidluc.moneymanager.data.database.dao.AccountDao
import com.fidluc.moneymanager.data.database.dao.InvestmentDao
import com.fidluc.moneymanager.data.database.dao.InvestmentTradeDao
import com.fidluc.moneymanager.data.database.dao.LedgerDao
import com.fidluc.moneymanager.data.database.entity.CorporateActionEntity
import com.fidluc.moneymanager.data.database.entity.InvestmentPositionEntity
import com.fidluc.moneymanager.data.database.entity.InvestmentTradeEntity
import com.fidluc.moneymanager.data.database.model.AggregatedHolding
import com.fidluc.moneymanager.data.database.model.BrokerLotBadge
import com.fidluc.moneymanager.data.database.model.IntentTag
import com.fidluc.moneymanager.data.database.model.LongTermSummaryTuple
import com.fidluc.moneymanager.data.database.model.TradeStatus
import com.fidluc.moneymanager.data.database.model.TradeType
import com.fidluc.moneymanager.domain.investment.CorporateActionProcessor
import com.fidluc.moneymanager.domain.investment.FixedIncomeSettlementEngine
import com.fidluc.moneymanager.domain.investment.InvestmentTradingEngine
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.withContext

/**
 * Repository for investment positions with dual-intent isolation (LONG_TERM vs TRADING),
 * delegating business execution to dedicated domain engines (FixedIncomeSettlementEngine,
 * CorporateActionProcessor, InvestmentTradingEngine).
 */
class InvestmentRepository(
    private val investmentDao: InvestmentDao,
    private val investmentTradeDao: InvestmentTradeDao? = null,
    private val ledgerDao: LedgerDao? = null,
    private val accountDao: AccountDao? = null,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val fixedIncomeEngine: FixedIncomeSettlementEngine = FixedIncomeSettlementEngine(
        investmentDao = investmentDao,
        ledgerDao = ledgerDao,
        accountDao = accountDao,
        ioDispatcher = ioDispatcher
    ),
    private val corporateActionProcessor: CorporateActionProcessor = CorporateActionProcessor(
        investmentDao = investmentDao,
        ledgerDao = ledgerDao,
        accountDao = accountDao,
        ioDispatcher = ioDispatcher
    ),
    private val tradingEngine: InvestmentTradingEngine = InvestmentTradingEngine(
        investmentDao = investmentDao,
        investmentTradeDao = investmentTradeDao,
        ledgerDao = ledgerDao,
        accountDao = accountDao,
        ioDispatcher = ioDispatcher
    )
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

    fun observeCorporateActionsBySymbol(symbol: String): Flow<List<CorporateActionEntity>> =
        investmentDao.observeCorporateActionsBySymbol(symbol)

    fun observeTrades(accountId: Long? = null): Flow<List<InvestmentTradeEntity>> =
        if (accountId == null) investmentTradeDao?.observeAllTrades() ?: flowOf(emptyList())
        else investmentTradeDao?.observeTradesByAccount(accountId) ?: flowOf(emptyList())

    fun observeTradesBySymbol(symbol: String): Flow<List<InvestmentTradeEntity>> =
        investmentTradeDao?.observeTradesBySymbol(symbol) ?: flowOf(emptyList())

    fun observeTradesBetween(startTime: Long, endTime: Long): Flow<List<InvestmentTradeEntity>> =
        investmentTradeDao?.observeTradesBetween(startTime, endTime) ?: flowOf(emptyList())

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

    fun observeLongTermHoldingsSummary(): Flow<LongTermSummaryTuple> =
        investmentDao.observeLongTermHoldingsSummary()

    /**
     * Aggregates identical stock and fixed-income holdings across accounts with weighted average buy price
     * and broker lot badges.
     */
    fun observeAggregatedHoldings(
        brokerAccountId: Long? = null,
        assetTypes: List<String> = listOf("EQUITY", "FIXED_DEPOSIT", "BOND", "ETF", "CRYPTO")
    ): Flow<List<AggregatedHolding>> {
        val positionsFlow = if (brokerAccountId == null) {
            investmentDao.observePositionsByAssetTypes(assetTypes, IntentTag.LONG_TERM)
        } else {
            investmentDao.observePositionsByAccountAndAssetTypes(
                brokerAccountId,
                assetTypes,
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

                    val hasSinkingFund = scripPositions.any { it.sinkingFundAssetId != null }
                    val primaryPos = scripPositions.firstOrNull()
                    val scripAssetType = primaryPos?.assetType ?: "EQUITY"
                    val isFixedIncome =
                        scripAssetType == "FIXED_DEPOSIT" || scripAssetType == "BOND"
                    val interestRate = primaryPos?.interestRate ?: 0.0
                    val maturityDate = primaryPos?.maturityDate
                    val now = System.currentTimeMillis()
                    val accrued = if (isFixedIncome && primaryPos != null) {
                        FixedIncomeCalculator.calculateAccruedInterest(
                            principal = totalCost,
                            annualRatePercent = interestRate,
                            startDate = primaryPos.startDate,
                            currentDate = now
                        )
                    } else 0.0

                    AggregatedHolding(
                        symbol = symbol,
                        name = primaryPos?.name ?: symbol,
                        assetType = scripAssetType,
                        totalQuantity = FinancialMathUtils.roundTo(totalQty, 4),
                        weightedAveragePrice = FinancialMathUtils.roundTo(weightedAvg, 2),
                        currentPrice = FinancialMathUtils.roundTo(currentPrice, 2),
                        totalInvestedAmount = FinancialMathUtils.roundTo(totalCost, 2),
                        currentMarketValue = FinancialMathUtils.roundTo(
                            if (isFixedIncome) totalCost + accrued else currentMarketValue,
                            2
                        ),
                        unrealizedPnl = FinancialMathUtils.roundTo(
                            if (isFixedIncome) accrued else unrealizedPnl,
                            2
                        ),
                        returnPercentage = FinancialMathUtils.roundTo(
                            if (isFixedIncome && totalCost > 0.0) (accrued / totalCost) * 100.0 else returnPct,
                            2
                        ),
                        brokerBadges = badges,
                        isSinkingFundEarmarked = hasSinkingFund,
                        isFixedIncome = isFixedIncome,
                        interestRate = interestRate,
                        maturityDate = maturityDate,
                        accruedInterest = FinancialMathUtils.roundTo(accrued, 2),
                        positionId = primaryPos?.id ?: 0L
                    )
                }.sortedByDescending { it.currentMarketValue }
        }
    }

    fun observeAggregatedHoldings(
        brokerAccountId: Long? = null,
        assetType: String
    ): Flow<List<AggregatedHolding>> = observeAggregatedHoldings(brokerAccountId, listOf(assetType))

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
        notes: String = "",
        interestRate: Double = 0.0,
        maturityDate: Long? = null,
        startDate: Long = System.currentTimeMillis(),
        compoundingFrequency: String = "QUARTERLY",
        isCumulative: Boolean = true,
        faceValue: Double = 0.0,
        payoutBankAccountId: Long? = null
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
                notes = notes,
                interestRate = interestRate,
                maturityDate = maturityDate,
                startDate = startDate,
                compoundingFrequency = compoundingFrequency,
                isCumulative = isCumulative,
                faceValue = faceValue,
                payoutBankAccountId = payoutBankAccountId
            )
        )
    }

    suspend fun updatePrice(positionId: Long, newPrice: Double) = withContext(ioDispatcher) {
        val pos = investmentDao.getPositionById(positionId) ?: return@withContext
        val updatedPnl = (newPrice - pos.averageBuyPrice) * pos.quantity
        investmentDao.updatePosition(pos.copy(currentPrice = newPrice, unrealizedPnl = updatedPnl, updatedAt = System.currentTimeMillis()))
    }

    suspend fun updatePriceForSymbol(symbol: String, newPrice: Double) = withContext(ioDispatcher) {
        val positions = investmentDao.getPositionsBySymbol(symbol)
        val now = System.currentTimeMillis()
        positions.forEach { pos ->
            val updatedPnl = (newPrice - pos.averageBuyPrice) * pos.quantity
            investmentDao.updatePosition(
                pos.copy(
                    currentPrice = newPrice,
                    unrealizedPnl = updatedPnl,
                    updatedAt = now
                )
            )
        }
    }

    suspend fun liquidateFixedIncomePosition(
        positionId: Long,
        destinationBankAccountId: Long,
        finalSettlementAmount: Double,
        settlementDate: Long = System.currentTimeMillis()
    ): Long = fixedIncomeEngine.liquidateFixedIncomePosition(
        positionId = positionId,
        destinationBankAccountId = destinationBankAccountId,
        finalSettlementAmount = finalSettlementAmount,
        settlementDate = settlementDate
    )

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
        purchaseDate: Long = System.currentTimeMillis(),
        interestRate: Double = 0.0,
        maturityDate: Long? = null,
        startDate: Long = purchaseDate,
        compoundingFrequency: String = "QUARTERLY",
        isCumulative: Boolean = true,
        faceValue: Double = 0.0,
        payoutBankAccountId: Long? = null
    ): Long = tradingEngine.buySecurityFromBrokerageWallet(
        brokerageAccountId = brokerageAccountId,
        symbol = symbol,
        name = name,
        assetType = assetType,
        intentTag = intentTag,
        quantity = quantity,
        buyPrice = buyPrice,
        brokerageFee = brokerageFee,
        taxes = taxes,
        currency = currency,
        notes = notes,
        isOpeningBalance = isOpeningBalance,
        purchaseDate = purchaseDate,
        interestRate = interestRate,
        maturityDate = maturityDate,
        startDate = startDate,
        compoundingFrequency = compoundingFrequency,
        isCumulative = isCumulative,
        faceValue = faceValue,
        payoutBankAccountId = payoutBankAccountId
    )

    suspend fun sellSecurityToBrokerageWallet(
        positionId: Long,
        sharesToSell: Double,
        sellPrice: Double,
        brokerageFee: Double = 0.0,
        taxes: Double = 0.0,
        destinationAccountId: Long,
        notes: String = "",
        saleDate: Long = System.currentTimeMillis()
    ): Long = tradingEngine.sellSecurityToBrokerageWallet(
        positionId = positionId,
        sharesToSell = sharesToSell,
        sellPrice = sellPrice,
        brokerageFee = brokerageFee,
        taxes = taxes,
        destinationAccountId = destinationAccountId,
        notes = notes,
        saleDate = saleDate
    )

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
        notes: String = "",
        sinkingFundAssetId: Long? = null
    ): Long = tradingEngine.recordTradeWithDoubleEntry(
        brokerAccountId = brokerAccountId,
        symbol = symbol,
        companyName = companyName,
        assetType = assetType,
        intentTag = intentTag,
        tradeType = tradeType,
        quantity = quantity,
        price = price,
        brokerageFee = brokerageFee,
        stt = stt,
        stampDuty = stampDuty,
        exchangeCharges = exchangeCharges,
        gst = gst,
        dpCharges = dpCharges,
        tradeDate = tradeDate,
        notes = notes,
        sinkingFundAssetId = sinkingFundAssetId
    )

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
    ): Long = tradingEngine.recordOpenSwingTradeWithDoubleEntry(
        brokerAccountId = brokerAccountId,
        symbol = symbol,
        companyName = companyName,
        quantity = quantity,
        entryPrice = entryPrice,
        brokerageFee = brokerageFee,
        stt = stt,
        stampDuty = stampDuty,
        exchangeCharges = exchangeCharges,
        gst = gst,
        tradeDate = tradeDate,
        notes = notes
    )

    suspend fun closeSwingTradeWithDoubleEntry(
        tradeId: Long,
        exitPrice: Double,
        exitTimestamp: Long = System.currentTimeMillis(),
        exitBrokerage: Double = 0.0,
        exitStt: Double = 0.0,
        exitOtherCharges: Double = 0.0,
        destinationAccountId: Long? = null
    ): Long = tradingEngine.closeSwingTradeWithDoubleEntry(
        tradeId = tradeId,
        exitPrice = exitPrice,
        exitTimestamp = exitTimestamp,
        exitBrokerage = exitBrokerage,
        exitStt = exitStt,
        exitOtherCharges = exitOtherCharges,
        destinationAccountId = destinationAccountId
    )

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
    ): Long = tradingEngine.recordCompletedSwingTradeWithDoubleEntry(
        brokerAccountId = brokerAccountId,
        symbol = symbol,
        companyName = companyName,
        quantity = quantity,
        entryPrice = entryPrice,
        exitPrice = exitPrice,
        entryTimestamp = entryTimestamp,
        exitTimestamp = exitTimestamp,
        totalCharges = totalCharges,
        notes = notes
    )

    suspend fun recordCorporateAction(action: CorporateActionEntity): Long =
        corporateActionProcessor.recordCorporateAction(action)

    suspend fun recordDividendWithDoubleEntry(
        positionId: Long,
        destinationBankAccountId: Long,
        grossAmount: Double,
        taxWithheld: Double = 0.0,
        dividendDate: Long = System.currentTimeMillis(),
        notes: String = ""
    ): Long = corporateActionProcessor.recordDividendWithDoubleEntry(
        positionId = positionId,
        destinationBankAccountId = destinationBankAccountId,
        grossAmount = grossAmount,
        taxWithheld = taxWithheld,
        dividendDate = dividendDate,
        notes = notes
    )

    suspend fun recordDividendForSymbolWithDoubleEntry(
        symbol: String,
        brokerAccountId: Long?,
        destinationBankAccountId: Long,
        grossAmount: Double,
        taxWithheld: Double = 0.0,
        dividendDate: Long = System.currentTimeMillis(),
        notes: String = ""
    ): Long = corporateActionProcessor.recordDividendForSymbolWithDoubleEntry(
        symbol = symbol,
        brokerAccountId = brokerAccountId,
        destinationBankAccountId = destinationBankAccountId,
        grossAmount = grossAmount,
        taxWithheld = taxWithheld,
        dividendDate = dividendDate,
        notes = notes
    )

    suspend fun recordStockSplit(
        symbol: String,
        brokerAccountId: Long? = null,
        ratioNumerator: Double,
        ratioDenominator: Double,
        splitDate: Long = System.currentTimeMillis(),
        notes: String = ""
    ): Long = corporateActionProcessor.recordStockSplit(
        symbol = symbol,
        brokerAccountId = brokerAccountId,
        ratioNumerator = ratioNumerator,
        ratioDenominator = ratioDenominator,
        splitDate = splitDate,
        notes = notes
    )

    suspend fun recordBonusShares(
        symbol: String,
        brokerAccountId: Long? = null,
        bonusRatioNumerator: Double,
        bonusRatioDenominator: Double,
        bonusDate: Long = System.currentTimeMillis(),
        notes: String = ""
    ): Long = corporateActionProcessor.recordBonusShares(
        symbol = symbol,
        brokerAccountId = brokerAccountId,
        bonusRatioNumerator = bonusRatioNumerator,
        bonusRatioDenominator = bonusRatioDenominator,
        bonusDate = bonusDate,
        notes = notes
    )
}
