package com.fidluc.moneymanager.feature.debts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.fidluc.moneymanager.core.ui.components.AppScreenContainer
import com.fidluc.moneymanager.core.ui.components.EditorTopBar
import com.fidluc.moneymanager.core.ui.components.MoneyManagerDatePickerDialog
import com.fidluc.moneymanager.core.ui.components.MoneyManagerTextField
import com.fidluc.moneymanager.core.ui.components.rememberCurrencyVisualTransformation
import com.fidluc.moneymanager.core.ui.help.HelpTopic
import com.fidluc.moneymanager.core.ui.help.InfoIconButton
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.core.utils.FinancialMathUtils
import com.fidluc.moneymanager.core.utils.NumericInputGrouping
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.DebtLoanEntity
import com.fidluc.moneymanager.feature.ledger.components.TransactionBottomSheetSelector
import com.fidluc.moneymanager.feature.ledger.components.TransactionFormHeader
import com.fidluc.moneymanager.ui.theme.financialColors
import kotlinx.coroutines.launch

/**
 * Clean, AddTransaction-style screen dedicated to Loan money movements:
 * Pay EMI (Principal + Interest split), Prepay Principal, and Top-Up / Disburse.
 */
private val LOAN_TX_TABS = listOf("Pay EMI", "Prepay", "Top-Up")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LoanTransactionScreen(
    modifier: Modifier = Modifier,
    initialLoanId: Long? = null,
    editJournalId: Long? = null,
    initialPrincipal: Double? = null,
    initialInterest: Double? = null,
    initialForeclosureCharges: Double? = null,
    initialBankAccountId: Long? = null,
    initialInterestExpenseAccountId: Long? = null,
    initialNotes: String? = null,
    initialTimestamp: Long? = null,
    initialTab: Int = 0,
    isEditDataReady: Boolean = true,
    activeLoans: List<DebtLoanEntity>,
    loanRemainingBalances: Map<Long, Double> = emptyMap(),
    bankAccounts: List<AccountEntity>,
    bankAccountBalances: Map<Long, Double> = emptyMap(),
    expenseCategories: List<AccountEntity> = emptyList(),
    onSaveEmiOrPrepay: suspend (
        debtId: Long,
        loanAccountId: Long,
        principal: Double,
        interest: Double,
        foreclosureCharges: Double,
        bankAccountId: Long,
        interestExpenseAccountId: Long?,
        notes: String,
        timestamp: Long
    ) -> Unit,
    onSaveTopUp: suspend (
        debtId: Long,
        amount: Double,
        bankAccountId: Long,
        notes: String,
        timestamp: Long
    ) -> Unit,
    onCreateNewLoan: () -> Unit = {},
    onNavigateToCalculator: (String) -> Unit = {},
    calculatorResult: Double? = null,
    onClearCalculatorResult: () -> Unit = {},
    onNavigateBack: () -> Unit
) {
    val finColors = MaterialTheme.financialColors
    val formatter = LocalFinancialPrivacyFormatter.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val isEditMode = editJournalId != null && editJournalId > 0L
    val isEditingTopUp = isEditMode && initialTab == 2
    val tabs = when {
        isEditingTopUp -> listOf("Top-Up")
        isEditMode -> listOf("Pay EMI", "Prepay")
        else -> LOAN_TX_TABS
    }
    var selectedTab by rememberSaveable {
        mutableIntStateOf(
            when {
                isEditingTopUp -> 2
                isEditMode -> initialTab.coerceIn(0, 1)
                else -> initialTab
            }
        )
    }

    var selectedLoanId by rememberSaveable { mutableStateOf(initialLoanId) }
    val selectedLoan = remember(activeLoans, selectedLoanId) {
        activeLoans.find { it.id == selectedLoanId }
    }

    var selectedBankId by rememberSaveable { mutableStateOf<Long?>(initialBankAccountId) }
    var selectedInterestExpenseAccountId by rememberSaveable {
        mutableStateOf<Long?>(initialInterestExpenseAccountId)
    }

    var selectedTimestamp by rememberSaveable {
        mutableLongStateOf(initialTimestamp ?: System.currentTimeMillis())
    }
    var showDatePicker by remember { mutableStateOf(false) }

    var principalText by rememberSaveable { mutableStateOf("") }
    var interestText by rememberSaveable { mutableStateOf("") }
    var foreclosureChargesText by rememberSaveable { mutableStateOf("") }
    var notesText by rememberSaveable { mutableStateOf("") }
    var lastPrefilledLoanId by rememberSaveable { mutableStateOf<Long?>(null) }
    var autoPrefilledEmi by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(calculatorResult) {
        if (calculatorResult != null && calculatorResult.isFinite() && calculatorResult >= 0.0) {
            autoPrefilledEmi = false
            principalText = if (calculatorResult % 1.0 == 0.0) {
                calculatorResult.toLong().toString()
            } else {
                String.format(java.util.Locale.US, "%.2f", calculatorResult)
            }
            onClearCalculatorResult()
        }
    }
    var didPrefillEdit by rememberSaveable(editJournalId) { mutableStateOf(false) }
    var isSubmitting by remember { mutableStateOf(false) }

    LaunchedEffect(
        isEditMode,
        isEditDataReady,
        editJournalId,
        initialPrincipal,
        initialInterest,
        initialForeclosureCharges,
        initialBankAccountId,
        initialInterestExpenseAccountId,
        initialNotes,
        initialTimestamp,
        initialTab
    ) {
        if (isEditMode && isEditDataReady && !didPrefillEdit) {
            selectedTab = initialTab
            selectedBankId = initialBankAccountId
            selectedInterestExpenseAccountId = initialInterestExpenseAccountId
            initialTimestamp?.let { selectedTimestamp = it }
            principalText = initialPrincipal?.let {
                if (it % 1.0 == 0.0) it.toLong().toString()
                else String.format(java.util.Locale.US, "%.2f", it)
            } ?: ""
            interestText = initialInterest?.let {
                if (it % 1.0 == 0.0) it.toLong().toString()
                else String.format(java.util.Locale.US, "%.2f", it)
            } ?: ""
            foreclosureChargesText = initialForeclosureCharges?.takeIf { it > 0.0 }?.let {
                if (it % 1.0 == 0.0) it.toLong().toString()
                else String.format(java.util.Locale.US, "%.2f", it)
            } ?: ""
            notesText = initialNotes ?: ""
            didPrefillEdit = true
        }
    }

    LaunchedEffect(selectedLoan?.id, selectedTab) {
        if (isEditMode) return@LaunchedEffect
        val currentLoanId = selectedLoan?.id
        val isNewLoan = currentLoanId != null && currentLoanId != lastPrefilledLoanId
        if (selectedTab == 0 && selectedLoan != null && (principalText.isBlank() || isNewLoan)) {
            val emi = selectedLoan.emiAmount ?: 0.0
            val remaining = loanRemainingBalances[selectedLoan.id] ?: selectedLoan.principalAmount
            if (emi > 0.0) {
                val (rawPrincipal, cappedInterest) = com.fidluc.moneymanager.domain.debt.LoanAmortizationEngine.calculateSmartSplit(
                    totalPayment = emi,
                    outstandingBalance = remaining,
                    annualInterestRatePercent = selectedLoan.interestRate,
                    interestType = selectedLoan.interestType,
                    originalPrincipal = selectedLoan.principalAmount
                )
                val cappedPrincipal = if (remaining > 0.0) {
                    rawPrincipal.coerceAtMost(remaining)
                } else {
                    rawPrincipal
                }
                principalText = if (cappedPrincipal % 1.0 == 0.0) {
                    cappedPrincipal.toLong().toString()
                } else {
                    String.format(java.util.Locale.US, "%.2f", cappedPrincipal)
                }
                if (cappedInterest > 0.0 && (interestText.isBlank() || isNewLoan)) {
                    interestText = if (cappedInterest % 1.0 == 0.0) {
                        cappedInterest.toLong().toString()
                    } else {
                        String.format(java.util.Locale.US, "%.2f", cappedInterest)
                    }
                } else if (selectedLoan.interestRate <= 0.0 && (interestText.isBlank() || isNewLoan)) {
                    interestText = "0"
                }
                lastPrefilledLoanId = currentLoanId
                autoPrefilledEmi = true
            }
        }
    }

    val accentColor = when (selectedTab) {
        2 -> finColors.income
        else -> finColors.walletBlue
    }
    val accentContentColor = when (selectedTab) {
        2 -> finColors.onIncome
        else -> finColors.onWalletBlue
    }

    AppScreenContainer(
        isStandalone = true,
        topBar = {
            EditorTopBar(
                title = if (isEditMode) "Edit Loan Transaction" else "Loan Transaction",
                onDismiss = onNavigateBack,
                actions = {
                    InfoIconButton(
                        topic = HelpTopic.LOAN_FORECLOSURE_CHARGES
                    )
                }
            )
        },
        bottomBar = {
            Surface(
                tonalElevation = 8.dp,
                shadowElevation = 8.dp,
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier
                    .fillMaxWidth()
                    .imePadding()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 20.dp, vertical = 12.dp)
                ) {
                    Button(
                        onClick = {
                            if (isSubmitting) return@Button
                            val bankId = selectedBankId
                            if (selectedLoan == null) {
                                scope.launch { snackbarHostState.showSnackbar("Please select a loan") }
                                return@Button
                            }
                            if (bankId == null) {
                                scope.launch { snackbarHostState.showSnackbar("Please select a bank account") }
                                return@Button
                            }
                            val trimmedPrincipal = principalText.trim()
                            val principal = if (trimmedPrincipal.isEmpty()) 0.0 else {
                                trimmedPrincipal.toDoubleOrNull()
                                    ?.takeIf { it.isFinite() && it >= 0.0 }
                                    ?: run {
                                        scope.launch { snackbarHostState.showSnackbar("Principal must be a valid non-negative number") }
                                        return@Button
                                    }
                            }
                            val interest = if (selectedTab == 0 || selectedTab == 1) {
                                val trimmedInterest = interestText.trim()
                                if (trimmedInterest.isEmpty()) 0.0 else {
                                    trimmedInterest.toDoubleOrNull()
                                        ?.takeIf { it.isFinite() && it >= 0.0 }
                                        ?: run {
                                            scope.launch { snackbarHostState.showSnackbar("Interest must be a valid non-negative number") }
                                            return@Button
                                        }
                                }
                            } else {
                                0.0
                            }
                            val foreclosureCharges = if (selectedTab == 1) {
                                val trimmedCharges = foreclosureChargesText.trim()
                                if (trimmedCharges.isEmpty()) 0.0 else {
                                    trimmedCharges.toDoubleOrNull()
                                        ?.takeIf { it.isFinite() && it >= 0.0 }
                                        ?: run {
                                            scope.launch { snackbarHostState.showSnackbar("Foreclosure charges must be a valid non-negative number") }
                                            return@Button
                                        }
                                }
                            } else {
                                0.0
                            }
                            if (principal + interest + foreclosureCharges <= 0.0) {
                                scope.launch { snackbarHostState.showSnackbar("Please enter an amount greater than 0") }
                                return@Button
                            }
                            if (selectedTab != 2) {
                                val remainingBalance = loanRemainingBalances[selectedLoan.id]
                                val effectiveRemaining =
                                    if (isEditMode && remainingBalance != null) {
                                        remainingBalance + (initialPrincipal ?: 0.0)
                                    } else {
                                        remainingBalance
                                    }
                                if (effectiveRemaining != null && effectiveRemaining > 0.0 && principal > effectiveRemaining + 0.01) {
                                    scope.launch {
                                        snackbarHostState.showSnackbar(
                                            "Principal cannot exceed remaining balance (${
                                                formatter.formatExact(
                                                    effectiveRemaining
                                                )
                                            })"
                                        )
                                    }
                                    return@Button
                                }
                            }
                            isSubmitting = true
                            scope.launch {
                                try {
                                    if (selectedTab == 2) {
                                        onSaveTopUp(
                                            selectedLoan.id,
                                            principal,
                                            bankId,
                                            notesText,
                                            selectedTimestamp
                                        )
                                    } else {
                                        onSaveEmiOrPrepay(
                                            selectedLoan.id,
                                            selectedLoan.accountId,
                                            principal,
                                            interest,
                                            foreclosureCharges,
                                            bankId,
                                            selectedInterestExpenseAccountId,
                                            notesText,
                                            selectedTimestamp
                                        )
                                    }
                                    onNavigateBack()
                                } catch (e: Exception) {
                                    isSubmitting = false
                                    snackbarHostState.showSnackbar(
                                        e.message ?: "Failed to save loan transaction"
                                    )
                                }
                            }
                        },
                        enabled = !isSubmitting,
                        colors = ButtonDefaults.buttonColors(containerColor = accentColor),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                    ) {
                        Text(
                            text = when {
                                isSubmitting -> "Saving..."
                                isEditMode -> "Save Changes"
                                else -> "Save ${tabs.getOrElse(selectedTab) { "Payment" }}"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = accentContentColor
                        )
                    }
                }
            }
        },
        snackbarHostState = snackbarHostState,
        modifier = modifier.fillMaxSize()
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .padding(innerPadding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            TransactionFormHeader(
                tabs = tabs,
                selectedTabIndex = if (isEditingTopUp) 0 else selectedTab.coerceIn(
                    0,
                    tabs.lastIndex
                ),
                onTabSelected = { idx ->
                    when {
                        isEditingTopUp -> selectedTab = 2
                        isEditMode -> if (idx in 0..1) selectedTab = idx
                        else -> {
                            selectedTab = idx
                            if (idx == 2 && autoPrefilledEmi) {
                                principalText = ""
                                interestText = ""
                                autoPrefilledEmi = false
                            }
                        }
                    }
                },
                selectedTimestamp = selectedTimestamp,
                onDatePickerClick = { showDatePicker = true },
                amountText = principalText,
                onAmountChange = {
                    autoPrefilledEmi = false
                    principalText = it
                },
                onCalculatorClick = { onNavigateToCalculator(principalText) },
                currencySymbol = formatter.currencySymbol,
                themeTabColor = accentColor
            )

            if (isEditMode) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "Loan Account (Locked)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = selectedLoan?.counterpartyName ?: "Linked Loan",
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        val remaining = selectedLoan?.let { loanRemainingBalances[it.id] }
                        if (remaining != null && remaining > 0.0) {
                            Text(
                                text = "Current Bal ${formatter.formatOverview(remaining)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                TransactionBottomSheetSelector(
                    label = "Loan Account",
                    items = activeLoans,
                    selectedItem = selectedLoan,
                    onSelect = { selectedLoanId = it.id },
                    itemLabel = { it.counterpartyName },
                    itemKey = { it.id },
                    itemSecondaryLabel = { loan ->
                        val remaining = loanRemainingBalances[loan.id]
                        val emi = loan.emiAmount ?: 0.0
                        when {
                            remaining != null && remaining > 0.0 ->
                                "Bal ${formatter.formatOverview(remaining)}"

                            emi > 0.0 -> "EMI ${formatter.formatOverview(emi)}"
                            else -> "Principal ${formatter.formatOverview(loan.principalAmount)}"
                        }
                    },
                    searchPlaceholder = "Search loan...",
                    onAddNewClick = onCreateNewLoan,
                    addNewLabel = "+ Add New Bank Loan"
                )
            }

            TransactionBottomSheetSelector(
                label = if (selectedTab == 2) "Deposit To Bank" else "Pay From Bank",
                items = bankAccounts,
                selectedItem = bankAccounts.find { it.id == selectedBankId },
                onSelect = { selectedBankId = it.id },
                itemLabel = { it.name },
                itemKey = { it.id },
                itemSecondaryLabel = { acc ->
                    val typeLabel = acc.subType.name.replace("_", " ")
                    val bal = bankAccountBalances[acc.id]
                    if (bal != null) "$typeLabel • Bal ${formatter.formatOverview(bal)}" else typeLabel
                },
                searchPlaceholder = "Search bank account..."
            )

            val currencyVisualTransformation = rememberCurrencyVisualTransformation()
            if (selectedTab == 0) {
                MoneyManagerTextField(
                    value = interestText,
                    onValueChange = {
                        autoPrefilledEmi = false
                        interestText =
                            NumericInputGrouping.sanitizeDecimalInput(it, maxDecimals = 2)
                    },
                    label = "Interest (${formatter.currencySymbol}) - Optional",
                    placeholder = "0.00",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    visualTransformation = currencyVisualTransformation,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (selectedTab != 2 && expenseCategories.isNotEmpty()) {
                TransactionBottomSheetSelector(
                    label = "Interest Expense Category (Optional)",
                    items = expenseCategories,
                    selectedItem = expenseCategories.find { it.id == selectedInterestExpenseAccountId },
                    onSelect = { selectedInterestExpenseAccountId = it.id },
                    itemLabel = { it.name },
                    itemKey = { it.id },
                    itemSecondaryLabel = { "Expense Category" },
                    searchPlaceholder = "Auto (default Interest Expense)..."
                )
            }

            if (selectedTab == 1) {
                val remainingBalance = selectedLoan?.let { loanRemainingBalances[it.id] } ?: 0.0
                val targetForeclosure = if (isEditMode && selectedLoan?.id == initialLoanId) {
                    remainingBalance + (initialPrincipal ?: 0.0)
                } else {
                    remainingBalance
                }
                if (targetForeclosure > 0.0) {
                    val formattedRemaining = if (targetForeclosure % 1.0 == 0.0) {
                        targetForeclosure.toLong().toString()
                    } else {
                        String.format(java.util.Locale.US, "%.2f", targetForeclosure)
                    }
                    val isFullForeclosureSelected = principalText == formattedRemaining
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Remaining: ${formatter.formatExact(targetForeclosure)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        FilterChip(
                            selected = isFullForeclosureSelected,
                            onClick = {
                                autoPrefilledEmi = false
                                principalText = formattedRemaining
                            },
                            label = {
                                Text(
                                    text = "Full Foreclosure",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = finColors.walletBlue.copy(alpha = 0.16f),
                                selectedLabelColor = finColors.walletBlue
                            )
                        )
                    }
                }

                MoneyManagerTextField(
                    value = interestText,
                    onValueChange = {
                        autoPrefilledEmi = false
                        interestText =
                            NumericInputGrouping.sanitizeDecimalInput(it, maxDecimals = 2)
                    },
                    label = "Accrued Interest (${formatter.currencySymbol}) - Optional",
                    placeholder = "0.00",
                    supportingText = {
                        Text("Interest accumulated since your last payment. Tracked separately from principal (no double-counting).")
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    visualTransformation = currencyVisualTransformation,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                MoneyManagerTextField(
                    value = foreclosureChargesText,
                    onValueChange = {
                        foreclosureChargesText =
                            NumericInputGrouping.sanitizeDecimalInput(it, maxDecimals = 2)
                    },
                    label = "Foreclosure / Prepayment Charges (${formatter.currencySymbol}) - Optional",
                    placeholder = "0.00 (e.g. 2% bank penalty + GST)",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    visualTransformation = currencyVisualTransformation,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                val (hasExtras, totalOutflow) = remember(
                    principalText,
                    interestText,
                    foreclosureChargesText
                ) {
                    val pVal = FinancialMathUtils.parseDecimalInput(principalText) ?: 0.0
                    val iVal = FinancialMathUtils.parseDecimalInput(interestText) ?: 0.0
                    val cVal = FinancialMathUtils.parseDecimalInput(foreclosureChargesText) ?: 0.0
                    (iVal > 0.0 || cVal > 0.0) to (pVal + iVal + cVal)
                }
                if (totalOutflow > 0.0 && hasExtras) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = finColors.walletBlue.copy(alpha = 0.10f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Total Cash Outflow",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = formatter.formatExact(totalOutflow),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = finColors.walletBlue
                            )
                        }
                    }
                }
            }

            MoneyManagerTextField(
                value = notesText,
                onValueChange = { notesText = it },
                label = "Notes (Optional)",
                placeholder = "e.g. Monthly EMI, Extra principal",
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = selectedTimestamp)
        MoneyManagerDatePickerDialog(
            state = datePickerState,
            onDismissRequest = { showDatePicker = false },
            onConfirm = { millis ->
                millis?.let { selectedTimestamp = it }
                showDatePicker = false
            }
        )
    }
}
