package com.fidluc.moneymanager.feature.analytics

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.fidluc.moneymanager.core.utils.FiscalYearStartMonth
import com.fidluc.moneymanager.core.utils.LocaleCurrencyHelper
import com.fidluc.moneymanager.data.repository.TransactionRepository
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
 * Focused ViewModel for Stats -> Trends tab (multi-range charts, period A vs B comparison,
 * cash disposition, and lazy expanded period spike/category details).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class StatsTrendsViewModel(
    private val transactionRepository: TransactionRepository,
    fiscalYearStartMonthFlow: Flow<FiscalYearStartMonth> = flowOf(
        LocaleCurrencyHelper.getDefaultFiscalYearStartMonth()
    )
) : ViewModel() {

    private data class TrendsTimeframeState(
        val timeframe: TrendsTimeframe = TrendsTimeframe.SIX_M,
        val customRange: Pair<Long, Long>? = null
    )

    private data class TrendsComparisonRanges(
        val labelA: String,
        val startA: Long,
        val endA: Long,
        val labelB: String,
        val startB: Long,
        val endB: Long
    )

    private val fyStartMonthDistinct: Flow<FiscalYearStartMonth> =
        fiscalYearStartMonthFlow.distinctUntilChanged()
    private val _currentMonthKey = MutableStateFlow(currentMonthKey())
    private val _trendsTimeframeState = MutableStateFlow(TrendsTimeframeState())
    private val _trendsComparisonRanges = MutableStateFlow<TrendsComparisonRanges?>(null)
    private val _pendingCompareRangeA = MutableStateFlow<Pair<Long, Long>?>(null)
    private val _pendingCompareRangeB = MutableStateFlow<Pair<Long, Long>?>(null)
    private val _expandedTrendWindow = MutableStateFlow<Pair<String, Pair<Long, Long>>?>(null)

    val pendingCompareRangeA: StateFlow<Pair<Long, Long>?> = _pendingCompareRangeA
    val pendingCompareRangeB: StateFlow<Pair<Long, Long>?> = _pendingCompareRangeB

    fun updatePendingCompareRangeA(startMillis: Long, endMillis: Long) {
        _pendingCompareRangeA.value = startMillis to endMillis
    }

    fun updatePendingCompareRangeB(startMillis: Long, endMillis: Long) {
        _pendingCompareRangeB.value = startMillis to endMillis
    }

    fun refreshCurrentPeriod() {
        _currentMonthKey.value = currentMonthKey()
    }

    private val trendsComparisonFlow: Flow<PeriodComparisonUiState?> = _trendsComparisonRanges
        .flatMapLatest { ranges ->
            if (ranges == null) {
                flowOf(null)
            } else {
                combine(
                    transactionRepository.observeCategorySpendingBetween(
                        ranges.startA,
                        ranges.endA
                    ),
                    transactionRepository.observeCategorySpendingBetween(
                        ranges.startB,
                        ranges.endB
                    ),
                    transactionRepository.observeTotalIncomeBetween(ranges.startA, ranges.endA),
                    transactionRepository.observeTotalIncomeBetween(ranges.startB, ranges.endB)
                ) { expListA, expListB, incA, incB ->
                    val expA = expListA.sumOf { it.totalAmount }
                    val expB = expListB.sumOf { it.totalAmount }
                    val netA = incA - expA
                    val netB = incB - expB
                    val srA = if (incA > 0.0) (netA / incA) * 100.0 else 0.0
                    val srB = if (incB > 0.0) (netB / incB) * 100.0 else 0.0
                    val rateDelta = srA - srB
                    val movers = StatsHealthCalculator.computeTopCategoryMovers(
                        current = expListA,
                        previous = expListB,
                        isExpense = true,
                        limit = 3
                    )
                    PeriodComparisonUiState(
                        labelA = ranges.labelA,
                        labelB = ranges.labelB,
                        incomeDelta = incA - incB,
                        expenseDelta = expA - expB,
                        netDelta = netA - netB,
                        rateDeltaPp = rateDelta,
                        formattedRateDelta = "${if (rateDelta > 0) "+" else ""}${
                            com.fidluc.moneymanager.core.utils.formatFixed(
                                rateDelta,
                                1
                            )
                        } pp",
                        topMovers = movers.toImmutableList()
                    )
                }
            }
        }.flowOn(Dispatchers.Default)

    private val baseTrendsFlow: Flow<StatsTrendsUiState> = combine(
        _trendsTimeframeState,
        fyStartMonthDistinct,
        _currentMonthKey
    ) { tfState, fyStart, monthKey -> Triple(tfState, fyStart.calendarMonth, monthKey) }
        .distinctUntilChanged()
        .flatMapLatest { (tfState, fyCalMonth, _) ->
            val schedule = StatsDateHelper.computeTrendsSchedule(
                timeframe = tfState.timeframe,
                customStart = tfState.customRange?.first,
                customEnd = tfState.customRange?.second,
                fyStartMonth = fyCalMonth
            )
            val dispositionFlow = transactionRepository.observeCashDispositionBetween(
                schedule.startTime,
                schedule.endTime
            )
            if (schedule.isWeekly) {
                combine(
                    transactionRepository.observeDailyCashFlowBetween(
                        schedule.startTime,
                        schedule.endTime
                    ),
                    dispositionFlow
                ) { daily, disposition ->
                    StatsHealthCalculator.buildWeeklyTrendsUiState(
                        schedule = schedule,
                        dailyFlows = daily,
                        timeframe = tfState.timeframe,
                        customRange = tfState.customRange,
                        customPeriodComparison = null,
                        investedTotal = disposition.investedAmount,
                        debtPaidTotal = disposition.debtPaidAmount
                    )
                }
            } else {
                combine(
                    transactionRepository.observeMonthlySpendingBetween(
                        schedule.startTime,
                        schedule.endTime
                    ),
                    transactionRepository.observeMonthlyIncomeBetween(
                        schedule.startTime,
                        schedule.endTime
                    ),
                    dispositionFlow
                ) { spendingTuples, incomeTuples, disposition ->
                    StatsHealthCalculator.buildTrendsUiState(
                        schedule = schedule,
                        spendingTuples = spendingTuples,
                        incomeTuples = incomeTuples,
                        timeframe = tfState.timeframe,
                        customRange = tfState.customRange,
                        customPeriodComparison = null,
                        investedTotal = disposition.investedAmount,
                        debtPaidTotal = disposition.debtPaidAmount
                    )
                }
            }
        }.flowOn(Dispatchers.Default)

    val trendsUiState: StateFlow<StatsTrendsUiState> = combine(
        baseTrendsFlow,
        trendsComparisonFlow
    ) { base, customComp ->
        base.copy(customPeriodComparison = customComp)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = StatsTrendsUiState(isLoading = true)
    )

    val expandedTrendDetail: StateFlow<ExpandedTrendDetail> = _expandedTrendWindow
        .flatMapLatest { expanded ->
            if (expanded == null) {
                flowOf(ExpandedTrendDetail())
            } else {
                val (key, range) = expanded
                combine(
                    transactionRepository.observeCategorySpendingBetween(range.first, range.second),
                    transactionRepository.observeTopSingleExpenseBetween(range.first, range.second)
                ) { list, biggest ->
                    val total = list.sumOf { it.totalAmount }
                    val top3 = StatsHealthCalculator.buildBreakdownItems(
                        currentList = list.take(3),
                        prevList = emptyList(),
                        totalAmount = total
                    )
                    ExpandedTrendDetail(
                        key = key,
                        topCategories = top3.toImmutableList(),
                        biggestPurchase = biggest
                    )
                }
            }
        }.flowOn(Dispatchers.Default).stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = ExpandedTrendDetail()
        )

    fun setTrendsTimeframe(timeframe: TrendsTimeframe) {
        _trendsTimeframeState.value = _trendsTimeframeState.value.copy(timeframe = timeframe)
        _expandedTrendWindow.value = null
    }

    fun setTrendsCustomRange(startTime: Long, endTime: Long) {
        _trendsTimeframeState.value = TrendsTimeframeState(
            timeframe = TrendsTimeframe.CUSTOM,
            customRange = startTime to endTime
        )
        _expandedTrendWindow.value = null
    }

    fun toggleExpandTrendPoint(point: MonthlyTrendPoint) {
        val current = _expandedTrendWindow.value
        if (current?.first == point.monthKey) {
            _expandedTrendWindow.value = null
        } else if (point.startTime > 0L && point.endTime > 0L) {
            _expandedTrendWindow.value = point.monthKey to (point.startTime to point.endTime)
        }
    }

    fun setTrendsCustomComparison(
        labelA: String,
        startA: Long,
        endA: Long,
        labelB: String,
        startB: Long,
        endB: Long
    ) {
        val reversedA = startA > endA
        val reversedB = startB > endB
        val normStartA = StatsDateHelper.startOfDayCalendar(minOf(startA, endA)).timeInMillis
        val normEndA = StatsDateHelper.endOfDayCalendar(maxOf(startA, endA)).timeInMillis
        val normStartB = StatsDateHelper.startOfDayCalendar(minOf(startB, endB)).timeInMillis
        val normEndB = StatsDateHelper.endOfDayCalendar(maxOf(startB, endB)).timeInMillis
        val finalLabelA = if (reversedA) {
            StatsDateHelper.formatCompareLabel(normStartA, normEndA, normStartB, normEndB)
        } else {
            labelA
        }
        val finalLabelB = if (reversedB) {
            StatsDateHelper.formatCompareLabel(normStartB, normEndB, normStartA, normEndA)
        } else {
            labelB
        }
        _trendsComparisonRanges.value = TrendsComparisonRanges(
            labelA = finalLabelA,
            startA = normStartA,
            endA = normEndA,
            labelB = finalLabelB,
            startB = normStartB,
            endB = normEndB
        )
    }

    fun clearTrendsCustomComparison() {
        _trendsComparisonRanges.value = null
        _pendingCompareRangeA.value = null
        _pendingCompareRangeB.value = null
    }

    companion object {
        fun Factory(
            transactionRepository: TransactionRepository,
            fiscalYearStartMonthFlow: Flow<FiscalYearStartMonth> = flowOf(
                LocaleCurrencyHelper.getDefaultFiscalYearStartMonth()
            )
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                StatsTrendsViewModel(
                    transactionRepository = transactionRepository,
                    fiscalYearStartMonthFlow = fiscalYearStartMonthFlow
                )
            }
        }
    }
}
