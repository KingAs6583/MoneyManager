package com.fidluc.moneymanager.feature.settings

import android.os.Build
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
import androidx.compose.material3.Surface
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
import com.fidluc.moneymanager.BuildConfig
import com.fidluc.moneymanager.core.ui.components.AppScreenContainer
import com.fidluc.moneymanager.core.ui.components.ConfirmationDialog
import com.fidluc.moneymanager.core.ui.components.DrilldownTopBar
import com.fidluc.moneymanager.core.ui.components.SettingsGroup
import com.fidluc.moneymanager.core.ui.components.SettingsNavigationItem
import com.fidluc.moneymanager.core.ui.components.SettingsSwitchItem
import com.fidluc.moneymanager.core.ui.icons.Bookmark
import com.fidluc.moneymanager.core.ui.icons.Calculate
import com.fidluc.moneymanager.core.ui.icons.FormatListBulleted
import com.fidluc.moneymanager.core.ui.icons.ReceiptLong
import com.fidluc.moneymanager.core.ui.icons.Schedule
import com.fidluc.moneymanager.core.ui.icons.Storage
import com.fidluc.moneymanager.core.ui.icons.Timeline
import com.fidluc.moneymanager.core.utils.screenListContentPadding
import com.fidluc.moneymanager.data.database.DatabaseStats
import com.fidluc.moneymanager.ui.theme.financialColors

