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
import com.fidluc.moneymanager.data.database.model.DebtType
import com.fidluc.moneymanager.feature.ledger.components.TransactionBottomSheetSelector
import com.fidluc.moneymanager.ui.theme.financialColors
import kotlinx.coroutines.launch

/**
 * Clean, AddTransaction-style screen dedicated to Personal IOU transactions:
 * - For Lent (LENT_TO_OTHER): Lend More | Receive Repayment
 * - For Borrowed (BORROWED_FROM_OTHER): Borrow More | Pay Back
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PersonalDebtTransactionScreen(
    modifier: Modifier = Modifier,
    initialMode: String = "LENT_TO_OTHER",
    initialDebtId: Long? = null,
    activeDebts: List<DebtLoanEntity>,
    bankAccounts: List<AccountEntity>,
    onRecordAdditionalPrincipal: suspend (
        debtId: Long,
        amount: Double,
        bankAccountId: Long,
        notes: String,
        timestamp: Long,
        dueDate: Long?
    ) -> Unit,
    onRecordRepayment: suspend (
        debtId: Long,
        amount: Double,
        bankAccountId: Long,
        notes: String
    ) -> Unit,
    onCreateNewContactDebt: (debtType: String) -> Unit,
    onNavigateBack: () -> Unit
) {
    val finColors = MaterialTheme.financialColors
    val formatter = LocalFinancialPrivacyFormatter.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val isLentFlow = !initialMode.equals("BORROWED_FROM_OTHER", ignoreCase = true)
    val filteredDebts = remember(activeDebts, isLentFlow) {
        val targetType = if (isLentFlow) DebtType.LENT_TO_OTHER else DebtType.BORROWED_FROM_OTHER
        activeDebts.filter { it.debtType == targetType }
    }

    val tabs = remember(isLentFlow) {
        if (isLentFlow) listOf("Lend More", "Receive") else listOf("Borrow More", "Pay Back")
    }
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }

    var selectedDebtId by rememberSaveable {
        mutableStateOf(
            initialDebtId ?: filteredDebts.firstOrNull()?.id
        )
    }
    LaunchedEffect(filteredDebts) {
        if (selectedDebtId == null && filteredDebts.isNotEmpty()) {
            selectedDebtId = initialDebtId ?: filteredDebts.first().id
        }
    }
    val selectedDebt = remember(filteredDebts, selectedDebtId) {
        filteredDebts.find { it.id == selectedDebtId }
    }

    var selectedBankId by rememberSaveable { mutableStateOf(bankAccounts.firstOrNull()?.id) }
    LaunchedEffect(bankAccounts) {
        if (selectedBankId == null && bankAccounts.isNotEmpty()) {
            selectedBankId = bankAccounts.first().id
        }
    }

    var selectedTimestamp by rememberSaveable { mutableLongStateOf(System.currentTimeMillis()) }
    var showDatePicker by remember { mutableStateOf(false) }
    var dueTimestamp by rememberSaveable { mutableStateOf<Long?>(null) }
    var showDueDatePicker by remember { mutableStateOf(false) }

    var amountText by rememberSaveable { mutableStateOf("") }
    var notesText by rememberSaveable { mutableStateOf("") }
    var isSubmitting by remember { mutableStateOf(false) }

    val accentColor = if ((isLentFlow && selectedTab == 1) || (!isLentFlow && selectedTab == 0)) {
        finColors.income
    } else {
        finColors.rose
    }

    AppScreenContainer(
        isStandalone = true,
        topBar = {
            EditorTopBar(
                title = if (isLentFlow) "Lend / Receive Money" else "Borrow / Pay Back",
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
                            val bankId = selectedBankId
                            if (selectedDebt == null) {
                                scope.launch { snackbarHostState.showSnackbar("Please select or create a contact first") }
                                return@Button
                            }
                            if (bankId == null) {
                                scope.launch { snackbarHostState.showSnackbar("Please select a bank account") }
                                return@Button
                            }
                            val amount = amountText.toDoubleOrNull() ?: 0.0
                            if (amount <= 0.0) {
                                scope.launch { snackbarHostState.showSnackbar("Please enter an amount greater than 0") }
                                return@Button
                            }
                            isSubmitting = true
                            scope.launch {
                                try {
                                    if (selectedTab == 0) {
                                        onRecordAdditionalPrincipal(
                                            selectedDebt.id,
                                            amount,
                                            bankId,
                                            notesText,
                                            selectedTimestamp,
                                            dueTimestamp
                                        )
                                    } else {
                                        onRecordRepayment(
                                            selectedDebt.id,
                                            amount,
                                            bankId,
                                            notesText
                                        )
                                    }
                                    onNavigateBack()
                                } catch (e: Exception) {
                                    isSubmitting = false
                                    snackbarHostState.showSnackbar(
                                        e.message ?: "Failed to save transaction"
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
                label = if (isLentFlow) "Friend / Debtor" else "Friend / Creditor",
                items = filteredDebts,
                selectedItem = selectedDebt,
                onSelect = { selectedDebtId = it.id },
                itemLabel = { it.counterpartyName },
                itemKey = { it.id },
                itemSecondaryLabel = { "Principal ${formatter.formatOverview(it.principalAmount)}" },
                searchPlaceholder = "Search contact...",
                onAddNewClick = {
                    onCreateNewContactDebt(if (isLentFlow) "LENT_TO_OTHER" else "BORROWED_FROM_OTHER")
                },
                addNewLabel = "+ Add New Contact / Debt"
            )

            TransactionBottomSheetSelector(
                label = if ((isLentFlow && selectedTab == 1) || (!isLentFlow && selectedTab == 0)) "Deposit To Bank" else "Pay From Bank",
                items = bankAccounts,
                selectedItem = bankAccounts.find { it.id == selectedBankId },
                onSelect = { selectedBankId = it.id },
                itemLabel = { it.name },
                itemKey = { it.id },
                itemSecondaryLabel = { it.subType.name.replace("_", " ") },
                searchPlaceholder = "Search bank account..."
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            MoneyManagerTextField(
                value = amountText,
                onValueChange = { amountText = it },
                label = "Amount (${formatter.currencySymbol})",
                placeholder = "0.00",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            if (selectedTab == 0) {
                Surface(
                    onClick = { showDueDatePicker = true },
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
                            text = "Due Date (Optional)",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = dueTimestamp?.let { DateUtils.formatDate(it) } ?: "Not set",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            MoneyManagerTextField(
                value = notesText,
                onValueChange = { notesText = it },
                label = "Notes (Optional)",
                placeholder = "e.g. Cash, UPI",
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

    if (showDueDatePicker) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = dueTimestamp ?: System.currentTimeMillis()
        )
        MoneyManagerDatePickerDialog(
            state = datePickerState,
            onDismissRequest = { showDueDatePicker = false },
            onConfirm = { millis ->
                dueTimestamp = millis
                showDueDatePicker = false
            }
        )
    }
}
