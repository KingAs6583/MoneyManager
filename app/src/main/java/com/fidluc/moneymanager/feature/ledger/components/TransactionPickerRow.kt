package com.fidluc.moneymanager.feature.ledger.components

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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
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
import com.fidluc.moneymanager.core.ui.components.SelectionSheet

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
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = if (enabled) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurfaceVariant.copy(
                alpha = 0.5f
            )
        )
        Spacer(modifier = Modifier.height(4.dp))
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
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/**
 * BottomSheet-backed item picker for selecting accounts, categories, or envelopes.
 */
@OptIn(ExperimentalMaterial3Api::class)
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
    addNewLabel: String = "+ Add New",
    onNavigateToAssetCreation: ((String) -> Unit)? = null,
    onNavigateToDebtHub: (() -> Unit)? = null,
    onNavigateToInvestments: (() -> Unit)? = null
) {
    var showSheet by remember { mutableStateOf(false) }

    TransactionPickerRow(
        modifier = modifier,
        label = label,
        value = selectedItem?.let { itemLabel(it) } ?: "",
        placeholder = "Select $label",
        icon = icon,
        onClick = { showSheet = true }
    )

    if (showSheet) {
        SelectionSheet(
            title = label,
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
            addNewLabel = addNewLabel,
            onNavigateToAssetCreation = onNavigateToAssetCreation,
            onNavigateToDebtHub = onNavigateToDebtHub,
            onNavigateToInvestments = onNavigateToInvestments
        )
    }
}

