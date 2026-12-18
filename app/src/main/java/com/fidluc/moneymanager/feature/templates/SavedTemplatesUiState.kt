package com.fidluc.moneymanager.feature.templates

import androidx.compose.runtime.Immutable
import com.fidluc.moneymanager.data.database.entity.TransactionBookmarkEntity
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

/**
 * Sliced UI State for Saved Templates list and booking bottom sheet.
 */
@Immutable
data class TemplatesUiState(
    val templates: ImmutableList<TransactionBookmarkEntity> = persistentListOf(),
    val pendingBookingTemplate: TransactionBookmarkEntity? = null,
    val bookingAmountInput: String = "",
    val isBooking: Boolean = false,
    val isLoading: Boolean = false
)
