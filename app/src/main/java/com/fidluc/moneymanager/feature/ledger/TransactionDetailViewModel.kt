package com.fidluc.moneymanager.feature.ledger

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.fidluc.moneymanager.data.repository.AccountRepository
import com.fidluc.moneymanager.data.repository.TransactionRepository
import com.fidluc.moneymanager.database.entity.AccountEntity
import com.fidluc.moneymanager.database.model.JournalWithLegs
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

data class TransactionDetailUiState(
    val transaction: JournalWithLegs? = null,
    val accountMap: Map<Long, AccountEntity> = emptyMap(),
    val isLoading: Boolean = true,
    val userMessage: String? = null
)

class TransactionDetailViewModel(
    private val journalId: Long,
    private val transactionRepository: TransactionRepository,
    private val accountRepository: AccountRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(TransactionDetailUiState())
    val uiState: StateFlow<TransactionDetailUiState> = _uiState

    private val _actionSuccessEvent = MutableSharedFlow<Unit>()
    val actionSuccessEvent: SharedFlow<Unit> = _actionSuccessEvent.asSharedFlow()

    init {
        loadTransactionDetails()
    }

    private fun loadTransactionDetails() {
        viewModelScope.launch {
            combine(
                transactionRepository.observeTransactionById(journalId),
                accountRepository.observeAllActiveAccounts()
            ) { tx, accounts ->
                _uiState.value = _uiState.value.copy(
                    transaction = tx,
                    accountMap = accounts.associateBy { it.id },
                    isLoading = false
                )
            }.collect()
        }
    }

    fun voidTransaction(reason: String = "Voided by user") {
        viewModelScope.launch {
            runCatching {
                transactionRepository.voidTransaction(journalId, reason)
            }.onSuccess {
                _uiState.value = _uiState.value.copy(userMessage = "Transaction successfully voided")
                _actionSuccessEvent.emit(Unit)
            }.onFailure { err ->
                _uiState.value = _uiState.value.copy(userMessage = err.message ?: "Failed to void transaction")
            }
        }
    }

    fun deleteTransaction() {
        viewModelScope.launch {
            runCatching {
                transactionRepository.deleteTransaction(journalId)
            }.onSuccess {
                _uiState.value = _uiState.value.copy(userMessage = "Transaction deleted")
                _actionSuccessEvent.emit(Unit)
            }.onFailure { err ->
                _uiState.value = _uiState.value.copy(userMessage = err.message ?: "Failed to delete transaction")
            }
        }
    }

    fun clearUserMessage() {
        _uiState.value = _uiState.value.copy(userMessage = null)
    }

    class Factory(
        private val journalId: Long,
        private val transactionRepository: TransactionRepository,
        private val accountRepository: AccountRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return TransactionDetailViewModel(journalId, transactionRepository, accountRepository) as T
        }
    }
}
