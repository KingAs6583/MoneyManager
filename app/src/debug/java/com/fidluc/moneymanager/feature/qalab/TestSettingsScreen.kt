package com.fidluc.moneymanager.feature.qalab

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryScrollableTabRow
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fidluc.moneymanager.core.ui.components.AppScreenContainer
import com.fidluc.moneymanager.core.ui.components.ConfirmationDialog
import com.fidluc.moneymanager.core.ui.components.DrilldownTopBar
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.feature.qalab.components.QaAutomationWorkersTab
import com.fidluc.moneymanager.feature.qalab.components.QaDatabaseAuditsTab
import com.fidluc.moneymanager.feature.qalab.components.QaGamificationLaunchpadTab
import com.fidluc.moneymanager.feature.qalab.components.QaPerformanceTab
import com.fidluc.moneymanager.ui.theme.financialColors
import kotlinx.coroutines.launch

private val TEST_SETTINGS_TABS = listOf("DB & Audits", "Perf & Plans", "Workers", "Labs")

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
    onNavigateToCreateAsset: () -> Unit = {},
    onNavigateToTaxAndPnl: () -> Unit = {},
    onNavigateToEnvelopes: () -> Unit = {},
    onNavigateToSettings: () -> Unit = {}
) {
    val stats by viewModel.statsState.collectAsStateWithLifecycle()
    val controls by viewModel.qaControlsState.collectAsStateWithLifecycle()
    val auditResults by viewModel.auditResultsListState.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    val finColors = MaterialTheme.financialColors
    val formatter = LocalFinancialPrivacyFormatter.current

    var showSeedConfirmDialog by remember { mutableStateOf(false) }
    var pendingStressCount by remember { mutableStateOf<Int?>(null) }
    var selectedStressPreset by remember { mutableIntStateOf(10_000) }
    var showResetConfirmDialog by remember { mutableStateOf(false) }
    var diagRefreshKey by remember { mutableIntStateOf(0) }

    val pagerState = rememberPagerState(pageCount = { TEST_SETTINGS_TABS.size })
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
            message = "Populates balanced accounting data covering all 21 Room entities for QA testing.",
            confirmButtonText = "Seed Demo Data",
            onConfirm = {
                viewModel.seedFullDemoData()
                showSeedConfirmDialog = false
            },
            onDismiss = { showSeedConfirmDialog = false }
        )
    }

    pendingStressCount?.let { count ->
        ConfirmationDialog(
            title = "Seed ${formatter.formatCount(count)} Stress Transactions?",
            message = "Appends ${formatter.formatCount(count)} balanced journals (${
                formatter.formatCount(
                    count * 2
                )
            } legs + 500 staged rows) using safe dynamic IDs and reports elapsed time & DB/WAL growth.",
            confirmButtonText = "Seed Stress Data",
            onConfirm = {
                viewModel.seedStressTestData(count = count)
                pendingStressCount = null
            },
            onDismiss = { pendingStressCount = null }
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
                subtitle = "Diagnostics, Perf, Audits & Workers",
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

                PrimaryScrollableTabRow(
                    selectedTabIndex = pagerState.currentPage,
                    edgePadding = 16.dp
                ) {
                    TEST_SETTINGS_TABS.forEachIndexed { index, title ->
                        Tab(
                            selected = pagerState.currentPage == index,
                            onClick = {
                                coroutineScope.launch { pagerState.animateScrollToPage(index) }
                            },
                            text = {
                                Text(
                                    text = title,
                                    fontWeight = if (pagerState.currentPage == index) FontWeight.Bold else FontWeight.Normal,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    fontSize = 12.sp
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
                        0 -> QaDatabaseAuditsTab(
                            stats = stats,
                            auditResults = auditResults,
                            isBusy = controls.isBusy,
                            isLoggingEnabled = controls.isLoggingEnabled,
                            selectedStressPreset = selectedStressPreset,
                            diagRefreshKey = diagRefreshKey,
                            bottomPadding = innerPadding.calculateBottomPadding(),
                            onToggleLogging = { viewModel.toggleLogging(it) },
                            onRefreshStats = {
                                diagRefreshKey++
                                viewModel.refreshStats()
                            },
                            onSelectStressPreset = { selectedStressPreset = it },
                            onRunAllAudits = { viewModel.runAllAudits() },
                            onRunParityAudit = { viewModel.runLedgerParityAudit() },
                            onRunEnvelopeAudit = { viewModel.runEnvelopePoolAudit() },
                            onRunUpdatedAtAudit = { viewModel.runUpdatedAtAudit() },
                            onRunSandboxAudit = { viewModel.runSandboxAndCategoryAudit() },
                            onRunPragmaAudit = { viewModel.runPragmaHealthAudit() },
                            onRunBadDebtAudit = { viewModel.runBadDebtAndFyArchiveAudit() },
                            onRequestSeedDemo = { showSeedConfirmDialog = true },
                            onRequestSeedStress = { pendingStressCount = selectedStressPreset },
                            onOptimizeDatabase = { viewModel.optimizeDatabase() },
                            onRequestReset = { showResetConfirmDialog = true }
                        )

                        1 -> {
                            val storageMemory by viewModel.storageMemorySnapshotState.collectAsStateWithLifecycle()
                            val benchmarks by viewModel.queryBenchmarksState.collectAsStateWithLifecycle()
                            QaPerformanceTab(
                                isBusy = controls.isBusy,
                                isStrictModeEnabled = controls.isStrictModeEnabled,
                                storageMemory = storageMemory,
                                queryBenchmarks = benchmarks,
                                bottomPadding = innerPadding.calculateBottomPadding(),
                                onToggleStrictMode = { viewModel.toggleStrictMode(it) },
                                onRefreshSnapshot = { viewModel.refreshStorageMemorySnapshot(it) },
                                onRunQueryBenchmarks = { viewModel.runQueryBenchmarks() },
                                onSeedRegressionFixtures = { viewModel.seedRegressionFixtures() },
                                onClearRegressionFixtures = { viewModel.clearRegressionFixtures() }
                            )
                        }

                        2 -> {
                            val localWorker by viewModel.localWorkerStatus.collectAsStateWithLifecycle()
                            val driveWorker by viewModel.driveWorkerStatus.collectAsStateWithLifecycle()
                            val taxWorker by viewModel.taxWorkerStatus.collectAsStateWithLifecycle()
                            val workerRunLog by viewModel.workerRunLogState.collectAsStateWithLifecycle()
                            val hasNotifPerm by viewModel.hasNotificationPermissionState.collectAsStateWithLifecycle()
                            QaAutomationWorkersTab(
                                isBusy = controls.isBusy,
                                localWorkerStatus = localWorker,
                                driveWorkerStatus = driveWorker,
                                taxWorkerStatus = taxWorker,
                                workerRunLog = workerRunLog,
                                hasNotificationPermission = hasNotifPerm,
                                bottomPadding = innerPadding.calculateBottomPadding(),
                                onSimulateTimeJump = { days, runCatchUp ->
                                    viewModel.simulateTimeJump(days, runCatchUp)
                                },
                                onRunCatchUp = { viewModel.runStartupCatchUp() },
                                onRunWorker = { target, force, bypass, simFail ->
                                    viewModel.runWorker(target, force, bypass, simFail)
                                },
                                onCancelWorkerTest = { viewModel.cancelWorkerTest(it) },
                                onCancelWorkerPeriodic = { viewModel.cancelWorkerPeriodic(it) },
                                onClearWorkerLog = { viewModel.clearWorkerLog() },
                                onRefreshNotificationPermission = { viewModel.refreshNotificationPermission() },
                                onSendTestNotification = { viewModel.sendTestNotification() }
                            )
                        }

                        3 -> {
                            val gamification by viewModel.gamificationState.collectAsStateWithLifecycle()
                            QaGamificationLaunchpadTab(
                                gamification = gamification,
                                bottomPadding = innerPadding.calculateBottomPadding(),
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
                                onNavigateToCreateAsset = onNavigateToCreateAsset,
                                onNavigateToTaxAndPnl = onNavigateToTaxAndPnl,
                                onNavigateToEnvelopes = onNavigateToEnvelopes,
                                onNavigateToSettings = onNavigateToSettings
                            )
                        }
                    }
                }
            }
        }
    }
}
