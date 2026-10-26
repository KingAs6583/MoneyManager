package com.fidluc.moneymanager.feature.ledger

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fidluc.moneymanager.core.ui.components.MoneyManagerTextField
import com.fidluc.moneymanager.core.ui.components.SelectionSheet
import com.fidluc.moneymanager.core.ui.components.TaxChargesSection
import com.fidluc.moneymanager.core.ui.icons.CalendarMonth
import com.fidluc.moneymanager.core.ui.icons.Calculate
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.core.utils.DateUtils
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.EntryType
import com.fidluc.moneymanager.feature.accounts.components.InlineAccountCreationSheet
import com.fidluc.moneymanager.feature.accounts.components.InlineCategoryCreationSheet
import com.fidluc.moneymanager.feature.ledger.components.PostIncomeAllocationPrompt
import com.fidluc.moneymanager.ui.theme.financialColors
import kotlinx.coroutines.launch

/**
 * Full-screen transaction creation screen with:
 * - Re-ordered tabs: Income (0), Expense (1), Transfer (2)
 * - Direct inline system numeric keyboard input for Amount with intact Calculator icon
 * - Smart narrowing down of options (Default account & category pre-selected, optional fields collapsed)
 * - 1-tap DatePicker modal
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddTransactionScreen(
    initialType: String = "EXPENSE",
    prefilledAssetId: Long? = null,
    prefilledTimestamp: Long? = null,
    prefillJournalId: Long? = null,
    viewModel: AddTransactionViewModel,
    onNavigateBack: () -> Unit,
    onNavigateToCalculator: (initialAmount: String) -> Unit = {},
    calculatorResult: Double? = null,
    modifier: Modifier = Modifier
) {
    val assetAccounts by viewModel.assetAccountsState.collectAsStateWithLifecycle()
    val expenseCategories by viewModel.expenseCategoriesState.collectAsStateWithLifecycle()
    val incomeCategories by viewModel.incomeCategoriesState.collectAsStateWithLifecycle()
    val envelopes by viewModel.envelopesState.collectAsStateWithLifecycle()
    val activeAssets by viewModel.activeAssetsState.collectAsStateWithLifecycle()
    val finColors = MaterialTheme.financialColors
    val formatter = LocalFinancialPrivacyFormatter.current
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()

    // Re-ordered Tabs: Income (0), Expense (1), Transfer (2)
    val tabs = listOf("Income", "Expense", "Transfer")
    val initialPageIndex = when (initialType.uppercase()) {
        "EXPENSE" -> 1
        "TRANSFER" -> 2
        else -> 0 // INCOME
    }
    var selectedTabTypeIndex by remember { mutableIntStateOf(initialPageIndex) }

    // Date Picker State
    var selectedTimestamp by remember { mutableLongStateOf(prefilledTimestamp ?: System.currentTimeMillis()) }
    var showDatePickerDialog by remember { mutableStateOf(false) }

    // Amount State (Direct inline input)
    var amountText by remember { mutableStateOf("") }

    LaunchedEffect(calculatorResult) {
        if (calculatorResult != null && calculatorResult > 0.0) {
            amountText = if (calculatorResult % 1.0 == 0.0) {
                calculatorResult.toLong().toString()
            } else {
                String.format(java.util.Locale.US, "%.2f", calculatorResult)
            }
        }
    }

    // Text & Metadata State
    var descriptionText by remember { mutableStateOf("") }
    var notesText by remember { mutableStateOf("") }

    // Tax & Frictional Charges State (for Expense)
    var taxAmount by remember { mutableDoubleStateOf(0.0) }
    var frictionalCost by remember { mutableDoubleStateOf(0.0) }

    // Toggle for Advanced Optional Details (Envelope, Tax, Linked Asset)
    var showAdditionalDetails by remember { mutableStateOf(false) }

    // Account & Category selections (Start Blank)
    var selectedAssetAccountId by remember { mutableStateOf<Long?>(null) }
    var selectedToAssetAccountId by remember { mutableStateOf<Long?>(null) }
    var selectedExpenseCategoryId by remember { mutableStateOf<Long?>(null) }
    var selectedIncomeCategoryId by remember { mutableStateOf<Long?>(null) }
    var selectedEnvelopeId by remember { mutableStateOf<Long?>(null) }
    var selectedLinkedAssetId by remember(activeAssets) {
        mutableStateOf<Long?>(prefilledAssetId)
    }

    // Inline Creation Sheet State
    var showInlineAccountSheet by remember { mutableStateOf(false) }
    var inlineAccountTargetField by remember { mutableStateOf("ASSET") }
    var showInlineCategorySheet by remember { mutableStateOf(false) }
    var inlineCategoryType by remember { mutableStateOf(AccountType.EXPENSE) }

    // Prefill form for editing
    var isPrefilled by remember { mutableStateOf(false) }
    LaunchedEffect(prefillJournalId, assetAccounts, expenseCategories, incomeCategories) {
        if (prefillJournalId != null && prefillJournalId > 0 && !isPrefilled && assetAccounts.isNotEmpty()) {
            viewModel.loadTransactionForEdit(prefillJournalId).collect { journalWithLegs ->
                if (journalWithLegs != null) {
                    val journal = journalWithLegs.journal
                    val legs = journalWithLegs.legs
                    val debitLeg = legs.firstOrNull { it.entryType == EntryType.DEBIT }
                    val creditLeg = legs.firstOrNull { it.entryType == EntryType.CREDIT }

                    descriptionText = journal.description
                    notesText = legs.firstOrNull { it.notes.isNotBlank() }?.notes ?: ""
                    selectedTimestamp = journal.timestamp
                    taxAmount = journal.taxAmount
                    frictionalCost = journal.frictionalCost
                    if (journal.linkedAssetId != null) {
                        selectedLinkedAssetId = journal.linkedAssetId
                    }

                    val amt = debitLeg?.amount ?: creditLeg?.amount ?: 0.0
                    if (amt > 0.0) {
                        amountText = if (amt % 1.0 == 0.0) {
                            amt.toLong().toString()
                        } else {
                            String.format(java.util.Locale.US, "%.2f", amt)
                        }
                    }

                    val debitAccountId = debitLeg?.accountId
                    val creditAccountId = creditLeg?.accountId

                    val isCreditAsset = assetAccounts.any { it.id == creditAccountId }
                    val isDebitAsset = assetAccounts.any { it.id == debitAccountId }
                    val isCreditIncome = incomeCategories.any { it.id == creditAccountId }

                    if (isDebitAsset && isCreditAsset) {
                        selectedTabTypeIndex = 2 // Transfer
                        if (creditAccountId != null) selectedAssetAccountId = creditAccountId
                        if (debitAccountId != null) selectedToAssetAccountId = debitAccountId
                    } else if (isCreditIncome || isDebitAsset) {
                        selectedTabTypeIndex = 0 // Income
                        if (debitAccountId != null) selectedAssetAccountId = debitAccountId
                        if (creditAccountId != null) selectedIncomeCategoryId = creditAccountId
                    } else {
                        selectedTabTypeIndex = 1 // Expense
                        if (creditAccountId != null) selectedAssetAccountId = creditAccountId
                        if (debitAccountId != null) selectedExpenseCategoryId = debitAccountId
                    }

                    if (taxAmount > 0.0 || frictionalCost > 0.0 || journal.linkedAssetId != null) {
                        showAdditionalDetails = true
                    }
                    isPrefilled = true
                }
            }
        }
    }

    var postAllocationSummary by remember { mutableStateOf<IncomeAllocationPostSaveSummary?>(null) }

    // Listen to income allocation event
    LaunchedEffect(Unit) {
        viewModel.postIncomeAllocationEvent.collect { summary ->
            val allocResult = summary.allocationResult
            if (allocResult != null && allocResult.allocations.isNotEmpty()) {
                val count = allocResult.allocations.size
                val snackbarResult = snackbarHostState.showSnackbar(
                    message = "Income allocated across $count envelope(s)",
                    actionLabel = "Inspect Allocation",
                    duration = SnackbarDuration.Short
                )
                if (snackbarResult == SnackbarResult.ActionPerformed) {
                    postAllocationSummary = summary
                } else {
                    onNavigateBack()
                }
            } else {
                onNavigateBack()
            }
        }
    }

    // Listen to save success for non-income transactions
    LaunchedEffect(Unit) {
        viewModel.saveSuccessEvent.collect {
            if (selectedTabTypeIndex != 0) {
                onNavigateBack()
            }
        }
    }

    // Listen to error message
    val viewModelError by viewModel.errorMessage.collectAsStateWithLifecycle()
    LaunchedEffect(viewModelError) {
        viewModelError?.let {
            snackbarHostState.showSnackbar(it)
        }
    }

    fun submitTransaction() {
        val finalAmount = amountText.toDoubleOrNull()
        if (finalAmount == null || finalAmount <= 0.0) {
            coroutineScope.launch {
                snackbarHostState.showSnackbar("Please enter a valid amount greater than 0")
            }
            return
        }

        when (selectedTabTypeIndex) {
            0 -> { // Income
                val toId = selectedAssetAccountId
                val catId = selectedIncomeCategoryId
                if (toId == null || catId == null) {
                    coroutineScope.launch { snackbarHostState.showSnackbar("Please select deposit account and category") }
                    return
                }
                if (prefillJournalId != null) {
                    viewModel.updateIncome(
                        journalId = prefillJournalId,
                        amount = finalAmount,
                        toAccountId = toId,
                        categoryAccountId = catId,
                        description = descriptionText.ifBlank { "Income" },
                        notes = notesText,
                        timestamp = selectedTimestamp
                    )
                } else {
                    viewModel.saveIncome(
                        amount = finalAmount,
                        toAccountId = toId,
                        categoryAccountId = catId,
                        description = descriptionText.ifBlank { "Income" },
                        notes = notesText,
                        timestamp = selectedTimestamp
                    )
                }
            }
            1 -> { // Expense
                val fromId = selectedAssetAccountId
                val catId = selectedExpenseCategoryId
                if (fromId == null || catId == null) {
                    coroutineScope.launch { snackbarHostState.showSnackbar("Please select payment account and category") }
                    return
                }
                if (prefillJournalId != null) {
                    viewModel.updateExpense(
                        journalId = prefillJournalId,
                        amount = finalAmount,
                        fromAccountId = fromId,
                        categoryAccountId = catId,
                        envelopeId = if (showAdditionalDetails) selectedEnvelopeId else null,
                        description = descriptionText.ifBlank { "Expense" },
                        notes = notesText,
                        linkedAssetId = if (showAdditionalDetails) selectedLinkedAssetId else null,
                        taxAmount = if (showAdditionalDetails) taxAmount else 0.0,
                        frictionalCost = if (showAdditionalDetails) frictionalCost else 0.0,
                        timestamp = selectedTimestamp
                    )
                } else {
                    viewModel.saveExpense(
                        amount = finalAmount,
                        fromAccountId = fromId,
                        categoryAccountId = catId,
                        envelopeId = if (showAdditionalDetails) selectedEnvelopeId else null,
                        description = descriptionText.ifBlank { "Expense" },
                        notes = notesText,
                        linkedAssetId = if (showAdditionalDetails) selectedLinkedAssetId else null,
                        taxAmount = if (showAdditionalDetails) taxAmount else 0.0,
                        frictionalCost = if (showAdditionalDetails) frictionalCost else 0.0,
                        timestamp = selectedTimestamp
                    )
                }
            }
            2 -> { // Transfer
                val fromId = selectedAssetAccountId
                val toId = selectedToAssetAccountId
                if (fromId == null || toId == null || fromId == toId) {
                    coroutineScope.launch { snackbarHostState.showSnackbar("Please select distinct source and target accounts") }
                    return
                }
                if (prefillJournalId != null) {
                    viewModel.updateTransfer(
                        journalId = prefillJournalId,
                        amount = finalAmount,
                        fromAccountId = fromId,
                        toAccountId = toId,
                        description = descriptionText.ifBlank { "Transfer" },
                        notes = notesText,
                        timestamp = selectedTimestamp
                    )
                } else {
                    viewModel.saveTransfer(
                        amount = finalAmount,
                        fromAccountId = fromId,
                        toAccountId = toId,
                        description = descriptionText.ifBlank { "Transfer" },
                        notes = notesText,
                        timestamp = selectedTimestamp
                    )
                }
            }
        }
    }

    val themeTabColor = when (selectedTabTypeIndex) {
        0 -> finColors.income
        1 -> finColors.rose
        else -> finColors.walletBlue
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = if (prefillJournalId != null) "Edit ${tabs[selectedTabTypeIndex]}" else "New ${tabs[selectedTabTypeIndex]}",
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = MaterialTheme.colorScheme.onSurface)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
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
                        onClick = { submitTransaction() },
                        colors = ButtonDefaults.buttonColors(containerColor = themeTabColor),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                    ) {
                        Text(
                            text = if (prefillJournalId != null) "Update ${tabs[selectedTabTypeIndex]}" else "Save ${tabs[selectedTabTypeIndex]}",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = MaterialTheme.colorScheme.background,
        modifier = modifier.fillMaxSize()
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .padding(innerPadding)
                .fillMaxSize()
                .padding(horizontal = 20.dp)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // 1. Transaction Type Tab Row (Income | Expense | Transfer)
                SecondaryTabRow(
                    selectedTabIndex = selectedTabTypeIndex,
                    containerColor = Color.Transparent,
                    contentColor = themeTabColor,
                    divider = {},
                    modifier = Modifier.fillMaxWidth()
                ) {
                    tabs.forEachIndexed { index, title ->
                        Tab(
                            selected = selectedTabTypeIndex == index,
                            onClick = { selectedTabTypeIndex = index },
                            text = {
                                Text(
                                    text = title,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = if (selectedTabTypeIndex == index) FontWeight.Bold else FontWeight.Normal,
                                    color = if (selectedTabTypeIndex == index) themeTabColor else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        )
                    }
                }

            Spacer(modifier = Modifier.height(20.dp))

            // SECTION 1: TRANSACTION DETAILS
            Text(
                text = "SECTION 1: TRANSACTION DETAILS",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = themeTabColor,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(12.dp))

            // 2. Transaction Date Field
            PickerRow(
                    label = "Transaction Date",
                    value = DateUtils.formatDate(selectedTimestamp, "EEE, dd MMM yyyy"),
                    icon = {
                        Icon(
                            imageVector = Icons.Outlined.CalendarMonth,
                            contentDescription = null,
                            tint = themeTabColor,
                            modifier = Modifier.size(20.dp)
                        )
                    },
                    onClick = { showDatePickerDialog = true }
                )

                Spacer(modifier = Modifier.height(12.dp))

                // 3. Amount Input (Direct Inline Input with System Keyboard + Trailing Calculator Icon)
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "Amount (₹)",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    OutlinedTextField(
                        value = amountText,
                        onValueChange = { input ->
                            if (input.isEmpty() || input.matches(Regex("""^\d*\.?\d{0,2}$"""))) {
                                amountText = input
                            }
                        },
                        prefix = {
                            Text(
                                "₹ ",
                                fontWeight = FontWeight.Bold,
                                color = themeTabColor,
                                fontSize = 18.sp
                            )
                        },
                        trailingIcon = {
                            IconButton(onClick = { onNavigateToCalculator(amountText) }) {
                                Icon(
                                    imageVector = Icons.Filled.Calculate,
                                    contentDescription = "Open Calculator",
                                    tint = themeTabColor
                                )
                            }
                        },
                        placeholder = {
                            Text(
                                "0.00",
                                fontSize = 18.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                            )
                        },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 18.sp
                        ),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = themeTabColor,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                            focusedContainerColor = MaterialTheme.colorScheme.surface,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surface
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

            Spacer(modifier = Modifier.height(16.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            Spacer(modifier = Modifier.height(16.dp))

            // SECTION 2: ACCOUNT & CATEGORY
            Text(
                text = "SECTION 2: ACCOUNT & CATEGORY",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = themeTabColor,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(12.dp))

            val filteredExpenseCategories = remember(expenseCategories) {
                expenseCategories.filter { it.type == AccountType.EXPENSE }
            }
            val filteredIncomeCategories = remember(incomeCategories) {
                incomeCategories.filter { it.type == AccountType.INCOME }
            }
            val expenseCategoryDisplayItems = remember(filteredExpenseCategories) {
                buildCategoryDisplayItems(filteredExpenseCategories)
            }
            val incomeCategoryDisplayItems = remember(filteredIncomeCategories) {
                buildCategoryDisplayItems(filteredIncomeCategories)
            }

                // 4. Smart Narrowed Account & Category Selectors
                when (selectedTabTypeIndex) {
                    0 -> { // Income Mode
                        BottomSheetSelector(
                            label = "Deposit To Account",
                            items = assetAccounts,
                            selectedItem = assetAccounts.find { it.id == selectedAssetAccountId },
                            onSelect = { selectedAssetAccountId = it.id },
                            itemLabel = { it.name },
                            itemSecondaryLabel = { it.subType.name.replace("_", " ") },
                            searchPlaceholder = "Search deposit account...",
                            onAddNewClick = {
                                inlineAccountTargetField = "ASSET"
                                showInlineAccountSheet = true
                            },
                            addNewLabel = "+ Add New Account"
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        BottomSheetSelector(
                            label = "Income Stream Category",
                            items = incomeCategoryDisplayItems,
                            selectedItem = incomeCategoryDisplayItems.find { it.account.id == selectedIncomeCategoryId },
                            onSelect = { selectedIncomeCategoryId = it.account.id },
                            itemLabel = { it.displayName },
                            isItemSelectable = { !it.isHeader },
                            isSectionHeader = { it.isHeader },
                            searchPlaceholder = "Search income category...",
                            onAddNewClick = {
                                inlineCategoryType = AccountType.INCOME
                                showInlineCategorySheet = true
                            },
                            addNewLabel = "+ Add New Category"
                        )

                        // Collapsible Additional Details (Unified Card Structure)
                        Spacer(modifier = Modifier.height(12.dp))
                        Card(
                            onClick = { showAdditionalDetails = !showAdditionalDetails },
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surface
                            ),
                            border = BorderStroke(
                                1.dp,
                                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp)
                            ) {
                                Text(
                                    text = if (!showAdditionalDetails) {
                                        if (taxAmount > 0.0 || frictionalCost > 0.0) {
                                            "Paycheck Deductions (TDS/PF: ${
                                                formatter.format(
                                                    taxAmount + frictionalCost
                                                )
                                            })"
                                        } else {
                                            "Paycheck Deductions (TDS, PF)"
                                        }
                                    } else {
                                        "Paycheck Deductions (TDS, PF)"
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Icon(
                                    imageVector = if (showAdditionalDetails) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        AnimatedVisibility(visible = showAdditionalDetails) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Spacer(modifier = Modifier.height(8.dp))
                                TaxChargesSection(
                                    baseAmount = amountText.toDoubleOrNull() ?: 0.0,
                                    onChargesChanged = { calcTax, calcFrict, _ ->
                                        taxAmount = calcTax
                                        frictionalCost = calcFrict
                                    },
                                    initiallyExpanded = true,
                                    isIncomeMode = (selectedTabTypeIndex == 0)
                                )
                            }
                        }
                    }

                    1 -> { // Expense Mode
                        BottomSheetSelector(
                            label = "Pay From Account",
                            items = assetAccounts,
                            selectedItem = assetAccounts.find { it.id == selectedAssetAccountId },
                            onSelect = { selectedAssetAccountId = it.id },
                            itemLabel = { it.name },
                            itemSecondaryLabel = { it.subType.name.replace("_", " ") },
                            searchPlaceholder = "Search payment account...",
                            onAddNewClick = {
                                inlineAccountTargetField = "ASSET"
                                showInlineAccountSheet = true
                            },
                            addNewLabel = "+ Add New Account"
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        BottomSheetSelector(
                            label = "Expense Category",
                            items = expenseCategoryDisplayItems,
                            selectedItem = expenseCategoryDisplayItems.find { it.account.id == selectedExpenseCategoryId },
                            onSelect = {
                                selectedExpenseCategoryId = it.account.id
                                val defaultEnv =
                                    viewModel.getDefaultEnvelopeForExpenseCategory(it.account.id)
                                if (defaultEnv != null) {
                                    selectedEnvelopeId = defaultEnv
                                }
                            },
                            itemLabel = { it.displayName },
                            isItemSelectable = { !it.isHeader },
                            isSectionHeader = { it.isHeader },
                            searchPlaceholder = "Search category...",
                            onAddNewClick = {
                                inlineCategoryType = AccountType.EXPENSE
                                showInlineCategorySheet = true
                            },
                            addNewLabel = "+ Add New Category"
                        )

                        // Collapsible Additional Details (Unified Card Structure)
                        Spacer(modifier = Modifier.height(12.dp))
                        Card(
                            onClick = { showAdditionalDetails = !showAdditionalDetails },
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surface
                            ),
                            border = BorderStroke(
                                1.dp,
                                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp)
                            ) {
                                Text(
                                    text = if (!showAdditionalDetails) {
                                        if (taxAmount > 0.0 || frictionalCost > 0.0) {
                                            "Advanced Options (Tax/Sunk Cost: ${
                                                formatter.format(
                                                    taxAmount + frictionalCost
                                                )
                                            })"
                                        } else {
                                            "Advanced Options (Budget Envelope, Tax)"
                                        }
                                    } else {
                                        "Advanced Options (Budget Envelope, Tax)"
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Icon(
                                    imageVector = if (showAdditionalDetails) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        AnimatedVisibility(visible = showAdditionalDetails) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Spacer(modifier = Modifier.height(8.dp))
                                if (envelopes.isNotEmpty()) {
                                    BottomSheetSelector(
                                        label = "Budget Envelope (Optional)",
                                        items = envelopes,
                                        selectedItem = envelopes.find { it.id == selectedEnvelopeId },
                                        onSelect = { selectedEnvelopeId = it.id },
                                        itemLabel = { it.name },
                                        searchPlaceholder = "Search budget envelope..."
                                    )
                                    Spacer(modifier = Modifier.height(10.dp))
                                }

                                if (activeAssets.isNotEmpty()) {
                                    BottomSheetSelector(
                                        label = "Linked Capital Asset (Optional)",
                                        items = activeAssets,
                                        selectedItem = activeAssets.find { it.id == selectedLinkedAssetId },
                                        onSelect = { selectedLinkedAssetId = it.id },
                                        itemLabel = { it.assetName },
                                        itemSecondaryLabel = { it.category.name.replace("_", " ") },
                                        searchPlaceholder = "Link asset maintenance / insurance..."
                                    )
                                    Spacer(modifier = Modifier.height(10.dp))
                                }

                                TaxChargesSection(
                                    baseAmount = amountText.toDoubleOrNull() ?: 0.0,
                                    onChargesChanged = { calcTax, calcFrict, _ ->
                                        taxAmount = calcTax
                                        frictionalCost = calcFrict
                                    },
                                    initiallyExpanded = true,
                                    isIncomeMode = (selectedTabTypeIndex == 0)
                                )
                            }
                        }
                    }

                    2 -> { // Transfer Mode
                        BottomSheetSelector(
                            label = "Transfer From Account",
                            items = assetAccounts,
                            selectedItem = assetAccounts.find { it.id == selectedAssetAccountId },
                            onSelect = { selectedAssetAccountId = it.id },
                            itemLabel = { it.name },
                            itemSecondaryLabel = { it.subType.name.replace("_", " ") },
                            searchPlaceholder = "Search source account...",
                            onAddNewClick = {
                                inlineAccountTargetField = "ASSET"
                                showInlineAccountSheet = true
                            },
                            addNewLabel = "+ Add New Account"
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        BottomSheetSelector(
                            label = "Transfer To Account",
                            items = assetAccounts,
                            selectedItem = assetAccounts.find { it.id == selectedToAssetAccountId },
                            onSelect = { selectedToAssetAccountId = it.id },
                            itemLabel = { it.name },
                            itemSecondaryLabel = { it.subType.name.replace("_", " ") },
                            searchPlaceholder = "Search target account...",
                            onAddNewClick = {
                                inlineAccountTargetField = "TRANSFER_TO"
                                showInlineAccountSheet = true
                            },
                            addNewLabel = "+ Add New Account"
                        )
                    }
                }

            Spacer(modifier = Modifier.height(20.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            Spacer(modifier = Modifier.height(20.dp))

            // SECTION 3: ADDITIONAL INFORMATION
            Text(
                text = "SECTION 3: ADDITIONAL INFORMATION",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = themeTabColor,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(12.dp))

            // 5. Payee / Description Input
            MoneyManagerTextField(
                value = descriptionText,
                onValueChange = { descriptionText = it },
                label = "Payee / Description",
                placeholder = "e.g. Cafe Coffee / Salary / Rent",
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(12.dp))

            // 6. Notes / Memo Input
            MoneyManagerTextField(
                value = notesText,
                onValueChange = { notesText = it },
                label = "Memo / Notes (Optional)",
                placeholder = "e.g. Invoice #1024, paid via UPI",
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

                Spacer(modifier = Modifier.height(24.dp))
        }
    }

    // Modal: Date Picker Dialog
    if (showDatePickerDialog) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = selectedTimestamp
        )
        DatePickerDialog(
            onDismissRequest = { showDatePickerDialog = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { selectedTimestamp = it }
                        showDatePickerDialog = false
                    }
                ) {
                    Text("OK", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePickerDialog = false }) {
                    Text("Cancel")
                }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }

    if (showInlineAccountSheet) {
        InlineAccountCreationSheet(
            onDismiss = { showInlineAccountSheet = false },
            onAccountCreated = { name, type, subType, initialBalance ->
                coroutineScope.launch {
                    val createdId =
                        viewModel.createInlineAccount(name, type, subType, initialBalance)
                    if (createdId != null) {
                        if (inlineAccountTargetField == "TRANSFER_TO") {
                            selectedToAssetAccountId = createdId
                        } else {
                            selectedAssetAccountId = createdId
                        }
                    }
                    showInlineAccountSheet = false
                }
            }
        )
    }

    if (showInlineCategorySheet) {
        InlineCategoryCreationSheet(
            categoryType = inlineCategoryType,
            availableParentCategories = if (inlineCategoryType == AccountType.INCOME) incomeCategories else expenseCategories,
            onDismiss = { showInlineCategorySheet = false },
            onCategoryCreated = { name, type, parentId ->
                coroutineScope.launch {
                    val createdId = viewModel.createInlineCategory(name, type, parentId)
                    if (createdId != null) {
                        if (type == AccountType.INCOME) {
                            selectedIncomeCategoryId = createdId
                        } else {
                            selectedExpenseCategoryId = createdId
                        }
                    }
                    showInlineCategorySheet = false
                }
            }
        )
    }

    postAllocationSummary?.let { summary ->
        val allocResult = summary.allocationResult
        if (allocResult != null && allocResult.allocations.isNotEmpty()) {
            PostIncomeAllocationPrompt(
                categoryName = summary.categoryName,
                totalIncome = summary.totalAmount,
                allocationResult = allocResult,
                onDismiss = {
                    postAllocationSummary = null
                    onNavigateBack()
                },
                onAdjustAllocations = {
                    postAllocationSummary = null
                    onNavigateBack()
                }
            )
        }
    }
}

@Composable
private fun PickerRow(
    label: String,
    value: String,
    placeholder: String = "",
    enabled: Boolean = true,
    icon: @Composable (() -> Unit)? = null,
    onClick: () -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = if (enabled) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurfaceVariant.copy(
                alpha = 0.5f
            )
        )
        Spacer(modifier = Modifier.height(4.dp))
        Surface(
            onClick = onClick,
            enabled = enabled,
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f, fill = false)
                ) {
                    if (icon != null) {
                        icon()
                        Spacer(modifier = Modifier.width(10.dp))
                    }
                    Text(
                        text = value.ifBlank { placeholder },
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = if (value.isNotBlank()) FontWeight.Bold else FontWeight.Normal,
                        color = if (value.isBlank()) MaterialTheme.colorScheme.onSurfaceVariant.copy(
                            alpha = 0.6f
                        ) else MaterialTheme.colorScheme.onSurface
                    )
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun <T> BottomSheetSelector(
    label: String,
    items: List<T>,
    selectedItem: T?,
    onSelect: (T) -> Unit,
    itemLabel: (T) -> String,
    itemSecondaryLabel: ((T) -> String)? = null,
    searchPlaceholder: String,
    icon: @Composable (() -> Unit)? = null,
    isItemSelectable: (T) -> Boolean = { true },
    isSectionHeader: (T) -> Boolean = { false },
    onAddNewClick: (() -> Unit)? = null,
    addNewLabel: String = "+ Add New"
) {
    var showSheet by remember { mutableStateOf(false) }

    PickerRow(
        label = label,
        value = selectedItem?.let { itemLabel(it) } ?: "",
        placeholder = "Select $label",
        icon = icon,
        onClick = { showSheet = true }
    )

    if (showSheet) {
        SelectionSheet(
            title = label,
            items = items,
            onItemSelected = { item ->
                onSelect(item)
                showSheet = false
            },
            onDismiss = { showSheet = false },
            itemLabel = itemLabel,
            itemSecondaryLabel = itemSecondaryLabel,
            searchPlaceholder = searchPlaceholder,
            isItemSelectable = isItemSelectable,
            isSectionHeader = isSectionHeader,
            onAddNewClick = onAddNewClick?.let { onClick ->
                {
                    showSheet = false
                    onClick()
                }
            },
            addNewLabel = addNewLabel
        )
    }
}

private data class CategoryDisplayItem(
    val account: AccountEntity,
    val displayName: String,
    val isHeader: Boolean
)

private fun buildCategoryDisplayItems(categories: List<AccountEntity>): List<CategoryDisplayItem> {
    val parents = categories.filter { it.parentId == null }
    val result = mutableListOf<CategoryDisplayItem>()
    val processedChildIds = mutableSetOf<Long>()

    for (parent in parents) {
        val children = categories.filter { it.parentId == parent.id }
        if (children.isEmpty()) {
            result.add(
                CategoryDisplayItem(
                    account = parent,
                    displayName = parent.name,
                    isHeader = false
                )
            )
        } else {
            result.add(
                CategoryDisplayItem(
                    account = parent,
                    displayName = parent.name,
                    isHeader = true
                )
            )
            for (child in children) {
                processedChildIds.add(child.id)
                result.add(
                    CategoryDisplayItem(
                        account = child,
                        displayName = "    ${child.name}",
                        isHeader = false
                    )
                )
            }
        }
    }

    val orphans = categories.filter { it.parentId != null && it.id !in processedChildIds }
    for (orphan in orphans) {
        result.add(
            CategoryDisplayItem(
                account = orphan,
                displayName = orphan.name,
                isHeader = false
            )
        )
    }

    return result
}
