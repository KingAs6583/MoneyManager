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
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.EntryType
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
data class LinkedSplitItem(
    val journalId: Long,
    val description: String,
    val amount: Double,
    val isNavigable: Boolean = true
)

@Immutable
data class TransactionDetailUiState(
    val transaction: JournalWithLegs? = null,
    val accountMap: Map<Long, AccountEntity> = emptyMap(),
    val envelopeTransactions: List<EnvelopeTransactionEntity> = emptyList(),
    val envelopeMap: Map<Long, EnvelopeEntity> = emptyMap(),
    val linkedSplits: List<LinkedSplitItem> = emptyList(),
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
        accountRepository.observeAllAccountsIncludingArchived(),
        envelopeRepository.observeEnvelopeTransactionsForJournal(journalId),
        combine(
            envelopeRepository.observeActiveEnvelopes(),
            envelopeRepository.observeArchivedEnvelopes()
        ) { active, archived -> active + archived },
        transactionRepository.observeLinkedChildTransactions(journalId)
    ) { tx, accounts, envTxs, envelopes, childTxs ->
        val accountMap = accounts.associateBy { it.id }
        val linkedSplits = if (childTxs.isNotEmpty()) {
            childTxs.map { child ->
                val debitAmount = child.legs
                    .filter { it.entryType == EntryType.DEBIT }
                    .sumOf { it.amount }
                LinkedSplitItem(
                    journalId = child.journal.id,
                    description = child.journal.description.ifBlank { "Split Receivable" },
                    amount = debitAmount,
                    isNavigable = true
                )
            }
        } else if (tx != null && (
                    tx.journal.referenceNo == TransactionRepository.SPLIT_EXPENSE_REF ||
                            tx.journal.splitGrossTaxAmount != null ||
                            tx.journal.splitGrossFrictionAmount != null
                    )
        ) {
            tx.legs.mapNotNull { leg ->
                if (leg.entryType != EntryType.DEBIT) return@mapNotNull null
                val acc = accountMap[leg.accountId] ?: return@mapNotNull null
                if (acc.subType != AccountSubType.RECEIVABLE && acc.subType != AccountSubType.PAYABLE) {
                    return@mapNotNull null
                }
                val cleanName = acc.name
                    .stripCounterpartyPrefix()
                    .ifBlank { "Split Receivable" }
                LinkedSplitItem(
                    journalId = tx.journal.id,
                    description = cleanName,
                    amount = leg.amount,
                    isNavigable = false
                )
            }
        } else {
            emptyList()
        }
        TransactionDetailUiState(
            transaction = tx,
            accountMap = accountMap,
            envelopeTransactions = envTxs,
            envelopeMap = envelopes.associateBy { it.id },
            linkedSplits = linkedSplits,
            isLoading = false
        )
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = TransactionDetailUiState()
    )

    private val _actionSuccessEvent = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val actionSuccessEvent: SharedFlow<Unit> = _actionSuccessEvent.asSharedFlow()

    private val isMutationInFlight = java.util.concurrent.atomic.AtomicBoolean(false)

    fun voidTransaction(reason: String = "Voided by user") {
        if (!isMutationInFlight.compareAndSet(false, true)) return
        viewModelScope.launch {
            try {
                runCatching {
                    transactionRepository.voidTransaction(journalId, reason)
                }.onSuccess {
                    _userMessage.trySend("Transaction successfully voided")
                    _actionSuccessEvent.emit(Unit)
                }.onFailure { err ->
                    _userMessage.trySend(err.message ?: "Failed to void transaction")
                }
            } finally {
                isMutationInFlight.set(false)
            }
        }
    }

    fun deleteTransaction() {
        if (!isMutationInFlight.compareAndSet(false, true)) return
        viewModelScope.launch {
            try {
                runCatching {
                    transactionRepository.deleteTransaction(journalId)
                }.onSuccess {
                    _userMessage.trySend("Transaction deleted")
                    _actionSuccessEvent.emit(Unit)
                }.onFailure { err ->
                    _userMessage.trySend(err.message ?: "Failed to delete transaction")
                }
            } finally {
                isMutationInFlight.set(false)
            }
        }
    }

    companion object {
        private val COUNTERPARTY_PREFIXES = listOf("Lent: ", "Receivable: ", "Owe: ", "Payable: ")

        private fun String.stripCounterpartyPrefix(): String {
            val trimmed = trim()
            for (prefix in COUNTERPARTY_PREFIXES) {
                if (trimmed.startsWith(prefix, ignoreCase = true)) {
                    return trimmed.substring(prefix.length).trim()
                }
            }
            return trimmed
        }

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
