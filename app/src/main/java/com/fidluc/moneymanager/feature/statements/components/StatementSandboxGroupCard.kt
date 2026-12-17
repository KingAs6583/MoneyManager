package com.fidluc.moneymanager.feature.statements.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.core.data.portability.ParsedStatementRow
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.data.database.entity.StagedDuplicateStatus
import com.fidluc.moneymanager.ui.theme.financialColors

internal data class IndexedStatementRow(
    val index: Int,
    val row: ParsedStatementRow
)

internal data class SandboxMerchantGroup(
    val pattern: String,
    val isExpense: Boolean,
    val rows: List<IndexedStatementRow>,
    val totalAmount: Double,
    val categoryName: String,
    val categoryId: Long?,
    val dupCount: Int,
    val linkedAssetId: Long? = null,
    val linkedAssetName: String = ""
)

@Composable
internal fun SandboxMerchantGroupCard(
    group: SandboxMerchantGroup,
    useRawDescriptions: Boolean = false,
    isMultiSelectMode: Boolean = false,
    selectedStagedIds: Set<Long> = emptySet(),
    onToggleBulkGroupSelect: (List<Long>) -> Unit = {},
    onToggleBulkRowSelect: (Long) -> Unit = {},
    onOpenGroupClassifier: () -> Unit,
    onToggleRowIncluded: (Int) -> Unit,
    onOpenRowClassifier: (IndexedStatementRow) -> Unit
) {
    val finColors = MaterialTheme.financialColors
    val privacyFormatter = LocalFinancialPrivacyFormatter.current
    var expanded by remember { mutableStateOf(false) }
    val groupStagedIds =
        remember(group.rows) { group.rows.map { it.row.stagedId }.filter { it > 0L } }
    val isGroupBulkChecked = remember(groupStagedIds, selectedStagedIds) {
        groupStagedIds.isNotEmpty() && groupStagedIds.all { it in selectedStagedIds }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .combinedClickable(
                    onClick = {
                        if (isMultiSelectMode) {
                            onToggleBulkGroupSelect(groupStagedIds)
                        } else {
                            expanded = !expanded
                        }
                    },
                    onLongClick = { onToggleBulkGroupSelect(groupStagedIds) }
                ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            if (isMultiSelectMode) {
                Checkbox(
                    checked = isGroupBulkChecked,
                    onCheckedChange = { onToggleBulkGroupSelect(groupStagedIds) },
                    modifier = Modifier.size(32.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp)
            ) {
                Text(
                    text = "${group.pattern.uppercase()} (${group.rows.size} txns)",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = if (group.categoryId == null) finColors.gold.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.clickable { onOpenGroupClassifier() }
                    ) {
                        Text(
                            text = "${group.categoryName} ▾",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (group.categoryId == null) finColors.gold else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    if (group.linkedAssetName.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                        ) {
                            Text(
                                text = "Service: ${group.linkedAssetName}",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    if (group.dupCount > 0) {
                        Text(
                            text = "${group.dupCount} dup",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = finColors.gold
                        )
                    }
                    Text(
                        text = if (expanded) "Hide" else "Expand",
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
            Text(
                text = "${if (group.isExpense) "-" else "+"}${privacyFormatter.formatExact(group.totalAmount)}",
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Bold,
                color = if (group.isExpense) finColors.rose else finColors.income,
                maxLines = 1,
                softWrap = false
            )
        }

        if (expanded) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.15f))
            group.rows.forEach { item ->
                StatementPreviewRowItem(
                    row = item.row,
                    useRawDescriptions = useRawDescriptions,
                    isMultiSelectMode = isMultiSelectMode,
                    isBulkSelected = item.row.stagedId in selectedStagedIds,
                    onToggleBulkSelect = { onToggleBulkRowSelect(item.row.stagedId) },
                    onToggleIncluded = { onToggleRowIncluded(item.index) },
                    onOpenClassifier = { onOpenRowClassifier(item) }
                )
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
    }
}

@Composable
internal fun StatementPreviewRowItem(
    row: ParsedStatementRow,
    useRawDescriptions: Boolean = false,
    isMultiSelectMode: Boolean = false,
    isBulkSelected: Boolean = false,
    onToggleBulkSelect: () -> Unit = {},
    onToggleIncluded: () -> Unit,
    onOpenClassifier: () -> Unit
) {
    val finColors = MaterialTheme.financialColors
    val privacyFormatter = LocalFinancialPrivacyFormatter.current

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = {
                    if (isMultiSelectMode) onToggleBulkSelect()
                    else onOpenClassifier()
                },
                onLongClick = onToggleBulkSelect
            )
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (isMultiSelectMode) {
            Checkbox(
                checked = isBulkSelected,
                onCheckedChange = { onToggleBulkSelect() },
                modifier = Modifier.size(32.dp)
            )
        } else {
            Checkbox(
                checked = row.isIncluded,
                onCheckedChange = { onToggleIncluded() },
                modifier = Modifier.size(32.dp)
            )
        }
        Spacer(modifier = Modifier.width(6.dp))

        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 8.dp)
        ) {
            Text(
                text = if (useRawDescriptions) row.rawDescription else row.description,
                style = MaterialTheme.typography.bodySmall,
                maxLines = if (useRawDescriptions) 2 else 1,
                overflow = TextOverflow.Ellipsis
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = row.formattedDate,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = if (row.suggestedCategoryId == null) finColors.gold.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.clickable { onOpenClassifier() }
                ) {
                    Text(
                        text = "${row.suggestedCategoryName.ifBlank { "Uncategorized" }} ▾",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (row.suggestedCategoryId == null) finColors.gold else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
                if (row.duplicateStatus != StagedDuplicateStatus.NONE) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = finColors.gold.copy(alpha = 0.22f)
                    ) {
                        Text(
                            text = if (row.duplicateStatus == StagedDuplicateStatus.EXACT_DUPLICATE) "EXACT DUP" else "SAME DATE+AMT",
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = finColors.gold,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                        )
                    }
                }
                if (row.linkedAssetName.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                    ) {
                        Text(
                            text = "Service: ${row.linkedAssetName}",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }
        }

        if (row.creditAmount > 0.0) {
            Text(
                text = "+${privacyFormatter.formatExact(row.creditAmount)}",
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Bold,
                color = finColors.income,
                maxLines = 1,
                softWrap = false
            )
        } else {
            Text(
                text = "-${privacyFormatter.formatExact(row.debitAmount)}",
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Bold,
                color = finColors.rose,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}
