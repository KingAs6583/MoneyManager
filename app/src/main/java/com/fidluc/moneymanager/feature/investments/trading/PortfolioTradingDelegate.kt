package com.fidluc.moneymanager.feature.investments.trading

import com.fidluc.moneymanager.core.utils.SingleFlightGuard
import com.fidluc.moneymanager.data.database.entity.InvestmentTradeEntity
import com.fidluc.moneymanager.data.database.model.AggregatedHolding
import com.fidluc.moneymanager.data.database.model.IntentTag
import com.fidluc.moneymanager.data.database.model.TradeType
import com.fidluc.moneymanager.data.repository.InvestmentRepository
import com.fidluc.moneymanager.feature.investments.PortfolioChip
import com.fidluc.moneymanager.feature.investments.PortfolioMetricsUiState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Domain delegate managing market securities, multi-broker aggregation, swing trading,
 * and order book state. Slices responsibilities away from InvestmentsViewModel to eliminate
 * God ViewModels and prevent multi-flow combine() recomposition storms.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class PortfolioTradingDelegate(
    private val investmentRepository: InvestmentRepository,
    private val coroutineScope: CoroutineScope,
    private val onMessage: (String) -> Unit
) {
    private val _selectedBrokerId = MutableStateFlow<Long?>(null)
    val selectedBrokerId: StateFlow<Long?> = _selectedBrokerId.asStateFlow()

    private val _selectedPortfolioChip = MutableStateFlow(PortfolioChip.HOLDINGS)
    val selectedPortfolioChip: StateFlow<PortfolioChip> = _selectedPortfolioChip.asStateFlow()

    private val tradeSubmissionGuard = SingleFlightGuard()

    fun selectBrokerFilter(brokerId: Long?) {
        _selectedBrokerId.value = brokerId
    }

    fun selectPortfolioChip(chip: PortfolioChip) {
        _selectedPortfolioChip.value = chip
    }

    // Discrete StateFlow 1: Equity & Crypto Holdings (Only re-emits when holdings or selected broker change)
    val equityHoldings: StateFlow<List<AggregatedHolding>> = _selectedBrokerId
        .flatMapLatest { brokerId ->
            investmentRepository.observeAggregatedHoldings(
                brokerId,
                listOf("EQUITY", "ETF", "CRYPTO")
            )
        }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = coroutineScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = emptyList()
        )

    // Discrete StateFlow 1B: Fixed Income Holdings (Fixed Deposits, Bonds, SGBs)
    val fixedIncomeHoldings: StateFlow<List<AggregatedHolding>> = _selectedBrokerId
        .flatMapLatest { brokerId ->
            investmentRepository.observeAggregatedHoldings(
                brokerId,
                listOf("FIXED_DEPOSIT", "BOND", "SGB")
            )
        }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = coroutineScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = emptyList()
        )

    // Discrete StateFlow 2: Mutual Funds (Only re-emits when mutual fund positions change)
    val mutualFunds: StateFlow<List<AggregatedHolding>> = _selectedBrokerId
        .flatMapLatest { brokerId ->
            investmentRepository.observeAggregatedHoldings(brokerId, "MUTUAL_FUND")
        }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = coroutineScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = emptyList()
        )

    // Discrete StateFlow 3: Swing Trades (Only re-emits when swing trades update)
    val swingTrades: StateFlow<List<InvestmentTradeEntity>> = _selectedBrokerId
        .flatMapLatest { brokerId ->
            investmentRepository.observeSwingTrades(brokerId)
        }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = coroutineScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = emptyList()
        )

    // Discrete StateFlow 4: Order Book History (Only re-emits when new orders execute)
    val orderBookTrades: StateFlow<List<InvestmentTradeEntity>> = _selectedBrokerId
        .flatMapLatest { brokerId ->
            investmentRepository.observeTrades(brokerId)
        }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = coroutineScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = emptyList()
        )

    private data class ValuationTuple(
        val totalValue: Double,
        val totalInvested: Double,
        val totalUnrealized: Double
    )

    private data class SwingCountsTuple(
        val wins: Int,
        val losses: Int,
        val closedSwings: Int,
        val openSwings: Int
    )

    private data class SwingStatsTuple(
        val swingNetPnl: Double,
        val feesPaid: Double,
        val wins: Int,
        val losses: Int,
        val closedSwings: Int,
        val openSwings: Int
    )

    // Discrete StateFlow 5: Hero Card Portfolio Metrics
    val portfolioMetrics: StateFlow<PortfolioMetricsUiState> = _selectedBrokerId
        .flatMapLatest { brokerId ->
            val valuationFlow = combine(
                investmentRepository.observeTotalPortfolioValue(brokerId),
                investmentRepository.observeTotalInvestedAmount(brokerId),
                investmentRepository.observeTotalUnrealizedPnl(brokerId)
            ) { totalVal, totalInvested, totalUnrealized ->
                ValuationTuple(totalVal, totalInvested, totalUnrealized)
            }

            val swingCountFlow = combine(
                investmentRepository.observeWinningTradesCount(brokerId),
                investmentRepository.observeLosingTradesCount(brokerId),
                investmentRepository.observeClosedSwingTradesCount(brokerId),
                investmentRepository.observeOpenSwingTradesCount(brokerId)
            ) { wins, losses, closedCount, openCount ->
                SwingCountsTuple(wins, losses, closedCount, openCount)
            }

            val swingStatsFlow = combine(
                investmentRepository.observeSwingRealizedNetPnl(brokerId),
                investmentRepository.observeTradingChargesPaid(brokerId),
                swingCountFlow
            ) { swingNet, fees, counts ->
                SwingStatsTuple(
                    swingNetPnl = swingNet,
                    feesPaid = fees,
                    wins = counts.wins,
                    losses = counts.losses,
                    closedSwings = counts.closedSwings,
                    openSwings = counts.openSwings
                )
            }

            combine(valuationFlow, swingStatsFlow) { valTuple, statsTuple ->
                PortfolioMetricsUiState(
                    totalPortfolioValue = valTuple.totalValue,
                    totalInvestedAmount = valTuple.totalInvested,
                    totalUnrealizedPnl = valTuple.totalUnrealized,
                    tradingNetPnl = statsTuple.swingNetPnl,
                    tradingChargesPaid = statsTuple.feesPaid,
                    winningTradesCount = statsTuple.wins,
                    losingTradesCount = statsTuple.losses,
                    closedSwingTradesCount = statsTuple.closedSwings,
                    openSwingTradesCount = statsTuple.openSwings,
                    isLoading = false
                )
            }
        }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = coroutineScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = PortfolioMetricsUiState(isLoading = true)
        )

    fun recordTrade(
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
        sinkingFundAssetId: Long? = null,
        onSuccess: () -> Unit = {}
    ) {
        if (!tradeSubmissionGuard.tryAcquire()) return
        coroutineScope.launch {
            try {
                investmentRepository.recordTradeWithDoubleEntry(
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
                onMessage("${tradeType.name} order executed for $symbol ($quantity units)")
                onSuccess()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                onMessage(e.message ?: "Failed to execute trade")
            } finally {
                tradeSubmissionGuard.release()
            }
        }
    }

    fun recordOpenSwingTrade(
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
        entryTimestamp: Long = System.currentTimeMillis(),
        notes: String = "",
        onSuccess: () -> Unit = {}
    ) {
        if (!tradeSubmissionGuard.tryAcquire()) return
        coroutineScope.launch {
            try {
                investmentRepository.recordOpenSwingTradeWithDoubleEntry(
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
                    tradeDate = entryTimestamp,
                    notes = notes
                )
                onMessage("Active Swing position entered for $symbol ($quantity units)")
                onSuccess()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                onMessage(e.message ?: "Failed to record swing trade")
            } finally {
                tradeSubmissionGuard.release()
            }
        }
    }

    fun closeSwingTrade(
        tradeId: Long,
        exitPrice: Double,
        exitBrokerage: Double = 0.0,
        exitStt: Double = 0.0,
        exitOtherCharges: Double = 0.0,
        exitTimestamp: Long = System.currentTimeMillis(),
        destinationAccountId: Long? = null,
        exitQuantity: Double? = null,
        exitExchangeCharges: Double = 0.0,
        exitGst: Double = 0.0,
        exitDpCharges: Double = 0.0,
        onSuccess: () -> Unit = {}
    ) {
        if (!tradeSubmissionGuard.tryAcquire()) return
        coroutineScope.launch {
            try {
                investmentRepository.closeSwingTradeWithDoubleEntry(
                    tradeId = tradeId,
                    exitPrice = exitPrice,
                    exitBrokerage = exitBrokerage,
                    exitStt = exitStt,
                    exitOtherCharges = exitOtherCharges,
                    exitTimestamp = exitTimestamp,
                    destinationAccountId = destinationAccountId,
                    exitQuantity = exitQuantity,
                    exitExchangeCharges = exitExchangeCharges,
                    exitGst = exitGst,
                    exitDpCharges = exitDpCharges
                )
                onMessage("Swing trade closed at price $exitPrice")
                onSuccess()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                onMessage(e.message ?: "Failed to close swing trade")
            } finally {
                tradeSubmissionGuard.release()
            }
        }
    }

    fun recordCompletedSwingTrade(
        brokerAccountId: Long,
        symbol: String,
        companyName: String,
        quantity: Double,
        entryPrice: Double,
        exitPrice: Double,
        entryTimestamp: Long,
        exitTimestamp: Long = System.currentTimeMillis(),
        totalCharges: Double = 0.0,
        notes: String = "",
        onSuccess: () -> Unit = {}
    ) {
        if (!tradeSubmissionGuard.tryAcquire()) return
        coroutineScope.launch {
            try {
                investmentRepository.recordCompletedSwingTradeWithDoubleEntry(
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
                onMessage("Completed swing trade recorded with balanced double-entry.")
                onSuccess()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                onMessage(e.message ?: "Failed to record completed trade")
            } finally {
                tradeSubmissionGuard.release()
            }
        }
    }
}
