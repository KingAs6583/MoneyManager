package com.fidluc.moneymanager.feature.analytics

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.fidluc.moneymanager.core.utils.FiscalYearStartMonth
import com.fidluc.moneymanager.core.utils.LocaleCurrencyHelper
import com.fidluc.moneymanager.core.utils.formatFixed
import com.fidluc.moneymanager.data.database.model.JournalWithLegs
import com.fidluc.moneymanager.data.repository.TransactionRepository
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/**
 * Focused ViewModel for Stats -> Split tab (category breakdown, custom period comparison,
 * budget progress, MTD pace, cash disposition, and 10-row drilldown).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class StatsSplitViewModel(
    private val transactionRepository: TransactionRepository,
    fiscalYearStartMonthFlow: Flow<FiscalYearStartMonth> = flowOf(
        LocaleCurrencyHelper.getDefaultFiscalYearStartMonth()
    )
) : ViewModel() {

    private data class SplitPeriodState(
        val preset: SplitPeriodPreset = SplitPeriodPreset.MONTH,
        val offset: Int = 0,
        val customRange: Pair<Long, Long>? = null,
        val comparisonBaseline: ComparisonBaseline = ComparisonBaseline.PREV_PERIOD,
        val customCompRange: Pair<Long, Long>? = null
    )

    private data class QuadrupleSplit<A, B, C, D>(
        val first: A,
        val second: B,
        val third: C,
        val fourth: D
    )

    private val fyStartMonthDistinct: Flow<FiscalYearStartMonth> =
        fiscalYearStartMonthFlow.distinctUntilChanged()
    private val _currentMonthKey = MutableStateFlow(currentMonthKey())
    private val _splitPeriodState = MutableStateFlow(SplitPeriodState())
    private val _breakdownDomain = MutableStateFlow(BreakdownDomain.EXPENSES)
    private val _selectedCategory = MutableStateFlow<CategoryBreakdownItem?>(null)

    fun refreshCurrentPeriod() {
        _currentMonthKey.value = currentMonthKey()
    }

    val selectedCategoryState: StateFlow<CategoryBreakdownItem?> = _selectedCategory.asStateFlow()
    val breakdownDomainState: StateFlow<BreakdownDomain> = _breakdownDomain.asStateFlow()

    private data class SplitPeriodKey(
        val periodState: SplitPeriodState,
        val fyCalMonth: Int
    )

    private data class FyMonthKey(
        val fyCalMonth: Int,
        val monthKey: Int
    )

    private val periodBoundaryFlow: Flow<PeriodBoundary> = combine(
        _splitPeriodState,
        fyStartMonthDistinct,
        _currentMonthKey
    ) { sp, fyStart, _ ->
        SplitPeriodKey(sp, fyStart.calendarMonth)
    }.map { (sp, fyCalMonth) ->
        StatsDateHelper.computePeriodBoundary(
            preset = sp.preset,
            offset = sp.offset,
            customStart = sp.customRange?.first,
            customEnd = sp.customRange?.second,
            comparisonBaseline = sp.comparisonBaseline,
            customCompStart = sp.customCompRange?.first,
            customCompEnd = sp.customCompRange?.second,
            fyStartMonth = fyCalMonth
        )
    }.flowOn(Dispatchers.Default)

    private val fyAndMonthKeyFlow: Flow<FyMonthKey> = combine(
        fyStartMonthDistinct,
        _currentMonthKey
    ) { fyStart, monthKey ->
        FyMonthKey(fyStart.calendarMonth, monthKey)
    }.distinctUntilChanged()

    private data class BreakdownTrigger(
        val boundary: PeriodBoundary,
        val domain: BreakdownDomain,
        val periodState: SplitPeriodState,
        val fyCalMonth: Int
    )

    private val baseBreakdownFlow: Flow<StatsBreakdownUiState> = combine(
        periodBoundaryFlow,
        _breakdownDomain,
        _splitPeriodState,
        fyAndMonthKeyFlow
    ) { boundary, domain, sp, (fyCalMonth, _) ->
        BreakdownTrigger(boundary, domain, sp, fyCalMonth)
    }
        .flatMapLatest { (boundary, domain, sp, fyCalMonth) ->
            val sparklineSchedule = StatsDateHelper.computeTrendsSchedule(
                timeframe = TrendsTimeframe.SIX_M,
                fyStartMonth = fyCalMonth,
                nowMillis = boundary.endTime
            )
            val isExpense = domain == BreakdownDomain.EXPENSES
            val activeCurrentFlow = if (isExpense) {
                transactionRepository.observeCategorySpendingBetween(
                    boundary.startTime,
                    boundary.endTime
                )
            } else {
                transactionRepository.observeCategoryIncomeBetween(
                    boundary.startTime,
                    boundary.endTime
                )
            }
            val activePrevFlow = if (isExpense) {
                transactionRepository.observeCategorySpendingBetween(
                    boundary.prevStartTime,
                    boundary.prevEndTime
                )
            } else {
                transactionRepository.observeCategoryIncomeBetween(
                    boundary.prevStartTime,
                    boundary.prevEndTime
                )
            }
            val inactiveTotalFlow = if (isExpense) {
                transactionRepository.observeTotalIncomeBetween(
                    boundary.startTime,
                    boundary.endTime
                )
            } else {
                transactionRepository.observeTotalExpenseBetween(
                    boundary.startTime,
                    boundary.endTime
                )
            }
            val sparklineFlow = transactionRepository.observeCategoryMonthlyTotalsBetween(
                isExpense = isExpense,
                startTime = sparklineSchedule.startTime,
                endTime = sparklineSchedule.endTime
            )
            val dispositionFlow = transactionRepository.observeCashDispositionBetween(
                startTime = boundary.startTime,
                endTime = boundary.endTime
            )
            val sameDayPrevTotalFlow = if (boundary.isOngoing) {
                if (isExpense) {
                    transactionRepository.observeTotalExpenseBetween(
                        boundary.prevStartTime,
                        boundary.sameDayPrevEndTime
                    )
                } else {
                    transactionRepository.observeTotalIncomeBetween(
                        boundary.prevStartTime,
                        boundary.sameDayPrevEndTime
                    )
                }
            } else {
                flowOf(0.0)
            }

            val activeTotalFlow = if (isExpense) {
                transactionRepository.observeTotalExpenseBetween(
                    boundary.startTime,
                    boundary.endTime
                )
            } else {
                transactionRepository.observeTotalIncomeBetween(
                    boundary.startTime,
                    boundary.endTime
                )
            }
            val prevTotalFlow = if (isExpense) {
                transactionRepository.observeTotalExpenseBetween(
                    boundary.prevStartTime,
                    boundary.prevEndTime
                )
            } else {
                transactionRepository.observeTotalIncomeBetween(
                    boundary.prevStartTime,
                    boundary.prevEndTime
                )
            }
            val baseStreamsFlow = combine(
                activeCurrentFlow,
                activePrevFlow,
                inactiveTotalFlow,
                sparklineFlow
            ) { currentList, prevList, inactiveTotal, sparklineRows ->
                QuadrupleSplit(currentList, prevList, inactiveTotal, sparklineRows)
            }
            val periodTotalsFlow = combine(
                dispositionFlow,
                sameDayPrevTotalFlow,
                activeTotalFlow,
                prevTotalFlow
            ) { disposition, sameDayPrevTotal, periodNetActiveTotal, periodNetPrevTotal ->
                QuadrupleSplit(
                    disposition,
                    sameDayPrevTotal,
                    periodNetActiveTotal,
                    periodNetPrevTotal
                )
            }

            combine(
                baseStreamsFlow,
                periodTotalsFlow
            ) { (currentList, prevList, inactiveTotal, sparklineRows),
                (disposition, sameDayPrevTotal, periodNetActiveTotal, periodNetPrevTotal) ->
                val activeTotal = periodNetActiveTotal
                val prevTotal = periodNetPrevTotal
                val monthlyExpenses = if (isExpense) periodNetActiveTotal else inactiveTotal
                val monthlyIncome = if (isExpense) inactiveTotal else periodNetActiveTotal

                val totalDeltaPct = if (prevTotal > 0.0) {
                    ((activeTotal - prevTotal) / prevTotal) * 100.0
                } else null
                val formattedTotalDelta = totalDeltaPct?.let { pct ->
                    val sign = if (pct > 0.0) "+" else ""
                    "$sign${formatFixed(pct, 1)}% ${boundary.prevLabel}"
                } ?: ""

                val (projectedTotal, paceDeltaPct) = if (boundary.isOngoing && activeTotal > 0.0) {
                    StatsHealthCalculator.computePaceProjection(
                        currentAmount = activeTotal,
                        sameDayPrevAmount = sameDayPrevTotal,
                        elapsedDays = boundary.elapsedDays,
                        totalDays = boundary.daysCount
                    )
                } else {
                    null to null
                }

                val monthKeys = sparklineSchedule.windows.map { it.key }
                val sparklineMap = StatsHealthCalculator.buildSparklineMap(sparklineRows, monthKeys)
                val items = StatsHealthCalculator.buildBreakdownItems(
                    currentList = currentList,
                    prevList = prevList,
                    totalAmount = activeTotal,
                    comparisonLabel = boundary.prevLabel,
                    sparklineByCategory = sparklineMap,
                    budgetMultiplier = boundary.budgetMultiplier
                )

                StatsBreakdownUiState(
                    monthLabel = boundary.label,
                    dateSubtitle = boundary.dateSubtitle,
                    canGoNext = boundary.canGoNext,
                    domain = domain,
                    items = items.toImmutableList(),
                    totalAmount = activeTotal,
                    selectedCategory = null,
                    monthlyIncome = monthlyIncome,
                    monthlyExpenses = monthlyExpenses,
                    netBalance = monthlyIncome - monthlyExpenses,
                    avgDailySpend = monthlyExpenses / boundary.elapsedDays.coerceAtLeast(1),
                    elapsedDays = boundary.elapsedDays,
                    daysInMonth = boundary.daysCount,
                    isLoading = false,
                    preset = boundary.preset,
                    comparisonBaseline = sp.comparisonBaseline,
                    comparisonLabel = boundary.prevLabel,
                    totalDeltaPct = totalDeltaPct,
                    formattedTotalDelta = formattedTotalDelta,
                    customRange = sp.customRange,
                    customCompRange = sp.customCompRange,
                    projectedTotal = projectedTotal,
                    paceDeltaPct = paceDeltaPct,
                    investedTotal = disposition.investedAmount,
                    debtPaidTotal = disposition.debtPaidAmount,
                    isOngoing = boundary.isOngoing
                )
            }
        }.flowOn(Dispatchers.Default)

    val breakdownUiState: StateFlow<StatsBreakdownUiState> = combine(
        baseBreakdownFlow,
        _selectedCategory
    ) { base, selectedCat ->
        base.copy(selectedCategory = selectedCat)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = StatsBreakdownUiState(isLoading = true)
    )

    val selectedCategoryTrendBars: StateFlow<List<CategoryTrendBar>> = combine(
        _selectedCategory,
        _breakdownDomain,
        fyAndMonthKeyFlow
    ) { cat, domain, (fyCalMonth, monthKey) ->
        QuadrupleSplit(cat, domain, fyCalMonth, monthKey)
    }
        .flatMapLatest { (cat, domain, fyCalMonth, _) ->
            if (cat == null) {
                flowOf(emptyList())
            } else {
                val schedule = StatsDateHelper.computeTrendsSchedule(
                    timeframe = TrendsTimeframe.TWELVE_M,
                    fyStartMonth = fyCalMonth
                )
                transactionRepository.observeSingleCategoryMonthlyTotalsBetween(
                    categoryId = cat.categoryId,
                    isExpense = domain == BreakdownDomain.EXPENSES,
                    startTime = schedule.startTime,
                    endTime = schedule.endTime
                ).map { rows ->
                    val byMonth = rows.associate { it.monthKey to it.totalAmount }
                    schedule.windows.map { win ->
                        CategoryTrendBar(
                            label = win.label,
                            amount = byMonth[win.key] ?: 0.0
                        )
                    }
                }
            }
        }.flowOn(Dispatchers.Default).stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = emptyList()
        )

    val categoryDrilldownTransactions: StateFlow<List<JournalWithLegs>> = combine(
        periodBoundaryFlow,
        _selectedCategory
    ) { boundary, cat -> boundary to cat }
        .flatMapLatest { (boundary, cat) ->
            if (cat == null) {
                flowOf(emptyList())
            } else {
                transactionRepository.observeTransactionsForAccountInRange(
                    accountId = cat.categoryId,
                    startTime = boundary.startTime,
                    endTime = boundary.endTime,
                    limit = 10
                )
            }
        }.flowOn(Dispatchers.Default).stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = emptyList()
        )

    fun previousMonth() {
        _splitPeriodState.value =
            _splitPeriodState.value.copy(offset = _splitPeriodState.value.offset - 1)
        _selectedCategory.value = null
    }

    fun nextMonth() {
        val current = _splitPeriodState.value
        if (current.preset != SplitPeriodPreset.CUSTOM && current.offset < 0) {
            _splitPeriodState.value = current.copy(offset = current.offset + 1)
            _selectedCategory.value = null
        }
    }

    fun setBreakdownMonthOffset(offset: Int) {
        _splitPeriodState.value = _splitPeriodState.value.copy(
            preset = SplitPeriodPreset.MONTH,
            offset = offset.coerceAtMost(0)
        )
        _selectedCategory.value = null
    }

    fun setSplitPeriodPreset(preset: SplitPeriodPreset) {
        _splitPeriodState.value = _splitPeriodState.value.copy(preset = preset, offset = 0)
        _selectedCategory.value = null
    }

    fun setSplitCustomRange(startTime: Long, endTime: Long) {
        _splitPeriodState.value = _splitPeriodState.value.copy(
            preset = SplitPeriodPreset.CUSTOM,
            offset = 0,
            customRange = startTime to endTime
        )
        _selectedCategory.value = null
    }

    fun setSplitComparisonBaseline(
        baseline: ComparisonBaseline,
        customCompStart: Long? = null,
        customCompEnd: Long? = null
    ) {
        _splitPeriodState.value = _splitPeriodState.value.copy(
            comparisonBaseline = baseline,
            customCompRange = if (customCompStart != null && customCompEnd != null) {
                customCompStart to customCompEnd
            } else {
                _splitPeriodState.value.customCompRange
            }
        )
        _selectedCategory.value = null
    }

    fun setBreakdownDomain(domain: BreakdownDomain) {
        _breakdownDomain.value = domain
        _selectedCategory.value = null
    }

    fun selectCategory(item: CategoryBreakdownItem?) {
        _selectedCategory.value =
            if (_selectedCategory.value?.categoryId == item?.categoryId) null else item
    }

    fun clearCategoryFilter() {
        _selectedCategory.value = null
    }

    companion object {
        fun Factory(
            transactionRepository: TransactionRepository,
            fiscalYearStartMonthFlow: Flow<FiscalYearStartMonth> = flowOf(
                LocaleCurrencyHelper.getDefaultFiscalYearStartMonth()
            )
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                StatsSplitViewModel(
                    transactionRepository = transactionRepository,
                    fiscalYearStartMonthFlow = fiscalYearStartMonthFlow
                )
            }
        }
    }
}
