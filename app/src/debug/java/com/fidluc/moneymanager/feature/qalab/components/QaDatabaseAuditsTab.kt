package com.fidluc.moneymanager.feature.qalab.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.core.ui.components.SettingsGroup
import com.fidluc.moneymanager.core.ui.components.SettingsNavigationItem
import com.fidluc.moneymanager.core.ui.components.SettingsSwitchItem
import com.fidluc.moneymanager.core.ui.icons.Storage
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.data.database.DatabaseStats
import com.fidluc.moneymanager.feature.qalab.QaAuditResult

private val STRESS_PRESETS = listOf(1_000, 10_000, 25_000, 50_000)

@Composable
internal fun QaDatabaseAuditsTab(
    stats: DatabaseStats,
    auditResults: List<QaAuditResult>,
    isBusy: Boolean,
    isLoggingEnabled: Boolean,
    selectedStressPreset: Int,
    diagRefreshKey: Int,
    bottomPadding: Dp,
    onToggleLogging: (Boolean) -> Unit,
    onRefreshStats: () -> Unit,
    onSelectStressPreset: (Int) -> Unit,
    onRunAllAudits: () -> Unit,
    onRunParityAudit: () -> Unit,
    onRunEnvelopeAudit: () -> Unit,
    onRunUpdatedAtAudit: () -> Unit,
    onRunSandboxAudit: () -> Unit,
    onRunPragmaAudit: () -> Unit,
    onRunBadDebtAudit: () -> Unit,
    onRequestSeedDemo: () -> Unit,
    onRequestSeedStress: () -> Unit,
    onOptimizeDatabase: () -> Unit,
    onRequestReset: () -> Unit,
    modifier: Modifier = Modifier
) {
    val formatter = LocalFinancialPrivacyFormatter.current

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
        item(key = "diagnostics_group") {
            SettingsGroup(title = "Diagnostics & System Info") {
                SettingsSwitchItem(
                    title = "Verbose App Console Logging",
                    subtitle = "Enable AppLogger debug and verbose logs in logcat",
                    checked = isLoggingEnabled,
                    onCheckedChange = onToggleLogging,
                    icon = Icons.Default.Settings
                )
                SystemDiagnosticsCard(refreshKey = diagRefreshKey)
            }
        }

        item(key = "database_metrics_card") {
            DatabaseMetricsCard(
                stats = stats,
                isBusy = isBusy,
                onRefresh = onRefreshStats
            )
        }

        items(
            items = auditResults,
            key = { "audit_${it.title}" },
            contentType = { "qa_audit_result" }
        ) { result ->
            QaAuditResultCard(result = result)
        }

        item(key = "database_operations_group") {
            SettingsGroup(title = "DB Integrity Audits & Seeding") {
                SettingsNavigationItem(
                    title = "Run All 6 Audits",
                    subtitle = "Parity, Envelope, updated_at, Sandbox, PRAGMA & Bad-Debt",
                    icon = Icons.Default.CheckCircle,
                    onClick = onRunAllAudits
                )
                SettingsNavigationItem(
                    title = "Run Double-Entry Parity Audit",
                    subtitle = "Verify SUM(DEBIT) == SUM(CREDIT) and 0 orphan legs",
                    icon = Icons.Default.CheckCircle,
                    onClick = onRunParityAudit
                )
                SettingsNavigationItem(
                    title = "Run Liquid vs Envelope Pool Audit",
                    subtitle = "Check Bank/Cash liquidity against virtual envelopes",
                    icon = Icons.Default.CheckCircle,
                    onClick = onRunEnvelopeAudit
                )
                SettingsNavigationItem(
                    title = "Run updated_at Timestamp Audit",
                    subtitle = "Verify all 12 mutable tables carry non-zero updated_at",
                    icon = Icons.Default.CheckCircle,
                    onClick = onRunUpdatedAtAudit
                )
                SettingsNavigationItem(
                    title = "Run Sandbox & Category Hierarchy Audit",
                    subtitle = "Check orphan staged rows, category parents & direct txns",
                    icon = Icons.Default.CheckCircle,
                    onClick = onRunSandboxAudit
                )
                SettingsNavigationItem(
                    title = "Run PRAGMA Integrity & FK Audit",
                    subtitle = "Execute SQLite integrity_check and foreign_key_check",
                    icon = Icons.Default.CheckCircle,
                    onClick = onRunPragmaAudit
                )
                SettingsNavigationItem(
                    title = "Run Bad-Debt & Asset Integrity Audit",
                    subtitle = "Check bad-debt balance parity, envelope & asset orphans",
                    icon = Icons.Default.CheckCircle,
                    onClick = onRunBadDebtAudit
                )
                SettingsNavigationItem(
                    title = "Seed Full Demo Ledger",
                    subtitle = "Populate balanced accounting across all 21 entities",
                    icon = Icons.Filled.Storage,
                    onClick = onRequestSeedDemo
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Stress Dataset Preset (Journals)",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        STRESS_PRESETS.forEach { preset ->
                            FilterChip(
                                selected = selectedStressPreset == preset,
                                onClick = { onSelectStressPreset(preset) },
                                label = {
                                    Text(
                                        text = "${preset / 1000}k",
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
                SettingsNavigationItem(
                    title = "Seed ${formatter.formatCount(selectedStressPreset)} Stress Transactions",
                    subtitle = "Idempotent append with elapsed ms & DB/WAL delta",
                    icon = Icons.Filled.Storage,
                    onClick = onRequestSeedStress
                )
                SettingsNavigationItem(
                    title = "Optimize & Defragment (VACUUM)",
                    subtitle = "Execute WAL checkpoint, ANALYZE, and rebuild storage",
                    icon = Icons.Default.Refresh,
                    onClick = onOptimizeDatabase
                )
                SettingsNavigationItem(
                    title = "Reset to Production Defaults",
                    subtitle = "Wipe all journals and restore clean defaults",
                    icon = Icons.Default.Delete,
                    onClick = onRequestReset
                )
            }
        }
    }
}
