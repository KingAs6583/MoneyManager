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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.unit.dp
import com.fidluc.moneymanager.core.ui.components.AppScreenContainer
import com.fidluc.moneymanager.core.ui.components.EditorTopBar
import com.fidluc.moneymanager.core.ui.components.MoneyManagerDatePickerDialog
import com.fidluc.moneymanager.core.ui.components.MoneyManagerModalBottomSheet
import com.fidluc.moneymanager.core.ui.components.MoneyManagerTextField
import com.fidluc.moneymanager.core.ui.icons.CalendarMonth
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.core.utils.DateUtils
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.model.DebtLoanSummaryTuple
import com.fidluc.moneymanager.data.database.model.DebtType
import com.fidluc.moneymanager.data.database.model.EntryType
import com.fidluc.moneymanager.data.database.model.JournalWithLegs
import com.fidluc.moneymanager.data.repository.DebtLoanRepository.PersonalIouAction
import com.fidluc.moneymanager.feature.ledger.components.TransactionBottomSheetSelector
import com.fidluc.moneymanager.feature.ledger.components.TransactionFormHeader
import com.fidluc.moneymanager.ui.theme.financialColors
import kotlinx.coroutines.launch

private data class CounterpartyNetItem(
    val name: String,
    val receivableDr: Double,
    val payableCr: Double
) {
    val netBalance: Double get() = receivableDr - payableCr
}

/**
 * Unified AddTransaction-style screen for Personal IOUs:
 * Supports Lend (Dr), Receive, Borrow (Cr), and Pay Back across all contacts with automatic
 * single-party Dr/Cr net offsetting and no accidental default selections.
 */
