package com.fidluc.moneymanager.feature.accounts

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.EnvelopeEntity
import com.fidluc.moneymanager.data.database.entity.EnvelopeRuleEntity
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.JournalWithLegs
import com.fidluc.moneymanager.data.database.model.RuleType
import com.fidluc.moneymanager.data.repository.AccountRepository
import com.fidluc.moneymanager.data.repository.EnvelopeRepository
import com.fidluc.moneymanager.data.repository.TransactionRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SubcategoryShare(
    val accountId: Long,
    val name: String,
    val balance: Double,
    val percentageOfParent: Double,
    val isDirectSelf: Boolean = false
)

private data class PeriodMetricsData(
    val period: CategoryPeriodScope,
    val categorySpent: Double,
    val totalExpense: Double,
    val subTuples: List<com.fidluc.moneymanager.data.database.model.SubcategorySpendingTuple>
)

enum class CategoryPeriodScope(val label: String) {
    THIS_MONTH("This Month"),
    LAST_MONTH("Last Month"),
    THIS_FISCAL_YEAR("This FY"),
    ALL_TIME("All Time")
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
    val selectedPeriod: CategoryPeriodScope = CategoryPeriodScope.THIS_MONTH,
    val subcategories: List<SubcategoryShare> = emptyList(),
    val isIncome: Boolean = false,
    val isParentCategory: Boolean = false,
    val isLoading: Boolean = true
)

/**
 * Sliced UI State for Category Envelope Allocation Rules (for income categories)
 */
@Immutable
data class CategoryEnvelopeRulesUiState(
    val envelopeRules: List<EnvelopeRuleEntity> = emptyList(),
    val activeEnvelopes: List<EnvelopeEntity> = emptyList()
)

