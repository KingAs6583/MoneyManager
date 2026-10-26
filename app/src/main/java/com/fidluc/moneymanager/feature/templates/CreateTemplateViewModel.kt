package com.fidluc.moneymanager.feature.templates

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.fidluc.moneymanager.data.repository.AccountRepository
import com.fidluc.moneymanager.data.repository.EnvelopeRepository
import com.fidluc.moneymanager.data.repository.TransactionBookmarkRepository
import com.fidluc.moneymanager.data.database.dao.LedgerDao
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.EnvelopeEntity
import com.fidluc.moneymanager.data.database.entity.TransactionBookmarkEntity
import androidx.compose.runtime.Immutable
import com.fidluc.moneymanager.data.database.model.EntryType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@Immutable
data class CreateTemplateUiState(
    val templateId: Long? = null,
    val title: String = "",
    val amountInput: String = "",
    val transactionType: String = "EXPENSE",
    val fromAccountId: Long? = null,
    val toAccountId: Long? = null,
    val envelopeId: Long? = null,
    val notes: String = "",
    val accounts: List<AccountEntity> = emptyList(),
    val envelopes: List<EnvelopeEntity> = emptyList(),
    val isSaving: Boolean = false,
    val isSaved: Boolean = false,
    val errorMessage: String? = null
)

class CreateTemplateViewModel(
    private val templateId: Long?,
    private val prefillJournalId: Long?,
    private val bookmarkRepository: TransactionBookmarkRepository,
    private val accountRepository: AccountRepository,
    private val envelopeRepository: EnvelopeRepository,
    private val ledgerDao: LedgerDao
) : ViewModel() {

    private val _uiState = MutableStateFlow(CreateTemplateUiState(templateId = templateId))
    val uiState: StateFlow<CreateTemplateUiState> = _uiState.asStateFlow()

    init {
        loadInitialData()
    }

    private fun loadInitialData() {
        viewModelScope.launch {
            val (accounts, envelopes) = combine(
                accountRepository.observeAllActiveAccounts(),
                envelopeRepository.observeActiveEnvelopes()
            ) { accounts, envelopes ->
                Pair(accounts, envelopes)
            }.first()

            _uiState.update { current ->
                current.copy(
                    accounts = accounts,
                    envelopes = envelopes,
                    fromAccountId = current.fromAccountId ?: accounts.firstOrNull()?.id,
                    toAccountId = current.toAccountId ?: accounts.getOrNull(1)?.id
                    ?: accounts.firstOrNull()?.id
                )
            }
        }

        if (templateId != null && templateId > 0) {
            viewModelScope.launch {
                val template = bookmarkRepository.getBookmarkById(templateId)
                if (template != null) {
                    _uiState.update {
                        it.copy(
                            title = template.title,
                            amountInput = if (template.amount > 0.0) template.amount.toString() else "",
                            transactionType = template.transactionType,
                            fromAccountId = template.fromAccountId,
                            toAccountId = template.toAccountId,
                            envelopeId = template.envelopeId,
                            notes = template.notes
                        )
                    }
                }
            }
        } else if (prefillJournalId != null && prefillJournalId > 0) {
            viewModelScope.launch {
                val journalWithLegs = ledgerDao.observeJournalWithLegs(prefillJournalId).first()
                if (journalWithLegs != null) {
                    val journal = journalWithLegs.journal
                    val legs = journalWithLegs.legs
                    val debitLeg = legs.firstOrNull { it.entryType == EntryType.DEBIT }
                    val creditLeg = legs.firstOrNull { it.entryType == EntryType.CREDIT }
                    val amount = debitLeg?.amount ?: 0.0

                    _uiState.update {
                        it.copy(
                            title = journal.description,
                            amountInput = if (amount > 0.0) amount.toString() else "",
                            fromAccountId = creditLeg?.accountId ?: it.fromAccountId,
                            toAccountId = debitLeg?.accountId ?: it.toAccountId,
                            notes = legs.firstOrNull { l -> l.notes.isNotBlank() }?.notes ?: ""
                        )
                    }
                }
            }
        }
    }

    fun onTitleChange(title: String) = _uiState.update { it.copy(title = title) }
    fun onAmountChange(amount: String) = _uiState.update { it.copy(amountInput = amount) }
    fun onTransactionTypeChange(type: String) = _uiState.update { it.copy(transactionType = type) }
    fun onFromAccountChange(id: Long) = _uiState.update { it.copy(fromAccountId = id) }
    fun onToAccountChange(id: Long) = _uiState.update { it.copy(toAccountId = id) }
    fun onEnvelopeChange(id: Long?) = _uiState.update { it.copy(envelopeId = id) }
    fun onNotesChange(notes: String) = _uiState.update { it.copy(notes = notes) }

    fun onSaveTemplate() {
        val state = _uiState.value
        if (state.title.isBlank()) {
            _uiState.update { it.copy(errorMessage = "Title is required") }
            return
        }
        val fromId = state.fromAccountId
        val toId = state.toAccountId
        if (fromId == null || toId == null) {
            _uiState.update { it.copy(errorMessage = "Both accounts must be selected") }
            return
        }
        if (fromId == toId) {
            _uiState.update { it.copy(errorMessage = "Source and destination accounts cannot be identical") }
            return
        }

        val amount = state.amountInput.toDoubleOrNull() ?: 0.0

        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, errorMessage = null) }
            try {
                val entity = TransactionBookmarkEntity(
                    id = state.templateId ?: 0,
                    title = state.title.trim(),
                    amount = amount,
                    transactionType = state.transactionType,
                    fromAccountId = fromId,
                    toAccountId = toId,
                    envelopeId = state.envelopeId,
                    notes = state.notes.trim()
                )
                if (state.templateId != null && state.templateId > 0) {
                    bookmarkRepository.updateBookmark(entity)
                } else {
                    bookmarkRepository.createBookmark(entity)
                }
                _uiState.update { it.copy(isSaving = false, isSaved = true) }
            } catch (e: Exception) {
                _uiState.update { it.copy(isSaving = false, errorMessage = "Failed to save: ${e.message}") }
            }
        }
    }

    fun clearErrorMessage() = _uiState.update { it.copy(errorMessage = null) }

    companion object {
        fun provideFactory(
            templateId: Long?,
            prefillJournalId: Long?,
            bookmarkRepository: TransactionBookmarkRepository,
            accountRepository: AccountRepository,
            envelopeRepository: EnvelopeRepository,
            ledgerDao: LedgerDao
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return CreateTemplateViewModel(
                    templateId,
                    prefillJournalId,
                    bookmarkRepository,
                    accountRepository,
                    envelopeRepository,
                    ledgerDao
                ) as T
            }
        }
    }
}
