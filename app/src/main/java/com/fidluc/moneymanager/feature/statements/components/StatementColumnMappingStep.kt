package com.fidluc.moneymanager.feature.statements.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.core.data.portability.StatementAmountMode
import com.fidluc.moneymanager.core.data.portability.StatementColumnMapping
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.ui.theme.financialColors

/**
 * Step 2: Fallback category selection, amount mode, header row offset, and column index mapping.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatementColumnMappingStep(
    expenseCategories: List<AccountEntity>,
    selectedCategoryId: Long?,
    columnMapping: StatementColumnMapping,
    onCategorySelected: (Long) -> Unit,
    onMappingUpdated: (StatementColumnMapping) -> Unit,
    onBackClick: () -> Unit,
    onDryRunClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val finColors = MaterialTheme.financialColors
    val supportedFormats = listOf(
        "dd/MM/yyyy",
        "yyyy-MM-dd",
        "MM/dd/yyyy",
        "dd-MMM-yyyy",
        "dd MMM yyyy",
        "dd-MM-yyyy"
    )

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Confirm Header Mapping & Defaults",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )

            Text(
                text = "Default Fallback Expense Category",
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Bold
            )
            var catExpanded by remember { mutableStateOf(false) }
            val selectedCategory = expenseCategories.firstOrNull { it.id == selectedCategoryId }

            ExposedDropdownMenuBox(
                expanded = catExpanded,
                onExpandedChange = { catExpanded = !catExpanded }
            ) {
                OutlinedTextField(
                    value = selectedCategory?.name ?: "Select Fallback Category",
                    onValueChange = {},
                    readOnly = true,
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = catExpanded) },
                    modifier = Modifier
                        .menuAnchor(
                            type = ExposedDropdownMenuAnchorType.PrimaryNotEditable,
                            enabled = true
                        )
                        .fillMaxWidth()
                )
                ExposedDropdownMenu(
                    expanded = catExpanded,
                    onDismissRequest = { catExpanded = false }
                ) {
                    expenseCategories.forEach { cat ->
                        DropdownMenuItem(
                            text = { Text(cat.name) },
                            onClick = {
                                onCategorySelected(cat.id)
                                catExpanded = false
                            }
                        )
                    }
                }
            }

            // Amount Representation Mode
            var modeExpanded by remember { mutableStateOf(false) }
            Text(
                text = "Bank Amount Format",
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Bold
            )
            ExposedDropdownMenuBox(
                expanded = modeExpanded,
                onExpandedChange = { modeExpanded = !modeExpanded }
            ) {
                OutlinedTextField(
                    value = columnMapping.amountMode.label,
                    onValueChange = {},
                    readOnly = true,
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = modeExpanded) },
                    modifier = Modifier
                        .menuAnchor(
                            type = ExposedDropdownMenuAnchorType.PrimaryNotEditable,
                            enabled = true
                        )
                        .fillMaxWidth()
                )
                ExposedDropdownMenu(
                    expanded = modeExpanded,
                    onDismissRequest = { modeExpanded = false }
                ) {
                    StatementAmountMode.entries.forEach { mode ->
                        DropdownMenuItem(
                            text = {
                                Text(
                                    mode.label,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            onClick = {
                                onMappingUpdated(columnMapping.copy(amountMode = mode))
                                modeExpanded = false
                            }
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                        RoundedCornerShape(8.dp)
                    )
                    .padding(12.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ColumnIndexSelector(
                            label = "Header Row",
                            selectedIndex = columnMapping.headerRowIndex,
                            maxIndex = 15,
                            onIndexSelected = { onMappingUpdated(columnMapping.copy(headerRowIndex = it)) },
                            modifier = Modifier.weight(1f)
                        )
                        ColumnIndexSelector(
                            label = "Date Col",
                            selectedIndex = columnMapping.dateIndex,
                            onIndexSelected = { onMappingUpdated(columnMapping.copy(dateIndex = it)) },
                            modifier = Modifier.weight(1f)
                        )
                        ColumnIndexSelector(
                            label = "Desc Col",
                            selectedIndex = columnMapping.descIndex,
                            onIndexSelected = { onMappingUpdated(columnMapping.copy(descIndex = it)) },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        when (columnMapping.amountMode) {
                            StatementAmountMode.SPLIT_DEBIT_CREDIT -> {
                                ColumnIndexSelector(
                                    label = "Debit Col",
                                    selectedIndex = columnMapping.debitIndex,
                                    onIndexSelected = {
                                        onMappingUpdated(
                                            columnMapping.copy(
                                                debitIndex = it
                                            )
                                        )
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                                ColumnIndexSelector(
                                    label = "Credit Col",
                                    selectedIndex = columnMapping.creditIndex,
                                    onIndexSelected = {
                                        onMappingUpdated(
                                            columnMapping.copy(
                                                creditIndex = it
                                            )
                                        )
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            StatementAmountMode.SINGLE_SIGNED_AMOUNT -> {
                                ColumnIndexSelector(
                                    label = "Amount Col",
                                    selectedIndex = columnMapping.debitIndex,
                                    onIndexSelected = {
                                        onMappingUpdated(
                                            columnMapping.copy(
                                                debitIndex = it,
                                                creditIndex = it
                                            )
                                        )
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            StatementAmountMode.AMOUNT_WITH_TYPE_COLUMN -> {
                                ColumnIndexSelector(
                                    label = "Amount Col",
                                    selectedIndex = columnMapping.debitIndex,
                                    onIndexSelected = {
                                        onMappingUpdated(
                                            columnMapping.copy(
                                                debitIndex = it,
                                                creditIndex = it
                                            )
                                        )
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                                ColumnIndexSelector(
                                    label = "Dr/Cr Type Col",
                                    selectedIndex = columnMapping.amountTypeIndex ?: 3,
                                    onIndexSelected = {
                                        onMappingUpdated(
                                            columnMapping.copy(
                                                amountTypeIndex = it
                                            )
                                        )
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }

                    var formatExpanded by remember { mutableStateOf(false) }
                    Text(
                        text = "Date Format",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = finColors.income
                    )
                    ExposedDropdownMenuBox(
                        expanded = formatExpanded,
                        onExpandedChange = { formatExpanded = !formatExpanded }
                    ) {
                        OutlinedTextField(
                            value = columnMapping.dateFormat,
                            onValueChange = {},
                            readOnly = true,
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = formatExpanded) },
                            modifier = Modifier
                                .menuAnchor(
                                    type = ExposedDropdownMenuAnchorType.PrimaryNotEditable,
                                    enabled = true
                                )
                                .fillMaxWidth()
                        )
                        ExposedDropdownMenu(
                            expanded = formatExpanded,
                            onDismissRequest = { formatExpanded = false }
                        ) {
                            supportedFormats.forEach { fmt ->
                                DropdownMenuItem(
                                    text = { Text(fmt) },
                                    onClick = {
                                        onMappingUpdated(columnMapping.copy(dateFormat = fmt))
                                        formatExpanded = false
                                    }
                                )
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(onClick = onBackClick, modifier = Modifier.weight(1f)) {
                    Text("Back")
                }
                Button(
                    onClick = onDryRunClick,
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                ) {
                    Text("Dry-Run Preview")
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ColumnIndexSelector(
    label: String,
    selectedIndex: Int,
    onIndexSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
    maxIndex: Int = 9
) {
    var expanded by remember { mutableStateOf(false) }
    Column(modifier = modifier) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        ExposedDropdownMenuBox(
            expanded = expanded,
            onExpandedChange = { expanded = !expanded }
        ) {
            OutlinedTextField(
                value = "#$selectedIndex",
                onValueChange = {},
                readOnly = true,
                modifier = Modifier
                    .menuAnchor(
                        type = ExposedDropdownMenuAnchorType.PrimaryNotEditable,
                        enabled = true
                    )
                    .fillMaxWidth()
            )
            ExposedDropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false }
            ) {
                (0..maxIndex).forEach { idx ->
                    DropdownMenuItem(
                        text = { Text("#$idx") },
                        onClick = {
                            onIndexSelected(idx)
                            expanded = false
                        }
                    )
                }
            }
        }
    }
}
