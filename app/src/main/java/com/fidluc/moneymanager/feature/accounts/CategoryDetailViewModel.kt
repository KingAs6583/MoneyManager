package com.fidluc.moneymanager.feature.accounts

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.fidluc.moneymanager.core.utils.DateUtils
import com.fidluc.moneymanager.core.utils.FiscalYearContext
import com.fidluc.moneymanager.core.utils.FiscalYearStartMonth
import com.fidluc.moneymanager.core.utils.KeyedFlightGuard
import com.fidluc.moneymanager.core.utils.LocaleCurrencyHelper
import com.fidluc.moneymanager.core.utils.SingleFlightGuard
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.EnvelopeEntity
import com.fidluc.moneymanager.data.database.entity.EnvelopeRuleEntity
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.JournalWithLegs
import com.fidluc.moneymanager.data.database.model.RuleType
import com.fidluc.moneymanager.data.database.model.SubcategorySpendingTuple
import com.fidluc.moneymanager.data.repository.AccountRepository
import com.fidluc.moneymanager.data.repository.AccountTreeNode
import com.fidluc.moneymanager.data.repository.EnvelopeRepository
import com.fidluc.moneymanager.data.repository.TransactionRepository
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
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
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Calendar

data class SubcategoryShare(
    val accountId: Long,
    val name: String,
    val balance: Double,
    val percentageOfParent: Double,
    val isDirectSelf: Boolean = false
)

private data class PeriodMetricsData(
    val period: CategoryPeriodScope,
    val monthOffset: Int,
    val monthLabel: String,
    val categorySpent: Double,
    val totalExpense: Double,
    val subTuples: List<SubcategorySpendingTuple>
)

enum class CategoryPeriodScope(val label: String) {
    MONTH("Month"),
    THIS_FISCAL_YEAR("This FY"),
    ALL_TIME("All Time");

    companion object {
        fun fromNameOrDefault(name: String): CategoryPeriodScope =
            entries.firstOrNull { it.name == name } ?: MONTH
    }
}

/**
 * Sliced UI State for Category header, total balance, period spending, and subcategory distribution
 */
@Immutable
data class CategorySummaryUiState(
    val category: AccountEntity? = null,
    val directBalance: Double = 0.0,
    val groupTotalBalance: Double = 0.0,
    val periodSpent: Double = 0.0,
    val spendSharePercentage: Double = 0.0,
    val selectedPeriod: CategoryPeriodScope = CategoryPeriodScope.MONTH,
    val monthOffset: Int = 0,
    val monthLabel: String = "",
    val subcategories: ImmutableList<SubcategoryShare> = persistentListOf(),
    val isIncome: Boolean = false,
    val isParentCategory: Boolean = false,
    val isLoading: Boolean = true
)

/**
 * Sliced UI State for Category Envelope Allocation Rules (for income categories)
 */
@Immutable
data class CategoryEnvelopeRulesUiState(
    val envelopeRules: ImmutableList<EnvelopeRuleEntity> = persistentListOf(),
    val activeEnvelopes: ImmutableList<EnvelopeEntity> = persistentListOf()
)

