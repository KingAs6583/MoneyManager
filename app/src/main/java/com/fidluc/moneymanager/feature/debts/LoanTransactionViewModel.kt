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
import com.fidluc.moneymanager.data.database.entity.DebtLoanEntity
import com.fidluc.moneymanager.data.database.entity.LedgerEntryEntity
import com.fidluc.moneymanager.data.database.entity.LedgerPostingTags
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.DebtType
import com.fidluc.moneymanager.data.database.model.EntryType
import com.fidluc.moneymanager.data.database.model.JournalWithLegs
import com.fidluc.moneymanager.data.repository.AccountRepository
import com.fidluc.moneymanager.data.repository.DebtLoanRepository
import com.fidluc.moneymanager.data.repository.isFormalLoanTopUpJournal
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
data class LoanTransactionFormUiState(
    val activeLoans: ImmutableList<DebtLoanEntity> = persistentListOf(),
    val loanRemainingBalances: ImmutableMap<Long, Double> = persistentMapOf(),
    val bankAccounts: ImmutableList<AccountEntity> = persistentListOf(),
    val bankAccountBalances: ImmutableMap<Long, Double> = persistentMapOf(),
    val expenseCategories: ImmutableList<AccountEntity> = persistentListOf(),
    val isEditDataReady: Boolean = true,
    val isSaving: Boolean = false
)

@Immutable
data class LoanTransactionEditPrefill(
    val principal: Double? = null,
    val interest: Double? = null,
    val foreclosureCharges: Double? = null,
    val bankAccountId: Long? = null,
    val interestExpenseAccountId: Long? = null,
    val foreclosureExpenseAccountId: Long? = null,
    val notes: String? = null,
    val timestamp: Long? = null,
    val tab: Int = 0,
    val isEditingTopUp: Boolean = false
)

/**
 * ViewModel for [LoanTransactionScreen], replacing direct Room Flow collections in the NavHost.
 * Exposes 2 focused StateFlows ([formState] and [editPrefill]) with [SharingStarted.WhileSubscribed].
 */
