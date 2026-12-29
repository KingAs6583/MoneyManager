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
import com.fidluc.moneymanager.data.database.entity.ImportBatchEntity
import com.fidluc.moneymanager.data.database.entity.isInternalSecurityAccount
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.EntryType
import com.fidluc.moneymanager.data.database.model.JournalWithLegs
import com.fidluc.moneymanager.data.repository.AccountRepository
import com.fidluc.moneymanager.data.repository.EnvelopeRepository
import com.fidluc.moneymanager.data.repository.StatementSandboxRepository
import com.fidluc.moneymanager.data.repository.TransactionRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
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
    val importBatch: ImportBatchEntity? = null,
    val expenseCategories: List<AccountEntity> = emptyList(),
    val incomeCategories: List<AccountEntity> = emptyList(),
    val transferAccounts: List<AccountEntity> = emptyList(),
    val isLoading: Boolean = true
)

@OptIn(ExperimentalCoroutinesApi::class)
class TransactionDetailViewModel(
    private val journalId: Long,
    private val transactionRepository: TransactionRepository,
    accountRepository: AccountRepository,
    envelopeRepository: EnvelopeRepository,
    private val sandboxRepository: StatementSandboxRepository? = null
) : ViewModel() {

    private val _userMessage = Channel<String>(Channel.BUFFERED)
    val userMessage: Flow<String> = _userMessage.receiveAsFlow()

    private val transactionFlow = transactionRepository.observeTransactionById(journalId)

    private val importBatchFlow: Flow<ImportBatchEntity?> = transactionFlow.flatMapLatest { tx ->
        val batchId = tx?.journal?.importBatchId
        if (batchId != null && sandboxRepository != null) {
            sandboxRepository.observeImportBatchById(batchId)
        } else {
            flowOf(null)
        }
    }

    private val envelopesFlow = combine(
        envelopeRepository.observeActiveEnvelopes(),
        envelopeRepository.observeArchivedEnvelopes()
    ) { active, archived -> active + archived }

    @Suppress("UNCHECKED_CAST")
    val uiState: StateFlow<TransactionDetailUiState> = combine(
        transactionFlow,
        importBatchFlow,
        accountRepository.observeAllAccountsIncludingArchived(),
        envelopeRepository.observeEnvelopeTransactionsForJournal(journalId),
        envelopesFlow,
        transactionRepository.observeLinkedChildTransactions(journalId)
    ) { args: Array<Any?> ->
        val tx = args[0] as JournalWithLegs?
        val batch = args[1] as ImportBatchEntity?
        val accounts = args[2] as List<AccountEntity>
        val envTxs = args[3] as List<EnvelopeTransactionEntity>
        val envelopes = args[4] as List<EnvelopeEntity>
        val childTxs = args[5] as List<JournalWithLegs>
        val accountMap = accounts.associateBy { it.id }
        val activeAccounts = accounts.filter { it.isActive && !it.isInternalSecurityAccount() }
        val expenseCategories = activeAccounts.filter { it.type == AccountType.EXPENSE }
        val incomeCategories = activeAccounts.filter { it.type == AccountType.INCOME }
        val transferAccounts = activeAccounts.filter {
            it.type == AccountType.ASSET || it.type == AccountType.LIABILITY
        }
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
            importBatch = batch,
            expenseCategories = expenseCategories,
            incomeCategories = incomeCategories,
            transferAccounts = transferAccounts,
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

    fun updateImportedTransactionAndRule(
        newTitle: String,
        newCategoryId: Long,
        isExpense: Boolean,
        saveRule: Boolean,
        rulePattern: String
    ): Boolean {
        val repo = sandboxRepository ?: return false
        if (!isMutationInFlight.compareAndSet(false, true)) {
            _userMessage.trySend("Another update is in progress. Please try again.")
            return false
        }
        viewModelScope.launch {
            try {
                runCatching {
                    repo.updateImportedTransactionAndRule(
                        journalId = journalId,
                        newTitle = newTitle,
                        newCategoryId = newCategoryId,
                        isExpense = isExpense,
                        saveRule = saveRule,
                        rulePattern = rulePattern
                    )
                }.onSuccess {
                    _userMessage.trySend(
                        if (saveRule && rulePattern.isNotBlank()) "Updated & saved rule \"$rulePattern\""
                        else "Transaction updated"
                    )
                }.onFailure { err ->
                    _userMessage.trySend(err.message ?: "Failed to update transaction")
                }
            } finally {
                isMutationInFlight.set(false)
            }
        }
        return true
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
            envelopeRepository: EnvelopeRepository,
            sandboxRepository: StatementSandboxRepository? = null
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                TransactionDetailViewModel(
                    journalId,
                    transactionRepository,
                    accountRepository,
                    envelopeRepository,
                    sandboxRepository
                )
            }
        }
    }
}
