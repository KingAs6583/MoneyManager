package com.fidluc.moneymanager.feature.qalab.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDatePickerState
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
import com.fidluc.moneymanager.core.ui.components.MoneyManagerDatePickerDialog
import com.fidluc.moneymanager.core.ui.components.SettingsGroup
import com.fidluc.moneymanager.core.ui.components.SettingsNavigationItem
import com.fidluc.moneymanager.feature.qalab.WorkerStatusUi
import com.fidluc.moneymanager.ui.theme.financialColors
import java.util.concurrent.TimeUnit

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun QaAutomationWorkersTab(
    isBusy: Boolean,
    localWorkerStatus: WorkerStatusUi,
    driveWorkerStatus: WorkerStatusUi,
    onSimulateTimeJump: (days: Int, runCatchUp: Boolean) -> Unit,
    onRunCatchUp: () -> Unit,
    onRunLocalWorkerNow: () -> Unit,
    onCancelLocalWorker: () -> Unit,
    onRunDriveWorkerNow: () -> Unit,
    onCancelDriveWorker: () -> Unit,
    modifier: Modifier = Modifier
) {
    var runCatchUpAfterJump by remember { mutableStateOf(true) }
    var showDatePicker by remember { mutableStateOf(false) }

    if (showDatePicker) {
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = System.currentTimeMillis() + TimeUnit.DAYS.toMillis(31)
        )
        MoneyManagerDatePickerDialog(
            state = pickerState,
            onConfirm = {
                val selected = pickerState.selectedDateMillis
                if (selected != null) {
                    val deltaDays = ((selected - System.currentTimeMillis()) / 86_400_000L)
                        .toInt()
                        .coerceAtLeast(1)
                    onSimulateTimeJump(deltaDays, runCatchUpAfterJump)
                }
                showDatePicker = false
            },
            onDismissRequest = { showDatePicker = false }
        )
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = modifier.fillMaxSize()
    ) {
        item(key = "time_travel_group") {
            SettingsGroup(title = "Time-Travel (Recurring & Depreciation)") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier
                            .weight(1f)
                            .padding(end = 8.dp)) {
                            Text(
                                text = "Run Catch-Up After Jump",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = if (runCatchUpAfterJump) {
                                    "Executes recurring & rollovers immediately"
                                } else {
                                    "Shifts due dates only (inspect pending in Wealth)"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = runCatchUpAfterJump,
                            onCheckedChange = { runCatchUpAfterJump = it }
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { onSimulateTimeJump(1, runCatchUpAfterJump) },
                            enabled = !isBusy,
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("+1d", fontSize = 12.sp, maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = { onSimulateTimeJump(7, runCatchUpAfterJump) },
                            enabled = !isBusy,
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("+7d", fontSize = 12.sp, maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = { onSimulateTimeJump(31, runCatchUpAfterJump) },
                            enabled = !isBusy,
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("+31d", fontSize = 12.sp, maxLines = 1)
                        }
                    }

                    SettingsNavigationItem(
                        title = "Pick Custom Target Date",
                        subtitle = "Jump to any future date to test due recurring & depreciation",
                        icon = Icons.Default.DateRange,
                        onClick = { if (!isBusy) showDatePicker = true }
                    )

                    SettingsNavigationItem(
                        title = "Run Startup Catch-Up Engine",
                        subtitle = "Execute catch-up check for current timestamp",
                        icon = Icons.Default.PlayArrow,
                        onClick = onRunCatchUp
                    )
                }
            }
        }

        item(key = "workers_group") {
            SettingsGroup(title = "WorkManager Background Workers") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    WorkerInspectorRow(
                        title = "LocalAutoBackupWorker",
                        status = localWorkerStatus,
                        onRunNow = onRunLocalWorkerNow,
                        onCancel = onCancelLocalWorker
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                    WorkerInspectorRow(
                        title = "GoogleDriveAutoBackupWorker",
                        status = driveWorkerStatus,
                        onRunNow = onRunDriveWorkerNow,
                        onCancel = onCancelDriveWorker
                    )
                }
            }
        }
    }
}

@Composable
private fun WorkerInspectorRow(
    title: String,
    status: WorkerStatusUi,
    onRunNow: () -> Unit,
    onCancel: () -> Unit
) {
    val finColors = MaterialTheme.financialColors
    val badgeColor = when (status.stateLabel) {
        "SUCCEEDED", "ENQUEUED" -> finColors.income
        "RUNNING" -> finColors.walletBlue
        "FAILED", "BLOCKED" -> finColors.expense
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp)
            )
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = badgeColor.copy(alpha = 0.14f)
            ) {
                Text(
                    text = status.stateLabel,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = badgeColor,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = onRunNow,
                shape = RoundedCornerShape(8.dp),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(36.dp)
            ) {
                Text("Run Now (Test)", fontSize = 12.sp, maxLines = 1)
            }
            OutlinedButton(
                onClick = onCancel,
                enabled = status.isScheduledOrRunning,
                shape = RoundedCornerShape(8.dp),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(36.dp)
            ) {
                Text("Cancel", fontSize = 12.sp, maxLines = 1)
            }
        }
    }
}
