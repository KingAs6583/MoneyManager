package com.fidluc.moneymanager.feature.analytics

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.fidluc.moneymanager.core.datastore.AppSettingsDataStore
import com.fidluc.moneymanager.core.security.BiometricSecurityManager
import com.fidluc.moneymanager.core.ui.privacy.PrivacyScalerMode
import com.fidluc.moneymanager.data.repository.AccountRepository
import com.fidluc.moneymanager.data.repository.EnvelopeRepository
import com.fidluc.moneymanager.data.repository.TransactionRepository
import com.fidluc.moneymanager.data.database.model.JournalWithLegs
import com.fidluc.moneymanager.data.database.model.CategorySpendingTuple
import com.fidluc.moneymanager.data.database.model.DailyCashFlowTuple
import com.fidluc.moneymanager.data.database.model.EnvelopeBalanceTuple
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/**
 * ViewModel powering the Stats & Central Charting Hub.
 * Supports Fiscal Year aware filtering, period comparison deltas,
 * and dual Spending/Income category breakdown switching.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class StatsViewModel(
    private val transactionRepository: TransactionRepository,
    private val envelopeRepository: EnvelopeRepository,
    private val appSettingsDataStore: AppSettingsDataStore,
    private val biometricSecurityManager: BiometricSecurityManager
) : ViewModel() {

    private val monthFormat = SimpleDateFormat("MMMM yyyy", Locale.getDefault())

    private val _selectedRange = MutableStateFlow(StatsTimeRange.MONTH)
    val selectedRange: StateFlow<StatsTimeRange> = _selectedRange.asStateFlow()

    private val _rangeOffset = MutableStateFlow(0)
    val rangeOffset: StateFlow<Int> = _rangeOffset.asStateFlow()

    private val _categoryBreakdownMode = MutableStateFlow(CategoryBreakdownMode.EXPENSES)
    val categoryBreakdownMode: StateFlow<CategoryBreakdownMode> = _categoryBreakdownMode.asStateFlow()

    private val _selectedCategory = MutableStateFlow<CategorySpendingTuple?>(null)
    val selectedCategory: StateFlow<CategorySpendingTuple?> = _selectedCategory.asStateFlow()

    private val _userMessage = MutableStateFlow<String?>(null)
    val userMessage: StateFlow<String?> = _userMessage.asStateFlow()

    private data class TimeBoundary(
        val startTime: Long,
        val endTime: Long,
        val label: String,
        val prevStartTime: Long,
        val prevEndTime: Long,
        val fiscalYearStartMonth: String
    )

    private val timeBoundaryFlow = combine(_selectedRange, _rangeOffset, appSettingsDataStore.fiscalYearStartMonthFlow) { range, offset, fyMonth ->
        computeTimeBoundary(range, offset, fyMonth)
    }

    // --- Sliced StateFlows (Option B: Isolated Flows with WhileSubscribed(5000L)) ---

    val kpiUiState: StateFlow<StatsKpiUiState> = timeBoundaryFlow.flatMapLatest { boundary ->
        combine(
            transactionRepository.observeDailyCashFlowBetween(boundary.startTime, boundary.endTime),
            transactionRepository.observeDailyCashFlowBetween(
                boundary.prevStartTime,
                boundary.prevEndTime
            )
        ) { dailyFlow, prevDailyFlow ->
            val totalIncome = dailyFlow.sumOf { it.incomeAmount }
            val totalExpense = dailyFlow.sumOf { it.expenseAmount }
            val netSavings = totalIncome - totalExpense
            val savingsRate = if (totalIncome > 0.0) ((netSavings / totalIncome) * 100.0).coerceIn(0.0, 100.0) else 0.0

            val prevIncome = prevDailyFlow.sumOf { it.incomeAmount }
            val prevExpense = prevDailyFlow.sumOf { it.expenseAmount }

            val inflowDeltaPct = if (prevIncome > 0.0) ((totalIncome - prevIncome) / prevIncome) * 100.0 else 0.0
            val outflowDeltaPct = if (prevExpense > 0.0) ((totalExpense - prevExpense) / prevExpense) * 100.0 else 0.0

            StatsKpiUiState(
                selectedTimeRange = _selectedRange.value,
                rangeLabel = boundary.label,
                fiscalYearStartMonth = boundary.fiscalYearStartMonth,
                totalIncome = totalIncome,
                totalExpense = totalExpense,
                netSavings = netSavings,
                savingsRate = savingsRate,
                inflowDeltaPct = inflowDeltaPct,
                outflowDeltaPct = outflowDeltaPct,
                isLoading = false
            )
        }
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = StatsKpiUiState(isLoading = true)
    )

    val chartUiState: StateFlow<StatsChartUiState> = timeBoundaryFlow.flatMapLatest { boundary ->
        transactionRepository.observeDailyCashFlowBetween(boundary.startTime, boundary.endTime)
            .map { dailyFlow ->
                StatsChartUiState(
                dailyCashFlow = dailyFlow,
                    isLoading = false
                )
            }
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = StatsChartUiState(isLoading = true)
    )

    val categoryBreakdownUiState: StateFlow<StatsCategoryBreakdownUiState> = combine(
        timeBoundaryFlow,
        _categoryBreakdownMode
    ) { boundary, mode ->
        boundary to mode
    }.flatMapLatest { (boundary, mode) ->
        combine(
            transactionRepository.observeCategorySpendingBetween(
                boundary.startTime,
                boundary.endTime
            ),
            transactionRepository.observeCategoryIncomeBetween(boundary.startTime, boundary.endTime)
        ) { spending, income ->
            StatsCategoryBreakdownUiState(
                categorySpending = spending,
                categoryIncome = income,
                categoryBreakdownMode = mode,
                isLoading = false
            )
        }
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = StatsCategoryBreakdownUiState(isLoading = true)
    )

    val envelopeBalancesUiState: StateFlow<StatsEnvelopesUiState> =
        envelopeRepository.observeEnvelopeBalances()
            .map { list ->
                StatsEnvelopesUiState(envelopeBalances = list, isLoading = false)
            }.flowOn(Dispatchers.Default).stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = StatsEnvelopesUiState(isLoading = true)
            )

    val filteredCategoryTransactions: StateFlow<List<JournalWithLegs>> = combine(
        timeBoundaryFlow,
        _selectedCategory
    ) { boundary, cat ->
        boundary to cat
    }.flatMapLatest { (boundary, cat) ->
        if (cat == null) {
            flowOf(emptyList())
        } else {
            transactionRepository.observeTransactionsForAccountInRange(
                accountId = cat.categoryId,
                startTime = boundary.startTime,
                endTime = boundary.endTime,
                limit = 50
            )
        }
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = emptyList()
    )

    fun selectTimeRange(range: StatsTimeRange) {
        _selectedRange.value = range
        _rangeOffset.value = 0
        _selectedCategory.value = null
    }

    fun setCategoryBreakdownMode(mode: CategoryBreakdownMode) {
        _categoryBreakdownMode.value = mode
        _selectedCategory.value = null
    }

    fun selectCategory(category: CategorySpendingTuple?) {
        _selectedCategory.value =
            if (_selectedCategory.value?.categoryId == category?.categoryId) null else category
    }

    fun clearCategoryFilter() {
        _selectedCategory.value = null
    }

    fun previousPeriod() {
        _rangeOffset.value -= 1
        _selectedCategory.value = null
    }

    fun nextPeriod() {
        if (_rangeOffset.value < 0) {
            _rangeOffset.value += 1
            _selectedCategory.value = null
        }
    }

    fun toggleMaskUnmask() {
        viewModelScope.launch {
            val current = appSettingsDataStore.privacyModeFlow.first()
            val next = if (current == PrivacyScalerMode.NORMAL) PrivacyScalerMode.MASKED else PrivacyScalerMode.NORMAL
            appSettingsDataStore.setPrivacyMode(next)
        }
    }

    fun clearUserMessage() {
        _userMessage.value = null
    }

    private fun computeTimeBoundary(range: StatsTimeRange, offset: Int, fyStartMonthStr: String): TimeBoundary {
        val calendar = Calendar.getInstance()

        return when (range) {
            StatsTimeRange.MONTH -> {
                calendar.add(Calendar.MONTH, offset)
                calendar.set(Calendar.DAY_OF_MONTH, 1)
                calendar.set(Calendar.HOUR_OF_DAY, 0)
                calendar.set(Calendar.MINUTE, 0)
                calendar.set(Calendar.SECOND, 0)
                calendar.set(Calendar.MILLISECOND, 0)
                val start = calendar.timeInMillis
                val label = monthFormat.format(calendar.time)
                calendar.add(Calendar.MONTH, 1)
                val end = calendar.timeInMillis - 1

                val prevCal = (calendar.clone() as Calendar).apply {
                    add(Calendar.MONTH, -2)
                    set(Calendar.DAY_OF_MONTH, 1)
                }
                val prevStart = prevCal.timeInMillis
                prevCal.add(Calendar.MONTH, 1)
                val prevEnd = prevCal.timeInMillis - 1

                TimeBoundary(start, end, label, prevStart, prevEnd, fyStartMonthStr)
            }

            StatsTimeRange.QUARTER -> {
                calendar.add(Calendar.MONTH, offset * 3)
                val currentMonth = calendar.get(Calendar.MONTH)
                val quarterStartMonth = (currentMonth / 3) * 3
                calendar.set(Calendar.MONTH, quarterStartMonth)
                calendar.set(Calendar.DAY_OF_MONTH, 1)
                calendar.set(Calendar.HOUR_OF_DAY, 0)
                calendar.set(Calendar.MINUTE, 0)
                calendar.set(Calendar.SECOND, 0)
                calendar.set(Calendar.MILLISECOND, 0)
                val start = calendar.timeInMillis
                val quarterNum = (quarterStartMonth / 3) + 1
                val label = "Q$quarterNum ${calendar.get(Calendar.YEAR)}"
                calendar.add(Calendar.MONTH, 3)
                val end = calendar.timeInMillis - 1

                val prevStart = (calendar.clone() as Calendar).apply { add(Calendar.MONTH, -6) }.timeInMillis
                val prevEnd = start - 1

                TimeBoundary(start, end, label, prevStart, prevEnd, fyStartMonthStr)
            }

            StatsTimeRange.YEAR -> {
                val fyStartMonthIndex = when (fyStartMonthStr.uppercase()) {
                    "APRIL" -> Calendar.APRIL
                    "JULY" -> Calendar.JULY
                    "OCTOBER" -> Calendar.OCTOBER
                    else -> Calendar.JANUARY
                }

                calendar.add(Calendar.YEAR, offset)
                val curYear = calendar.get(Calendar.YEAR)

                if (fyStartMonthIndex == Calendar.JANUARY) {
                    calendar.set(Calendar.MONTH, Calendar.JANUARY)
                    calendar.set(Calendar.DAY_OF_MONTH, 1)
                    calendar.set(Calendar.HOUR_OF_DAY, 0)
                    calendar.set(Calendar.MINUTE, 0)
                    calendar.set(Calendar.SECOND, 0)
                    calendar.set(Calendar.MILLISECOND, 0)
                    val start = calendar.timeInMillis
                    val label = "$curYear"
                    calendar.add(Calendar.YEAR, 1)
                    val end = calendar.timeInMillis - 1

                    val prevStart = (calendar.clone() as Calendar).apply { add(Calendar.YEAR, -2) }.timeInMillis
                    val prevEnd = start - 1

                    TimeBoundary(start, end, label, prevStart, prevEnd, fyStartMonthStr)
                } else {
                    val curMonth = Calendar.getInstance().get(Calendar.MONTH)
                    val fyBaseYear = if (curMonth < fyStartMonthIndex) curYear - 1 else curYear
                    val adjustedYear = fyBaseYear + offset

                    calendar.set(Calendar.YEAR, adjustedYear)
                    calendar.set(Calendar.MONTH, fyStartMonthIndex)
                    calendar.set(Calendar.DAY_OF_MONTH, 1)
                    calendar.set(Calendar.HOUR_OF_DAY, 0)
                    calendar.set(Calendar.MINUTE, 0)
                    calendar.set(Calendar.SECOND, 0)
                    calendar.set(Calendar.MILLISECOND, 0)
                    val start = calendar.timeInMillis

                    val nextYearShort = (adjustedYear + 1) % 100
                    val label = "FY $adjustedYear-${String.format(Locale.US, "%02d", nextYearShort)}"

                    calendar.add(Calendar.YEAR, 1)
                    val end = calendar.timeInMillis - 1

                    val prevStart = (calendar.clone() as Calendar).apply { add(Calendar.YEAR, -2) }.timeInMillis
                    val prevEnd = start - 1

                    TimeBoundary(start, end, label, prevStart, prevEnd, fyStartMonthStr)
                }
            }

            StatsTimeRange.ALL_TIME -> {
                TimeBoundary(0L, Long.MAX_VALUE, "All Time", 0L, 0L, fyStartMonthStr)
            }
        }
    }

    class Factory(
        private val accountRepository: AccountRepository? = null,
        private val transactionRepository: TransactionRepository,
        private val envelopeRepository: EnvelopeRepository,
        private val appSettingsDataStore: AppSettingsDataStore,
        private val biometricSecurityManager: BiometricSecurityManager
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return StatsViewModel(
                transactionRepository,
                envelopeRepository,
                appSettingsDataStore,
                biometricSecurityManager
            ) as T
        }
    }
}
