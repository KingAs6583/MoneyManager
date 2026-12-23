package com.fidluc.moneymanager.feature.ledger

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.fidluc.moneymanager.core.utils.toStandardizedName
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.EnvelopeEntity
import com.fidluc.moneymanager.data.database.entity.RecurringTransactionEntity
import com.fidluc.moneymanager.data.database.entity.isInternalSecurityAccount
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.RecurrenceFrequency
import com.fidluc.moneymanager.data.repository.AccountRepository
import com.fidluc.moneymanager.data.repository.EnvelopeRepository
import com.fidluc.moneymanager.data.repository.RecurringTransactionRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@Immutable
data class CreateRecurringUiState(
    val assetAccounts: List<AccountEntity> = emptyList(),
    val expenseAccounts: List<AccountEntity> = emptyList(),
    val incomeAccounts: List<AccountEntity> = emptyList(),
    val categoryAccounts: List<AccountEntity> = emptyList(),
    val envelopes: List<EnvelopeEntity> = emptyList(),
    val existingRule: RecurringTransactionEntity? = null,
    val isSaving: Boolean = false,
    val isSaved: Boolean = false
)

class CreateRecurringTransactionViewModel(
    private val recurringRepo: RecurringTransactionRepository,
    private val accountRepo: AccountRepository,
    private val envelopeRepo: EnvelopeRepository,
    val initialRuleId: Long? = null
) : ViewModel() {

    private val _uiState = MutableStateFlow(CreateRecurringUiState())
    val uiState: StateFlow<CreateRecurringUiState> = _uiState.asStateFlow()

    private val _errorChannel = Channel<String>(Channel.BUFFERED)
    val errorMessage: Flow<String> = _errorChannel.receiveAsFlow()

    init {
        loadData()
        if (initialRuleId != null && initialRuleId > 0L) {
            viewModelScope.launch {
                val existing = recurringRepo.getRecurringById(initialRuleId)
                if (existing != null) {
                    _uiState.update { it.copy(existingRule = existing) }
                }
            }
        }
    }

    private fun loadData() {
        viewModelScope.launch(Dispatchers.Default) {
            combine(
                accountRepo.observeAllActiveAccounts(),
                envelopeRepo.observeActiveEnvelopes()
            ) { accounts, envelopes ->
                val assetAccounts =
                    accounts.filter { it.type == AccountType.ASSET && !it.isInternalSecurityAccount() }
                val expenseAccounts = accounts.filter { it.type == AccountType.EXPENSE }
                val incomeAccounts = accounts.filter { it.type == AccountType.INCOME }
                val categoryAccounts = accounts.filter {
                    it.type == AccountType.EXPENSE || it.type == AccountType.INCOME
                }
                _uiState.update {
                    it.copy(
                        assetAccounts = assetAccounts,
                        expenseAccounts = expenseAccounts,
                        incomeAccounts = incomeAccounts,
                        categoryAccounts = categoryAccounts,
                        envelopes = envelopes
                    )
                }
            }.collect {}
        }
    }

    fun saveRecurringRule(
        title: String,
        amount: Double,
        fromAccountId: Long,
        toAccountId: Long,
        envelopeId: Long?,
        frequency: RecurrenceFrequency,
        autoPost: Boolean,
        nextDueDate: Long = System.currentTimeMillis()
    ) {
        if (title.isBlank()) {
            _errorChannel.trySend("Title cannot be blank")
            return
        }
        if (amount <= 0.0) {
            _errorChannel.trySend("Amount must be greater than zero")
            return
        }
        if (fromAccountId <= 0L || toAccountId <= 0L) {
            _errorChannel.trySend("Please select both source and destination accounts")
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true) }
            try {
                val existing = _uiState.value.existingRule
                if (existing != null) {
                    recurringRepo.updateRecurring(
                        existing.copy(
                            title = title.toStandardizedName(),
                            amount = amount,
                            fromAccountId = fromAccountId,
                            toAccountId = toAccountId,
                            envelopeId = envelopeId,
                            frequency = frequency,
                            autoPost = autoPost,
                            nextDueDate = nextDueDate
                        )
                    )
                } else {
                    recurringRepo.createRecurring(
                        RecurringTransactionEntity(
                            title = title.toStandardizedName(),
                            amount = amount,
                            fromAccountId = fromAccountId,
                            toAccountId = toAccountId,
                            envelopeId = envelopeId,
                            frequency = frequency,
                            autoPost = autoPost,
                            nextDueDate = nextDueDate,
                            isActive = true
                        )
                    )
                }
                _uiState.update { it.copy(isSaving = false, isSaved = true) }
            } catch (e: Exception) {
                _uiState.update { it.copy(isSaving = false) }
                _errorChannel.trySend(e.message ?: "Failed to save recurring rule")
            }
        }
    }

    companion object {
        fun Factory(
            recurringRepo: RecurringTransactionRepository,
            accountRepo: AccountRepository,
            envelopeRepo: EnvelopeRepository,
            initialRuleId: Long? = null
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                CreateRecurringTransactionViewModel(
                    recurringRepo = recurringRepo,
                    accountRepo = accountRepo,
                    envelopeRepo = envelopeRepo,
                    initialRuleId = initialRuleId
                )
            }
        }
    }
}

