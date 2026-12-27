package com.fidluc.moneymanager.feature.statements.components

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.core.ui.privacy.LocalDateFormat
import com.fidluc.moneymanager.core.utils.DateUtils
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.AssetHoldingEntity
import com.fidluc.moneymanager.feature.statements.SandboxClassificationTarget
import java.util.Locale

@Composable
internal fun SandboxAssetServiceTab(
    target: SandboxClassificationTarget,
    expenseCategories: List<AccountEntity>,
    capitalAssets: List<AssetHoldingEntity>,
    onApplyAssetService: (categoryId: Long, categoryName: String, assetId: Long) -> Unit,
    onCapitalizeAsset: ((stagedId: Long, assetName: String, purchaseDate: Long) -> Unit)?,
    modifier: Modifier = Modifier
) {
    var selectedServiceCategoryId by remember(target.stagedIds) {
        mutableStateOf(target.currentCategoryId ?: expenseCategories.firstOrNull()?.id)
    }
    var selectedServiceAssetId by remember(target.stagedIds) {
        mutableStateOf(target.currentLinkedAssetId ?: capitalAssets.firstOrNull()?.id)
    }
    androidx.compose.runtime.LaunchedEffect(expenseCategories) {
        if (selectedServiceCategoryId == null) {
            selectedServiceCategoryId =
                target.currentCategoryId ?: expenseCategories.firstOrNull()?.id
        }
    }
    androidx.compose.runtime.LaunchedEffect(capitalAssets) {
        if (selectedServiceAssetId == null) {
            selectedServiceAssetId = target.currentLinkedAssetId ?: capitalAssets.firstOrNull()?.id
        }
    }
    var capitalizeAssetName by remember(target.stagedIds, target.title) {
        mutableStateOf(target.suggestedKeyword.ifBlank { target.title }.take(40))
    }
    var capitalizePurchaseDate by remember(target.timestamp) {
        mutableLongStateOf(target.timestamp)
    }
    var showCapitalizeDatePicker by remember { mutableStateOf(false) }

    if (showCapitalizeDatePicker) {
        val initialUtcMillis = remember(capitalizePurchaseDate) {
            val localCal = java.util.Calendar.getInstance().apply {
                timeInMillis = capitalizePurchaseDate
            }
            java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).apply {
                clear()
                set(
                    localCal.get(java.util.Calendar.YEAR),
                    localCal.get(java.util.Calendar.MONTH),
                    localCal.get(java.util.Calendar.DAY_OF_MONTH),
                    0,
                    0,
                    0
                )
                set(java.util.Calendar.MILLISECOND, 0)
            }.timeInMillis
        }
        val datePickerState =
            rememberDatePickerState(initialSelectedDateMillis = initialUtcMillis)
        DatePickerDialog(
            onDismissRequest = { showCapitalizeDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { utcMillis ->
                            val utcCal =
                                java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC"))
                                    .apply {
                                        timeInMillis = utcMillis
                                    }
                            capitalizePurchaseDate = java.util.Calendar.getInstance().apply {
                                clear()
                                set(
                                    utcCal.get(java.util.Calendar.YEAR),
                                    utcCal.get(java.util.Calendar.MONTH),
                                    utcCal.get(java.util.Calendar.DAY_OF_MONTH),
                                    0,
                                    0,
                                    0
                                )
                                set(java.util.Calendar.MILLISECOND, 0)
                            }.timeInMillis
                        }
                        showCapitalizeDatePicker = false
                    }
                ) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = { showCapitalizeDatePicker = false }) { Text("Cancel") }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }

    Column(
        modifier = modifier.padding(top = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = "Logs as an Expense linked to an Asset's Service/Repair history without inflating the asset's book value.",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(12.dp)
            )
        }
        if (capitalAssets.isEmpty()) {
            Text(
                text = "No active physical assets found.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            Text(
                "1. Expense Category",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                expenseCategories.forEach { cat ->
                    FilterChip(
                        selected = selectedServiceCategoryId == cat.id,
                        onClick = { selectedServiceCategoryId = cat.id },
                        label = { Text(cat.name, fontSize = 12.sp, maxLines = 1) }
                    )
                }
            }
            Text(
                "2. Linked Capital Asset",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                capitalAssets.forEach { asset ->
                    FilterChip(
                        selected = selectedServiceAssetId == asset.id,
                        onClick = { selectedServiceAssetId = asset.id },
                        label = { Text(asset.assetName, fontSize = 12.sp, maxLines = 1) }
                    )
                }
            }
            Button(
                onClick = {
                    val cat = expenseCategories.firstOrNull { it.id == selectedServiceCategoryId }
                    val asset = capitalAssets.firstOrNull { it.id == selectedServiceAssetId }
                    if (cat != null && asset != null) {
                        onApplyAssetService(cat.id, cat.name, asset.id)
                    }
                },
                enabled = selectedServiceCategoryId != null && selectedServiceAssetId != null,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Apply Asset Service")
            }
        }

        if (target.isExpense && target.stagedIds.size == 1 && onCapitalizeAsset != null && target.amount > 0.0) {
            HorizontalDivider(
                modifier = Modifier.padding(vertical = 6.dp),
                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)
            )
            Text(
                text = "OR CAPITALIZE NEW PHYSICAL ASSET (NO RULE)",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = "Posts as Debit Physical Asset / Credit Account with no recurring rule. Edit depreciation anytime in Asset Detail.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            OutlinedTextField(
                value = capitalizeAssetName,
                onValueChange = { capitalizeAssetName = it },
                label = { Text("Asset Name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = "%.2f".format(Locale.US, target.amount),
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("Amount") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                val dateFormatPattern = LocalDateFormat.current
                val formattedDate =
                    DateUtils.formatDate(capitalizePurchaseDate, dateFormatPattern)
                OutlinedButton(
                    onClick = { showCapitalizeDatePicker = true },
                    modifier = Modifier.weight(1f)
                ) {
                    Text(formattedDate, maxLines = 1, softWrap = false)
                }
            }
            Button(
                onClick = {
                    onCapitalizeAsset(
                        target.stagedIds.first(),
                        capitalizeAssetName.trim(),
                        capitalizePurchaseDate
                    )
                },
                enabled = capitalizeAssetName.isNotBlank(),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Capitalize Asset")
            }
        }
    }
}
