package com.fidluc.moneymanager.feature.ledger

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.fidluc.moneymanager.core.datastore.AppSettingsDataStore
import com.fidluc.moneymanager.data.repository.AccountRepository
import com.fidluc.moneymanager.data.repository.RecurringTransactionRepository
import com.fidluc.moneymanager.data.database.entity.RecurringTransactionEntity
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
    val globalCurrency: String = "$",
    val isLoading: Boolean = false
)

class ScheduledRulesViewModel(
    private val recurringRepo: RecurringTransactionRepository,
    private val accountRepo: AccountRepository,
    private val appSettingsDataStore: AppSettingsDataStore
) : ViewModel() {

    private val _isLoading = MutableStateFlow(false)

    val uiState: StateFlow<ScheduledRulesUiState> = combine(
        recurringRepo.observeAllRecurring(),
        accountRepo.observeAllActiveAccounts(),
        appSettingsDataStore.currencySymbolFlow,
        _isLoading
    ) { rules, accounts, currency, loading ->
        val nameMap = accounts.associate { it.id to it.name }
        ScheduledRulesUiState(
            rules = rules,
            accountNameMap = nameMap,
            globalCurrency = currency,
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
        private val accountRepo: AccountRepository,
        private val appSettingsDataStore: AppSettingsDataStore
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ScheduledRulesViewModel(recurringRepo, accountRepo, appSettingsDataStore) as T
        }
    }
}
