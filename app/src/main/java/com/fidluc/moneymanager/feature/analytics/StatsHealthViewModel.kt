package com.fidluc.moneymanager.feature.analytics

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.fidluc.moneymanager.core.utils.FiscalYearStartMonth
import com.fidluc.moneymanager.core.utils.LocaleCurrencyHelper
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.LongTermSummaryTuple
import com.fidluc.moneymanager.data.repository.AccountRepository
import com.fidluc.moneymanager.data.repository.InvestmentRepository
import com.fidluc.moneymanager.data.repository.TransactionRepository
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn

/**
 * Focused ViewModel for Stats -> Health tab.
 * Uses scalar SQLite SUM queries for month comparisons (zero category GROUP BY overhead).
 */
class StatsHealthViewModel(
    accountRepository: AccountRepository,
    transactionRepository: TransactionRepository,
    investmentRepository: InvestmentRepository,
    fiscalYearStartMonthFlow: Flow<FiscalYearStartMonth> = flowOf(
        LocaleCurrencyHelper.getDefaultFiscalYearStartMonth()
    )
) : ViewModel() {

    private val fyStartMonthDistinct: Flow<FiscalYearStartMonth> =
        fiscalYearStartMonthFlow.distinctUntilChanged()

    private val _currentMonthKey = MutableStateFlow(currentMonthKey())

    fun refreshCurrentPeriod() {
        _currentMonthKey.value = currentMonthKey()
    }

    private data class NetWorthSnapshot(
        val netWorth: Double,
        val totalAssets: Double,
        val totalLiabilities: Double,
        val liquidCash: Double
    )

    private val netWorthSnapshotFlow: Flow<NetWorthSnapshot> = combine(
        accountRepository.observeNetWorth(),
        accountRepository.observeAccountBalances(),
        accountRepository.observeTotalLiquidCash()
    ) { netWorth, balances, liquidCash ->
        val totalAssets = balances
            .filter { it.accountType == AccountType.ASSET && it.includeInNetWorth }
            .sumOf { it.currentBalance }
        val totalLiabilities = balances
            .filter { it.accountType == AccountType.LIABILITY && it.includeInNetWorth }
            .sumOf { it.currentBalance }
        NetWorthSnapshot(netWorth, totalAssets, totalLiabilities, liquidCash)
    }.flowOn(Dispatchers.Default)

    private data class MonthComparisonSnapshot(
        val label: String,
        val lastMonthIncome: Double,
        val lastMonthExpenses: Double,
        val prevMonthIncome: Double,
        val prevMonthExpenses: Double,
        val isMtdFallback: Boolean,
        val elapsedDays: Int,
        val daysInMonth: Int
    )

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private val monthComparisonFlow: Flow<MonthComparisonSnapshot> = combine(
        fyStartMonthDistinct,
        _currentMonthKey
    ) { fyStart, monthKey ->
        fyStart.calendarMonth to monthKey
    }.distinctUntilChanged().flatMapLatest { (fyCalMonth, _) ->
        val lastClosed = StatsDateHelper.computePeriodBoundary(
            preset = SplitPeriodPreset.MONTH,
            offset = -1,
            fyStartMonth = fyCalMonth
        )
        val currentMtd = StatsDateHelper.computePeriodBoundary(
            preset = SplitPeriodPreset.MONTH,
            offset = 0,
            fyStartMonth = fyCalMonth
        )
        combine(
            transactionRepository.observeTotalIncomeBetween(
                lastClosed.startTime,
                lastClosed.endTime
            ),
            transactionRepository.observeTotalExpenseBetween(
                lastClosed.startTime,
                lastClosed.endTime
            ),
            transactionRepository.observeTotalIncomeBetween(
                lastClosed.prevStartTime,
                lastClosed.prevEndTime
            ),
            transactionRepository.observeTotalExpenseBetween(
                lastClosed.prevStartTime,
                lastClosed.prevEndTime
            ),
            combine(
                transactionRepository.observeTotalIncomeBetween(
                    currentMtd.startTime,
                    currentMtd.endTime
                ),
                transactionRepository.observeTotalExpenseBetween(
                    currentMtd.startTime,
                    currentMtd.endTime
                )
            ) { mtdInc, mtdExp -> mtdInc to mtdExp }
        ) { lastIncome, lastExpenses, prevIncome, prevExpenses, (mtdIncome, mtdExpenses) ->
            val useMtd =
                lastIncome == 0.0 && lastExpenses == 0.0 && (mtdIncome > 0.0 || mtdExpenses > 0.0)
            if (useMtd) {
                MonthComparisonSnapshot(
                    label = currentMtd.label,
                    lastMonthIncome = mtdIncome,
                    lastMonthExpenses = mtdExpenses,
                    prevMonthIncome = lastIncome,
                    prevMonthExpenses = lastExpenses,
                    isMtdFallback = true,
                    elapsedDays = currentMtd.elapsedDays,
                    daysInMonth = currentMtd.daysCount
                )
            } else {
                MonthComparisonSnapshot(
                    label = lastClosed.label,
                    lastMonthIncome = lastIncome,
                    lastMonthExpenses = lastExpenses,
                    prevMonthIncome = prevIncome,
                    prevMonthExpenses = prevExpenses,
                    isMtdFallback = false,
                    elapsedDays = lastClosed.daysCount,
                    daysInMonth = lastClosed.daysCount
                )
            }
        }
    }.flowOn(Dispatchers.Default)

    private data class TradingIntelSnapshot(
        val swingRealizedPnl: Double,
        val swingClosedTradeCount: Int,
        val longTermSummary: LongTermSummaryTuple
    )

    private val tradingIntelFlow: Flow<TradingIntelSnapshot> = combine(
        investmentRepository.observeSwingRealizedNetPnl(),
        investmentRepository.observeWinningTradesCount(),
        investmentRepository.observeLosingTradesCount(),
        investmentRepository.observeLongTermHoldingsSummary()
    ) { swingPnl, winningCount, losingCount, ltSummary ->
        TradingIntelSnapshot(
            swingRealizedPnl = swingPnl,
            swingClosedTradeCount = winningCount + losingCount,
            longTermSummary = ltSummary
        )
    }.flowOn(Dispatchers.Default)

    private val _trajectoryTimeframe =
        kotlinx.coroutines.flow.MutableStateFlow(TrendsTimeframe.SIX_M)

    fun setTrajectoryTimeframe(timeframe: TrendsTimeframe) {
        if (timeframe == TrendsTimeframe.SIX_M || timeframe == TrendsTimeframe.TWELVE_M || timeframe == TrendsTimeframe.FY) {
            _trajectoryTimeframe.value = timeframe
        }
    }

    private data class TrajectoryQueryKey(
        val timeframe: TrendsTimeframe,
        val fyCalMonth: Int,
        val monthKey: Int
    )

    private data class TrajectoryResult(
        val timeframe: TrendsTimeframe,
        val trajectory: NetWorthTrajectory
    )

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private val netWorthTrajectoryFlow: Flow<TrajectoryResult> =
        combine(
            _trajectoryTimeframe,
            fyStartMonthDistinct,
            _currentMonthKey
        ) { timeframe, fyStart, monthKey ->
            TrajectoryQueryKey(timeframe, fyStart.calendarMonth, monthKey)
        }.distinctUntilChanged().flatMapLatest { (timeframe, fyCalMonth, _) ->
            val schedule = StatsDateHelper.computeTrendsSchedule(
                timeframe = timeframe,
                fyStartMonth = fyCalMonth
            )
            combine(
                accountRepository.observeNetWorth(),
                transactionRepository.observeMonthlyIncomeBetween(
                    schedule.startTime,
                    schedule.endTime
                ),
                transactionRepository.observeMonthlySpendingBetween(
                    schedule.startTime,
                    schedule.endTime
                )
            ) { currentNetWorth, incomeTuples, spendingTuples ->
                TrajectoryResult(
                    timeframe = timeframe,
                    trajectory = StatsHealthCalculator.computeNetWorthTrajectory(
                        currentNetWorth = currentNetWorth,
                        schedule = schedule,
                        incomeTuples = incomeTuples,
                        spendingTuples = spendingTuples
                    )
                )
            }
        }.flowOn(Dispatchers.Default)

    val overviewUiState: StateFlow<StatsOverviewUiState> = combine(
        netWorthSnapshotFlow,
        monthComparisonFlow,
        tradingIntelFlow,
        accountRepository.observeCreditCardUtilization(),
        netWorthTrajectoryFlow
    ) { nwSnapshot, monthComp, trading, creditCards, (currentTrajectoryTimeframe, trajectory) ->
        val digestSaved =
            (monthComp.lastMonthIncome - monthComp.lastMonthExpenses).coerceAtLeast(0.0)
        val digestSavingsRate = if (monthComp.lastMonthIncome > 0.0) {
            ((monthComp.lastMonthIncome - monthComp.lastMonthExpenses) / monthComp.lastMonthIncome) * 100.0
        } else {
            0.0
        }
        val digestNetWorthDelta = monthComp.lastMonthIncome - monthComp.lastMonthExpenses

        // Prevent Day-1..9 MTD partial spend from inflating runway to thousands of days
        val normalizedMonthlyExpenses = if (monthComp.isMtdFallback && monthComp.elapsedDays < 10) {
            (monthComp.lastMonthExpenses / monthComp.elapsedDays.coerceAtLeast(1)) * monthComp.daysInMonth
        } else {
            monthComp.lastMonthExpenses
        }
        val liquidCashDays = StatsHealthCalculator.computeLiquidRunwayDays(
            liquidCash = nwSnapshot.liquidCash,
            monthlyExpenses = normalizedMonthlyExpenses
        )

        val configuredCards = creditCards.filter { it.creditLimit > 0.0 }
        val totalCreditBalance = configuredCards.sumOf { it.currentBalance.coerceAtLeast(0.0) }
        val totalCreditLimit = configuredCards.sumOf { it.creditLimit }
        val creditUtilizationPct = if (totalCreditLimit > 0.0) {
            (totalCreditBalance / totalCreditLimit) * 100.0
        } else {
            0.0
        }

        val hasActivity = nwSnapshot.totalAssets > 0.0 ||
                nwSnapshot.totalLiabilities > 0.0 ||
                monthComp.lastMonthIncome > 0.0 ||
                monthComp.lastMonthExpenses > 0.0

        val lt = trading.longTermSummary
        val cagrResult = StatsHealthCalculator.computeLongTermReturn(lt)
        val health = StatsHealthCalculator.computeHealthScore(
            savingsRate = digestSavingsRate,
            liquidCashDays = liquidCashDays,
            totalAssets = nwSnapshot.totalAssets,
            totalLiabilities = nwSnapshot.totalLiabilities,
            creditUtilizationPct = creditUtilizationPct,
            hasCreditCards = creditCards.isNotEmpty(),
            hasFinancialActivity = hasActivity,
            hasConfiguredCreditLimit = configuredCards.isNotEmpty() && configuredCards.size == creditCards.size
        )

        StatsOverviewUiState(
            netWorth = nwSnapshot.netWorth,
            totalAssets = nwSnapshot.totalAssets,
            totalLiabilities = nwSnapshot.totalLiabilities,
            liquidCash = nwSnapshot.liquidCash,
            creditCards = creditCards.toImmutableList(),
            healthScore = health.score,
            healthGrade = health.grade,
            healthStatusLabel = health.statusLabel,
            scoreBreakdown = health.breakdown,
            digestMonthLabel = monthComp.label,
            digestIncome = monthComp.lastMonthIncome,
            digestExpenses = monthComp.lastMonthExpenses,
            digestSaved = digestSaved,
            digestSavingsRate = digestSavingsRate,
            digestNetWorthDelta = digestNetWorthDelta,
            trajectoryTimeframe = currentTrajectoryTimeframe,
            prevMonthIncome = monthComp.prevMonthIncome,
            prevMonthExpenses = monthComp.prevMonthExpenses,
            liquidCashDays = liquidCashDays,
            creditUtilizationPct = creditUtilizationPct,
            isMtdFallback = monthComp.isMtdFallback,
            swingRealizedPnl = trading.swingRealizedPnl,
            swingClosedTradeCount = trading.swingClosedTradeCount,
            longTermCagr = cagrResult.first,
            longTermHoldingCount = lt.holdingCount,
            longTermCostBasis = lt.totalCostBasis,
            longTermCurrentValue = lt.totalCurrentValue,
            isSimpleReturn = cagrResult.second,
            netWorthTrajectory = trajectory,
            isLoading = false
        )
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = StatsOverviewUiState(isLoading = true)
    )

    companion object {
        fun Factory(
            accountRepository: AccountRepository,
            transactionRepository: TransactionRepository,
            investmentRepository: InvestmentRepository,
            fiscalYearStartMonthFlow: Flow<FiscalYearStartMonth> = flowOf(
                LocaleCurrencyHelper.getDefaultFiscalYearStartMonth()
            )
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                StatsHealthViewModel(
                    accountRepository = accountRepository,
                    transactionRepository = transactionRepository,
                    investmentRepository = investmentRepository,
                    fiscalYearStartMonthFlow = fiscalYearStartMonthFlow
                )
            }
        }
    }
}
