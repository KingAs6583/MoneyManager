package com.fidluc.moneymanager.feature.settings

import android.Manifest
import android.content.Intent
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fidluc.moneymanager.BuildConfig
import com.fidluc.moneymanager.core.security.securityManager
import com.fidluc.moneymanager.core.ui.components.AppScreenContainer
import com.fidluc.moneymanager.core.ui.components.ConfirmationDialog
import com.fidluc.moneymanager.core.ui.components.RootHubTopBar
import com.fidluc.moneymanager.core.ui.components.SettingsGroup
import com.fidluc.moneymanager.core.ui.components.SettingsNavigationItem
import com.fidluc.moneymanager.core.ui.components.SettingsSwitchItem
import com.fidluc.moneymanager.core.ui.icons.AccessTime
import com.fidluc.moneymanager.core.ui.icons.Archive
import com.fidluc.moneymanager.core.ui.icons.Bookmark
import com.fidluc.moneymanager.core.ui.icons.Calculate
import com.fidluc.moneymanager.core.ui.icons.CalendarMonth
import com.fidluc.moneymanager.core.ui.icons.FileUpload
import com.fidluc.moneymanager.core.ui.icons.FormatListBulleted
import com.fidluc.moneymanager.core.ui.icons.ListAlt
import com.fidluc.moneymanager.core.ui.icons.Palette
import com.fidluc.moneymanager.core.ui.icons.PrivacyEye
import com.fidluc.moneymanager.core.ui.icons.ReceiptLong
import com.fidluc.moneymanager.core.ui.icons.Storage
import com.fidluc.moneymanager.core.ui.icons.Timeline
import com.fidluc.moneymanager.core.ui.util.launchWithAutoLockSuppression
import com.fidluc.moneymanager.core.utils.DateUtils
import com.fidluc.moneymanager.core.utils.LocalFiscalYearContext
import com.fidluc.moneymanager.core.utils.PermissionManager
import com.fidluc.moneymanager.core.utils.screenListContentPadding
import com.fidluc.moneymanager.domain.privacy.NumberScaleSystem
import com.fidluc.moneymanager.domain.privacy.PrivacyScalerMode
import com.fidluc.moneymanager.feature.settings.components.CloseFiscalYearSheet
import com.fidluc.moneymanager.feature.settings.components.FyOperationProgressSheet
import com.fidluc.moneymanager.feature.settings.components.ResetTransactionsKeepAccountsSheet
import com.fidluc.moneymanager.feature.settings.components.SettingsHeaderSummaryCard
import com.fidluc.moneymanager.feature.settings.components.SettingsPickerSheetDispatcher
import com.fidluc.moneymanager.feature.settings.components.SettingsSheetType
import com.fidluc.moneymanager.ui.theme.financialColors
import kotlinx.coroutines.launch

