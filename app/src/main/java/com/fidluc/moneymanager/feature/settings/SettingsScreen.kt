package com.fidluc.moneymanager.feature.settings

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fidluc.moneymanager.BuildConfig
import com.fidluc.moneymanager.core.preferences.AutoLockTimeout
import com.fidluc.moneymanager.core.preferences.FirstDayOfWeek
import com.fidluc.moneymanager.core.preferences.ThemeMode
import com.fidluc.moneymanager.core.ui.components.AppScreenContainer
import com.fidluc.moneymanager.core.ui.components.RootHubTopBar
import com.fidluc.moneymanager.core.ui.components.SettingsGroup
import com.fidluc.moneymanager.core.ui.components.SettingsNavigationItem
import com.fidluc.moneymanager.core.ui.components.SettingsSingleChoiceDialog
import com.fidluc.moneymanager.core.ui.components.SettingsSwitchItem
import com.fidluc.moneymanager.core.ui.icons.Bookmark
import com.fidluc.moneymanager.core.ui.icons.Calculate
import com.fidluc.moneymanager.core.ui.icons.CalendarMonth
import com.fidluc.moneymanager.core.ui.icons.FormatListBulleted
import com.fidluc.moneymanager.core.ui.icons.ListAlt
import com.fidluc.moneymanager.core.ui.icons.Palette
import com.fidluc.moneymanager.core.ui.icons.PrivacyEye
import com.fidluc.moneymanager.core.ui.icons.ReceiptLong
import com.fidluc.moneymanager.core.ui.icons.Storage
import com.fidluc.moneymanager.core.ui.icons.Timeline
import com.fidluc.moneymanager.core.ui.privacy.NumberScaleSystem
import com.fidluc.moneymanager.core.ui.privacy.PrivacyScalerMode
import com.fidluc.moneymanager.core.utils.DateUtils
import com.fidluc.moneymanager.core.utils.FiscalYearStartMonth
import com.fidluc.moneymanager.core.utils.LocalFiscalYearContext
import com.fidluc.moneymanager.core.utils.screenListContentPadding
import com.fidluc.moneymanager.ui.theme.financialColors

