package com.fidluc.moneymanager.feature.settings

import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fidluc.moneymanager.core.ui.components.SettingsGroup
import com.fidluc.moneymanager.core.ui.components.SettingsNavigationItem
import com.fidluc.moneymanager.core.ui.components.SettingsSwitchItem
import com.fidluc.moneymanager.core.ui.icons.Bookmark
import com.fidluc.moneymanager.core.ui.icons.Palette
import com.fidluc.moneymanager.core.ui.icons.Storage
import com.fidluc.moneymanager.core.ui.icons.CalendarMonth
import com.fidluc.moneymanager.core.ui.privacy.PrivacyScalerMode
import com.fidluc.moneymanager.ui.theme.financialColors

/**
 * Settings & System Preferences screen inspired by TimeSheet design system.
 * Features grouped cards, clean toggles, full-screen management destinations,
 * and zero scattered duplicate settings.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(),
    onNavigateToOnboarding: () -> Unit = {},
    onNavigateToScheduledRules: () -> Unit = {},
    onNavigateToSavedTemplates: () -> Unit = {},
    onNavigateToDataPortability: () -> Unit = {},
    onNavigateToDebtLoans: () -> Unit = {}
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val finColors = MaterialTheme.financialColors
    val context = LocalContext.current

    var showCurrencyDialog by remember { mutableStateOf(false) }
    var showPrivacyModeDialog by remember { mutableStateOf(false) }
    var showTimeFormatDialog by remember { mutableStateOf(false) }
    var showDateFormatDialog by remember { mutableStateOf(false) }

    LaunchedEffect(uiState.userMessage) {
        uiState.userMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearUserMessage()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Settings",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = MaterialTheme.colorScheme.background,
        modifier = modifier.fillMaxSize()
    ) { innerPadding ->
        LazyColumn(
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = innerPadding.calculateTopPadding() + 4.dp,
                bottom = innerPadding.calculateBottomPadding() + 80.dp
            ),
            modifier = Modifier.fillMaxSize()
        ) {
            // Group 1: General Preferences
            item {
                SettingsGroup(title = "General Preferences") {
                    SettingsSwitchItem(
                        title = "Dark Theme",
                        subtitle = if (uiState.isDarkTheme) "Dark palette enabled" else "Light palette enabled",
                        checked = uiState.isDarkTheme,
                        icon = Icons.Outlined.Palette,
                        onCheckedChange = { viewModel.toggleDarkTheme(it) }
                    )

                    SettingsNavigationItem(
                        title = "Base Currency",
                        subtitle = "Select symbol for accounting calculations",
                        trailingText = uiState.currencySymbol,
                        icon = Icons.Default.Settings,
                        onClick = { showCurrencyDialog = true }
                    )

                    SettingsNavigationItem(
                        title = "Privacy Display Scaler",
                        subtitle = when (uiState.privacyMode) {
                            PrivacyScalerMode.NORMAL -> "Normal (1x)"
                            PrivacyScalerMode.SCALE_10X -> "Public Scaled (10x)"
                            PrivacyScalerMode.SCALE_100X -> "Public Scaled (100x)"
                            PrivacyScalerMode.MASKED -> "Hidden (••••••)"
                        },
                        icon = Icons.Default.Lock,
                        onClick = { showPrivacyModeDialog = true }
                    )

                    SettingsNavigationItem(
                        title = "Time Format",
                        subtitle = if (uiState.timeFormat == "24h") "24-Hour Military (14:30)" else "12-Hour Standard (02:30 PM)",
                        trailingText = uiState.timeFormat.uppercase(),
                        icon = Icons.Default.Info,
                        onClick = { showTimeFormatDialog = true }
                    )

                    SettingsNavigationItem(
                        title = "Date Format",
                        subtitle = com.fidluc.moneymanager.core.utils.DateUtils.formatDate(System.currentTimeMillis(), uiState.dateFormat),
                        icon = Icons.Outlined.CalendarMonth,
                        onClick = { showDateFormatDialog = true }
                    )
                }
            }

            // Group 2: Security & App Lock
            item {
                SettingsGroup(title = "Security & Protection") {
                    SettingsSwitchItem(
                        title = "Biometric / PIN Screen Lock",
                        subtitle = "Require authentication when resuming app from background",
                        checked = uiState.isBiometricEnabled,
                        icon = Icons.Default.Lock,
                        onCheckedChange = { viewModel.toggleBiometricLock(it) }
                    )
                }
            }

            // Group 3: Infrequent Management (Deduplicated Destinations)
            item {
                SettingsGroup(title = "Management") {
                    SettingsNavigationItem(
                        title = "Personal Lending & Debts",
                        subtitle = "Track money lent to or borrowed from contacts",
                        icon = Icons.Default.Info,
                        onClick = onNavigateToDebtLoans
                    )

                    SettingsNavigationItem(
                        title = "Scheduled Transactions",
                        subtitle = "Manage automated salary, rent, and utility rules",
                        icon = Icons.Default.Refresh,
                        onClick = onNavigateToScheduledRules
                    )

                    SettingsNavigationItem(
                        title = "Transaction Templates",
                        subtitle = "Manage 1-tap reusable voucher templates",
                        icon = Icons.Filled.Bookmark,
                        onClick = onNavigateToSavedTemplates
                    )

                    SettingsNavigationItem(
                        title = "Data Management & Backup",
                        subtitle = "Encrypted SQLite backup, SAF CSV/JSON export & restore",
                        icon = Icons.Filled.Storage,
                        onClick = onNavigateToDataPortability
                    )
                }
            }

            // Group 4: System & Maintenance
            item {
                SettingsGroup(title = "System & Support") {
                    SettingsNavigationItem(
                        title = "Reset & Reseed Demo Data",
                        subtitle = "Reinitialize database with clean 8-scenario seed ledger",
                        icon = Icons.Default.Refresh,
                        onClick = { viewModel.setShowResetConfirmDialog(true) }
                    )

                    SettingsNavigationItem(
                        title = "Onboarding Walkthrough",
                        subtitle = "Replay app introduction and tutorial",
                        icon = Icons.Default.Info,
                        onClick = onNavigateToOnboarding
                    )

                    SettingsNavigationItem(
                        title = "Privacy Policy",
                        subtitle = "100% Offline Bank-Grade Privacy Policy",
                        icon = Icons.Default.Lock,
                        onClick = {
                            try {
                                val intent = Intent(
                                    Intent.ACTION_VIEW,
                                    "https://kingas6583-solutions.blogspot.com/p/privacy-policy.html".toUri()
                                )
                                context.startActivity(intent)
                            } catch (_: Exception) {}
                        }
                    )

                    SettingsNavigationItem(
                        title = "Money Manager",
                        subtitle = "v2.0 • Offline Modified Double-Entry Accounting Engine",
                        showArrow = false,
                        icon = Icons.Default.Info,
                        onClick = {}
                    )
                }
            }
        }
    }

    // Currency Selection Dialog
    if (showCurrencyDialog) {
        val currencies = listOf("₹" to "INR (₹)", "$" to "USD ($)", "€" to "EUR (€)", "£" to "GBP (£)", "¥" to "JPY (¥)")
        AlertDialog(
            onDismissRequest = { showCurrencyDialog = false },
            title = { Text("Select Base Currency", fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    currencies.forEach { (sym, label) ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    viewModel.setCurrencySymbol(sym)
                                    showCurrencyDialog = false
                                }
                                .padding(vertical = 10.dp)
                        ) {
                            RadioButton(
                                selected = uiState.currencySymbol == sym,
                                onClick = null
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(label, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showCurrencyDialog = false }) { Text("Close") }
            }
        )
    }

    // Privacy Scaler Mode Dialog
    if (showPrivacyModeDialog) {
        AlertDialog(
            onDismissRequest = { showPrivacyModeDialog = false },
            title = { Text("Privacy Scaler Mode", fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    val modes = listOf<Pair<PrivacyScalerMode, String>>(
                        PrivacyScalerMode.NORMAL to "Normal (1x actual amounts)",
                        PrivacyScalerMode.SCALE_10X to "Public 10x (Scales down amounts by 10)",
                        PrivacyScalerMode.SCALE_100X to "Public 100x (Scales down amounts by 100)",
                        PrivacyScalerMode.MASKED to "Hidden (Masked with ••••••)"
                    )
                    modes.forEach { (mode, label) ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    viewModel.setPrivacyMode(mode)
                                    showPrivacyModeDialog = false
                                }
                                .padding(vertical = 10.dp)
                        ) {
                            RadioButton(
                                selected = uiState.privacyMode == mode,
                                onClick = null
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(label, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showPrivacyModeDialog = false }) { Text("Close") }
            }
        )
    }

    // Time Format Dialog
    if (showTimeFormatDialog) {
        AlertDialog(
            onDismissRequest = { showTimeFormatDialog = false },
            title = { Text("Time Format", fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    listOf("12h" to "12-Hour (02:30 PM)", "24h" to "24-Hour (14:30)").forEach { (fmt, label) ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    viewModel.setTimeFormat(fmt)
                                    showTimeFormatDialog = false
                                }
                                .padding(vertical = 10.dp)
                        ) {
                            RadioButton(
                                selected = uiState.timeFormat == fmt,
                                onClick = null
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(label, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showTimeFormatDialog = false }) { Text("Close") }
            }
        )
    }

    // Date Format Dialog
    if (showDateFormatDialog) {
        AlertDialog(
            onDismissRequest = { showDateFormatDialog = false },
            title = { Text("Select Date Format", fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    val formats = listOf(
                        "EEE, dd MMMM yyyy" to "Mon, 24 October 2026",
                        "EEE, dd MMM yyyy" to "Mon, 24 Oct 2026",
                        "dd MMM yyyy" to "24 Oct 2026",
                        "yyyy-MM-dd" to "2026-10-24"
                    )
                    formats.forEach { (pattern, preview) ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    viewModel.setDateFormat(pattern)
                                    showDateFormatDialog = false
                                }
                                .padding(vertical = 10.dp)
                        ) {
                            RadioButton(
                                selected = uiState.dateFormat == pattern,
                                onClick = null
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(preview, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showDateFormatDialog = false }) { Text("Close") }
            }
        )
    }

    // Reset Database Confirmation Dialog
    if (uiState.showResetConfirmDialog) {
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
