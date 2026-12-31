package com.fidluc.moneymanager.feature.ledger

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.fidluc.moneymanager.core.datastore.AppSettingsDataStore
import com.fidluc.moneymanager.core.preferences.FirstDayOfWeek
import com.fidluc.moneymanager.core.utils.DateUtils
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.RecurringTransactionEntity
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.DebtLoanSummaryTuple
import com.fidluc.moneymanager.data.database.model.DebtStatus
import com.fidluc.moneymanager.data.database.model.DebtType
import com.fidluc.moneymanager.data.database.model.JournalWithLegs
import com.fidluc.moneymanager.data.database.model.RecurrenceFrequency
import com.fidluc.moneymanager.data.repository.AccountRepository
import com.fidluc.moneymanager.data.repository.DebtLoanRepository
import com.fidluc.moneymanager.data.repository.RecurringTransactionRepository
import com.fidluc.moneymanager.data.repository.TransactionRepository
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import java.util.Calendar
import java.util.Locale
import kotlin.time.Duration.Companion.milliseconds

private data class CalendarMonthWindow(
    val year: Int,
    val month: Int,
    val gridStartMillis: Long,
    val gridEndMillis: Long,
    val monthStartMillis: Long,
    val monthEndMillis: Long,
    val monthMillis: Long,
    val firstDayOfWeek: FirstDayOfWeek
)

private data class YearMonthKey(
    val year: Int,
    val month: Int
)

private data class CalendarLayerFlags(
    val showTransactions: Boolean,
    val showRecurring: Boolean,
    val showDueDates: Boolean
)

