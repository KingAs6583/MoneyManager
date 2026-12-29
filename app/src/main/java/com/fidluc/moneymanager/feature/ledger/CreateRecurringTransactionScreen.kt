package com.fidluc.moneymanager.feature.ledger

import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fidluc.moneymanager.core.ui.components.AppScreenContainer
import com.fidluc.moneymanager.core.ui.components.CalculatorBottomSheet
import com.fidluc.moneymanager.core.ui.components.EditorTopBar
import com.fidluc.moneymanager.core.ui.components.LoadingActionButton
import com.fidluc.moneymanager.core.ui.components.MoneyManagerTextField
import com.fidluc.moneymanager.core.ui.components.SelectionSheet
import com.fidluc.moneymanager.core.ui.components.rememberCurrencyVisualTransformation
import com.fidluc.moneymanager.core.ui.icons.Calculate
import com.fidluc.moneymanager.core.ui.privacy.LocalDateFormat
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.core.utils.DateUtils
import com.fidluc.moneymanager.core.utils.FinancialMathUtils
import com.fidluc.moneymanager.core.utils.NumericInputGrouping
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.DebtLoanEntity
import com.fidluc.moneymanager.data.database.entity.EnvelopeEntity
import com.fidluc.moneymanager.data.database.model.RecurrenceFrequency
import com.fidluc.moneymanager.ui.theme.financialColors

