package com.fidluc.moneymanager.core.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.fidluc.moneymanager.core.utils.FinancialMathUtils
import com.fidluc.moneymanager.core.utils.NumericInputGrouping

/**
 * Shared modal bottom sheet for transferring an amount with optional notes to a searchable target
 * entity (envelope, bank/cash account, or credit card payment source).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun <T> AmountNotesTransferSheet(
    title: String,
    selectorLabel: String,
    items: List<T>,
    itemLabel: (T) -> String,
    itemKey: (T) -> Any,
    searchPlaceholder: String,
    selectorPlaceholder: String,
    amountLabel: String,
    notesLabel: String,
    confirmText: String,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (item: T, amount: Double, notes: String) -> Unit,
    modifier: Modifier = Modifier,
    errorMessage: String? = null,
    itemSecondaryLabel: ((T) -> String)? = null
) {
    var selectedItem by remember { mutableStateOf<T?>(null) }
    var amountText by remember { mutableStateOf("") }
    var notesText by remember { mutableStateOf("") }

    val amountVal = remember(amountText) {
        FinancialMathUtils.parseDecimalInput(amountText) ?: 0.0
    }
    val currentSelection = selectedItem
    val canConfirm = !isSaving &&
            currentSelection != null &&
            amountVal.isFinite() &&
            amountVal > 0.0

    val sheetState = rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
        confirmValueChange = { !(isSaving && it == SheetValue.Hidden) }
    )
    MoneyManagerModalBottomSheet(
        onDismissRequest = { if (!isSaving) onDismiss() },
        sheetState = sheetState,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            SearchableBottomSheetSelector(
                label = selectorLabel,
                items = items,
                selectedItem = currentSelection,
                onSelect = { selectedItem = it },
                itemLabel = itemLabel,
                itemSecondaryLabel = itemSecondaryLabel,
                itemKey = itemKey,
                searchPlaceholder = searchPlaceholder,
                placeholder = selectorPlaceholder
            )

            val currencyVisualTransformation = rememberCurrencyVisualTransformation()
            OutlinedTextField(
                value = amountText,
                onValueChange = {
                    amountText = NumericInputGrouping.sanitizeDecimalInput(it, maxDecimals = 2)
                },
                label = { Text(amountLabel) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                visualTransformation = currencyVisualTransformation,
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = notesText,
                onValueChange = { notesText = it },
                label = { Text(notesLabel) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            if (!errorMessage.isNullOrBlank()) {
                Text(
                    text = errorMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Button(
                onClick = {
                    val target = selectedItem ?: return@Button
                    onConfirm(target, amountVal, notesText)
                },
                enabled = canConfirm,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
            ) {
                if (isSaving) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                }
                Text(
                    text = confirmText,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.height(20.dp))
        }
    }
}
