package com.fidluc.moneymanager.core.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/**
 * Standard selectable row for picking date, accounts, categories, envelopes, or options.
 */
@Composable
fun PickerRow(
    modifier: Modifier = Modifier,
    label: String,
    value: String,
    placeholder: String = "",
    enabled: Boolean = true,
    icon: @Composable (() -> Unit)? = null,
    onClear: (() -> Unit)? = null,
    onClick: () -> Unit
) {
    Column(modifier = modifier.fillMaxWidth()) {
        if (label.isNotBlank()) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = if (enabled) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurfaceVariant.copy(
                    alpha = 0.5f
                )
            )
            Spacer(modifier = Modifier.height(4.dp))
        }
        Surface(
            onClick = onClick,
            enabled = enabled,
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f, fill = false)
                ) {
                    if (icon != null) {
                        icon()
                        Spacer(modifier = Modifier.width(10.dp))
                    }
                    Text(
                        text = value.ifBlank { placeholder },
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = if (value.isNotBlank()) FontWeight.Bold else FontWeight.Normal,
                        color = if (value.isBlank()) MaterialTheme.colorScheme.onSurfaceVariant.copy(
                            alpha = 0.6f
                        ) else MaterialTheme.colorScheme.onSurface
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (onClear != null && value.isNotBlank() && enabled) {
                        IconButton(onClick = onClear) {
                            Icon(
                                imageVector = Icons.Default.Clear,
                                contentDescription = "Clear selection",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

/**
 * Shared BottomSheet-backed searchable item picker for accounts, categories, envelopes, brokers, etc.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun <T> SearchableBottomSheetSelector(
    modifier: Modifier = Modifier,
    label: String,
    items: List<T>,
    selectedItem: T?,
    onSelect: (T) -> Unit,
    itemLabel: (T) -> String,
    itemSecondaryLabel: ((T) -> String)? = null,
    itemKey: ((T) -> Any)? = null,
    searchPlaceholder: String = "Search...",
    placeholder: String = "Select $label",
    enabled: Boolean = true,
    icon: @Composable (() -> Unit)? = null,
    isItemSelectable: (T) -> Boolean = { true },
    isSectionHeader: (T) -> Boolean = { false },
    onClearSelection: (() -> Unit)? = null,
    onAddNewClick: (() -> Unit)? = null,
    onAddNewWithQuery: ((String) -> Unit)? = null,
    addNewLabel: String = "+ Add New"
) {
    var showSheet by remember { mutableStateOf(false) }

    PickerRow(
        modifier = modifier,
        label = label,
        value = selectedItem?.let { itemLabel(it) } ?: "",
        placeholder = placeholder,
        enabled = enabled,
        icon = icon,
        onClear = onClearSelection,
        onClick = { showSheet = true }
    )

    if (showSheet) {
        SelectionSheet(
            title = label.ifBlank { placeholder },
            items = items,
            onItemSelected = { item ->
                onSelect(item)
                showSheet = false
            },
            onDismiss = { showSheet = false },
            itemLabel = itemLabel,
            itemSecondaryLabel = itemSecondaryLabel,
            itemKey = itemKey,
            searchPlaceholder = searchPlaceholder,
            isItemSelectable = isItemSelectable,
            isSectionHeader = isSectionHeader,
            onAddNewClick = onAddNewClick?.let { onClick ->
                {
                    showSheet = false
                    onClick()
                }
            },
            onAddNewWithQuery = onAddNewWithQuery?.let { onClick ->
                { query ->
                    showSheet = false
                    onClick(query)
                }
            },
            addNewLabel = addNewLabel
        )
    }
}