@OptIn(ExperimentalCoroutinesApi::class)
class CategoryDetailViewModel(
    val categoryId: Long,
    private val accountRepository: AccountRepository,
    private val transactionRepository: TransactionRepository,
    private val envelopeRepository: EnvelopeRepository,
    initialPeriod: CategoryPeriodScope = CategoryPeriodScope.MONTH,
    initialMonthOffset: Int = 0,
    fiscalYearStartMonthFlow: Flow<FiscalYearStartMonth> = flowOf(
        LocaleCurrencyHelper.getDefaultFiscalYearStartMonth()
    )
) : ViewModel() {

    private val fyStartMonthDistinct: Flow<FiscalYearStartMonth> =
        fiscalYearStartMonthFlow.distinctUntilChanged()

    private val _userMessage = Channel<String>(Channel.BUFFERED)
    val userMessage: Flow<String> = _userMessage.receiveAsFlow()

    private val _selectedFilterAccountId = MutableStateFlow<Long?>(null)
    val selectedFilterAccountId: StateFlow<Long?> = _selectedFilterAccountId.asStateFlow()

    private val _selectedPeriod = MutableStateFlow(initialPeriod)
    val selectedPeriod: StateFlow<CategoryPeriodScope> = _selectedPeriod.asStateFlow()

    private val _monthOffset = MutableStateFlow(initialMonthOffset.coerceAtMost(0))

    fun setFilterAccountId(accountId: Long?) {
        _selectedFilterAccountId.value = accountId
    }

    fun setSelectedPeriod(period: CategoryPeriodScope) {
        _selectedPeriod.value = period
    }

    fun stepMonth(delta: Int) {
        _monthOffset.value = (_monthOffset.value + delta).coerceAtMost(0)
    }

    private fun formatMonthLabel(monthOffset: Int): String {
        val cal = Calendar.getInstance().apply {
            set(Calendar.DAY_OF_MONTH, 1)
            add(Calendar.MONTH, monthOffset)
        }
        return DateUtils.formatDate(
            cal.timeInMillis,
            "MMM yyyy"
        )
    }

    private fun getPeriodRange(
        period: CategoryPeriodScope,
        monthOffset: Int,
        fyStartMonth: FiscalYearStartMonth
    ): Pair<Long, Long> {
        val cal = Calendar.getInstance()
        return when (period) {
            CategoryPeriodScope.MONTH -> {
                cal.set(Calendar.DAY_OF_MONTH, 1)
                cal.add(Calendar.MONTH, monthOffset)
                cal.set(Calendar.HOUR_OF_DAY, 0)
                cal.set(Calendar.MINUTE, 0)
                cal.set(Calendar.SECOND, 0)
                cal.set(Calendar.MILLISECOND, 0)
                val start = cal.timeInMillis
                cal.set(
                    Calendar.DAY_OF_MONTH,
                    cal.getActualMaximum(Calendar.DAY_OF_MONTH)
                )
                cal.set(Calendar.HOUR_OF_DAY, 23)
                cal.set(Calendar.MINUTE, 59)
                cal.set(Calendar.SECOND, 59)
                cal.set(Calendar.MILLISECOND, 999)
                val end = cal.timeInMillis
                start to end
            }

            CategoryPeriodScope.THIS_FISCAL_YEAR -> {
                FiscalYearContext(fyStartMonth).getFiscalYearRange()
            }

            CategoryPeriodScope.ALL_TIME -> 0L to Long.MAX_VALUE
        }
    }

    private data class CategoryPeriodKey(
        val period: CategoryPeriodScope,
        val offset: Int,
        val fyStart: FiscalYearStartMonth
    )

    private data class CategoryAccountsPeriodKey(
        val accountMap: Map<Long, AccountEntity>,
        val periodKey: CategoryPeriodKey
    )

    private val categoryFlow = accountRepository.observeAccount(categoryId)
        .shareIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            replay = 1
        )

    private val periodKeyFlow = combine(
        _selectedPeriod,
        _monthOffset,
        fyStartMonthDistinct
    ) { period, offset, fyStart ->
        CategoryPeriodKey(period, offset, fyStart)
    }.distinctUntilChanged()

    val summaryUiState: StateFlow<CategorySummaryUiState> = categoryFlow.flatMapLatest { category ->
        if (category == null) {
            flowOf(CategorySummaryUiState(category = null, isLoading = false))
        } else {
            val isIncome = category.type == AccountType.INCOME
            combine(
                accountRepository.observeHierarchicalTree(category.type),
                periodKeyFlow.flatMapLatest { (period, offset, fyStart) ->
                    val (start, end) = getPeriodRange(period, offset, fyStart)
                    val label =
                        if (period == CategoryPeriodScope.MONTH) formatMonthLabel(offset) else ""
                    val totalExpenseFlow = if (isIncome) {
                        flowOf(0.0)
                    } else {
                        accountRepository.observeTotalExpenseForPeriod(start, end)
                    }
                    combine(
                        accountRepository.observeCategorySpendingForPeriod(categoryId, start, end),
                        totalExpenseFlow,
                        accountRepository.observeSubcategorySpendingForPeriod(
                            categoryId,
                            start,
                            end
                        )
                    ) { catSpent, totalSpent, subTuples ->
                        PeriodMetricsData(period, offset, label, catSpent, totalSpent, subTuples)
                    }
                }
            ) { tree, metrics ->
                var targetNode: AccountTreeNode? = null
                for (root in tree) {
                    if (root.accountId == categoryId) {
                        targetNode = root
                        break
                    }
                    for (child in root.children) {
                        if (child.accountId == categoryId) {
                            targetNode = child
                            break
                        }
                    }
                    if (targetNode != null) break
                }

                val spendShare =
                    if (!isIncome && metrics.totalExpense > 0.0) (metrics.categorySpent / metrics.totalExpense) * 100.0 else 0.0

                if (targetNode != null) {
                    val isParent = targetNode.children.isNotEmpty()
                    val groupTotal = targetNode.groupTotalBalance
                    val periodSpent = metrics.categorySpent

                    // Period-scoped subcategory breakdown: dynamically reflects selected filter period
                    val subShares = if (isParent && metrics.subTuples.isNotEmpty()) {
                        val totalSubPeriod = metrics.subTuples.sumOf { it.periodSpent }
                        val baseTotal = if (periodSpent > 0.0) periodSpent else totalSubPeriod
                        val mappedSubs = metrics.subTuples.map { subTuple ->
                            val pct =
                                if (baseTotal > 0.0) (subTuple.periodSpent / baseTotal) * 100.0 else 0.0
                            SubcategoryShare(
                                accountId = subTuple.accountId,
                                name = subTuple.accountName,
                                balance = subTuple.periodSpent,
                                percentageOfParent = pct
                            )
                        }
                        val directPeriodAmount = (periodSpent - totalSubPeriod).coerceAtLeast(0.0)
                        if (directPeriodAmount > 0.005) {
                            val directPct =
                                if (baseTotal > 0.0) (directPeriodAmount / baseTotal) * 100.0 else 0.0
                            mappedSubs + SubcategoryShare(
                                accountId = categoryId,
                                name = "Direct (${category.name})",
                                balance = directPeriodAmount,
                                percentageOfParent = directPct,
                                isDirectSelf = true
                            )
                        } else {
                            mappedSubs
                        }
                    } else if (isParent && metrics.period != CategoryPeriodScope.ALL_TIME) {
                        targetNode.children.map { child ->
                            SubcategoryShare(
                                accountId = child.accountId,
                                name = child.name,
                                balance = 0.0,
                                percentageOfParent = 0.0
                            )
                        }
                    } else {
                        val mappedSubs = targetNode.children.map { child ->
                            val pct =
                                if (groupTotal > 0.0) (child.directBalance / groupTotal) * 100.0 else 0.0
                            SubcategoryShare(
                                accountId = child.accountId,
                                name = child.name,
                                balance = child.directBalance,
                                percentageOfParent = pct
                            )
                        }
                        if (isParent && targetNode.directBalance > 0.005) {
                            val directPct =
                                if (groupTotal > 0.0) (targetNode.directBalance / groupTotal) * 100.0 else 0.0
                            mappedSubs + SubcategoryShare(
                                accountId = categoryId,
                                name = "Direct (${category.name})",
                                balance = targetNode.directBalance,
                                percentageOfParent = directPct,
                                isDirectSelf = true
                            )
                        } else {
                            mappedSubs
                        }
                    }

                    CategorySummaryUiState(
                        category = category,
                        directBalance = targetNode.directBalance,
                        groupTotalBalance = groupTotal,
                        periodSpent = periodSpent,
                        spendSharePercentage = spendShare,
                        selectedPeriod = metrics.period,
                        monthOffset = metrics.monthOffset,
                        monthLabel = metrics.monthLabel,
                        subcategories = subShares.toImmutableList(),
                        isIncome = isIncome,
                        isParentCategory = isParent,
                        isLoading = false
                    )
                } else {
                    CategorySummaryUiState(
                        category = category,
                        directBalance = 0.0,
                        groupTotalBalance = 0.0,
                        periodSpent = metrics.categorySpent,
                        spendSharePercentage = spendShare,
                        selectedPeriod = metrics.period,
                        monthOffset = metrics.monthOffset,
                        monthLabel = metrics.monthLabel,
                        subcategories = persistentListOf(),
                        isIncome = isIncome,
                        isParentCategory = false,
                        isLoading = false
                    )
                }
            }
        }
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = CategorySummaryUiState()
    )

    val categoryAccountMap: StateFlow<Map<Long, AccountEntity>> = accountRepository
        .observeAccountAndChildrenIncludingArchived(categoryId)
        .map { accounts -> accounts.associateBy { it.id } }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = emptyMap()
        )

    private val allRelevantTransactions: Flow<List<JournalWithLegs>> =
        combine(
            categoryAccountMap,
            periodKeyFlow
        ) { accMap, periodKey ->
            CategoryAccountsPeriodKey(accMap, periodKey)
        }.flatMapLatest { (accMap, periodKey) ->
            val (period, offset, fyStart) = periodKey
            val ids = accMap.keys.toList()
            if (ids.isEmpty()) flowOf(emptyList())
            else {
                if (period == CategoryPeriodScope.ALL_TIME) {
                    transactionRepository.observeTransactionsForAccounts(ids, limit = 500)
                } else {
                    val (start, end) = getPeriodRange(period, offset, fyStart)
                    transactionRepository.observeTransactionsForAccountsInRange(
                        accountIds = ids,
                        startTime = start,
                        endTime = end,
                        limit = 500
                    )
                }
            }
        }.shareIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            replay = 1
        )

    val transactionsUiState: StateFlow<ImmutableList<JournalWithLegs>> = combine(
        allRelevantTransactions,
        _selectedFilterAccountId
    ) { txs, filterId ->
        if (filterId == null) {
            txs.toImmutableList()
        } else {
            txs.filter { journalWithLegs ->
                journalWithLegs.legs.any { it.accountId == filterId }
            }.toImmutableList()
        }
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = persistentListOf()
    )

    val directTransactionsUiState: StateFlow<ImmutableList<JournalWithLegs>> =
        allRelevantTransactions
            .map { txs ->
                txs.filter { journalWithLegs ->
                    journalWithLegs.legs.any { it.accountId == categoryId }
                }.toImmutableList()
            }
            .flowOn(Dispatchers.Default)
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = persistentListOf()
            )

    val envelopeRulesUiState: StateFlow<CategoryEnvelopeRulesUiState> = combine(
        envelopeRepository.observeAllRules(),
        envelopeRepository.observeActiveEnvelopes()
    ) { rules, envelopes ->
        CategoryEnvelopeRulesUiState(
            envelopeRules = rules.filter { it.incomeCategoryId == categoryId }.toImmutableList(),
            activeEnvelopes = envelopes.toImmutableList()
        )
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = CategoryEnvelopeRulesUiState()
    )

    private val saveRuleGuard = SingleFlightGuard()
    private val deleteRuleGuard = KeyedFlightGuard<Long>()

    fun saveAllocationRule(envelopeId: Long, percentage: Double): Boolean {
        if (!percentage.isFinite() || percentage <= 0.0 || percentage > 100.0) {
            _userMessage.trySend("Allocation percentage must be greater than 0 and at most 100.")
            return false
        }
        if (!saveRuleGuard.tryAcquire()) {
            _userMessage.trySend("Another operation is in progress. Please try again.")
            return false
        }
        viewModelScope.launch {
            try {
                envelopeRepository.saveRule(
                    EnvelopeRuleEntity(
                        envelopeId = envelopeId,
                        incomeCategoryId = categoryId,
                        ruleType = RuleType.PERCENTAGE,
                        allocationValue = percentage,
                        isActive = true
                    )
                )
                _userMessage.trySend("Envelope allocation rule saved.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _userMessage.trySend(e.message ?: "Failed to save rule")
            } finally {
                saveRuleGuard.release()
            }
        }
        return true
    }

    fun deleteRule(rule: EnvelopeRuleEntity): Boolean {
        if (!deleteRuleGuard.tryAcquire(rule.id)) {
            _userMessage.trySend("This rule is currently being updated. Please try again.")
            return false
        }
        viewModelScope.launch {
            try {
                envelopeRepository.deleteRule(rule)
                _userMessage.trySend("Allocation rule removed.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _userMessage.trySend(e.message ?: "Failed to delete rule")
            } finally {
                deleteRuleGuard.release(rule.id)
            }
        }
        return true
    }

    companion object {
        fun Factory(
            categoryId: Long,
            accountRepository: AccountRepository,
            transactionRepository: TransactionRepository,
            envelopeRepository: EnvelopeRepository,
            initialPeriod: CategoryPeriodScope = CategoryPeriodScope.MONTH,
            initialMonthOffset: Int = 0,
            fiscalYearStartMonthFlow: Flow<FiscalYearStartMonth> = flowOf(
                LocaleCurrencyHelper.getDefaultFiscalYearStartMonth()
            )
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                CategoryDetailViewModel(
                    categoryId = categoryId,
                    accountRepository = accountRepository,
                    transactionRepository = transactionRepository,
                    envelopeRepository = envelopeRepository,
                    initialPeriod = initialPeriod,
                    initialMonthOffset = initialMonthOffset,
                    fiscalYearStartMonthFlow = fiscalYearStartMonthFlow
                )
            }
        }
    }
}
