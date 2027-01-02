package com.fidluc.moneymanager.feature.investments.capitalassets

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.core.ui.components.ConfirmationDialog
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.core.utils.DateUtils
import com.fidluc.moneymanager.data.database.entity.DepreciationScheduleEntity
import com.fidluc.moneymanager.data.database.model.EntryType
import com.fidluc.moneymanager.data.database.model.JournalWithLegs
import com.fidluc.moneymanager.ui.theme.financialColors
import com.fidluc.moneymanager.ui.theme.financialTypography

@Composable
internal fun AssetDepreciationScheduleTab(
    modifier: Modifier = Modifier,
    schedules: List<DepreciationScheduleEntity>,
    executedCount: Int,
    pendingDueSchedules: List<DepreciationScheduleEntity>,
    now: Long,
    accumulatedDeprec: Double,
    netBookValue: Double,
    dateFormatPattern: String,
    isDisposed: Boolean = false,
    isPosting: Boolean = false,
    usefulLifeMonths: Int? = null,
    onApproveSingle: (DepreciationScheduleEntity) -> Unit,
    onApproveAll: (List<DepreciationScheduleEntity>) -> Unit
) {
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors

    if (schedules.isEmpty()) {
        AssetEmptyTabState(
            title = if (isDisposed) "Asset Disposed" else "No Depreciation Schedule",
            message = if (isDisposed) {
                "Asset disposed: depreciation schedule has stopped. No further entries can be posted."
            } else {
                "This asset has no amortization schedule (e.g., Bullion/Gold, land, or non-depreciating assets)."
            },
            modifier = modifier
        )
        return
    }

    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item(key = "amortization_progress") {
            Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Amortization Progress",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (isDisposed) {
                                if (usefulLifeMonths != null && usefulLifeMonths > 0) {
                                    "Stopped · $executedCount of $usefulLifeMonths months"
                                } else {
                                    "Stopped ($executedCount executed)"
                                }
                            } else {
                                "$executedCount of ${schedules.size} months (${(executedCount * 100) / schedules.size}%)"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isDisposed) MaterialTheme.colorScheme.onSurfaceVariant else finColors.gold,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    val totalDenominator =
                        if (isDisposed && usefulLifeMonths != null && usefulLifeMonths > 0) {
                            usefulLifeMonths.toFloat()
                        } else {
                            schedules.size.toFloat()
                        }
                    val progressFraction =
                        if (isDisposed && (usefulLifeMonths == null || usefulLifeMonths <= 0)) {
                            0f
                        } else {
                            (executedCount.toFloat() / totalDenominator).coerceIn(0f, 1f)
                        }
                    LinearProgressIndicator(
                        progress = { progressFraction },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp),
                        color = if (isDisposed) MaterialTheme.colorScheme.onSurfaceVariant else finColors.gold,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        val totalDepDisplay = formatter.formatNegativeOverview(accumulatedDeprec)
                        Text(
                            text = "Total Depreciated: $totalDepDisplay",
                            style = MaterialTheme.typography.labelSmall,
                            color = finColors.expense,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Remaining Value: ${formatter.formatOverview(netBookValue)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        if (isDisposed) {
            item(key = "disposed_notice") {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Asset disposed: depreciation schedule has stopped. No further entries can be posted.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                    )
                }
            }
        }

        if (!isDisposed && pendingDueSchedules.size > 1) {
            item(key = "batch_depreciation_action") {
                var showBatchConfirmDialog by remember { mutableStateOf(false) }
                Button(
                    onClick = { showBatchConfirmDialog = true },
                    enabled = !isPosting,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Post All Due Periods (${pendingDueSchedules.size})",
                        fontWeight = FontWeight.Bold
                    )
                }
                if (showBatchConfirmDialog) {
                    ConfirmationDialog(
                        title = "Post All Due Depreciation",
                        message = "Post ${pendingDueSchedules.size} due non-cash depreciation entries to the ledger? If a Replacement Sinking Fund envelope is linked, it will earmark virtual cash without moving bank money (even if unallocated pool cash goes negative).",
                        confirmButtonText = "Post All (${pendingDueSchedules.size})",
                        onConfirm = {
                            showBatchConfirmDialog = false
                            onApproveAll(pendingDueSchedules)
                        },
                        onDismiss = { showBatchConfirmDialog = false }
                    )
                }
            }
        }

        items(
            items = schedules,
            key = { it.id },
            contentType = { "depreciation_schedule_row" }
        ) { schedule ->
            val isDue = !isDisposed && !schedule.isExecuted && schedule.periodTimestamp <= now
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = when {
                    schedule.isExecuted -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                    isDue -> finColors.gold.copy(alpha = 0.08f)
                    else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.15f)
                },
                border = if (isDue) BorderStroke(1.dp, finColors.gold.copy(alpha = 0.4f)) else null,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Month ${schedule.periodIndex}",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            ScheduleStatusBadge(
                                isExecuted = schedule.isExecuted,
                                isDue = isDue,
                                isDisposed = isDisposed
                            )
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = DateUtils.formatDate(
                                schedule.periodTimestamp,
                                dateFormatPattern
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Column(horizontalAlignment = Alignment.End) {
                        val schedAmountDisplay =
                            formatter.formatNegative(schedule.depreciationAmount)
                        Text(
                            text = schedAmountDisplay,
                            style = MaterialTheme.financialTypography.small,
                            fontWeight = FontWeight.Bold,
                            color = finColors.expense
                        )
                        if (isDue) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Button(
                                onClick = { onApproveSingle(schedule) },
                                enabled = !isPosting,
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                                shape = RoundedCornerShape(8.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                modifier = Modifier.heightIn(min = 32.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = "Approve",
                                    modifier = Modifier.size(13.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Approve", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                            }
                        } else {
                            Text(
                                text = "Book Value: ${formatter.format(schedule.bookValue)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 11.sp
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ScheduleStatusBadge(
    isExecuted: Boolean,
    isDue: Boolean,
    isDisposed: Boolean = false
) {
    val finColors = MaterialTheme.financialColors
    when {
        isExecuted -> Surface(
            shape = RoundedCornerShape(4.dp),
            color = finColors.income.copy(alpha = 0.15f)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = null,
                    tint = finColors.income,
                    modifier = Modifier.size(10.dp)
                )
                Text(
                    "Executed",
                    style = MaterialTheme.typography.labelSmall,
                    color = finColors.income,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        isDisposed -> Surface(
            shape = RoundedCornerShape(4.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
        ) {
            Text(
                text = "Stopped",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
            )
        }

        isDue -> Surface(
            shape = RoundedCornerShape(4.dp),
            color = finColors.gold.copy(alpha = 0.15f)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Warning,
                    contentDescription = null,
                    tint = finColors.gold,
                    modifier = Modifier.size(10.dp)
                )
                Text(
                    "Due",
                    style = MaterialTheme.typography.labelSmall,
                    color = finColors.gold,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        else -> Surface(
            shape = RoundedCornerShape(4.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
        ) {
            Text(
                text = "Upcoming",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 11.sp,
                modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
            )
        }
    }
}

@Composable
internal fun AssetMaintenanceTab(
    maintenanceHistory: List<JournalWithLegs>,
    lifetimeMaintenanceCost: Double,
    dateFormatPattern: String,
    onNavigateToTransactionDetail: (journalId: Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors

    if (maintenanceHistory.isEmpty()) {
        AssetEmptyTabState(
            title = "No Maintenance Records",
            message = "No repair, servicing, or upkeep transactions linked to this asset yet.",
            modifier = modifier
        )
        return
    }

    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item(key = "maintenance_header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "All Service & Repair Logs",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "Total: ${formatter.format(lifetimeMaintenanceCost)}",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = finColors.expense
                )
            }
        }

        items(
            items = maintenanceHistory,
            key = { it.journal.id },
            contentType = { "maintenance_log_row" }
        ) { tx ->
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                onClick = { onNavigateToTransactionDetail(tx.journal.id) },
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = tx.journal.description,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = formatter.titleMaxLines,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = DateUtils.formatDate(tx.journal.timestamp, dateFormatPattern),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = formatter.subtitleMaxLines,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    val debitAmount =
                        tx.legs.sumOf { if (it.entryType == EntryType.DEBIT) it.amount else 0.0 }
                    val debitDisplay = formatter.formatNegative(debitAmount)
                    Text(
                        text = debitDisplay,
                        style = MaterialTheme.financialTypography.small,
                        fontWeight = FontWeight.Bold,
                        color = finColors.expense
                    )
                }
            }
        }
    }
}

@Composable
private fun AssetEmptyTabState(
    title: String,
    message: String,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Info,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(36.dp)
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}