private val P2P_TX_TABS = listOf("Lend", "Receive", "Borrow", "Pay Back")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PersonalDebtTransactionScreen(
    modifier: Modifier = Modifier,
    initialMode: String = "LENT_TO_OTHER",
    initialDebtId: Long? = null,
    editingJournal: JournalWithLegs? = null,
    personalSummaries: List<DebtLoanSummaryTuple>,
    bankAccounts: List<AccountEntity>,
    bankAccountBalances: Map<Long, Double> = emptyMap(),
    onRecordPersonalIou: suspend (
        counterpartyName: String,
        action: PersonalIouAction,
        amount: Double,
        bankAccountId: Long,
        notes: String,
        timestamp: Long,
        dueDate: Long?
    ) -> Unit,
    onUpdatePersonalIou: (suspend (
        journalId: Long,
        counterpartyName: String,
        action: PersonalIouAction,
        amount: Double,
        bankAccountId: Long,
        notes: String,
        timestamp: Long,
        dueDate: Long?
    ) -> Unit)? = null,
    onCreateNewContactDebt: (debtType: String) -> Unit,
    onNavigateToCalculator: (initialAmount: String) -> Unit = {},
    calculatorResult: Double? = null,
    onClearCalculatorResult: () -> Unit = {},
    onNavigateBack: () -> Unit
) {
    val finColors = MaterialTheme.financialColors
    val formatter = LocalFinancialPrivacyFormatter.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var showInfoSheet by rememberSaveable { mutableStateOf(false) }

    val tabs = P2P_TX_TABS
    var selectedTab by rememberSaveable {
        mutableIntStateOf(
            if (initialMode.equals("BORROWED_FROM_OTHER", ignoreCase = true)) 2 else 0
        )
    }

    val currentAction = when (selectedTab) {
        0 -> PersonalIouAction.LEND
        1 -> PersonalIouAction.RECEIVE
        2 -> PersonalIouAction.BORROW
        else -> PersonalIouAction.PAY_BACK
    }

    val counterparties = remember(personalSummaries) {
        personalSummaries
            .filter { it.debtType != DebtType.FORMAL_LOAN }
            .groupBy { it.counterpartyName.trim().lowercase() }
            .values
            .map { group ->
                val displayName = group.first().counterpartyName.trim()
                val dr = group.filter { it.debtType == DebtType.LENT_TO_OTHER }
                    .sumOf { maxOf(0.0, it.currentBalance) }
                val cr = group.filter { it.debtType == DebtType.BORROWED_FROM_OTHER }
                    .sumOf { maxOf(0.0, it.currentBalance) }
                CounterpartyNetItem(
                    name = displayName,
                    receivableDr = dr,
                    payableCr = cr
                )
            }
            .sortedBy { it.name.lowercase() }
    }

    var selectedPersonKey by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(initialDebtId, personalSummaries) {
        if (selectedPersonKey == null && initialDebtId != null) {
            personalSummaries.find { it.id == initialDebtId }?.let { match ->
                selectedPersonKey = match.counterpartyName.trim().lowercase()
            }
        }
    }
    val selectedPerson = remember(counterparties, selectedPersonKey) {
        selectedPersonKey?.let { key ->
            counterparties.find { it.name.lowercase() == key }
        }
    }

    var selectedBankId by rememberSaveable { mutableStateOf<Long?>(null) }
    var selectedTimestamp by rememberSaveable { mutableLongStateOf(System.currentTimeMillis()) }
    var showDatePicker by remember { mutableStateOf(false) }
    var dueTimestamp by rememberSaveable { mutableStateOf<Long?>(null) }
    var showDueDatePicker by remember { mutableStateOf(false) }

    var amountText by rememberSaveable { mutableStateOf("") }
    var notesText by rememberSaveable { mutableStateOf("") }
    var isSubmitting by remember { mutableStateOf(false) }

    var isEditPrefilled by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(editingJournal, personalSummaries, bankAccounts) {
        if (!isEditPrefilled && editingJournal != null && personalSummaries.isNotEmpty()) {
            val bankIds = bankAccounts.map { it.id }.toSet()
            val summaryByAccId = personalSummaries.associateBy { it.accountId }
            val debtLeg =
                editingJournal.legs.firstOrNull { summaryByAccId.containsKey(it.accountId) }
            val bankLeg = editingJournal.legs.firstOrNull { bankIds.contains(it.accountId) }
            val debtSummary = debtLeg?.let { summaryByAccId[it.accountId] }

            if (debtSummary != null) {
                selectedPersonKey = debtSummary.counterpartyName.trim().lowercase()
                dueTimestamp = debtSummary.dueDate
                selectedTab = when {
                    debtSummary.debtType == DebtType.LENT_TO_OTHER && debtLeg.entryType == EntryType.DEBIT -> 0
                    debtSummary.debtType == DebtType.LENT_TO_OTHER && debtLeg.entryType == EntryType.CREDIT -> 1
                    debtSummary.debtType == DebtType.BORROWED_FROM_OTHER && debtLeg.entryType == EntryType.CREDIT -> 2
                    else -> 3
                }
            }
            if (bankLeg != null) {
                selectedBankId = bankLeg.accountId
            }
            val amt = debtLeg?.amount ?: bankLeg?.amount ?: 0.0
            if (amt > 0.0) {
                amountText = if (amt % 1.0 == 0.0) amt.toLong().toString() else amt.toString()
            }
            selectedTimestamp = editingJournal.journal.timestamp
            notesText = editingJournal.legs.firstOrNull { it.notes.isNotBlank() }?.notes ?: ""
            isEditPrefilled = true
        }
    }

    LaunchedEffect(calculatorResult) {
        if (calculatorResult != null && calculatorResult > 0.0) {
            amountText = if (calculatorResult % 1.0 == 0.0) {
                calculatorResult.toLong().toString()
            } else {
                String.format(java.util.Locale.US, "%.2f", calculatorResult)
            }
            onClearCalculatorResult()
        }
    }

    val isMoneyIn =
        currentAction == PersonalIouAction.RECEIVE || currentAction == PersonalIouAction.BORROW
    val accentColor = if (isMoneyIn) finColors.income else finColors.rose
    val accentContentColor = if (isMoneyIn) finColors.onIncome else finColors.onRose

    AppScreenContainer(
        isStandalone = true,
        topBar = {
            EditorTopBar(
                title = if (editingJournal != null) "Edit Personal IOU" else "Friend / Personal IOU",
                onDismiss = onNavigateBack,
                actions = {
                    IconButton(onClick = { showInfoSheet = true }) {
                        Icon(
                            imageVector = Icons.Outlined.Info,
                            contentDescription = "Personal IOU Guide"
                        )
                    }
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
                            if (selectedPerson == null) {
                                scope.launch { snackbarHostState.showSnackbar("Please select a person first") }
                                return@Button
                            }
                            val bankId = selectedBankId
                            if (bankId == null) {
                                scope.launch { snackbarHostState.showSnackbar("Please select a bank or cash account") }
                                return@Button
                            }
                            val amount = amountText.toDoubleOrNull() ?: 0.0
                            if (!amount.isFinite() || amount <= 0.0) {
                                scope.launch { snackbarHostState.showSnackbar("Please enter an amount greater than 0") }
                                return@Button
                            }
                            isSubmitting = true
                            scope.launch {
                                try {
                                    if (editingJournal != null && onUpdatePersonalIou != null) {
                                        onUpdatePersonalIou(
                                            editingJournal.journal.id,
                                            selectedPerson.name,
                                            currentAction,
                                            amount,
                                            bankId,
                                            notesText,
                                            selectedTimestamp,
                                            if (currentAction == PersonalIouAction.LEND || currentAction == PersonalIouAction.BORROW) {
                                                dueTimestamp
                                            } else {
                                                null
                                            }
                                        )
                                    } else {
                                        onRecordPersonalIou(
                                            selectedPerson.name,
                                            currentAction,
                                            amount,
                                            bankId,
                                            notesText,
                                            selectedTimestamp,
                                            if (currentAction == PersonalIouAction.LEND || currentAction == PersonalIouAction.BORROW) {
                                                dueTimestamp
                                            } else {
                                                null
                                            }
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
                            .heightIn(min = 52.dp)
                    ) {
                        Text(
                            text = if (isSubmitting) "Saving..." else "Save ${tabs[selectedTab]}",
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
                selectedTabIndex = selectedTab,
                onTabSelected = { selectedTab = it },
                selectedTimestamp = selectedTimestamp,
                onDatePickerClick = { showDatePicker = true },
                amountText = amountText,
                onAmountChange = { amountText = it },
                onCalculatorClick = { onNavigateToCalculator(amountText) },
                currencySymbol = formatter.currencySymbol,
                themeTabColor = accentColor
            )

            TransactionBottomSheetSelector(
                label = "Person / Counterparty",
                items = counterparties,
                selectedItem = selectedPerson,
                onSelect = { selectedPersonKey = it.name.lowercase() },
                itemLabel = { it.name },
                itemKey = { it.name.lowercase() },
                itemSecondaryLabel = { item ->
                    when {
                        item.netBalance > 0.005 -> "Owes you ${formatter.formatOverview(item.netBalance)}"
                        item.netBalance < -0.005 -> "You owe ${formatter.formatOverview(-item.netBalance)}"
                        else -> "Settled"
                    }
                },
                searchPlaceholder = "Search person...",
                onAddNewClick = {
                    val targetType =
                        if (currentAction == PersonalIouAction.BORROW || currentAction == PersonalIouAction.PAY_BACK) {
                            "BORROWED_FROM_OTHER"
                        } else {
                            "LENT_TO_OTHER"
                        }
                    onCreateNewContactDebt(targetType)
                },
                addNewLabel = "Add New Person"
            )

            if (counterparties.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "No people added yet. Tap \"Person / Counterparty\" -> \"+ Add New Person\" to start.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }

            val previewAmount = remember(amountText) { amountText.toDoubleOrNull() ?: 0.0 }
            if (selectedPerson != null && previewAmount > 0.0) {
                val delta = when (currentAction) {
                    PersonalIouAction.LEND -> previewAmount
                    PersonalIouAction.RECEIVE -> -previewAmount
                    PersonalIouAction.BORROW -> -previewAmount
                    PersonalIouAction.PAY_BACK -> previewAmount
                }
                val afterNet = selectedPerson.netBalance + delta
                val isOverSettlement = when (currentAction) {
                    PersonalIouAction.RECEIVE -> previewAmount > selectedPerson.receivableDr + 0.005
                    PersonalIouAction.PAY_BACK -> previewAmount > selectedPerson.payableCr + 0.005
                    else -> false
                }
                val formatNet: (Double) -> String = { net ->
                    when {
                        net > 0.005 -> "Owes you ${formatter.formatOverview(net)}"
                        net < -0.005 -> "You owe ${formatter.formatOverview(-net)}"
                        else -> "Settled"
                    }
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (isOverSettlement) {
                        finColors.coral.copy(alpha = 0.12f)
                    } else {
                        accentColor.copy(alpha = 0.08f)
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "Net: ${formatNet(selectedPerson.netBalance)} → After: ${
                                formatNet(
                                    afterNet
                                )
                            }",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            color = if (isOverSettlement) finColors.coral else accentColor
                        )
                        if (isOverSettlement) {
                            Text(
                                text = "Heads up: amount exceeds open balance and will flip the net direction.",
                                style = MaterialTheme.typography.labelSmall,
                                color = finColors.coral
                            )
                        }
                    }
                }
            }

            TransactionBottomSheetSelector(
                label = if (isMoneyIn) "Deposit To Account" else "Pay From Account",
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
                searchPlaceholder = "Search bank or cash account..."
            )
            Text(
                text = if (isMoneyIn) {
                    "Incoming cash will be deposited into this account."
                } else {
                    "Outgoing cash will be paid from this account."
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (currentAction == PersonalIouAction.LEND || currentAction == PersonalIouAction.BORROW) {
                androidx.compose.material3.OutlinedCard(
                    onClick = { showDueDatePicker = true },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = "Due Date (Optional)",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = dueTimestamp?.let {
                                    DateUtils.formatDate(
                                        it,
                                        com.fidluc.moneymanager.core.ui.privacy.LocalDateFormat.current
                                    )
                                } ?: "Not set",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = if (dueTimestamp != null) MaterialTheme.colorScheme.onSurface
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (dueTimestamp != null) {
                                IconButton(
                                    onClick = { dueTimestamp = null },
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Clear due date",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                            Icon(
                                imageVector = Icons.Outlined.CalendarMonth,
                                contentDescription = "Select Due Date",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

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

    if (showInfoSheet) {
        MoneyManagerModalBottomSheet(
            onDismissRequest = { showInfoSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Personal IOU & Debt Guide",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                HorizontalDivider()
                Text(
                    text = "Receivable - They Owe You\nMoney you lent out. Increases what this person owes you.",
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(
                    text = "Payable - You Owe Them\nMoney you borrowed. Increases what you owe this person.",
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(
                    text = "Same Person Lent & Borrowed (Auto-Netting)\nYou can both lend to and borrow from the same friend. The app automatically nets both sides into one net balance (e.g. Lent 1,000 - Borrowed 400 = Net Owes You 600).",
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(
                    text = "Good Debt vs. Bad Debt\nGood Debt is active, recoverable money. If someone cannot pay you back, open their detail screen and tap Write Off as Bad Debt. This logs a Bad Debt Expense without changing your bank/cash balance. If they ever pay later, use Recover Bad Debt to log it as Income.",
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(modifier = Modifier.height(8.dp))
            }
        }
    }
}
