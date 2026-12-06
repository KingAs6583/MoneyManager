package com.fidluc.moneymanager.feature.debts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.fidluc.moneymanager.core.ui.components.AppScreenContainer
import com.fidluc.moneymanager.core.ui.components.EditorTopBar
import com.fidluc.moneymanager.core.ui.components.MoneyManagerDatePickerDialog
import com.fidluc.moneymanager.core.ui.components.MoneyManagerTextField
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.core.utils.DateUtils
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.DebtLoanEntity
import com.fidluc.moneymanager.feature.ledger.components.TransactionBottomSheetSelector
import com.fidluc.moneymanager.ui.theme.financialColors
import kotlinx.coroutines.launch

/**
 * Clean, AddTransaction-style screen dedicated to Loan money movements:
 * Pay EMI (Principal + Interest split), Prepay Principal, and Top-Up / Disburse.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LoanTransactionScreen(
    modifier: Modifier = Modifier,
    initialLoanId: Long? = null,
    activeLoans: List<DebtLoanEntity>,
    bankAccounts: List<AccountEntity>,
    onSaveEmiOrPrepay: suspend (
        debtId: Long,
        loanAccountId: Long,
        principal: Double,
        interest: Double,
        bankAccountId: Long,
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
    onNavigateBack: () -> Unit
) {
    val finColors = MaterialTheme.financialColors
    val formatter = LocalFinancialPrivacyFormatter.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val tabs = remember { listOf("Pay EMI", "Prepay", "Top-Up") }
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }

    var selectedLoanId by rememberSaveable {
        mutableStateOf(
            initialLoanId ?: activeLoans.firstOrNull()?.id
        )
    }
    LaunchedEffect(activeLoans) {
        if (selectedLoanId == null && activeLoans.isNotEmpty()) {
            selectedLoanId = initialLoanId ?: activeLoans.first().id
        }
    }
    val selectedLoan = remember(activeLoans, selectedLoanId) {
        activeLoans.find { it.id == selectedLoanId }
    }

    var selectedBankId by rememberSaveable { mutableStateOf(bankAccounts.firstOrNull()?.id) }
    LaunchedEffect(bankAccounts) {
        if (selectedBankId == null && bankAccounts.isNotEmpty()) {
            selectedBankId = bankAccounts.first().id
        }
    }

    var selectedTimestamp by rememberSaveable { mutableLongStateOf(System.currentTimeMillis()) }
    var showDatePicker by remember { mutableStateOf(false) }

    var principalText by rememberSaveable { mutableStateOf("") }
    var interestText by rememberSaveable { mutableStateOf("") }
    var notesText by rememberSaveable { mutableStateOf("") }
    var isSubmitting by remember { mutableStateOf(false) }

    LaunchedEffect(selectedLoan?.id, selectedTab) {
        if (selectedTab == 0 && selectedLoan != null && principalText.isBlank()) {
            val emi = selectedLoan.emiAmount ?: 0.0
            if (emi > 0.0) {
                principalText = if (emi % 1.0 == 0.0) emi.toLong().toString() else emi.toString()
            }
        }
    }

    val accentColor = when (selectedTab) {
        2 -> finColors.income
        else -> finColors.walletBlue
    }

    AppScreenContainer(
        isStandalone = true,
        topBar = {
            EditorTopBar(
                title = "Loan Transaction",
                onDismiss = onNavigateBack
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
                            val loan = selectedLoan
                            val bankId = selectedBankId
                            if (loan == null) {
                                scope.launch { snackbarHostState.showSnackbar("Please select a loan") }
                                return@Button
                            }
                            if (bankId == null) {
                                scope.launch { snackbarHostState.showSnackbar("Please select a bank account") }
                                return@Button
                            }
                            val principal = principalText.toDoubleOrNull() ?: 0.0
                            val interest = if (selectedTab == 0) (interestText.toDoubleOrNull()
                                ?: 0.0) else 0.0
                            if (principal + interest <= 0.0) {
                                scope.launch { snackbarHostState.showSnackbar("Please enter an amount greater than 0") }
                                return@Button
                            }
                            isSubmitting = true
                            scope.launch {
                                try {
                                    if (selectedTab == 2) {
                                        onSaveTopUp(
                                            loan.id,
                                            principal,
                                            bankId,
                                            notesText,
                                            selectedTimestamp
                                        )
                                    } else {
                                        onSaveEmiOrPrepay(
                                            loan.id,
                                            loan.accountId,
                                            principal,
                                            interest,
                                            bankId,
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
                            .height(52.dp)
                    ) {
                        Text(
                            text = if (isSubmitting) "Saving..." else "Save ${tabs[selectedTab]}",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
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
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                tabs.forEachIndexed { index, title ->
                    FilterChip(
                        selected = selectedTab == index,
                        onClick = { selectedTab = index },
                        label = {
                            Text(
                                text = title,
                                fontWeight = if (selectedTab == index) FontWeight.Bold else FontWeight.Normal,
                                maxLines = 1
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = accentColor,
                            selectedLabelColor = Color.White
                        ),
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            Surface(
                onClick = { showDatePicker = true },
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        "Date",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        DateUtils.formatDate(selectedTimestamp),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            TransactionBottomSheetSelector(
                label = "Loan Account",
                items = activeLoans,
                selectedItem = selectedLoan,
                onSelect = { selectedLoanId = it.id },
                itemLabel = { it.counterpartyName },
                itemKey = { it.id },
                itemSecondaryLabel = { loan ->
                    val emi = loan.emiAmount ?: 0.0
                    if (emi > 0.0) "EMI ${formatter.formatOverview(emi)}" else "Principal ${
                        formatter.formatOverview(
                            loan.principalAmount
                        )
                    }"
                },
                searchPlaceholder = "Search loan...",
                onAddNewClick = onCreateNewLoan,
                addNewLabel = "+ Add New Bank Loan"
            )

            TransactionBottomSheetSelector(
                label = if (selectedTab == 2) "Deposit To Bank" else "Pay From Bank",
                items = bankAccounts,
                selectedItem = bankAccounts.find { it.id == selectedBankId },
                onSelect = { selectedBankId = it.id },
                itemLabel = { it.name },
                itemKey = { it.id },
                itemSecondaryLabel = { it.subType.name.replace("_", " ") },
                searchPlaceholder = "Search bank account..."
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                when (selectedTab) {
                    0 -> {
                        MoneyManagerTextField(
                            value = principalText,
                            onValueChange = { principalText = it },
                            label = "Principal (${formatter.currencySymbol})",
                            placeholder = "0.00",
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        MoneyManagerTextField(
                            value = interestText,
                            onValueChange = { interestText = it },
                            label = "Interest (${formatter.currencySymbol}) — Optional",
                            placeholder = "0.00",
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    1 -> {
                        MoneyManagerTextField(
                            value = principalText,
                            onValueChange = { principalText = it },
                            label = "Prepayment Principal (${formatter.currencySymbol})",
                            placeholder = "0.00",
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    else -> {
                        MoneyManagerTextField(
                            value = principalText,
                            onValueChange = { principalText = it },
                            label = "Top-Up / Disbursal Amount (${formatter.currencySymbol})",
                            placeholder = "0.00",
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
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
