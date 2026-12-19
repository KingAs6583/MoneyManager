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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
