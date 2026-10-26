package com.fidluc.moneymanager.feature.templates

import androidx.compose.runtime.Immutable
import com.fidluc.moneymanager.data.database.entity.TransactionBookmarkEntity

/**
 * Sliced UI State for Saved Templates list and booking bottom sheet.
 */
@Immutable
data class TemplatesUiState(
    val templates: List<TransactionBookmarkEntity> = emptyList(),
    val pendingBookingTemplate: TransactionBookmarkEntity? = null,
    val bookingAmountInput: String = "",
    val isBooking: Boolean = false,
    val isLoading: Boolean = false
)

/**
 * Immutable UI State for the Saved Templates management and 1-tap booking screen.
 */
@Immutable
data class SavedTemplatesUiState(
    val templates: List<TransactionBookmarkEntity> = emptyList(),
    val accountsMap: Map<Long, String> = emptyMap(),
    val envelopesMap: Map<Long, String> = emptyMap(),
    val pendingBookingTemplate: TransactionBookmarkEntity? = null,
    val bookingAmountInput: String = "",
    val isBooking: Boolean = false,
    val userMessage: String? = null
)
