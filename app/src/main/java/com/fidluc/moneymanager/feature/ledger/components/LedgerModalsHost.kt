package com.fidluc.moneymanager.feature.ledger.components

import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import com.fidluc.moneymanager.core.ui.components.MoneyManagerDatePickerDialog
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.model.AccountType

/**
 * Hosts the date picker, account filter, and bulk-action modal sheets for LedgerScreen.
 */
@Composable
internal fun LedgerModalsHost(
    showDatePickerDialog: Boolean,
    selectedDateMillis: Long,
    onSelectDateMillis: (Long) -> Unit,
    onDismissDatePicker: () -> Unit,
    showAccountSheet: Boolean,
    accountMap: Map<Long, AccountEntity>,
    selectedAccountId: Long?,
    onAccountSelected: (Long?) -> Unit,
    onDismissAccountSheet: () -> Unit,
    showBulkVoidSheet: Boolean,
    selectedCount: Int,
    onConfirmBulkVoid: () -> Unit,
    onDismissBulkVoid: () -> Unit,
    showBulkDeleteSheet: Boolean,
    onConfirmBulkDelete: () -> Unit,
    onDismissBulkDelete: () -> Unit,
    showBulkCategorySheet: Boolean,
    uniformSelectionType: AccountType?,
    onBulkCategorySelected: (Long) -> Unit,
    onDismissBulkCategory: () -> Unit
) {
    if (showDatePickerDialog) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = selectedDateMillis
        )
        MoneyManagerDatePickerDialog(
            state = datePickerState,
            onDismissRequest = onDismissDatePicker,
            onConfirm = { selectedMillis ->
                selectedMillis?.let(onSelectDateMillis)
                onDismissDatePicker()
            }
        )
    }

    if (showAccountSheet) {
        LedgerAccountFilterSheet(
            accountMap = accountMap,
            selectedAccountId = selectedAccountId,
            onAccountSelected = onAccountSelected,
            onDismiss = onDismissAccountSheet
        )
    }

    if (showBulkVoidSheet) {
        LedgerBulkVoidSheet(
            selectedCount = selectedCount,
            onConfirmVoid = onConfirmBulkVoid,
            onDismiss = onDismissBulkVoid
        )
    }

    if (showBulkDeleteSheet) {
        LedgerBulkDeleteSheet(
            selectedCount = selectedCount,
            onConfirmDelete = onConfirmBulkDelete,
            onDismiss = onDismissBulkDelete
        )
    }

    if (showBulkCategorySheet && uniformSelectionType != null) {
        LedgerBulkCategorySheet(
            selectedCount = selectedCount,
            uniformSelectionType = uniformSelectionType,
            accountMap = accountMap,
            onCategorySelected = onBulkCategorySelected,
            onDismiss = onDismissBulkCategory
        )
    }
}
