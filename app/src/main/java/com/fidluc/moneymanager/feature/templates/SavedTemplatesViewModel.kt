package com.fidluc.moneymanager.feature.templates

import kotlinx.collections.immutable.toImmutableList

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.fidluc.moneymanager.core.achievements.AchievementEngine
import com.fidluc.moneymanager.data.database.entity.TransactionBookmarkEntity
import com.fidluc.moneymanager.data.repository.AccountRepository
import com.fidluc.moneymanager.data.repository.EnvelopeRepository
import com.fidluc.moneymanager.data.repository.TransactionBookmarkRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * ViewModel managing Saved Templates list, drag reordering, and 1-tap confirmation booking.
 */
class SavedTemplatesViewModel(
    private val bookmarkRepository: TransactionBookmarkRepository,
    accountRepository: AccountRepository,
    envelopeRepository: EnvelopeRepository,
    private val achievementEngine: AchievementEngine? = null
) : ViewModel() {

    private data class TemplateInteractiveState(
        val pendingBookingTemplate: TransactionBookmarkEntity? = null,
        val bookingAmountInput: String = "",
        val isBooking: Boolean = false,
        val userMessage: String? = null
    )

    private val _interactiveState = MutableStateFlow(TemplateInteractiveState())

    val templatesUiState: StateFlow<TemplatesUiState> = combine(
        bookmarkRepository.observeAllBookmarks(),
        _interactiveState
    ) { bookmarks, interactive ->
        TemplatesUiState(
            templates = bookmarks.toImmutableList(),
            pendingBookingTemplate = interactive.pendingBookingTemplate,
            bookingAmountInput = interactive.bookingAmountInput,
            isBooking = interactive.isBooking
        )
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = TemplatesUiState()
    )

    val accountMapState: StateFlow<Map<Long, String>> = accountRepository.observeAllActiveAccounts()
        .map { accounts -> accounts.associate { it.id to it.name } }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = emptyMap()
        )

    val envelopeMapState: StateFlow<Map<Long, String>> = envelopeRepository.observeActiveEnvelopes()
        .map { envelopes -> envelopes.associate { it.id to it.name } }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = emptyMap()
        )

    val userMessage: StateFlow<String?> = _interactiveState
        .map { it.userMessage }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = null
        )

    fun onBookTemplateClicked(template: TransactionBookmarkEntity) {
        _interactiveState.update {
            it.copy(
                pendingBookingTemplate = template,
                bookingAmountInput = if (template.amount > 0.0) template.amount.toString() else ""
            )
        }
    }

    fun onDismissBookingSheet() {
        _interactiveState.update {
            it.copy(
                pendingBookingTemplate = null,
                bookingAmountInput = "",
                isBooking = false
            )
        }
    }

    fun onUpdateBookingAmount(amount: String) {
        _interactiveState.update { it.copy(bookingAmountInput = amount) }
    }

    fun onConfirmBooking() {
        val interactive = _interactiveState.value
        val template = interactive.pendingBookingTemplate ?: return
        val amount =
            parseBookingAmountInput(interactive.bookingAmountInput) ?: template.amount
        if (amount <= 0.0) {
            _interactiveState.update { it.copy(userMessage = "Please enter an amount greater than 0") }
            return
        }

        viewModelScope.launch {
            _interactiveState.update { it.copy(isBooking = true) }
            try {
                bookmarkRepository.bookTemplate(
                    templateId = template.id,
                    customAmount = amount
                )
                _interactiveState.update {
                    it.copy(
                        pendingBookingTemplate = null,
                        bookingAmountInput = "",
                        isBooking = false,
                        userMessage = "Booked '${template.title}'"
                    )
                }
                achievementEngine?.emitEvent(
                    com.fidluc.moneymanager.core.achievements.AchievementEvent.TransactionSaved(
                        hasEnvelope = false
                    )
                )
            } catch (e: Exception) {
                _interactiveState.update {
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
                _interactiveState.update { it.copy(userMessage = "Template deleted") }
            } catch (e: Exception) {
                _interactiveState.update { it.copy(userMessage = "Delete failed: ${e.message}") }
            }
        }
    }

    fun clearUserMessage() {
        _interactiveState.update { it.copy(userMessage = null) }
    }

    companion object {
        fun provideFactory(
            bookmarkRepository: TransactionBookmarkRepository,
            accountRepository: AccountRepository,
            envelopeRepository: EnvelopeRepository,
            achievementEngine: AchievementEngine? = null
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                SavedTemplatesViewModel(
                    bookmarkRepository,
                    accountRepository,
                    envelopeRepository,
                    achievementEngine
                )
            }
        }
    }
}

internal fun parseBookingAmountInput(input: String): Double? =
    input.trim().replace(',', '.').toDoubleOrNull()
