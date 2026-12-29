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
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.core.data.portability.StatementAmountMode
import com.fidluc.moneymanager.core.data.portability.StatementColumnMapping
import com.fidluc.moneymanager.core.data.portability.StatementKind
import com.fidluc.moneymanager.ui.theme.financialColors

private val SUPPORTED_DATE_FORMATS = listOf(
    "dd/MM/yyyy",
    "dd.MM.yyyy",
    "yyyy-MM-dd",
    "MM/dd/yyyy",
    "dd-MMM-yyyy",
    "dd MMM yyyy",
    "dd-MM-yyyy"
)

/**
 * Step 2: Fallback category selection, amount mode, header row offset, and column index mapping.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatementColumnMappingStep(
    columnMapping: StatementColumnMapping,
    onMappingUpdated: (StatementColumnMapping) -> Unit,
    onBackClick: () -> Unit,
    onDryRunClick: () -> Unit,
    modifier: Modifier = Modifier,
    sampleRows: List<List<String>> = emptyList(),
    fileName: String = "",
    detectedFormat: String = "",
    onSheetSelected: (Int) -> Unit = {},
    onStatementKindSelected: (StatementKind) -> Unit = {},
    onToggleFlipSigns: (Boolean) -> Unit = {}
) {
    val finColors = MaterialTheme.financialColors
    val headerNames = remember(sampleRows, columnMapping.headerRowIndex) {
        sampleRows.getOrNull(columnMapping.headerRowIndex).orEmpty()
    }
    val sampleDataRow = remember(sampleRows, columnMapping.headerRowIndex) {
        sampleRows.drop(columnMapping.headerRowIndex + 1)
            .firstOrNull { row -> row.any { it.isNotBlank() } }
            .orEmpty()
    }
    val hasRequiredColumnConflict = remember(columnMapping) {
        val required = buildList {
            add(columnMapping.dateIndex)
            add(columnMapping.descIndex)
            add(columnMapping.debitIndex)
            when (columnMapping.amountMode) {
                StatementAmountMode.SPLIT_DEBIT_CREDIT -> add(columnMapping.creditIndex)
                StatementAmountMode.AMOUNT_WITH_TYPE_COLUMN -> columnMapping.amountTypeIndex?.let(::add)
                StatementAmountMode.SINGLE_SIGNED_AMOUNT -> Unit
            }
        }
        required.distinct().size != required.size
    }
    val hasReferenceConflict = remember(columnMapping) {
        val refIdx = columnMapping.referenceIndex ?: return@remember false
        val used = buildSet {
            add(columnMapping.dateIndex)
            add(columnMapping.descIndex)
            add(columnMapping.debitIndex)
            if (columnMapping.amountMode == StatementAmountMode.SPLIT_DEBIT_CREDIT) {
                add(columnMapping.creditIndex)
            }
            columnMapping.amountTypeIndex?.let(::add)
        }
        refIdx in used
    }
    val rowLabels = remember(sampleRows) {
        sampleRows.take(16).mapIndexed { idx, row ->
            val preview = row.filter { it.isNotBlank() }.take(3).joinToString(" · ")
            if (preview.isNotEmpty()) "Row #${idx + 1} · $preview" else "Row #${idx + 1}"
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "Confirm Header Mapping & Format",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
        ) {
            StatementKind.entries.forEach { kind ->
                FilterChip(
                    selected = columnMapping.statementKind == kind,
                    onClick = { onStatementKindSelected(kind) },
                    label = { Text(kind.label, maxLines = 1, softWrap = false) }
                )
            }
            FilterChip(
                selected = columnMapping.flipSigns,
                onClick = { onToggleFlipSigns(!columnMapping.flipSigns) },
                label = { Text("Flip +/-", maxLines = 1, softWrap = false) }
            )
        }
        if (columnMapping.statementKind == StatementKind.CREDIT_CARD) {
            Text(
                text = "Credit Card mode: Positive = Spend, Negative / Cr = Payment or Refund",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (fileName.isNotBlank()) {
            val badge = if (detectedFormat.isNotBlank()) "$fileName · $detectedFormat" else fileName
            Text(
                text = "File: $badge",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (columnMapping.sheetNames.size > 1) {
            Text(
                text = "Workbook Sheet",
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Bold
            )
            var sheetExpanded by remember { mutableStateOf(false) }
            val activeSheetName = columnMapping.sheetNames
                .getOrNull(columnMapping.selectedSheetIndex)
                ?: columnMapping.sheetNames.first()

            ExposedDropdownMenuBox(
                expanded = sheetExpanded,
                onExpandedChange = { sheetExpanded = !sheetExpanded }
            ) {
                OutlinedTextField(
                    value = activeSheetName,
                    onValueChange = {},
                    readOnly = true,
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = sheetExpanded) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .menuAnchor(
                            ExposedDropdownMenuAnchorType.PrimaryNotEditable,
                            enabled = true
                        ),
                    shape = RoundedCornerShape(12.dp)
                )
                ExposedDropdownMenu(
                    expanded = sheetExpanded,
                    onDismissRequest = { sheetExpanded = false }
                ) {
                    columnMapping.sheetNames.forEachIndexed { idx, name ->
                        DropdownMenuItem(
                            text = { Text(name) },
                            onClick = {
                                sheetExpanded = false
                                if (idx != columnMapping.selectedSheetIndex) {
                                    onSheetSelected(idx)
                                }
                            }
                        )
                    }
                }
            }
        }

        Text(
            text = "Unrecognized rows are marked Uncategorized in Sandbox.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        var showAmountFormatOverride by remember { mutableStateOf(false) }
        var modeExpanded by remember { mutableStateOf(false) }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Amount Format (Auto-detected)",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = columnMapping.amountMode.label,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            TextButton(onClick = { showAmountFormatOverride = !showAmountFormatOverride }) {
                Text(if (showAmountFormatOverride) "Done" else "Change")
            }
        }
        if (showAmountFormatOverride) {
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
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

        ColumnIndexSelector(
            label = "Header Row",
            selectedIndex = columnMapping.headerRowIndex,
            headerNames = rowLabels,
            maxIndex = maxOf(15, rowLabels.lastIndex),
            emptyPrefix = "Row",
            oneBasedDisplay = true,
            useDirectHeaderLabels = true,
            onIndexSelected = { onMappingUpdated(columnMapping.copy(headerRowIndex = it)) },
            modifier = Modifier.fillMaxWidth()
        )
        ColumnIndexSelector(
            label = "Date Column",
            selectedIndex = columnMapping.dateIndex,
            headerNames = headerNames,
            oneBasedDisplay = true,
            sampleValue = sampleDataRow.getOrNull(columnMapping.dateIndex),
            onIndexSelected = { onMappingUpdated(columnMapping.copy(dateIndex = it)) },
            modifier = Modifier.fillMaxWidth()
        )
        ColumnIndexSelector(
            label = "Description Column",
            selectedIndex = columnMapping.descIndex,
            headerNames = headerNames,
            oneBasedDisplay = true,
            sampleValue = sampleDataRow.getOrNull(columnMapping.descIndex),
            onIndexSelected = { onMappingUpdated(columnMapping.copy(descIndex = it)) },
            modifier = Modifier.fillMaxWidth()
        )
        OptionalColumnIndexSelector(
            label = "Reference / UTR Column (Optional)",
            selectedIndex = columnMapping.referenceIndex,
            headerNames = headerNames,
            noneLabel = "None (extract from narration)",
            sampleValue = columnMapping.referenceIndex?.let { sampleDataRow.getOrNull(it) },
            onIndexSelected = { onMappingUpdated(columnMapping.copy(referenceIndex = it)) },
            modifier = Modifier.fillMaxWidth()
        )
        if (hasReferenceConflict) {
            Text(
                text = "Reference column matches another mapped column. Pick a different column or choose None.",
                style = MaterialTheme.typography.labelSmall,
                color = finColors.gold
            )
        }

        when (columnMapping.amountMode) {
            StatementAmountMode.SPLIT_DEBIT_CREDIT -> {
                ColumnIndexSelector(
                    label = "Debit Column",
                    selectedIndex = columnMapping.debitIndex,
                    headerNames = headerNames,
                    oneBasedDisplay = true,
                    sampleValue = sampleDataRow.getOrNull(columnMapping.debitIndex),
                    onIndexSelected = { onMappingUpdated(columnMapping.copy(debitIndex = it)) },
                    modifier = Modifier.fillMaxWidth()
                )
                ColumnIndexSelector(
                    label = "Credit Column",
                    selectedIndex = columnMapping.creditIndex,
                    headerNames = headerNames,
                    oneBasedDisplay = true,
                    sampleValue = sampleDataRow.getOrNull(columnMapping.creditIndex),
                    onIndexSelected = { onMappingUpdated(columnMapping.copy(creditIndex = it)) },
                    modifier = Modifier.fillMaxWidth()
                )
            }

            StatementAmountMode.SINGLE_SIGNED_AMOUNT -> {
                ColumnIndexSelector(
                    label = "Amount Column",
                    selectedIndex = columnMapping.debitIndex,
                    headerNames = headerNames,
                    oneBasedDisplay = true,
                    sampleValue = sampleDataRow.getOrNull(columnMapping.debitIndex),
                    onIndexSelected = {
                        onMappingUpdated(
                            columnMapping.copy(debitIndex = it, creditIndex = it)
                        )
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }

            StatementAmountMode.AMOUNT_WITH_TYPE_COLUMN -> {
                ColumnIndexSelector(
                    label = "Amount Column",
                    selectedIndex = columnMapping.debitIndex,
                    headerNames = headerNames,
                    oneBasedDisplay = true,
                    sampleValue = sampleDataRow.getOrNull(columnMapping.debitIndex),
                    onIndexSelected = {
                        onMappingUpdated(
                            columnMapping.copy(debitIndex = it, creditIndex = it)
                        )
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                ColumnIndexSelector(
                    label = "Dr/Cr Type Column",
                    selectedIndex = columnMapping.amountTypeIndex ?: 3,
                    headerNames = headerNames,
                    oneBasedDisplay = true,
                    sampleValue = sampleDataRow.getOrNull(columnMapping.amountTypeIndex ?: 3),
                    onIndexSelected = { onMappingUpdated(columnMapping.copy(amountTypeIndex = it)) },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
        if (hasRequiredColumnConflict) {
            Text(
                text = "Two or more required columns (Date, Description, Amount, Dr/Cr) are mapped to the same column. Double-check before importing.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.error
            )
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
                SUPPORTED_DATE_FORMATS.forEach { fmt ->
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

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = onBackClick,
                modifier = Modifier.weight(0.38f)
            ) {
                Text("Back", maxLines = 1, softWrap = false)
            }
            Button(
                onClick = onDryRunClick,
                modifier = Modifier.weight(0.62f),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
            ) {
                Text("Dry-Run Preview", maxLines = 1, softWrap = false)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ColumnIndexSelector(
    label: String,
    selectedIndex: Int,
    headerNames: List<String>,
    onIndexSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
    maxIndex: Int = maxOf(9, headerNames.lastIndex),
    emptyPrefix: String = "Column",
    oneBasedDisplay: Boolean = false,
    useDirectHeaderLabels: Boolean = false,
    sampleValue: String? = null
) {
    var expanded by remember { mutableStateOf(false) }
    fun displayLabel(idx: Int): String {
        val displayNum = if (oneBasedDisplay) idx + 1 else idx
        val header = headerNames.getOrNull(idx)?.trim().orEmpty()
        return when {
            header.isNotEmpty() && useDirectHeaderLabels -> header
            header.isNotEmpty() -> "$header (#$displayNum)"
            else -> "$emptyPrefix #$displayNum"
        }
    }
    Column(modifier = modifier) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        ExposedDropdownMenuBox(
            expanded = expanded,
            onExpandedChange = { expanded = !expanded }
        ) {
            OutlinedTextField(
                value = displayLabel(selectedIndex),
                onValueChange = {},
                readOnly = true,
                singleLine = true,
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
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
                        text = {
                            Text(
                                displayLabel(idx),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        onClick = {
                            onIndexSelected(idx)
                            expanded = false
                        }
                    )
                }
            }
        }
        val cleanSample = sampleValue?.trim()
        if (!cleanSample.isNullOrEmpty()) {
            Text(
                text = "Sample: $cleanSample",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun OptionalColumnIndexSelector(
    label: String,
    selectedIndex: Int?,
    headerNames: List<String>,
    noneLabel: String,
    onIndexSelected: (Int?) -> Unit,
    modifier: Modifier = Modifier,
    maxIndex: Int = maxOf(9, headerNames.lastIndex),
    sampleValue: String? = null
) {
    var expanded by remember { mutableStateOf(false) }
    fun displayLabel(idx: Int?): String {
        if (idx == null) return noneLabel
        val displayNum = idx + 1
        val header = headerNames.getOrNull(idx)?.trim().orEmpty()
        return if (header.isNotEmpty()) "$header (#$displayNum)" else "Column #$displayNum"
    }
    Column(modifier = modifier) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        ExposedDropdownMenuBox(
            expanded = expanded,
            onExpandedChange = { expanded = !expanded }
        ) {
            OutlinedTextField(
                value = displayLabel(selectedIndex),
                onValueChange = {},
                readOnly = true,
                singleLine = true,
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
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
                DropdownMenuItem(
                    text = {
                        Text(
                            noneLabel,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    onClick = {
                        onIndexSelected(null)
                        expanded = false
                    }
                )
                (0..maxIndex).forEach { idx ->
                    DropdownMenuItem(
                        text = {
                            Text(
                                displayLabel(idx),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        onClick = {
                            onIndexSelected(idx)
                            expanded = false
                        }
                    )
                }
            }
        }
        val cleanSample = sampleValue?.trim()
        if (selectedIndex != null && !cleanSample.isNullOrEmpty()) {
            Text(
                text = "Sample: $cleanSample",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
