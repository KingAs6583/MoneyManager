package com.fidluc.moneymanager.feature.debts

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.fidluc.moneymanager.core.utils.SingleFlightGuard
import com.fidluc.moneymanager.core.utils.launchGuardedMutation
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.DebtLoanSummaryTuple
import com.fidluc.moneymanager.data.database.model.JournalWithLegs
import com.fidluc.moneymanager.data.repository.AccountRepository
import com.fidluc.moneymanager.data.repository.DebtLoanRepository
import com.fidluc.moneymanager.data.repository.DebtLoanRepository.PersonalIouAction
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.ImmutableMap
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentMapOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.collections.immutable.toImmutableMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@Immutable
data class PersonalDebtTransactionFormUiState(
    val personalSummaries: ImmutableList<DebtLoanSummaryTuple> = persistentListOf(),
    val bankAccounts: ImmutableList<AccountEntity> = persistentListOf(),
    val bankAccountBalances: ImmutableMap<Long, Double> = persistentMapOf(),
    val editingJournal: JournalWithLegs? = null,
    val isEditDataReady: Boolean = true,
    val isSaving: Boolean = false
)

/**
 * ViewModel for [PersonalDebtTransactionScreen], ensuring saves survive brief navigation/recomposition
 * and cancellation exceptions are rethrown cleanly.
 */
class PersonalDebtTransactionViewModel(
    private val editingJournalId: Long?,
    private val debtLoanRepository: DebtLoanRepository,
    accountRepository: AccountRepository
) : ViewModel() {

    private val validEditJournalId: Long? = editingJournalId?.takeIf { it > 0L }
    private val isEditMode: Boolean = validEditJournalId != null
    private val saveGuard = SingleFlightGuard()
    private val _isSaving = MutableStateFlow(false)
    private val _userMessage = Channel<String>(Channel.BUFFERED)
    val userMessage: Flow<String> = _userMessage.receiveAsFlow()

    private val _editingJournal = MutableStateFlow<JournalWithLegs?>(null)
    private val _editLoadFinished = MutableStateFlow(!isEditMode)

    init {
        val journalId = validEditJournalId
        if (journalId != null) {
            viewModelScope.launch {
                try {
                    val journal = debtLoanRepository.getJournalWithLegsById(journalId)
                    _editingJournal.value = journal
                    if (journal == null) {
                        _userMessage.trySend("Could not load transaction for editing.")
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    _userMessage.trySend(e.message ?: "Failed to load transaction details.")
                } finally {
                    _editLoadFinished.value = true
                }
            }
        }
    }

    private val personalSummariesFlow = debtLoanRepository.observeDebtLoanSummaries()
        .distinctUntilChanged()

    private val assetAccountsFlow = accountRepository.observeAccountsByType(AccountType.ASSET)
        .distinctUntilChanged()

    private val accountBalancesFlow = accountRepository.observeAccountBalances()
        .distinctUntilChanged()

    private val editStateFlow = combine(
        _editingJournal,
        _editLoadFinished,
        _isSaving
    ) { journal, loadFinished, saving ->
        Triple(journal, loadFinished, saving)
    }

    val formState: StateFlow<PersonalDebtTransactionFormUiState> = combine(
        personalSummariesFlow,
        assetAccountsFlow,
        accountBalancesFlow,
        editStateFlow
    ) { summaries, rawAssets, balances, (journal, loadFinished, saving) ->
        val banks = rawAssets
            .filter { it.subType == AccountSubType.BANK || it.subType == AccountSubType.CASH }
            .toImmutableList()
        val bankBalances = balances.associate { it.accountId to it.currentBalance }.toImmutableMap()
        PersonalDebtTransactionFormUiState(
            personalSummaries = summaries.toImmutableList(),
            bankAccounts = banks,
            bankAccountBalances = bankBalances,
            editingJournal = journal,
            isEditDataReady = !isEditMode || (loadFinished && journal != null),
            isSaving = saving
        )
    }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = PersonalDebtTransactionFormUiState(isEditDataReady = !isEditMode)
        )

    fun savePersonalIou(
        counterpartyName: String,
        action: PersonalIouAction,
        amount: Double,
        bankAccountId: Long,
        notes: String,
        timestamp: Long,
        dueDate: Long?,
        onSuccess: (() -> Unit)? = null
    ) {
        launchGuardedMutation(
            guard = saveGuard,
            userMessage = _userMessage,
            errorMessage = "Failed to save transaction",
            onStart = { _isSaving.value = true },
            onFinish = { _isSaving.value = false },
            onSuccess = onSuccess
        ) {
            val journal = _editingJournal.value
            if (journal != null) {
                debtLoanRepository.updatePersonalIouTransaction(
                    journalId = journal.journal.id,
                    counterpartyName = counterpartyName,
                    action = action,
                    amount = amount,
                    bankAccountId = bankAccountId,
                    notes = notes,
                    timestamp = timestamp,
                    dueDate = dueDate
                )
            } else {
                debtLoanRepository.recordPersonalIouWithNetting(
                    counterpartyName = counterpartyName,
                    action = action,
                    amount = amount,
                    bankAccountId = bankAccountId,
                    notes = notes,
                    timestamp = timestamp,
                    dueDate = dueDate
                )
            }
            "Transaction saved"
        }
    }

    companion object {
        fun Factory(
            editingJournalId: Long?,
            debtLoanRepository: DebtLoanRepository,
            accountRepository: AccountRepository
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                PersonalDebtTransactionViewModel(
                    editingJournalId = editingJournalId,
                    debtLoanRepository = debtLoanRepository,
                    accountRepository = accountRepository
                )
            }
        }
    }
}
