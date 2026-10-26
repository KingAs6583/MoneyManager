package com.fidluc.moneymanager.feature.accounts

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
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
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SubcategoryShare(
    val accountId: Long,
    val name: String,
    val balance: Double,
    val percentageOfParent: Double
)

/**
 * Sliced UI State for Category header, total balance, and subcategory distribution
 */
@Immutable
data class CategorySummaryUiState(
    val category: AccountEntity? = null,
    val directBalance: Double = 0.0,
    val groupTotalBalance: Double = 0.0,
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

    private val _userMessage = MutableStateFlow<String?>(null)
    val userMessage: StateFlow<String?> = _userMessage.asStateFlow()

    private val _selectedFilterAccountId = MutableStateFlow<Long?>(null)
    val selectedFilterAccountId: StateFlow<Long?> = _selectedFilterAccountId.asStateFlow()

    fun setFilterAccountId(accountId: Long?) {
        _selectedFilterAccountId.value = accountId
    }

    val summaryUiState: StateFlow<CategorySummaryUiState> = combine(
        accountRepository.observeAccount(categoryId),
        accountRepository.observeHierarchicalTree()
    ) { category, tree ->
        val isIncome = category?.type == AccountType.INCOME
        val parentNode = tree.find { it.accountId == categoryId }
        val childNode = if (parentNode == null) {
            tree.flatMap { it.children }.find { it.accountId == categoryId }
        } else null

        val targetNode = parentNode ?: childNode

        if (targetNode != null) {
            val isParent = targetNode.children.isNotEmpty()
            val groupTotal = targetNode.groupTotalBalance
            val subShares = targetNode.children.map { child ->
                val pct = if (groupTotal > 0.0) (child.directBalance / groupTotal) * 100.0 else 0.0
                SubcategoryShare(
                    accountId = child.accountId,
                    name = child.name,
                    balance = child.directBalance,
                    percentageOfParent = pct
                )
            }
            CategorySummaryUiState(
                category = category,
                directBalance = targetNode.directBalance,
                groupTotalBalance = groupTotal,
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
        categoryAccountMap.flatMapLatest { accMap ->
            val ids = accMap.keys.toList()
            if (ids.isEmpty()) flowOf(emptyList())
            else transactionRepository.observeTransactionsForAccounts(ids, limit = 200)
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

    val envelopeRulesUiState: StateFlow<CategoryEnvelopeRulesUiState> = combine(
        envelopeRepository.observeActiveRules(),
        envelopeRepository.observeActiveEnvelopes()
    ) { rules, envelopes ->
        CategoryEnvelopeRulesUiState(
            envelopeRules = rules,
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
                _userMessage.value = "Envelope allocation rule saved."
            } catch (e: Exception) {
                _userMessage.value = e.message ?: "Failed to save rule"
            }
        }
    }

    fun deleteRule(rule: EnvelopeRuleEntity) {
        viewModelScope.launch {
            try {
                envelopeRepository.deleteRule(rule)
                _userMessage.value = "Allocation rule removed."
            } catch (e: Exception) {
                _userMessage.value = e.message ?: "Failed to delete rule"
            }
        }
    }

    fun clearUserMessage() {
        _userMessage.value = null
    }

    class Factory(
        private val categoryId: Long,
        private val accountRepository: AccountRepository,
        private val transactionRepository: TransactionRepository,
        private val envelopeRepository: EnvelopeRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return CategoryDetailViewModel(
                categoryId,
                accountRepository,
                transactionRepository,
                envelopeRepository
            ) as T
        }
    }
}
