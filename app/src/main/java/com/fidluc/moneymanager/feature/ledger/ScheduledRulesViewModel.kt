package com.fidluc.moneymanager.feature.ledger

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.fidluc.moneymanager.core.automation.StartupCatchUpEngine
import com.fidluc.moneymanager.data.database.entity.RecurringTransactionEntity
import com.fidluc.moneymanager.data.repository.AccountRepository
import com.fidluc.moneymanager.data.repository.RecurringTransactionRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@Immutable
data class ScheduledRulesUiState(
    val rules: List<RecurringTransactionEntity> = emptyList(),
    val dueReminders: List<RecurringTransactionEntity> = emptyList(),
    val accountNameMap: Map<Long, String> = emptyMap(),
    val isLoading: Boolean = false
)

class ScheduledRulesViewModel(
    private val recurringRepo: RecurringTransactionRepository,
    accountRepo: AccountRepository,
    private val startupCatchUpEngine: StartupCatchUpEngine? = null
) : ViewModel() {

    private val _isLoading = MutableStateFlow(false)
    private val _dueCutoffMillis = MutableStateFlow(System.currentTimeMillis())
    private val inFlightRuleIds: MutableSet<Long> =
        java.util.Collections.synchronizedSet(mutableSetOf())

    fun refreshDueReminders() {
        _dueCutoffMillis.value = System.currentTimeMillis()
    }

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private val dueRemindersFlow = _dueCutoffMillis.flatMapLatest { cutoff ->
        recurringRepo.observeDueReminders(cutoff)
    }

    val uiState: StateFlow<ScheduledRulesUiState> = combine(
        recurringRepo.observeAllRecurring(),
        dueRemindersFlow,
        accountRepo.observeAllActiveAccounts(),
        _isLoading
    ) { rules, dueReminders, accounts, loading ->
        val nameMap = accounts.associate { it.id to it.name }
        ScheduledRulesUiState(
            rules = rules,
            dueReminders = dueReminders,
            accountNameMap = nameMap,
            isLoading = loading
        )
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = ScheduledRulesUiState(isLoading = true)
    )

    fun confirmDueReminder(rule: RecurringTransactionEntity) {
        val engine = startupCatchUpEngine ?: return
        if (!inFlightRuleIds.add(rule.id)) return
        viewModelScope.launch {
            try {
                engine.confirmAndPostRule(rule)
            } finally {
                inFlightRuleIds.remove(rule.id)
            }
        }
    }

    fun skipDueReminder(rule: RecurringTransactionEntity) {
        val engine = startupCatchUpEngine ?: return
        if (!inFlightRuleIds.add(rule.id)) return
        viewModelScope.launch {
            try {
                engine.skipRuleCycle(rule)
            } finally {
                inFlightRuleIds.remove(rule.id)
            }
        }
    }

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

    companion object {
        fun Factory(
            recurringRepo: RecurringTransactionRepository,
            accountRepo: AccountRepository,
            startupCatchUpEngine: StartupCatchUpEngine? = null
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                ScheduledRulesViewModel(recurringRepo, accountRepo, startupCatchUpEngine)
            }
        }
    }
}
