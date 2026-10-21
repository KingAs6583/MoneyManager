package com.fidluc.moneymanager.feature.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.fidluc.moneymanager.core.datastore.AppSettingsDataStore
import com.fidluc.moneymanager.core.security.BiometricSecurityManager
import com.fidluc.moneymanager.core.ui.privacy.PrivacyScalerMode
import com.fidluc.moneymanager.data.repository.EnvelopeRepository
import com.fidluc.moneymanager.data.repository.TransactionRepository
import com.fidluc.moneymanager.database.model.CategorySpendingTuple
import com.fidluc.moneymanager.database.model.DailyCashFlowTuple
import com.fidluc.moneymanager.database.model.EnvelopeBalanceTuple
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * ViewModel powering the Stats & Central Charting Hub.
 * Supports Fiscal Year aware filtering, period comparison deltas,
 * and dual Spending/Income category breakdown switching.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class DashboardViewModel(
    private val transactionRepository: TransactionRepository,
    private val envelopeRepository: EnvelopeRepository,
    private val appSettingsDataStore: AppSettingsDataStore,
    private val biometricSecurityManager: BiometricSecurityManager
) : ViewModel() {

    private val _selectedRange = MutableStateFlow(StatsTimeRange.MONTH)
    val selectedRange: StateFlow<StatsTimeRange> = _selectedRange.asStateFlow()

    private val _rangeOffset = MutableStateFlow(0)
    val rangeOffset: StateFlow<Int> = _rangeOffset.asStateFlow()

    private val _categoryBreakdownMode = MutableStateFlow(CategoryBreakdownMode.EXPENSES)
    val categoryBreakdownMode: StateFlow<CategoryBreakdownMode> = _categoryBreakdownMode.asStateFlow()

    private val _userMessage = MutableStateFlow<String?>(null)
    val userMessage: StateFlow<String?> = _userMessage.asStateFlow()

    private data class TimeBoundary(
        val startTime: Long,
        val endTime: Long,
        val label: String,
        val prevStartTime: Long,
        val prevEndTime: Long
    )

    private val timeBoundaryFlow = combine(_selectedRange, _rangeOffset, appSettingsDataStore.fiscalYearStartMonthFlow) { range, offset, fyMonth ->
        computeTimeBoundary(range, offset, fyMonth)
    }

    val uiState: StateFlow<DashboardUiState> = combine(
        timeBoundaryFlow,
        _categoryBreakdownMode,
        appSettingsDataStore.fiscalYearStartMonthFlow
    ) { boundary, mode, fyMonth ->
        Triple(boundary, mode, fyMonth)
    }.flatMapLatest { (boundary, mode, fyMonth) ->
        combine(
            transactionRepository.observeDailyCashFlowBetween(boundary.startTime, boundary.endTime),
            transactionRepository.observeDailyCashFlowBetween(boundary.prevStartTime, boundary.prevEndTime),
            transactionRepository.observeCategorySpendingBetween(boundary.startTime, boundary.endTime),
            transactionRepository.observeCategoryIncomeBetween(boundary.startTime, boundary.endTime),
            envelopeRepository.observeEnvelopeBalances(),
            appSettingsDataStore.privacyModeFlow,
            _userMessage
        ) { flows: Array<Any?> ->
            @Suppress("UNCHECKED_CAST")
            val dailyFlow = flows[0] as List<DailyCashFlowTuple>
            @Suppress("UNCHECKED_CAST")
            val prevDailyFlow = flows[1] as List<DailyCashFlowTuple>
            @Suppress("UNCHECKED_CAST")
            val categorySpending = flows[2] as List<CategorySpendingTuple>
            @Suppress("UNCHECKED_CAST")
            val categoryIncome = flows[3] as List<CategorySpendingTuple>
            @Suppress("UNCHECKED_CAST")
            val envelopes = flows[4] as List<EnvelopeBalanceTuple>
            val privacyMode = (flows[5] as? PrivacyScalerMode) ?: PrivacyScalerMode.NORMAL
            val msg = flows[6] as String?

            val totalIncome = dailyFlow.sumOf { it.incomeAmount }
            val totalExpense = dailyFlow.sumOf { it.expenseAmount }
            val netSavings = totalIncome - totalExpense
            val savingsRate = if (totalIncome > 0.0) ((netSavings / totalIncome) * 100.0).coerceIn(0.0, 100.0) else 0.0

            val prevIncome = prevDailyFlow.sumOf { it.incomeAmount }
            val prevExpense = prevDailyFlow.sumOf { it.expenseAmount }

            val inflowDeltaPct = if (prevIncome > 0.0) ((totalIncome - prevIncome) / prevIncome) * 100.0 else 0.0
            val outflowDeltaPct = if (prevExpense > 0.0) ((totalExpense - prevExpense) / prevExpense) * 100.0 else 0.0

            DashboardUiState(
                selectedTimeRange = _selectedRange.value,
                rangeLabel = boundary.label,
                totalIncome = totalIncome,
                totalExpense = totalExpense,
                netSavings = netSavings,
                savingsRate = savingsRate,
                inflowDeltaPct = inflowDeltaPct,
                outflowDeltaPct = outflowDeltaPct,
                dailyCashFlow = dailyFlow,
                categorySpending = categorySpending,
                categoryIncome = categoryIncome,
                categoryBreakdownMode = mode,
                envelopeBalances = envelopes,
                fiscalYearStartMonth = fyMonth,
                privacyMode = privacyMode,
                isLoading = false,
                userMessage = msg
            )
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = DashboardUiState()
    )

    fun selectTimeRange(range: StatsTimeRange) {
        _selectedRange.value = range
        _rangeOffset.value = 0
    }

    fun setCategoryBreakdownMode(mode: CategoryBreakdownMode) {
        _categoryBreakdownMode.value = mode
    }

    fun previousPeriod() {
        _rangeOffset.value -= 1
    }

    fun nextPeriod() {
        if (_rangeOffset.value < 0) {
            _rangeOffset.value += 1
        }
    }

    fun toggleMaskUnmask() {
        viewModelScope.launch {
            val current = uiState.value.privacyMode
            val next = if (current == PrivacyScalerMode.NORMAL) PrivacyScalerMode.MASKED else PrivacyScalerMode.NORMAL
            appSettingsDataStore.setPrivacyMode(next)
        }
    }

    fun clearUserMessage() {
        _userMessage.value = null
    }

    private fun computeTimeBoundary(range: StatsTimeRange, offset: Int, fyStartMonthStr: String): TimeBoundary {
        val calendar = Calendar.getInstance()
        val monthFormat = SimpleDateFormat("MMMM yyyy", Locale.getDefault())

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

                TimeBoundary(start, end, label, prevStart, prevEnd)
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

                TimeBoundary(start, end, label, prevStart, prevEnd)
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

                    TimeBoundary(start, end, label, prevStart, prevEnd)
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

                    TimeBoundary(start, end, label, prevStart, prevEnd)
                }
            }

            StatsTimeRange.ALL_TIME -> {
                TimeBoundary(0L, Long.MAX_VALUE, "All Time", 0L, 0L)
            }
        }
    }

    class Factory(
        private val accountRepository: com.fidluc.moneymanager.data.repository.AccountRepository? = null,
        private val transactionRepository: TransactionRepository,
        private val envelopeRepository: EnvelopeRepository,
        private val appSettingsDataStore: AppSettingsDataStore,
        private val biometricSecurityManager: BiometricSecurityManager
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return DashboardViewModel(
                transactionRepository,
                envelopeRepository,
                appSettingsDataStore,
                biometricSecurityManager
            ) as T
        }
    }
}