/**
 * Dedicated Developer, QA & Test Hub.
 * Consolidates all database seeding, reset workflows, streak simulators,
 * badge unlocks, lifecycle triggers, and diagnostics into a single debug screen.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TestSettingsScreen(
    viewModel: TestSettingsViewModel,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
    onNavigateToTestLab: () -> Unit = {},
    onNavigateToOnboarding: () -> Unit = {},
    onNavigateToAchievements: () -> Unit = {},
    onNavigateToDebtLoans: () -> Unit = {},
    onNavigateToCalculator: () -> Unit = {},
    onNavigateToTaxAndPnl: () -> Unit = {},
    onNavigateToTradingPnL: () -> Unit = {},
    onNavigateToDataPortability: () -> Unit = {},
    onNavigateToCreateAccount: () -> Unit = {},
    onNavigateToCreateDebtLoan: () -> Unit = {},
    onNavigateToCreateAsset: () -> Unit = {},
    onNavigateToScheduledRules: () -> Unit = {},
    onNavigateToSavedTemplates: () -> Unit = {},
    onNavigateToEnvelopeRules: () -> Unit = {}
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val finColors = MaterialTheme.financialColors

    var showSeedConfirmDialog by remember { mutableStateOf(false) }
    var showResetConfirmDialog by remember { mutableStateOf(false) }

    LaunchedEffect(uiState.statusMessage) {
        val msg = uiState.statusMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusMessage()
        }
    }

    AppScreenContainer(
        topBar = {
            DrilldownTopBar(
                title = "Testing & QA Lab",
                subtitle = "Diagnostics, Seeding & Simulations",
                onNavigateBack = onNavigateBack,
                actions = {
                    IconButton(
                        onClick = { viewModel.refreshStats() },
                        enabled = !uiState.isBusy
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
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            LazyColumn(
                contentPadding = screenListContentPadding(hasFab = false),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                // QA Environment Notice
                item(key = "qa_notice") {
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = finColors.gold.copy(alpha = 0.12f)
                        ),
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
                                text = "Centralized test operations hub. Alter local database ledger states, simulate gamification variables, trigger catch-up workers, and inspect diagnostic metadata.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                lineHeight = 16.sp
                            )
                        }
                    }
                }

                // Section 1: Live Database Health & Metrics Card
                item(key = "database_metrics_card") {
                    DatabaseMetricsCard(
                        stats = uiState.stats,
                        isBusy = uiState.isBusy,
                        onRefresh = { viewModel.refreshStats() }
                    )
                }

                // Section 2: Database Operations & Seeding
                item(key = "database_operations_group") {
                    SettingsGroup(title = "Database Operations & Seeder") {
                        SettingsNavigationItem(
                            title = "Seed Full Demo Ledger",
                            subtitle = "Populate 3 months of balanced double-entry accounting (30 journals, 18 entities)",
                            icon = Icons.Filled.Storage,
                            onClick = { showSeedConfirmDialog = true }
                        )

                        SettingsNavigationItem(
                            title = "Reset to Production Defaults",
                            subtitle = "Wipe all transaction journals and restore initial clean accounts & categories",
                            icon = Icons.Default.Delete,
                            onClick = { showResetConfirmDialog = true }
                        )

                        SettingsNavigationItem(
                            title = "Optimize & Defragment (VACUUM)",
                            subtitle = "Execute WAL checkpoint, ANALYZE indexes, and rebuild database storage",
                            icon = Icons.Default.Refresh,
                            onClick = { viewModel.optimizeDatabase() }
                        )
                    }
                }

                // Section 3: Gamification & Streak Simulator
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
                                        text = "Current Streak",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = "${uiState.currentStreakDays} Days",
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = finColors.income
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = "Longest Streak",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = "${uiState.longestStreakDays} Days",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = "Unlocked Badges",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = "${uiState.unlockedBadgesCount} / 8",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = finColors.gold
                                    )
                                }
                            }

                            Text(
                                text = "Simulate Streak Milestones:",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { viewModel.setStreakDays(0) },
                                    contentPadding = PaddingValues(
                                        horizontal = 12.dp,
                                        vertical = 6.dp
                                    )
                                ) {
                                    Text("0 (Reset)", fontSize = 12.sp)
                                }
                                OutlinedButton(
                                    onClick = { viewModel.setStreakDays(1) },
                                    contentPadding = PaddingValues(
                                        horizontal = 12.dp,
                                        vertical = 6.dp
                                    )
                                ) {
                                    Text("1 Day", fontSize = 12.sp)
                                }
                                OutlinedButton(
                                    onClick = { viewModel.setStreakDays(7) },
                                    contentPadding = PaddingValues(
                                        horizontal = 12.dp,
                                        vertical = 6.dp
                                    )
                                ) {
                                    Text("7 Days", fontSize = 12.sp)
                                }
                                OutlinedButton(
                                    onClick = { viewModel.setStreakDays(30) },
                                    contentPadding = PaddingValues(
                                        horizontal = 12.dp,
                                        vertical = 6.dp
                                    )
                                ) {
                                    Text("30d (Bronze)", fontSize = 12.sp)
                                }
                                OutlinedButton(
                                    onClick = { viewModel.setStreakDays(90) },
                                    contentPadding = PaddingValues(
                                        horizontal = 12.dp,
                                        vertical = 6.dp
                                    )
                                ) {
                                    Text("90d (Silver)", fontSize = 12.sp)
                                }
                                OutlinedButton(
                                    onClick = { viewModel.setStreakDays(180) },
                                    contentPadding = PaddingValues(
                                        horizontal = 12.dp,
                                        vertical = 6.dp
                                    )
                                ) {
                                    Text("180d (Titan)", fontSize = 12.sp)
                                }
                                OutlinedButton(
                                    onClick = { viewModel.setStreakDays(365) },
                                    contentPadding = PaddingValues(
                                        horizontal = 12.dp,
                                        vertical = 6.dp
                                    )
                                ) {
                                    Text("365d (Gold)", fontSize = 12.sp)
                                }
                            }

                            Spacer(modifier = Modifier.height(4.dp))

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
                                    onClick = { viewModel.resetAllMilestones() },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Reset Badges", fontSize = 12.sp)
                                }
                            }
                        }

                        SettingsNavigationItem(
                            title = "Open Particle & Animation Test Lab",
                            subtitle = "Test celebration popups and particle physics on click",
                            icon = Icons.Outlined.Star,
                            onClick = onNavigateToTestLab
                        )
                    }
                }

                // Section 4: Lifecycle & Onboarding Simulation
                item(key = "lifecycle_simulation_group") {
                    SettingsGroup(title = "App Lifecycle & Onboarding") {
                        SettingsSwitchItem(
                            title = "Onboarding Completed Flag",
                            subtitle = "When unchecked, app restarts directly into onboarding walkthrough",
                            checked = uiState.isOnboardingCompleted,
                            onCheckedChange = { viewModel.setOnboardingCompleted(it) },
                            icon = Icons.Default.Info
                        )

                        SettingsNavigationItem(
                            title = "Replay Onboarding Tour",
                            subtitle = "Immediately open the 4-step onboarding introduction",
                            icon = Icons.Default.PlayArrow,
                            onClick = onNavigateToOnboarding
                        )
                    }
                }

                // Section 5: Automation & Scheduled Tasks
                item(key = "automation_tasks_group") {
                    SettingsGroup(title = "Automation & Background Jobs") {
                        SettingsNavigationItem(
                            title = "Run Startup Catch-Up Engine",
                            subtitle = "Process overdue recurring transactions, envelope sweeps, and daily streaks",
                            icon = Icons.Filled.Schedule,
                            onClick = { viewModel.runStartupCatchUp() }
                        )
                    }
                }

                // Section 6: Diagnostics & Logging
                item(key = "diagnostics_group") {
                    SettingsGroup(title = "Diagnostics & System Info") {
                        SettingsSwitchItem(
                            title = "Verbose App Console Logging",
                            subtitle = "Enable AppLogger debug and verbose logs in logcat",
                            checked = uiState.isLoggingEnabled,
                            onCheckedChange = { viewModel.toggleLogging(it) },
                            icon = Icons.Default.Settings
                        )

                        SystemDiagnosticsCard()
                    }
                }

                // Section 7: Screen & Feature Navigation Launchpad
                item(key = "navigation_launchpad_group") {
                    SettingsGroup(title = "Screen & Feature Navigation Launchpad") {
                        Text(
                            text = "1-Tap direct navigation to verify screens, dialogs, and entry flows in isolation.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                        )

                        // Feature Hubs & Calculators
                        SettingsNavigationItem(
                            title = "Achievements Trophy Cabinet",
                            subtitle = "View badges, streaks, and milestone history",
                            icon = Icons.Default.Star,
                            onClick = onNavigateToAchievements
                        )

                        SettingsNavigationItem(
                            title = "Particle & Animation Test Lab",
                            subtitle = "Test celebration popups and particle physics on click",
                            icon = Icons.Outlined.Star,
                            onClick = onNavigateToTestLab
                        )

                        SettingsNavigationItem(
                            title = "Personal Lending & Debts Hub",
                            subtitle = "Track money lent to or borrowed from contacts",
                            icon = Icons.Default.Info,
                            onClick = onNavigateToDebtLoans
                        )

                        SettingsNavigationItem(
                            title = "Financial Calculator & GST",
                            subtitle = "Tape calculator with live GST & tax previews",
                            icon = Icons.Filled.Calculate,
                            onClick = onNavigateToCalculator
                        )

                        SettingsNavigationItem(
                            title = "Taxation & Profit/Loss (P&L)",
                            subtitle = "Regime comparison, capital gains & advance tax drilldown",
                            icon = Icons.Outlined.ReceiptLong,
                            onClick = onNavigateToTaxAndPnl
                        )

                        SettingsNavigationItem(
                            title = "Trading History & Contract Notes",
                            subtitle = "Realized P&L, contract notes, and trade logs",
                            icon = Icons.Filled.Timeline,
                            onClick = onNavigateToTradingPnL
                        )

                        // Creation & Entry Workflows
                        SettingsNavigationItem(
                            title = "Create Financial Account Flow",
                            subtitle = "Test Bank / Cash / Card creation form with pre-validation",
                            icon = Icons.Default.Add,
                            onClick = onNavigateToCreateAccount
                        )

                        SettingsNavigationItem(
                            title = "Create Debt / Loan Flow",
                            subtitle = "Test friend loan / debt creation with double-entry leg",
                            icon = Icons.Default.Add,
                            onClick = onNavigateToCreateDebtLoan
                        )

                        SettingsNavigationItem(
                            title = "Add Capitalized Asset Flow",
                            subtitle = "Test physical asset capitalization & depreciation schedule setup",
                            icon = Icons.Default.Add,
                            onClick = onNavigateToCreateAsset
                        )

                        SettingsNavigationItem(
                            title = "Replay Onboarding Walkthrough",
                            subtitle = "Directly launch the 4-step onboarding introduction",
                            icon = Icons.Default.PlayArrow,
                            onClick = onNavigateToOnboarding
                        )

                        // Data Management & Automation
                        SettingsNavigationItem(
                            title = "Data Management & Portability Hub",
                            subtitle = "Encrypted backups, CSV export, statement import wizard",
                            icon = Icons.Filled.Storage,
                            onClick = onNavigateToDataPortability
                        )

                        SettingsNavigationItem(
                            title = "Scheduled Transactions & Rules",
                            subtitle = "Automated salary, rent, and bill recurring schedules",
                            icon = Icons.Default.Refresh,
                            onClick = onNavigateToScheduledRules
                        )

                        SettingsNavigationItem(
                            title = "Transaction Templates",
                            subtitle = "1-tap quick entry vouchers",
                            icon = Icons.Filled.Bookmark,
                            onClick = onNavigateToSavedTemplates
                        )

                        SettingsNavigationItem(
                            title = "Envelope Allocation Rules",
                            subtitle = "Auto income percentage splits across budget envelopes",
                            icon = Icons.Outlined.FormatListBulleted,
                            onClick = onNavigateToEnvelopeRules
                        )
                    }
                }
            }

            if (uiState.isBusy) {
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
            message = "This will populate the database with a 3-month realistic financial ledger across all accounts, investments, envelopes, debts, and categories. Existing records are wiped to ensure clean double-entry balancing.",
            confirmButtonText = "Seed Demo Data",
            onConfirm = { viewModel.seedFullDemoData() },
            onDismiss = { showSeedConfirmDialog = false }
        )
    }

    if (showResetConfirmDialog) {
        ConfirmationDialog(
            title = "Reset to Production Defaults?",
            message = "This will wipe ALL transactions, trade histories, and envelopes, resetting the database to clean production defaults with 0 transactions. This action cannot be undone.",
            confirmButtonText = "Reset Database",
            onConfirm = { viewModel.resetToCleanDefaults() },
            onDismiss = { showResetConfirmDialog = false }
        )
    }
}

@Composable
private fun DatabaseMetricsCard(
    stats: DatabaseStats,
    isBusy: Boolean,
    onRefresh: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Filled.Storage,
                        contentDescription = null,
                        tint = MaterialTheme.financialColors.income,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "LIVE DATABASE METRICS",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp,
                        color = MaterialTheme.financialColors.income
                    )
                }
                IconButton(
                    onClick = onRefresh,
                    enabled = !isBusy,
                    modifier = Modifier.size(28.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = "Refresh stats",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(modifier = Modifier.fillMaxWidth()) {
                    MetricChip(
                        title = "Accounts",
                        value = stats.accountsCount.toString(),
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    MetricChip(
                        title = "Journals",
                        value = stats.journalEntriesCount.toString(),
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    MetricChip(
                        title = "Legs",
                        value = stats.ledgerLegsCount.toString(),
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(modifier = Modifier.fillMaxWidth()) {
                    MetricChip(
                        title = "Assets",
                        value = stats.assetHoldingsCount.toString(),
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    MetricChip(
                        title = "Positions",
                        value = stats.investmentPositionsCount.toString(),
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    MetricChip(
                        title = "Trades",
                        value = stats.investmentTradesCount.toString(),
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(modifier = Modifier.fillMaxWidth()) {
                    MetricChip(
                        title = "Envelopes",
                        value = stats.envelopesCount.toString(),
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    MetricChip(
                        title = "Debts/Loans",
                        value = stats.debtLoansCount.toString(),
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    MetricChip(
                        title = "Goals / Sched",
                        value = "${stats.goalsCount}/${stats.recurringCount}",
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun MetricChip(
    title: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = title,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 10.sp
            )
        }
    }
}

@Composable
private fun SystemDiagnosticsCard() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        DiagnosticRow(label = "Application ID", value = BuildConfig.APPLICATION_ID)
        DiagnosticRow(
            label = "Version",
            value = "${BuildConfig.VERSION_NAME} (code ${BuildConfig.VERSION_CODE})"
        )
        DiagnosticRow(label = "Build Type", value = BuildConfig.BUILD_TYPE)
        DiagnosticRow(
            label = "Android OS",
            value = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})"
        )
        DiagnosticRow(label = "Device", value = "${Build.MANUFACTURER} ${Build.MODEL}")
    }
}

@Composable
private fun DiagnosticRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