private data class PreviousFyInfo(
    val label: String,
    val startMillis: Long,
    val endMillis: Long
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    modifier: Modifier = Modifier,
    viewModel: SettingsViewModel,
    showTaxFeatures: Boolean = BuildConfig.DEBUG,
    onNavigateToScheduledRules: () -> Unit = {},
    onNavigateToSavedTemplates: () -> Unit = {},
    onNavigateToFinancialReports: () -> Unit = {},
    onNavigateToStatementImport: () -> Unit = {},
    onNavigateToDataPortability: () -> Unit = {},
    onNavigateToEnvelopeRules: () -> Unit = {},
    onNavigateToTaxAndPnl: () -> Unit = {},
    onNavigateToCalculator: () -> Unit = {},
    onNavigateToTradingPnL: () -> Unit = {},
    onNavigateToAchievements: () -> Unit = {},
    onNavigateToTestSettings: () -> Unit = {},
    onNavigateToHelpGlossary: () -> Unit = {},
    onNavigateToArchivedItems: () -> Unit = {},
    contentPadding: PaddingValues = PaddingValues()
) {
    val displayPrefs by viewModel.displayPrefsState.collectAsStateWithLifecycle()
    val securityPrefs by viewModel.securityPrefsState.collectAsStateWithLifecycle()
    val systemPrefs by viewModel.systemPrefsState.collectAsStateWithLifecycle()
    val isOptimizingDatabase by viewModel.isOptimizingDatabase.collectAsStateWithLifecycle()
    val isDbMaintenanceBusy by viewModel.isDbMaintenanceBusy.collectAsStateWithLifecycle()
    val fyCloseProgress by viewModel.fyCloseProgress.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()
    val context = LocalContext.current
    val finColors = MaterialTheme.financialColors
    val fiscalYearContext = LocalFiscalYearContext.current

    var activeSheet by rememberSaveable { mutableStateOf<SettingsSheetType?>(null) }
    var showResetConfirmDialog by rememberSaveable { mutableStateOf(false) }
    var showResetKeepAccountsSheet by rememberSaveable { mutableStateOf(false) }
    var showCloseFySheet by rememberSaveable { mutableStateOf(false) }
    var pendingFyPruneAfterExport by rememberSaveable { mutableStateOf(false) }

    val previousFy = remember(fiscalYearContext) {
        val (currentStart, _) = fiscalYearContext.getFiscalYearRange()
        val prevTimestamp = currentStart - 1L
        val (prevStart, prevEnd) = fiscalYearContext.getFiscalYearRange(prevTimestamp)
        PreviousFyInfo(
            label = fiscalYearContext.getFiscalYearLabel(prevTimestamp),
            startMillis = prevStart,
            endMillis = prevEnd
        )
    }

    val closeFyArchiveLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        context.securityManager.clearAutoLockSuppression()
        if (uri != null) {
            viewModel.closeFiscalYearAndArchive(
                context = context,
                fiscalYearLabel = previousFy.label,
                fyStartMillis = previousFy.startMillis,
                fyEndMillis = previousFy.endMillis,
                exportUri = uri,
                pruneAfterExport = pendingFyPruneAfterExport
            )
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.toggleNotifications(true)
        } else {
            coroutineScope.launch {
                snackbarHostState.showSnackbar(
                    "Notification permission denied. Enable it in App Info to receive tax reminders."
                )
            }
        }
    }

    LaunchedEffect(Unit) {
        viewModel.userMessage.collect {
            snackbarHostState.showSnackbar(it)
        }
    }

    AppScreenContainer(
        topBar = {
            RootHubTopBar(
                title = "Settings",
                showPrivacyToggle = false
            )
        },
        snackbarHostState = snackbarHostState,
        contentPadding = contentPadding,
        modifier = modifier.fillMaxSize()
    ) {
        LazyColumn(
            contentPadding = screenListContentPadding(hasFab = false),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            item(key = "header_summary") {
                SettingsHeaderSummaryCard(
                    currencySymbol = displayPrefs.currencySymbol,
                    themeMode = displayPrefs.themeMode,
                    isBiometricEnabled = securityPrefs.isBiometricEnabled,
                    autoLockTimeout = securityPrefs.autoLockTimeout
                )
            }

            // Tier 1: Display & Regional Preferences
            item(key = "tier_1_regional") {
                SettingsGroup(title = "Display & Regional") {
                    SettingsNavigationItem(
                        title = "Theme Mode",
                        subtitle = "Select daylight, dark, or system default",
                        trailingText = displayPrefs.themeMode.title,
                        icon = Icons.Outlined.Palette,
                        onClick = { activeSheet = SettingsSheetType.THEME_MODE }
                    )

                    SettingsNavigationItem(
                        title = "Base Currency",
                        subtitle = "Default currency for calculations and accounting",
                        trailingText = displayPrefs.currencySymbol,
                        icon = Icons.Default.Settings,
                        onClick = { activeSheet = SettingsSheetType.BASE_CURRENCY }
                    )

                    SettingsNavigationItem(
                        title = "Number Scale System",
                        subtitle = when (displayPrefs.numberScaleSystem) {
                            NumberScaleSystem.INDIAN -> "Indian (10k, 1.50L, 2.40Cr)"
                            NumberScaleSystem.INTERNATIONAL -> "International (10k, 1.50M, 2.40B)"
                        },
                        trailingText = if (displayPrefs.numberScaleSystem == NumberScaleSystem.INDIAN) "L / Cr" else "M / B",
                        icon = Icons.Outlined.FormatListBulleted,
                        onClick = { activeSheet = SettingsSheetType.NUMBER_SCALE }
                    )

                    val formattedToday = remember(displayPrefs.dateFormat) {
                        DateUtils.formatDate(
                            System.currentTimeMillis(),
                            displayPrefs.dateFormat
                        )
                    }
                    SettingsNavigationItem(
                        title = "Date Format",
                        subtitle = formattedToday,
                        icon = Icons.Outlined.CalendarMonth,
                        onClick = { activeSheet = SettingsSheetType.DATE_FORMAT }
                    )

                    SettingsNavigationItem(
                        title = "First Day of Week",
                        subtitle = "Governs calendar grid alignment & weekly summaries",
                        trailingText = displayPrefs.firstDayOfWeek.title,
                        icon = Icons.Outlined.CalendarMonth,
                        onClick = { activeSheet = SettingsSheetType.FIRST_DAY_OF_WEEK }
                    )

                    SettingsNavigationItem(
                        title = "Fiscal Year Start",
                        subtitle = "${fiscalYearContext.startMonth.displayName} • ${fiscalYearContext.getFiscalYearLabel()}",
                        trailingText = fiscalYearContext.startMonth.name,
                        icon = Icons.Outlined.CalendarMonth,
                        onClick = { activeSheet = SettingsSheetType.FISCAL_YEAR }
                    )

                    SettingsSwitchItem(
                        title = "Compact Figures on Cards",
                        subtitle = "Short figures (10k, 1.5L) on summary cards",
                        checked = displayPrefs.compactCardNumbers,
                        icon = Icons.Default.Info,
                        onCheckedChange = { viewModel.toggleCompactCardNumbers(it) }
                    )

                    SettingsSwitchItem(
                        title = "Wrap Long Descriptions",
                        subtitle = if (displayPrefs.wrapListItemText) "Wrap long text to multiple lines" else "Single-line truncation (...)",
                        checked = displayPrefs.wrapListItemText,
                        icon = Icons.AutoMirrored.Filled.ListAlt,
                        onCheckedChange = { viewModel.toggleWrapListItemText(it) }
                    )
                }
            }

            // Tier 2: Privacy & Device Security
            item(key = "tier_2_security") {
                SettingsGroup(title = "Privacy & Device Security") {
                    SettingsSwitchItem(
                        title = "Biometric / PIN Screen Lock",
                        subtitle = "Enforce device authentication to view finances",
                        checked = securityPrefs.isBiometricEnabled,
                        icon = Icons.Default.Lock,
                        onCheckedChange = { viewModel.toggleBiometricLock(it) }
                    )

                    if (securityPrefs.isBiometricEnabled) {
                        SettingsNavigationItem(
                            title = "Inactivity Lock Timeout",
                            subtitle = "Lock after app is in background",
                            trailingText = securityPrefs.autoLockTimeout.title,
                            icon = Icons.Filled.AccessTime,
                            onClick = { activeSheet = SettingsSheetType.AUTO_LOCK_TIMEOUT }
                        )
                    }

                    SettingsSwitchItem(
                        title = "Stealth Mode (Account Masking)",
                        subtitle = if (securityPrefs.isStealthModeEnabled) {
                            "Obfuscate true amounts on stealth accounts (~)"
                        } else {
                            "Show true amounts on all accounts"
                        },
                        checked = securityPrefs.isStealthModeEnabled,
                        icon = Icons.Filled.PrivacyEye,
                        onCheckedChange = { viewModel.toggleStealthMode(it) }
                    )

                    SettingsNavigationItem(
                        title = "Privacy Display Scaler",
                        subtitle = when (securityPrefs.privacyMode) {
                            PrivacyScalerMode.NORMAL -> "Normal (1x)"
                            PrivacyScalerMode.SCALE_10X -> "Public Scaled (10x)"
                            PrivacyScalerMode.SCALE_100X -> "Public Scaled (100x)"
                            PrivacyScalerMode.MASKED -> "Hidden (••••••)"
                        },
                        icon = Icons.Default.Lock,
                        onClick = { activeSheet = SettingsSheetType.PRIVACY_SCALER }
                    )

                    SettingsNavigationItem(
                        title = "Privacy Policy",
                        subtitle = "Zero tracking, local-first privacy with optional Drive backup",
                        icon = Icons.Default.Info,
                        onClick = {
                            try {
                                val intent = Intent(
                                    Intent.ACTION_VIEW,
                                    "https://kingas6583-solutions.blogspot.com/p/privacy-policy.html".toUri()
                                )
                                launchWithAutoLockSuppression(
                                    context = context,
                                    onNotFound = {
                                        coroutineScope.launch {
                                            snackbarHostState.showSnackbar(
                                                "Unable to open browser. Please check your default browser app."
                                            )
                                        }
                                    }
                                ) {
                                    context.startActivity(intent)
                                }
                            } catch (_: Exception) {
                                coroutineScope.launch {
                                    snackbarHostState.showSnackbar(
                                        "Unable to open browser. Please check your default browser app."
                                    )
                                }
                            }
                        }
                    )
                }
            }

            // Tier 3: Automation & Rules
            item(key = "tier_3_automation") {
                SettingsGroup(title = "Automation & Rules") {
                    SettingsNavigationItem(
                        title = "Scheduled Transactions & Rules",
                        subtitle = "Automated salary, rent, and bill schedules",
                        icon = Icons.Default.Refresh,
                        onClick = onNavigateToScheduledRules
                    )

                    SettingsNavigationItem(
                        title = "Transaction & Tax Templates",
                        subtitle = "1-tap fast blueprints with automated tax splits & advance tax linking",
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

            // Tier 4: Data, Reports & Backups
            item(key = "tier_4_data") {
                SettingsGroup(title = "Data, Reports & Backups") {
                    SettingsNavigationItem(
                        title = "Backup & Cloud Sync",
                        subtitle = "AES-256 encrypted SQLite snapshots & optional Google Drive sync",
                        trailingText = if (systemPrefs.isAutoDriveBackupEnabled) "Auto-Sync ON" else "Local",
                        icon = Icons.Filled.Storage,
                        onClick = onNavigateToDataPortability
                    )

                    SettingsNavigationItem(
                        title = "Import Bank Statement",
                        subtitle = "Ingest CSV, Excel, or PDF statement with column mapping & duplicate protection",
                        icon = Icons.Filled.FileUpload,
                        onClick = onNavigateToStatementImport
                    )

                    SettingsNavigationItem(
                        title = if (showTaxFeatures) "Financial Reports & Tax Statements" else "Financial Reports",
                        subtitle = "P&L, Balance Sheet, Category Spend, Ledger Audit CSV, FY Workbook",
                        icon = Icons.Outlined.ReceiptLong,
                        onClick = onNavigateToFinancialReports
                    )
                }
            }

            // Tier 5: Tools & Hubs
            item(key = "tier_5_tools") {
                SettingsGroup(title = "Tools & Hubs") {
                    if (showTaxFeatures) {
                        SettingsNavigationItem(
                            title = "Taxation & Profit/Loss (P&L)",
                            subtitle = "Regime comparison, capital gains, advance tax",
                            icon = Icons.Outlined.ReceiptLong,
                            onClick = onNavigateToTaxAndPnl
                        )
                    }

                    SettingsNavigationItem(
                        title = "Trading History & Contract Notes",
                        subtitle = "Realized P&L, contract notes, and trade logs",
                        icon = Icons.Filled.Timeline,
                        onClick = onNavigateToTradingPnL
                    )

                    SettingsNavigationItem(
                        title = "Financial Calculator & GST",
                        subtitle = "Tape calculator with live GST & tax previews",
                        icon = Icons.Filled.Calculate,
                        onClick = onNavigateToCalculator
                    )
                }
            }

            // Tier 6: Maintenance & Reset
            item(key = "tier_6_maintenance") {
                SettingsGroup(title = "Maintenance & Reset") {
                    SettingsNavigationItem(
                        title = "Archived Accounts & Envelopes",
                        subtitle = "View and restore archived accounts, categories, or envelopes",
                        icon = Icons.Filled.Archive,
                        onClick = onNavigateToArchivedItems
                    )

                    SettingsNavigationItem(
                        title = "Optimize & Compact Database",
                        subtitle = if (isOptimizingDatabase) {
                            "Compacting SQLite pages and checkpointing WAL log..."
                        } else if (isDbMaintenanceBusy) {
                            "Another database operation is in progress..."
                        } else {
                            "Reclaim disk space, defragment tables & rebuild indexes"
                        },
                        icon = Icons.Default.Storage,
                        showArrow = !isDbMaintenanceBusy,
                        trailingText = if (isOptimizingDatabase) "Running..." else "VACUUM",
                        onClick = {
                            if (!isDbMaintenanceBusy) {
                                viewModel.optimizeDatabase()
                            }
                        }
                    )

                    SettingsNavigationItem(
                        title = "Close & Archive Fiscal Year",
                        subtitle = if (isDbMaintenanceBusy) {
                            "Another database operation is in progress..."
                        } else {
                            "Archive ${previousFy.label} snapshot & carry forward opening balances"
                        },
                        icon = Icons.Filled.Archive,
                        showArrow = !isDbMaintenanceBusy,
                        onClick = {
                            if (!isDbMaintenanceBusy) {
                                showCloseFySheet = true
                            }
                        }
                    )

                    SettingsNavigationItem(
                        title = "Reset Transactions (Keep Accounts)",
                        subtitle = if (isDbMaintenanceBusy) {
                            "Another database operation is in progress..."
                        } else {
                            "Clear ledger to 0 while preserving accounts, categories & envelopes (auto-backup)"
                        },
                        icon = Icons.Default.Delete,
                        showArrow = !isDbMaintenanceBusy,
                        isDestructive = true,
                        onClick = {
                            if (!isDbMaintenanceBusy) {
                                showResetKeepAccountsSheet = true
                            }
                        }
                    )

                    SettingsNavigationItem(
                        title = "Reset All Data",
                        subtitle = if (isDbMaintenanceBusy) {
                            "Another database operation is in progress..."
                        } else {
                            "Clear all transactions and reset to clean defaults"
                        },
                        icon = Icons.Default.Delete,
                        showArrow = !isDbMaintenanceBusy,
                        isDestructive = true,
                        onClick = {
                            if (!isDbMaintenanceBusy) {
                                showResetConfirmDialog = true
                            }
                        }
                    )
                }
            }

            // Tier 7: System, Motivation & About
            item(key = "tier_5_system") {
                SettingsGroup(title = "System & Motivation") {
                    SettingsNavigationItem(
                        title = "Achievements & Milestones",
                        subtitle = "View Trophy Cabinet and active habit streaks",
                        icon = Icons.Default.Star,
                        onClick = onNavigateToAchievements
                    )

                    SettingsSwitchItem(
                        title = "Notifications & Reminders",
                        subtitle = when {
                            !systemPrefs.isNotificationsEnabled -> "Notifications silenced"
                            showTaxFeatures -> "Advance tax deadline reminders enabled"
                            else -> "Tax deadline reminders unavailable in this build"
                        },
                        checked = systemPrefs.isNotificationsEnabled,
                        icon = Icons.Default.Notifications,
                        onCheckedChange = { enabled ->
                            if (enabled &&
                                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                !PermissionManager.hasNotificationPermission(context)
                            ) {
                                notificationPermissionLauncher.launch(
                                    Manifest.permission.POST_NOTIFICATIONS
                                )
                            } else {
                                viewModel.toggleNotifications(enabled)
                            }
                        }
                    )

                    SettingsSwitchItem(
                        title = "Milestone Celebrations",
                        subtitle = if (systemPrefs.isCelebrationsEnabled) {
                            "Show celebration popups when milestones are reached"
                        } else {
                            "Silenced (no celebration popups)"
                        },
                        checked = systemPrefs.isCelebrationsEnabled,
                        icon = Icons.Default.CheckCircle,
                        onCheckedChange = { viewModel.toggleMilestoneCelebrations(it) }
                    )

                    SettingsNavigationItem(
                        title = "Help & Financial Glossary",
                        subtitle = "Plain-English guides & examples for every app feature",
                        icon = Icons.Default.Info,
                        onClick = onNavigateToHelpGlossary
                    )

                    SettingsNavigationItem(
                        title = "Money Manager",
                        subtitle = "v${BuildConfig.VERSION_NAME} • Offline Double-Entry Engine",
                        showArrow = false,
                        icon = Icons.Default.Info,
                        onClick = null
                    )
                }
            }

            // Developer & QA Testing Hub (Exclusively visible in Debug Mode)
            if (BuildConfig.DEBUG) {
                item(key = "developer_testing_hub_card") {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = finColors.goldContainer.copy(alpha = 0.45f)
                        ),
                        border = BorderStroke(1.dp, finColors.gold.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.PlayArrow,
                                    contentDescription = "Developer Lab",
                                    tint = finColors.onGoldContainer,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "DEVELOPER & QA TESTING HUB",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 1.sp,
                                    color = finColors.onGoldContainer
                                )
                            }
                            Text(
                                text = "Access live database metrics, seed multi-scenario demo ledgers, fast-forward gamification streaks, and 1-tap launch all app screens.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            HorizontalDivider(color = finColors.gold.copy(alpha = 0.2f))
                            SettingsNavigationItem(
                                title = "Open Developer & QA Hub",
                                subtitle = "Diagnostics, database operations, streak simulator & screen launchpad",
                                icon = Icons.Default.PlayArrow,
                                onClick = onNavigateToTestSettings
                            )
                        }
                    }
                }
            }
        }
    }

    SettingsPickerSheetDispatcher(
        activeSheet = activeSheet,
        displayPrefs = displayPrefs,
        securityPrefs = securityPrefs,
        viewModel = viewModel,
        onDismiss = { activeSheet = null }
    )

    if (showCloseFySheet) {
        CloseFiscalYearSheet(
            fiscalYearLabel = previousFy.label,
            cutoffDateLabel = DateUtils.formatDate(previousFy.endMillis, displayPrefs.dateFormat),
            onChooseDestinationAndClose = { pruneAfterExport ->
                pendingFyPruneAfterExport = pruneAfterExport
                showCloseFySheet = false
                val safeLabel = previousFy.label.replace(" ", "_")
                val ts = DateUtils.formatFileTimestamp()
                launchWithAutoLockSuppression(context) {
                    closeFyArchiveLauncher.launch("${safeLabel}_archive_${ts}.db")
                }
            },
            onDismiss = { showCloseFySheet = false }
        )
    }

    if (showResetKeepAccountsSheet) {
        ResetTransactionsKeepAccountsSheet(
            onConfirmReset = {
                showResetKeepAccountsSheet = false
                viewModel.resetTransactionsKeepingAccounts(context)
            },
            onDismiss = { showResetKeepAccountsSheet = false }
        )
    }

    if (fyCloseProgress.isRunning) {
        FyOperationProgressSheet(state = fyCloseProgress)
    }

    if (showResetConfirmDialog) {
        ConfirmationDialog(
            title = "Reset All Data?",
            message = "This will permanently clear all transactions, accounts, envelopes, and investments, resetting the app to clean defaults. Consider exporting a backup first.",
            confirmButtonText = "Reset All Data",
            isDestructive = true,
            onConfirm = {
                viewModel.resetAllDataToDefaults()
                showResetConfirmDialog = false
            },
            onDismiss = { showResetConfirmDialog = false }
        )
    }
}
