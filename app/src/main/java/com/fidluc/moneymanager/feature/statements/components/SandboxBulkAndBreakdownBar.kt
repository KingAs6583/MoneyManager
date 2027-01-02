package com.fidluc.moneymanager.feature.statements.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.core.data.portability.StatementCategoryMatcher
import com.fidluc.moneymanager.data.database.dao.StagedSandboxRowTuple
import com.fidluc.moneymanager.feature.statements.SandboxClassificationTarget
import kotlinx.collections.immutable.toImmutableList

/**
 * Slim contextual bar shown automatically whenever 1+ row checkboxes are checked.
 * Replaces the separate "Select" toggle chip.
 */
@Composable
internal fun SandboxMultiSelectActionCard(
    pagedRows: List<StagedSandboxRowTuple>,
    visibleStagedIds: List<Long>,
    selectedStagedIds: Set<Long>,
    isReadyMode: Boolean,
    onSelectAllVisible: (List<Long>) -> Unit,
    onClearBulkSelection: () -> Unit,
    onOpenClassifier: (SandboxClassificationTarget) -> Unit,
    onSecondaryAction: (List<Long>) -> Unit,
    modifier: Modifier = Modifier
) {
    if (selectedStagedIds.isEmpty()) return

    val (majorityExpense, suggestedKw) = remember(pagedRows, selectedStagedIds) {
        var debitCount = 0
        var selectedCount = 0
        var firstDesc = ""
        for (row in pagedRows) {
            if (row.id in selectedStagedIds) {
                if (selectedCount == 0) firstDesc = row.description
                selectedCount++
                if (row.debitAmount > 0.0 || row.creditAmount == 0.0) debitCount++
            }
        }
        val isMajExp = debitCount >= selectedCount / 2.0
        isMajExp to StatementCategoryMatcher.extractMerchantPattern(firstDesc)
    }

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${selectedStagedIds.size} selected",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold
                )
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(
                        onClick = { onSelectAllVisible(visibleStagedIds) },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                    ) {
                        Text("Select Visible (${visibleStagedIds.size})", fontSize = 11.sp)
                    }
                    TextButton(
                        onClick = onClearBulkSelection,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                    ) {
                        Text("Clear", fontSize = 11.sp)
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = {
                        onOpenClassifier(
                            SandboxClassificationTarget(
                                title = "${selectedStagedIds.size} Selected Rows",
                                subtitle = if (isReadyMode) {
                                    "Change category or transfer for selected rows"
                                } else {
                                    "Batch classify all selected transactions"
                                },
                                stagedIds = selectedStagedIds.toImmutableList(),
                                isExpense = majorityExpense,
                                suggestedKeyword = suggestedKw,
                                initialRememberRule = !isReadyMode
                            )
                        )
                    },
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = if (isReadyMode) "Re-classify (${selectedStagedIds.size})" else "Classify (${selectedStagedIds.size})",
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        softWrap = false
                    )
                }
                OutlinedButton(
                    onClick = { onSecondaryAction(selectedStagedIds.toList()) },
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    if (isReadyMode) {
                        Text(
                            "Uncategorize",
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            softWrap = false
                        )
                    } else {
                        Text(
                            "Ignore",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.error,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}
