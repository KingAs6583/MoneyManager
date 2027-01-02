package com.fidluc.moneymanager.feature.ledger

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.fidluc.moneymanager.core.datastore.AppSettingsDataStore
import com.fidluc.moneymanager.core.utils.FinancialMathUtils
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.isInternalSecurityAccount
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.EntryType
import com.fidluc.moneymanager.data.repository.AccountRepository
import com.fidluc.moneymanager.data.repository.MultiLegInput
import com.fidluc.moneymanager.data.repository.TransactionRepository
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.abs

@Immutable
data class JournalLegRowUi(
    val id: Long,
    val accountId: Long? = null,
    val entryType: EntryType = EntryType.DEBIT,
    val amountText: String = "",
    val notes: String = ""
) {
    val parsedAmount: Double?
        get() = FinancialMathUtils.parseDecimalInput(amountText)
            ?.takeIf { it > 0.0 }
}

private val AMOUNT_INPUT_REGEX = Regex("""^\d*\.?\d{0,2}$""")

@Immutable
data class MultiLegJournalUiState(
    val editJournalId: Long? = null,
    val lockedBankAccountId: Long? = null,
    val description: String = "",
    val timestamp: Long = System.currentTimeMillis(),
    val legs: ImmutableList<JournalLegRowUi> = persistentListOf(
        JournalLegRowUi(id = 1L, entryType = EntryType.DEBIT),
        JournalLegRowUi(id = 2L, entryType = EntryType.CREDIT)
    ),
    val accounts: ImmutableList<AccountEntity> = persistentListOf(),
    val isLoading: Boolean = false,
    val isSaving: Boolean = false,
    val isEditBlocked: Boolean = false,
    val editBlockedReason: String? = null,
    val isDirty: Boolean = false
) {
    val totalDebits: Double
        get() {
            var sum = 0.0
            for (leg in legs) {
                if (leg.entryType == EntryType.DEBIT) {
                    sum += FinancialMathUtils.roundFiat(leg.parsedAmount ?: 0.0)
                }
            }
            return FinancialMathUtils.roundFiat(sum)
        }

    val totalCredits: Double
        get() {
            var sum = 0.0
            for (leg in legs) {
                if (leg.entryType == EntryType.CREDIT) {
                    sum += FinancialMathUtils.roundFiat(leg.parsedAmount ?: 0.0)
                }
            }
            return FinancialMathUtils.roundFiat(sum)
        }

    val difference: Double
        get() = FinancialMathUtils.roundFiat(totalDebits - totalCredits)

    val isBalanced: Boolean
        get() = legs.size >= 2 && totalDebits > 0.0 && abs(totalDebits - totalCredits) < 0.005

    val hasMissingAccount: Boolean
        get() = legs.any { it.accountId == null }

    val hasMissingAmount: Boolean
        get() = legs.any { it.parsedAmount == null }

    val hasInvalidRows: Boolean
        get() = hasMissingAccount || hasMissingAmount

    val canSave: Boolean
        get() = !isLoading && !isSaving && !isEditBlocked && isBalanced && !hasInvalidRows

    val validationHint: String?
        get() = when {
            isEditBlocked -> editBlockedReason ?: "This journal entry is read-only."
            hasMissingAccount && hasMissingAmount -> "Select accounts and enter amounts"
            hasMissingAccount -> "Select an account for every leg"
            hasMissingAmount -> "Enter a valid amount for every leg"
            else -> null
        }

    val suggestedNextEntryType: EntryType
        get() = if (totalDebits > totalCredits) EntryType.CREDIT else EntryType.DEBIT
}

