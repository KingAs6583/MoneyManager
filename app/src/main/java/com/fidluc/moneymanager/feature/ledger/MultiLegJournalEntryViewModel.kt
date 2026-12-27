package com.fidluc.moneymanager.feature.ledger

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.fidluc.moneymanager.core.utils.FinancialMathUtils
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.isInternalSecurityAccount
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.EntryType
import com.fidluc.moneymanager.data.repository.AccountRepository
import com.fidluc.moneymanager.data.repository.MultiLegInput
import com.fidluc.moneymanager.data.repository.TransactionRepository
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.abs

data class JournalLegRowUi(
    val id: Long,
    val accountId: Long? = null,
    val entryType: EntryType = EntryType.DEBIT,
    val amountText: String = "",
    val notes: String = ""
) {
    val parsedAmount: Double?
        get() = amountText.trim().replace(",", "").toDoubleOrNull()
            ?.takeIf { it.isFinite() && it > 0.0 }
}

data class MultiLegJournalUiState(
    val editJournalId: Long? = null,
    val description: String = "",
    val timestamp: Long = System.currentTimeMillis(),
    val legs: List<JournalLegRowUi> = listOf(
        JournalLegRowUi(id = 1L, entryType = EntryType.DEBIT),
        JournalLegRowUi(id = 2L, entryType = EntryType.CREDIT)
    ),
    val accounts: List<AccountEntity> = emptyList(),
    val isLoading: Boolean = false,
    val isSaving: Boolean = false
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

    val hasInvalidRows: Boolean
        get() = legs.any { it.accountId == null || it.parsedAmount == null }

    val canSave: Boolean
        get() = !isLoading && !isSaving && isBalanced && !hasInvalidRows

    val suggestedNextEntryType: EntryType
        get() = if (totalDebits > totalCredits) EntryType.CREDIT else EntryType.DEBIT
}

