package com.fidluc.moneymanager.feature.ledger

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.EnvelopeEntity
import com.fidluc.moneymanager.data.database.entity.EnvelopeTransactionEntity
import com.fidluc.moneymanager.data.database.model.JournalWithLegs
import com.fidluc.moneymanager.data.repository.AccountRepository
import com.fidluc.moneymanager.data.repository.EnvelopeRepository
import com.fidluc.moneymanager.data.repository.TransactionRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@Immutable
data class TransactionDetailUiState(
    val transaction: JournalWithLegs? = null,
    val accountMap: Map<Long, AccountEntity> = emptyMap(),
    val envelopeTransactions: List<EnvelopeTransactionEntity> = emptyList(),
    val envelopeMap: Map<Long, EnvelopeEntity> = emptyMap(),
    val isLoading: Boolean = true
)

class TransactionDetailViewModel(
    private val journalId: Long,
    private val transactionRepository: TransactionRepository,
    accountRepository: AccountRepository,
    envelopeRepository: EnvelopeRepository
) : ViewModel() {

    private val _userMessage = Channel<String>(Channel.BUFFERED)
    val userMessage: Flow<String> = _userMessage.receiveAsFlow()

    val uiState: StateFlow<TransactionDetailUiState> = combine(
        transactionRepository.observeTransactionById(journalId),
        accountRepository.observeAllActiveAccounts(),
        envelopeRepository.observeEnvelopeTransactionsForJournal(journalId),
        envelopeRepository.observeActiveEnvelopes()
    ) { tx, accounts, envTxs, envelopes ->
        TransactionDetailUiState(
            transaction = tx,
            accountMap = accounts.associateBy { it.id },
            envelopeTransactions = envTxs,
            envelopeMap = envelopes.associateBy { it.id },
            isLoading = false
        )
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = TransactionDetailUiState()
    )

    private val _actionSuccessEvent = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val actionSuccessEvent: SharedFlow<Unit> = _actionSuccessEvent.asSharedFlow()

    fun voidTransaction(reason: String = "Voided by user") {
        viewModelScope.launch {
            runCatching {
                transactionRepository.voidTransaction(journalId, reason)
            }.onSuccess {
                _userMessage.trySend("Transaction successfully voided")
                _actionSuccessEvent.emit(Unit)
            }.onFailure { err ->
                _userMessage.trySend(err.message ?: "Failed to void transaction")
            }
        }
    }

    fun deleteTransaction() {
        viewModelScope.launch {
            runCatching {
                transactionRepository.deleteTransaction(journalId)
            }.onSuccess {
                _userMessage.trySend("Transaction deleted")
                _actionSuccessEvent.emit(Unit)
            }.onFailure { err ->
                _userMessage.trySend(err.message ?: "Failed to delete transaction")
            }
        }
    }

    companion object {
        fun Factory(
            journalId: Long,
            transactionRepository: TransactionRepository,
            accountRepository: AccountRepository,
            envelopeRepository: EnvelopeRepository
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                TransactionDetailViewModel(
                    journalId,
                    transactionRepository,
                    accountRepository,
                    envelopeRepository
                )
            }
        }
    }
}
