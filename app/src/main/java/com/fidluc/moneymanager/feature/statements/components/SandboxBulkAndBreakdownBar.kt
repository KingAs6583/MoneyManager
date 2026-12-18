package com.fidluc.moneymanager.feature.statements.components

import kotlinx.collections.immutable.toImmutableList

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.core.data.portability.StatementCategoryMatcher
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.data.database.dao.SandboxCategoryBreakdownTuple
import com.fidluc.moneymanager.data.database.dao.StagedSandboxRowTuple
import com.fidluc.moneymanager.feature.statements.SandboxClassificationTarget

@Composable
internal fun ReadyCategoryBreakdownCard(
    readyCategoryBreakdown: List<SandboxCategoryBreakdownTuple>,
    readyCategoryFilterId: Long?,
    scopedReadyCount: Int,
    onSelectReadyCategoryFilter: (Long?) -> Unit,
    modifier: Modifier = Modifier
) {
    val privacyFormatter = LocalFinancialPrivacyFormatter.current
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = "AUTO-CLASSIFIED BREAKDOWN (TAP TO FILTER)",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FilterChip(
                selected = readyCategoryFilterId == null,
                onClick = { onSelectReadyCategoryFilter(null) },
                label = {
                    Text(
                        "All ($scopedReadyCount)",
                        fontSize = 11.sp,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            )
            readyCategoryBreakdown.forEach { cat ->
                val totalAmt = cat.totalDebit + cat.totalCredit
                FilterChip(
                    selected = readyCategoryFilterId == cat.categoryId,
                    onClick = { onSelectReadyCategoryFilter(cat.categoryId) },
                    label = {
                        Text(
                            text = "${cat.categoryName} (${cat.rowCount}) · ${
                                privacyFormatter.formatOverview(
                                    totalAmt
                                )
                            }",
                            fontSize = 11.sp,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                )
            }
        }
    }
}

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
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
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
                    TextButton(onClick = { onSelectAllVisible(visibleStagedIds) }) {
                        Text("Select Visible (${visibleStagedIds.size})", fontSize = 11.sp)
                    }
                    TextButton(onClick = onClearBulkSelection) {
                        Text("Cancel", fontSize = 11.sp)
                    }
                }
            }
            if (selectedStagedIds.isNotEmpty()) {
                val (majorityExpense, suggestedKw) = remember(pagedRows, selectedStagedIds) {
                    val selectedRows = pagedRows.filter { it.id in selectedStagedIds }
                    val isMajExp = selectedRows.count {
                        it.debitAmount > 0.0 || it.creditAmount == 0.0
                    } >= selectedRows.size / 2.0
                    val firstDesc = selectedRows.firstOrNull()?.description.orEmpty()
                    isMajExp to StatementCategoryMatcher.extractMerchantPattern(firstDesc)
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
                                    suggestedKeyword = suggestedKw
                                )
                            )
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = if (isReadyMode) "Re-classify (${selectedStagedIds.size})" else "Classify (${selectedStagedIds.size})",
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                    OutlinedButton(
                        onClick = { onSecondaryAction(selectedStagedIds.toList()) }
                    ) {
                        if (isReadyMode) {
                            Text("Uncategorize", maxLines = 1, softWrap = false)
                        } else {
                            Text("Ignore", color = MaterialTheme.colorScheme.error, maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}
