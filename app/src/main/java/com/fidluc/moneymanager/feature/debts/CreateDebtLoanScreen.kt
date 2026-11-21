package com.fidluc.moneymanager.feature.debts

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fidluc.moneymanager.core.ui.components.AppScreenContainer
import com.fidluc.moneymanager.core.ui.components.EditorTopBar
import com.fidluc.moneymanager.core.ui.components.MoneyManagerDatePickerDialog
import com.fidluc.moneymanager.core.ui.components.MoneyManagerTextField
import com.fidluc.moneymanager.core.ui.icons.CalendarMonth
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.core.utils.DateUtils
import com.fidluc.moneymanager.data.database.model.DebtType
import com.fidluc.moneymanager.ui.theme.financialColors
import java.util.concurrent.TimeUnit

/**
 * Dedicated full-screen route for creating personal loans, IOUs, and counterparty debts.
 * Complies with the Zero Popup Alert Dialog & Full-Screen Creation Rule, eliminating
 * modal bottom sheet keyboard jitter, flickering, and cramped inputs.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateDebtLoanScreen(
    viewModel: DebtLoanViewModel,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
    initialType: String = "LENT_TO_OTHER",
    prefilledCounterpartyName: String? = null,
    debtLoanId: Long? = null
) {
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors
    val snackbarHostState = remember { SnackbarHostState() }
    val userMessage by viewModel.userMessage.collectAsStateWithLifecycle()

    val isEditMode = debtLoanId != null && debtLoanId > 0L

    var debtType by remember {
        mutableStateOf(
            when {
                initialType.equals("FORMAL_LOAN", ignoreCase = true) -> DebtType.FORMAL_LOAN
                initialType.equals(
                    "BORROWED_FROM_OTHER",
                    ignoreCase = true
                ) -> DebtType.BORROWED_FROM_OTHER

                else -> DebtType.LENT_TO_OTHER
            }
        )
    }

    var counterpartyName by remember { mutableStateOf(prefilledCounterpartyName ?: "") }
    var nameError by remember { mutableStateOf<String?>(null) }
    var amountText by remember { mutableStateOf("") }
    var amountError by remember { mutableStateOf<String?>(null) }
    var bankError by remember { mutableStateOf<String?>(null) }

    val counterpartyOptions by viewModel.counterpartyOptions.collectAsStateWithLifecycle()
    var selectedContactAccountId by remember { mutableStateOf<Long?>(null) }
    var isNewContactMode by remember { mutableStateOf(false) }

    val availableContacts = remember(counterpartyOptions, debtType) {
        counterpartyOptions.filter {
            if (debtType == DebtType.LENT_TO_OTHER) {
                it.debtType == DebtType.LENT_TO_OTHER
            } else {
                it.debtType == DebtType.BORROWED_FROM_OTHER || it.debtType == DebtType.FORMAL_LOAN
            }
        }
    }

    LaunchedEffect(availableContacts) {
        if (!isEditMode && selectedContactAccountId == null && availableContacts.isNotEmpty() && !isNewContactMode) {
            val prefilled = availableContacts.firstOrNull {
                it.name.equals(
                    prefilledCounterpartyName,
                    ignoreCase = true
                )
            }
                ?: availableContacts.first()
            selectedContactAccountId = prefilled.accountId
            counterpartyName = prefilled.name
        } else if (availableContacts.isEmpty()) {
            isNewContactMode = true
        }
    }

    val bankAccountsState by viewModel.bankAccountsUiState.collectAsStateWithLifecycle()
    var selectedBankId by remember { mutableLongStateOf(0L) }

    LaunchedEffect(bankAccountsState.bankAccounts) {
        if (selectedBankId == 0L && bankAccountsState.bankAccounts.isNotEmpty()) {
            selectedBankId = bankAccountsState.bankAccounts.first().id
        }
    }

    var startTimestamp by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var dueTimestamp by remember { mutableStateOf<Long?>(null) }

    var showStartDatePicker by remember { mutableStateOf(false) }
    var showDueDatePicker by remember { mutableStateOf(false) }

    var interestRateText by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var isSubmitting by remember { mutableStateOf(false) }

    LaunchedEffect(debtLoanId) {
        if (debtLoanId != null && debtLoanId > 0L) {
            val existing = viewModel.getDebtLoanById(debtLoanId)
                ?: viewModel.getDebtLoanByAccountId(debtLoanId)
            if (existing != null) {
                counterpartyName = existing.counterpartyName
                debtType = existing.debtType
                amountText = if (existing.principalAmount % 1.0 == 0.0) {
                    existing.principalAmount.toLong().toString()
                } else {
                    existing.principalAmount.toString()
                }
                startTimestamp = existing.startDate
                dueTimestamp = existing.dueDate
                interestRateText =
                    if (existing.interestRate > 0.0) existing.interestRate.toString() else ""
                notes = existing.notes
            }
        }
    }

    val isLent = debtType == DebtType.LENT_TO_OTHER

    LaunchedEffect(userMessage) {
        userMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearMessage()
        }
    }

    AppScreenContainer(
        topBar = {
            EditorTopBar(
                title = if (isEditMode) {
                    when (debtType) {
                        DebtType.LENT_TO_OTHER -> "Edit Loan Given"
                        DebtType.FORMAL_LOAN -> "Edit Bank Loan"
                        else -> "Edit Debt Borrowed"
                    }
                } else {
                    when (debtType) {
                        DebtType.LENT_TO_OTHER -> "Record Loan Given"
                        DebtType.FORMAL_LOAN -> "Record Bank Loan"
                        else -> "Record Debt Borrowed"
                    }
                },
                onDismiss = onNavigateBack
            )
        },
        bottomBar = {
            Surface(
                tonalElevation = 3.dp,
                shadowElevation = 8.dp,
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier
                    .fillMaxWidth()
                    .imePadding()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    Button(
                        onClick = {
                            val trimmedName = counterpartyName.trim()
                            if (trimmedName.isEmpty()) {
                                nameError = "Please enter contact or lender name"
                                return@Button
                            }
                            val parsedInterest = interestRateText.toDoubleOrNull() ?: 0.0

                            if (debtLoanId != null && debtLoanId > 0L) {
                                isSubmitting = true
                                viewModel.updateLoan(
                                    debtId = debtLoanId,
                                    counterpartyName = trimmedName,
                                    dueDate = dueTimestamp,
                                    interestRate = parsedInterest,
                                    notes = notes.trim(),
                                    onSuccess = onNavigateBack
                                )
                                return@Button
                            }

                            val parsedAmount = amountText.toDoubleOrNull()
                            if (parsedAmount == null || parsedAmount <= 0.0) {
                                amountError = "Please enter a valid positive amount"
                                return@Button
                            }
                            if (selectedBankId == 0L) {
                                bankError = "Please select a funding account (Bank or Cash)"
                                return@Button
                            }

                            isSubmitting = true
                            viewModel.createLoan(
                                counterpartyName = trimmedName,
                                debtType = debtType,
                                amount = parsedAmount,
                                bankAccountId = selectedBankId,
                                startDate = startTimestamp,
                                dueDate = dueTimestamp,
                                interestRate = parsedInterest,
                                notes = notes.trim(),
                                existingAccountId = if (!isNewContactMode) selectedContactAccountId else null,
                                onSuccess = onNavigateBack
                            )
                        },
                        enabled = !isSubmitting,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = when (debtType) {
                                DebtType.LENT_TO_OTHER -> finColors.income
                                DebtType.FORMAL_LOAN -> finColors.walletBlue
                                else -> finColors.rose
                            },
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                    ) {
                        Text(
                            text = if (isEditMode) "Save Changes" else when (debtType) {
                                DebtType.LENT_TO_OTHER -> "Create & Record Loan"
                                DebtType.FORMAL_LOAN -> "Create & Record Bank Loan"
                                else -> "Create & Record Debt"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                }
            }
        },
        snackbarHostState = snackbarHostState,
        isStandalone = true,
        modifier = modifier.fillMaxSize()
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 1. Direction Selector: Lent vs Borrowed vs Bank Loan
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        1.dp,
                        MaterialTheme.colorScheme.outline.copy(alpha = 0.3f),
                        RoundedCornerShape(16.dp)
                    )
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(
                        text = "TRANSACTION TYPE",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        letterSpacing = 1.sp
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                if (!isEditMode) {
                                    debtType = DebtType.LENT_TO_OTHER
                                    selectedContactAccountId = null
                                }
                            },
                            enabled = !isEditMode,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (debtType == DebtType.LENT_TO_OTHER) finColors.income else MaterialTheme.colorScheme.surfaceVariant,
                                contentColor = if (debtType == DebtType.LENT_TO_OTHER) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                            ),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(44.dp)
                        ) {
                            Text(
                                text = "I Lent",
                                fontSize = 12.sp,
                                fontWeight = if (debtType == DebtType.LENT_TO_OTHER) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1,
                                softWrap = false
                            )
                        }

                        Button(
                            onClick = {
                                if (!isEditMode) {
                                    debtType = DebtType.BORROWED_FROM_OTHER
                                    selectedContactAccountId = null
                                }
                            },
                            enabled = !isEditMode,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (debtType == DebtType.BORROWED_FROM_OTHER) finColors.rose else MaterialTheme.colorScheme.surfaceVariant,
                                contentColor = if (debtType == DebtType.BORROWED_FROM_OTHER) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                            ),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(44.dp)
                        ) {
                            Text(
                                text = "I Borrowed",
                                fontSize = 12.sp,
                                fontWeight = if (debtType == DebtType.BORROWED_FROM_OTHER) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1,
                                softWrap = false
                            )
                        }

                        Button(
                            onClick = {
                                if (!isEditMode) {
                                    debtType = DebtType.FORMAL_LOAN
                                    selectedContactAccountId = null
                                }
                            },
                            enabled = !isEditMode,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (debtType == DebtType.FORMAL_LOAN) finColors.walletBlue else MaterialTheme.colorScheme.surfaceVariant,
                                contentColor = if (debtType == DebtType.FORMAL_LOAN) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                            ),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(44.dp)
                        ) {
                            Text(
                                text = "Bank Loan",
                                fontSize = 12.sp,
                                fontWeight = if (debtType == DebtType.FORMAL_LOAN) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = when (debtType) {
                            DebtType.LENT_TO_OTHER -> "Creates a Contact account under Receivables (Asset) and transfers money from your bank to them without distorting Net Worth."
                            DebtType.FORMAL_LOAN -> "Creates a Bank Loan account under Liabilities and deposits loan principal into your bank to be tracked for EMI repayment."
                            else -> "Creates a Contact account under Payables (Liability) and deposits money into your bank to be tracked for repayment."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // 2. Counterparty Selection vs Creation & Principal Amount
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        1.dp,
                        MaterialTheme.colorScheme.outline.copy(alpha = 0.3f),
                        RoundedCornerShape(16.dp)
                    )
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    val entityLabel = when (debtType) {
                        DebtType.LENT_TO_OTHER -> "Friend / Debtor"
                        DebtType.FORMAL_LOAN -> "Bank / Institution"
                        else -> "Friend / Creditor"
                    }

                    if (!isEditMode && availableContacts.isNotEmpty()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = !isNewContactMode,
                                onClick = {
                                    isNewContactMode = false
                                    nameError = null
                                    if (selectedContactAccountId == null && availableContacts.isNotEmpty()) {
                                        selectedContactAccountId =
                                            availableContacts.first().accountId
                                        counterpartyName = availableContacts.first().name
                                    }
                                },
                                label = {
                                    Box(
                                        modifier = Modifier.fillMaxWidth(),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "Existing (${availableContacts.size})",
                                            fontSize = 11.sp,
                                            fontWeight = if (!isNewContactMode) FontWeight.Bold else FontWeight.Normal,
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = finColors.walletBlue,
                                    selectedLabelColor = Color.White
                                ),
                                modifier = Modifier.weight(1f)
                            )
                            FilterChip(
                                selected = isNewContactMode,
                                onClick = {
                                    isNewContactMode = true
                                    selectedContactAccountId = null
                                    counterpartyName = ""
                                    nameError = null
                                },
                                label = {
                                    Box(
                                        modifier = Modifier.fillMaxWidth(),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "+ Add New",
                                            fontSize = 11.sp,
                                            fontWeight = if (isNewContactMode) FontWeight.Bold else FontWeight.Normal,
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = finColors.walletBlue,
                                    selectedLabelColor = Color.White
                                ),
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Spacer(modifier = Modifier.height(10.dp))
                    }

                    if (!isEditMode && !isNewContactMode && availableContacts.isNotEmpty()) {
                        Text(
                            text = "SELECT CONTACT ACCOUNT",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            letterSpacing = 1.sp
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            availableContacts.forEach { contact ->
                                val isSelected = selectedContactAccountId == contact.accountId
                                FilterChip(
                                    selected = isSelected,
                                    onClick = {
                                        selectedContactAccountId = contact.accountId
                                        counterpartyName = contact.name
                                        nameError = null
                                    },
                                    label = {
                                        Text(
                                            text = "${contact.name} (${formatter.format(contact.currentBalance)})",
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    leadingIcon = if (isSelected) {
                                        {
                                            Icon(
                                                Icons.Default.Check,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    } else null,
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = if (isLent) finColors.income else finColors.rose,
                                        selectedLabelColor = Color.White
                                    )
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                    } else {
                        MoneyManagerTextField(
                            value = counterpartyName,
                            onValueChange = {
                                counterpartyName = it
                                nameError = null
                            },
                            readOnly = isEditMode,
                            label = "$entityLabel Name",
                            placeholder = if (debtType == DebtType.FORMAL_LOAN) "e.g., HDFC Bank, Chase Auto" else "e.g., Rahul Sharma, Landlord, Colleague",
                            isError = nameError != null,
                            supportingText = nameError?.let {
                                {
                                    Text(
                                        it,
                                        color = finColors.coral
                                    )
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        )

                        // Duplicate detection alert if in new contact mode
                        if (!isEditMode && isNewContactMode && counterpartyName.trim()
                                .isNotEmpty()
                        ) {
                            val matchingExisting = availableContacts.firstOrNull {
                                it.name.equals(counterpartyName.trim(), ignoreCase = true)
                            }
                            if (matchingExisting != null) {
                                Spacer(modifier = Modifier.height(8.dp))
                                Card(
                                    shape = RoundedCornerShape(8.dp),
                                    colors = CardDefaults.cardColors(
                                        containerColor = finColors.coral.copy(alpha = 0.12f)
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            isNewContactMode = false
                                            selectedContactAccountId = matchingExisting.accountId
                                            counterpartyName = matchingExisting.name
                                            nameError = null
                                        }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Check,
                                            contentDescription = null,
                                            tint = finColors.coral,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = "A contact named '${matchingExisting.name}' already exists. Tap here to select them and avoid duplicate accounts.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))
                    }

                    MoneyManagerTextField(
                        value = amountText,
                        onValueChange = {
                            if (!isEditMode) {
                                amountText = it
                                amountError = null
                            }
                        },
                        readOnly = isEditMode,
                        label = "Principal Amount (${formatter.currencySymbol})",
                        placeholder = "0.00",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        isError = amountError != null,
                        supportingText = if (isEditMode) {
                            {
                                Text(
                                    "Principal is locked to maintain double-entry balance.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        } else {
                            amountError?.let { { Text(it, color = finColors.coral) } }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            // 3. Settlement Account Selector (Paid From / Deposited To) - only needed on initial creation
            if (!isEditMode) {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(
                            1.dp,
                            MaterialTheme.colorScheme.outline.copy(alpha = 0.3f),
                            RoundedCornerShape(16.dp)
                        )
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = if (isLent) "PAID FROM (SOURCE ACCOUNT)" else "DEPOSITED TO (DESTINATION ACCOUNT)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            letterSpacing = 1.sp
                        )
                        Spacer(modifier = Modifier.height(8.dp))

                        if (bankAccountsState.bankAccounts.isEmpty()) {
                            Text(
                                text = "No liquid bank or cash accounts found.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                bankAccountsState.bankAccounts.forEach { acc ->
                                    val isSelected = selectedBankId == acc.id
                                    FilterChip(
                                        selected = isSelected,
                                        onClick = {
                                            selectedBankId = acc.id
                                            bankError = null
                                        },
                                        label = {
                                            Text(
                                                text = acc.name,
                                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                            )
                                        },
                                        leadingIcon = if (isSelected) {
                                            {
                                                Icon(
                                                    Icons.Default.Check,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        } else null,
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = finColors.walletBlue,
                                            selectedLabelColor = Color.White
                                        )
                                    )
                                }
                            }
                        }

                        if (bankError != null) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = bankError!!,
                                style = MaterialTheme.typography.bodySmall,
                                color = finColors.coral
                            )
                        }
                    }
                }
            }

            // 4. Dates & Due Date Schedule
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        1.dp,
                        MaterialTheme.colorScheme.outline.copy(alpha = 0.3f),
                        RoundedCornerShape(16.dp)
                    )
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(
                        text = "SCHEDULE & DUE DATES",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        letterSpacing = 1.sp
                    )
                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        // Loan Date (Disbursement)
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier
                                .weight(1f)
                                .clickable { showStartDatePicker = true }
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(
                                    text = "Loan Date",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.CalendarMonth,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = DateUtils.formatDate(startTimestamp),
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }

                        // Due Date
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier
                                .weight(1f)
                                .clickable { showDueDatePicker = true }
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(
                                    text = "Due Date",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.CalendarMonth,
                                        contentDescription = null,
                                        tint = if (dueTimestamp != null) finColors.rose else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = dueTimestamp?.let { DateUtils.formatDate(it) }
                                            ?: "None",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Quick Due Date Shortcuts
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(
                            7 to "+7 Days",
                            15 to "+15 Days",
                            30 to "+30 Days",
                            60 to "+60 Days",
                            90 to "+90 Days"
                        ).forEach { (days, label) ->
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.clickable {
                                    dueTimestamp =
                                        startTimestamp + TimeUnit.DAYS.toMillis(days.toLong())
                                }
                            ) {
                                Text(
                                    text = label,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }

                        if (dueTimestamp != null) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = finColors.coral.copy(alpha = 0.15f),
                                modifier = Modifier.clickable { dueTimestamp = null }
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Clear,
                                        contentDescription = "Clear",
                                        tint = finColors.coral,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = "Clear",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = finColors.coral
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 5. Interest Rate & Notes
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        1.dp,
                        MaterialTheme.colorScheme.outline.copy(alpha = 0.3f),
                        RoundedCornerShape(16.dp)
                    )
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    MoneyManagerTextField(
                        value = interestRateText,
                        onValueChange = { interestRateText = it },
                        label = "Annual Interest Rate (% p.a. optional)",
                        placeholder = "0.0 (Leave blank for 0%)",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    MoneyManagerTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = "Notes / Reason (optional)",
                        placeholder = "e.g., Travel loan, Emergency help, Split bill",
                        singleLine = false,
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            Spacer(modifier = Modifier.height(20.dp))
        }
    }

    // Date Pickers
    if (showStartDatePicker) {
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = startTimestamp)
        MoneyManagerDatePickerDialog(
            state = datePickerState,
            onDismissRequest = { showStartDatePicker = false },
            onConfirm = { selectedMillis ->
                selectedMillis?.let { startTimestamp = it }
                showStartDatePicker = false
            }
        )
    }

    if (showDueDatePicker) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = dueTimestamp
                ?: (startTimestamp + TimeUnit.DAYS.toMillis(30))
        )
        MoneyManagerDatePickerDialog(
            state = datePickerState,
            onDismissRequest = { showDueDatePicker = false },
            onConfirm = { selectedMillis ->
                selectedMillis?.let { dueTimestamp = it }
                showDueDatePicker = false
            }
        )
    }
}