class MultiLegJournalEntryViewModel(
    private val transactionRepository: TransactionRepository,
    private val accountRepository: AccountRepository,
    private val editJournalId: Long? = null
) : ViewModel() {

    private var nextRowId = 3L
    private var initialLegsSnapshot: List<Triple<Long, EntryType, Double>> = emptyList()
    private var isEditBlocked: Boolean = false

    private val _uiState = MutableStateFlow(
        MultiLegJournalUiState(
            editJournalId = editJournalId,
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
        val isCreateMode = state.editJournalId == null
        val filtered = accounts.filter { acc ->
            (acc.isActive || acc.id in existingLegAccountIds) &&
                    (!isCreateMode || !isProtectedPrincipalAccount(acc))
        }
        state.copy(accounts = filtered)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = _uiState.value
    )

    private val _userMessage = Channel<String>(Channel.BUFFERED)
    val userMessage: Flow<String> = _userMessage.receiveAsFlow()

    private val _saveSuccessEvent = Channel<Long>(Channel.BUFFERED)
    val saveSuccessEvent: Flow<Long> = _saveSuccessEvent.receiveAsFlow()

    private fun isProtectedPrincipalAccount(account: AccountEntity?): Boolean {
        if (account == null) return false
        val protectedSubTypes = setOf(
            AccountSubType.LOAN,
            AccountSubType.RECEIVABLE,
            AccountSubType.PAYABLE,
            AccountSubType.PHYSICAL_ASSET
        )
        if (account.subType !in protectedSubTypes) return false
        val isTaxReceivable = account.subType == AccountSubType.RECEIVABLE && (
                account.id == 8L ||
                        account.id == 9L ||
                        account.name.contains("tax withholding", ignoreCase = true) ||
                        account.name.contains("advance tax", ignoreCase = true) ||
                        account.name.contains("advance / estimated tax", ignoreCase = true) ||
                        account.name.contains("tds", ignoreCase = true)
                )
        return !isTaxReceivable
    }

    init {
        if (editJournalId != null) {
            loadExistingJournal(editJournalId)
        }
    }

    private fun loadExistingJournal(journalId: Long) {
        viewModelScope.launch {
            try {
                val existing = transactionRepository.getTransactionById(journalId)
                if (existing == null) {
                    _uiState.update { it.copy(isLoading = false) }
                    _userMessage.send("Journal entry not found.")
                    return@launch
                }
                if (existing.journal.isVoided || existing.journal.reversalOfId != null) {
                    isEditBlocked = true
                    _uiState.update { it.copy(isLoading = false) }
                    _userMessage.send("Voided or reversal journal entries cannot be edited.")
                    return@launch
                }
                if (existing.journal.linkedAssetId != null) {
                    isEditBlocked = true
                    _uiState.update { it.copy(isLoading = false) }
                    _userMessage.send("Asset-linked journals cannot be edited here. Edit from the Asset detail screen.")
                    return@launch
                }
                initialLegsSnapshot = existing.legs.map {
                    Triple(it.accountId, it.entryType, FinancialMathUtils.roundFiat(it.amount))
                }
                val mappedLegs = existing.legs.mapIndexed { index, leg ->
                    val formattedAmount = if (leg.amount % 1.0 == 0.0) {
                        leg.amount.toLong().toString()
                    } else {
                        String.format(Locale.US, "%.2f", leg.amount)
                    }
                    JournalLegRowUi(
                        id = index + 1L,
                        accountId = leg.accountId,
                        entryType = leg.entryType,
                        amountText = formattedAmount,
                        notes = leg.notes
                    )
                }
                nextRowId = (mappedLegs.size + 1).toLong()
                _uiState.update { state ->
                    state.copy(
                        description = existing.journal.description,
                        timestamp = existing.journal.timestamp,
                        legs = if (mappedLegs.size >= 2) mappedLegs else state.legs,
                        isLoading = false
                    )
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(isLoading = false) }
                _userMessage.send(e.message ?: "Failed to load journal entry.")
            }
        }
    }

    fun updateDescription(value: String) {
        _uiState.update { it.copy(description = value) }
    }

    fun updateTimestamp(value: Long) {
        _uiState.update { it.copy(timestamp = value) }
    }

    fun addLeg(entryType: EntryType? = null) {
        val rowId = nextRowId++
        _uiState.update { state ->
            val type = entryType ?: state.suggestedNextEntryType
            state.copy(legs = state.legs + JournalLegRowUi(id = rowId, entryType = type))
        }
    }

    fun removeLeg(rowId: Long) {
        _uiState.update { state ->
            if (state.legs.size <= 2) state
            else state.copy(legs = state.legs.filterNot { it.id == rowId })
        }
    }

    fun updateLegAccount(rowId: Long, accountId: Long) {
        _uiState.update { state ->
            state.copy(
                legs = state.legs.map { row ->
                    if (row.id == rowId) row.copy(accountId = accountId) else row
                }
            )
        }
    }

    fun updateLegEntryType(rowId: Long, entryType: EntryType) {
        _uiState.update { state ->
            state.copy(
                legs = state.legs.map { row ->
                    if (row.id == rowId) row.copy(entryType = entryType) else row
                }
            )
        }
    }

    fun updateLegAmount(rowId: Long, amountText: String) {
        val sanitized = amountText.filter { it.isDigit() || it == '.' }
        if (sanitized.count { it == '.' } > 1) return
        _uiState.update { state ->
            state.copy(
                legs = state.legs.map { row ->
                    if (row.id == rowId) row.copy(amountText = sanitized) else row
                }
            )
        }
    }

    fun updateLegNotes(rowId: Long, notes: String) {
        _uiState.update { state ->
            state.copy(
                legs = state.legs.map { row ->
                    if (row.id == rowId) row.copy(notes = notes) else row
                }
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

        val accountMap = selectableAccountsFlow.value.associateBy { it.id }
        val newProtectedLegs = legInputs.mapNotNull { input ->
            if (isProtectedPrincipalAccount(accountMap[input.accountId])) {
                Triple(input.accountId, input.entryType, FinancialMathUtils.roundFiat(input.amount))
            } else null
        }.sortedWith(compareBy({ it.first }, { it.second.name }, { it.third }))
        val oldProtectedLegs = initialLegsSnapshot.filter { (accId, _, _) ->
            isProtectedPrincipalAccount(accountMap[accId])
        }.sortedWith(compareBy({ it.first }, { it.second.name }, { it.third }))
        if (newProtectedLegs != oldProtectedLegs) {
            viewModelScope.launch {
                _userMessage.send("Loan, debt, and physical asset principal legs cannot be altered here. Use the Debt or Asset screen to keep balances synchronized.")
            }
            return
        }

        _uiState.update { it.copy(isSaving = true) }
        viewModelScope.launch {
            try {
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
            } catch (e: Exception) {
                _uiState.update { it.copy(isSaving = false) }
                _userMessage.send(e.message ?: "Failed to save journal entry.")
            }
        }
    }

    class Factory(
        private val transactionRepository: TransactionRepository,
        private val accountRepository: AccountRepository,
        private val editJournalId: Long? = null
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return MultiLegJournalEntryViewModel(
                transactionRepository = transactionRepository,
                accountRepository = accountRepository,
                editJournalId = editJournalId
            ) as T
        }
    }
}
