package com.fidluc.moneymanager.feature.ledger

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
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
import com.fidluc.moneymanager.core.ui.components.SelectionSheet
import com.fidluc.moneymanager.core.ui.components.TaxChargesSection
import com.fidluc.moneymanager.core.ui.icons.CalendarMonth
import com.fidluc.moneymanager.core.ui.icons.Calculate
import com.fidluc.moneymanager.core.utils.DateUtils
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
    viewModel: AddTransactionViewModel,
    onNavigateBack: () -> Unit,
    onNavigateToCalculator: (initialAmount: String) -> Unit = {},
    calculatorResult: Double? = null,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val finColors = MaterialTheme.financialColors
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

    // Account & Category selections (Auto pre-selected to first item)
    var selectedAssetAccountId by remember(uiState.assetAccounts) {
        mutableStateOf(uiState.assetAccounts.firstOrNull()?.id)
    }
    var selectedToAssetAccountId by remember(uiState.assetAccounts) {
        mutableStateOf(uiState.assetAccounts.getOrNull(1)?.id ?: uiState.assetAccounts.firstOrNull()?.id)
    }
    var selectedExpenseCategoryId by remember(uiState.expenseCategories) {
        mutableStateOf(uiState.expenseCategories.firstOrNull()?.id)
    }
    var selectedIncomeCategoryId by remember(uiState.incomeCategories) {
        mutableStateOf(uiState.incomeCategories.firstOrNull()?.id)
    }
    var selectedEnvelopeId by remember(uiState.envelopes) {
        mutableStateOf<Long?>(uiState.envelopes.firstOrNull()?.id)
    }
    var selectedLinkedAssetId by remember(uiState.activeAssets) {
        mutableStateOf<Long?>(prefilledAssetId)
    }

    // Listen to save success
    LaunchedEffect(Unit) {
        viewModel.saveSuccessEvent.collect {
            onNavigateBack()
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
                viewModel.saveIncome(
                    amount = finalAmount,
                    toAccountId = toId,
                    categoryAccountId = catId,
                    description = descriptionText.ifBlank { "Income" },
                    notes = notesText,
                    timestamp = selectedTimestamp
                )
            }
            1 -> { // Expense
                val fromId = selectedAssetAccountId
                val catId = selectedExpenseCategoryId
                if (fromId == null || catId == null) {
                    coroutineScope.launch { snackbarHostState.showSnackbar("Please select payment account and category") }
                    return
                }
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
            2 -> { // Transfer
                val fromId = selectedAssetAccountId
                val toId = selectedToAssetAccountId
                if (fromId == null || toId == null || fromId == toId) {
                    coroutineScope.launch { snackbarHostState.showSnackbar("Please select distinct source and target accounts") }
                    return
                }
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
                        text = "New ${tabs[selectedTabTypeIndex]}",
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
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = MaterialTheme.colorScheme.background,
        modifier = modifier.fillMaxSize()
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .padding(innerPadding)
                .fillMaxSize()
        ) {
            // Upper Scrollable Form Section
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .imePadding()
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

                Spacer(modifier = Modifier.height(16.dp))

                // 2. Transaction Date Card
                UnifiedInputCard(
                    label = "Transaction Date",
                    value = DateUtils.formatDate(selectedTimestamp, "EEE, dd MMM yyyy"),
                    icon = {
                        Icon(
                            imageVector = Icons.Outlined.CalendarMonth,
                            contentDescription = "Select Date",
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
                        prefix = { Text("₹ ", fontWeight = FontWeight.Bold, color = themeTabColor, fontSize = 20.sp) },
                        trailingIcon = {
                            IconButton(onClick = { onNavigateToCalculator(amountText) }) {
                                Icon(
                                    imageVector = Icons.Filled.Calculate,
                                    contentDescription = "Open Calculator",
                                    tint = themeTabColor
                                )
                            }
                        },
                        placeholder = { Text("0.00", fontSize = 20.sp) },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.headlineSmall.copy(
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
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

                Spacer(modifier = Modifier.height(14.dp))

                // 4. Smart Narrowed Account & Category Selectors
                when (selectedTabTypeIndex) {
                    0 -> { // Income Mode
                        BottomSheetSelector(
                            label = "Deposit To Account",
                            items = uiState.assetAccounts,
                            selectedItem = uiState.assetAccounts.find { it.id == selectedAssetAccountId },
                            onSelect = { selectedAssetAccountId = it.id },
                            itemLabel = { it.name },
                            itemSecondaryLabel = { it.subType.name.replace("_", " ") },
                            searchPlaceholder = "Search deposit account..."
                        )

                        Spacer(modifier = Modifier.height(10.dp))

                        BottomSheetSelector(
                            label = "Income Stream Category",
                            items = uiState.incomeCategories,
                            selectedItem = uiState.incomeCategories.find { it.id == selectedIncomeCategoryId },
                            onSelect = { selectedIncomeCategoryId = it.id },
                            itemLabel = { it.name },
                            searchPlaceholder = "Search income category..."
                        )
                    }

                    1 -> { // Expense Mode
                        BottomSheetSelector(
                            label = "Pay From Account",
                            items = uiState.assetAccounts,
                            selectedItem = uiState.assetAccounts.find { it.id == selectedAssetAccountId },
                            onSelect = { selectedAssetAccountId = it.id },
                            itemLabel = { it.name },
                            itemSecondaryLabel = { it.subType.name.replace("_", " ") },
                            searchPlaceholder = "Search payment account..."
                        )

                        Spacer(modifier = Modifier.height(10.dp))

                        BottomSheetSelector(
                            label = "Expense Category",
                            items = uiState.expenseCategories,
                            selectedItem = uiState.expenseCategories.find { it.id == selectedExpenseCategoryId },
                            onSelect = { selectedExpenseCategoryId = it.id },
                            itemLabel = { it.name },
                            searchPlaceholder = "Search category..."
                        )

                        // Collapsible Additional Details (Envelope, Tax, Linked Asset)
                        Spacer(modifier = Modifier.height(12.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showAdditionalDetails = !showAdditionalDetails }
                                .padding(vertical = 6.dp)
                        ) {
                            Text(
                                text = if (showAdditionalDetails) "- Hide Advanced Details" else "+ Add Envelope, Tax / Asset Link",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = themeTabColor
                            )
                            Icon(
                                imageVector = if (showAdditionalDetails) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                                contentDescription = null,
                                tint = themeTabColor,
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        AnimatedVisibility(visible = showAdditionalDetails) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Spacer(modifier = Modifier.height(8.dp))

                                if (uiState.envelopes.isNotEmpty()) {
                                    BottomSheetSelector(
                                        label = "Budget Envelope (Optional)",
                                        items = uiState.envelopes,
                                        selectedItem = uiState.envelopes.find { it.id == selectedEnvelopeId },
                                        onSelect = { selectedEnvelopeId = it.id },
                                        itemLabel = { it.name },
                                        searchPlaceholder = "Search budget envelope..."
                                    )
                                    Spacer(modifier = Modifier.height(10.dp))
                                }

                                if (uiState.activeAssets.isNotEmpty()) {
                                    BottomSheetSelector(
                                        label = "Link to Physical Asset (Optional)",
                                        items = uiState.activeAssets,
                                        selectedItem = uiState.activeAssets.find { it.id == selectedLinkedAssetId },
                                        onSelect = { selectedLinkedAssetId = it.id },
                                        itemLabel = { it.assetName },
                                        itemSecondaryLabel = { it.category.name },
                                        searchPlaceholder = "Search physical asset..."
                                    )
                                    Spacer(modifier = Modifier.height(10.dp))
                                }

                                TaxChargesSection(
                                    baseAmount = amountText.toDoubleOrNull() ?: 0.0,
                                    onChargesChanged = { calcTax, calcFrict, _ ->
                                        taxAmount = calcTax
                                        frictionalCost = calcFrict
                                    }
                                )
                            }
                        }
                    }

                    2 -> { // Transfer Mode
                        BottomSheetSelector(
                            label = "Transfer From Account",
                            items = uiState.assetAccounts,
                            selectedItem = uiState.assetAccounts.find { it.id == selectedAssetAccountId },
                            onSelect = { selectedAssetAccountId = it.id },
                            itemLabel = { it.name },
                            itemSecondaryLabel = { it.subType.name.replace("_", " ") },
                            searchPlaceholder = "Search source account..."
                        )

                        Spacer(modifier = Modifier.height(10.dp))

                        BottomSheetSelector(
                            label = "Transfer To Account",
                            items = uiState.assetAccounts,
                            selectedItem = uiState.assetAccounts.find { it.id == selectedToAssetAccountId },
                            onSelect = { selectedToAssetAccountId = it.id },
                            itemLabel = { it.name },
                            itemSecondaryLabel = { it.subType.name.replace("_", " ") },
                            searchPlaceholder = "Search target account..."
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // 5. Payee / Description Input (Direct Inline Input)
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "Payee / Description",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    OutlinedTextField(
                        value = descriptionText,
                        onValueChange = { descriptionText = it },
                        placeholder = { Text("e.g. Cafe Coffee / Salary / Rent", fontSize = 14.sp) },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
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

                Spacer(modifier = Modifier.height(10.dp))

                // 6. Notes / Memo Input (Direct Inline Input)
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "Memo / Notes (Optional)",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    OutlinedTextField(
                        value = notesText,
                        onValueChange = { notesText = it },
                        placeholder = { Text("e.g. Invoice #1024, paid via UPI", fontSize = 14.sp) },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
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

                Spacer(modifier = Modifier.height(24.dp))
            }

            // Fixed Bottom Action Bar
            Surface(
                tonalElevation = 8.dp,
                shadowElevation = 8.dp,
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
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
                            text = "Save ${tabs[selectedTabTypeIndex]}",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                }
            }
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
}

@Composable
private fun UnifiedInputCard(
    label: String,
    value: String,
    placeholder: String = "",
    valueColor: Color = MaterialTheme.colorScheme.onSurface,
    icon: @Composable (() -> Unit)? = null,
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
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(
                1.dp,
                MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
            ),
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onClick() }
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = value.ifBlank { placeholder },
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (value.isBlank()) MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f) else valueColor
                )
                icon?.invoke()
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
    searchPlaceholder: String
) {
    var showSheet by remember { mutableStateOf(false) }

    UnifiedInputCard(
        label = label,
        value = selectedItem?.let { itemLabel(it) } ?: "",
        placeholder = "Select $label",
        icon = {
            Icon(
                imageVector = Icons.Default.ArrowDropDown,
                contentDescription = "Dropdown",
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        },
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
            searchPlaceholder = searchPlaceholder
        )
    }
}
