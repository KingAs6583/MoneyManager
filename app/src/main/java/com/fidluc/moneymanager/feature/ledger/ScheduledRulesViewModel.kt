package com.fidluc.moneymanager.feature.ledger

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.fidluc.moneymanager.data.database.entity.RecurringTransactionEntity
import com.fidluc.moneymanager.data.repository.AccountRepository
import com.fidluc.moneymanager.data.repository.RecurringTransactionRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@Immutable
data class ScheduledRulesUiState(
    val rules: List<RecurringTransactionEntity> = emptyList(),
    val accountNameMap: Map<Long, String> = emptyMap(),
    val isLoading: Boolean = false
)

class ScheduledRulesViewModel(
    private val recurringRepo: RecurringTransactionRepository,
    private val accountRepo: AccountRepository
) : ViewModel() {

    private val _isLoading = MutableStateFlow(false)

    val uiState: StateFlow<ScheduledRulesUiState> = combine(
        recurringRepo.observeAllRecurring(),
        accountRepo.observeAllActiveAccounts(),
        _isLoading
    ) { rules, accounts, loading ->
        val nameMap = accounts.associate { it.id to it.name }
        ScheduledRulesUiState(
            rules = rules,
            accountNameMap = nameMap,
            isLoading = loading
        )
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = ScheduledRulesUiState(isLoading = true)
    )

    fun toggleActive(rule: RecurringTransactionEntity) {
        viewModelScope.launch {
            recurringRepo.updateRecurring(rule.copy(isActive = !rule.isActive))
        }
    }

    fun deleteRule(rule: RecurringTransactionEntity) {
        viewModelScope.launch {
            recurringRepo.deleteRecurring(rule)
        }
    }

    class Factory(
        private val recurringRepo: RecurringTransactionRepository,
        private val accountRepo: AccountRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ScheduledRulesViewModel(recurringRepo, accountRepo) as T
        }
    }
}