/**
 * Memory-efficient ViewModel for Full-Screen Calendar.
 * Only holds aggregated 42-day grid summaries in memory and loads full JournalWithLegs
 * on-demand strictly for the tapped day sheet.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class CalendarViewModel(
    initialYearMonthMillis: Long?,
    private val transactionRepository: TransactionRepository,
    accountRepository: AccountRepository,
    recurringTransactionRepository: RecurringTransactionRepository,
    debtLoanRepository: DebtLoanRepository,
    appSettingsDataStore: AppSettingsDataStore
) : ViewModel() {

    private val _monthAnchor = MutableStateFlow(
        Calendar.getInstance().apply {
            if (initialYearMonthMillis != null && initialYearMonthMillis > 0L) {
                timeInMillis = initialYearMonthMillis
            }
        }.let { cal ->
            YearMonthKey(cal.get(Calendar.YEAR), cal.get(Calendar.MONTH))
        }
    )

    private val clockTrigger = MutableStateFlow(0L)

    private val _showTransactions = MutableStateFlow(true)
    private val _showRecurring = MutableStateFlow(false)
    private val _showDueDates = MutableStateFlow(false)
    private val _selectedDayMillis = MutableStateFlow<Long?>(null)
    private val _selectedDateKey = MutableStateFlow<String?>(null)
    val selectedDateKey: StateFlow<String?> = _selectedDateKey.asStateFlow()

    private val layerFlagsFlow = combine(
        _showTransactions,
        _showRecurring,
        _showDueDates
    ) { tx, rec, due ->
        CalendarLayerFlags(tx, rec, due)
    }

    private val monthWindowFlow = combine(
        _monthAnchor,
        appSettingsDataStore.firstDayOfWeekFlow,
        clockTrigger
    ) { yearMonth, firstDay, _ ->
        computeMonthWindow(yearMonth, firstDay)
    }.distinctUntilChanged().flowOn(Dispatchers.Default)

    private val activeAccountsFlow = accountRepository.observeAllActiveAccounts()
    private val allAccountsFlow = accountRepository.observeAllAccountsIncludingArchived()

    private val gridCashFlow = combine(
        monthWindowFlow,
        _showTransactions
    ) { window, showTx ->
        window to showTx
    }.flatMapLatest { (window, showTx) ->
        if (showTx) {
            transactionRepository.observeDailyCashFlowBetween(
                window.gridStartMillis,
                window.gridEndMillis
            )
        } else {
            flowOf(emptyList())
        }
    }

    private val activeRecurringFlow = _showRecurring.flatMapLatest { show ->
        if (show) recurringTransactionRepository.observeActiveRecurring() else flowOf(emptyList())
    }

    private val activeDebtsFlow = _showDueDates.flatMapLatest { show ->
        if (show) debtLoanRepository.observeDebtLoanSummaries() else flowOf(emptyList())
    }

    val headerUiState: StateFlow<CalendarHeaderUiState> = combine(
        monthWindowFlow,
        gridCashFlow,
        layerFlagsFlow
    ) { window, dailyCashFlows, flags ->
        val monthLabel = DateUtils.formatDate(window.monthMillis, DateUtils.MONTH_YEAR_FORMAT)
        var monthIncome = 0.0
        var monthExpense = 0.0
        if (flags.showTransactions) {
            val monthPrefix = String.format(Locale.US, "%04d-%02d-", window.year, window.month + 1)
            for (item in dailyCashFlows) {
                if (item.dateKey.startsWith(monthPrefix)) {
                    monthIncome += item.incomeAmount
                    monthExpense += item.expenseAmount
                }
            }
        }
        CalendarHeaderUiState(
            monthLabel = monthLabel,
            monthMillis = window.monthMillis,
            firstDayOfWeek = window.firstDayOfWeek,
            monthTotalIncome = monthIncome,
            monthTotalExpense = monthExpense,
            monthNetFlow = monthIncome - monthExpense,
            showTransactions = flags.showTransactions,
            showRecurring = flags.showRecurring,
            showDueDates = flags.showDueDates
        )
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = CalendarHeaderUiState()
    )

    private val projectedRecurringFlow = combine(
        monthWindowFlow,
        activeRecurringFlow,
        allAccountsFlow
    ) { window, rules, accounts ->
        if (rules.isEmpty()) emptyMap()
        else projectRecurringToGrid(window, rules, accounts.associateBy { it.id })
    }.flowOn(Dispatchers.Default)

    private val projectedDueEventsFlow = combine(
        monthWindowFlow,
        activeDebtsFlow,
        activeAccountsFlow,
        _showDueDates
    ) { window, debts, accounts, showDue ->
        if (!showDue) emptyMap()
        else projectDueEventsToGrid(window, debts, accounts)
    }.flowOn(Dispatchers.Default)

    fun onClockOrTimezoneChanged() {
        clockTrigger.value = System.currentTimeMillis()
    }

    private val todayKeyFlow: Flow<String> = clockTrigger.flatMapLatest {
        flow {
            while (true) {
                val now = Calendar.getInstance()
                emit(formatKey(now))
                val nextMidnight = (now.clone() as Calendar).apply {
                    add(Calendar.DAY_OF_MONTH, 1)
                    set(Calendar.HOUR_OF_DAY, 0)
                    set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 50)
                }
                val delayMs = (nextMidnight.timeInMillis - now.timeInMillis).coerceAtLeast(1_000L)
                delay(delayMs.milliseconds)
            }
        }
    }.distinctUntilChanged()

    val gridUiState: StateFlow<CalendarGridUiState> = combine(
        monthWindowFlow,
        gridCashFlow,
        projectedRecurringFlow,
        projectedDueEventsFlow,
        todayKeyFlow
    ) { window, cashFlows, recurringMap, dueMap, _ ->
        val currentTodayKey = formatKey(Calendar.getInstance())
        val cashMap = cashFlows.associateBy { it.dateKey }
        val cells = ArrayList<CalendarDayCell>(42)
        val cursor = Calendar.getInstance().apply { timeInMillis = window.gridStartMillis }
        for (i in 0 until 42) {
            val key = formatKey(cursor)
            val cf = cashMap[key]
            val recCount = recurringMap[key]?.size ?: 0
            val dueCount = dueMap[key]?.size ?: 0
            cells.add(
                CalendarDayCell(
                    dayOfMonth = cursor.get(Calendar.DAY_OF_MONTH),
                    year = cursor.get(Calendar.YEAR),
                    monthIndex = cursor.get(Calendar.MONTH),
                    dateKey = key,
                    dayStartMillis = cursor.timeInMillis,
                    isCurrentMonth = cursor.get(Calendar.MONTH) == window.month &&
                            cursor.get(Calendar.YEAR) == window.year,
                    isToday = key == currentTodayKey,
                    incomeAmount = cf?.incomeAmount ?: 0.0,
                    expenseAmount = cf?.expenseAmount ?: 0.0,
                    recurringCount = recCount,
                    dueCount = dueCount
                )
            )
            cursor.add(Calendar.DAY_OF_MONTH, 1)
        }
        CalendarGridUiState(
            cells = cells.toImmutableList(),
            isLoading = false
        )
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = CalendarGridUiState(isLoading = true)
    )

    private val dayTransactionsFlow = _selectedDayMillis.flatMapLatest { dayStart ->
        if (dayStart == null) {
            flowOf(emptyList())
        } else {
            val dayEnd = Calendar.getInstance().apply {
                timeInMillis = dayStart
                set(Calendar.HOUR_OF_DAY, 23)
                set(Calendar.MINUTE, 59)
                set(Calendar.SECOND, 59)
                set(Calendar.MILLISECOND, 999)
            }.timeInMillis
            transactionRepository.observeTransactionsForDateRange(dayStart, dayEnd)
        }
    }

    @Suppress("UNCHECKED_CAST")
    val daySheetUiState: StateFlow<CalendarDaySheetUiState?> = combine(
        _selectedDayMillis,
        _selectedDateKey,
        dayTransactionsFlow,
        allAccountsFlow,
        projectedRecurringFlow,
        projectedDueEventsFlow,
        layerFlagsFlow
    ) { args: Array<Any?> ->
        val dayMillis = args[0] as Long?
        val dateKey = args[1] as String?
        if (dayMillis == null || dateKey == null) {
            null
        } else {
            val txs = args[2] as List<JournalWithLegs>
            val accounts = args[3] as List<AccountEntity>
            val recMap = args[4] as Map<String, List<CalendarRecurringOccurrence>>
            val dueMap = args[5] as Map<String, List<CalendarDueEvent>>
            val flags = args[6] as CalendarLayerFlags
            CalendarDaySheetUiState(
                dateKey = dateKey,
                dateMillis = dayMillis,
                transactions = if (flags.showTransactions) txs.toImmutableList() else persistentListOf(),
                accountMap = accounts.associateBy { it.id },
                recurringItems = (recMap[dateKey] ?: emptyList()).toImmutableList(),
                dueEvents = (dueMap[dateKey] ?: emptyList()).toImmutableList(),
                isLoading = false
            )
        }
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = null
    )

    fun previousMonth() {
        val current = _monthAnchor.value
        val cal = Calendar.getInstance().apply {
            set(Calendar.YEAR, current.year)
            set(Calendar.MONTH, current.month)
            set(Calendar.DAY_OF_MONTH, 1)
            add(Calendar.MONTH, -1)
        }
        _monthAnchor.value = YearMonthKey(cal.get(Calendar.YEAR), cal.get(Calendar.MONTH))
    }

    fun nextMonth() {
        val current = _monthAnchor.value
        val cal = Calendar.getInstance().apply {
            set(Calendar.YEAR, current.year)
            set(Calendar.MONTH, current.month)
            set(Calendar.DAY_OF_MONTH, 1)
            add(Calendar.MONTH, 1)
        }
        _monthAnchor.value = YearMonthKey(cal.get(Calendar.YEAR), cal.get(Calendar.MONTH))
    }

    fun jumpToToday() {
        val cal = Calendar.getInstance()
        _monthAnchor.value = YearMonthKey(cal.get(Calendar.YEAR), cal.get(Calendar.MONTH))
    }

    fun toggleTransactions() {
        _showTransactions.value = !_showTransactions.value
    }

    fun toggleRecurring() {
        _showRecurring.value = !_showRecurring.value
    }

    fun toggleDueDates() {
        _showDueDates.value = !_showDueDates.value
    }

    fun toggleShowAll() {
        val allActive = _showTransactions.value && _showRecurring.value && _showDueDates.value
        if (allActive) {
            _showTransactions.value = true
            _showRecurring.value = false
            _showDueDates.value = false
        } else {
            _showTransactions.value = true
            _showRecurring.value = true
            _showDueDates.value = true
        }
    }

    fun selectDay(dayStartMillis: Long, dateKey: String) {
        _selectedDayMillis.value = dayStartMillis
        _selectedDateKey.value = dateKey
    }

    fun dismissDaySheet() {
        _selectedDayMillis.value = null
        _selectedDateKey.value = null
    }

    private fun computeMonthWindow(
        yearMonth: YearMonthKey,
        firstDay: FirstDayOfWeek
    ): CalendarMonthWindow {
        val monthCal = Calendar.getInstance().apply {
            set(Calendar.YEAR, yearMonth.year)
            set(Calendar.MONTH, yearMonth.month)
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val year = monthCal.get(Calendar.YEAR)
        val month = monthCal.get(Calendar.MONTH)
        val (monthStart, monthEnd) = DateUtils.monthRangeBoundsMillis(monthCal)

        val desiredStartDow =
            if (firstDay == FirstDayOfWeek.SUNDAY) Calendar.SUNDAY else Calendar.MONDAY
        val dow = monthCal.get(Calendar.DAY_OF_WEEK)
        val leadingDays = (dow - desiredStartDow + 7) % 7
        val gridStartCal = (monthCal.clone() as Calendar).apply {
            add(Calendar.DAY_OF_MONTH, -leadingDays)
        }
        val gridEndCal = (gridStartCal.clone() as Calendar).apply {
            add(Calendar.DAY_OF_MONTH, 41)
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 59)
            set(Calendar.MILLISECOND, 999)
        }
        return CalendarMonthWindow(
            year = year,
            month = month,
            gridStartMillis = gridStartCal.timeInMillis,
            gridEndMillis = gridEndCal.timeInMillis,
            monthStartMillis = monthStart,
            monthEndMillis = monthEnd,
            monthMillis = monthStart,
            firstDayOfWeek = firstDay
        )
    }

    private fun projectRecurringToGrid(
        window: CalendarMonthWindow,
        rules: List<RecurringTransactionEntity>,
        accountMap: Map<Long, AccountEntity>
    ): Map<String, List<CalendarRecurringOccurrence>> {
        val result = HashMap<String, MutableList<CalendarRecurringOccurrence>>()
        val cursor = Calendar.getInstance()
        for (rule in rules) {
            if (!rule.isActive) continue
            val toType = accountMap[rule.toAccountId]?.type
            val fromType = accountMap[rule.fromAccountId]?.type
            val isIncome = fromType == AccountType.INCOME
            val isTransfer = toType != AccountType.EXPENSE && !isIncome
            val step = rule.interval.coerceAtLeast(1)

            cursor.timeInMillis = rule.nextDueDate
            normalizeStartOfDay(cursor)

            if (cursor.timeInMillis < window.gridStartMillis && rule.frequency == RecurrenceFrequency.DAILY) {
                val stepMs = step.toLong() * 86_400_000L
                val diffMs = window.gridStartMillis - cursor.timeInMillis
                val jumps = (diffMs / stepMs).coerceAtLeast(0L)
                cursor.timeInMillis += jumps * stepMs
                normalizeStartOfDay(cursor)
            }
            var guard = 0
            while (cursor.timeInMillis < window.gridStartMillis && guard < 10_000) {
                advanceByFrequency(cursor, rule.frequency, step)
                guard++
            }
            var emitted = 0
            while (cursor.timeInMillis <= window.gridEndMillis && emitted < 500) {
                val key = formatKey(cursor)
                result.getOrPut(key) { mutableListOf() }.add(
                    CalendarRecurringOccurrence(
                        ruleId = rule.id,
                        title = rule.title,
                        amount = rule.amount,
                        isIncome = isIncome,
                        isTransfer = isTransfer,
                        occurrenceMillis = cursor.timeInMillis
                    )
                )
                advanceByFrequency(cursor, rule.frequency, step)
                emitted++
            }
        }
        return result
    }

    private fun projectDueEventsToGrid(
        window: CalendarMonthWindow,
        debts: List<DebtLoanSummaryTuple>,
        accounts: List<AccountEntity>
    ): Map<String, List<CalendarDueEvent>> {
        val result = HashMap<String, MutableList<CalendarDueEvent>>()
        val cal = Calendar.getInstance()

        // 1. Active Loans / Personal Debts
        for (debt in debts) {
            if (debt.status != DebtStatus.ACTIVE) continue
            val remaining = debt.currentBalance.coerceAtLeast(0.0)
            val dueDay = debt.paymentDueDay
            if (dueDay != null && dueDay in 1..31) {
                addMonthlyDayOccurrences(window, dueDay) { key ->
                    result.getOrPut(key) { mutableListOf() }.add(
                        CalendarDueEvent(
                            id = debt.id,
                            title = debt.counterpartyName,
                            subtitle = if (debt.debtType == DebtType.FORMAL_LOAN) "Loan EMI Due" else "Debt Payment Due",
                            amount = debt.emiAmount ?: remaining,
                            isCreditCard = false,
                            isReceivable = debt.debtType == DebtType.LENT_TO_OTHER,
                            debtLoanId = debt.id,
                            accountId = debt.accountId
                        )
                    )
                }
            } else if (debt.dueDate != null &&
                debt.dueDate in window.gridStartMillis..window.gridEndMillis
            ) {
                cal.timeInMillis = debt.dueDate
                val key = formatKey(cal)
                result.getOrPut(key) { mutableListOf() }.add(
                    CalendarDueEvent(
                        id = debt.id,
                        title = debt.counterpartyName,
                        subtitle = if (debt.debtType == DebtType.LENT_TO_OTHER) "Receivable Due" else "Payable Due",
                        amount = remaining,
                        isCreditCard = false,
                        isReceivable = debt.debtType == DebtType.LENT_TO_OTHER,
                        debtLoanId = debt.id,
                        accountId = debt.accountId
                    )
                )
            }
        }

        // 2. Credit Card Payment Due Days
        for (account in accounts) {
            val dueDay = account.paymentDueDay
            if (account.subType == AccountSubType.CREDIT_CARD && dueDay in 1..31) {
                addMonthlyDayOccurrences(window, dueDay) { key ->
                    result.getOrPut(key) { mutableListOf() }.add(
                        CalendarDueEvent(
                            id = account.id,
                            title = account.name,
                            subtitle = "Credit Card Due",
                            amount = 0.0,
                            isCreditCard = true,
                            isReceivable = false,
                            accountId = account.id
                        )
                    )
                }
            }
        }
        return result
    }

    private inline fun addMonthlyDayOccurrences(
        window: CalendarMonthWindow,
        dayOfMonth: Int,
        onMatch: (String) -> Unit
    ) {
        val probe = Calendar.getInstance().apply {
            timeInMillis = window.monthStartMillis
            add(Calendar.MONTH, -1)
        }
        for (offset in 0..2) {
            val maxDay = probe.getActualMaximum(Calendar.DAY_OF_MONTH)
            val clampedDay = dayOfMonth.coerceAtMost(maxDay)
            probe.set(Calendar.DAY_OF_MONTH, clampedDay)
            normalizeStartOfDay(probe)
            if (probe.timeInMillis in window.gridStartMillis..window.gridEndMillis) {
                onMatch(formatKey(probe))
            }
            probe.add(Calendar.MONTH, 1)
            probe.set(Calendar.DAY_OF_MONTH, 1)
        }
    }

    private fun advanceByFrequency(
        cal: Calendar,
        frequency: RecurrenceFrequency,
        interval: Int
    ) {
        when (frequency) {
            RecurrenceFrequency.DAILY -> cal.add(Calendar.DAY_OF_MONTH, interval)
            RecurrenceFrequency.WEEKLY -> cal.add(Calendar.WEEK_OF_YEAR, interval)
            RecurrenceFrequency.BI_WEEKLY -> cal.add(Calendar.WEEK_OF_YEAR, 2 * interval)
            RecurrenceFrequency.MONTHLY -> cal.add(Calendar.MONTH, interval)
            RecurrenceFrequency.QUARTERLY -> cal.add(Calendar.MONTH, 3 * interval)
            RecurrenceFrequency.YEARLY -> cal.add(Calendar.YEAR, interval)
        }
    }

    private fun normalizeStartOfDay(cal: Calendar) {
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
    }

    private fun formatKey(cal: Calendar): String = buildString(10) {
        val year = cal.get(Calendar.YEAR)
        val month = cal.get(Calendar.MONTH) + 1
        val day = cal.get(Calendar.DAY_OF_MONTH)
        if (year < 1000) append('0')
        if (year < 100) append('0')
        if (year < 10) append('0')
        append(year)
        append('-')
        if (month < 10) append('0')
        append(month)
        append('-')
        if (day < 10) append('0')
        append(day)
    }

    companion object {
        fun Factory(
            initialYearMonthMillis: Long?,
            transactionRepository: TransactionRepository,
            accountRepository: AccountRepository,
            recurringTransactionRepository: RecurringTransactionRepository,
            debtLoanRepository: DebtLoanRepository,
            appSettingsDataStore: AppSettingsDataStore
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                CalendarViewModel(
                    initialYearMonthMillis = initialYearMonthMillis,
                    transactionRepository = transactionRepository,
                    accountRepository = accountRepository,
                    recurringTransactionRepository = recurringTransactionRepository,
                    debtLoanRepository = debtLoanRepository,
                    appSettingsDataStore = appSettingsDataStore
                )
            }
        }
    }
}
