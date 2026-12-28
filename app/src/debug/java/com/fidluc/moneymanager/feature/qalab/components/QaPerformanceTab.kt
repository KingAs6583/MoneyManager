package com.fidluc.moneymanager.feature.qalab.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import com.fidluc.moneymanager.core.ui.components.ConfirmationDialog
import com.fidluc.moneymanager.core.ui.components.SettingsGroup
import com.fidluc.moneymanager.core.ui.components.SettingsSwitchItem
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.feature.qalab.FrameMetricsSnapshot
import com.fidluc.moneymanager.feature.qalab.PerfBudgetStatus
import com.fidluc.moneymanager.feature.qalab.QaFrameMonitor
import com.fidluc.moneymanager.feature.qalab.QaPerformanceProfiler
import com.fidluc.moneymanager.feature.qalab.QueryBenchmarkResult
import com.fidluc.moneymanager.feature.qalab.StorageMemorySnapshot
import com.fidluc.moneymanager.ui.theme.financialColors
import java.util.Locale

@Composable
internal fun QaPerformanceTab(
    isBusy: Boolean,
    isStrictModeEnabled: Boolean,
    storageMemory: StorageMemorySnapshot,
    queryBenchmarks: List<QueryBenchmarkResult>,
    bottomPadding: Dp = 0.dp,
    onToggleStrictMode: (Boolean) -> Unit,
    onRefreshSnapshot: (triggerGc: Boolean) -> Unit,
    onRunQueryBenchmarks: () -> Unit,
    onSeedRegressionFixtures: () -> Unit,
    onClearRegressionFixtures: () -> Unit,
    modifier: Modifier = Modifier
) {
    val finColors = MaterialTheme.financialColors
    val formatter = LocalFinancialPrivacyFormatter.current

    var frameSnapshot by remember { mutableStateOf(FrameMetricsSnapshot()) }
    val frameMonitor = remember { QaFrameMonitor { frameSnapshot = it } }
    DisposableEffect(frameMonitor) {
        onDispose { frameMonitor.stop() }
    }

    var showSeedFixturesConfirm by remember { mutableStateOf(false) }
    var showClearFixturesConfirm by remember { mutableStateOf(false) }

    if (showSeedFixturesConfirm) {
        ConfirmationDialog(
            title = "Seed QA-REG: Fixtures?",
            message = "Inserts 5 clearly tagged 'QA-REG:' edge cases (Refund-Only, Bad-Debt, Zero-Limit CC, Equity/Crypto pair, 100.008% rules). Safe to remove later without affecting real data.",
            confirmButtonText = "Seed Fixtures",
            onConfirm = {
                onSeedRegressionFixtures()
                showSeedFixturesConfirm = false
            },
            onDismiss = { showSeedFixturesConfirm = false }
        )
    }

    if (showClearFixturesConfirm) {
        ConfirmationDialog(
            title = "Clean QA-REG: Fixtures Only?",
            message = "Deletes ONLY rows tagged with 'QA-REG:' / 'QA-REG-'. All user records remain untouched.",
            confirmButtonText = "Cleanup",
            isDestructive = true,
            onConfirm = {
                onClearRegressionFixtures()
                showClearFixturesConfirm = false
            },
            onDismiss = { showClearFixturesConfirm = false }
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
        item(key = "frame_strict_group") {
            SettingsGroup(title = "Frame Jank & StrictMode Monitor") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        PerfStatPill(
                            label = "Frames",
                            value = formatter.formatCount(frameSnapshot.totalFrames),
                            modifier = Modifier.weight(1f)
                        )
                        PerfStatPill(
                            label = "Jank >16ms",
                            value = formatter.formatCount(frameSnapshot.jankyFrames),
                            accent = if (frameSnapshot.jankyFrames > 0) finColors.gold else finColors.income,
                            modifier = Modifier.weight(1f)
                        )
                        PerfStatPill(
                            label = "p95 / Max",
                            value = String.format(
                                Locale.US,
                                "%.0f/%.0f",
                                frameSnapshot.p95Ms,
                                frameSnapshot.maxMs
                            ),
                            accent = if (frameSnapshot.p95Ms > 16.7) finColors.expense else finColors.income,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                if (frameSnapshot.isMonitoring) frameMonitor.stop() else frameMonitor.start()
                            },
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                        ) {
                            Text(
                                text = if (frameSnapshot.isMonitoring) "Stop Sampler" else "Start Frame Sampler",
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                SettingsSwitchItem(
                    title = "Main-Thread StrictMode",
                    subtitle = "Logs disk reads/writes & network calls on UI thread",
                    checked = isStrictModeEnabled,
                    onCheckedChange = onToggleStrictMode,
                    icon = Icons.Default.Settings
                )
            }
        }

        item(key = "storage_heap_group") {
            SettingsGroup(title = "SQLite Storage & ART Heap") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StorageDiagRow(
                        "DB / WAL / SHM",
                        "${QaPerformanceProfiler.formatBytes(storageMemory.dbBytes)} / ${
                            QaPerformanceProfiler.formatBytes(storageMemory.walBytes)
                        } / ${QaPerformanceProfiler.formatBytes(storageMemory.shmBytes)}"
                    )
                    StorageDiagRow(
                        "Pages / Freelist",
                        "${formatter.formatCount(storageMemory.pageCount)} / ${
                            formatter.formatCount(
                                storageMemory.freelistCount
                            )
                        } (${storageMemory.pageSizeBytes}B, ${
                            storageMemory.journalMode.uppercase(
                                Locale.US
                            )
                        })"
                    )
                    StorageDiagRow(
                        "ART Heap",
                        String.format(
                            Locale.US,
                            "%.1f / %.1f MB",
                            storageMemory.heapUsedMb,
                            storageMemory.heapMaxMb
                        )
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { onRefreshSnapshot(false) },
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                        ) {
                            Text("Refresh", fontSize = 12.sp, maxLines = 1)
                        }
                        Button(
                            onClick = { onRefreshSnapshot(true) },
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                        ) {
                            Text("GC & Snapshot", fontSize = 12.sp, maxLines = 1)
                        }
                    }
                }
            }
        }

        item(key = "query_bench_header") {
            SettingsGroup(title = "Hot Query Timings & EXPLAIN QUERY PLAN") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Runs 7 representative ledger, analytics, FTS5, and bad-debt queries and flags unintended full-table SCAN steps.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(
                        onClick = onRunQueryBenchmarks,
                        enabled = !isBusy,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                    ) {
                        Text("Run Query Benchmarks & Plans", fontSize = 12.sp, maxLines = 1)
                    }
                }
            }
        }

        items(queryBenchmarks, key = { "qb_${it.name}" }) { item ->
            QueryBenchmarkCard(item = item)
        }

        item(key = "regression_fixtures_group") {
            QaRegressionFixturesCard(
                isBusy = isBusy,
                onRequestSeed = { showSeedFixturesConfirm = true },
                onRequestCleanup = { showClearFixturesConfirm = true }
            )
        }
    }
}

