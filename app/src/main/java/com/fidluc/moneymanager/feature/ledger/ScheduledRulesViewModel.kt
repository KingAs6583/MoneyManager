package com.fidluc.moneymanager.feature.ledger

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.fidluc.moneymanager.core.automation.StartupCatchUpEngine
import com.fidluc.moneymanager.core.utils.KeyedFlightGuard
import com.fidluc.moneymanager.data.database.entity.RecurringTransactionEntity
import com.fidluc.moneymanager.data.repository.AccountRepository
import com.fidluc.moneymanager.data.repository.RecurringTransactionRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.receiveAsFlow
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
    private val ruleFlightGuard = KeyedFlightGuard<Long>()
    private val _userMessage = Channel<String>(Channel.BUFFERED)
    val userMessage: Flow<String> = _userMessage.receiveAsFlow()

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
        accountRepo.observeAllAccountsIncludingArchived(),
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
        if (!ruleFlightGuard.tryAcquire(rule.id)) return
        viewModelScope.launch {
            try {
                engine.confirmAndPostRule(rule)
                _userMessage.trySend("Posted '${rule.title}'")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _userMessage.trySend(e.message ?: "Failed to post recurring rule")
            } finally {
                ruleFlightGuard.release(rule.id)
            }
        }
    }

    fun skipDueReminder(rule: RecurringTransactionEntity) {
        val engine = startupCatchUpEngine ?: return
        if (!ruleFlightGuard.tryAcquire(rule.id)) return
        viewModelScope.launch {
            try {
                engine.skipRuleCycle(rule)
                _userMessage.trySend("Skipped cycle for '${rule.title}'")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _userMessage.trySend(e.message ?: "Failed to skip recurring cycle")
            } finally {
                ruleFlightGuard.release(rule.id)
            }
        }
    }

    fun toggleActive(rule: RecurringTransactionEntity) {
        if (!ruleFlightGuard.tryAcquire(rule.id)) return
        viewModelScope.launch {
            try {
                recurringRepo.updateRecurring(rule.copy(isActive = !rule.isActive))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _userMessage.trySend(e.message ?: "Failed to update recurring rule")
            } finally {
                ruleFlightGuard.release(rule.id)
            }
        }
    }

    fun deleteRule(rule: RecurringTransactionEntity) {
        if (!ruleFlightGuard.tryAcquire(rule.id)) {
            _userMessage.trySend("Already processing '${rule.title}'. Please wait.")
            return
        }
        viewModelScope.launch {
            try {
                recurringRepo.deleteRecurring(rule)
                _userMessage.trySend("Deleted '${rule.title}'")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _userMessage.trySend(e.message ?: "Failed to delete recurring rule")
            } finally {
                ruleFlightGuard.release(rule.id)
            }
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