/**
 * Dedicated full-screen creation view for recurring task rules (Salary, Rent, SIPs, Subscriptions).
 * Zero popup alerts, zero emojis, 100% full-screen navigation with clear Back Arrow.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateRecurringTransactionScreen(
    viewModel: CreateRecurringTransactionViewModel,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val formatter = LocalFinancialPrivacyFormatter.current
    val dateFormatPattern = LocalDateFormat.current
    val finColors = MaterialTheme.financialColors

    var selectedTypeIndex by remember { mutableIntStateOf(0) } // 0: Expense, 1: Income, 2: Transfer
    var title by remember { mutableStateOf("") }
    var amountText by remember { mutableStateOf("") }
    var selectedFromAccount by remember { mutableStateOf<AccountEntity?>(null) }
    var selectedToAccount by remember { mutableStateOf<AccountEntity?>(null) }
    var selectedEnvelope by remember { mutableStateOf<EnvelopeEntity?>(null) }
    var missingStoredEnvelopeId by remember { mutableStateOf<Long?>(null) }
    val frequencyOptions = remember {
        listOf(
            RecurrenceFrequency.DAILY to "Daily",
            RecurrenceFrequency.WEEKLY to "Weekly",
            RecurrenceFrequency.BI_WEEKLY to "Bi-Weekly",
            RecurrenceFrequency.MONTHLY to "Monthly",
            RecurrenceFrequency.QUARTERLY to "Quarterly",
            RecurrenceFrequency.YEARLY to "Yearly"
        )
    }
    var selectedFrequencyIndex by remember { mutableIntStateOf(3) } // Default: Monthly
    var nextDueDateMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var autoPost by remember { mutableStateOf(true) }

    var showFromAccountSheet by remember { mutableStateOf(false) }
    var showToAccountSheet by remember { mutableStateOf(false) }
    var showEnvelopeSheet by remember { mutableStateOf(false) }
    var showLoanSheet by remember { mutableStateOf(false) }
    var selectedLoan by remember { mutableStateOf<DebtLoanEntity?>(null) }
    var showDueDatePicker by remember { mutableStateOf(false) }
    var showCalculatorSheet by remember { mutableStateOf(false) }
    var didPrefillExisting by remember { mutableStateOf(false) }

    val isEditMode = uiState.existingRule != null

    LaunchedEffect(
        uiState.existingRule,
        uiState.existingLinkedLoan,
        uiState.assetAccounts,
        uiState.creditCardAccounts,
        uiState.expenseAccounts,
        uiState.incomeAccounts,
        uiState.envelopes
    ) {
        val rule = uiState.existingRule ?: return@LaunchedEffect
        if (didPrefillExisting || (uiState.assetAccounts.isEmpty() && uiState.creditCardAccounts.isEmpty() && uiState.expenseAccounts.isEmpty() && uiState.incomeAccounts.isEmpty())) {
            return@LaunchedEffect
        }
        title = rule.title
        amountText = if (rule.amount % 1.0 == 0.0) rule.amount.toLong()
            .toString() else rule.amount.toString()
        val fromInc = uiState.incomeAccounts.firstOrNull { it.id == rule.fromAccountId }
        val fromAsset = uiState.assetAccounts.firstOrNull { it.id == rule.fromAccountId }
        val fromCreditCard = uiState.creditCardAccounts.firstOrNull { it.id == rule.fromAccountId }
        val toExp = uiState.expenseAccounts.firstOrNull { it.id == rule.toAccountId }
        val toAsset = uiState.assetAccounts.firstOrNull { it.id == rule.toAccountId }
        val toCreditCard = uiState.creditCardAccounts.firstOrNull { it.id == rule.toAccountId }
        selectedTypeIndex = when {
            rule.debtLoanId != null -> 3
            fromInc != null -> 1
            toExp != null -> 0
            else -> 2
        }
        selectedLoan = rule.debtLoanId?.let { id ->
            uiState.formalLoans.firstOrNull { it.id == id }
                ?: uiState.existingLinkedLoan?.takeIf { it.id == id }
        }
        selectedFromAccount = fromInc ?: fromAsset ?: fromCreditCard
        selectedToAccount = toExp ?: toAsset ?: toCreditCard
        val matchedEnvelope =
            rule.envelopeId?.let { id -> uiState.envelopes.firstOrNull { it.id == id } }
        selectedEnvelope = matchedEnvelope
        missingStoredEnvelopeId = if (rule.envelopeId != null && matchedEnvelope == null) {
            rule.envelopeId
        } else {
            null
        }
        selectedFrequencyIndex = frequencyOptions
            .indexOfFirst { it.first == rule.frequency }
            .takeIf { it >= 0 } ?: 3
        nextDueDateMillis = rule.nextDueDate
        autoPost = rule.autoPost
        didPrefillExisting = true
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

    var showDiscardConfirmDialog by remember { mutableStateOf(false) }
    val handleDismiss: () -> Unit = {
        if (title.isNotBlank() || amountText.isNotBlank()) {
            showDiscardConfirmDialog = true
        } else {
            onNavigateBack()
        }
    }

    if (showDiscardConfirmDialog) {
        com.fidluc.moneymanager.core.ui.components.ConfirmationDialog(
            title = "Discard Recurring Rule",
            message = "You have unsaved recurring rule details. Discard and go back?",
            confirmButtonText = "Discard",
            isDestructive = true,
            onConfirm = {
                showDiscardConfirmDialog = false
                onNavigateBack()
            },
            onDismiss = { showDiscardConfirmDialog = false }
        )
    }

    AppScreenContainer(
        isStandalone = true,
        topBar = {
            EditorTopBar(
                title = if (isEditMode) "Edit Recurring Rule" else "Create Recurring Rule",
                onDismiss = handleDismiss
            )
        },
        snackbarHostState = snackbarHostState,
        containerColor = MaterialTheme.colorScheme.background,
        modifier = modifier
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

            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val typeLabels =
                    if (uiState.formalLoans.isNotEmpty() || uiState.existingLinkedLoan != null) {
                        listOf("Expense", "Income", "Transfer", "Loan EMI")
                    } else {
                        listOf("Expense", "Income", "Transfer")
                    }
                typeLabels.forEachIndexed { idx, label ->
                    FilterChip(
                        selected = selectedTypeIndex == idx,
                        onClick = {
                            if (selectedTypeIndex != idx) {
                                selectedTypeIndex = idx
                                selectedFromAccount = null
                                selectedToAccount = null
                                if (idx != 0) selectedEnvelope = null
                                if (idx != 3) selectedLoan = null
                            }
                        },
                        label = { Text(label) }
                    )
                }
            }

            MoneyManagerTextField(
                value = title,
                onValueChange = { title = it },
                label = "Rule Title",
                placeholder = "e.g. Rent, Monthly Salary, Streaming",
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            MoneyManagerTextField(
                value = amountText,
                onValueChange = {
                    amountText = NumericInputGrouping.sanitizeDecimalInput(it, maxDecimals = 2)
                },
                label = "Amount (${formatter.currencySymbol})",
                placeholder = "e.g. 10,000",
                trailingIcon = {
                    IconButton(onClick = {
                        showCalculatorSheet = true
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

            val fromLabel = when (selectedTypeIndex) {
                1 -> "Income Category"
                2 -> "Transfer From (Account)"
                3 -> "Pay EMI From (Bank / Cash)"
                else -> "Pay From (Bank / Cash)"
            }
            val toLabel = when (selectedTypeIndex) {
                1 -> "Deposit To (Bank / Cash)"
                2 -> "Transfer To (Account)"
                3 -> "Target Loan"
                else -> "Expense Category"
            }

            if (selectedTypeIndex == 3) {
                RecurringPickerField(
                    label = toLabel,
                    value = selectedLoan?.counterpartyName ?: "Select Loan",
                    isSelected = selectedLoan != null,
                    onClick = { showLoanSheet = true }
                )
            }

            // Source Account / Income Category Selector
            RecurringPickerField(
                label = fromLabel,
                value = selectedFromAccount?.name ?: "Select $fromLabel",
                isSelected = selectedFromAccount != null,
                onClick = { showFromAccountSheet = true }
            )

            // Destination Account / Category Selector (hidden for Loan EMI which uses Target Loan)
            if (selectedTypeIndex != 3) {
                RecurringPickerField(
                    label = toLabel,
                    value = selectedToAccount?.name ?: "Select $toLabel",
                    isSelected = selectedToAccount != null,
                    onClick = { showToAccountSheet = true }
                )
            }

            if (selectedTypeIndex == 0) {
                // Optional Budget Envelope Selector (Expenses only)
                RecurringPickerField(
                    label = "Budget Envelope (Optional)",
                    value = when {
                        selectedEnvelope != null -> selectedEnvelope?.name ?: "None (Unassigned)"
                        missingStoredEnvelopeId != null -> "Archived / Missing Envelope (Select or Clear)"
                        else -> "None (Unassigned)"
                    },
                    isSelected = selectedEnvelope != null,
                    onClick = { showEnvelopeSheet = true }
                )
                if (missingStoredEnvelopeId != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Previously linked envelope is archived or missing. Pick a replacement or clear it before saving.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = {
                            selectedEnvelope = null
                            missingStoredEnvelopeId = null
                        }) {
                            Text("Clear")
                        }
                    }
                }
            }

            // Start / Next Due Date Selector
            RecurringPickerField(
                label = "Start / Next Due Date",
                value = DateUtils.formatDate(nextDueDateMillis, dateFormatPattern),
                isSelected = true,
                onClick = { showDueDatePicker = true }
            )

            Column {
                Text(
                    text = "Recurrence Frequency:",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(8.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    itemsIndexed(
                        items = frequencyOptions,
                        key = { _, option -> option.first.name },
                        contentType = { _, _ -> "frequency_chip" }
                    ) { idx, (_, label) ->
                        FilterChip(
                            selected = selectedFrequencyIndex == idx,
                            onClick = { selectedFrequencyIndex = idx },
                            label = { Text(label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = finColors.income.copy(alpha = 0.2f),
                                selectedLabelColor = finColors.income
                            )
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Auto-Post Transaction",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Automatically book transaction on due date without manual confirmation",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Switch(
                    checked = autoPost,
                    onCheckedChange = { autoPost = it },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = MaterialTheme.colorScheme.surface,
                        checkedTrackColor = MaterialTheme.colorScheme.primary
                    )
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            LoadingActionButton(
                text = if (isEditMode) "Save Changes" else "Save Recurring Rule",
                isLoading = uiState.isSaving,
                enabled = selectedTypeIndex != 0 || missingStoredEnvelopeId == null,
                onClick = {
                    if (selectedTypeIndex == 0 && missingStoredEnvelopeId != null) {
                        return@LoadingActionButton
                    }
                    val amount = FinancialMathUtils.parseDecimalInput(amountText) ?: 0.0
                    val freq = frequencyOptions.getOrNull(selectedFrequencyIndex)?.first
                        ?: RecurrenceFrequency.MONTHLY
                    val fromId = selectedFromAccount?.id ?: 0L
                    val toId = if (selectedTypeIndex == 3) {
                        selectedLoan?.accountId ?: 0L
                    } else {
                        selectedToAccount?.id ?: 0L
                    }
                    val envId = if (selectedTypeIndex == 0) selectedEnvelope?.id else null
                    val loanId = if (selectedTypeIndex == 3) selectedLoan?.id else null

                    viewModel.saveRecurringRule(
                        title = title,
                        amount = amount,
                        fromAccountId = fromId,
                        toAccountId = toId,
                        envelopeId = envId,
                        frequency = freq,
                        autoPost = autoPost,
                        nextDueDate = nextDueDateMillis,
                        debtLoanId = loanId
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 50.dp)
            )
        }
    }

    if (showFromAccountSheet) {
        val fromItems = remember(
            selectedTypeIndex,
            uiState.assetAccounts,
            uiState.creditCardAccounts,
            uiState.incomeAccounts
        ) {
            when (selectedTypeIndex) {
                0, 2 -> uiState.assetAccounts + uiState.creditCardAccounts
                1 -> uiState.incomeAccounts
                else -> uiState.assetAccounts
            }
        }
        SelectionSheet(
            title = if (selectedTypeIndex == 1) "Select Income Category" else "Select Source Account",
            items = fromItems,
            onItemSelected = {
                selectedFromAccount = it
                if (selectedTypeIndex == 2 && selectedToAccount?.id == it.id) {
                    selectedToAccount = null
                }
                showFromAccountSheet = false
            },
            onDismiss = { showFromAccountSheet = false },
            itemLabel = { it.name },
            itemKey = { it.id },
            searchPlaceholder = "Search account..."
        )
    }

    if (showToAccountSheet) {
        val toItems = remember(
            selectedTypeIndex,
            uiState.assetAccounts,
            uiState.creditCardAccounts,
            uiState.expenseAccounts,
            selectedFromAccount?.id
        ) {
            when (selectedTypeIndex) {
                1 -> uiState.assetAccounts
                2 -> (uiState.assetAccounts + uiState.creditCardAccounts).filter { it.id != selectedFromAccount?.id }
                else -> uiState.expenseAccounts
            }
        }
        SelectionSheet(
            title = if (selectedTypeIndex == 0) "Select Expense Category" else "Select Destination Account",
            items = toItems,
            onItemSelected = {
                selectedToAccount = it
                showToAccountSheet = false
            },
            onDismiss = { showToAccountSheet = false },
            itemLabel = { it.name },
            itemKey = { it.id },
            searchPlaceholder = "Search category or account..."
        )
    }

    if (showLoanSheet) {
        SelectionSheet(
            title = "Select Formal Loan",
            items = uiState.formalLoans,
            onItemSelected = { loan ->
                selectedLoan = loan
                if (title.isBlank()) title = "${loan.counterpartyName} EMI"
                if (amountText.isBlank() && (loan.emiAmount ?: 0.0) > 0.0) {
                    val emi = loan.emiAmount ?: 0.0
                    amountText = if (emi % 1.0 == 0.0) emi.toLong().toString() else emi.toString()
                }
                showLoanSheet = false
            },
            onDismiss = { showLoanSheet = false },
            itemLabel = { it.counterpartyName },
            itemKey = { it.id },
            searchPlaceholder = "Search loan..."
        )
    }

    if (showDueDatePicker) {
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = nextDueDateMillis)
        DatePickerDialog(
            onDismissRequest = { showDueDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.let { nextDueDateMillis = it }
                        showDueDatePicker = false
                    }
                ) { Text("Select") }
            },
            dismissButton = {
                TextButton(onClick = { showDueDatePicker = false }) { Text("Cancel") }
            }
        ) {
            DatePicker(state = pickerState)
        }
    }

    if (showEnvelopeSheet) {
        SelectionSheet(
            title = "Select Budget Envelope",
            items = uiState.envelopes,
            onItemSelected = {
                selectedEnvelope = it
                missingStoredEnvelopeId = null
                showEnvelopeSheet = false
            },
            onDismiss = { showEnvelopeSheet = false },
            itemLabel = { it.name },
            itemKey = { it.id },
            searchPlaceholder = "Search envelope..."
        )
    }

    if (showCalculatorSheet) {
        CalculatorBottomSheet(
            initialExpression = amountText,
            currencySymbol = formatter.currencySymbol,
            onDismiss = { showCalculatorSheet = false },
            onApply = { evaluated, _ ->
                if (evaluated.isFinite() && evaluated >= 0.0) {
                    amountText = FinancialMathUtils.formatEditableAmount(evaluated)
                }
                showCalculatorSheet = false
            }
        )
    }
}

@Composable
private fun RecurringPickerField(
    label: String,
    value: String,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(4.dp))
        Card(
            onClick = onClick,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surface
            ),
            border = CardDefaults.outlinedCardBorder()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = value,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (isSelected) {
                        MaterialTheme.colorScheme.onSurface
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }
        }
    }
}