private enum class SettingsDialogType {
    THEME_MODE,
    BASE_CURRENCY,
    NUMBER_SCALE,
    DATE_FORMAT,
    FIRST_DAY_OF_WEEK,
    FISCAL_YEAR,
    AUTO_LOCK_TIMEOUT,
    PRIVACY_SCALER
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    modifier: Modifier = Modifier,
    viewModel: SettingsViewModel,
    onNavigateToDebtLoans: () -> Unit = {},
    onNavigateToScheduledRules: () -> Unit = {},
    onNavigateToSavedTemplates: () -> Unit = {},
    onNavigateToDataPortability: () -> Unit = {},
    onNavigateToOnboarding: () -> Unit = {},
    onNavigateToEnvelopeRules: () -> Unit = {},
    onNavigateToTaxAndPnl: () -> Unit = {},
    onNavigateToCalculator: () -> Unit = {},
    onNavigateToTradingPnL: () -> Unit = {},
    onNavigateToAchievements: () -> Unit = {},
    onNavigateToTestLab: () -> Unit = {},
    contentPadding: PaddingValues = PaddingValues()
) {
    val preferencesState by viewModel.preferencesUiState.collectAsStateWithLifecycle()
    val userMessage by viewModel.userMessage.collectAsStateWithLifecycle()
    val showResetConfirmDialog by viewModel.showResetConfirmDialog.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val finColors = MaterialTheme.financialColors
    val fiscalYearContext = LocalFiscalYearContext.current

    var activeDialog by remember { mutableStateOf<SettingsDialogType?>(null) }

    LaunchedEffect(userMessage) {
        userMessage?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearUserMessage()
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
            // Header: Operational Summary Card
            item(key = "header_summary") {
                SettingsHeaderSummaryCard(
                    currencySymbol = preferencesState.currencySymbol,
                    themeMode = preferencesState.themeMode,
                    isBiometricEnabled = preferencesState.isBiometricEnabled,
                    autoLockTimeout = preferencesState.autoLockTimeout
                )
            }

            // Tier 1: Display & Regional Preferences
            item(key = "tier_1_regional") {
                SettingsGroup(title = "Display & Regional") {
                    SettingsNavigationItem(
                        title = "Theme Mode",
                        subtitle = "Select daylight, dark, or system default",
                        trailingText = preferencesState.themeMode.title,
                        icon = Icons.Outlined.Palette,
                        onClick = { activeDialog = SettingsDialogType.THEME_MODE }
                    )

                    SettingsNavigationItem(
                        title = "Base Currency",
                        subtitle = "Default currency for calculations and accounting",
                        trailingText = preferencesState.currencySymbol,
                        icon = Icons.Default.Settings,
                        onClick = { activeDialog = SettingsDialogType.BASE_CURRENCY }
                    )

                    SettingsNavigationItem(
                        title = "Number Scale System",
                        subtitle = when (preferencesState.numberScaleSystem) {
                            NumberScaleSystem.INDIAN -> "Indian (10k, 1.50L, 2.40Cr)"
                            NumberScaleSystem.INTERNATIONAL -> "International (10k, 1.50M, 2.40B)"
                        },
                        trailingText = if (preferencesState.numberScaleSystem == NumberScaleSystem.INDIAN) "L / Cr" else "M / B",
                        icon = Icons.Outlined.FormatListBulleted,
                        onClick = { activeDialog = SettingsDialogType.NUMBER_SCALE }
                    )

                    SettingsNavigationItem(
                        title = "Date Format",
                        subtitle = DateUtils.formatDate(
                            System.currentTimeMillis(),
                            preferencesState.dateFormat
                        ),
                        icon = Icons.Outlined.CalendarMonth,
                        onClick = { activeDialog = SettingsDialogType.DATE_FORMAT }
                    )

                    SettingsNavigationItem(
                        title = "First Day of Week",
                        subtitle = "Governs calendar grid alignment & weekly summaries",
                        trailingText = preferencesState.firstDayOfWeek.title,
                        icon = Icons.Outlined.CalendarMonth,
                        onClick = { activeDialog = SettingsDialogType.FIRST_DAY_OF_WEEK }
                    )

                    SettingsNavigationItem(
                        title = "Fiscal Year Start",
                        subtitle = "${fiscalYearContext.startMonth.displayName} • ${fiscalYearContext.getFiscalYearLabel()}",
                        trailingText = fiscalYearContext.startMonth.name,
                        icon = Icons.Outlined.CalendarMonth,
                        onClick = { activeDialog = SettingsDialogType.FISCAL_YEAR }
                    )

                    SettingsSwitchItem(
                        title = "Compact Figures on Cards",
                        subtitle = "Short figures (10k, 1.5L) on summary cards",
                        checked = preferencesState.compactCardNumbers,
                        icon = Icons.Default.Info,
                        onCheckedChange = { viewModel.toggleCompactCardNumbers(it) }
                    )

                    SettingsSwitchItem(
                        title = "Wrap Long Descriptions",
                        subtitle = if (preferencesState.wrapListItemText) "Wrap long text to multiple lines" else "Single-line truncation (...)",
                        checked = preferencesState.wrapListItemText,
                        icon = Icons.AutoMirrored.Filled.ListAlt,
                        onCheckedChange = { viewModel.toggleWrapListItemText(it) }
                    )
                }
            }

            // Tier 2: Privacy & Bank-Grade Security
            item(key = "tier_2_security") {
                SettingsGroup(title = "Privacy & Bank-Grade Security") {
                    SettingsSwitchItem(
                        title = "Biometric / PIN Screen Lock",
                        subtitle = "Enforce device authentication to view finances",
                        checked = preferencesState.isBiometricEnabled,
                        icon = Icons.Default.Lock,
                        onCheckedChange = { viewModel.toggleBiometricLock(it) }
                    )

                    if (preferencesState.isBiometricEnabled) {
                        SettingsNavigationItem(
                            title = "Inactivity Lock Timeout",
                            subtitle = "Lock after app is in background",
                            trailingText = preferencesState.autoLockTimeout.title,
                            icon = Icons.Default.Lock,
                            onClick = { activeDialog = SettingsDialogType.AUTO_LOCK_TIMEOUT }
                        )
                    }

                    SettingsSwitchItem(
                        title = "Stealth Mode (Account Masking)",
                        subtitle = if (preferencesState.isStealthModeEnabled) {
                            "Obfuscate true amounts on stealth accounts (~)"
                        } else {
                            "Show true amounts on all accounts"
                        },
                        checked = preferencesState.isStealthModeEnabled,
                        icon = Icons.Filled.PrivacyEye,
                        onCheckedChange = { viewModel.toggleStealthMode(it) }
                    )

                    SettingsNavigationItem(
                        title = "Privacy Display Scaler",
                        subtitle = when (preferencesState.privacyMode) {
                            PrivacyScalerMode.NORMAL -> "Normal (1x)"
                            PrivacyScalerMode.SCALE_10X -> "Public Scaled (10x)"
                            PrivacyScalerMode.SCALE_100X -> "Public Scaled (100x)"
                            PrivacyScalerMode.MASKED -> "Hidden (••••••)"
                        },
                        icon = Icons.Default.Lock,
                        onClick = { activeDialog = SettingsDialogType.PRIVACY_SCALER }
                    )

                    SettingsNavigationItem(
                        title = "Offline Privacy Policy",
                        subtitle = "100% offline, zero tracking privacy guarantee",
                        icon = Icons.Default.Info,
                        onClick = {
                            try {
                                val intent = Intent(
                                    Intent.ACTION_VIEW,
                                    "https://kingas6583-solutions.blogspot.com/p/privacy-policy.html".toUri()
                                )
                                context.startActivity(intent)
                            } catch (_: Exception) {
                            }
                        }
                    )
                }
            }

            // Tier 3: Financial Hub Shortcuts
            item(key = "tier_3_shortcuts") {
                SettingsGroup(title = "Financial Hub Shortcuts") {
                    SettingsNavigationItem(
                        title = "Taxation & Profit/Loss (P&L)",
                        subtitle = "Regime comparison, capital gains, advance tax",
                        icon = Icons.Outlined.ReceiptLong,
                        onClick = onNavigateToTaxAndPnl
                    )

                    SettingsNavigationItem(
                        title = "Trading History & Contract Notes",
                        subtitle = "Realized P&L, contract notes, and trade logs",
                        icon = Icons.Filled.Timeline,
                        onClick = onNavigateToTradingPnL
                    )

                    SettingsNavigationItem(
                        title = "Personal Lending & Debts",
                        subtitle = "Money lent to or borrowed from contacts",
                        icon = Icons.Default.Info,
                        onClick = onNavigateToDebtLoans
                    )

                    SettingsNavigationItem(
                        title = "Financial Calculator & GST",
                        subtitle = "Tape calculator with live GST & tax previews",
                        icon = Icons.Filled.Calculate,
                        onClick = onNavigateToCalculator
                    )
                }
            }

            // Tier 4: Data Portability & Storage Maintenance
            item(key = "tier_4_storage") {
                SettingsGroup(title = "Data Portability & Storage") {
                    SettingsNavigationItem(
                        title = "Data Management Hub",
                        subtitle = "Full encrypted backups, CSV export, statement import",
                        icon = Icons.Filled.Storage,
                        onClick = onNavigateToDataPortability
                    )

                    SettingsNavigationItem(
                        title = "Scheduled Transactions & Rules",
                        subtitle = "Automated salary, rent, and bill schedules",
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

                    // Database Optimization Item
                    SettingsNavigationItem(
                        title = "Optimize & Compact Database",
                        subtitle = if (preferencesState.isOptimizingDatabase) {
                            "Compacting SQLite pages and checkpointing WAL log..."
                        } else {
                            "Reclaim disk space, defragment tables & rebuild indexes"
                        },
                        icon = Icons.Default.Storage,
                        showArrow = !preferencesState.isOptimizingDatabase,
                        trailingText = if (preferencesState.isOptimizingDatabase) "Running..." else "VACUUM",
                        onClick = {
                            if (!preferencesState.isOptimizingDatabase) {
                                viewModel.optimizeDatabase()
                            }
                        }
                    )
                }
            }

            // Tier 5: System, Motivation & About
            item(key = "tier_5_system") {
                SettingsGroup(title = "System & Motivation") {
                    SettingsNavigationItem(
                        title = "Achievements & Milestones",
                        subtitle = "View Trophy Cabinet and active habit streaks",
                        icon = Icons.Default.Star,
                        onClick = onNavigateToAchievements
                    )

                    SettingsSwitchItem(
                        title = "Milestone Celebrations",
                        subtitle = if (preferencesState.isCelebrationsEnabled) {
                            "Show celebration popups when milestones are reached"
                        } else {
                            "Silenced (no celebration popups)"
                        },
                        checked = preferencesState.isCelebrationsEnabled,
                        icon = Icons.Default.CheckCircle,
                        onCheckedChange = { viewModel.toggleMilestoneCelebrations(it) }
                    )

                    SettingsNavigationItem(
                        title = "Onboarding Walkthrough",
                        subtitle = "Replay app introduction tour and architecture",
                        icon = Icons.Default.Info,
                        onClick = onNavigateToOnboarding
                    )

                    if (BuildConfig.DEBUG) {
                        SettingsNavigationItem(
                            title = "Milestone Test Lab (Debug)",
                            subtitle = "Simulate streaks & test all celebration popups",
                            icon = Icons.Default.PlayArrow,
                            onClick = onNavigateToTestLab
                        )
                    }

                    SettingsNavigationItem(
                        title = "Money Manager",
                        subtitle = "v2.0 • Offline Double-Entry Engine",
                        showArrow = false,
                        icon = Icons.Default.Info,
                        onClick = {}
                    )
                }
            }

            // Tier 6: Danger Zone
            item(key = "tier_6_danger_zone") {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = finColors.expense.copy(alpha = 0.08f)
                    ),
                    border = BorderStroke(1.dp, finColors.expense.copy(alpha = 0.35f)),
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
                                imageVector = Icons.Default.Warning,
                                contentDescription = "Danger Zone",
                                tint = finColors.expense,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "DANGER ZONE",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.sp,
                                color = finColors.expense
                            )
                        }
                        Text(
                            text = "Actions here can permanently alter or overwrite custom financial ledger data. Proceed with caution.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        HorizontalDivider(color = finColors.expense.copy(alpha = 0.2f))
                        SettingsNavigationItem(
                            title = "Reset & Reseed Demo Data",
                            subtitle = "Wipe custom transactions and repopulate sample demo ledger",
                            icon = Icons.Default.Refresh,
                            showArrow = false,
                            onClick = { viewModel.setShowResetConfirmDialog(true) }
                        )
                    }
                }
            }
        }
    }

    // Generic Dialog Dispatcher
    when (activeDialog) {
        SettingsDialogType.THEME_MODE -> {
            SettingsSingleChoiceDialog(
                title = "Select Theme Mode",
                options = ThemeMode.entries,
                selectedOption = preferencesState.themeMode,
                labelProvider = { it.title },
                subtitleProvider = {
                    when (it) {
                        ThemeMode.SYSTEM -> "Follows system daylight and night mode settings"
                        ThemeMode.LIGHT -> "Always use high-contrast light theme"
                        ThemeMode.DARK -> "Always use battery-efficient dark theme"
                    }
                },
                onOptionSelected = { viewModel.setThemeMode(it) },
                onDismissRequest = { activeDialog = null }
            )
        }

        SettingsDialogType.BASE_CURRENCY -> {
            val currencyList = listOf("₹", "$", "€", "£", "¥")
            SettingsSingleChoiceDialog(
                title = "Select Base Currency",
                options = currencyList,
                selectedOption = preferencesState.currencySymbol,
                labelProvider = { symbol ->
                    when (symbol) {
                        "₹" -> "INR (₹) - Indian Rupee"
                        "$" -> "USD ($) - United States Dollar"
                        "€" -> "EUR (€) - Euro"
                        "£" -> "GBP (£) - British Pound"
                        "¥" -> "JPY (¥) - Japanese Yen"
                        else -> symbol
                    }
                },
                subtitleProvider = { "Used across all accounting calculations and reports" },
                onOptionSelected = { viewModel.setCurrencySymbol(it) },
                onDismissRequest = { activeDialog = null }
            )
        }

        SettingsDialogType.NUMBER_SCALE -> {
            SettingsSingleChoiceDialog(
                title = "Select Number Scale System",
                options = NumberScaleSystem.entries,
                selectedOption = preferencesState.numberScaleSystem,
                labelProvider = { it.displayName },
                subtitleProvider = {
                    when (it) {
                        NumberScaleSystem.INDIAN -> "Thousands (k), Lakhs (L), Crores (Cr) • e.g. ₹10k, ₹1.50L, ₹2.40Cr"
                        NumberScaleSystem.INTERNATIONAL -> "Thousands (k), Millions (M), Billions (B) • e.g. $10k, $1.50M, $2.40B"
                    }
                },
                onOptionSelected = { viewModel.setNumberScaleSystem(it) },
                onDismissRequest = { activeDialog = null }
            )
        }

        SettingsDialogType.DATE_FORMAT -> {
            val dateFormats = listOf(
                "EEE, dd MMMM yyyy",
                "EEE, dd MMM yyyy",
                "dd MMM yyyy",
                "yyyy-MM-dd"
            )
            SettingsSingleChoiceDialog(
                title = "Select Date Format",
                options = dateFormats,
                selectedOption = preferencesState.dateFormat,
                labelProvider = { format ->
                    DateUtils.formatDate(System.currentTimeMillis(), format)
                },
                subtitleProvider = { format -> "Pattern: $format" },
                onOptionSelected = { viewModel.setDateFormat(it) },
                onDismissRequest = { activeDialog = null }
            )
        }

        SettingsDialogType.FIRST_DAY_OF_WEEK -> {
            SettingsSingleChoiceDialog(
                title = "First Day of the Week",
                options = FirstDayOfWeek.entries,
                selectedOption = preferencesState.firstDayOfWeek,
                labelProvider = { it.title },
                subtitleProvider = {
                    when (it) {
                        FirstDayOfWeek.MONDAY -> "Standard ISO work-week alignment (Mon - Sun)"
                        FirstDayOfWeek.SUNDAY -> "Traditional calendar alignment (Sun - Sat)"
                    }
                },
                onOptionSelected = { viewModel.setFirstDayOfWeek(it) },
                onDismissRequest = { activeDialog = null }
            )
        }

        SettingsDialogType.FISCAL_YEAR -> {
            SettingsSingleChoiceDialog(
                title = "Fiscal Year Start Month",
                options = FiscalYearStartMonth.entries,
                selectedOption = preferencesState.fiscalYearStartMonthEnum,
                labelProvider = { it.displayName },
                subtitleProvider = {
                    when (it) {
                        FiscalYearStartMonth.APRIL -> "April 1 – March 31 • Standard in India & UK"
                        FiscalYearStartMonth.JANUARY -> "January 1 – December 31 • Calendar year"
                        FiscalYearStartMonth.JULY -> "July 1 – June 30 • Common in Australia & NZ"
                        FiscalYearStartMonth.OCTOBER -> "October 1 – September 30 • US Federal period"
                    }
                },
                onOptionSelected = { viewModel.setFiscalYearStartMonth(it) },
                onDismissRequest = { activeDialog = null }
            )
        }

        SettingsDialogType.AUTO_LOCK_TIMEOUT -> {
            SettingsSingleChoiceDialog(
                title = "Inactivity Lock Timeout",
                options = AutoLockTimeout.entries,
                selectedOption = preferencesState.autoLockTimeout,
                labelProvider = { it.title },
                subtitleProvider = {
                    when (it) {
                        AutoLockTimeout.IMMEDIATELY -> "Require fingerprint or PIN immediately upon leaving the app"
                        AutoLockTimeout.THIRTY_SECONDS -> "Allow 30 seconds to copy OTP or read messages before locking"
                        AutoLockTimeout.ONE_MINUTE -> "Allow 1 minute of background multi-tasking before locking"
                        AutoLockTimeout.FIVE_MINUTES -> "Allow up to 5 minutes before locking"
                    }
                },
                onOptionSelected = { viewModel.setAutoLockTimeout(it) },
                onDismissRequest = { activeDialog = null }
            )
        }

        SettingsDialogType.PRIVACY_SCALER -> {
            SettingsSingleChoiceDialog(
                title = "Default Privacy Scaler",
                options = PrivacyScalerMode.entries,
                selectedOption = preferencesState.privacyMode,
                labelProvider = {
                    when (it) {
                        PrivacyScalerMode.NORMAL -> "Normal (1x)"
                        PrivacyScalerMode.SCALE_10X -> "Public Scaled (10x)"
                        PrivacyScalerMode.SCALE_100X -> "Public Scaled (100x)"
                        PrivacyScalerMode.MASKED -> "Hidden (••••••)"
                    }
                },
                subtitleProvider = {
                    when (it) {
                        PrivacyScalerMode.NORMAL -> "Exact actual amounts displayed everywhere"
                        PrivacyScalerMode.SCALE_10X -> "Balances scaled down by 10 for casual public browsing"
                        PrivacyScalerMode.SCALE_100X -> "Balances scaled down by 100"
                        PrivacyScalerMode.MASKED -> "Fully masked bullet points concealing all balances"
                    }
                },
                onOptionSelected = { viewModel.setPrivacyMode(it) },
                onDismissRequest = { activeDialog = null }
            )
        }

        null -> {
            // No active dialog
        }
    }

    // Reset Database Confirmation Dialog
    if (showResetConfirmDialog) {
        AlertDialog(
            onDismissRequest = { viewModel.setShowResetConfirmDialog(false) },
            title = { Text("Reset & Reseed Database?", fontWeight = FontWeight.Bold) },
            text = {
                Text("This will wipe custom test entries and repopulate all multi-scenario financial demo data. This action is irreversible.")
            },
            confirmButton = {
                TextButton(
                    onClick = { viewModel.resetDatabase() },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Reset & Reseed", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.setShowResetConfirmDialog(false) }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun SettingsHeaderSummaryCard(
    currencySymbol: String,
    themeMode: ThemeMode,
    isBiometricEnabled: Boolean,
    autoLockTimeout: AutoLockTimeout,
    modifier: Modifier = Modifier
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
        ),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceAround,
            verticalAlignment = Alignment.CenterVertically
        ) {
            HeaderSummaryPill(
                icon = Icons.Default.Settings,
                label = "Base Currency",
                value = "$currencySymbol Currency"
            )

            HeaderSummaryPill(
                icon = Icons.Outlined.Palette,
                label = "Theme",
                value = themeMode.title
            )

            HeaderSummaryPill(
                icon = Icons.Default.Lock,
                label = "App Lock",
                value = if (isBiometricEnabled) "Active (${autoLockTimeout.title})" else "Disabled"
            )
        }
    }
}

@Composable
private fun HeaderSummaryPill(
    icon: ImageVector,
    label: String,
    value: String
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(14.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontSize = 10.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
