package com.fidluc.moneymanager.feature.envelopes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material3.FilterChip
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
import androidx.compose.runtime.rememberCoroutineScope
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
import com.fidluc.moneymanager.core.ui.help.HelpTopic
import com.fidluc.moneymanager.core.ui.help.InfoIconButton
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.data.database.model.EnvelopeType
import com.fidluc.moneymanager.data.database.model.RolloverMode
import com.fidluc.moneymanager.feature.accounts.AccountCategoryHubViewModel
import com.fidluc.moneymanager.ui.theme.financialColors
import kotlinx.coroutines.launch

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
    val envelopesUiState by viewModel.envelopesUiState.collectAsStateWithLifecycle()
    val availableUnallocated = envelopesUiState.unallocatedCash
    val snackbarHostState = remember { SnackbarHostState() }
    val snackbarScope = rememberCoroutineScope()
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

    val isEditMode = envelopeId != null && envelopeId > 0L
    var prefilledEnvelopeId by remember { mutableStateOf<Long?>(null) }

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
                prefilledEnvelopeId = envelopeId
            } else {
                snackbarHostState.showSnackbar("Envelope not found. It may have been removed.")
                onNavigateBack()
            }
        }
    }

    LaunchedEffect(Unit) {
        viewModel.userMessage.collect { msg ->
            if (msg.contains("exists", ignoreCase = true)) {
                nameError = msg
            } else {
                snackbarHostState.showSnackbar(msg)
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
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = "Purpose & Classification",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                InfoIconButton(
                    topic = HelpTopic.ENVELOPE_PURPOSE_AND_ROLLOVER,
                    compact = true
                )
            }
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
                val isExceeding = availableUnallocated in 0.0..<initBal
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
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = "Month-End Handling",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                InfoIconButton(
                    topic = HelpTopic.ENVELOPE_PURPOSE_AND_ROLLOVER,
                    compact = true
                )
            }
            androidx.compose.foundation.layout.FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                FilterChip(
                    selected = selectedRolloverMode == RolloverMode.ACCUMULATE,
                    onClick = { selectedRolloverMode = RolloverMode.ACCUMULATE },
                    label = { Text("Accumulate / Retain") }
                )
                FilterChip(
                    selected = selectedRolloverMode == RolloverMode.SWEEP_TO_POOL,
                    onClick = { selectedRolloverMode = RolloverMode.SWEEP_TO_POOL },
                    label = { Text("Sweep to Pool") }
                )
            }
            Text(
                text = when (selectedRolloverMode) {
                    RolloverMode.ACCUMULATE -> "Carries surplus unspent funds into the next calendar month"
                    RolloverMode.SWEEP_TO_POOL -> "Zeroes out envelope at month-end and returns surplus to unallocated cash pool"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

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

            val isEditPrefillReady = !isEditMode || prefilledEnvelopeId == envelopeId
            Button(
                onClick = {
                    if (name.isBlank()) {
                        nameError = "Name cannot be blank"
                        return@Button
                    }
                    val target = if (targetText.isBlank()) 0.0 else targetText.toDoubleOrNull()
                    if (target == null || !target.isFinite() || target < 0.0) {
                        snackbarScope.launch { snackbarHostState.showSnackbar("Enter a valid non-negative target budget") }
                        return@Button
                    }
                    val cap = if (capText.isBlank()) 0.0 else capText.toDoubleOrNull()
                    if (cap == null || !cap.isFinite() || cap < 0.0) {
                        snackbarScope.launch { snackbarHostState.showSnackbar("Enter a valid non-negative cap limit") }
                        return@Button
                    }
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
                        val initBal =
                            if (initialBalanceText.isBlank()) 0.0 else initialBalanceText.toDoubleOrNull()
                        if (initBal == null || !initBal.isFinite() || initBal < 0.0) {
                            snackbarScope.launch { snackbarHostState.showSnackbar("Enter a valid non-negative opening allocation") }
                            return@Button
                        }
                        if (initBal > availableUnallocated) {
                            snackbarScope.launch { snackbarHostState.showSnackbar("Initial allocation exceeds available unallocated cash") }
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
                enabled = isEditPrefillReady && name.isNotBlank() && (isEditMode || initialBalanceText.isBlank() || (initialBalanceText.toDoubleOrNull()
                    ?.let { it.isFinite() && it >= 0.0 && it <= availableUnallocated } == true)),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 50.dp)
            ) {
                Text(
                    if (isEditMode) "Save Changes" else "Create Envelope",
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

