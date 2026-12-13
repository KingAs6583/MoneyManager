package com.fidluc.moneymanager.feature.statements.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.core.data.portability.StatementCategoryMatcher
import com.fidluc.moneymanager.core.data.portability.StatementImportPreview
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.StagedDuplicateStatus
import com.fidluc.moneymanager.ui.theme.financialColors

/**
 * Step 3: Sandbox Review & Bulk Move with merchant grouping, duplicate badges, and pagination.
 */
@Composable
fun StatementPreviewCommitStep(
    preview: StatementImportPreview,
    expenseCategories: List<AccountEntity>,
    incomeCategories: List<AccountEntity>,
    onToggleRowIncluded: (Int) -> Unit,
    onOverrideRowCategory: (Int, Long?, String) -> Unit,
    onBackClick: () -> Unit,
    onCommitCategorizedClick: () -> Unit,
    onCommitAllClick: () -> Unit,
    modifier: Modifier = Modifier,
    assetAccounts: List<AccountEntity> = emptyList(),
    liabilityAccounts: List<AccountEntity> = emptyList(),
    fileName: String = "",
    showUncategorizedOnly: Boolean = false,
    useRawDescriptions: Boolean = false,
    onToggleUncategorizedOnly: () -> Unit = {},
    onToggleUseRawDescriptions: () -> Unit = {},
    onOverrideGroupCategory: (String, Long?, String, Boolean) -> Unit = { _, _, _, _ -> },
    onRemoveDuplicates: () -> Unit = {},
    onResetSandboxClick: () -> Unit = {},
    onCreateCategoryClick: (isExpense: Boolean, onCreated: (Long, String) -> Unit) -> Unit = { _, _ -> },
    onCreateAccountClick: (prefillName: String, onCreated: (Long, String) -> Unit) -> Unit = { _, _ -> }
) {
    val finColors = MaterialTheme.financialColors
    val privacyFormatter = LocalFinancialPrivacyFormatter.current
    val hasCommitRows = preview.validRows.any { it.isIncluded }
    val categorizedCount = preview.validRows.count {
        it.isIncluded && it.suggestedCategoryId != null && it.suggestedCategoryId > 0L
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "Sandbox Review & Bulk Move",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )

        if (fileName.isNotBlank()) {
            Text(
                text = "File: $fileName",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = "Selected Rows",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "${preview.newRowsCount}",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = if (hasCommitRows) finColors.income else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "Net Inflow",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "+${privacyFormatter.formatOverview(preview.totalInflow)}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = finColors.income
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "Net Outflow",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "-${privacyFormatter.formatOverview(preview.totalOutflow)}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = finColors.rose
                    )
                }
            }

            if (preview.duplicateCount > 0) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(finColors.gold.copy(alpha = 0.15f), RoundedCornerShape(8.dp))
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
                                tint = finColors.gold,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "${preview.duplicateCount} exact/possible duplicates flagged.",
                                style = MaterialTheme.typography.bodySmall,
                                color = finColors.gold,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = finColors.gold.copy(alpha = 0.25f),
                            modifier = Modifier.clickable { onRemoveDuplicates() }
                        ) {
                            Text(
                                text = "Remove Dups",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = finColors.gold,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }

            if (preview.validRows.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.3f),
                            RoundedCornerShape(8.dp)
                        )
                        .padding(12.dp)
                ) {
                    Text(
                        text = "No non-zero transactions detected. Review Amount Format, Header Row, or Column Mapping in Step 2.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            } else {
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))

                val groups = remember(preview.validRows, showUncategorizedOnly) {
                    preview.validRows.mapIndexed { idx, row -> IndexedStatementRow(idx, row) }
                        .filter { !showUncategorizedOnly || it.row.suggestedCategoryId == null }
                        .groupBy { item ->
                            val isExp = item.row.debitAmount > 0.0 || item.row.creditAmount == 0.0
                            StatementCategoryMatcher.extractMerchantPattern(item.row.description) to isExp
                        }
                        .map { (key, items) ->
                            val (pattern, isExp) = key
                            val total =
                                items.sumOf { if (isExp) it.row.debitAmount else it.row.creditAmount }
                            val first = items.first().row
                            val dupCount =
                                items.count { it.row.duplicateStatus != StagedDuplicateStatus.NONE }
                            SandboxMerchantGroup(
                                pattern = pattern.ifBlank { first.description.take(24) },
                                isExpense = isExp,
                                rows = items,
                                totalAmount = total,
                                categoryName = first.suggestedCategoryName.ifBlank { "Uncategorized" },
                                categoryId = first.suggestedCategoryId,
                                dupCount = dupCount
                            )
                        }
                }

                var visibleGroupLimit by remember(groups.size) { mutableIntStateOf(50) }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Grouped (${groups.size})",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.horizontalScroll(rememberScrollState())
                    ) {
                        FilterChip(
                            selected = showUncategorizedOnly,
                            onClick = onToggleUncategorizedOnly,
                            label = {
                                Text(
                                    "Uncategorized Only",
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        )
                        FilterChip(
                            selected = useRawDescriptions,
                            onClick = onToggleUseRawDescriptions,
                            label = {
                                Text(
                                    "Use Raw",
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        )
                    }
                }

                groups.take(visibleGroupLimit).forEach { group ->
                    if (group.rows.size == 1) {
                        val item = group.rows.first()
                        StatementPreviewRowItem(
                            row = item.row,
                            useRawDescriptions = useRawDescriptions,
                            categories = if (group.isExpense) expenseCategories else incomeCategories,
                            assetAccounts = assetAccounts,
                            liabilityAccounts = liabilityAccounts,
                            onToggleIncluded = { onToggleRowIncluded(item.index) },
                            onCategorySelected = { catId, catName ->
                                onOverrideRowCategory(item.index, catId, catName)
                            },
                            onCreateCategoryClick = {
                                onCreateCategoryClick(group.isExpense) { catId, catName ->
                                    onOverrideRowCategory(item.index, catId, catName)
                                }
                            },
                            onCreateAccountClick = onCreateAccountClick
                        )
                    } else {
                        SandboxMerchantGroupCard(
                            group = group,
                            useRawDescriptions = useRawDescriptions,
                            categories = if (group.isExpense) expenseCategories else incomeCategories,
                            assetAccounts = assetAccounts,
                            liabilityAccounts = liabilityAccounts,
                            onGroupCategorySelected = { catId, catName ->
                                onOverrideGroupCategory(
                                    group.pattern,
                                    catId,
                                    catName,
                                    group.isExpense
                                )
                            },
                            onToggleRowIncluded = onToggleRowIncluded,
                            onOverrideRowCategory = onOverrideRowCategory,
                            onCreateCategoryClick = {
                                onCreateCategoryClick(group.isExpense) { catId, catName ->
                                    onOverrideGroupCategory(
                                        group.pattern,
                                        catId,
                                        catName,
                                        group.isExpense
                                    )
                                }
                            },
                            onCreateAccountClick = onCreateAccountClick
                        )
                    }
                }

                if (groups.size > visibleGroupLimit) {
                    OutlinedButton(
                        onClick = { visibleGroupLimit += 50 },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Show More (${groups.size - visibleGroupLimit} remaining groups)")
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

        Button(
            onClick = onCommitCategorizedClick,
            enabled = categorizedCount > 0,
                modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
        ) {
            Text(
                "Move Categorized ($categorizedCount)",
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false
            )
            }
        OutlinedButton(
            onClick = onCommitAllClick,
            enabled = hasCommitRows,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Move All (${preview.newRowsCount})", maxLines = 1, softWrap = false)
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedButton(onClick = onBackClick) {
                Text("Back", maxLines = 1, softWrap = false)
            }
            TextButton(onClick = onResetSandboxClick) {
                Text(
                    "Reset Sandbox",
                    color = MaterialTheme.colorScheme.error,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}
