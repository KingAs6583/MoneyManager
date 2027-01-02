package com.fidluc.moneymanager.feature.statements.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.fidluc.moneymanager.core.ui.components.MoneyManagerDatePickerDefaults
import com.fidluc.moneymanager.core.utils.DateUtils
import com.fidluc.moneymanager.data.database.dao.SandboxAccountSummaryTuple
import com.fidluc.moneymanager.data.database.dao.SandboxCategoryBreakdownTuple
import com.fidluc.moneymanager.data.database.dao.StagedSandboxRowTuple
import com.fidluc.moneymanager.data.repository.StatementSandboxRepository
import kotlinx.collections.immutable.ImmutableList

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SandboxPreviewSheetsHost(
    showAccountFilterSheet: Boolean,
    showDateFilterSheet: Boolean,
    showCategoryFilterSheet: Boolean,
    showImportOptions: Boolean,
    showDateRangePicker: Boolean,
    accountSummaries: ImmutableList<SandboxAccountSummaryTuple>,
    selectedAccountFilterId: Long?,
    monthPills: ImmutableList<SandboxMonthQuickPill>,
    dateRangeStartMillis: Long?,
    dateRangeEndMillis: Long?,
    scopedMinTimestamp: Long?,
    scopedMaxTimestamp: Long?,
    isDateFiltered: Boolean,
    readyCategoryBreakdown: ImmutableList<SandboxCategoryBreakdownTuple>,
    readyCategoryFilterId: Long?,
    scopedReadyCount: Int,
    ledgerTitleMode: StatementSandboxRepository.LedgerTitleMode,
    includeRawInNotesForClassified: Boolean,
    includeRawInNotesForUncategorized: Boolean,
    pagedRows: ImmutableList<StagedSandboxRowTuple>,
    onSelectAccountFilter: (Long?) -> Unit,
    onDateRangeChange: (startMillis: Long?, endMillis: Long?) -> Unit,
    onClearDateRange: () -> Unit,
    onSelectReadyCategoryFilter: (Long?) -> Unit,
    onSetLedgerTitleMode: (StatementSandboxRepository.LedgerTitleMode) -> Unit,
    onToggleIncludeRawInNotesDefault: (isClassifiedTab: Boolean) -> Unit,
    onToggleImportOptions: () -> Unit,
    onOpenDateRangePicker: () -> Unit,
    onDismissAccountFilterSheet: () -> Unit,
    onDismissDateFilterSheet: () -> Unit,
    onDismissCategoryFilterSheet: () -> Unit,
    onDismissDateRangePicker: () -> Unit
) {
    if (showAccountFilterSheet) {
        SandboxAccountFilterSheet(
            accountSummaries = accountSummaries,
            selectedAccountFilterId = selectedAccountFilterId,
            onSelectAccount = onSelectAccountFilter,
            onDismiss = onDismissAccountFilterSheet
        )
    }

    if (showDateFilterSheet) {
        SandboxDateFilterSheet(
            monthPills = monthPills,
            dateRangeStartMillis = dateRangeStartMillis,
            dateRangeEndMillis = dateRangeEndMillis,
            onSelectDateRange = onDateRangeChange,
            onClearDateRange = onClearDateRange,
            onOpenCustomRangePicker = onOpenDateRangePicker,
            onDismiss = onDismissDateFilterSheet
        )
    }

    if (showCategoryFilterSheet) {
        SandboxCategoryBreakdownSheet(
            categories = readyCategoryBreakdown,
            selectedCategoryId = readyCategoryFilterId,
            scopedReadyCount = scopedReadyCount,
            onSelectCategory = onSelectReadyCategoryFilter,
            onDismiss = onDismissCategoryFilterSheet
        )
    }

    if (showImportOptions) {
        SandboxImportConfigSheet(
            ledgerTitleMode = ledgerTitleMode,
            includeRawInNotesForClassified = includeRawInNotesForClassified,
            includeRawInNotesForUncategorized = includeRawInNotesForUncategorized,
            stagedRows = pagedRows,
            onSetLedgerTitleMode = onSetLedgerTitleMode,
            onToggleIncludeRawInNotesDefault = onToggleIncludeRawInNotesDefault,
            onDismiss = onToggleImportOptions
        )
    }

    if (showDateRangePicker && scopedMinTimestamp != null && scopedMaxTimestamp != null) {
        val initialStartUtc = remember(dateRangeStartMillis, scopedMinTimestamp) {
            DateUtils.localMillisToUtcPickerMillis(dateRangeStartMillis ?: scopedMinTimestamp)
        }
        val initialEndUtc = remember(dateRangeEndMillis, scopedMaxTimestamp) {
            DateUtils.localMillisToUtcPickerMillis(dateRangeEndMillis ?: scopedMaxTimestamp)
        }
        val pickerState = rememberDateRangePickerState(
            initialSelectedStartDateMillis = initialStartUtc,
            initialSelectedEndDateMillis = initialEndUtc
        )
        DatePickerDialog(
            onDismissRequest = onDismissDateRangePicker,
            shape = MoneyManagerDatePickerDefaults.Shape,
            colors = MoneyManagerDatePickerDefaults.colors(),
            confirmButton = {
                TextButton(
                    onClick = {
                        val rawStart = pickerState.selectedStartDateMillis
                        val rawEnd = pickerState.selectedEndDateMillis
                        if (rawStart != null && rawEnd != null) {
                            onDateRangeChange(
                                DateUtils.utcPickerMillisToLocalStartOfDay(rawStart),
                                DateUtils.utcPickerMillisToLocalEndOfDay(rawEnd)
                            )
                        } else if (rawStart != null) {
                            onDateRangeChange(
                                DateUtils.utcPickerMillisToLocalStartOfDay(rawStart),
                                DateUtils.utcPickerMillisToLocalEndOfDay(rawStart)
                            )
                        }
                        onDismissDateRangePicker()
                    }
                ) {
                    Text(
                        text = "Apply",
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (isDateFiltered) {
                        TextButton(
                            onClick = {
                                onClearDateRange()
                                onDismissDateRangePicker()
                            }
                        ) {
                            Text(
                                text = "Reset",
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                    TextButton(onClick = onDismissDateRangePicker) {
                        Text(
                            text = "Cancel",
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        ) {
            DateRangePicker(
                state = pickerState,
                showModeToggle = true,
                colors = MoneyManagerDatePickerDefaults.colors(),
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}