@OptIn(ExperimentalCoroutinesApi::class)
class CategoryDetailViewModel(
    val categoryId: Long,
    private val accountRepository: AccountRepository,
    private val transactionRepository: TransactionRepository,
    private val envelopeRepository: EnvelopeRepository
) : ViewModel() {

    private val _userMessage = Channel<String>(Channel.BUFFERED)
    val userMessage: Flow<String> = _userMessage.receiveAsFlow()

    private val _selectedFilterAccountId = MutableStateFlow<Long?>(null)
    val selectedFilterAccountId: StateFlow<Long?> = _selectedFilterAccountId.asStateFlow()

    private val _selectedPeriod = MutableStateFlow(CategoryPeriodScope.THIS_MONTH)
    val selectedPeriod: StateFlow<CategoryPeriodScope> = _selectedPeriod.asStateFlow()

    fun setFilterAccountId(accountId: Long?) {
        _selectedFilterAccountId.value = accountId
    }

    fun setSelectedPeriod(period: CategoryPeriodScope) {
        _selectedPeriod.value = period
    }

    private fun getPeriodRange(period: CategoryPeriodScope): Pair<Long, Long> {
        val cal = java.util.Calendar.getInstance()
        return when (period) {
            CategoryPeriodScope.THIS_MONTH -> {
                cal.set(java.util.Calendar.DAY_OF_MONTH, 1)
                cal.set(java.util.Calendar.HOUR_OF_DAY, 0)
                cal.set(java.util.Calendar.MINUTE, 0)
                cal.set(java.util.Calendar.SECOND, 0)
                cal.set(java.util.Calendar.MILLISECOND, 0)
                val start = cal.timeInMillis
                cal.set(
                    java.util.Calendar.DAY_OF_MONTH,
                    cal.getActualMaximum(java.util.Calendar.DAY_OF_MONTH)
                )
                cal.set(java.util.Calendar.HOUR_OF_DAY, 23)
                cal.set(java.util.Calendar.MINUTE, 59)
                cal.set(java.util.Calendar.SECOND, 59)
                cal.set(java.util.Calendar.MILLISECOND, 999)
                val end = cal.timeInMillis
                start to end
            }

            CategoryPeriodScope.LAST_MONTH -> {
                cal.add(java.util.Calendar.MONTH, -1)
                cal.set(java.util.Calendar.DAY_OF_MONTH, 1)
                cal.set(java.util.Calendar.HOUR_OF_DAY, 0)
                cal.set(java.util.Calendar.MINUTE, 0)
                cal.set(java.util.Calendar.SECOND, 0)
                cal.set(java.util.Calendar.MILLISECOND, 0)
                val start = cal.timeInMillis
                cal.set(
                    java.util.Calendar.DAY_OF_MONTH,
                    cal.getActualMaximum(java.util.Calendar.DAY_OF_MONTH)
                )
                cal.set(java.util.Calendar.HOUR_OF_DAY, 23)
                cal.set(java.util.Calendar.MINUTE, 59)
                cal.set(java.util.Calendar.SECOND, 59)
                cal.set(java.util.Calendar.MILLISECOND, 999)
                val end = cal.timeInMillis
                start to end
            }

            CategoryPeriodScope.THIS_FISCAL_YEAR -> {
                com.fidluc.moneymanager.core.utils.FiscalYearContext().getFiscalYearRange()
            }

            CategoryPeriodScope.ALL_TIME -> 0L to Long.MAX_VALUE
        }
    }

    val summaryUiState: StateFlow<CategorySummaryUiState> = combine(
        accountRepository.observeAccount(categoryId),
        accountRepository.observeHierarchicalTree(),
        _selectedPeriod.flatMapLatest { period ->
            val (start, end) = getPeriodRange(period)
            combine(
                accountRepository.observeCategorySpendingForPeriod(categoryId, start, end),
                accountRepository.observeTotalExpenseForPeriod(start, end),
                accountRepository.observeSubcategorySpendingForPeriod(categoryId, start, end)
            ) { catSpent, totalSpent, subTuples ->
                PeriodMetricsData(period, catSpent, totalSpent, subTuples)
            }
        }
    ) { category, tree, metrics ->
        val isIncome = category?.type == AccountType.INCOME
        val parentNode = tree.find { it.accountId == categoryId }
        val childNode = if (parentNode == null) {
            tree.flatMap { it.children }.find { it.accountId == categoryId }
        } else null

        val targetNode = parentNode ?: childNode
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
                        name = "Direct (${category?.name ?: "Main"})",
                        balance = directPeriodAmount,
                        percentageOfParent = directPct,
                        isDirectSelf = true
                    )
                } else {
                    mappedSubs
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
                        name = "Direct (${category?.name ?: "Main"})",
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
                subcategories = subShares,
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
                subcategories = emptyList(),
                isIncome = isIncome,
                isParentCategory = false,
                isLoading = false
            )
        }
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = CategorySummaryUiState()
    )

    val categoryAccountMap: StateFlow<Map<Long, AccountEntity>> = combine(
        accountRepository.observeAccount(categoryId),
        accountRepository.observeSubAccounts(categoryId)
    ) { cat, subs ->
        (listOfNotNull(cat) + subs).associateBy { it.id }
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = emptyMap()
    )

    private val allRelevantTransactions: Flow<List<JournalWithLegs>> =
        combine(categoryAccountMap, _selectedPeriod) { accMap, period ->
            accMap to period
        }.flatMapLatest { (accMap, period) ->
            val ids = accMap.keys.toList()
            if (ids.isEmpty()) flowOf(emptyList())
            else {
                val (start, end) = getPeriodRange(period)
                transactionRepository.observeTransactionsForAccounts(ids, limit = 200)
                    .flatMapLatest { txs ->
                        if (period == CategoryPeriodScope.ALL_TIME) {
                            flowOf(txs)
                        } else {
                            flowOf(txs.filter { it.journal.timestamp in start..end })
                        }
                    }
            }
        }

    val transactionsUiState: StateFlow<List<JournalWithLegs>> = combine(
        allRelevantTransactions,
        _selectedFilterAccountId
    ) { txs, filterId ->
        if (filterId == null) {
            txs
        } else {
            txs.filter { journalWithLegs ->
                journalWithLegs.legs.any { it.accountId == filterId }
            }
        }
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = emptyList()
    )

    val directTransactionsUiState: StateFlow<List<JournalWithLegs>> = allRelevantTransactions
        .map { txs ->
            txs.filter { journalWithLegs ->
                journalWithLegs.legs.any { it.accountId == categoryId }
            }
        }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = emptyList()
        )

    val envelopeRulesUiState: StateFlow<CategoryEnvelopeRulesUiState> = combine(
        envelopeRepository.observeActiveRules(),
        envelopeRepository.observeActiveEnvelopes()
    ) { rules, envelopes ->
        CategoryEnvelopeRulesUiState(
            envelopeRules = rules.filter { it.incomeCategoryId == categoryId },
            activeEnvelopes = envelopes
        )
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = CategoryEnvelopeRulesUiState()
    )

    fun saveAllocationRule(envelopeId: Long, percentage: Double) {
        viewModelScope.launch {
            try {
                envelopeRepository.saveRule(
                    EnvelopeRuleEntity(
                        envelopeId = envelopeId,
                        ruleType = RuleType.PERCENTAGE,
                        allocationValue = percentage,
                        isActive = true
                    )
                )
                _userMessage.trySend("Envelope allocation rule saved.")
            } catch (e: Exception) {
                _userMessage.trySend(e.message ?: "Failed to save rule")
            }
        }
    }

    fun deleteRule(rule: EnvelopeRuleEntity) {
        viewModelScope.launch {
            try {
                envelopeRepository.deleteRule(rule)
                _userMessage.trySend("Allocation rule removed.")
            } catch (e: Exception) {
                _userMessage.trySend(e.message ?: "Failed to delete rule")
            }
        }
    }

    companion object {
        fun Factory(
            categoryId: Long,
            accountRepository: AccountRepository,
            transactionRepository: TransactionRepository,
            envelopeRepository: EnvelopeRepository
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                CategoryDetailViewModel(
                    categoryId,
                    accountRepository,
                    transactionRepository,
                    envelopeRepository
                )
            }
        }
    }
}