class MultiLegJournalEntryViewModel(
    private val transactionRepository: TransactionRepository,
    private val accountRepository: AccountRepository,
    private val editJournalId: Long? = null,
    private val lockedBankAccountId: Long? = null,
    private val appSettingsDataStore: AppSettingsDataStore? = null
) : ViewModel() {

    private val _usePlainLabelsFallback = MutableStateFlow(true)
    val usePlainLabels: StateFlow<Boolean> =
        appSettingsDataStore?.journalUsePlainLabelsFlow
            ?.stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000L),
                initialValue = true
            ) ?: _usePlainLabelsFallback

    fun setUsePlainLabels(enabled: Boolean) {
        if (appSettingsDataStore != null) {
            viewModelScope.launch {
                appSettingsDataStore.setJournalUsePlainLabels(enabled)
            }
        } else {
            _usePlainLabelsFallback.value = enabled
        }
    }

    private var nextRowId = 3L
    private var initialLegsSnapshot: List<Triple<Long, EntryType, Double>> = emptyList()
    private var initialDescription: String = ""
    private var initialTimestamp: Long = 0L
    private var initialLegContents: List<Triple<Long?, EntryType, String>> = emptyList()
    private var initialLegNotes: List<String> = emptyList()
    private var isEditBlocked: Boolean = false

    private val _uiState = MutableStateFlow(
        MultiLegJournalUiState(
            editJournalId = editJournalId,
            lockedBankAccountId = lockedBankAccountId,
            isLoading = editJournalId != null
        )
    )
    private val selectableAccountsFlow: StateFlow<List<AccountEntity>> =
        accountRepository.observeAllAccountsIncludingArchived()
            .map { allAccounts ->
                allAccounts
                    .filterNot { it.isInternalSecurityAccount() }
                    .sortedWith(compareBy({ it.type.name }, { it.name.lowercase(Locale.ROOT) }))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = emptyList()
            )
    val uiState: StateFlow<MultiLegJournalUiState> = combine(
        _uiState,
        selectableAccountsFlow
    ) { state, accounts ->
        val existingLegAccountIds = state.legs.mapNotNull { it.accountId }.toSet()
        val filtered = accounts.filter { acc ->
            (acc.isActive || acc.id in existingLegAccountIds) &&
                    (!isProtectedPrincipalAccount(acc) || acc.id in existingLegAccountIds)
        }
        state.copy(accounts = filtered.toImmutableList())
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = _uiState.value
    )

    private val _userMessage = Channel<String>(Channel.BUFFERED)
    val userMessage: Flow<String> = _userMessage.receiveAsFlow()

    private val _saveSuccessEvent = Channel<Long>(Channel.BUFFERED)
    val saveSuccessEvent: Flow<Long> = _saveSuccessEvent.receiveAsFlow()

    fun isLockedBankLeg(accountId: Long?): Boolean =
        lockedBankAccountId != null && accountId == lockedBankAccountId

    internal fun isProtectedPrincipalAccount(account: AccountEntity?): Boolean {
        if (account == null) return false
        val protectedSubTypes = setOf(
            AccountSubType.LOAN,
            AccountSubType.RECEIVABLE,
            AccountSubType.PAYABLE,
            AccountSubType.PHYSICAL_ASSET
        )
        if (account.subType !in protectedSubTypes) return false
        return !account.isAdvanceOrTdsTaxReceivable()
    }

    private var initialLegEntryTypes: List<EntryType> = emptyList()

    init {
        initialTimestamp = _uiState.value.timestamp
        initialLegEntryTypes = _uiState.value.legs.map { it.entryType }
        if (editJournalId != null) {
            loadExistingJournal(editJournalId)
        }
    }

    private fun isSameCalendarDay(tsA: Long, tsB: Long): Boolean {
        val calA = java.util.Calendar.getInstance().apply { timeInMillis = tsA }
        val calB = java.util.Calendar.getInstance().apply { timeInMillis = tsB }
        return calA.get(java.util.Calendar.YEAR) == calB.get(java.util.Calendar.YEAR) &&
                calA.get(java.util.Calendar.DAY_OF_YEAR) == calB.get(java.util.Calendar.DAY_OF_YEAR)
    }

    private fun computeIsDirty(state: MultiLegJournalUiState): Boolean {
        if (state.isEditBlocked || state.isLoading) return false
        return if (state.editJournalId != null) {
            state.description != initialDescription ||
                    !isSameCalendarDay(state.timestamp, initialTimestamp) ||
                    state.legs.map {
                        Triple(
                            it.accountId,
                            it.entryType,
                            it.amountText
                        )
                    } != initialLegContents ||
                    state.legs.map { it.notes } != initialLegNotes
        } else {
            state.description.isNotBlank() ||
                    !isSameCalendarDay(state.timestamp, initialTimestamp) ||
                    state.legs.size > 2 ||
                    state.legs.map { it.entryType } != initialLegEntryTypes ||
                    state.legs.any { it.accountId != null || it.amountText.isNotBlank() || it.notes.isNotBlank() }
        }
    }

    private inline fun updateFormState(
        crossinline transform: (MultiLegJournalUiState) -> MultiLegJournalUiState
    ) {
        _uiState.update { current ->
            val updated = transform(current)
            updated.copy(isDirty = computeIsDirty(updated))
        }
    }

    private fun loadExistingJournal(journalId: Long) {
        viewModelScope.launch {
            try {
                val existing = transactionRepository.getTransactionById(journalId)
                if (existing == null) {
                    isEditBlocked = true
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isEditBlocked = true,
                            editBlockedReason = "Journal entry not found.",
                            isDirty = false
                        )
                    }
                    _userMessage.send("Journal entry not found.")
                    return@launch
                }
                if (existing.journal.isVoided || existing.journal.reversalOfId != null) {
                    val reason = "Voided or reversal journal entries cannot be edited."
                    isEditBlocked = true
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isEditBlocked = true,
                            editBlockedReason = reason,
                            isDirty = false
                        )
                    }
                    _userMessage.send(reason)
                    return@launch
                }
                if (existing.journal.linkedAssetId != null) {
                    val reason =
                        "Asset-linked journals cannot be edited here. Edit from the Asset detail screen."
                    isEditBlocked = true
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isEditBlocked = true,
                            editBlockedReason = reason,
                            isDirty = false
                        )
                    }
                    _userMessage.send(reason)
                    return@launch
                }
                if (transactionRepository.isTradeLinkedJournal(journalId)) {
                    val reason =
                        "Investment trade journals cannot be edited in the multi-leg editor."
                    isEditBlocked = true
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isEditBlocked = true,
                            editBlockedReason = reason,
                            isDirty = false
                        )
                    }
                    _userMessage.send(reason)
                    return@launch
                }
                if (transactionRepository.isDepreciationLinkedJournal(journalId)) {
                    val reason = "Depreciation journals cannot be edited in the multi-leg editor."
                    isEditBlocked = true
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isEditBlocked = true,
                            editBlockedReason = reason,
                            isDirty = false
                        )
                    }
                    _userMessage.send(reason)
                    return@launch
                }
                initialLegsSnapshot = existing.legs.map {
                    Triple(it.accountId, it.entryType, FinancialMathUtils.roundFiat(it.amount))
                }
                val mappedLegs = existing.legs.mapIndexed { index, leg ->
                    JournalLegRowUi(
                        id = index + 1L,
                        accountId = leg.accountId,
                        entryType = leg.entryType,
                        amountText = FinancialMathUtils.formatEditableAmount(leg.amount),
                        notes = leg.notes
                    )
                }
                nextRowId = (mappedLegs.size + 1).toLong()
                initialDescription = existing.journal.description
                initialTimestamp = existing.journal.timestamp
                val resolvedLegs = if (mappedLegs.size >= 2) mappedLegs else _uiState.value.legs
                initialLegContents =
                    resolvedLegs.map { Triple(it.accountId, it.entryType, it.amountText) }
                initialLegNotes = resolvedLegs.map { it.notes }
                _uiState.update { state ->
                    state.copy(
                        description = existing.journal.description,
                        timestamp = existing.journal.timestamp,
                        legs = resolvedLegs.toImmutableList(),
                        isLoading = false,
                        isDirty = false
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(isLoading = false) }
                _userMessage.send(e.message ?: "Failed to load journal entry.")
            }
        }
    }

    fun updateDescription(value: String) {
        updateFormState { it.copy(description = value) }
    }

    fun updateTimestamp(value: Long) {
        updateFormState { it.copy(timestamp = value) }
    }

    fun addLeg(entryType: EntryType? = null) {
        val rowId = nextRowId++
        updateFormState { state ->
            val type = entryType ?: state.suggestedNextEntryType
            state.copy(
                legs = (state.legs + JournalLegRowUi(
                    id = rowId,
                    entryType = type
                )).toImmutableList()
            )
        }
    }

    fun removeLeg(rowId: Long) {
        updateFormState { state ->
            val target = state.legs.firstOrNull { it.id == rowId }
            if (state.legs.size <= 2 || isLockedBankLeg(target?.accountId)) state
            else state.copy(legs = state.legs.filterNot { it.id == rowId }.toImmutableList())
        }
    }

    fun updateLegAccount(rowId: Long, accountId: Long) {
        if (isLockedBankLeg(accountId)) return
        updateFormState { state ->
            state.copy(
                legs = state.legs.map { row ->
                    if (row.id == rowId && !isLockedBankLeg(row.accountId)) {
                        row.copy(accountId = accountId)
                    } else row
                }.toImmutableList()
            )
        }
    }

    fun updateLegEntryType(rowId: Long, entryType: EntryType) {
        updateFormState { state ->
            state.copy(
                legs = state.legs.map { row ->
                    if (row.id == rowId && !isLockedBankLeg(row.accountId)) {
                        row.copy(entryType = entryType)
                    } else row
                }.toImmutableList()
            )
        }
    }

    fun updateLegAmount(rowId: Long, amountText: String) {
        val sanitized = amountText.filter { it.isDigit() || it == '.' }
        if (sanitized.isNotEmpty() && !sanitized.matches(AMOUNT_INPUT_REGEX)) return
        updateFormState { state ->
            state.copy(
                legs = state.legs.map { row ->
                    if (row.id == rowId && !isLockedBankLeg(row.accountId)) {
                        row.copy(amountText = sanitized)
                    } else row
                }.toImmutableList()
            )
        }
    }

    fun updateLegNotes(rowId: Long, notes: String) {
        updateFormState { state ->
            state.copy(
                legs = state.legs.map { row ->
                    if (row.id == rowId) row.copy(notes = notes) else row
                }.toImmutableList()
            )
        }
    }

    fun save() {
        val current = _uiState.value
        if (current.isSaving) return
        if (isEditBlocked) {
            viewModelScope.launch {
                _userMessage.send("This journal entry cannot be modified in the multi-leg editor.")
            }
            return
        }

        val legInputs = current.legs.map { row ->
            val accountId = row.accountId
            val amount = row.parsedAmount
            if (accountId == null || amount == null) {
                viewModelScope.launch {
                    _userMessage.send("Please select an account and enter a valid amount for every leg.")
                }
                return
            }
            MultiLegInput(
                accountId = accountId,
                entryType = row.entryType,
                amount = amount,
                notes = row.notes
            )
        }

        if (!current.isBalanced) {
            viewModelScope.launch {
                _userMessage.send("Total debits must equal total credits before saving.")
            }
            return
        }

        _uiState.update { it.copy(isSaving = true) }
        viewModelScope.launch {
            try {
                val accountMap = selectableAccountsFlow.value
                    .ifEmpty {
                        accountRepository.observeAllAccountsIncludingArchived().first()
                            .filterNot { it.isInternalSecurityAccount() }
                    }
                    .associateBy { it.id }
                val newProtectedLegs = legInputs.mapNotNull { input ->
                    if (isProtectedPrincipalAccount(accountMap[input.accountId])) {
                        Triple(
                            input.accountId,
                            input.entryType,
                            FinancialMathUtils.roundFiat(input.amount)
                        )
                    } else null
                }.sortedWith(compareBy({ it.first }, { it.second.name }, { it.third }))
                val oldProtectedLegs = initialLegsSnapshot.filter { (accId, _, _) ->
                    isProtectedPrincipalAccount(accountMap[accId])
                }.sortedWith(compareBy({ it.first }, { it.second.name }, { it.third }))
                if (newProtectedLegs != oldProtectedLegs) {
                    _uiState.update { it.copy(isSaving = false) }
                    _userMessage.send("Loan, debt, and physical asset principal legs cannot be altered here. Use the Debt or Asset screen to keep balances synchronized.")
                    return@launch
                }
                if (lockedBankAccountId != null) {
                    val oldLocked = initialLegsSnapshot
                        .filter { it.first == lockedBankAccountId }
                        .sortedWith(compareBy({ it.second.name }, { it.third }))
                    val newLocked = legInputs
                        .filter { it.accountId == lockedBankAccountId }
                        .map {
                            Triple(
                                it.accountId,
                                it.entryType,
                                FinancialMathUtils.roundFiat(it.amount)
                            )
                        }
                        .sortedWith(compareBy({ it.second.name }, { it.third }))
                    if (oldLocked != newLocked) {
                        _uiState.update { it.copy(isSaving = false) }
                        _userMessage.send("Bank leg is locked to preserve closing balance.")
                        return@launch
                    }
                }
                val journalId = if (current.editJournalId != null) {
                    transactionRepository.updateMultiLegJournal(
                        journalId = current.editJournalId,
                        description = current.description,
                        timestamp = current.timestamp,
                        legs = legInputs
                    )
                    current.editJournalId
                } else {
                    transactionRepository.recordMultiLegJournal(
                        description = current.description,
                        timestamp = current.timestamp,
                        legs = legInputs
                    )
                }
                _uiState.update { it.copy(isSaving = false) }
                _saveSuccessEvent.send(journalId)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(isSaving = false) }
                _userMessage.send(e.message ?: "Failed to save journal entry.")
            }
        }
    }

    class Factory(
        private val transactionRepository: TransactionRepository,
        private val accountRepository: AccountRepository,
        private val editJournalId: Long? = null,
        private val lockedBankAccountId: Long? = null,
        private val appSettingsDataStore: AppSettingsDataStore? = null
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return MultiLegJournalEntryViewModel(
                transactionRepository = transactionRepository,
                accountRepository = accountRepository,
                editJournalId = editJournalId,
                lockedBankAccountId = lockedBankAccountId,
                appSettingsDataStore = appSettingsDataStore
            ) as T
        }
    }
}
