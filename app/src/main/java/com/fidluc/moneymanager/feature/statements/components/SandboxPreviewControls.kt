package com.fidluc.moneymanager.feature.statements.components

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.core.ui.icons.AccountBalance
import com.fidluc.moneymanager.core.ui.privacy.FinancialPrivacyFormatter
import com.fidluc.moneymanager.core.utils.FinancialMathUtils
import com.fidluc.moneymanager.data.database.dao.SandboxAccountSummaryTuple
import com.fidluc.moneymanager.data.database.dao.SandboxCategoryBreakdownTuple
import com.fidluc.moneymanager.data.database.dao.StagedSandboxRowTuple
import com.fidluc.moneymanager.feature.statements.SandboxClassificationTarget
import com.fidluc.moneymanager.feature.statements.SandboxRowFilter
import com.fidluc.moneymanager.ui.theme.financialColors
import kotlinx.collections.immutable.ImmutableList
import kotlin.math.abs

@Composable
internal fun SandboxCompactFilterRow(
    hasAccountSummaries: Boolean,
    selectedAccountSummary: SandboxAccountSummaryTuple?,
    allTotalCount: Int,
    showDateButton: Boolean,
    isDateFiltered: Boolean,
    dateFilterLabel: String,
    onOpenAccountSheet: () -> Unit,
    onOpenDateSheet: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (hasAccountSummaries) {
            val accLabel = selectedAccountSummary?.let {
                "${it.accountName} (${it.totalCount})"
            } ?: "All Accounts ($allTotalCount)"
            OutlinedButton(
                onClick = onOpenAccountSheet,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = Icons.Outlined.AccountBalance,
                    contentDescription = null,
                    modifier = Modifier.size(15.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = accLabel,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Icon(
                    imageVector = Icons.Default.KeyboardArrowDown,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
            }
        }

        if (showDateButton) {
            OutlinedButton(
                onClick = onOpenDateSheet,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                shape = RoundedCornerShape(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.DateRange,
                    contentDescription = null,
                    tint = if (isDateFiltered) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(15.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = dateFilterLabel,
                    fontSize = 12.sp,
                    fontWeight = if (isDateFiltered) FontWeight.Bold else FontWeight.SemiBold,
                    color = if (isDateFiltered) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
                Icon(
                    imageVector = Icons.Default.KeyboardArrowDown,
                    contentDescription = null,
                    tint = if (isDateFiltered) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
internal fun SandboxReadySearchAndFilterSection(
    searchQuery: String,
    readyCategoryBreakdown: ImmutableList<SandboxCategoryBreakdownTuple>,
    readyCategoryFilterId: Long?,
    selectedCategoryName: String?,
    hasActiveSelection: Boolean,
    pagedRows: ImmutableList<StagedSandboxRowTuple>,
    visibleStagedIds: List<Long>,
    selectedStagedIds: Set<Long>,
    onSearchQueryChange: (String) -> Unit,
    onOpenCategorySheet: () -> Unit,
    onSelectAllVisible: (List<Long>) -> Unit,
    onClearBulkSelection: () -> Unit,
    onOpenClassifier: (SandboxClassificationTarget) -> Unit,
    onUnclassifySelectedRows: (List<Long>) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(modifier = Modifier.weight(1f)) {
                CompactStatementSearchBar(
                    query = searchQuery,
                    onQueryChange = onSearchQueryChange,
                    placeholder = "Search ready rows..."
                )
            }
            if (readyCategoryBreakdown.isNotEmpty()) {
                FilterChip(
                    selected = readyCategoryFilterId != null,
                    onClick = onOpenCategorySheet,
                    label = {
                        Text(
                            text = selectedCategoryName
                                ?: "All Cats (${readyCategoryBreakdown.size})",
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    trailingIcon = {
                        Icon(
                            imageVector = Icons.Default.KeyboardArrowDown,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                )
            }
        }

        if (hasActiveSelection) {
            SandboxMultiSelectActionCard(
                pagedRows = pagedRows,
                visibleStagedIds = visibleStagedIds,
                selectedStagedIds = selectedStagedIds,
                isReadyMode = true,
                onSelectAllVisible = onSelectAllVisible,
                onClearBulkSelection = onClearBulkSelection,
                onOpenClassifier = onOpenClassifier,
                onSecondaryAction = onUnclassifySelectedRows
            )
        }
    }
}

@Composable
internal fun SandboxUncategorizedControlsSection(
    dupCount: Int,
    searchQuery: String,
    activeFilter: SandboxRowFilter,
    groupByCleanDescription: Boolean,
    hasActiveSelection: Boolean,
    pagedRows: ImmutableList<StagedSandboxRowTuple>,
    visibleStagedIds: List<Long>,
    selectedStagedIds: Set<Long>,
    onRemoveDuplicates: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onFilterSelected: (SandboxRowFilter) -> Unit,
    onToggleGroupByCleanDescription: () -> Unit,
    onRerunAutoMatch: () -> Unit,
    onSelectAllVisible: (List<Long>) -> Unit,
    onClearBulkSelection: () -> Unit,
    onOpenClassifier: (SandboxClassificationTarget) -> Unit,
    onDiscardSelectedRows: (List<Long>) -> Unit
) {
    val finColors = MaterialTheme.financialColors
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (dupCount > 0) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        finColors.gold.copy(alpha = 0.15f),
                        RoundedCornerShape(8.dp)
                    )
                    .padding(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            Icons.Default.Info,
                            contentDescription = null,
                            tint = finColors.onGoldContainer,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "$dupCount duplicate(s) flagged (exact/possible).",
                            style = MaterialTheme.typography.bodySmall,
                            color = finColors.onGoldContainer,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Surface(
                        onClick = onRemoveDuplicates,
                        shape = RoundedCornerShape(6.dp),
                        color = finColors.goldContainer
                    ) {
                        Text(
                            text = "Remove Dups",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = finColors.onGoldContainer,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(
                                horizontal = 8.dp,
                                vertical = 4.dp
                            )
                        )
                    }
                }
            }
        }

        CompactStatementSearchBar(
            query = searchQuery,
            onQueryChange = onSearchQueryChange,
            placeholder = "Search narration, title, or amount..."
        )

        UncategorizedToolbarSection(
            activeFilter = activeFilter,
            groupByCleanDescription = groupByCleanDescription,
            onFilterSelected = onFilterSelected,
            onToggleGroupByCleanDescription = onToggleGroupByCleanDescription,
            onRerunAutoMatch = onRerunAutoMatch
        )

        if (hasActiveSelection) {
            SandboxMultiSelectActionCard(
                pagedRows = pagedRows,
                visibleStagedIds = visibleStagedIds,
                selectedStagedIds = selectedStagedIds,
                isReadyMode = false,
                onSelectAllVisible = onSelectAllVisible,
                onClearBulkSelection = onClearBulkSelection,
                onOpenClassifier = onOpenClassifier,
                onSecondaryAction = onDiscardSelectedRows
            )
        }
    }
}

@Composable
internal fun UncategorizedToolbarSection(
    activeFilter: SandboxRowFilter,
    groupByCleanDescription: Boolean,
    onFilterSelected: (SandboxRowFilter) -> Unit,
    onToggleGroupByCleanDescription: () -> Unit,
    onRerunAutoMatch: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val uncatFilters = remember {
            listOf(
                SandboxRowFilter.ALL to "All",
                SandboxRowFilter.DUPLICATES to "Dups",
                SandboxRowFilter.INFLOW to "Inflow",
                SandboxRowFilter.OUTFLOW to "Outflow"
            )
        }
        uncatFilters.forEach { (filter, label) ->
            FilterChip(
                selected = activeFilter == filter,
                onClick = { onFilterSelected(filter) },
                label = {
                    Text(
                        label,
                        fontSize = 11.sp,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            )
        }
        FilterChip(
            selected = groupByCleanDescription,
            onClick = onToggleGroupByCleanDescription,
            label = {
                Text(
                    "Group",
                    fontSize = 11.sp,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
        )
        TextButton(onClick = onRerunAutoMatch) {
            Text(
                "Re-run Rules",
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
internal fun SandboxReconciliationPanel(
    selectedAccountFilterId: Long?,
    statementClosingBalanceInput: String,
    targetAccountBalance: Double,
    scopedReadyInflow: Double,
    scopedReadyOutflow: Double,
    privacyFormatter: FinancialPrivacyFormatter,
    onClosingBalanceInputChange: (String) -> Unit
) {
    val finColors = MaterialTheme.financialColors
    if (selectedAccountFilterId == null) return
    val enteredClosing = remember(statementClosingBalanceInput) {
        FinancialMathUtils.parseDecimalInput(statementClosingBalanceInput)
            ?.takeIf { it.isFinite() }
    }
    val projectedBalance = targetAccountBalance + scopedReadyInflow - scopedReadyOutflow
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            OutlinedTextField(
                value = statementClosingBalanceInput,
                onValueChange = onClosingBalanceInputChange,
                label = { Text("Closing balance") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Projected (Ready): ${privacyFormatter.formatExact(projectedBalance)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (enteredClosing != null) {
                    val diff = enteredClosing - projectedBalance
                    val isReconciled = abs(diff) < 0.01
                    Text(
                        text = if (isReconciled) "Reconciled" else "Diff: ${
                            privacyFormatter.formatExact(diff)
                        }",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (isReconciled) finColors.income else finColors.gold
                    )
                }
            }
        }
    }
}
