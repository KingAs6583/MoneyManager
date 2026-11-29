package com.fidluc.moneymanager.feature.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fidluc.moneymanager.core.achievements.AchievementBadge
import com.fidluc.moneymanager.core.ui.components.AppScreenContainer
import com.fidluc.moneymanager.core.ui.components.ConfirmationDialog
import com.fidluc.moneymanager.core.ui.components.DrilldownTopBar
import com.fidluc.moneymanager.core.ui.components.SettingsGroup
import com.fidluc.moneymanager.core.ui.components.SettingsNavigationItem
import com.fidluc.moneymanager.core.ui.components.SettingsSwitchItem
import com.fidluc.moneymanager.core.ui.icons.FileUpload
import com.fidluc.moneymanager.core.ui.icons.ReceiptLong
import com.fidluc.moneymanager.core.ui.icons.Schedule
import com.fidluc.moneymanager.core.ui.icons.Storage
import com.fidluc.moneymanager.core.ui.icons.Timeline
import com.fidluc.moneymanager.core.utils.screenListContentPadding
import com.fidluc.moneymanager.feature.settings.components.DatabaseMetricsCard
import com.fidluc.moneymanager.feature.settings.components.QaAuditResultCard
import com.fidluc.moneymanager.feature.settings.components.SystemDiagnosticsCard
import com.fidluc.moneymanager.ui.theme.financialColors

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TestSettingsScreen(
    viewModel: TestSettingsViewModel,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
    onNavigateToTestLab: () -> Unit = {},
    onNavigateToCapitalLab: () -> Unit = {},
    onNavigateToOnboarding: () -> Unit = {},
    onNavigateToFinancialReports: () -> Unit = {},
    onNavigateToStatementImport: () -> Unit = {},
    onNavigateToRecordTrade: () -> Unit = {},
    onNavigateToTaxTemplateEditor: () -> Unit = {},
    onNavigateToCreateAccount: () -> Unit = {},
    onNavigateToCreateDebtLoan: () -> Unit = {},
    onNavigateToCreateAsset: () -> Unit = {}
) {
    val stats by viewModel.statsState.collectAsStateWithLifecycle()
    val gamification by viewModel.gamificationState.collectAsStateWithLifecycle()
    val controls by viewModel.qaControlsState.collectAsStateWithLifecycle()
    val auditResult by viewModel.auditResultState.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    val finColors = MaterialTheme.financialColors

    var showSeedConfirmDialog by remember { mutableStateOf(false) }
    var showResetConfirmDialog by remember { mutableStateOf(false) }

    LaunchedEffect(statusMessage) {
        statusMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusMessage()
        }
    }

    AppScreenContainer(
        isStandalone = true,
        topBar = {
            DrilldownTopBar(
                title = "Testing & QA Lab",
                subtitle = "Diagnostics, Seeding & Audits",
                onNavigateBack = onNavigateBack,
                actions = {
                    IconButton(
                        onClick = { viewModel.refreshStats() },
                        enabled = !controls.isBusy
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Refresh database metrics",
                            tint = finColors.income
                        )
                    }
                }
            )
        },
        snackbarHostState = snackbarHostState,
        modifier = modifier.fillMaxSize()
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize()) {
            LazyColumn(
                contentPadding = screenListContentPadding(
                    hasFab = false,
                    top = innerPadding.calculateTopPadding() + 8.dp,
                    extraBottom = innerPadding.calculateBottomPadding()
                ),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                item(key = "qa_notice") {
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = finColors.gold.copy(alpha = 0.12f)),
                        border = BorderStroke(1.dp, finColors.gold.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text(
                                text = "DEBUG / QA ENVIRONMENT",
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = finColors.gold,
                                letterSpacing = 1.sp
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Seed ledgers, run double-entry & envelope audits, simulate catch-up time jumps, and launch QA flows.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                lineHeight = 16.sp
                            )
                        }
                    }
                }

                item(key = "database_metrics_card") {
                    DatabaseMetricsCard(
                        stats = stats,
                        isBusy = controls.isBusy,
                        onRefresh = { viewModel.refreshStats() }
                    )
                }

                auditResult?.let { result ->
                    item(key = "audit_result_card") {
                        QaAuditResultCard(result = result)
                    }
                }

                item(key = "database_operations_group") {
                    SettingsGroup(title = "Database Operations & Integrity Audits") {
                        SettingsNavigationItem(
                            title = "Run Double-Entry Parity Audit",
                            subtitle = "Verify SUM(DEBIT) == SUM(CREDIT) and 0 orphan ledger legs",
                            icon = Icons.Default.CheckCircle,
                            onClick = { viewModel.runLedgerParityAudit() }
                        )
                        SettingsNavigationItem(
                            title = "Run Liquid vs Envelope Pool Audit",
                            subtitle = "Check Bank/Cash liquidity against allocated virtual envelopes",
                            icon = Icons.Default.CheckCircle,
                            onClick = { viewModel.runEnvelopePoolAudit() }
                        )
                        SettingsNavigationItem(
                            title = "Seed Full Demo Ledger",
                            subtitle = "Populate 3 months of balanced accounting (30 journals, 19 entities)",
                            icon = Icons.Filled.Storage,
                            onClick = { showSeedConfirmDialog = true }
                        )
                        SettingsNavigationItem(
                            title = "Reset to Production Defaults",
                            subtitle = "Wipe all journals and restore initial clean accounts & categories",
                            icon = Icons.Default.Delete,
                            onClick = { showResetConfirmDialog = true }
                        )
                        SettingsNavigationItem(
                            title = "Optimize & Defragment (VACUUM)",
                            subtitle = "Execute WAL checkpoint, ANALYZE indexes, and rebuild storage",
                            icon = Icons.Default.Refresh,
                            onClick = { viewModel.optimizeDatabase() }
                        )
                    }
                }

                item(key = "gamification_simulator_group") {
                    SettingsGroup(title = "Gamification & Streak Simulator") {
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
                                Column {
                                    Text(
                                        text = "Current / Longest Streak",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = "${gamification.currentStreakDays}d / ${gamification.longestStreakDays}d",
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = finColors.income
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = "Unlocked Badges",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = "${gamification.unlockedBadgesCount} / ${AchievementBadge.entries.size}",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = finColors.gold
                                    )
                                }
                            }

                            var pendingBadgeConfirm by remember {
                                mutableStateOf<Pair<String, () -> Unit>?>(
                                    null
                                )
                            }
                            pendingBadgeConfirm?.let { (label, action) ->
                                ConfirmationDialog(
                                    title = "Confirm $label",
                                    message = "Reset milestone state ($label)?",
                                    confirmButtonText = "Confirm",
                                    isDestructive = true,
                                    onConfirm = {
                                        action()
                                        pendingBadgeConfirm = null
                                    },
                                    onDismiss = { pendingBadgeConfirm = null }
                                )
                            }

                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                listOf(
                                    1 to "1d",
                                    7 to "7d",
                                    30 to "30d",
                                    90 to "90d",
                                    180 to "180d",
                                    365 to "365d"
                                )
                                    .forEach { (days, label) ->
                                        OutlinedButton(
                                            onClick = { viewModel.setStreakDays(days) },
                                            contentPadding = PaddingValues(
                                                horizontal = 12.dp,
                                                vertical = 6.dp
                                            )
                                        ) {
                                            Text(label, fontSize = 12.sp)
                                        }
                                    }
                                OutlinedButton(
                                    onClick = {
                                        pendingBadgeConfirm =
                                            "Reset Streak" to { viewModel.setStreakDays(0) }
                                    },
                                    contentPadding = PaddingValues(
                                        horizontal = 12.dp,
                                        vertical = 6.dp
                                    )
                                ) {
                                    Text("0 (Reset)", fontSize = 12.sp)
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = { viewModel.unlockAllBadges() },
                                    modifier = Modifier.weight(1f),
                                    colors = ButtonDefaults.buttonColors(containerColor = finColors.gold)
                                ) {
                                    Icon(
                                        Icons.Filled.Star,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        "Unlock All",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                OutlinedButton(
                                    onClick = {
                                        pendingBadgeConfirm =
                                            "Reset Badges" to { viewModel.resetAllMilestones() }
                                    },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Reset Badges", fontSize = 12.sp)
                                }
                            }
                        }

                        SettingsNavigationItem(
                            title = "Particle & Animation Test Lab",
                            subtitle = "Test celebration popups and particle physics on click",
                            icon = Icons.Outlined.Star,
                            onClick = onNavigateToTestLab
                        )
                    }
                }

                item(key = "automation_lifecycle_group") {
                    SettingsGroup(title = "Automation, Time-Travel & Onboarding") {
                        SettingsNavigationItem(
                            title = "Simulate 1 Month Elapsed + Catch-Up",
                            subtitle = "Rewind catch-up timestamp 31 days & run SWEEP_TO_POOL + recurring",
                            icon = Icons.Filled.Schedule,
                            onClick = { viewModel.simulateMonthElapsedAndCatchUp() }
                        )
                        SettingsNavigationItem(
                            title = "Run Startup Catch-Up Engine",
                            subtitle = "Execute catch-up check for current timestamp",
                            icon = Icons.Default.PlayArrow,
                            onClick = { viewModel.runStartupCatchUp() }
                        )
                        SettingsSwitchItem(
                            title = "Onboarding Completed Flag",
                            subtitle = "Uncheck to restart into onboarding walkthrough",
                            checked = gamification.isOnboardingCompleted,
                            onCheckedChange = { viewModel.setOnboardingCompleted(it) },
                            icon = Icons.Default.Info
                        )
                        SettingsNavigationItem(
                            title = "Replay Onboarding Tour",
                            subtitle = "Launch the multi-step onboarding introduction",
                            icon = Icons.Default.PlayArrow,
                            onClick = onNavigateToOnboarding
                        )
                    }
                }

                item(key = "diagnostics_group") {
                    SettingsGroup(title = "Diagnostics & System Info") {
                        SettingsSwitchItem(
                            title = "Verbose App Console Logging",
                            subtitle = "Enable AppLogger debug and verbose logs in logcat",
                            checked = controls.isLoggingEnabled,
                            onCheckedChange = { viewModel.toggleLogging(it) },
                            icon = Icons.Default.Settings
                        )
                        SystemDiagnosticsCard()
                    }
                }

                item(key = "qa_launchpad_group") {
                    SettingsGroup(title = "QA Labs & Entry Flow Launchpad") {
                        SettingsNavigationItem(
                            title = "Capital & Equity Inspector",
                            subtitle = "Inspect Opening Balances Equity, Assets & STCG/LTCG",
                            icon = Icons.Filled.Storage,
                            onClick = onNavigateToCapitalLab
                        )
                        SettingsNavigationItem(
                            title = "Financial Reports (P&L / Balance Sheet)",
                            subtitle = "Verify formal accounting statements and PDF/CSV exports",
                            icon = Icons.Outlined.ReceiptLong,
                            onClick = onNavigateToFinancialReports
                        )
                        SettingsNavigationItem(
                            title = "Bank Statement Import Wizard",
                            subtitle = "Test CSV/OFX streaming parser and column mapping",
                            icon = Icons.Filled.FileUpload,
                            onClick = onNavigateToStatementImport
                        )
                        SettingsNavigationItem(
                            title = "Record Investment Trade Flow",
                            subtitle = "Test equity/MF/FD order entry and charges",
                            icon = Icons.Filled.Timeline,
                            onClick = onNavigateToRecordTrade
                        )
                        SettingsNavigationItem(
                            title = "Tax Profile & Slab Template Editor",
                            subtitle = "Test custom tax brackets and JSON profile builder",
                            icon = Icons.Outlined.ReceiptLong,
                            onClick = onNavigateToTaxTemplateEditor
                        )
                        SettingsNavigationItem(
                            title = "Create Account Flow",
                            subtitle = "Launch CreateAccountRoute directly",
                            icon = Icons.Default.Add,
                            onClick = onNavigateToCreateAccount
                        )
                        SettingsNavigationItem(
                            title = "Create Debt / Loan Flow",
                            subtitle = "Launch CreateDebtLoanRoute directly",
                            icon = Icons.Default.Add,
                            onClick = onNavigateToCreateDebtLoan
                        )
                        SettingsNavigationItem(
                            title = "Add Capitalized Asset Flow",
                            subtitle = "Launch AddCapitalizedAssetRoute directly",
                            icon = Icons.Default.Add,
                            onClick = onNavigateToCreateAsset
                        )
                    }
                }
            }

            if (controls.isBusy) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                )
            }
        }
    }

    if (showSeedConfirmDialog) {
        ConfirmationDialog(
            title = "Seed Full Demo Ledger?",
            message = "This will populate the database with a 3-month realistic financial ledger. Existing records are wiped.",
            confirmButtonText = "Seed Demo Data",
            onConfirm = {
                viewModel.seedFullDemoData()
                showSeedConfirmDialog = false
            },
            onDismiss = { showSeedConfirmDialog = false }
        )
    }

    if (showResetConfirmDialog) {
        ConfirmationDialog(
            title = "Reset to Production Defaults?",
            message = "This will wipe ALL transactions, trade histories, and envelopes, resetting the database to clean production defaults.",
            confirmButtonText = "Reset Database",
            isDestructive = true,
            onConfirm = {
                viewModel.resetToCleanDefaults()
                showResetConfirmDialog = false
            },
            onDismiss = { showResetConfirmDialog = false }
        )
    }
}
