package com.fidluc.moneymanager.feature.ledger

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.fidluc.moneymanager.core.datastore.AppSettingsDataStore
import com.fidluc.moneymanager.core.preferences.FirstDayOfWeek
import com.fidluc.moneymanager.core.utils.DateUtils
import com.fidluc.moneymanager.core.utils.toFtsQuery
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.repository.AccountRepository
import com.fidluc.moneymanager.data.repository.TransactionRepository
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.time.Duration.Companion.milliseconds

private data class DataQueryState(
    val query: String,
    val accountId: Long?,
    val type: String?,
    val calendar: Calendar,
    val viewMode: LedgerViewMode,
    val accountFilterLimit: Int
)

/**
 * ViewModel managing double-entry ledger history, Day vs Month View Mode switching,
 * user's date format preference, debounced FTS4 search, and void/delete actions.
 */
@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
class LedgerViewModel(
    private val transactionRepository: TransactionRepository,
    accountRepository: AccountRepository,
    appSettingsDataStore: AppSettingsDataStore? = null
) : ViewModel() {

    private val activeAccountsFlow = accountRepository.observeAllActiveAccounts()
    private val allAccountsFlow = accountRepository.observeAllAccountsIncludingArchived()

    private val _calendar = MutableStateFlow(Calendar.getInstance())
    private val _viewMode = MutableStateFlow(LedgerViewMode.DAY)
    private val _selectedDateKey =
        MutableStateFlow(
            DateUtils.formatDate(
                System.currentTimeMillis(),
                DATE_KEY_PATTERN,
                Locale.US
            )
        )

    private val _isSearchVisible = MutableStateFlow(false)
    private val _isFilterVisible = MutableStateFlow(false)

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery

    private val _selectedAccountId = MutableStateFlow<Long?>(null)
    private val _accountFilterLimit = MutableStateFlow(100)

    private val _selectedTransactionType = MutableStateFlow<String?>(null)
    private val inFlightJournalIds: MutableSet<Long> =
        java.util.Collections.synchronizedSet(mutableSetOf())

    private val _userMessage = Channel<String>(Channel.BUFFERED)
    private val _isSelectionMode = MutableStateFlow(false)
    val isSelectionMode: StateFlow<Boolean> = _isSelectionMode.asStateFlow()

    private val _selectedJournalIds = MutableStateFlow<Set<Long>>(emptySet())
    val selectedJournalIds: StateFlow<Set<Long>> = _selectedJournalIds.asStateFlow()

    private val debouncedSearchQuery = _searchQuery
        .debounce(300L.milliseconds)
        .distinctUntilChanged()

    private val transactionsFlow = combine(
        combine(
            debouncedSearchQuery,
            _selectedAccountId,
            _selectedTransactionType
        ) { query, accountId, type -> Triple(query.trim(), accountId, type) },
        combine(_calendar, _viewMode, _accountFilterLimit) { cal, mode, limit ->
            Triple(cal, mode, limit)
        }
    ) { (query, accountId, type), (cal, mode, limit) ->
        DataQueryState(query, accountId, type, cal, mode, limit)
    }.distinctUntilChanged().flatMapLatest { state ->
        when {
            state.type == "VOIDED" -> {
                val (startTime, endTime) = getBoundsForMode(state.calendar, state.viewMode)
                transactionRepository.observeVoidedTransactionsForDateRange(startTime, endTime)
                    .map { list ->
                        list.filter { jwl ->
                            val matchesAccount = state.accountId == null ||
                                    jwl.legs.any { it.accountId == state.accountId }
                            val matchesQuery = state.query.isBlank() ||
                                    jwl.journal.description.contains(
                                        state.query,
                                        ignoreCase = true
                                    ) ||
                                    jwl.journal.referenceNo.contains(
                                        state.query,
                                        ignoreCase = true
                                    ) ||
                                    jwl.legs.any {
                                        it.notes.contains(
                                            state.query,
                                            ignoreCase = true
                                        )
                                    }
                            matchesAccount && matchesQuery
                        }
                    }
            }

            state.query.isNotBlank() -> {
                val ftsQuery = state.query.toFtsQuery()
                if (ftsQuery.isNotBlank()) {
                    val fetchLimit = if (state.accountId != null || state.type != null) 500 else 100
                    transactionRepository.searchTransactions(ftsQuery, limit = fetchLimit)
                        .map { list ->
                            if (state.accountId != null) {
                                list.filter { jwl -> jwl.legs.any { it.accountId == state.accountId } }
                            } else {
                                list
                            }
                        }
                } else {
                    flowOf(emptyList())
                }
            }

            state.accountId != null -> {
                val (startTime, endTime) = getBoundsForMode(state.calendar, state.viewMode)
                transactionRepository.observeTransactionsForAccountInRange(
                    accountId = state.accountId,
                    startTime = startTime,
                    endTime = endTime,
                    limit = state.accountFilterLimit
                )
            }

            else -> {
                val (startTime, endTime) = getBoundsForMode(state.calendar, state.viewMode)
                transactionRepository.observeTransactionsForDateRange(startTime, endTime)
            }
        }
    }

    private data class LedgerDateRangeKey(
        val calendar: Calendar,
        val mode: LedgerViewMode
    )

    private data class LedgerFilterKey(
        val typeFilter: String?,
        val accountId: Long?,
        val query: String
    )

    private val dailyCashFlowFlow = combine(_calendar, _viewMode) { cal, mode ->
        LedgerDateRangeKey(cal, mode)
    }.flatMapLatest { (cal, mode) ->
        val (startTime, endTime) = getBoundsForMode(cal, mode)
        transactionRepository.observeDailyCashFlowBetween(startTime, endTime)
    }

    val userMessage: Flow<String> = _userMessage.receiveAsFlow()

    private val firstDayOfWeekFlow =
        appSettingsDataStore?.firstDayOfWeekFlow ?: flowOf(FirstDayOfWeek.MONDAY)

    private val dateFormatFlow =
        appSettingsDataStore?.dateFormatFlow ?: flowOf(DateUtils.DISPLAY_DATE_FORMAT)

    val headerUiState: StateFlow<LedgerHeaderUiState> = combine(
        _calendar,
        _viewMode,
        _isSearchVisible,
        _isFilterVisible,
        _selectedDateKey,
        firstDayOfWeekFlow
    ) { flows: Array<Any?> ->
        val cal = flows[0] as Calendar
        val viewMode = flows[1] as LedgerViewMode
        val searchVisible = flows[2] as Boolean
        val filterVisible = flows[3] as Boolean
        val dateKey = flows[4] as String
        val firstDay = flows[5] as FirstDayOfWeek

        val label = if (viewMode == LedgerViewMode.MONTH) {
            DateUtils.formatDate(cal.timeInMillis, DateUtils.MONTH_YEAR_FORMAT)
        } else {
            DateUtils.formatDate(cal.timeInMillis, DAY_LABEL_PATTERN)
        }

        LedgerHeaderUiState(
            viewMode = viewMode,
            selectedMonthLabel = label,
            selectedDateMillis = cal.timeInMillis,
            selectedDateKey = dateKey,
            isSearchVisible = searchVisible,
            isFilterVisible = filterVisible,
            firstDayOfWeek = firstDay
        )
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = LedgerHeaderUiState()
    )

    val filterUiState: StateFlow<LedgerFilterUiState> = combine(
        _searchQuery,
        _selectedAccountId,
        _selectedTransactionType,
        activeAccountsFlow
    ) { query, accountId, typeFilter, accounts ->
        LedgerFilterUiState(
            searchQuery = query,
            selectedAccountId = accountId,
            selectedTransactionType = typeFilter,
            accountMap = accounts.associateBy { it.id }
        )
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = LedgerFilterUiState()
    )

    val kpiUiState: StateFlow<LedgerKpiUiState> = dailyCashFlowFlow.map { dailyCashFlows ->
        val cashFlowMap = dailyCashFlows.associateBy { it.dateKey }
        val monthTotalIncome = dailyCashFlows.sumOf { it.incomeAmount }
        val monthTotalExpense = dailyCashFlows.sumOf { it.expenseAmount }
        LedgerKpiUiState(
            monthTotalIncome = monthTotalIncome,
            monthTotalExpense = monthTotalExpense,
            monthNetFlow = monthTotalIncome - monthTotalExpense,
            dailyCashFlow = cashFlowMap
        )
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = LedgerKpiUiState()
    )

    private val activeFilterFlow = combine(
        _selectedTransactionType,
        _selectedAccountId,
        debouncedSearchQuery
    ) { typeFilter, accountId, query ->
        LedgerFilterKey(typeFilter, accountId, query)
    }

    val transactionsUiState: StateFlow<LedgerTransactionsUiState> = combine(
        transactionsFlow,
        allAccountsFlow,
        activeFilterFlow,
        combine(dailyCashFlowFlow, dateFormatFlow, _accountFilterLimit) { daily, fmt, limit ->
            Triple(daily, fmt, limit)
        }
    ) { rawTransactions, accounts, (typeFilter, selectedAccountId, searchQuery), (dailyCashFlows, dateFormatPattern, accountFilterLimit) ->
        val isUnfiltered = selectedAccountId == null && typeFilter == null && searchQuery.isBlank()
        val accMap = accounts.associateBy { it.id }
        val typeFilteredTransactions = if (typeFilter != null && typeFilter != "VOIDED") {
            rawTransactions.filter { tx ->
                val types = tx.legs.mapNotNull { accMap[it.accountId]?.type }
                val txType = when {
                    types.any { it == AccountType.INCOME } -> "INCOME"
                    types.any { it == AccountType.EXPENSE } -> "EXPENSE"
                    else -> "TRANSFER"
                }
                txType == typeFilter
            }
        } else {
            rawTransactions
        }

        val cashFlowMap = if (dailyCashFlows.isEmpty()) {
            emptyMap()
        } else {
            dailyCashFlows.associateBy { it.dateKey }
        }
        val nowMillis = System.currentTimeMillis()
        val todayKey = DateUtils.formatDate(nowMillis, DATE_KEY_PATTERN, Locale.US)
        val yesterdayKey =
            DateUtils.formatDate(nowMillis - MILLIS_PER_DAY, DATE_KEY_PATTERN, Locale.US)

        val dayGroups = typeFilteredTransactions
            .groupBy { tx ->
                DateUtils.formatDate(tx.journal.timestamp, DATE_KEY_PATTERN, Locale.US)
            }
            .map { (dayKey, dayTransactions) ->
                val dayTimestamp = dayTransactions.firstOrNull()?.journal?.timestamp ?: 0L
                val dayHeaderTitle = when (dayKey) {
                    todayKey -> "Today"
                    yesterdayKey -> "Yesterday"
                    else -> DateUtils.formatDate(dayTimestamp, dateFormatPattern)
                        .ifEmpty {
                            DateUtils.formatDate(
                                dayTimestamp,
                                DateUtils.DISPLAY_DATE_FORMAT
                            )
                        }
                }

                val dayCashFlow = if (isUnfiltered) cashFlowMap[dayKey] else null
                var dayIncome = 0.0
                var dayExpense = 0.0
                if (dayCashFlow != null) {
                    dayIncome = dayCashFlow.incomeAmount
                    dayExpense = dayCashFlow.expenseAmount
                } else {
                    for (tx in dayTransactions) {
                        if (!tx.journal.isVoided && tx.journal.reversalOfId == null) {
                            for (leg in tx.legs) {
                                when (accMap[leg.accountId]?.type) {
                                    AccountType.INCOME -> {
                                        dayIncome += if (leg.entryType == com.fidluc.moneymanager.data.database.model.EntryType.CREDIT) leg.amount else -leg.amount
                                    }

                                    AccountType.EXPENSE -> {
                                        dayExpense += if (leg.entryType == com.fidluc.moneymanager.data.database.model.EntryType.DEBIT) leg.amount else -leg.amount
                                    }

                                    else -> {}
                                }
                            }
                        }
                    }
                }

                LedgerDayGroup(
                    dayKey = dayKey,
                    dayTimestamp = dayTimestamp,
                    dayHeaderTitle = dayHeaderTitle,
                    dayIncome = dayIncome,
                    dayExpense = dayExpense,
                    transactions = dayTransactions.toImmutableList()
                )
            }
            .toImmutableList()

        val hasMore = selectedAccountId != null &&
                searchQuery.isBlank() &&
                typeFilter != "VOIDED" &&
                accountFilterLimit < 5000 &&
                rawTransactions.size >= accountFilterLimit

        LedgerTransactionsUiState(
            transactions = typeFilteredTransactions.toImmutableList(),
            dayGroups = dayGroups,
            accountMap = accMap,
            hasMore = hasMore,
            isLoading = false
        )
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = LedgerTransactionsUiState(isLoading = true)
    )


    fun setViewMode(mode: LedgerViewMode) {
        _accountFilterLimit.value = 100
        _viewMode.value = mode
    }

    fun onPreviousPeriod() {
        _accountFilterLimit.value = 100
        val cal = _calendar.value.clone() as Calendar
        if (_viewMode.value == LedgerViewMode.MONTH) {
            cal.add(Calendar.MONTH, -1)
        } else {
            cal.add(Calendar.DAY_OF_YEAR, -1)
        }
        _calendar.value = cal
    }

    fun onNextPeriod() {
        _accountFilterLimit.value = 100
        val cal = _calendar.value.clone() as Calendar
        if (_viewMode.value == LedgerViewMode.MONTH) {
            cal.add(Calendar.MONTH, 1)
        } else {
            cal.add(Calendar.DAY_OF_YEAR, 1)
        }
        _calendar.value = cal
    }

    fun onSelectDateMillis(timestampMillis: Long) {
        _accountFilterLimit.value = 100
        val cal = Calendar.getInstance().apply {
            timeInMillis = timestampMillis
        }
        _calendar.value = cal
        _selectedDateKey.value =
            DateUtils.formatDate(cal.timeInMillis, DATE_KEY_PATTERN, Locale.US)
    }

    fun loadMoreAccountFiltered() {
        _accountFilterLimit.value = (_accountFilterLimit.value + 100).coerceAtMost(5000)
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
        _accountFilterLimit.value = 100
        _selectedAccountId.value = accountId
    }

    fun onTypeFilterSelect(type: String?) {
        _accountFilterLimit.value = 100
        _selectedTransactionType.value = type
    }

    fun voidTransaction(journalId: Long, reason: String = "Reversal requested") {
        if (!inFlightJournalIds.add(journalId)) return
        viewModelScope.launch {
            try {
                transactionRepository.voidTransaction(journalId, reason)
                _userMessage.trySend("Transaction voided and reversal entry posted.")
            } catch (e: Exception) {
                _userMessage.trySend(e.message ?: "Failed to void transaction")
            } finally {
                inFlightJournalIds.remove(journalId)
            }
        }
    }

    fun deleteTransaction(journalId: Long) {
        if (!inFlightJournalIds.add(journalId)) return
        viewModelScope.launch {
            try {
                transactionRepository.deleteTransaction(journalId)
                _userMessage.trySend("Transaction deleted.")
            } catch (e: Exception) {
                _userMessage.trySend(e.message ?: "Failed to delete transaction")
            } finally {
                inFlightJournalIds.remove(journalId)
            }
        }
    }

    fun enterSelectionMode(initialJournalId: Long? = null) {
        _isSelectionMode.value = true
        if (initialJournalId != null) {
            _selectedJournalIds.value += initialJournalId
        }
    }

    fun toggleSelection(journalId: Long) {
        val current = _selectedJournalIds.value
        val updated = if (journalId in current) current - journalId else current + journalId
        _selectedJournalIds.value = updated
    }

    fun selectAllVisible() {
        val visibleIds = transactionsUiState.value.transactions
            .asSequence()
            .filter { it.journal.reversalOfId == null }
            .map { it.journal.id }
            .toSet()
        _selectedJournalIds.value = visibleIds
    }

    fun clearSelection() {
        _isSelectionMode.value = false
        _selectedJournalIds.value = emptySet()
    }

    private val isBulkActionInFlight = AtomicBoolean(false)

    fun bulkVoidSelected() {
        val ids = _selectedJournalIds.value.toList()
        if (ids.isEmpty()) return
        if (!isBulkActionInFlight.compareAndSet(false, true)) {
            _userMessage.trySend("Another bulk action is in progress. Please wait.")
            return
        }
        viewModelScope.launch {
            try {
                val res = transactionRepository.voidTransactionsBulk(ids)
                clearSelection()
                _userMessage.trySend(
                    if (res.skippedCount > 0) {
                        "${res.affectedCount} voided, ${res.skippedCount} skipped (protected or already voided)."
                    } else {
                        "${res.affectedCount} transaction(s) voided."
                    }
                )
            } catch (e: Exception) {
                _userMessage.trySend(e.message ?: "Failed to void selected transactions")
            } finally {
                isBulkActionInFlight.set(false)
            }
        }
    }

    fun bulkDeleteSelected() {
        val ids = _selectedJournalIds.value.toList()
        if (ids.isEmpty()) return
        if (!isBulkActionInFlight.compareAndSet(false, true)) {
            _userMessage.trySend("Another bulk action is in progress. Please wait.")
            return
        }
        viewModelScope.launch {
            try {
                val res = transactionRepository.deleteTransactionsBulk(ids)
                clearSelection()
                _userMessage.trySend(
                    if (res.skippedCount > 0) {
                        "${res.affectedCount} deleted, ${res.skippedCount} skipped (linked to trades/assets)."
                    } else {
                        "${res.affectedCount} transaction(s) deleted."
                    }
                )
            } catch (e: Exception) {
                _userMessage.trySend(e.message ?: "Failed to delete selected transactions")
            } finally {
                isBulkActionInFlight.set(false)
            }
        }
    }

    fun bulkRecategorizeSelected(newCategoryId: Long, expectedType: AccountType) {
        val ids = _selectedJournalIds.value.toList()
        if (ids.isEmpty()) return
        if (!isBulkActionInFlight.compareAndSet(false, true)) {
            _userMessage.trySend("Another bulk action is in progress. Please wait.")
            return
        }
        viewModelScope.launch {
            try {
                val res = transactionRepository.recategorizeTransactionsBulk(
                    journalIds = ids,
                    newCategoryId = newCategoryId,
                    expectedType = expectedType
                )
                clearSelection()
                _userMessage.trySend(
                    if (res.skippedCount > 0) {
                        "${res.affectedCount} updated, ${res.skippedCount} skipped."
                    } else {
                        "${res.affectedCount} transaction(s) recategorized."
                    }
                )
            } catch (e: Exception) {
                _userMessage.trySend(e.message ?: "Failed to recategorize transactions")
            } finally {
                isBulkActionInFlight.set(false)
            }
        }
    }

    companion object {
        private const val DATE_KEY_PATTERN = "yyyy-MM-dd"
        private const val DAY_LABEL_PATTERN = "dd MMM yy"
        private const val MILLIS_PER_DAY = 86_400_000L

        fun Factory(
            transactionRepository: TransactionRepository,
            accountRepository: AccountRepository,
            appSettingsDataStore: AppSettingsDataStore? = null
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                LedgerViewModel(transactionRepository, accountRepository, appSettingsDataStore)
            }
        }
    }
}
