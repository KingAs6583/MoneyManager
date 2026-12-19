package com.fidluc.moneymanager.feature.qalab

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fidluc.moneymanager.core.ui.components.AppScreenContainer
import com.fidluc.moneymanager.core.ui.components.ConfirmationDialog
import com.fidluc.moneymanager.core.ui.components.DrilldownTopBar
import com.fidluc.moneymanager.core.ui.components.SettingsGroup
import com.fidluc.moneymanager.core.ui.components.SettingsNavigationItem
import com.fidluc.moneymanager.core.ui.components.SettingsSwitchItem
import com.fidluc.moneymanager.core.ui.icons.Storage
import com.fidluc.moneymanager.feature.qalab.components.DatabaseMetricsCard
import com.fidluc.moneymanager.feature.qalab.components.QaAuditResultCard
import com.fidluc.moneymanager.feature.qalab.components.QaAutomationWorkersTab
import com.fidluc.moneymanager.feature.qalab.components.QaGamificationLaunchpadTab
import com.fidluc.moneymanager.feature.qalab.components.SystemDiagnosticsCard
import com.fidluc.moneymanager.ui.theme.financialColors
import kotlinx.coroutines.launch

private val TEST_SETTINGS_TABS =
    listOf("Overview & DB", "Automation & Workers", "Gamification & Labs")

