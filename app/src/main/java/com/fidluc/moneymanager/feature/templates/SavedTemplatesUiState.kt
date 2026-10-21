package com.fidluc.moneymanager.feature.templates

import com.fidluc.moneymanager.database.entity.TransactionBookmarkEntity

/**
 * Immutable UI State for the Saved Templates management and 1-tap booking screen.
 */
data class SavedTemplatesUiState(
    val templates: List<TransactionBookmarkEntity> = emptyList(),
    val accountsMap: Map<Long, String> = emptyMap(),
    val envelopesMap: Map<Long, String> = emptyMap(),
    val pendingBookingTemplate: TransactionBookmarkEntity? = null,
    val bookingAmountInput: String = "",
    val isBooking: Boolean = false,
    val userMessage: String? = null
)
