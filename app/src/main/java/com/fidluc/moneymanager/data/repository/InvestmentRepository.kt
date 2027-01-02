package com.fidluc.moneymanager.data.repository

import com.fidluc.moneymanager.core.data.portability.HoldingImportMode
import com.fidluc.moneymanager.core.data.portability.ParsedHoldingRow
import com.fidluc.moneymanager.core.utils.FinancialMathUtils
import com.fidluc.moneymanager.core.utils.FixedIncomeCalculator
import com.fidluc.moneymanager.core.utils.toStandardizedName
import com.fidluc.moneymanager.data.database.TransactionRunner
import com.fidluc.moneymanager.data.database.dao.AccountDao
import com.fidluc.moneymanager.data.database.dao.InvestmentDao
import com.fidluc.moneymanager.data.database.dao.InvestmentTradeDao
import com.fidluc.moneymanager.data.database.dao.LedgerDao
import com.fidluc.moneymanager.data.database.entity.CorporateActionEntity
import com.fidluc.moneymanager.data.database.entity.InvestmentPositionEntity
import com.fidluc.moneymanager.data.database.entity.InvestmentTradeEntity
import com.fidluc.moneymanager.data.database.model.AccountType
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
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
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
    ),
    private val transactionRunner: TransactionRunner? = null
) {

    private suspend fun <T> runInTransaction(block: suspend () -> T): T =
        transactionRunner?.run(block) ?: block()

    private val positionMutationMutex = Mutex()

    fun observeAllPositions(): Flow<List<InvestmentPositionEntity>> =
        investmentDao.observeAllPositions().distinctUntilChanged()

    fun observePositionsByIntent(intentTag: IntentTag): Flow<List<InvestmentPositionEntity>> =
        investmentDao.observePositionsByIntent(intentTag).distinctUntilChanged()

    fun observeTotalPortfolioValue(accountId: Long? = null): Flow<Double> =
        (if (accountId == null) investmentDao.observeTotalPortfolioValue()
        else investmentDao.observeTotalPortfolioValueByAccount(accountId)).distinctUntilChanged()

    fun observeTotalInvestedAmount(accountId: Long? = null): Flow<Double> =
        (if (accountId == null) investmentDao.observeTotalInvestedAmount()
        else investmentDao.observeTotalInvestedAmountByAccount(accountId)).distinctUntilChanged()

    fun observeTotalUnrealizedPnl(accountId: Long? = null): Flow<Double> =
        (if (accountId == null) investmentDao.observeTotalUnrealizedPnl()
        else investmentDao.observeTotalUnrealizedPnlByAccount(accountId)).distinctUntilChanged()

    fun observeCorporateActionsBySymbol(symbol: String): Flow<List<CorporateActionEntity>> =
        investmentDao.observeCorporateActionsBySymbol(symbol).distinctUntilChanged()

    fun observeCorporateActionsBySymbolAndAssetType(
        symbol: String,
        assetType: String
    ): Flow<List<CorporateActionEntity>> =
        investmentDao.observeCorporateActionsBySymbolAndAssetType(symbol, assetType)
            .distinctUntilChanged()

    fun observeOrphanedDividendTotalBySymbol(
        symbol: String,
        assetType: String? = null
    ): Flow<Double> =
        investmentDao.observeOrphanedDividendTotalBySymbol(symbol, assetType).distinctUntilChanged()

    fun observeTradeById(tradeId: Long): Flow<InvestmentTradeEntity?> =
        (investmentTradeDao?.observeTradeById(tradeId) ?: flowOf(null)).distinctUntilChanged()

    suspend fun getTradeById(tradeId: Long): InvestmentTradeEntity? =
        withContext(ioDispatcher) { investmentTradeDao?.getTradeById(tradeId) }

    suspend fun getTradeByJournalId(journalId: Long): InvestmentTradeEntity? =
        withContext(ioDispatcher) { investmentTradeDao?.getTradeByJournalId(journalId) }

    fun observeTrades(accountId: Long? = null): Flow<List<InvestmentTradeEntity>> =
        (if (accountId == null) investmentTradeDao?.observeAllTrades() ?: flowOf(emptyList())
        else investmentTradeDao?.observeTradesByAccount(accountId) ?: flowOf(emptyList()))
            .distinctUntilChanged()

    fun observeTradesBySymbol(symbol: String): Flow<List<InvestmentTradeEntity>> =
        (investmentTradeDao?.observeTradesBySymbol(symbol) ?: flowOf(emptyList()))
            .distinctUntilChanged()

    fun observeTradesBetween(
        startTime: Long,
        endTime: Long,
        accountId: Long? = null
    ): Flow<List<InvestmentTradeEntity>> =
        (if (accountId == null) {
            investmentTradeDao?.observeTradesBetween(startTime, endTime) ?: flowOf(emptyList())
        } else {
            investmentTradeDao?.observeTradesByAccountBetween(accountId, startTime, endTime)
                ?: flowOf(emptyList())
        }).distinctUntilChanged()

    fun observeHoldingCount(
        brokerAccountId: Long,
        assetTypes: List<String> = listOf("EQUITY", "FIXED_DEPOSIT", "BOND", "ETF")
    ): Flow<Int> =
        investmentDao.observeAggregatedHoldingCountByAccount(
            accountId = brokerAccountId,
            assetTypes = assetTypes,
            intentTag = IntentTag.LONG_TERM
        ).distinctUntilChanged()

    fun observeTradeCount(accountId: Long): Flow<Int> =
        (investmentTradeDao?.observeTradeCountByAccount(accountId) ?: flowOf(0))
            .distinctUntilChanged()

    fun observeTradeCountBetween(
        accountId: Long,
        startTime: Long,
        endTime: Long
    ): Flow<Int> =
        (investmentTradeDao?.observeTradeCountByAccountBetween(accountId, startTime, endTime)
            ?: flowOf(0))
            .distinctUntilChanged()

    fun observeSwingTrades(
        accountId: Long? = null,
        tradeStatus: TradeStatus? = null
    ): Flow<List<InvestmentTradeEntity>> =
        (if (accountId == null) investmentTradeDao?.observeSwingTrades(tradeStatus) ?: flowOf(
            emptyList()
        )
        else investmentTradeDao?.observeSwingTradesByAccount(accountId, tradeStatus) ?: flowOf(
            emptyList()
        )).distinctUntilChanged()

    fun observeSwingRealizedNetPnl(accountId: Long? = null): Flow<Double> =
        (if (accountId == null) investmentTradeDao?.observeTotalRealizedNetPnl() ?: flowOf(0.0)
        else investmentTradeDao?.observeTotalRealizedNetPnlByAccount(accountId) ?: flowOf(0.0))
            .distinctUntilChanged()

    fun observeTradingChargesPaid(accountId: Long? = null): Flow<Double> =
        (if (accountId == null) investmentTradeDao?.observeTradingChargesPaid() ?: flowOf(0.0)
        else investmentTradeDao?.observeTradingChargesPaidByAccount(accountId) ?: flowOf(0.0))
            .distinctUntilChanged()

    fun observeWinningTradesCount(accountId: Long? = null): Flow<Int> =
        (if (accountId == null) investmentTradeDao?.observeWinningTradesCount() ?: flowOf(0)
        else investmentTradeDao?.observeWinningTradesCountByAccount(accountId) ?: flowOf(0))
            .distinctUntilChanged()

    fun observeLosingTradesCount(accountId: Long? = null): Flow<Int> =
        (if (accountId == null) investmentTradeDao?.observeLosingTradesCount() ?: flowOf(0)
        else investmentTradeDao?.observeLosingTradesCountByAccount(accountId) ?: flowOf(0))
            .distinctUntilChanged()

    fun observeClosedSwingTradesCount(accountId: Long? = null): Flow<Int> =
        (if (accountId == null) investmentTradeDao?.observeClosedSwingTradesCount() ?: flowOf(0)
        else investmentTradeDao?.observeClosedSwingTradesCountByAccount(accountId) ?: flowOf(0))
            .distinctUntilChanged()

    fun observeOpenSwingTradesCount(accountId: Long? = null): Flow<Int> =
        (if (accountId == null) investmentTradeDao?.observeOpenSwingTradesCount() ?: flowOf(0)
        else investmentTradeDao?.observeOpenSwingTradesCountByAccount(accountId) ?: flowOf(0))
            .distinctUntilChanged()

    fun observeLongTermHoldingsSummary(): Flow<LongTermSummaryTuple> =
        investmentDao.observeLongTermHoldingsSummary().distinctUntilChanged()

    /**
     * Aggregates identical stock and fixed-income holdings across accounts with weighted average buy price
     * and broker lot badges.
     */
    fun observeAggregatedHoldings(
        brokerAccountId: Long? = null,
        assetTypes: List<String> = listOf("EQUITY", "FIXED_DEPOSIT", "BOND", "ETF")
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
        val accountsFlow = accountDao?.observeAllAccountsIncludingArchived() ?: flowOf(emptyList())

        return combine(positionsFlow, accountsFlow) { positions, accounts ->
            val accountNameMap = accounts.associate { it.id to it.name }
            positions.groupBy { it.symbol.trim().uppercase() to it.assetType.trim().uppercase() }
                .map { (groupKey, scripPositions) ->
                    val symbol = groupKey.first
                    val totalQty = scripPositions.sumOf { it.quantity }
                    val totalCost = scripPositions.sumOf { it.quantity * it.averageBuyPrice }
                    val weightedAvg = if (totalQty > 0.0) totalCost / totalQty else 0.0
                    val latestPricePos = scripPositions.maxByOrNull { it.updatedAt }
                    val currentPrice = latestPricePos?.currentPrice ?: weightedAvg
                    val priceUpdatedAt = latestPricePos?.updatedAt ?: 0L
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
                        scripPositions.sumOf { pos ->
                            if (scripAssetType == "BOND" || !pos.isCumulative) {
                                val posPrincipal = if (pos.faceValue > 0.0) {
                                    pos.faceValue * pos.quantity
                                } else {
                                    pos.quantity * pos.averageBuyPrice
                                }
                                FixedIncomeCalculator.calculateSimpleAccruedInterest(
                                    principal = posPrincipal,
                                    annualRatePercent = pos.interestRate,
                                    startDate = pos.startDate,
                                    currentDate = now
                                )
                            } else {
                                val posPrincipal = pos.quantity * pos.averageBuyPrice
                                val compoundingPerYear =
                                    FixedIncomeCalculator.parseCompoundingPerYear(pos.compoundingFrequency)
                                FixedIncomeCalculator.calculateAccruedInterest(
                                    principal = posPrincipal,
                                    annualRatePercent = pos.interestRate,
                                    startDate = pos.startDate,
                                    currentDate = now,
                                    compoundingPerYear = compoundingPerYear
                                )
                            }
                        }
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
                        positionId = primaryPos?.id ?: 0L,
                        isCumulative = primaryPos?.isCumulative ?: true,
                        compoundingFrequency = primaryPos?.compoundingFrequency ?: "",
                        payoutBankAccountId = primaryPos?.payoutBankAccountId,
                        startDate = primaryPos?.startDate,
                        priceUpdatedAt = priceUpdatedAt
                    )
                }.sortedByDescending { it.currentMarketValue }
        }.distinctUntilChanged()
    }

    fun observeAggregatedHoldings(
        brokerAccountId: Long? = null,
        assetType: String
    ): Flow<List<AggregatedHolding>> = observeAggregatedHoldings(brokerAccountId, listOf(assetType))

    suspend fun getPositionById(positionId: Long): InvestmentPositionEntity? =
        withContext(ioDispatcher) { investmentDao.getPositionById(positionId) }

    suspend fun updatePrice(positionId: Long, newPrice: Double) = withContext(ioDispatcher) {
        require(newPrice.isFinite() && newPrice >= 0.0) {
            "Price must be a finite non-negative number."
        }
        runInTransaction {
            val pos = investmentDao.getPositionById(positionId) ?: return@runInTransaction
            val now = System.currentTimeMillis()
            val siblings = investmentDao.getPositionsBySymbol(pos.symbol)
                .filter { it.assetType.equals(pos.assetType, ignoreCase = true) }
            val toUpdate = siblings.ifEmpty { listOf(pos) }
            investmentDao.updatePositions(
                toUpdate.map { target ->
                    val updatedPnl =
                        FinancialMathUtils.roundFiat((newPrice - target.averageBuyPrice) * target.quantity)
                    target.copy(
                        currentPrice = newPrice,
                        unrealizedPnl = updatedPnl,
                        updatedAt = now
                    )
                }
            )
        }
    }

    suspend fun updatePriceForSymbol(
        symbol: String,
        newPrice: Double,
        assetType: String? = null
    ) = withContext(ioDispatcher) {
        require(newPrice.isFinite() && newPrice >= 0.0) {
            "Price must be a finite non-negative number."
        }
        runInTransaction {
            val positions = investmentDao.getPositionsBySymbol(symbol)
                .let { list ->
                    if (!assetType.isNullOrBlank()) {
                        list.filter { it.assetType.equals(assetType, ignoreCase = true) }
                    } else {
                        list
                    }
                }
            val now = System.currentTimeMillis()
            if (positions.isNotEmpty()) {
                investmentDao.updatePositions(
                    positions.map { pos ->
                        val updatedPnl =
                            FinancialMathUtils.roundFiat((newPrice - pos.averageBuyPrice) * pos.quantity)
                        pos.copy(
                            currentPrice = newPrice,
                            unrealizedPnl = updatedPnl,
                            updatedAt = now
                        )
                    }
                )
            }
        }
    }

    suspend fun updateFixedIncomePositionDetails(
        positionId: Long,
        newSymbol: String,
        newName: String,
        newAssetType: String,
        interestRate: Double,
        startDate: Long,
        maturityDate: Long?,
        compoundingFrequency: String,
        isCumulative: Boolean,
        faceValue: Double,
        payoutBankAccountId: Long?
    ) = withContext(ioDispatcher) {
        positionMutationMutex.withLock {
            runInTransaction {
                val existing = investmentDao.getPositionById(positionId)
                    ?: throw IllegalArgumentException("Position not found: $positionId")
                val cleanNew = newSymbol.trim().uppercase()
                require(cleanNew.isNotEmpty()) { "Symbol cannot be blank" }
                require(interestRate.isFinite() && interestRate >= 0.0) {
                    "Interest rate must be finite and non-negative."
                }
                require(faceValue.isFinite() && faceValue >= 0.0) {
                    "Face value must be finite and non-negative."
                }
                require(maturityDate == null || maturityDate >= startDate) {
                    "Maturity date cannot precede start date."
                }
                val cleanOld = existing.symbol.trim().uppercase()
                if (cleanNew != cleanOld) {
                    val matchingLotCount = investmentDao.countPositionsByAccountIntentSymbolAndType(
                        accountId = existing.accountId,
                        intentTag = existing.intentTag,
                        symbol = cleanOld,
                        assetType = existing.assetType
                    )
                    if (matchingLotCount > 1) {
                        throw IllegalStateException(
                            "Cannot rename symbol '$cleanOld' because multiple lots share the same broker account, intent, and asset type."
                        )
                    }
                }
                val stdName = newName.trim().ifBlank { cleanNew }.toStandardizedName()
                val curr = existing.currentPrice
                val pnl = FinancialMathUtils.roundFiat(
                    (curr - existing.averageBuyPrice) * existing.quantity
                )
                val now = System.currentTimeMillis()

                investmentDao.updatePosition(
                    existing.copy(
                        symbol = cleanNew,
                        name = stdName,
                        assetType = newAssetType,
                        currentPrice = curr,
                        unrealizedPnl = pnl,
                        interestRate = interestRate,
                        startDate = startDate,
                        maturityDate = maturityDate,
                        compoundingFrequency = compoundingFrequency,
                        isCumulative = isCumulative,
                        faceValue = faceValue,
                        payoutBankAccountId = payoutBankAccountId,
                        updatedAt = now
                    )
                )

                investmentTradeDao?.updateTradeMetadataForPosition(
                    accountId = existing.accountId,
                    intentTag = existing.intentTag.name,
                    oldSymbol = cleanOld,
                    newSymbol = cleanNew,
                    newName = stdName,
                    newAssetType = newAssetType,
                    originalAssetType = existing.assetType
                )

                if (cleanNew != cleanOld && accountDao != null) {
                    val remainingOldPositions = investmentDao.getPositionsBySymbol(cleanOld)
                    val oldAcc = accountDao.getAccountByNameAndTypeIncludingArchived(
                        "Portfolio: $cleanOld",
                        AccountType.ASSET
                    )
                    val existingNewAcc = accountDao.getAccountByNameAndTypeIncludingArchived(
                        "Portfolio: $cleanNew",
                        AccountType.ASSET
                    )
                    if (remainingOldPositions.isEmpty() && oldAcc != null && existingNewAcc == null) {
                        accountDao.updateAccount(
                            oldAcc.copy(
                                name = "Portfolio: $cleanNew",
                                updatedAt = now
                            )
                        )
                    } else if (oldAcc != null && ledgerDao != null) {
                        val positionTrades = investmentTradeDao?.getTradesForPosition(
                            accountId = existing.accountId,
                            intentTag = existing.intentTag.name,
                            symbol = cleanNew,
                            assetType = newAssetType
                        ).orEmpty()
                        if (positionTrades.isNotEmpty()) {
                            val hasHistoricalOrClosedLifecycle = positionTrades.any {
                                val isValidLongTermBuy =
                                    it.intentTag == IntentTag.LONG_TERM &&
                                            it.tradeType == TradeType.BUY &&
                                            (it.tradeStatus == TradeStatus.OPEN || it.tradeStatus == TradeStatus.CLOSED)
                                !isValidLongTermBuy && (
                                        it.tradeStatus != TradeStatus.OPEN ||
                                                it.tradeType != TradeType.BUY
                                        ) || it.journalId == null
                            }
                            val openQuantitySum = positionTrades.sumOf { it.quantity }
                            if (hasHistoricalOrClosedLifecycle ||
                                kotlin.math.abs(openQuantitySum - existing.quantity) > 0.0001
                            ) {
                                throw IllegalStateException(
                                    "Cannot rename symbol '$cleanOld' because historical or closed trades share this account, intent, and asset type. Ownership of individual purchase journals cannot be verified."
                                )
                            }
                            val journalIds = positionTrades.mapNotNull { it.journalId }.distinct()
                            val targetAccId = existingNewAcc?.id ?: accountDao.insertAccount(
                                com.fidluc.moneymanager.data.database.entity.AccountEntity(
                                    name = "Portfolio: $cleanNew",
                                    type = AccountType.ASSET,
                                    subType = com.fidluc.moneymanager.data.database.model.AccountSubType.SECURITY_HOLDING,
                                    currency = oldAcc.currency,
                                    includeInNetWorth = oldAcc.includeInNetWorth,
                                    isActive = true,
                                    createdAt = now,
                                    updatedAt = now
                                )
                            )
                            ledgerDao.reassignLedgerEntryAccountForJournals(
                                oldAccountId = oldAcc.id,
                                newAccountId = targetAccId,
                                journalIds = journalIds
                            )
                        }
                    }
                }
            }
        }
    }

    suspend fun updateHoldingDetails(
        oldSymbol: String,
        newSymbol: String,
        newName: String,
        newAssetType: String,
        newCurrentPrice: Double,
        newAverageBuyPrice: Double? = null,
        originalAssetType: String? = null
    ) = withContext(ioDispatcher) {
        positionMutationMutex.withLock {
            runInTransaction {
                val cleanOld = oldSymbol.trim().uppercase()
                val cleanNew = newSymbol.trim().uppercase()
                require(cleanNew.isNotEmpty()) { "Symbol cannot be blank" }
                require(newCurrentPrice.isFinite() && newCurrentPrice >= 0.0) {
                    "Current price must be finite and non-negative."
                }
                if (newAverageBuyPrice != null) {
                    require(newAverageBuyPrice.isFinite() && newAverageBuyPrice >= 0.0) {
                        "Average buy price must be finite and non-negative."
                    }
                }
                val stdName = newName.trim().ifBlank { cleanNew }.toStandardizedName()
                val now = System.currentTimeMillis()

                val positions = investmentDao.getPositionsBySymbol(cleanOld)
                    .let { list ->
                        if (!originalAssetType.isNullOrBlank()) {
                            list.filter {
                                it.assetType.equals(originalAssetType, ignoreCase = true)
                            }
                        } else {
                            list
                        }
                    }
                if (positions.isNotEmpty()) {
                    investmentDao.updatePositions(
                        positions.map { pos ->
                            val avg = if (newAverageBuyPrice != null && newAverageBuyPrice > 0.0) {
                                newAverageBuyPrice
                            } else {
                                pos.averageBuyPrice
                            }
                            val curr =
                                if (newCurrentPrice >= 0.0) newCurrentPrice else pos.currentPrice
                            val pnl = FinancialMathUtils.roundFiat((curr - avg) * pos.quantity)
                            pos.copy(
                                symbol = cleanNew,
                                name = stdName,
                                assetType = newAssetType,
                                averageBuyPrice = avg,
                                currentPrice = curr,
                                unrealizedPnl = pnl,
                                updatedAt = now
                            )
                        }
                    )
                }

                // Capture and validate source trades before mutating symbol metadata so
                // destination holdings/trades are never mixed into reassignment checks.
                val preUpdateJournalIdsToReassign = mutableListOf<Long>()
                val shouldCheckSplitReassign =
                    cleanNew != cleanOld && accountDao != null && ledgerDao != null && positions.isNotEmpty()
                if (shouldCheckSplitReassign) {
                    val remainingOldPositionsBeforeUpdate =
                        investmentDao.getPositionsBySymbol(cleanOld)
                            .filterNot { pos -> positions.any { it.id == pos.id } }
                    val oldAccPre = accountDao.getAccountByNameAndTypeIncludingArchived(
                        "Portfolio: $cleanOld",
                        AccountType.ASSET
                    )
                    val existingNewAccPre = accountDao.getAccountByNameAndTypeIncludingArchived(
                        "Portfolio: $cleanNew",
                        AccountType.ASSET
                    )
                    val willSplitReassign = oldAccPre != null &&
                            !(remainingOldPositionsBeforeUpdate.isEmpty() && existingNewAccPre == null)
                    if (willSplitReassign) {
                        for ((key, groupPositions) in positions.groupBy { it.accountId to it.intentTag }) {
                            val (accId, intentTag) = key
                            val sourceAssetType = groupPositions.firstOrNull()?.assetType
                                ?: originalAssetType
                                ?: newAssetType
                            val positionTrades = investmentTradeDao?.getTradesForPosition(
                                accountId = accId,
                                intentTag = intentTag.name,
                                symbol = cleanOld,
                                assetType = sourceAssetType
                            ).orEmpty()
                            if (positionTrades.isNotEmpty()) {
                                val hasHistoricalOrClosedLifecycle = positionTrades.any {
                                    val isValidLongTermBuy =
                                        it.intentTag == IntentTag.LONG_TERM &&
                                                it.tradeType == TradeType.BUY &&
                                                (it.tradeStatus == TradeStatus.OPEN || it.tradeStatus == TradeStatus.CLOSED)
                                    !isValidLongTermBuy && (
                                            it.tradeStatus != TradeStatus.OPEN ||
                                                    it.tradeType != TradeType.BUY
                                            ) || it.journalId == null
                                }
                                val openQuantitySum = positionTrades.sumOf { it.quantity }
                                val expectedQuantitySum = groupPositions.sumOf { it.quantity }
                                if (hasHistoricalOrClosedLifecycle ||
                                    kotlin.math.abs(openQuantitySum - expectedQuantitySum) > 0.0001
                                ) {
                                    throw IllegalStateException(
                                        "Cannot rename symbol '$cleanOld' because historical or closed trades share this account, intent, and asset type. Ownership of individual purchase journals cannot be verified."
                                    )
                                }
                                preUpdateJournalIdsToReassign.addAll(positionTrades.mapNotNull { it.journalId })
                            }
                        }
                    }
                }

                investmentTradeDao?.updateTradeMetadataForSymbol(
                    oldSymbol = cleanOld,
                    newSymbol = cleanNew,
                    newName = stdName,
                    newAssetType = newAssetType,
                    originalAssetType = originalAssetType
                )

                if (cleanNew != cleanOld && accountDao != null) {
                    val remainingOldPositions = investmentDao.getPositionsBySymbol(cleanOld)
                    val oldAcc = accountDao.getAccountByNameAndTypeIncludingArchived(
                        "Portfolio: $cleanOld",
                        AccountType.ASSET
                    )
                    val existingNewAcc = accountDao.getAccountByNameAndTypeIncludingArchived(
                        "Portfolio: $cleanNew",
                        AccountType.ASSET
                    )
                    // Only rename the shared Portfolio account when no holdings remain under cleanOld and no target exists.
                    if (remainingOldPositions.isEmpty() && oldAcc != null && existingNewAcc == null) {
                        accountDao.updateAccount(
                            oldAcc.copy(
                                name = "Portfolio: $cleanNew",
                                updatedAt = now
                            )
                        )
                    } else if (oldAcc != null && ledgerDao != null && positions.isNotEmpty()) {
                        val distinctJournalIds = preUpdateJournalIdsToReassign.distinct()
                        if (distinctJournalIds.isNotEmpty()) {
                            val targetAccId = existingNewAcc?.id ?: accountDao.insertAccount(
                                com.fidluc.moneymanager.data.database.entity.AccountEntity(
                                    name = "Portfolio: $cleanNew",
                                    type = AccountType.ASSET,
                                    subType = com.fidluc.moneymanager.data.database.model.AccountSubType.SECURITY_HOLDING,
                                    currency = oldAcc.currency,
                                    includeInNetWorth = oldAcc.includeInNetWorth,
                                    isActive = true,
                                    createdAt = now,
                                    updatedAt = now
                                )
                            )
                            ledgerDao.reassignLedgerEntryAccountForJournals(
                                oldAccountId = oldAcc.id,
                                newAccountId = targetAccId,
                                journalIds = distinctJournalIds
                            )
                        }
                    }
                }
            }
        }
    }

    suspend fun convertHoldingToSwingTrade(symbol: String, assetType: String? = null): Int =
        runInTransaction { tradingEngine.convertHoldingToSwingTrade(symbol, assetType) }

    suspend fun liquidateFixedIncomePosition(
        positionId: Long,
        destinationBankAccountId: Long,
        finalSettlementAmount: Double,
        settlementDate: Long = System.currentTimeMillis(),
        isEarlyBreak: Boolean = false,
        penaltyAmount: Double = 0.0
    ): Long = runInTransaction {
        fixedIncomeEngine.liquidateFixedIncomePosition(
            positionId = positionId,
            destinationBankAccountId = destinationBankAccountId,
            finalSettlementAmount = finalSettlementAmount,
            settlementDate = settlementDate,
            isEarlyBreak = isEarlyBreak,
            penaltyAmount = penaltyAmount
        )
    }

    suspend fun buySecurityFromBrokerageWallet(
        brokerageAccountId: Long,
        symbol: String,
        name: String,
        assetType: String = "EQUITY",
        intentTag: IntentTag = IntentTag.LONG_TERM,
        quantity: Double,
        buyPrice: Double,
        currentPrice: Double = buyPrice,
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
    ): Long = runInTransaction {
        tradingEngine.buySecurityFromBrokerageWallet(
            brokerageAccountId = brokerageAccountId,
            symbol = symbol,
            name = name,
            assetType = assetType,
            intentTag = intentTag,
            quantity = quantity,
            buyPrice = buyPrice,
            currentPrice = currentPrice,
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
    }

    suspend fun importPortfolioHoldings(
        brokerageAccountId: Long,
        rows: List<ParsedHoldingRow>,
        mode: HoldingImportMode,
        intentTag: IntentTag = IntentTag.LONG_TERM,
        isOpeningBalance: Boolean = true
    ): InvestmentTradingEngine.PortfolioImportResult = runInTransaction {
        tradingEngine.importPortfolioHoldings(
            brokerageAccountId = brokerageAccountId,
            rows = rows,
            mode = mode,
            intentTag = intentTag,
            isOpeningBalance = isOpeningBalance
        )
    }

    suspend fun sellSecurityToBrokerageWallet(
        positionId: Long,
        sharesToSell: Double,
        sellPrice: Double,
        brokerageFee: Double = 0.0,
        taxes: Double = 0.0,
        destinationAccountId: Long,
        saleDate: Long = System.currentTimeMillis()
    ): Long = runInTransaction {
        tradingEngine.sellSecurityToBrokerageWallet(
            positionId = positionId,
            sharesToSell = sharesToSell,
            sellPrice = sellPrice,
            brokerageFee = brokerageFee,
            taxes = taxes,
            destinationAccountId = destinationAccountId,
            saleDate = saleDate
        )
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
        notes: String = "",
        sinkingFundAssetId: Long? = null
    ): Long = runInTransaction {
        tradingEngine.recordTradeWithDoubleEntry(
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
    }

    suspend fun voidSecurityTrade(
        tradeId: Long,
        reason: String = "Voided by user"
    ) = runInTransaction { tradingEngine.voidTrade(tradeId = tradeId, reason = reason) }

    suspend fun editSecurityTrade(
        oldTradeId: Long,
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
    ): Long = runInTransaction {
        tradingEngine.replaceTrade(
            oldTradeId = oldTradeId,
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
    ): Long = runInTransaction {
        tradingEngine.recordOpenSwingTradeWithDoubleEntry(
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
    }

    suspend fun closeSwingTradeWithDoubleEntry(
        tradeId: Long,
        exitPrice: Double,
        exitTimestamp: Long = System.currentTimeMillis(),
        exitBrokerage: Double = 0.0,
        exitStt: Double = 0.0,
        exitOtherCharges: Double = 0.0,
        destinationAccountId: Long? = null,
        exitQuantity: Double? = null,
        exitExchangeCharges: Double = 0.0,
        exitGst: Double = 0.0,
        exitDpCharges: Double = 0.0
    ): Long = runInTransaction {
        tradingEngine.closeSwingTradeWithDoubleEntry(
            tradeId = tradeId,
            exitPrice = exitPrice,
            exitTimestamp = exitTimestamp,
            exitBrokerage = exitBrokerage,
            exitStt = exitStt,
            exitOtherCharges = exitOtherCharges,
            destinationAccountId = destinationAccountId,
            exitQuantity = exitQuantity,
            exitExchangeCharges = exitExchangeCharges,
            exitGst = exitGst,
            exitDpCharges = exitDpCharges
        )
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
    ): Long = runInTransaction {
        tradingEngine.recordCompletedSwingTradeWithDoubleEntry(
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
    }

    suspend fun recordDividendForSymbolWithDoubleEntry(
        symbol: String,
        brokerAccountId: Long?,
        destinationBankAccountId: Long,
        grossAmount: Double,
        taxWithheld: Double = 0.0,
        dividendDate: Long = System.currentTimeMillis(),
        notes: String = "",
        assetType: String? = null
    ): Long = runInTransaction {
        corporateActionProcessor.recordDividendForSymbolWithDoubleEntry(
            symbol = symbol,
            brokerAccountId = brokerAccountId,
            destinationBankAccountId = destinationBankAccountId,
            grossAmount = grossAmount,
            taxWithheld = taxWithheld,
            dividendDate = dividendDate,
            notes = notes,
            assetType = assetType
        )
    }

    suspend fun recordStockSplit(
        symbol: String,
        brokerAccountId: Long? = null,
        ratioNumerator: Double,
        ratioDenominator: Double,
        splitDate: Long = System.currentTimeMillis(),
        notes: String = "",
        assetType: String? = null
    ): Long = positionMutationMutex.withLock {
        runInTransaction {
            corporateActionProcessor.recordStockSplit(
                symbol = symbol,
                brokerAccountId = brokerAccountId,
                ratioNumerator = ratioNumerator,
                ratioDenominator = ratioDenominator,
                splitDate = splitDate,
                notes = notes,
                assetType = assetType
            )
        }
    }

    suspend fun recordBonusShares(
        symbol: String,
        brokerAccountId: Long? = null,
        bonusRatioNumerator: Double,
        bonusRatioDenominator: Double,
        bonusDate: Long = System.currentTimeMillis(),
        notes: String = "",
        assetType: String? = null
    ): Long = positionMutationMutex.withLock {
        runInTransaction {
            corporateActionProcessor.recordBonusShares(
                symbol = symbol,
                brokerAccountId = brokerAccountId,
                bonusRatioNumerator = bonusRatioNumerator,
                bonusRatioDenominator = bonusRatioDenominator,
                bonusDate = bonusDate,
                notes = notes,
                assetType = assetType
            )
        }
    }
}
