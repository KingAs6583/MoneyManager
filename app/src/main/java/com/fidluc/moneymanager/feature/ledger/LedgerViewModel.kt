package com.fidluc.moneymanager.feature.ledger

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.fidluc.moneymanager.core.datastore.AppSettingsDataStore
import com.fidluc.moneymanager.data.repository.AccountRepository
import com.fidluc.moneymanager.data.repository.TransactionRepository
import com.fidluc.moneymanager.database.entity.AccountEntity
import com.fidluc.moneymanager.database.model.DailyCashFlowTuple
import com.fidluc.moneymanager.database.model.JournalWithLegs
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private data class DataQueryState(
    val query: String,
    val accountId: Long?,
    val type: String?,
    val calendar: Calendar,
    val viewMode: LedgerViewMode
)

/**
 * ViewModel managing double-entry ledger history, Day ↔ Month View Mode switching,
 * user's date format preference, debounced FTS4 search, and void/delete actions.
 */
@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
class LedgerViewModel(
    private val transactionRepository: TransactionRepository,
    private val accountRepository: AccountRepository,
    private val appSettingsDataStore: AppSettingsDataStore? = null
) : ViewModel() {

    private val dayKeyFormat = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
    private val monthFormat = SimpleDateFormat("MMMM yyyy", Locale.getDefault())

    private val _calendar = MutableStateFlow(Calendar.getInstance())
    private val _viewMode = MutableStateFlow(LedgerViewMode.DAY)
    private val _isCalendarView = MutableStateFlow(false)
    private val _selectedDateKey = MutableStateFlow(dayKeyFormat.format(Date()))

    private val _isSearchVisible = MutableStateFlow(false)
    private val _isFilterVisible = MutableStateFlow(false)

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery

    private val _selectedAccountId = MutableStateFlow<Long?>(null)
    val selectedAccountId: StateFlow<Long?> = _selectedAccountId

    private val _selectedTransactionType = MutableStateFlow<String?>(null)
    val selectedTransactionType: StateFlow<String?> = _selectedTransactionType

    private val _userMessage = MutableStateFlow<String?>(null)

    private val dateFormatFlow = appSettingsDataStore?.dateFormatFlow ?: MutableStateFlow("EEE, dd MMMM yyyy")

    private val debouncedSearchQuery = _searchQuery
        .debounce(300L)
        .distinctUntilChanged()

    private val transactionsFlow = combine(
        debouncedSearchQuery,
        _selectedAccountId,
        _selectedTransactionType,
        _calendar,
        _viewMode
    ) { query, accountId, type, cal, mode ->
        DataQueryState(query.trim(), accountId, type, cal, mode)
    }.flatMapLatest { state ->
        when {
            state.query.isNotBlank() -> transactionRepository.searchTransactions("${state.query}*", limit = 100)
            state.accountId != null -> transactionRepository.observeTransactionsForAccount(state.accountId, limit = 100)
            else -> {
                val (startTime, endTime) = getBoundsForMode(state.calendar, state.viewMode)
                transactionRepository.observeTransactionsForDateRange(startTime, endTime)
            }
        }
    }

    private val dailyCashFlowFlow = combine(_calendar, _viewMode) { cal, mode ->
        Pair(cal, mode)
    }.flatMapLatest { (cal, mode) ->
        val (startTime, endTime) = getBoundsForMode(cal, mode)
        transactionRepository.observeDailyCashFlowBetween(startTime, endTime)
    }

    val uiState: StateFlow<LedgerUiState> = combine(
        _searchQuery,
        _selectedAccountId,
        _selectedTransactionType,
        _calendar,
        _viewMode,
        dateFormatFlow,
        _isSearchVisible,
        _isFilterVisible,
        _isCalendarView,
        _selectedDateKey,
        accountRepository.observeAllActiveAccounts(),
        transactionsFlow,
        dailyCashFlowFlow,
        _userMessage
    ) { flows ->
        val query = flows[0] as String
        val accountId = flows[1] as Long?
        val typeFilter = flows[2] as String?
        val cal = flows[3] as Calendar
        val viewMode = flows[4] as LedgerViewMode
        val userDateFormat = flows[5] as String
        val searchVisible = flows[6] as Boolean
        val filterVisible = flows[7] as Boolean
        val isCalendar = flows[8] as Boolean
        val dateKey = flows[9] as String
        @Suppress("UNCHECKED_CAST")
        val accounts = flows[10] as List<AccountEntity>
        @Suppress("UNCHECKED_CAST")
        val rawTransactions = flows[11] as List<JournalWithLegs>
        @Suppress("UNCHECKED_CAST")
        val dailyCashFlows = flows[12] as List<DailyCashFlowTuple>
        val message = flows[13] as String?

        val nameMap = accounts.associate { it.id to it.name }
        val accMap = accounts.associateBy { it.id }

        // Filter by Transaction Type (Income, Expense, Transfer)
        val typeFilteredTransactions = if (typeFilter != null) {
            rawTransactions.filter { tx ->
                val types = tx.legs.mapNotNull { accMap[it.accountId]?.type }
                val txType = when {
                    types.any { it == com.fidluc.moneymanager.database.model.AccountType.INCOME } -> "INCOME"
                    types.any { it == com.fidluc.moneymanager.database.model.AccountType.EXPENSE } -> "EXPENSE"
                    else -> "TRANSFER"
                }
                txType == typeFilter
            }
        } else {
            rawTransactions
        }

        val cashFlowMap = dailyCashFlows.associateBy { it.dateKey }
        val monthTotalIncome = dailyCashFlows.sumOf { it.incomeAmount }
        val monthTotalExpense = dailyCashFlows.sumOf { it.expenseAmount }

        val label = if (viewMode == LedgerViewMode.MONTH) {
            monthFormat.format(cal.time)
        } else {
            SimpleDateFormat("dd MMM yy", Locale.getDefault()).format(cal.time)
        }

        LedgerUiState(
            viewMode = viewMode,
            dateFormat = userDateFormat,
            selectedMonthLabel = label,
            isSearchVisible = searchVisible,
            isFilterVisible = filterVisible,
            searchQuery = query,
            selectedAccountId = accountId,
            selectedTransactionType = typeFilter,
            accounts = accounts,
            accountNameMap = nameMap,
            accountMap = accMap,
            transactions = typeFilteredTransactions,
            isCalendarView = isCalendar,
            selectedDateKey = dateKey,
            selectedDateMillis = cal.timeInMillis,
            dailyCashFlow = cashFlowMap,
            monthTotalIncome = monthTotalIncome,
            monthTotalExpense = monthTotalExpense,
            monthNetFlow = monthTotalIncome - monthTotalExpense,
            userMessage = message,
            isLoading = false
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = LedgerUiState()
    )

    fun setViewMode(mode: LedgerViewMode) {
        _viewMode.value = mode
    }

    fun toggleViewMode() {
        _isCalendarView.value = !_isCalendarView.value
    }

    fun selectDate(dateKey: String) {
        _selectedDateKey.value = dateKey
    }

    fun selectDateAndNavigate(year: Int, monthIndex: Int, day: Int) {
        val cal = Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, monthIndex)
            set(Calendar.DAY_OF_MONTH, day)
        }
        _calendar.value = cal
        _selectedDateKey.value = dayKeyFormat.format(cal.time)
    }

    fun onPreviousPeriod() {
        val cal = _calendar.value.clone() as Calendar
        if (_viewMode.value == LedgerViewMode.MONTH) {
            cal.add(Calendar.MONTH, -1)
        } else {
            cal.add(Calendar.DAY_OF_YEAR, -1)
        }
        _calendar.value = cal
    }

    fun onNextPeriod() {
        val cal = _calendar.value.clone() as Calendar
        if (_viewMode.value == LedgerViewMode.MONTH) {
            cal.add(Calendar.MONTH, 1)
        } else {
            cal.add(Calendar.DAY_OF_YEAR, 1)
        }
        _calendar.value = cal
    }

    fun onResetCurrentPeriod() {
        val cal = Calendar.getInstance()
        _calendar.value = cal
    }

    fun onSelectDateMillis(timestampMillis: Long) {
        val cal = Calendar.getInstance().apply {
            timeInMillis = timestampMillis
        }
        _calendar.value = cal
        _selectedDateKey.value = dayKeyFormat.format(cal.time)
    }

    fun toggleSearch() {
        _isSearchVisible.value = !_isSearchVisible.value
        if (!_isSearchVisible.value) {
            _searchQuery.value = ""
        }
    }

    fun toggleFilter() {
        _isFilterVisible.value = !_isFilterVisible.value
    }

    private fun getBoundsForMode(calendar: Calendar, mode: LedgerViewMode): Pair<Long, Long> {
        return if (mode == LedgerViewMode.MONTH) {
            val start = (calendar.clone() as Calendar).apply {
                set(Calendar.DAY_OF_MONTH, 1)
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            val end = (calendar.clone() as Calendar).apply {
                set(Calendar.DAY_OF_MONTH, getActualMaximum(Calendar.DAY_OF_MONTH))
                set(Calendar.HOUR_OF_DAY, 23)
                set(Calendar.MINUTE, 59)
                set(Calendar.SECOND, 59)
                set(Calendar.MILLISECOND, 999)
            }
            Pair(start.timeInMillis, end.timeInMillis)
        } else {
            val start = (calendar.clone() as Calendar).apply {
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            val end = (calendar.clone() as Calendar).apply {
                set(Calendar.HOUR_OF_DAY, 23)
                set(Calendar.MINUTE, 59)
                set(Calendar.SECOND, 59)
                set(Calendar.MILLISECOND, 999)
            }
            Pair(start.timeInMillis, end.timeInMillis)
        }
    }

    fun onSearchQueryChange(query: String) {
        _searchQuery.value = query
    }

    fun onAccountFilterSelect(accountId: Long?) {
        _selectedAccountId.value = accountId
    }

    fun onTypeFilterSelect(type: String?) {
        _selectedTransactionType.value = type
    }

    fun voidTransaction(journalId: Long, reason: String = "Reversal requested") {
        viewModelScope.launch {
            try {
                transactionRepository.voidTransaction(journalId, reason)
                _userMessage.value = "Transaction voided and reversal entry posted."
            } catch (e: Exception) {
                _userMessage.value = e.message ?: "Failed to void transaction"
            }
        }
    }

    fun deleteTransaction(journalId: Long) {
        viewModelScope.launch {
            try {
                transactionRepository.deleteTransaction(journalId)
                _userMessage.value = "Transaction deleted."
            } catch (e: Exception) {
                _userMessage.value = e.message ?: "Failed to delete transaction"
            }
        }
    }

    fun clearMessage() {
        _userMessage.value = null
    }

    class Factory(
        private val transactionRepository: TransactionRepository,
        private val accountRepository: AccountRepository,
        private val appSettingsDataStore: AppSettingsDataStore? = null
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return LedgerViewModel(transactionRepository, accountRepository, appSettingsDataStore) as T
        }
    }
}
