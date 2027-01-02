package com.fidluc.moneymanager.feature.ledger

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.fidluc.moneymanager.core.utils.SingleFlightGuard
import com.fidluc.moneymanager.core.utils.launchGuardedMutation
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
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.ImmutableMap
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentMapOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.collections.immutable.toImmutableMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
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
data class TransactionEnvelopeUiState(
    val envelopeTransactions: ImmutableList<EnvelopeTransactionEntity> = persistentListOf(),
    val envelopeMap: ImmutableMap<Long, EnvelopeEntity> = persistentMapOf()
)

@Immutable
data class TransactionDetailUiState(
    val transaction: JournalWithLegs? = null,
    val accountMap: ImmutableMap<Long, AccountEntity> = persistentMapOf(),
    val linkedSplits: ImmutableList<LinkedSplitItem> = persistentListOf(),
    val importBatch: ImportBatchEntity? = null,
    val expenseCategories: ImmutableList<AccountEntity> = persistentListOf(),
    val incomeCategories: ImmutableList<AccountEntity> = persistentListOf(),
    val transferAccounts: ImmutableList<AccountEntity> = persistentListOf(),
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

    val envelopeState: StateFlow<TransactionEnvelopeUiState> = combine(
        envelopeRepository.observeActiveEnvelopes(),
        envelopeRepository.observeArchivedEnvelopes(),
        envelopeRepository.observeEnvelopeTransactionsForJournal(journalId)
    ) { active, archived, envTxs ->
        if (envTxs.isEmpty()) {
            TransactionEnvelopeUiState()
        } else {
            val map = LinkedHashMap<Long, EnvelopeEntity>(active.size + archived.size)
            for (env in active) map[env.id] = env
            for (env in archived) map[env.id] = env
            TransactionEnvelopeUiState(
                envelopeTransactions = envTxs.toImmutableList(),
                envelopeMap = map.toImmutableMap()
            )
        }
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = TransactionEnvelopeUiState()
    )

    val uiState: StateFlow<TransactionDetailUiState> = combine(
        transactionFlow,
        importBatchFlow,
        accountRepository.observeAllAccountsIncludingArchived(),
        transactionRepository.observeLinkedChildTransactions(journalId)
    ) { tx, batch, accounts, childTxs ->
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
            accountMap = accountMap.toImmutableMap(),
            linkedSplits = linkedSplits.toImmutableList(),
            importBatch = batch,
            expenseCategories = expenseCategories.toImmutableList(),
            incomeCategories = incomeCategories.toImmutableList(),
            transferAccounts = transferAccounts.toImmutableList(),
            isLoading = false
        )
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = TransactionDetailUiState()
    )

    private val _actionSuccessEvent = Channel<Unit>(Channel.BUFFERED)
    val actionSuccessEvent: Flow<Unit> = _actionSuccessEvent.receiveAsFlow()

    private val mutationGuard = SingleFlightGuard()

    fun voidTransaction(reason: String = "Voided by user") {
        launchGuardedMutation(
            guard = mutationGuard,
            userMessage = _userMessage,
            errorMessage = "Failed to void transaction",
            onSuccess = { _actionSuccessEvent.trySend(Unit) }
        ) {
            transactionRepository.voidTransaction(journalId, reason)
            "Transaction successfully voided"
        }
    }

    fun deleteTransaction() {
        launchGuardedMutation(
            guard = mutationGuard,
            userMessage = _userMessage,
            errorMessage = "Failed to delete transaction",
            onSuccess = { _actionSuccessEvent.trySend(Unit) }
        ) {
            transactionRepository.deleteTransaction(journalId)
            "Transaction deleted"
        }
    }

    fun updateImportedTransactionAndRule(
        newTitle: String,
        newCategoryId: Long,
        isExpense: Boolean,
        saveRule: Boolean,
        rulePattern: String,
        replacedAccountId: Long? = null
    ): Boolean {
        val repo = sandboxRepository ?: return false
        if (!mutationGuard.tryAcquire()) {
            _userMessage.trySend("Another update is in progress. Please try again.")
            return false
        }
        viewModelScope.launch {
            try {
                try {
                    repo.updateImportedTransactionAndRule(
                        journalId = journalId,
                        newTitle = newTitle,
                        newCategoryId = newCategoryId,
                        isExpense = isExpense,
                        saveRule = saveRule,
                        rulePattern = rulePattern,
                        replacedAccountId = replacedAccountId
                    )
                    _userMessage.trySend(
                        if (saveRule && rulePattern.isNotBlank()) "Updated & saved rule \"$rulePattern\""
                        else "Transaction updated"
                    )
                } catch (e: CancellationException) {
                    throw e
                } catch (err: Exception) {
                    _userMessage.trySend(err.message ?: "Failed to update transaction")
                }
            } finally {
                mutationGuard.release()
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
