package com.fidluc.moneymanager.feature.templates

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import com.fidluc.moneymanager.core.ui.components.CalculatorBottomSheet
import com.fidluc.moneymanager.core.ui.components.EditorTopBar
import com.fidluc.moneymanager.core.ui.components.SearchableBottomSheetSelector
import com.fidluc.moneymanager.core.ui.components.rememberCurrencyVisualTransformation
import com.fidluc.moneymanager.core.ui.icons.Calculate
import com.fidluc.moneymanager.core.utils.FinancialMathUtils
import com.fidluc.moneymanager.core.utils.NumericInputGrouping
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.ui.theme.financialColors

/**
 * Full-screen route for creating or editing a 1-tap entry bookmark template.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateTemplateScreen(
    viewModel: CreateTemplateViewModel,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val finColors = MaterialTheme.financialColors
    var showDiscardConfirmDialog by remember { mutableStateOf(false) }
    val handleDismiss: () -> Unit = {
        if ((uiState.title.isNotBlank() || uiState.amountInput.isNotBlank()) && !uiState.isSaved) {
            showDiscardConfirmDialog = true
        } else {
            onNavigateBack()
        }
    }

    if (showDiscardConfirmDialog) {
        com.fidluc.moneymanager.core.ui.components.ConfirmationDialog(
            title = "Discard Template Changes",
            message = "You have unsaved template changes. Discard and go back?",
            confirmButtonText = "Discard",
            isDestructive = true,
            onConfirm = {
                showDiscardConfirmDialog = false
                onNavigateBack()
            },
            onDismiss = { showDiscardConfirmDialog = false }
        )
    }

    LaunchedEffect(uiState.isSaved) {
        if (uiState.isSaved) {
            onNavigateBack()
        }
    }

    LaunchedEffect(Unit) {
        viewModel.errorMessage.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    AppScreenContainer(
        modifier = modifier.fillMaxSize(),
        topBar = {
            val isEdit = (uiState.templateId ?: 0L) > 0L
            EditorTopBar(
                title = if (isEdit) "Edit Template" else "New Template",
                onDismiss = handleDismiss,
                actions = {
                    IconButton(
                        onClick = { viewModel.onSaveTemplate() },
                        enabled = !uiState.isSaving
                    ) {
                        if (uiState.isSaving) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = "Save"
                            )
                        }
                    }
                }
            )
        },
        snackbarHostState = snackbarHostState,
        isStandalone = true
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Transaction Type Selector Chips
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf("EXPENSE", "INCOME", "TRANSFER").forEach { type ->
                    val isSelected = uiState.transactionType.equals(type, ignoreCase = true)
                    val chipColor = when (type) {
                        "INCOME" -> finColors.income
                        "TRANSFER" -> finColors.transfer
                        else -> finColors.expense
                    }

                    FilterChip(
                        selected = isSelected,
                        onClick = { viewModel.onTransactionTypeChange(type) },
                        label = { Text(type, fontWeight = FontWeight.Bold, fontSize = 12.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = chipColor.copy(alpha = 0.2f),
                            selectedLabelColor = chipColor
                        )
                    )
                }
            }

            // Title input
            OutlinedTextField(
                value = uiState.title,
                onValueChange = { viewModel.onTitleChange(it) },
                label = { Text("Template Title *") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            // Amount input (optional)
            var showAmountCalculator by remember { mutableStateOf(false) }
            OutlinedTextField(
                value = uiState.amountInput,
                onValueChange = {
                    viewModel.onAmountChange(
                        NumericInputGrouping.sanitizeDecimalInput(it, maxDecimals = 2)
                    )
                },
                label = { Text("Default Amount (Optional)") },
                placeholder = { Text("0.00 (blank for variable)") },
                trailingIcon = {
                    IconButton(onClick = {
                        showAmountCalculator = true
                    }) {
                        Icon(
                            imageVector = Icons.Filled.Calculate,
                            contentDescription = "Open Calculator",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                visualTransformation = rememberCurrencyVisualTransformation(),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            if (showAmountCalculator) {
                CalculatorBottomSheet(
                    initialExpression = uiState.amountInput,
                    onDismiss = { showAmountCalculator = false },
                    onApply = { evaluated, _ ->
                        if (evaluated.isFinite() && evaluated >= 0.0) {
                            viewModel.onAmountChange(
                                FinancialMathUtils.formatEditableAmount(
                                    evaluated
                                )
                            )
                        }
                        showAmountCalculator = false
                    }
                )
            }

            // From Account Dropdown
            val eligibleFromAccounts = remember(uiState.accounts, uiState.transactionType) {
                val filtered = when (uiState.transactionType.uppercase()) {
                    "INCOME" -> uiState.accounts.filter { it.type == AccountType.INCOME }
                    "EXPENSE" -> uiState.accounts.filter { it.type == AccountType.ASSET || it.type == AccountType.LIABILITY }
                    else -> uiState.accounts.filter { it.type == AccountType.ASSET || it.type == AccountType.LIABILITY }
                }
                filtered.ifEmpty { uiState.accounts }
            }

            val fromAccount = remember(uiState.accounts, uiState.fromAccountId) {
                uiState.accounts.firstOrNull { it.id == uiState.fromAccountId }
            }
            SearchableBottomSheetSelector(
                label = if (uiState.transactionType == "INCOME") "Income Category *" else "Paid From Account *",
                items = eligibleFromAccounts,
                selectedItem = fromAccount,
                onSelect = { viewModel.onFromAccountChange(it.id) },
                itemLabel = { it.name },
                itemSecondaryLabel = { it.type.name },
                itemKey = { it.id },
                searchPlaceholder = "Search account...",
                placeholder = "Select Source Account"
            )

            // To Account Selector
            val eligibleToAccounts = remember(uiState.accounts, uiState.transactionType) {
                val filtered = when (uiState.transactionType.uppercase()) {
                    "INCOME" -> uiState.accounts.filter { it.type == AccountType.ASSET }
                    "EXPENSE" -> uiState.accounts.filter { it.type == AccountType.EXPENSE }
                    else -> uiState.accounts.filter { it.type == AccountType.ASSET || it.type == AccountType.LIABILITY }
                }
                filtered.ifEmpty { uiState.accounts }
            }

            val toAccount = remember(uiState.accounts, uiState.toAccountId) {
                uiState.accounts.firstOrNull { it.id == uiState.toAccountId }
            }
            SearchableBottomSheetSelector(
                label = if (uiState.transactionType == "INCOME") "Deposited To Account *" else "Expense Category / Account *",
                items = eligibleToAccounts,
                selectedItem = toAccount,
                onSelect = { viewModel.onToAccountChange(it.id) },
                itemLabel = { it.name },
                itemSecondaryLabel = { it.type.name },
                itemKey = { it.id },
                searchPlaceholder = "Search category or account...",
                placeholder = "Select Destination Account"
            )

            // Optional Loan EMI Link (auto-splits Principal vs Interest on execution)
            if (uiState.transactionType == "TRANSFER" &&
                (uiState.formalLoans.isNotEmpty() || uiState.debtLoanId != null)
            ) {
                val selectedLoan = uiState.formalLoans.firstOrNull { it.id == uiState.debtLoanId }
                val loanItems = remember(uiState.formalLoans) { listOf(null) + uiState.formalLoans }
                SearchableBottomSheetSelector(
                    label = "Loan EMI Auto-Split (Optional)",
                    items = loanItems,
                    selectedItem = selectedLoan,
                    onSelect = { viewModel.onDebtLoanChange(it) },
                    itemLabel = { it?.counterpartyName ?: "None (Standard Transfer)" },
                    itemSecondaryLabel = {
                        it?.let { loan -> "Rate: ${loan.interestRate}% (${loan.interestType.name})" }
                            ?: ""
                    },
                    itemKey = { it?.id ?: -1L },
                    searchPlaceholder = "Search loan...",
                    placeholder = if (uiState.debtLoanId != null && selectedLoan == null) {
                        "Linked Loan #${uiState.debtLoanId} (Inactive / Settled)"
                    } else {
                        "None (Standard Transfer)"
                    },
                    onClearSelection = if (uiState.debtLoanId != null) {
                        { viewModel.onDebtLoanChange(null) }
                    } else null
                )
            }

            // Envelope Selector (Optional)
            val selectedEnv = uiState.envelopes.firstOrNull { it.id == uiState.envelopeId }
            SearchableBottomSheetSelector(
                label = "Budget Envelope (Optional)",
                items = uiState.envelopes,
                selectedItem = selectedEnv,
                onSelect = { viewModel.onEnvelopeChange(it.id) },
                itemLabel = { it.name },
                itemKey = { it.id },
                searchPlaceholder = "Search envelope...",
                placeholder = "None (Optional)",
                onClearSelection = { viewModel.onEnvelopeChange(null) }
            )

            // Tax Calculation Card
            Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(
                        alpha = 0.5f
                    )
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Enable Tax Calculation",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Auto-split tax and link with an advance tax or tax expense account",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = uiState.hasTax,
                            onCheckedChange = { viewModel.onToggleTax(it) }
                        )
                    }

                    if (uiState.hasTax) {
                        // Inherit from active tax profile vs Custom rate
                        val profile = uiState.activeTaxProfile
                        val profileDefaultRate =
                            if (uiState.transactionType.equals("INCOME", ignoreCase = true)) {
                                profile?.defaultWithholdingRate ?: 10.0
                            } else {
                                profile?.defaultIndirectTaxRate ?: 18.0
                            }
                        val profileMode =
                            if (uiState.transactionType.equals("INCOME", ignoreCase = true)) {
                                "Exclusive"
                            } else {
                                profile?.defaultIndirectTaxMode?.lowercase()
                                    ?.replaceFirstChar { it.uppercase() } ?: "Exclusive"
                            }
                        val taxLabel =
                            if (uiState.transactionType.equals("INCOME", ignoreCase = true)) {
                                profile?.withholdingTaxName ?: "TDS"
                            } else {
                                profile?.indirectTaxName ?: "GST"
                            }

                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "Tax Rate Source",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilterChip(
                                    selected = uiState.inheritTaxFromProfile,
                                    onClick = { viewModel.onToggleInheritTax(true) },
                                    label = {
                                        Text(
                                            "Profile Default ($taxLabel)",
                                            fontSize = 11.sp,
                                            fontWeight = if (uiState.inheritTaxFromProfile) FontWeight.Bold else FontWeight.Normal
                                        )
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                                FilterChip(
                                    selected = !uiState.inheritTaxFromProfile,
                                    onClick = { viewModel.onToggleInheritTax(false) },
                                    label = {
                                        Text(
                                            "Custom Rate",
                                            fontSize = 11.sp,
                                            fontWeight = if (!uiState.inheritTaxFromProfile) FontWeight.Bold else FontWeight.Normal
                                        )
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        if (uiState.inheritTaxFromProfile) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text(
                                        text = "Active Profile: ${profile?.displayName ?: "Standard Baseline"}",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = "Default Rate: $profileDefaultRate% ($taxLabel) | Mode: $profileMode",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        } else {
                            // Tax Rate Input
                            OutlinedTextField(
                                value = uiState.taxRateInput,
                                onValueChange = { viewModel.onTaxRateChange(it) },
                                label = { Text("Tax Rate (%) *") },
                                placeholder = { Text("e.g. 5, 12, 18, 20") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )

                            // Tax Mode Selector (Exclusive vs Inclusive)
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = "Tax Calculation Mode",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    listOf(
                                        "EXCLUSIVE" to "Exclusive (+ Tax)",
                                        "INCLUSIVE" to "Inclusive (In Total)"
                                    ).forEach { (mode, label) ->
                                        val isSelected =
                                            uiState.taxMode.equals(mode, ignoreCase = true)
                                        FilterChip(
                                            selected = isSelected,
                                            onClick = { viewModel.onTaxModeChange(mode) },
                                            label = {
                                                Text(
                                                    label,
                                                    fontSize = 11.sp,
                                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                                )
                                            },
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                            }
                        }

                        // Tax Account Selector
                        val selectedTaxAcc =
                            uiState.accounts.firstOrNull { it.id == uiState.taxAccountId }
                        val sortedAccounts = remember(uiState.accounts) {
                            uiState.accounts.sortedByDescending {
                                it.name.contains("tax", ignoreCase = true)
                            }
                        }
                        SearchableBottomSheetSelector(
                            label = "Tax Account *",
                            items = sortedAccounts,
                            selectedItem = selectedTaxAcc,
                            onSelect = { viewModel.onTaxAccountChange(it.id) },
                            itemLabel = { it.name },
                            itemSecondaryLabel = {
                                if (it.name.contains(
                                        "tax",
                                        ignoreCase = true
                                    )
                                ) "Suggested · ${it.type.name}"
                                else it.type.name
                            },
                            itemKey = { it.id },
                            searchPlaceholder = "Search tax account...",
                            placeholder = "Select Linked Tax Account *"
                        )

                        // Live Calculation Preview Card
                        val effectiveMode =
                            if (uiState.inheritTaxFromProfile) (profile?.defaultIndirectTaxMode
                                ?: "EXCLUSIVE") else uiState.taxMode
                        val isInc = effectiveMode.equals("INCLUSIVE", ignoreCase = true)
                        val taxPreview = remember(
                            uiState.amountInput,
                            uiState.taxRateInput,
                            uiState.inheritTaxFromProfile,
                            uiState.taxMode,
                            profileDefaultRate,
                            profile
                        ) {
                            val testAmount =
                                FinancialMathUtils.parseDecimalInput(uiState.amountInput)
                                    ?.takeIf { it > 0.0 } ?: 1000.0
                            val rate =
                                if (uiState.inheritTaxFromProfile) profileDefaultRate
                                else (FinancialMathUtils.parseDecimalInput(uiState.taxRateInput)
                                    ?: 18.0)
                            val previewTax = if (isInc) {
                                testAmount - (testAmount / (1.0 + (rate / 100.0)))
                            } else {
                                (testAmount * rate) / 100.0
                            }
                            val previewNet = if (isInc) testAmount - previewTax else testAmount
                            doubleArrayOf(testAmount, rate, previewTax, previewNet)
                        }
                        val testAmount = taxPreview[0]
                        val rate = taxPreview[1]
                        val previewTax = taxPreview[2]
                        val previewNet = taxPreview[3]
                        val previewTotal = if (isInc) testAmount else testAmount + previewTax

                        Card(
                            shape = RoundedCornerShape(8.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "Preview Breakdown (Basis: ${
                                        String.format(
                                            java.util.Locale.US,
                                            "%.2f",
                                            testAmount
                                        )
                                    }):",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = "Principal: ${
                                        String.format(
                                            java.util.Locale.US,
                                            "%.2f",
                                            previewNet
                                        )
                                    }  |  Tax (${rate}%): ${
                                        String.format(
                                            java.util.Locale.US,
                                            "%.2f",
                                            previewTax
                                        )
                                    }  |  Total: ${
                                        String.format(
                                            java.util.Locale.US,
                                            "%.2f",
                                            previewTotal
                                        )
                                    }",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }

            // Notes field
            OutlinedTextField(
                value = uiState.notes,
                onValueChange = { viewModel.onNotesChange(it) },
                label = { Text("Default Notes") },
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(16.dp))

            Button(
                onClick = { viewModel.onSaveTemplate() },
                enabled = !uiState.isSaving,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                Text("Save Template", fontWeight = FontWeight.Bold)
            }
        }
    }
}
