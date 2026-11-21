package com.fidluc.moneymanager.feature.ledger

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fidluc.moneymanager.core.ui.components.AppScreenContainer
import com.fidluc.moneymanager.core.ui.components.EditorTopBar
import com.fidluc.moneymanager.core.ui.components.MoneyManagerDatePickerDialog
import com.fidluc.moneymanager.core.ui.components.MoneyManagerTextField
import com.fidluc.moneymanager.core.ui.icons.Bookmark
import com.fidluc.moneymanager.core.ui.icons.ReceiptLong
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.core.utils.FinancialMathUtils
import com.fidluc.moneymanager.data.database.entity.TransactionBookmarkEntity
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.feature.accounts.components.InlineAccountCreationSheet
import com.fidluc.moneymanager.feature.accounts.components.InlineCategoryCreationSheet
import com.fidluc.moneymanager.feature.ledger.components.PostIncomeAllocationPrompt
import com.fidluc.moneymanager.feature.ledger.components.TransactionAdditionalDetailsCard
import com.fidluc.moneymanager.feature.ledger.components.TransactionBottomSheetSelector
import com.fidluc.moneymanager.feature.ledger.components.TransactionFormHeader
import com.fidluc.moneymanager.feature.templates.components.TemplateDrawerBottomSheet
import com.fidluc.moneymanager.ui.theme.financialColors
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Screen for recording Income, Expense, or Account Transfer transactions.
 * Decomposed into modular form components to prevent Compose compiler recomposition cascades.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddTransactionScreen(
    modifier: Modifier = Modifier,
    initialType: String = "EXPENSE",
    prefilledAssetId: Long? = null,
    prefilledTimestamp: Long? = null,
    prefillJournalId: Long? = null,
    viewModel: AddTransactionViewModel,
    onNavigateBack: () -> Unit,
    onNavigateToCalculator: (initialAmount: String) -> Unit = {},
    onNavigateToDebtLoan: (() -> Unit)? = null,
    onNavigateToSavedTemplates: () -> Unit = {},
    calculatorResult: Double? = null,
    onClearCalculatorResult: () -> Unit = {}
) {
    val paymentAccounts by viewModel.paymentAccountsState.collectAsStateWithLifecycle()
    val depositAccounts by viewModel.depositAccountsState.collectAsStateWithLifecycle()
    val transferAccounts by viewModel.transferAccountsState.collectAsStateWithLifecycle()
    val expenseCategories by viewModel.expenseCategoriesState.collectAsStateWithLifecycle()
    val incomeCategories by viewModel.incomeCategoriesState.collectAsStateWithLifecycle()
    val expenseCategoryDisplayItems by viewModel.expenseCategoryDisplayItemsState.collectAsStateWithLifecycle()
    val incomeCategoryDisplayItems by viewModel.incomeCategoryDisplayItemsState.collectAsStateWithLifecycle()
    val envelopes by viewModel.envelopesState.collectAsStateWithLifecycle()
    val activeAssets by viewModel.activeAssetsState.collectAsStateWithLifecycle()
    val bookmarks by viewModel.bookmarksState.collectAsStateWithLifecycle()
    val activeTaxProfile by viewModel.activeTaxProfile.collectAsStateWithLifecycle()
    val finColors = MaterialTheme.financialColors
    val formatter = LocalFinancialPrivacyFormatter.current
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()

    // Tabs: Income (0), Expense (1), Transfer (2)
    val tabs = listOf("Income", "Expense", "Transfer")
    val initialPageIndex = when (initialType.uppercase()) {
        "EXPENSE" -> 1
        "TRANSFER" -> 2
        else -> 0
    }
    var selectedTabTypeIndex by rememberSaveable { mutableIntStateOf(initialPageIndex) }

    // Date Picker State
    var selectedTimestamp by rememberSaveable {
        mutableLongStateOf(
            prefilledTimestamp ?: System.currentTimeMillis()
        )
    }
    var showDatePickerDialog by remember { mutableStateOf(false) }

    // Amount State - preserved across navigation/recomposition
    var amountText by rememberSaveable { mutableStateOf("") }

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

    // Submission guard to prevent rapid multi-tap duplicate entries
    var isSubmitting by remember { mutableStateOf(false) }

    // Text & Metadata State - preserved across navigation/recomposition
    var descriptionText by rememberSaveable { mutableStateOf("") }
    var notesText by rememberSaveable { mutableStateOf("") }

    // Tax & Frictional Charges State
    var taxAmount by rememberSaveable { mutableDoubleStateOf(0.0) }
    var frictionalCost by rememberSaveable { mutableDoubleStateOf(0.0) }
    var selectedTaxAccountId by rememberSaveable { mutableStateOf<Long?>(null) }

    // Toggle for Advanced Details
    var showAdditionalDetails by rememberSaveable { mutableStateOf(false) }

    // Account & Category selections (null by default - blank default requirement)
    var selectedAssetAccountId by rememberSaveable { mutableStateOf<Long?>(null) }
    var selectedToAssetAccountId by rememberSaveable { mutableStateOf<Long?>(null) }
    var selectedExpenseCategoryId by rememberSaveable { mutableStateOf<Long?>(null) }
    var selectedIncomeCategoryId by rememberSaveable { mutableStateOf<Long?>(null) }
    var selectedEnvelopeId by rememberSaveable { mutableStateOf<Long?>(null) }
    var selectedLinkedAssetId by rememberSaveable { mutableStateOf<Long?>(prefilledAssetId) }

    // Inline Creation Sheet State
    var showInlineAccountSheet by remember { mutableStateOf(false) }
    var inlineAccountTargetField by remember { mutableStateOf("ASSET") }
    var showInlineCategorySheet by remember { mutableStateOf(false) }
    var inlineCategoryType by remember { mutableStateOf(AccountType.EXPENSE) }

    // Prefill form for editing
    var isPrefilled by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(prefillJournalId) {
        if (prefillJournalId != null && prefillJournalId > 0 && !isPrefilled) {
            val prefill = viewModel.loadTransactionForEdit(prefillJournalId).first()
            if (prefill != null) {
                selectedTabTypeIndex = prefill.tabIndex
                descriptionText = prefill.description
                notesText = prefill.notes
                selectedTimestamp = prefill.timestamp
                taxAmount = prefill.taxAmount
                frictionalCost = prefill.frictionalCost
                selectedEnvelopeId = prefill.envelopeId
                selectedLinkedAssetId = prefill.linkedAssetId

                if (prefill.baseAmount > 0.0) {
                    amountText = if (prefill.baseAmount % 1.0 == 0.0) {
                        prefill.baseAmount.toLong().toString()
                    } else {
                        String.format(java.util.Locale.US, "%.2f", prefill.baseAmount)
                    }
                }

                when (prefill.tabIndex) {
                    0 -> { // Income
                        selectedAssetAccountId = prefill.primaryAccountId
                        selectedIncomeCategoryId = prefill.secondaryAccountId
                    }

                    1 -> { // Expense
                        selectedAssetAccountId = prefill.primaryAccountId
                        selectedExpenseCategoryId = prefill.secondaryAccountId
                    }

                    2 -> { // Transfer
                        selectedAssetAccountId = prefill.primaryAccountId
                        selectedToAssetAccountId = prefill.secondaryAccountId
                    }
                }

                if (prefill.taxAmount > 0.0 || prefill.frictionalCost > 0.0 || prefill.linkedAssetId != null || prefill.envelopeId != null) {
                    showAdditionalDetails = true
                }
                isPrefilled = true
            }
        }
    }

    // Prefill form when navigating from "+ Repair" on an asset
    var isAssetPrefilled by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(prefilledAssetId, activeAssets, expenseCategories, paymentAccounts) {
        if (prefilledAssetId != null && prefilledAssetId > 0 && !isAssetPrefilled && activeAssets.isNotEmpty()) {
            val asset = activeAssets.find { it.id == prefilledAssetId }
            if (asset != null) {
                if (descriptionText.isBlank()) {
                    descriptionText = "Repairs & Maintenance: ${asset.assetName}"
                }
                selectedLinkedAssetId = asset.id
                showAdditionalDetails = true
                selectedTabTypeIndex = 1

                if (selectedExpenseCategoryId == null && expenseCategories.isNotEmpty()) {
                    val matchingCategory = expenseCategories.find { cat ->
                        val n = cat.name.lowercase()
                        n.contains("repair") || n.contains("maintenance") || n.contains("service") || n.contains(
                            "upkeep"
                        )
                    } ?: expenseCategories.firstOrNull()
                    if (matchingCategory != null) {
                        selectedExpenseCategoryId = matchingCategory.id
                    }
                }

                if (selectedAssetAccountId == null && paymentAccounts.isNotEmpty()) {
                    selectedAssetAccountId = paymentAccounts.first().id
                }

                isAssetPrefilled = true
            }
        }
    }

    var postAllocationSummary by remember { mutableStateOf<IncomeAllocationPostSaveSummary?>(null) }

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

    LaunchedEffect(Unit) {
        viewModel.saveSuccessEvent.collect {
            if (prefillJournalId != null || selectedTabTypeIndex != 0) {
                onNavigateBack()
            }
        }
    }

    val viewModelError by viewModel.errorMessage.collectAsStateWithLifecycle()
    LaunchedEffect(viewModelError) {
        viewModelError?.let {
            isSubmitting = false
            snackbarHostState.showSnackbar(it)
        }
    }

    fun submitTransaction() {
        if (isSubmitting) return

        val finalAmount = amountText.toDoubleOrNull()
        if (finalAmount == null || finalAmount <= 0.0) {
            coroutineScope.launch {
                snackbarHostState.showSnackbar("Please enter a valid amount greater than 0")
            }
            return
        }

        val resolvedDescription = descriptionText.trim().ifBlank {
            when (selectedTabTypeIndex) {
                0 -> "Income"
                1 -> "Expense"
                else -> "Transfer"
            }
        }
        val resolvedNotes = notesText.trim()
        val envId = selectedEnvelopeId

        when (selectedTabTypeIndex) {
            0 -> {
                val toId = selectedAssetAccountId
                val catId = selectedIncomeCategoryId
                if (toId == null) {
                    coroutineScope.launch { snackbarHostState.showSnackbar("Please select a deposit account") }
                    return
                }
                if (catId == null) {
                    coroutineScope.launch { snackbarHostState.showSnackbar("Please select an income category") }
                    return
                }
                isSubmitting = true
                if (prefillJournalId != null) {
                    viewModel.updateIncome(
                        journalId = prefillJournalId,
                        amount = finalAmount,
                        toAccountId = toId,
                        categoryAccountId = catId,
                        description = resolvedDescription,
                        notes = resolvedNotes,
                        taxAmount = taxAmount,
                        frictionalCost = frictionalCost,
                        timestamp = selectedTimestamp
                    )
                } else {
                    viewModel.saveIncome(
                        amount = finalAmount,
                        toAccountId = toId,
                        categoryAccountId = catId,
                        description = resolvedDescription,
                        notes = resolvedNotes,
                        taxAmount = taxAmount,
                        frictionalCost = frictionalCost,
                        taxAccountId = selectedTaxAccountId,
                        timestamp = selectedTimestamp
                    )
                }
            }

            1 -> {
                val fromId = selectedAssetAccountId
                val catId = selectedExpenseCategoryId
                if (fromId == null) {
                    coroutineScope.launch { snackbarHostState.showSnackbar("Please select a payment account") }
                    return
                }
                if (catId == null) {
                    coroutineScope.launch { snackbarHostState.showSnackbar("Please select an expense category") }
                    return
                }
                isSubmitting = true
                if (prefillJournalId != null) {
                    viewModel.updateExpense(
                        journalId = prefillJournalId,
                        amount = finalAmount,
                        fromAccountId = fromId,
                        categoryAccountId = catId,
                        envelopeId = envId,
                        description = resolvedDescription,
                        notes = resolvedNotes,
                        linkedAssetId = selectedLinkedAssetId,
                        taxAmount = taxAmount,
                        frictionalCost = frictionalCost,
                        timestamp = selectedTimestamp
                    )
                } else {
                    viewModel.saveExpense(
                        amount = finalAmount,
                        fromAccountId = fromId,
                        categoryAccountId = catId,
                        envelopeId = envId,
                        description = resolvedDescription,
                        notes = resolvedNotes,
                        linkedAssetId = selectedLinkedAssetId,
                        taxAmount = taxAmount,
                        frictionalCost = frictionalCost,
                        taxAccountId = selectedTaxAccountId,
                        timestamp = selectedTimestamp
                    )
                }
            }

            2 -> {
                val fromId = selectedAssetAccountId
                val toId = selectedToAssetAccountId
                if (fromId == null) {
                    coroutineScope.launch { snackbarHostState.showSnackbar("Please select a source account") }
                    return
                }
                if (toId == null) {
                    coroutineScope.launch { snackbarHostState.showSnackbar("Please select a destination account") }
                    return
                }
                if (fromId == toId) {
                    coroutineScope.launch { snackbarHostState.showSnackbar("Source and destination accounts must be different") }
                    return
                }
                isSubmitting = true
                if (prefillJournalId != null) {
                    viewModel.updateTransfer(
                        journalId = prefillJournalId,
                        amount = finalAmount,
                        fromAccountId = fromId,
                        toAccountId = toId,
                        description = resolvedDescription,
                        notes = resolvedNotes,
                        timestamp = selectedTimestamp
                    )
                } else {
                    viewModel.saveTransfer(
                        amount = finalAmount,
                        fromAccountId = fromId,
                        toAccountId = toId,
                        description = resolvedDescription,
                        notes = resolvedNotes,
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

    AppScreenContainer(
        isStandalone = true,
        topBar = {
            EditorTopBar(
                title = if (prefillJournalId != null) "Edit ${tabs[selectedTabTypeIndex]}" else "New ${tabs[selectedTabTypeIndex]}",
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
                        onClick = { submitTransaction() },
                        enabled = !isSubmitting,
                        colors = ButtonDefaults.buttonColors(containerColor = themeTabColor),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                    ) {
                        Text(
                            text = if (isSubmitting) "Saving..." else if (prefillJournalId != null) "Update ${tabs[selectedTabTypeIndex]}" else "Save ${tabs[selectedTabTypeIndex]}",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                }
            }
        },
        snackbarHostState = snackbarHostState,
        containerColor = MaterialTheme.colorScheme.background,
        modifier = modifier
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .padding(innerPadding)
                .fillMaxSize()
                .padding(horizontal = 20.dp)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // 1. Form Header (Tabs + Date Picker + Amount Input)
            TransactionFormHeader(
                tabs = tabs,
                selectedTabIndex = selectedTabTypeIndex,
                onTabSelected = { newIndex ->
                    if (selectedTabTypeIndex != newIndex) {
                        selectedTabTypeIndex = newIndex
                        // Tab isolation: sanitize tab-specific fields when switching tabs
                        if (prefillJournalId == null) {
                            taxAmount = 0.0
                            frictionalCost = 0.0
                            selectedTaxAccountId = null
                            showAdditionalDetails = false
                            selectedEnvelopeId = null
                            if (newIndex == 1 && selectedExpenseCategoryId != null) {
                                selectedEnvelopeId = viewModel.getDefaultEnvelopeForExpenseCategory(
                                    selectedExpenseCategoryId!!
                                )
                            }
                            if (newIndex != 1 && prefilledAssetId == null) {
                                selectedLinkedAssetId = null
                            }
                        }
                    }
                },
                selectedTimestamp = selectedTimestamp,
                onDatePickerClick = { showDatePickerDialog = true },
                amountText = amountText,
                onAmountChange = { amountText = it },
                onCalculatorClick = { onNavigateToCalculator(amountText) },
                currencySymbol = formatter.currencySymbol,
                themeTabColor = themeTabColor
            )

            val currentTabType = when (selectedTabTypeIndex) {
                0 -> "INCOME"
                1 -> "EXPENSE"
                else -> "TRANSFER"
            }
            val matchingTemplates = remember(bookmarks, currentTabType) {
                bookmarks.filter { it.transactionType.equals(currentTabType, ignoreCase = true) }
            }
            var showTemplateDrawer by rememberSaveable { mutableStateOf(false) }

            val allActiveAccounts =
                remember(paymentAccounts, depositAccounts, expenseCategories, incomeCategories) {
                    (paymentAccounts + depositAccounts + expenseCategories + incomeCategories).distinctBy { it.id }
                }

            val applyTemplate: (TransactionBookmarkEntity) -> Unit = { template ->
                if (amountText.isBlank() || amountText == "0" || amountText.toDoubleOrNull() == null) {
                    if (template.amount > 0.0) {
                        amountText = if (template.amount % 1.0 == 0.0) {
                            template.amount.toLong().toString()
                        } else {
                            String.format(java.util.Locale.US, "%.2f", template.amount)
                        }
                    }
                }
                descriptionText = template.title
                notesText = template.notes
                selectedEnvelopeId = template.envelopeId
                selectedTaxAccountId =
                    if (template.hasTax || template.inheritTaxFromProfile) template.taxAccountId else null
                val effectiveRate = if (template.inheritTaxFromProfile) {
                    if (template.transactionType.equals("INCOME", ignoreCase = true)) {
                        activeTaxProfile?.defaultWithholdingRate ?: 10.0
                    } else {
                        activeTaxProfile?.defaultIndirectTaxRate ?: 18.0
                    }
                } else {
                    template.taxRate
                }
                val effectiveTaxMode = if (template.inheritTaxFromProfile) {
                    activeTaxProfile?.defaultIndirectTaxMode ?: template.taxMode
                } else {
                    template.taxMode
                }
                if ((template.hasTax || template.inheritTaxFromProfile) && effectiveRate > 0.0) {
                    val baseAmt =
                        amountText.toDoubleOrNull()?.takeIf { it > 0.0 } ?: template.amount
                    if (baseAmt > 0.0) {
                        val breakdown =
                            if (effectiveTaxMode.equals("INCLUSIVE", ignoreCase = true)) {
                                FinancialMathUtils.extractInclusiveGst(baseAmt, effectiveRate)
                            } else {
                                FinancialMathUtils.calculateGstAddition(baseAmt, effectiveRate)
                            }
                        taxAmount = breakdown.gstAmount
                        showAdditionalDetails = true
                    }
                }
                when (template.transactionType.uppercase()) {
                    "INCOME" -> {
                        selectedTabTypeIndex = 0
                        selectedIncomeCategoryId = template.fromAccountId
                        selectedAssetAccountId = template.toAccountId
                    }

                    "EXPENSE" -> {
                        selectedTabTypeIndex = 1
                        selectedAssetAccountId = template.fromAccountId
                        selectedExpenseCategoryId = template.toAccountId
                    }

                    "TRANSFER" -> {
                        selectedTabTypeIndex = 2
                        selectedAssetAccountId = template.fromAccountId
                        selectedToAssetAccountId = template.toAccountId
                    }
                }
                coroutineScope.launch {
                    snackbarHostState.showSnackbar("Loaded '${template.title}'")
                }
            }

            // Quick Blueprint Action Bar (Replaces horizontal scroll row)
            if (bookmarks.isNotEmpty()) {
                Spacer(modifier = Modifier.height(10.dp))
                if (matchingTemplates.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val quickPills = matchingTemplates.take(2)
                            quickPills.forEach { template ->
                                FilterChip(
                                    selected = false,
                                    onClick = { applyTemplate(template) },
                                    label = {
                                        Text(
                                            template.title,
                                            style = MaterialTheme.typography.labelSmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    shape = RoundedCornerShape(8.dp)
                                )
                            }
                        }

                        OutlinedButton(
                            onClick = { showTemplateDrawer = true },
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                            modifier = Modifier.height(32.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Bookmark,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                "Blueprints (${matchingTemplates.size})",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "No $currentTabType blueprints saved",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedButton(
                            onClick = { showTemplateDrawer = true },
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                            modifier = Modifier.height(32.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Bookmark,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                "Browse All (${bookmarks.size})",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }

            if (showTemplateDrawer) {
                TemplateDrawerBottomSheet(
                    templates = bookmarks,
                    accounts = allActiveAccounts,
                    envelopes = envelopes,
                    initialTabType = currentTabType,
                    onSelectTemplate = { applyTemplate(it) },
                    onManageTemplates = { onNavigateToSavedTemplates() },
                    onDismiss = { showTemplateDrawer = false }
                )
            }

            Spacer(modifier = Modifier.height(16.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            Spacer(modifier = Modifier.height(16.dp))

            // Section 2: Account & Category
            Text(
                text = "Account & Category",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = themeTabColor,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(12.dp))

            when (selectedTabTypeIndex) {
                0 -> { // Income Mode
                    TransactionBottomSheetSelector(
                        label = "Deposit Account",
                        items = depositAccounts,
                        selectedItem = depositAccounts.find { it.id == selectedAssetAccountId },
                        onSelect = { selectedAssetAccountId = it.id },
                        itemLabel = { it.name },
                        itemSecondaryLabel = { it.subType.name.replace("_", " ") },
                        searchPlaceholder = "Search account...",
                        onAddNewClick = {
                            inlineAccountTargetField = "ASSET"
                            showInlineAccountSheet = true
                        },
                        addNewLabel = "+ Add New Account"
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    TransactionBottomSheetSelector(
                        label = "Income Category",
                        items = incomeCategoryDisplayItems,
                        selectedItem = incomeCategoryDisplayItems.find { it.account.id == selectedIncomeCategoryId },
                        onSelect = { selectedIncomeCategoryId = it.account.id },
                        itemLabel = { it.displayName },
                        isItemSelectable = { !it.isHeader },
                        isSectionHeader = { it.isHeader },
                        searchPlaceholder = "Search category...",
                        onAddNewClick = {
                            inlineCategoryType = AccountType.INCOME
                            showInlineCategorySheet = true
                        },
                        addNewLabel = "+ Add New Category"
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    TransactionAdditionalDetailsCard(
                        isIncomeMode = true,
                        isExpanded = showAdditionalDetails,
                        onToggleExpand = { showAdditionalDetails = !showAdditionalDetails },
                        amountText = amountText,
                        taxAmount = taxAmount,
                        frictionalCost = frictionalCost,
                        onChargesChanged = { calcTax, calcFrict ->
                            taxAmount = calcTax
                            frictionalCost = calcFrict
                        },
                        envelopes = envelopes,
                        selectedEnvelopeId = selectedEnvelopeId,
                        onEnvelopeSelected = { selectedEnvelopeId = it },
                        activeAssets = activeAssets,
                        selectedLinkedAssetId = selectedLinkedAssetId,
                        onAssetSelected = { selectedLinkedAssetId = it },
                        formatter = formatter
                    )
                }

                1 -> { // Expense Mode
                    TransactionBottomSheetSelector(
                        label = "Payment Account",
                        items = paymentAccounts,
                        selectedItem = paymentAccounts.find { it.id == selectedAssetAccountId },
                        onSelect = { selectedAssetAccountId = it.id },
                        itemLabel = { it.name },
                        itemSecondaryLabel = {
                            if (it.type == AccountType.LIABILITY && it.subType == AccountSubType.CREDIT_CARD) {
                                "Credit Card"
                            } else {
                                it.subType.name.replace("_", " ")
                            }
                        },
                        searchPlaceholder = "Search account...",
                        onAddNewClick = {
                            inlineAccountTargetField = "ASSET"
                            showInlineAccountSheet = true
                        },
                        addNewLabel = "+ Add New Account"
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    TransactionBottomSheetSelector(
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

                    Spacer(modifier = Modifier.height(12.dp))

                    TransactionAdditionalDetailsCard(
                        isIncomeMode = false,
                        isExpanded = showAdditionalDetails,
                        onToggleExpand = { showAdditionalDetails = !showAdditionalDetails },
                        amountText = amountText,
                        taxAmount = taxAmount,
                        frictionalCost = frictionalCost,
                        onChargesChanged = { calcTax, calcFrict ->
                            taxAmount = calcTax
                            frictionalCost = calcFrict
                        },
                        envelopes = envelopes,
                        selectedEnvelopeId = selectedEnvelopeId,
                        onEnvelopeSelected = { selectedEnvelopeId = it },
                        activeAssets = activeAssets,
                        selectedLinkedAssetId = selectedLinkedAssetId,
                        onAssetSelected = { selectedLinkedAssetId = it },
                        formatter = formatter
                    )
                }

                2 -> { // Transfer Mode
                    TransactionBottomSheetSelector(
                        label = "From Account",
                        items = transferAccounts,
                        selectedItem = transferAccounts.find { it.id == selectedAssetAccountId },
                        onSelect = {
                            selectedAssetAccountId = it.id
                            if (selectedToAssetAccountId == it.id) {
                                selectedToAssetAccountId =
                                    transferAccounts.firstOrNull { acc -> acc.id != it.id }?.id
                            }
                        },
                        itemLabel = { it.name },
                        itemSecondaryLabel = {
                            when (it.subType) {
                                AccountSubType.RECEIVABLE -> "Money Lent (Receivable)"
                                AccountSubType.PAYABLE -> "Money Borrowed (Payable)"
                                AccountSubType.LOAN -> "Loan / Debt"
                                AccountSubType.CREDIT_CARD -> "Credit Card"
                                AccountSubType.BANK -> "Bank Account"
                                AccountSubType.CASH -> "Cash"
                                else -> it.subType.name.replace("_", " ")
                            }
                        },
                        searchPlaceholder = "Search account...",
                        onAddNewClick = {
                            inlineAccountTargetField = "ASSET"
                            showInlineAccountSheet = true
                        },
                        addNewLabel = "+ Add New Account"
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    TransactionBottomSheetSelector(
                        label = "To Account",
                        items = transferAccounts,
                        selectedItem = transferAccounts.find { it.id == selectedToAssetAccountId },
                        onSelect = {
                            selectedToAssetAccountId = it.id
                            if (selectedAssetAccountId == it.id) {
                                selectedAssetAccountId =
                                    transferAccounts.firstOrNull { acc -> acc.id != it.id }?.id
                            }
                        },
                        itemLabel = { it.name },
                        itemSecondaryLabel = {
                            when (it.subType) {
                                AccountSubType.RECEIVABLE -> "Money Lent (Receivable)"
                                AccountSubType.PAYABLE -> "Money Borrowed (Payable)"
                                AccountSubType.LOAN -> "Loan / Debt"
                                AccountSubType.CREDIT_CARD -> "Credit Card"
                                AccountSubType.BANK -> "Bank Account"
                                AccountSubType.CASH -> "Cash"
                                else -> it.subType.name.replace("_", " ")
                            }
                        },
                        searchPlaceholder = "Search account...",
                        onAddNewClick = {
                            inlineAccountTargetField = "TRANSFER_TO"
                            showInlineAccountSheet = true
                        },
                        addNewLabel = "+ Add New Account"
                    )

                    if (onNavigateToDebtLoan != null) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Surface(
                            onClick = onNavigateToDebtLoan,
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                            border = BorderStroke(
                                1.dp,
                                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.ReceiptLong,
                                    contentDescription = null,
                                    tint = finColors.walletBlue,
                                    modifier = Modifier.size(18.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Lending or Borrowing Money?",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "Track loans, due dates, and repayments in Lending & Debts",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            Spacer(modifier = Modifier.height(20.dp))

            // Section 3: Additional Information
            Text(
                text = "Additional Information",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = themeTabColor,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(12.dp))

            MoneyManagerTextField(
                value = descriptionText,
                onValueChange = { descriptionText = it },
                label = "Description / Payee",
                placeholder = "e.g. Coffee, Salary, Rent",
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(12.dp))

            MoneyManagerTextField(
                value = notesText,
                onValueChange = { notesText = it },
                label = "Notes (Optional)",
                placeholder = "e.g. Invoice #1024, UPI",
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
        MoneyManagerDatePickerDialog(
            state = datePickerState,
            onDismissRequest = { showDatePickerDialog = false },
            onConfirm = { selectedMillis ->
                selectedMillis?.let { selectedTimestamp = it }
                showDatePickerDialog = false
            }
        )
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
