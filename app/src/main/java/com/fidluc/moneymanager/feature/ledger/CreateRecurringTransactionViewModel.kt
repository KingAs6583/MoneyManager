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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@Immutable
data class CreateRecurringUiState(
    val assetAccounts: List<AccountEntity> = emptyList(),
    val categoryAccounts: List<AccountEntity> = emptyList(),
    val envelopes: List<EnvelopeEntity> = emptyList(),
    val isSaving: Boolean = false,
    val isSaved: Boolean = false,
    val errorMessage: String? = null
)

class CreateRecurringTransactionViewModel(
    private val recurringRepo: RecurringTransactionRepository,
    private val accountRepo: AccountRepository,
    private val envelopeRepo: EnvelopeRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(CreateRecurringUiState())
    val uiState: StateFlow<CreateRecurringUiState> = _uiState.asStateFlow()

    init {
        loadData()
    }

    private fun loadData() {
        viewModelScope.launch(Dispatchers.Default) {
            combine(
                accountRepo.observeAllActiveAccounts(),
                envelopeRepo.observeActiveEnvelopes()
            ) { accounts, envelopes ->
                val assetAccounts =
                    accounts.filter { it.type == AccountType.ASSET && !it.isInternalSecurityAccount() }
                val categoryAccounts = accounts.filter {
                    it.type == AccountType.EXPENSE || it.type == AccountType.INCOME
                }
                _uiState.update {
                    it.copy(
                        assetAccounts = assetAccounts,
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
            _uiState.update { it.copy(errorMessage = "Title cannot be blank") }
            return
        }
        if (amount <= 0.0) {
            _uiState.update { it.copy(errorMessage = "Amount must be greater than zero") }
            return
        }
        if (fromAccountId <= 0L || toAccountId <= 0L) {
            _uiState.update { it.copy(errorMessage = "Please select both source and destination accounts") }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, errorMessage = null) }
            try {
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
                _uiState.update { it.copy(isSaving = false, isSaved = true) }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        errorMessage = e.message ?: "Failed to save recurring rule"
                    )
                }
            }
        }
    }

    fun clearError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    companion object {
        @Suppress("FunctionName")
        fun Factory(
            recurringRepo: RecurringTransactionRepository,
            accountRepo: AccountRepository,
            envelopeRepo: EnvelopeRepository
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                CreateRecurringTransactionViewModel(
                    recurringRepo = recurringRepo,
                    accountRepo = accountRepo,
                    envelopeRepo = envelopeRepo
                )
            }
        }
    }
}

