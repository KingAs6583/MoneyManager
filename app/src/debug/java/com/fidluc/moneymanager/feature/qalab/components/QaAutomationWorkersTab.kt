package com.fidluc.moneymanager.feature.qalab.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.core.ui.components.MoneyManagerDatePickerDialog
import com.fidluc.moneymanager.core.ui.components.SettingsGroup
import com.fidluc.moneymanager.feature.qalab.QaWorkerTarget
import com.fidluc.moneymanager.feature.qalab.WorkerRunLogEntry
import com.fidluc.moneymanager.feature.qalab.WorkerStatusUi
import com.fidluc.moneymanager.ui.theme.financialColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

private fun formatRunTimestamp(epochMs: Long): String =
    SimpleDateFormat("dd MMM HH:mm:ss", Locale.US).format(Date(epochMs))

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun QaAutomationWorkersTab(
    isBusy: Boolean,
    localWorkerStatus: WorkerStatusUi,
    driveWorkerStatus: WorkerStatusUi,
    taxWorkerStatus: WorkerStatusUi,
    workerRunLog: List<WorkerRunLogEntry>,
    hasNotificationPermission: Boolean,
    bottomPadding: Dp = 0.dp,
    onSimulateTimeJump: (days: Int, runCatchUp: Boolean) -> Unit,
    onRunCatchUp: () -> Unit,
    onRunWorker: (target: QaWorkerTarget, forceTest: Boolean, bypassConstraints: Boolean, simulateFailure: Boolean) -> Unit,
    onCancelWorkerTest: (QaWorkerTarget) -> Unit,
    onCancelWorkerPeriodic: (QaWorkerTarget) -> Unit,
    onClearWorkerLog: () -> Unit,
    onRefreshNotificationPermission: () -> Unit,
    onSendTestNotification: () -> Unit,
    modifier: Modifier = Modifier
) {
    var runCatchUpAfterJump by remember { mutableStateOf(true) }
    var bypassConstraints by remember { mutableStateOf(true) }
    var simulateFailure by remember { mutableStateOf(false) }
    var showDatePicker by remember { mutableStateOf(false) }

    if (showDatePicker) {
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = System.currentTimeMillis() + TimeUnit.DAYS.toMillis(31)
        )
        MoneyManagerDatePickerDialog(
            state = pickerState,
            onConfirm = {
                pickerState.selectedDateMillis?.let { selected ->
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
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 16.dp,
            bottom = bottomPadding + 24.dp
        ),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = modifier.fillMaxSize()
    ) {
        item(key = "notifications_check_group") {
            QaNotificationsCard(
                hasNotificationPermission = hasNotificationPermission,
                onRefreshNotificationPermission = onRefreshNotificationPermission,
                onSendTestNotification = onSendTestNotification
            )
        }

        item(key = "workers_group") {
            SettingsGroup(title = "WorkManager Manual Test Console") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    WorkerToggleRow(
                        title = "Bypass Constraints (Immediate)",
                        subtitle = if (bypassConstraints) "Uses Constraints.NONE for manual runs" else "Uses production network/battery constraints",
                        checked = bypassConstraints,
                        onCheckedChange = { bypassConstraints = it }
                    )
                    WorkerToggleRow(
                        title = "Simulate Failure (Test Retry)",
                        subtitle = if (simulateFailure) "Runs debug test worker with Result.retry() -> FAILED" else "Runs real/force logic cleanly",
                        checked = simulateFailure,
                        onCheckedChange = { simulateFailure = it }
                    )
                    listOf(
                        QaWorkerTarget.LOCAL_BACKUP to localWorkerStatus,
                        QaWorkerTarget.DRIVE_BACKUP to driveWorkerStatus,
                        QaWorkerTarget.TAX_REMINDER to taxWorkerStatus
                    ).forEach { (target, status) ->
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant.copy(
                                alpha = 0.35f
                            )
                        )
                        WorkerInspectorRow(
                            target = target,
                            status = status,
                            onRunReal = {
                                onRunWorker(target, false, bypassConstraints, simulateFailure)
                            },
                            onForceTest = {
                                onRunWorker(target, true, bypassConstraints, simulateFailure)
                            },
                            onCancelTest = { onCancelWorkerTest(target) },
                            onCancelPeriodic = { onCancelWorkerPeriodic(target) }
                        )
                    }
                }
            }
        }

        if (workerRunLog.isNotEmpty()) {
            item(key = "worker_log_group") {
                SettingsGroup(title = "Recent Worker Runs (Last 10)") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            TextButton(onClick = onClearWorkerLog) {
                                Text("Clear Log", fontSize = 12.sp)
                            }
                        }
                        workerRunLog.forEachIndexed { idx, entry ->
                            if (idx > 0) {
                                HorizontalDivider(
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(
                                        alpha = 0.25f
                                    )
                                )
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "${entry.workerName} [${entry.mode}] • ${entry.state}" +
                                            (entry.durationMs?.let { " (${it}ms)" } ?: ""),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                // Includes HH:mm:ss clock time (Bug #4 fix).
                                Text(
                                    text = "${formatRunTimestamp(entry.timestampMs)} • ${entry.detail}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }

        item(key = "time_travel_group") {
            QaTimeTravelCard(
                isBusy = isBusy,
                runCatchUpAfterJump = runCatchUpAfterJump,
                onToggleRunCatchUp = { runCatchUpAfterJump = it },
                onSimulateTimeJump = { days -> onSimulateTimeJump(days, runCatchUpAfterJump) },
                onOpenDatePicker = { showDatePicker = true },
                onRunCatchUp = onRunCatchUp
            )
        }
    }
}

@Composable
private fun WorkerToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 8.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun WorkerInspectorRow(
    target: QaWorkerTarget,
    status: WorkerStatusUi,
    onRunReal: () -> Unit,
    onForceTest: () -> Unit,
    onCancelTest: () -> Unit,
    onCancelPeriodic: () -> Unit
) {
    val finColors = MaterialTheme.financialColors
    val defaultBadgeColor = MaterialTheme.colorScheme.onSurfaceVariant
    fun badgeColorFor(state: String) = when (state) {
        "SUCCEEDED", "ENQUEUED" -> finColors.income
        "RUNNING" -> finColors.walletBlue
        "FAILED", "BLOCKED" -> finColors.expense
        else -> defaultBadgeColor
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = target.displayName,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = badgeColorFor(status.stateLabel).copy(alpha = 0.14f)
            ) {
                Text(
                    text = "Periodic: ${status.stateLabel}",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = badgeColorFor(status.stateLabel),
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
            val modeSuffix =
                if (status.testModeLabel.isNotBlank()) " ${status.testModeLabel}" else ""
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = badgeColorFor(status.testStateLabel).copy(alpha = 0.14f)
            ) {
                Text(
                    text = "Run$modeSuffix: ${status.testStateLabel} (a${status.testRunAttemptCount})",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = badgeColorFor(status.testStateLabel),
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
        }
        if (status.lastOutputMessage.isNotBlank()) {
            val durSuffix = status.lastDurationMs?.let { " • ${it}ms" } ?: ""
            Text(
                text = "${status.lastOutputMessage}$durSuffix",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            OutlinedButton(
                onClick = onRunReal,
                shape = RoundedCornerShape(8.dp),
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
            ) {
                Text("Run Real", fontSize = 11.sp, maxLines = 1)
            }
            Button(
                onClick = onForceTest,
                shape = RoundedCornerShape(8.dp),
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
            ) {
                Text("Force Test", fontSize = 11.sp, maxLines = 1)
            }
        }
        // Explicit separate cancel actions for active manual run vs scheduled periodic work (Bug #5 fix).
        if (status.isTestActive || status.isScheduledOrRunning) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                OutlinedButton(
                    onClick = onCancelTest,
                    enabled = status.isTestActive,
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                ) {
                    Text("Cancel Test", fontSize = 11.sp, maxLines = 1)
                }
                OutlinedButton(
                    onClick = onCancelPeriodic,
                    enabled = status.isScheduledOrRunning,
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                ) {
                    Text("Cancel Sched", fontSize = 11.sp, maxLines = 1)
                }
            }
        }
    }
}
