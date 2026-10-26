package com.fidluc.moneymanager.feature.settings

import android.content.Intent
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fidluc.moneymanager.core.ui.components.OptionSelectionSheet
import com.fidluc.moneymanager.core.ui.components.SelectionOption
import com.fidluc.moneymanager.core.ui.components.SettingsGroup
import com.fidluc.moneymanager.core.ui.components.SettingsNavigationItem
import com.fidluc.moneymanager.core.ui.components.SettingsSwitchItem
import com.fidluc.moneymanager.core.ui.icons.Bookmark
import com.fidluc.moneymanager.core.ui.icons.CalendarMonth
import com.fidluc.moneymanager.core.ui.icons.FormatListBulleted
import com.fidluc.moneymanager.core.ui.icons.Palette
import com.fidluc.moneymanager.core.ui.icons.Storage
import com.fidluc.moneymanager.core.ui.privacy.PrivacyScalerMode
import com.fidluc.moneymanager.core.utils.DateUtils
import com.fidluc.moneymanager.data.database.entity.EnvelopeEntity
import com.fidluc.moneymanager.data.database.entity.EnvelopeRuleEntity
import com.fidluc.moneymanager.data.database.model.RuleType
import com.fidluc.moneymanager.ui.theme.financialColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onNavigateToDebtLoans: () -> Unit = {},
    onNavigateToScheduledRules: () -> Unit = {},
    onNavigateToSavedTemplates: () -> Unit = {},
    onNavigateToDataPortability: () -> Unit = {},
    onNavigateToOnboarding: () -> Unit = {},
    onNavigateToEnvelopeRules: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val preferencesState by viewModel.preferencesUiState.collectAsStateWithLifecycle()
    val userMessage by viewModel.userMessage.collectAsStateWithLifecycle()
    val showResetConfirmDialog by viewModel.showResetConfirmDialog.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val finColors = MaterialTheme.financialColors

    var showCurrencyDialog by remember { mutableStateOf(false) }
    var showPrivacyModeDialog by remember { mutableStateOf(false) }
    var showDateFormatDialog by remember { mutableStateOf(false) }
    var showRulesSheet by remember { mutableStateOf(false) }

    LaunchedEffect(userMessage) {
        userMessage?.let {
            snackbarHostState.showSnackbar(it)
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
                        color = MaterialTheme.colorScheme.onSurface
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
                        subtitle = if (preferencesState.isDarkTheme) "Dark palette enabled" else "Light palette enabled",
                        checked = preferencesState.isDarkTheme,
                        icon = Icons.Outlined.Palette,
                        onCheckedChange = { viewModel.toggleDarkTheme(it) }
                    )

                    SettingsNavigationItem(
                        title = "Base Currency",
                        subtitle = "Select symbol for accounting calculations",
                        trailingText = preferencesState.currencySymbol,
                        icon = Icons.Default.Settings,
                        onClick = { showCurrencyDialog = true }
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
                        onClick = { showPrivacyModeDialog = true }
                    )

                    SettingsNavigationItem(
                        title = "Date Format",
                        subtitle = DateUtils.formatDate(
                            System.currentTimeMillis(),
                            preferencesState.dateFormat
                        ),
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
                        checked = preferencesState.isBiometricEnabled,
                        icon = Icons.Default.Lock,
                        onCheckedChange = { viewModel.toggleBiometricLock(it) }
                    )
                }
            }

            // Group 3: Management
            item {
                SettingsGroup(title = "Management") {
                    SettingsNavigationItem(
                        title = "Envelope Allocation Rules",
                        subtitle = "Configure automated income percentage & fixed split rules",
                        icon = Icons.Outlined.FormatListBulleted,
                        onClick = onNavigateToEnvelopeRules
                    )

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

            // Group 4: System & Support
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

    // Currency Selection Sheet
    if (showCurrencyDialog) {
        val currencyOptions = listOf(
            SelectionOption("₹", "INR (₹)", "Indian Rupee"),
            SelectionOption("$", "USD ($)", "United States Dollar"),
            SelectionOption("€", "EUR (€)", "Euro"),
            SelectionOption("£", "GBP (£)", "British Pound"),
            SelectionOption("¥", "JPY (¥)", "Japanese Yen")
        )
        OptionSelectionSheet(
            title = "Select Base Currency",
            subtitle = "Used across all accounting calculations and reports",
            options = currencyOptions,
            selectedOption = preferencesState.currencySymbol,
            onOptionSelected = { viewModel.setCurrencySymbol(it) },
            onDismissRequest = { showCurrencyDialog = false }
        )
    }

    // Privacy Scaler Mode Sheet
    if (showPrivacyModeDialog) {
        val privacyOptions = listOf(
            SelectionOption(
                PrivacyScalerMode.NORMAL,
                "Normal (1x)",
                "Exact actual amounts displayed"
            ),
            SelectionOption(
                PrivacyScalerMode.SCALE_10X,
                "Public Scaled (10x)",
                "Amounts scaled down by 10"
            ),
            SelectionOption(
                PrivacyScalerMode.SCALE_100X,
                "Public Scaled (100x)",
                "Amounts scaled down by 100"
            ),
            SelectionOption(
                PrivacyScalerMode.MASKED,
                "Hidden (••••••)",
                "Fully masked bullets concealing data"
            )
        )
        OptionSelectionSheet(
            title = "Default Privacy Scaler",
            subtitle = "Controls default visibility for viewing balances in public",
            options = privacyOptions,
            selectedOption = preferencesState.privacyMode,
            onOptionSelected = { viewModel.setPrivacyMode(it) },
            onDismissRequest = { showPrivacyModeDialog = false }
        )
    }

    // Date Format Sheet
    if (showDateFormatDialog) {
        val dateOptions = listOf(
            SelectionOption("EEE, dd MMMM yyyy", "Full Date with Day", "Mon, 24 October 2026"),
            SelectionOption("EEE, dd MMM yyyy", "Standard Medium Date", "Mon, 24 Oct 2026"),
            SelectionOption("dd MMM yyyy", "Compact Date", "24 Oct 2026"),
            SelectionOption("yyyy-MM-dd", "ISO Numeric", "2026-10-24")
        )
        OptionSelectionSheet(
            title = "Select Date Format",
            subtitle = "Affects transactions, ledger streams, and calendar views",
            options = dateOptions,
            selectedOption = preferencesState.dateFormat,
            onOptionSelected = { viewModel.setDateFormat(it) },
            onDismissRequest = { showDateFormatDialog = false }
        )
    }

    // Modal Sheet: Envelope Allocation Rules Manager
    if (showRulesSheet) {
        val databaseStats by viewModel.databaseStatsUiState.collectAsStateWithLifecycle()
        ModalBottomSheet(
            onDismissRequest = { showRulesSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ) {
            EnvelopeRulesSheetContent(
                rules = databaseStats.envelopeRules,
                envelopes = databaseStats.envelopes,
                onSaveRule = { rule -> viewModel.saveEnvelopeRule(rule) },
                onDeleteRule = { rule -> viewModel.deleteEnvelopeRule(rule) },
                onDismiss = { showRulesSheet = false }
            )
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
private fun EnvelopeRulesSheetContent(
    rules: List<EnvelopeRuleEntity>,
    envelopes: List<EnvelopeEntity>,
    onSaveRule: (EnvelopeRuleEntity) -> Unit,
    onDeleteRule: (EnvelopeRuleEntity) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedEnvIndex by remember { mutableStateOf(0) }
    var selectedRuleType by remember { mutableStateOf(RuleType.PERCENTAGE) }
    var valueText by remember { mutableStateOf("") }
    val finColors = MaterialTheme.financialColors

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 12.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "Envelope Allocation Rules",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            IconButton(onClick = onDismiss) {
                Icon(Icons.Default.Info, contentDescription = "Close")
            }
        }

        Text(
            "Create New Allocation Rule",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = finColors.income
        )

        if (envelopes.isNotEmpty()) {
            Text(
                "Select Target Envelope:",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            envelopes.forEachIndexed { idx, env ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { selectedEnvIndex = idx }
                        .padding(vertical = 4.dp)
                ) {
                    RadioButton(
                        selected = selectedEnvIndex == idx,
                        onClick = { selectedEnvIndex = idx }
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        env.name,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            OutlinedTextField(
                value = valueText,
                onValueChange = { valueText = it },
                label = { Text("Value (${if (selectedRuleType == RuleType.PERCENTAGE) "%" else "₹"})") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )

            Button(
                onClick = {
                    val num = valueText.toDoubleOrNull() ?: return@Button
                    val targetEnv = envelopes.getOrNull(selectedEnvIndex) ?: return@Button
                    onSaveRule(
                        EnvelopeRuleEntity(
                            envelopeId = targetEnv.id,
                            ruleType = selectedRuleType,
                            allocationValue = num
                        )
                    )
                    valueText = ""
                },
                colors = ButtonDefaults.buttonColors(containerColor = finColors.income),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("+ Add Allocation Rule", fontWeight = FontWeight.Bold)
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Text(
            "Active Rules List (${rules.size})",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        if (rules.isEmpty()) {
            Text(
                "No envelope allocation rules created yet.",
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            rules.forEach { rule ->
                val envName = envelopes.find { it.id == rule.envelopeId }?.name
                    ?: "Envelope #${rule.envelopeId}"
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(
                            alpha = 0.5f
                        )
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                envName,
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Text(
                                "${rule.allocationValue}% of Income",
                                fontSize = 11.sp,
                                color = finColors.income,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        IconButton(onClick = { onDeleteRule(rule) }) {
                            Icon(
                                Icons.Default.Delete,
                                contentDescription = "Delete",
                                tint = finColors.rose,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))
    }
}
