package com.fidluc.moneymanager.feature.envelopes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fidluc.moneymanager.core.ui.components.AppScreenContainer
import com.fidluc.moneymanager.core.ui.components.EditorTopBar
import com.fidluc.moneymanager.core.ui.components.MoneyManagerTextField
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.data.database.model.EnvelopeType
import com.fidluc.moneymanager.data.database.model.RolloverMode
import com.fidluc.moneymanager.feature.accounts.AccountCategoryHubViewModel
import com.fidluc.moneymanager.ui.theme.financialColors

/**
 * Dedicated full-screen creation and editing view for virtual budget envelopes.
 * Supports initial balance seeding, rollover policy, envelope classification,
 * and anti-stealing reserve protection.
 * Zero popup alerts, zero emojis, 100% full-screen navigation with clear Back Arrow.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateEnvelopeScreen(
    viewModel: AccountCategoryHubViewModel,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
    envelopeId: Long? = null
) {
    val userMessage by viewModel.userMessage.collectAsStateWithLifecycle()
    val envelopesUiState by viewModel.envelopesUiState.collectAsStateWithLifecycle()
    val availableUnallocated = envelopesUiState.unallocatedCash
    val snackbarHostState = remember { SnackbarHostState() }
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors

    var nameError by remember { mutableStateOf<String?>(null) }
    var name by remember { mutableStateOf("") }
    var targetText by remember { mutableStateOf("") }
    var capText by remember { mutableStateOf("") }
    var initialBalanceText by remember { mutableStateOf("") }
    var selectedEnvelopeType by remember { mutableStateOf(EnvelopeType.SPENDING) }
    var selectedRolloverMode by remember { mutableStateOf(RolloverMode.ACCUMULATE) }
    var isProtected by remember { mutableStateOf(false) }

    var envelopeTypeExpanded by remember { mutableStateOf(false) }
    var rolloverExpanded by remember { mutableStateOf(false) }

    val isEditMode = envelopeId != null && envelopeId > 0L

    LaunchedEffect(envelopeId) {
        if (envelopeId != null && envelopeId > 0L) {
            val entity = viewModel.getEnvelopeById(envelopeId)
            if (entity != null) {
                name = entity.name
                targetText =
                    if (entity.targetMonthlyBudget > 0.0) entity.targetMonthlyBudget.toString() else ""
                capText = if (entity.capAmount > 0.0) entity.capAmount.toString() else ""
                selectedEnvelopeType = entity.envelopeType
                selectedRolloverMode = entity.rolloverMode
                isProtected = entity.isProtected
            }
        }
    }

    LaunchedEffect(userMessage) {
        userMessage?.let { msg ->
            if (msg.contains("exists", ignoreCase = true)) {
                nameError = msg
                viewModel.clearUserMessage()
            } else {
                snackbarHostState.showSnackbar(msg)
                viewModel.clearUserMessage()
            }
        }
    }

    AppScreenContainer(
        topBar = {
            EditorTopBar(
                title = if (isEditMode) "Edit Budget Envelope" else "Create Budget Envelope",
                onDismiss = onNavigateBack
            )
        },
        snackbarHostState = snackbarHostState,
        isStandalone = true,
        modifier = modifier.fillMaxSize()
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .padding(innerPadding)
                .fillMaxSize()
                .imePadding()
                .padding(horizontal = 20.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Spacer(modifier = Modifier.height(8.dp))

            MoneyManagerTextField(
                value = name,
                onValueChange = { name = it; nameError = null },
                label = "Envelope Name",
                placeholder = "e.g. Groceries, Emergency",
                singleLine = true,
                isError = nameError != null,
                supportingText = {
                    nameError?.let {
                        Text(
                            it,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                },
                modifier = Modifier.fillMaxWidth()
            )

            // Envelope Type Dropdown
            ExposedDropdownMenuBox(
                expanded = envelopeTypeExpanded,
                onExpandedChange = { envelopeTypeExpanded = it },
                modifier = Modifier.fillMaxWidth()
            ) {
                MoneyManagerTextField(
                    value = when (selectedEnvelopeType) {
                        EnvelopeType.SPENDING -> "Spending / Expense"
                        EnvelopeType.SAVINGS_GOAL -> "Savings Goal"
                        EnvelopeType.ASSET_RESERVE -> "Asset Reserve"
                        EnvelopeType.DEBT_PAYOFF -> "Debt Payoff"
                    },
                    onValueChange = {},
                    readOnly = true,
                    label = "Envelope Purpose / Classification",
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = envelopeTypeExpanded) },
                    modifier = Modifier
                        .menuAnchor(
                            type = ExposedDropdownMenuAnchorType.PrimaryNotEditable,
                            enabled = true
                        )
                        .fillMaxWidth()
                )
                ExposedDropdownMenu(
                    expanded = envelopeTypeExpanded,
                    onDismissRequest = { envelopeTypeExpanded = false }
                ) {
                    EnvelopeType.entries.forEach { type ->
                        DropdownMenuItem(
                            text = {
                                Column {
                                    Text(
                                        text = when (type) {
                                            EnvelopeType.SPENDING -> "Spending / Expense"
                                            EnvelopeType.SAVINGS_GOAL -> "Savings Goal"
                                            EnvelopeType.ASSET_RESERVE -> "Asset Reserve"
                                            EnvelopeType.DEBT_PAYOFF -> "Debt Payoff"
                                        },
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = when (type) {
                                            EnvelopeType.SPENDING -> "Standard operational expenses and daily outlays"
                                            EnvelopeType.SAVINGS_GOAL -> "Multi-month savings targets and milestones"
                                            EnvelopeType.ASSET_RESERVE -> "Capital replacement and depreciation reserves"
                                            EnvelopeType.DEBT_PAYOFF -> "Dedicated loan and debt amortizations"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            },
                            onClick = {
                                selectedEnvelopeType = type
                                envelopeTypeExpanded = false
                            }
                        )
                    }
                }
            }

            MoneyManagerTextField(
                value = targetText,
                onValueChange = { targetText = it },
                label = "Monthly Budget Target (${formatter.currencySymbol})",
                placeholder = "e.g. 5000",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            MoneyManagerTextField(
                value = capText,
                onValueChange = { capText = it },
                label = "Cap Amount / Max Allocation Limit (${formatter.currencySymbol}) (Optional)",
                placeholder = "Max limit (or 0 for none)",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            // Initial Balance (Only visible when creating a new envelope)
            if (!isEditMode) {
                val initBal = initialBalanceText.toDoubleOrNull() ?: 0.0
                val isExceeding = initBal > availableUnallocated && availableUnallocated >= 0.0
                MoneyManagerTextField(
                    value = initialBalanceText,
                    onValueChange = { initialBalanceText = it },
                    label = "Starting Balance Allocation (${formatter.currencySymbol}) (Optional)",
                    placeholder = "Initial amount",
                    isError = isExceeding,
                    supportingText = {
                        Text(
                            text = if (isExceeding) {
                                "Exceeds available unallocated cash (${
                                    formatter.formatOverview(
                                        availableUnallocated
                                    )
                                })"
                            } else {
                                "Available in unallocated cash: ${
                                    formatter.formatOverview(
                                        availableUnallocated
                                    )
                                }"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isExceeding) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            // Month-End Rollover Mode Dropdown
            ExposedDropdownMenuBox(
                expanded = rolloverExpanded,
                onExpandedChange = { rolloverExpanded = it },
                modifier = Modifier.fillMaxWidth()
            ) {
                MoneyManagerTextField(
                    value = when (selectedRolloverMode) {
                        RolloverMode.ACCUMULATE -> "Accumulate / Retain Balance"
                        RolloverMode.SWEEP_TO_POOL -> "Sweep Unspent to Unallocated Pool"
                    },
                    onValueChange = {},
                    readOnly = true,
                    label = "Month-End Rollover Policy",
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = rolloverExpanded) },
                    modifier = Modifier
                        .menuAnchor(
                            type = ExposedDropdownMenuAnchorType.PrimaryNotEditable,
                            enabled = true
                        )
                        .fillMaxWidth()
                )
                ExposedDropdownMenu(
                    expanded = rolloverExpanded,
                    onDismissRequest = { rolloverExpanded = false }
                ) {
                    RolloverMode.entries.forEach { mode ->
                        DropdownMenuItem(
                            text = {
                                Column {
                                    Text(
                                        text = when (mode) {
                                            RolloverMode.ACCUMULATE -> "Accumulate / Retain Balance"
                                            RolloverMode.SWEEP_TO_POOL -> "Sweep Unspent to Unallocated Pool"
                                        },
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = when (mode) {
                                            RolloverMode.ACCUMULATE -> "Carries surplus unspent funds into the next calendar month"
                                            RolloverMode.SWEEP_TO_POOL -> "Zeroes out envelope at month-end and returns surplus to unallocated cash pool"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            },
                            onClick = {
                                selectedRolloverMode = mode
                                rolloverExpanded = false
                            }
                        )
                    }
                }
            }

            // Anti-Stealing Protection Switch
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Protected Reserve Envelope",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "Enforces anti-stealing safeguard. Inter-envelope transfers cannot debit funds out of this envelope to cover other expenses.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            lineHeight = 16.sp
                        )
                    }
                    Switch(
                        checked = isProtected,
                        onCheckedChange = { isProtected = it },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = finColors.gold,
                            checkedTrackColor = finColors.gold.copy(alpha = 0.4f)
                        )
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Button(
                onClick = {
                    if (name.isBlank()) {
                        nameError = "Name cannot be blank"
                        return@Button
                    }
                    val target = targetText.toDoubleOrNull() ?: 0.0
                    val cap = capText.toDoubleOrNull() ?: 0.0
                    if (isEditMode) {
                        viewModel.updateEnvelope(
                            envelopeId = envelopeId,
                            name = name,
                            targetAmount = target,
                            capAmount = cap,
                            rolloverMode = selectedRolloverMode,
                            envelopeType = selectedEnvelopeType,
                            isProtected = isProtected,
                            onSuccess = onNavigateBack
                        )
                    } else {
                        val initBal = initialBalanceText.toDoubleOrNull() ?: 0.0
                        if (initBal > availableUnallocated) {
                            return@Button
                        }
                        viewModel.createEnvelope(
                            name = name,
                            targetAmount = target,
                            capAmount = cap,
                            rolloverMode = selectedRolloverMode,
                            envelopeType = selectedEnvelopeType,
                            isProtected = isProtected,
                            initialBalance = initBal,
                            onSuccess = onNavigateBack
                        )
                    }
                },
                enabled = name.isNotBlank() && (isEditMode || (initialBalanceText.toDoubleOrNull()
                    ?: 0.0) <= availableUnallocated),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
            ) {
                Text(
                    if (isEditMode) "Save Changes" else "Create Envelope",
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

