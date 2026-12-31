package com.fidluc.moneymanager.feature.ledger.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.fidluc.moneymanager.core.ui.components.PickerRow
import com.fidluc.moneymanager.core.ui.components.SearchableBottomSheetSelector

/**
 * Standard selectable row for picking date, accounts, or categories.
 */
@Composable
fun TransactionPickerRow(
    modifier: Modifier = Modifier,
    label: String,
    value: String,
    placeholder: String = "",
    enabled: Boolean = true,
    icon: @Composable (() -> Unit)? = null,
    onClick: () -> Unit
) {
    PickerRow(
        modifier = modifier,
        label = label,
        value = value,
        placeholder = placeholder,
        enabled = enabled,
        icon = icon,
        onClick = onClick
    )
}

/**
 * BottomSheet-backed item picker for selecting accounts, categories, or envelopes.
 */
@Composable
fun <T> TransactionBottomSheetSelector(
    modifier: Modifier = Modifier,
    label: String,
    items: List<T>,
    selectedItem: T?,
    onSelect: (T) -> Unit,
    itemLabel: (T) -> String,
    itemSecondaryLabel: ((T) -> String)? = null,
    itemKey: ((T) -> Any)? = null,
    searchPlaceholder: String,
    icon: @Composable (() -> Unit)? = null,
    isItemSelectable: (T) -> Boolean = { true },
    isSectionHeader: (T) -> Boolean = { false },
    onAddNewClick: (() -> Unit)? = null,
    onAddNewWithQuery: ((String) -> Unit)? = null,
    addNewLabel: String = "+ Add New",
    onClearSelection: (() -> Unit)? = null
) {
    SearchableBottomSheetSelector(
        modifier = modifier,
        label = label,
        items = items,
        selectedItem = selectedItem,
        onSelect = onSelect,
        itemLabel = itemLabel,
        itemSecondaryLabel = itemSecondaryLabel,
        itemKey = itemKey,
        searchPlaceholder = searchPlaceholder,
        icon = icon,
        isItemSelectable = isItemSelectable,
        isSectionHeader = isSectionHeader,
        onAddNewClick = onAddNewClick,
        onAddNewWithQuery = onAddNewWithQuery,
        addNewLabel = addNewLabel,
        onClearSelection = onClearSelection
    )
}