@Composable
private fun QueryBenchmarkCard(item: QueryBenchmarkResult) {
    val finColors = MaterialTheme.financialColors
    var expanded by remember { mutableStateOf(item.hasFullTableScan || item.budgetStatus == PerfBudgetStatus.SLOW) }
    val statusColor = when (item.budgetStatus) {
        PerfBudgetStatus.GOOD -> finColors.income
        PerfBudgetStatus.WARN -> finColors.gold
        PerfBudgetStatus.SLOW -> finColors.expense
    }
    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            1.dp,
            if (item.hasFullTableScan) finColors.gold.copy(alpha = 0.5f)
            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { expanded = !expanded }
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = item.name,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp)
                )
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = statusColor.copy(alpha = 0.14f)
                ) {
                    Text(
                        text = if (item.elapsedMs < 0) "ERR" else String.format(
                            Locale.US,
                            "%.2f ms",
                            item.elapsedMs
                        ),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = statusColor,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Rows: ${item.rowCount}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = if (item.hasFullTableScan) "Full SCAN detected (tap)" else "Indexed / OK (tap)",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Medium,
                    color = if (item.hasFullTableScan) finColors.gold else finColors.income
                )
            }
            if (expanded) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                item.planSteps.forEach { step ->
                    Text(
                        text = "• $step",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun PerfStatPill(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    accent: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurface
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontSize = 10.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun StorageDiagRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(end = 8.dp)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