@OptIn(ExperimentalMaterial3Api::class)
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
    val controls by viewModel.qaControlsState.collectAsStateWithLifecycle()
    val auditResult by viewModel.auditResultState.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    val finColors = MaterialTheme.financialColors

    var showSeedConfirmDialog by remember { mutableStateOf(false) }
    var showResetConfirmDialog by remember { mutableStateOf(false) }
    var diagRefreshKey by remember { mutableIntStateOf(0) }

    val tabs = TEST_SETTINGS_TABS
    val pagerState = rememberPagerState(pageCount = { tabs.size })
    val coroutineScope = rememberCoroutineScope()

    LaunchedEffect(statusMessage) {
        statusMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusMessage()
        }
    }

    if (showSeedConfirmDialog) {
        ConfirmationDialog(
            title = "Seed Full Demo Ledger?",
            message = "Populates 3 months of balanced accounting data across all 19 tables for QA testing.",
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
            message = "Wipes all transactions and restores clean initial accounts & categories.",
            confirmButtonText = "Reset All",
            isDestructive = true,
            onConfirm = {
                viewModel.resetToCleanDefaults()
                showResetConfirmDialog = false
            },
            onDismiss = { showResetConfirmDialog = false }
        )
    }

    AppScreenContainer(
        isStandalone = true,
        topBar = {
            DrilldownTopBar(
                title = "Testing & QA Lab",
                subtitle = "Diagnostics, DB Audits & Workers",
                onNavigateBack = onNavigateBack,
                actions = {
                    IconButton(
                        onClick = {
                            diagRefreshKey++
                            viewModel.refreshStats()
                        },
                        enabled = !controls.isBusy
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Refresh metrics",
                            tint = finColors.income
                        )
                    }
                }
            )
        },
        snackbarHostState = snackbarHostState,
        modifier = modifier.fillMaxSize()
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = innerPadding.calculateTopPadding())
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                if (controls.isBusy) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }

                PrimaryTabRow(selectedTabIndex = pagerState.currentPage) {
                    tabs.forEachIndexed { index, title ->
                        Tab(
                            selected = pagerState.currentPage == index,
                            onClick = {
                                coroutineScope.launch { pagerState.animateScrollToPage(index) }
                            },
                            text = {
                                Text(
                                    text = title,
                                    fontWeight = if (pagerState.currentPage == index) FontWeight.Bold else FontWeight.Normal,
                                    maxLines = 1
                                )
                            }
                        )
                    }
                }

                HorizontalPager(
                    state = pagerState,
                    beyondViewportPageCount = 0,
                    modifier = Modifier.fillMaxSize()
                ) { page ->
                    when (page) {
                        0 -> LazyColumn(
                            contentPadding = PaddingValues(
                                start = 16.dp,
                                end = 16.dp,
                                top = 16.dp,
                                bottom = innerPadding.calculateBottomPadding() + 24.dp
                            ),
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            // 1. Diagnostics & System Info (Top)
                            item(key = "diagnostics_group") {
                                SettingsGroup(title = "Diagnostics & System Info") {
                                    SettingsSwitchItem(
                                        title = "Verbose App Console Logging",
                                        subtitle = "Enable AppLogger debug and verbose logs in logcat",
                                        checked = controls.isLoggingEnabled,
                                        onCheckedChange = { viewModel.toggleLogging(it) },
                                        icon = Icons.Default.Settings
                                    )
                                    SystemDiagnosticsCard(refreshKey = diagRefreshKey)
                                }
                            }

                            // 2. Live Database Metrics
                            item(key = "database_metrics_card") {
                                DatabaseMetricsCard(
                                    stats = stats,
                                    isBusy = controls.isBusy,
                                    onRefresh = {
                                        diagRefreshKey++
                                        viewModel.refreshStats()
                                    }
                                )
                            }

                            // 3. DB Integrity Audits & Operations
                            auditResult?.let { result ->
                                item(key = "audit_result_card") {
                                    QaAuditResultCard(result = result)
                                }
                            }

                            item(key = "database_operations_group") {
                                SettingsGroup(title = "DB Integrity Audits & Seeding") {
                                    SettingsNavigationItem(
                                        title = "Run Double-Entry Parity Audit",
                                        subtitle = "Verify SUM(DEBIT) == SUM(CREDIT) and 0 orphan legs",
                                        icon = Icons.Default.CheckCircle,
                                        onClick = { viewModel.runLedgerParityAudit() }
                                    )
                                    SettingsNavigationItem(
                                        title = "Run Liquid vs Envelope Pool Audit",
                                        subtitle = "Check Bank/Cash liquidity against virtual envelopes",
                                        icon = Icons.Default.CheckCircle,
                                        onClick = { viewModel.runEnvelopePoolAudit() }
                                    )
                                    SettingsNavigationItem(
                                        title = "Run updated_at Timestamp Audit",
                                        subtitle = "Verify all 13 mutable tables carry non-zero updated_at",
                                        icon = Icons.Default.CheckCircle,
                                        onClick = { viewModel.runUpdatedAtAudit() }
                                    )
                                    SettingsNavigationItem(
                                        title = "Run Sandbox & Category Hierarchy Audit",
                                        subtitle = "Check orphan staged rows, category parents & direct txns",
                                        icon = Icons.Default.CheckCircle,
                                        onClick = { viewModel.runSandboxAndCategoryAudit() }
                                    )
                                    SettingsNavigationItem(
                                        title = "Seed Full Demo Ledger",
                                        subtitle = "Populate 3 months of balanced accounting (19 entities)",
                                        icon = Icons.Filled.Storage,
                                        onClick = { showSeedConfirmDialog = true }
                                    )
                                    SettingsNavigationItem(
                                        title = "Seed 10,000 Stress Transactions",
                                        subtitle = "Populate 10,000 balanced journals (20,000 legs) for perf profiling",
                                        icon = Icons.Filled.Storage,
                                        onClick = { viewModel.seedStressTestData(count = 10_000) }
                                    )
                                    SettingsNavigationItem(
                                        title = "Optimize & Defragment (VACUUM)",
                                        subtitle = "Execute WAL checkpoint, ANALYZE, and rebuild storage",
                                        icon = Icons.Default.Refresh,
                                        onClick = { viewModel.optimizeDatabase() }
                                    )
                                    SettingsNavigationItem(
                                        title = "Reset to Production Defaults",
                                        subtitle = "Wipe all journals and restore clean defaults",
                                        icon = Icons.Default.Delete,
                                        onClick = { showResetConfirmDialog = true }
                                    )
                                }
                            }
                        }

                        1 -> {
                            val localWorker by viewModel.localWorkerStatus.collectAsStateWithLifecycle()
                            val driveWorker by viewModel.driveWorkerStatus.collectAsStateWithLifecycle()
                            QaAutomationWorkersTab(
                                isBusy = controls.isBusy,
                                localWorkerStatus = localWorker,
                                driveWorkerStatus = driveWorker,
                                onSimulateTimeJump = { days, runCatchUp ->
                                    viewModel.simulateTimeJump(days, runCatchUp)
                                },
                                onRunCatchUp = { viewModel.runStartupCatchUp() },
                                onRunLocalWorkerNow = { viewModel.runLocalBackupWorkerNow() },
                                onCancelLocalWorker = { viewModel.cancelLocalBackupWorker() },
                                onRunDriveWorkerNow = { viewModel.runDriveBackupWorkerNow() },
                                onCancelDriveWorker = { viewModel.cancelDriveBackupWorker() }
                            )
                        }

                        2 -> {
                            val gamification by viewModel.gamificationState.collectAsStateWithLifecycle()
                            QaGamificationLaunchpadTab(
                                gamification = gamification,
                                onSetStreakDays = { viewModel.setStreakDays(it) },
                                onUnlockAllBadges = { viewModel.unlockAllBadges() },
                                onResetAllMilestones = { viewModel.resetAllMilestones() },
                                onSetOnboardingCompleted = { viewModel.setOnboardingCompleted(it) },
                                onNavigateToTestLab = onNavigateToTestLab,
                                onNavigateToOnboarding = onNavigateToOnboarding,
                                onNavigateToCapitalLab = onNavigateToCapitalLab,
                                onNavigateToFinancialReports = onNavigateToFinancialReports,
                                onNavigateToStatementImport = onNavigateToStatementImport,
                                onNavigateToRecordTrade = onNavigateToRecordTrade,
                                onNavigateToTaxTemplateEditor = onNavigateToTaxTemplateEditor,
                                onNavigateToCreateAccount = onNavigateToCreateAccount,
                                onNavigateToCreateDebtLoan = onNavigateToCreateDebtLoan,
                                onNavigateToCreateAsset = onNavigateToCreateAsset
                            )
                        }
                    }
                }
            }
        }
    }
}