class LoanTransactionViewModel(
    private val initialLoanId: Long?,
    private val editJournalId: Long?,
    private val initialTab: Int,
    private val debtLoanRepository: DebtLoanRepository,
    accountRepository: AccountRepository
) : ViewModel() {

    private val validEditJournalId: Long? = editJournalId?.takeIf { it > 0L }
    private val isEditMode: Boolean = validEditJournalId != null
    private val saveGuard = SingleFlightGuard()
    private val _isSaving = MutableStateFlow(false)
    private val _userMessage = Channel<String>(Channel.BUFFERED)
    val userMessage: Flow<String> = _userMessage.receiveAsFlow()

    private val _loadedJournal = MutableStateFlow<JournalWithLegs?>(null)
    private val _editLoanEntity = MutableStateFlow<DebtLoanEntity?>(null)
    private val _editLoadFinished = MutableStateFlow(!isEditMode)

    init {
        val journalId = validEditJournalId
        if (journalId != null) {
            viewModelScope.launch {
                try {
                    val journal = debtLoanRepository.getJournalWithLegsById(journalId)
                    _loadedJournal.value = journal
                    if (initialLoanId != null && initialLoanId > 0L) {
                        _editLoanEntity.value = debtLoanRepository.getDebtLoanById(initialLoanId)
                    }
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

    private val loanOptionsFlow = combine(
        debtLoanRepository.observeDebtsByType(DebtType.FORMAL_LOAN),
        _editLoanEntity
    ) { activeLoans, extra ->
        if (extra != null && activeLoans.none { it.id == extra.id }) {
            activeLoans + extra
        } else {
            activeLoans
        }
    }.distinctUntilChanged()

    private val loanBalancesFlow = debtLoanRepository.observeDebtLoanSummaries()
        .distinctUntilChanged()

    private val assetAccountsFlow = accountRepository.observeAccountsByType(AccountType.ASSET)
        .distinctUntilChanged()

    private val accountBalancesFlow = accountRepository.observeAccountBalances()
        .distinctUntilChanged()

    private val allAccountsFlow = accountRepository.observeAllAccountsIncludingArchived()
        .distinctUntilChanged()

    private data class FormDataSnapshot(
        val loans: List<DebtLoanEntity>,
        val loanBalances: ImmutableMap<Long, Double>,
        val bankAccounts: ImmutableList<AccountEntity>,
        val bankBalances: ImmutableMap<Long, Double>,
        val expenseCategories: ImmutableList<AccountEntity>
    )

    private val baseFormDataFlow = combine(
        loanOptionsFlow,
        loanBalancesFlow,
        assetAccountsFlow,
        accountBalancesFlow,
        allAccountsFlow
    ) { loans, summaries, rawAssets, balances, allAccounts ->
        val banks = rawAssets
            .filter { it.subType == AccountSubType.BANK || it.subType == AccountSubType.CASH }
            .toImmutableList()
        val expenses = allAccounts
            .filter { it.isActive && it.type == AccountType.EXPENSE }
            .toImmutableList()
        FormDataSnapshot(
            loans = loans,
            loanBalances = summaries.associate { it.id to it.currentBalance }.toImmutableMap(),
            bankAccounts = banks,
            bankBalances = balances.associate { it.accountId to it.currentBalance }
                .toImmutableMap(),
            expenseCategories = expenses
        )
    }.distinctUntilChanged()

    val formState: StateFlow<LoanTransactionFormUiState> = combine(
        baseFormDataFlow,
        _loadedJournal,
        _editLoadFinished,
        _isSaving
    ) { base, journal, loadFinished, isSaving ->
        val ready = !isEditMode || (loadFinished && journal != null)
        LoanTransactionFormUiState(
            activeLoans = base.loans.toImmutableList(),
            loanRemainingBalances = base.loanBalances,
            bankAccounts = base.bankAccounts,
            bankAccountBalances = base.bankBalances,
            expenseCategories = base.expenseCategories,
            isEditDataReady = ready,
            isSaving = isSaving
        )
    }
        .distinctUntilChanged()
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = LoanTransactionFormUiState(isEditDataReady = !isEditMode)
        )

    val editPrefill: StateFlow<LoanTransactionEditPrefill?> = combine(
        _loadedJournal,
        _editLoanEntity,
        loanOptionsFlow,
        allAccountsFlow
    ) { jwl, explicitLoan, loanOptions, allAccounts ->
        if (!isEditMode || jwl == null) return@combine null
        val selectedLoan = explicitLoan ?: loanOptions.firstOrNull { it.id == initialLoanId }
        val loanAccId = selectedLoan?.accountId
        val isEditingTopUp = initialTab == 2 || (loanAccId != null &&
                isFormalLoanTopUpJournal(jwl, loanAccId))

        val expenseIds = allAccounts
            .filter { it.type == AccountType.EXPENSE }
            .mapTo(mutableSetOf()) { it.id }

        val targetLoanEntryType = if (isEditingTopUp) EntryType.CREDIT else EntryType.DEBIT
        val principal = if (loanAccId != null) {
            jwl.legs.filter { it.accountId == loanAccId && it.entryType == targetLoanEntryType }
                .sumOf { it.amount }
        } else {
            null
        }

        val interestLegs = if (!isEditingTopUp && selectedLoan != null) {
            jwl.legs.filter { isInterestLeg(it, expenseIds) }
        } else {
            emptyList()
        }
        val interestLeg = interestLegs.firstOrNull()
        val interest = when {
            isEditingTopUp -> 0.0
            selectedLoan != null -> interestLegs.sumOf { it.amount }
            else -> null
        }

        val foreclosureLegs = if (!isEditingTopUp && selectedLoan != null) {
            jwl.legs.filter { isForeclosureLeg(it, expenseIds) }
        } else {
            emptyList()
        }
        val foreclosureLeg = foreclosureLegs.firstOrNull()
        val foreclosure = when {
            isEditingTopUp -> 0.0
            selectedLoan != null -> foreclosureLegs.sumOf { it.amount }
            else -> null
        }

        val bankLegType = if (isEditingTopUp) EntryType.DEBIT else EntryType.CREDIT
        val bankLeg = jwl.legs.firstOrNull { it.entryType == bankLegType }

        val tab = when {
            isEditingTopUp -> 2
            (foreclosure ?: 0.0) > 0.0 -> 1
            else -> 0
        }

        LoanTransactionEditPrefill(
            principal = principal,
            interest = interest,
            foreclosureCharges = foreclosure,
            bankAccountId = bankLeg?.accountId,
            interestExpenseAccountId = interestLeg?.accountId,
            foreclosureExpenseAccountId = foreclosureLeg?.accountId,
            notes = bankLeg?.notes,
            timestamp = jwl.journal.timestamp,
            tab = tab,
            isEditingTopUp = isEditingTopUp
        )
    }
        .distinctUntilChanged()
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = null
        )

    fun saveEmiOrPrepay(
        debtId: Long,
        loanAccountId: Long,
        principal: Double,
        interest: Double,
        foreclosureCharges: Double,
        bankAccountId: Long,
        interestExpenseAccountId: Long?,
        foreclosureExpenseAccountId: Long? = editPrefill.value?.foreclosureExpenseAccountId,
        notes: String,
        timestamp: Long,
        onSuccess: () -> Unit
    ) {
        val journalId = validEditJournalId
        launchGuardedMutation(
            guard = saveGuard,
            userMessage = _userMessage,
            errorMessage = "Failed to save loan transaction",
            onStart = { _isSaving.value = true },
            onFinish = { _isSaving.value = false },
            onSuccess = onSuccess
        ) {
            if (journalId != null) {
                debtLoanRepository.updateLoanEmiRepayment(
                    journalId = journalId,
                    debtId = debtId,
                    loanAccountId = loanAccountId,
                    principalAmount = principal,
                    interestAmount = interest,
                    interestExpenseAccountId = interestExpenseAccountId,
                    bankAccountId = bankAccountId,
                    notes = notes,
                    timestamp = timestamp,
                    foreclosureCharges = foreclosureCharges,
                    foreclosureExpenseAccountId = foreclosureExpenseAccountId
                )
            } else {
                debtLoanRepository.recordLoanEmiRepayment(
                    debtId = debtId,
                    loanAccountId = loanAccountId,
                    principalAmount = principal,
                    interestAmount = interest,
                    interestExpenseAccountId = interestExpenseAccountId,
                    bankAccountId = bankAccountId,
                    notes = notes,
                    timestamp = timestamp,
                    foreclosureCharges = foreclosureCharges,
                    foreclosureExpenseAccountId = foreclosureExpenseAccountId
                )
            }
            null
        }
    }

    fun saveTopUp(
        debtId: Long,
        amount: Double,
        bankAccountId: Long,
        notes: String,
        timestamp: Long,
        onSuccess: () -> Unit
    ) {
        val journalId = validEditJournalId
        launchGuardedMutation(
            guard = saveGuard,
            userMessage = _userMessage,
            errorMessage = "Failed to save loan top-up",
            onStart = { _isSaving.value = true },
            onFinish = { _isSaving.value = false },
            onSuccess = onSuccess
        ) {
            if (journalId != null) {
                debtLoanRepository.updateLoanTopUp(
                    journalId = journalId,
                    debtId = debtId,
                    amount = amount,
                    bankAccountId = bankAccountId,
                    notes = notes,
                    timestamp = timestamp
                )
            } else {
                debtLoanRepository.recordLoanTopUp(
                    debtId = debtId,
                    amount = amount,
                    bankAccountId = bankAccountId,
                    notes = notes,
                    timestamp = timestamp
                )
            }
            null
        }
    }

    private fun isInterestLeg(leg: LedgerEntryEntity, expenseIds: Set<Long>): Boolean {
        val tag = leg.postingTag
        if (tag == LedgerPostingTags.LOAN_INTEREST) return true
        return tag == null &&
                leg.entryType == EntryType.DEBIT &&
                leg.accountId in expenseIds &&
                !leg.notes.contains("Foreclosure", ignoreCase = true)
    }

    private fun isForeclosureLeg(leg: LedgerEntryEntity, expenseIds: Set<Long>): Boolean {
        val tag = leg.postingTag
        if (tag == LedgerPostingTags.LOAN_FORECLOSURE_CHARGE) return true
        return tag == null &&
                leg.entryType == EntryType.DEBIT &&
                leg.accountId in expenseIds &&
                leg.notes.contains("Foreclosure", ignoreCase = true)
    }

    companion object {
        fun Factory(
            initialLoanId: Long?,
            editJournalId: Long?,
            initialTab: Int,
            debtLoanRepository: DebtLoanRepository,
            accountRepository: AccountRepository
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                LoanTransactionViewModel(
                    initialLoanId = initialLoanId,
                    editJournalId = editJournalId,
                    initialTab = initialTab,
                    debtLoanRepository = debtLoanRepository,
                    accountRepository = accountRepository
                )
            }
        }
    }
}
