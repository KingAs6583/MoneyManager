package com.fidluc.moneymanager.feature.templates

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.fidluc.moneymanager.data.repository.AccountRepository
import com.fidluc.moneymanager.data.repository.EnvelopeRepository
import com.fidluc.moneymanager.data.repository.TransactionBookmarkRepository
import com.fidluc.moneymanager.database.entity.TransactionBookmarkEntity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * ViewModel managing Saved Templates list, drag reordering, and 1-tap confirmation booking.
 */
class SavedTemplatesViewModel(
    private val bookmarkRepository: TransactionBookmarkRepository,
    private val accountRepository: AccountRepository,
    private val envelopeRepository: EnvelopeRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(SavedTemplatesUiState())
    val uiState: StateFlow<SavedTemplatesUiState> = _uiState.asStateFlow()

    init {
        observeData()
    }

    private fun observeData() {
        viewModelScope.launch {
            combine(
                bookmarkRepository.observeAllBookmarks(),
                accountRepository.observeAllActiveAccounts(),
                envelopeRepository.observeActiveEnvelopes()
            ) { bookmarks, accounts, envelopes ->
                val accMap = accounts.associate { it.id to it.name }
                val envMap = envelopes.associate { it.id to it.name }
                Triple(bookmarks, accMap, envMap)
            }.collect { (bookmarks, accMap, envMap) ->
                _uiState.update { current ->
                    current.copy(
                        templates = bookmarks,
                        accountsMap = accMap,
                        envelopesMap = envMap
                    )
                }
            }
        }
    }

    fun onBookTemplateClicked(template: TransactionBookmarkEntity) {
        _uiState.update {
            it.copy(
                pendingBookingTemplate = template,
                bookingAmountInput = if (template.amount > 0.0) template.amount.toString() else ""
            )
        }
    }

    fun onDismissBookingSheet() {
        _uiState.update {
            it.copy(
                pendingBookingTemplate = null,
                bookingAmountInput = "",
                isBooking = false
            )
        }
    }

    fun onUpdateBookingAmount(amount: String) {
        _uiState.update { it.copy(bookingAmountInput = amount) }
    }

    fun onConfirmBooking() {
        val template = _uiState.value.pendingBookingTemplate ?: return
        val amount = _uiState.value.bookingAmountInput.toDoubleOrNull() ?: template.amount
        if (amount <= 0.0) {
            _uiState.update { it.copy(userMessage = "Please enter an amount greater than 0") }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isBooking = true) }
            try {
                bookmarkRepository.bookTemplate(
                    templateId = template.id,
                    customAmount = amount
                )
                _uiState.update {
                    it.copy(
                        pendingBookingTemplate = null,
                        bookingAmountInput = "",
                        isBooking = false,
                        userMessage = "Booked '${template.title}'"
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isBooking = false,
                        userMessage = "Booking failed: ${e.message}"
                    )
                }
            }
        }
    }

    fun onDeleteTemplate(id: Long) {
        viewModelScope.launch {
            try {
                bookmarkRepository.deleteBookmark(id)
                _uiState.update { it.copy(userMessage = "Template deleted") }
            } catch (e: Exception) {
                _uiState.update { it.copy(userMessage = "Delete failed: ${e.message}") }
            }
        }
    }

    fun onMoveUp(index: Int) {
        val currentList = _uiState.value.templates.toMutableList()
        if (index <= 0 || index >= currentList.size) return
        val item = currentList.removeAt(index)
        currentList.add(index - 1, item)
        updateReorderedList(currentList)
    }

    fun onMoveDown(index: Int) {
        val currentList = _uiState.value.templates.toMutableList()
        if (index < 0 || index >= currentList.size - 1) return
        val item = currentList.removeAt(index)
        currentList.add(index + 1, item)
        updateReorderedList(currentList)
    }

    private fun updateReorderedList(reordered: List<TransactionBookmarkEntity>) {
        _uiState.update { it.copy(templates = reordered) }
        viewModelScope.launch {
            val orderedIds = reordered.map { it.id }
            bookmarkRepository.reorderBookmarks(orderedIds)
        }
    }

    fun clearUserMessage() {
        _uiState.update { it.copy(userMessage = null) }
    }

    companion object {
        fun provideFactory(
            bookmarkRepository: TransactionBookmarkRepository,
            accountRepository: AccountRepository,
            envelopeRepository: EnvelopeRepository
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return SavedTemplatesViewModel(
                    bookmarkRepository,
                    accountRepository,
                    envelopeRepository
                ) as T
            }
        }
    }
}
