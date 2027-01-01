package com.fidluc.moneymanager.feature.ledger

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fidluc.moneymanager.core.ui.components.AppScreenContainer
import com.fidluc.moneymanager.core.ui.components.ConfirmationDialog
import com.fidluc.moneymanager.core.ui.components.EditorTopBar
import com.fidluc.moneymanager.core.ui.help.HelpTopic
import com.fidluc.moneymanager.core.ui.help.InfoIconButton
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.core.utils.FinancialMathUtils
import com.fidluc.moneymanager.core.utils.NumericInputGrouping
import com.fidluc.moneymanager.core.utils.formatFixed
import com.fidluc.moneymanager.data.database.entity.TransactionBookmarkEntity
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.feature.ledger.components.AddTransactionBlueprintBar
import com.fidluc.moneymanager.feature.ledger.components.AddTransactionModals
import com.fidluc.moneymanager.feature.ledger.components.AddTransactionPagerSection
import com.fidluc.moneymanager.feature.ledger.components.SplitFriendPickerSheet
import com.fidluc.moneymanager.feature.ledger.components.SplitMode
import com.fidluc.moneymanager.feature.ledger.components.SplitParticipantUi
import com.fidluc.moneymanager.feature.ledger.components.TransactionFormHeader
import com.fidluc.moneymanager.feature.ledger.components.resolveAppliedTemplate
import com.fidluc.moneymanager.feature.ledger.components.submitAddTransaction
import com.fidluc.moneymanager.ui.theme.financialColors
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.milliseconds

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
    prefilledToAccountId: Long? = null,
    prefilledAmount: Double? = null,
    viewModel: AddTransactionViewModel,
    onNavigateBack: () -> Unit,
    onNavigateToCalculator: (initialAmount: String) -> Unit = {},
    onNavigateToSavedTemplates: () -> Unit = {},
    onNavigateToMultiLegJournal: () -> Unit = {},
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
    val personalDebtContacts by viewModel.personalDebtContacts.collectAsStateWithLifecycle()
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
    val isEditMode = prefillJournalId != null && prefillJournalId > 0L
    var selectedTabTypeIndex by rememberSaveable { mutableIntStateOf(initialPageIndex) }
    val pagerState = rememberPagerState(initialPage = initialPageIndex) { tabs.size }

    // Tax & Frictional Charges State (hoisted above tab switch helper)
    var taxAmount by rememberSaveable { mutableDoubleStateOf(0.0) }
    var frictionalCost by rememberSaveable { mutableDoubleStateOf(0.0) }
    var pendingInheritedTaxIsIncome by rememberSaveable { mutableStateOf<Boolean?>(null) }
    var pendingInheritedTaxMode by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedTaxAccountId by rememberSaveable { mutableStateOf<Long?>(null) }
    var showAdditionalDetails by rememberSaveable { mutableStateOf(false) }
    var selectedEnvelopeId by rememberSaveable { mutableStateOf<Long?>(null) }
    var selectedLinkedAssetId by rememberSaveable { mutableStateOf(prefilledAssetId) }
    var selectedExpenseCategoryId by rememberSaveable { mutableStateOf<Long?>(null) }
    var selectedToAssetAccountId by rememberSaveable { mutableStateOf(prefilledToAccountId) }
    var selectedIncomeCategoryId by rememberSaveable { mutableStateOf<Long?>(null) }
    var isSplitEnabled by rememberSaveable { mutableStateOf(false) }
    var splitParticipants by rememberSaveable(
        stateSaver = androidx.compose.runtime.saveable.listSaver(
            save = { list ->
                list.flatMap {
                    listOf(
                        it.name,
                        it.netBalance.toString(),
                        it.exactShareText
                    )
                }
            },
            restore = { flat: List<String> ->
                flat.chunked(3).mapNotNull { chunk ->
                    if (chunk.size == 3) {
                        SplitParticipantUi(
                            name = chunk[0],
                            netBalance = FinancialMathUtils.parseDecimalInput(chunk[1]) ?: 0.0,
                            exactShareText = chunk[2]
                        )
                    } else null
                }
            }
        )
    ) { mutableStateOf(emptyList()) }

    fun switchTransactionTab(newIndex: Int) {
        if (isEditMode || selectedTabTypeIndex == newIndex) return
        selectedTabTypeIndex = newIndex
        taxAmount = 0.0
        frictionalCost = 0.0
        pendingInheritedTaxIsIncome = null
        pendingInheritedTaxMode = null
        selectedTaxAccountId = null
        showAdditionalDetails = false
        selectedEnvelopeId = null
        selectedToAssetAccountId = null
        selectedIncomeCategoryId = null
        selectedExpenseCategoryId = null
        if (newIndex != 1) {
            isSplitEnabled = false
            splitParticipants = emptyList()
        }
        if (newIndex != 1 && prefilledAssetId == null) {
            selectedLinkedAssetId = null
        }
    }

    LaunchedEffect(pagerState.settledPage, pagerState.isScrollInProgress) {
        if (pagerState.isScrollInProgress) return@LaunchedEffect
        if (isEditMode) {
            if (pagerState.settledPage != selectedTabTypeIndex) {
                pagerState.scrollToPage(selectedTabTypeIndex)
            }
        } else if (selectedTabTypeIndex != pagerState.settledPage) {
            switchTransactionTab(pagerState.settledPage)
        }
    }

    LaunchedEffect(selectedTabTypeIndex) {
        if (pagerState.currentPage != selectedTabTypeIndex) {
            pagerState.animateScrollToPage(selectedTabTypeIndex)
        }
    }

    // Date Picker State
    var selectedTimestamp by rememberSaveable {
        mutableLongStateOf(
            prefilledTimestamp ?: System.currentTimeMillis()
        )
    }
    var showDatePickerDialog by remember { mutableStateOf(false) }

    // Amount State - preserved across navigation/recomposition
    var amountText by rememberSaveable { mutableStateOf("") }
    var hasAppliedPrefilledAmount by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(prefilledAmount) {
        if (!isEditMode && !hasAppliedPrefilledAmount && prefilledAmount != null && prefilledAmount > 0.0 && amountText.isBlank()) {
            amountText = if (prefilledAmount % 1.0 == 0.0) {
                prefilledAmount.toLong().toString()
            } else {
                formatFixed(prefilledAmount, 2)
            }
            hasAppliedPrefilledAmount = true
        }
    }

    LaunchedEffect(calculatorResult) {
        if (calculatorResult != null && calculatorResult > 0.0) {
            amountText = if (calculatorResult % 1.0 == 0.0) {
                calculatorResult.toLong().toString()
            } else {
                formatFixed(calculatorResult, 2)
            }
            onClearCalculatorResult()
        }
    }

    // Submission guard to prevent rapid multi-tap duplicate entries
    var isSubmitting by remember { mutableStateOf(false) }

    // Text & Metadata State - preserved across navigation/recomposition
    var descriptionText by rememberSaveable { mutableStateOf("") }
    var notesText by rememberSaveable { mutableStateOf("") }

    // Split Expense Mode (collapsed by default; creation mode only)
    var splitMode by rememberSaveable { mutableStateOf(SplitMode.EQUAL) }
    var showSplitFriendPicker by remember { mutableStateOf(false) }

    // Account & Category selections (null by default - blank default requirement)
    var selectedAssetAccountId by rememberSaveable { mutableStateOf<Long?>(null) }
    var incomeAllocationPreview by remember { mutableStateOf<IncomeAllocationPreview?>(null) }

    LaunchedEffect(
        selectedTabTypeIndex,
        selectedIncomeCategoryId,
        amountText,
        taxAmount,
        frictionalCost,
        prefillJournalId
    ) {
        if (selectedTabTypeIndex == 0 && (prefillJournalId == null || prefillJournalId <= 0L)) {
            kotlinx.coroutines.delay(150L.milliseconds)
            val parsedAmount = FinancialMathUtils.parseDecimalInput(amountText) ?: 0.0
            incomeAllocationPreview = viewModel.computeIncomeAllocationPreview(
                amount = parsedAmount,
                taxAmount = taxAmount,
                frictionalCost = frictionalCost,
                categoryAccountId = selectedIncomeCategoryId
            )
        } else {
            incomeAllocationPreview = null
        }
    }
    var pendingProtectedEnvelopeId by remember { mutableStateOf<Long?>(null) }
    var lastAutoAssetCategoryId by rememberSaveable { mutableStateOf<Long?>(null) }

    // Inline Creation Sheet State
    var showInlineAccountSheet by remember { mutableStateOf(false) }
    var inlineAccountTargetField by remember { mutableStateOf("ASSET") }
    var showInlineCategorySheet by remember { mutableStateOf(false) }
    var inlineCategoryType by remember { mutableStateOf(AccountType.EXPENSE) }

    // Prefill form for editing
    var isPrefilled by rememberSaveable { mutableStateOf(false) }
    var initialEditSnapshot by remember { mutableStateOf<TransactionEditPrefill?>(null) }
    LaunchedEffect(prefillJournalId) {
        if (prefillJournalId != null && prefillJournalId > 0) {
            val prefill = viewModel.loadTransactionForEdit(prefillJournalId).first()
            if (prefill != null) {
                if (initialEditSnapshot == null) {
                    initialEditSnapshot = prefill
                }
                if (!isPrefilled) {
                    selectedTabTypeIndex = prefill.tabIndex
                    descriptionText = prefill.description
                    notesText = prefill.notes
                    selectedTimestamp = prefill.timestamp
                    taxAmount = prefill.taxAmount
                    frictionalCost = prefill.frictionalCost
                    selectedTaxAccountId = prefill.taxAccountId
                    selectedEnvelopeId = prefill.envelopeId
                    selectedLinkedAssetId = prefill.linkedAssetId

                    if (prefill.baseAmount > 0.0) {
                        amountText = if (prefill.baseAmount % 1.0 == 0.0) {
                            prefill.baseAmount.toLong().toString()
                        } else {
                            formatFixed(prefill.baseAmount, 2)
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
                            lastAutoAssetCategoryId = prefill.secondaryAccountId
                            isSplitEnabled = prefill.isSplitEnabled
                            splitMode = prefill.splitMode
                            splitParticipants = prefill.splitParticipants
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
    }

    LaunchedEffect(selectedExpenseCategoryId, expenseCategories, activeAssets) {
        val catId = selectedExpenseCategoryId
        if (catId != null && catId != lastAutoAssetCategoryId) {
            if (prefillJournalId == null || isPrefilled) {
                val cat = expenseCategories.firstOrNull { it.id == catId }
                if (cat != null) {
                    val defaultAsset =
                        cat.defaultAssetId?.takeIf { id -> activeAssets.any { it.id == id } }
                    if (defaultAsset != null && (selectedLinkedAssetId == null || lastAutoAssetCategoryId != null)) {
                        selectedLinkedAssetId = defaultAsset
                    } else if (defaultAsset == null && lastAutoAssetCategoryId != null && prefilledAssetId == null) {
                        selectedLinkedAssetId = null
                    }
                    lastAutoAssetCategoryId = catId
                }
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

                isAssetPrefilled = true
            }
        }
    }

    LaunchedEffect(Unit) {
        viewModel.saveSuccessEvent.collect {
            onNavigateBack()
        }
    }

    LaunchedEffect(Unit) {
        viewModel.errorMessage.collect { err ->
            isSubmitting = false
            snackbarHostState.showSnackbar(err)
        }
    }

    fun submitTransaction() = submitAddTransaction(
        isSubmitting = isSubmitting,
        onSetSubmitting = { isSubmitting = it },
        amountText = amountText,
        descriptionText = descriptionText,
        notesText = notesText,
        selectedTabTypeIndex = selectedTabTypeIndex,
        selectedAssetAccountId = selectedAssetAccountId,
        selectedToAssetAccountId = selectedToAssetAccountId,
        selectedIncomeCategoryId = selectedIncomeCategoryId,
        selectedExpenseCategoryId = selectedExpenseCategoryId,
        selectedEnvelopeId = selectedEnvelopeId,
        selectedLinkedAssetId = selectedLinkedAssetId,
        selectedTaxAccountId = selectedTaxAccountId,
        taxAmount = taxAmount,
        frictionalCost = frictionalCost,
        selectedTimestamp = selectedTimestamp,
        prefillJournalId = prefillJournalId,
        viewModel = viewModel,
        coroutineScope = coroutineScope,
        snackbarHostState = snackbarHostState,
        isSplitEnabled = isSplitEnabled,
        splitMode = splitMode,
        splitParticipants = splitParticipants
    )

    val themeTabColor = when (selectedTabTypeIndex) {
        0 -> finColors.income
        1 -> finColors.rose
        else -> finColors.walletBlue
    }
    val themeTabContentColor = when (selectedTabTypeIndex) {
        0 -> finColors.onIncome
        1 -> finColors.onRose
        else -> finColors.onWalletBlue
    }

    var showDiscardConfirmDialog by remember { mutableStateOf(false) }
    val isFormDirty = if (isEditMode) {
        val snap = initialEditSnapshot
        if (snap == null) {
            false
        } else {
            val currentAmt = FinancialMathUtils.parseDecimalInput(amountText) ?: 0.0
            val snapSecondary = when (snap.tabIndex) {
                0 -> selectedIncomeCategoryId
                1 -> selectedExpenseCategoryId
                else -> selectedToAssetAccountId
            }
            kotlin.math.abs(currentAmt - snap.baseAmount) > 0.005 ||
                    descriptionText != snap.description ||
                    notesText != snap.notes ||
                    selectedTimestamp != snap.timestamp ||
                    selectedAssetAccountId != snap.primaryAccountId ||
                    snapSecondary != snap.secondaryAccountId ||
                    selectedEnvelopeId != snap.envelopeId ||
                    selectedLinkedAssetId != snap.linkedAssetId ||
                    selectedTaxAccountId != snap.taxAccountId ||
                    kotlin.math.abs(taxAmount - snap.taxAmount) > 0.005 ||
                    kotlin.math.abs(frictionalCost - snap.frictionalCost) > 0.005 ||
                    (snap.tabIndex == 1 && (
                            isSplitEnabled != snap.isSplitEnabled ||
                                    splitMode != snap.splitMode ||
                                    splitParticipants != snap.splitParticipants
                            ))
        }
    } else {
        amountText.isNotBlank() ||
                descriptionText.isNotBlank() ||
                notesText.isNotBlank() ||
                selectedAssetAccountId != null ||
                selectedToAssetAccountId != null ||
                selectedIncomeCategoryId != null ||
                selectedExpenseCategoryId != null ||
                selectedEnvelopeId != null ||
                taxAmount > 0.0 ||
                frictionalCost > 0.0 ||
                isSplitEnabled
    }
    val handleDismissRequest: () -> Unit = {
        if (isFormDirty) {
            showDiscardConfirmDialog = true
        } else {
            onNavigateBack()
        }
    }

    if (showDiscardConfirmDialog) {
        ConfirmationDialog(
            title = "Discard Transaction",
            message = "You have unsaved transaction details. Discard and go back?",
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
                title = if (prefillJournalId != null) "Edit ${tabs[selectedTabTypeIndex]}" else "New ${tabs[selectedTabTypeIndex]}",
                onDismiss = handleDismissRequest,
                actions = {
                    if (prefillJournalId == null) {
                        TextButton(onClick = onNavigateToMultiLegJournal) {
                            Text(
                                text = "Journal",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    InfoIconButton(
                        topic = HelpTopic.ADD_TRANSACTION_GUIDE,
                        tint = MaterialTheme.colorScheme.onSurface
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
                    val isInheritedTaxPending =
                        pendingInheritedTaxIsIncome != null && activeTaxProfile == null
                    Button(
                        onClick = { submitTransaction() },
                        enabled = !isSubmitting && !isInheritedTaxPending,
                        colors = ButtonDefaults.buttonColors(containerColor = themeTabColor),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                    ) {
                        Text(
                            text = when {
                                isSubmitting -> "Saving..."
                                isInheritedTaxPending -> "Loading tax profile..."
                                prefillJournalId != null -> "Update ${tabs[selectedTabTypeIndex]}"
                                else -> "Save ${tabs[selectedTabTypeIndex]}"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = themeTabContentColor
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
                tabsEnabled = !isEditMode,
                onTabSelected = { newIndex -> switchTransactionTab(newIndex) },
                selectedTimestamp = selectedTimestamp,
                onDatePickerClick = { showDatePickerDialog = true },
                amountText = amountText,
                onAmountChange = { amountText = it },
                onCalculatorClick = {
                    onNavigateToCalculator(
                        NumericInputGrouping.normalizeDecimalCommaForCalculator(amountText)
                    )
                },
                currencySymbol = formatter.currencySymbol,
                themeTabColor = themeTabColor
            )

            val currentTabType = when (selectedTabTypeIndex) {
                0 -> "INCOME"
                1 -> "EXPENSE"
                else -> "TRANSFER"
            }

            val applyTemplate: (TransactionBookmarkEntity) -> Unit = { template ->
                if (!isEditMode) {
                    val applied = resolveAppliedTemplate(
                        template = template,
                        currentAmountText = amountText,
                        currentTaxAmount = taxAmount,
                        currentShowAdditionalDetails = showAdditionalDetails,
                        activeTaxProfile = activeTaxProfile
                    )
                    switchTransactionTab(applied.tabIndex)
                    amountText = applied.amountText
                    descriptionText = applied.descriptionText
                    notesText = applied.notesText
                    selectedEnvelopeId = applied.selectedEnvelopeId
                    selectedTaxAccountId = applied.selectedTaxAccountId
                    taxAmount = applied.taxAmount
                    showAdditionalDetails = applied.showAdditionalDetails
                    if (applied.pendingInheritedTaxProfile) {
                        pendingInheritedTaxIsIncome =
                            template.transactionType.equals("INCOME", ignoreCase = true)
                        pendingInheritedTaxMode = template.taxMode
                    } else {
                        pendingInheritedTaxIsIncome = null
                        pendingInheritedTaxMode = null
                    }
                    when (applied.tabIndex) {
                        0 -> {
                            selectedIncomeCategoryId = applied.fromAccountId
                            selectedAssetAccountId = applied.toAccountId
                        }

                        1 -> {
                            selectedAssetAccountId = applied.fromAccountId
                            selectedExpenseCategoryId = applied.toAccountId
                        }

                        else -> {
                            selectedAssetAccountId = applied.fromAccountId
                            selectedToAssetAccountId = applied.toAccountId
                        }
                    }
                    coroutineScope.launch {
                        snackbarHostState.showSnackbar("Loaded '${template.title}'")
                    }
                }
            }

            LaunchedEffect(activeTaxProfile, pendingInheritedTaxIsIncome, amountText) {
                val profile = activeTaxProfile ?: return@LaunchedEffect
                val isIncomeTemplate = pendingInheritedTaxIsIncome ?: return@LaunchedEffect
                val effectiveRate = if (isIncomeTemplate) {
                    profile.defaultWithholdingRate
                } else {
                    profile.defaultIndirectTaxRate
                }
                val effectiveTaxMode = profile.defaultIndirectTaxMode.ifBlank {
                    pendingInheritedTaxMode.orEmpty()
                }
                val baseAmt = FinancialMathUtils.parseDecimalInput(amountText)?.takeIf { it > 0.0 }
                if (effectiveRate > 0.0 && (baseAmt == null || !baseAmt.isFinite())) {
                    return@LaunchedEffect
                }
                if (effectiveRate > 0.0 && baseAmt != null && baseAmt.isFinite()) {
                    taxAmount = if (isIncomeTemplate) {
                        FinancialMathUtils.roundFiat(baseAmt * (effectiveRate / 100.0))
                    } else if (effectiveTaxMode.equals("INCLUSIVE", ignoreCase = true)) {
                        FinancialMathUtils.extractInclusiveGst(baseAmt, effectiveRate).gstAmount
                    } else {
                        FinancialMathUtils.roundFiat(baseAmt * (effectiveRate / 100.0))
                    }
                    showAdditionalDetails = true
                }
                pendingInheritedTaxIsIncome = null
                pendingInheritedTaxMode = null
            }

            if (!isEditMode) {
                AddTransactionBlueprintBar(
                    bookmarks = bookmarks,
                    currentTabType = currentTabType,
                    paymentAccounts = paymentAccounts,
                    depositAccounts = depositAccounts,
                    expenseCategories = expenseCategories,
                    incomeCategories = incomeCategories,
                    envelopes = envelopes,
                    onApplyTemplate = applyTemplate,
                    onNavigateToSavedTemplates = onNavigateToSavedTemplates
                )
            }

            AddTransactionPagerSection(
                pagerState = pagerState,
                userScrollEnabled = !isEditMode,
                themeTabColor = themeTabColor,
                depositAccounts = depositAccounts,
                paymentAccounts = paymentAccounts,
                transferAccounts = transferAccounts,
                incomeCategoryDisplayItems = incomeCategoryDisplayItems,
                expenseCategoryDisplayItems = expenseCategoryDisplayItems,
                envelopes = envelopes,
                activeAssets = activeAssets,
                selectedAssetAccountId = selectedAssetAccountId,
                onSelectAssetAccount = { selectedAssetAccountId = it },
                selectedToAssetAccountId = selectedToAssetAccountId,
                onSelectToAssetAccount = { targetId ->
                    selectedToAssetAccountId = targetId
                    val target = transferAccounts.find { it.id == targetId }
                    if (target?.subType == com.fidluc.moneymanager.data.database.model.AccountSubType.CREDIT_CARD) {
                        val currentFrom = transferAccounts.find { it.id == selectedAssetAccountId }
                        if (currentFrom != null &&
                            currentFrom.subType != com.fidluc.moneymanager.data.database.model.AccountSubType.BANK &&
                            currentFrom.subType != com.fidluc.moneymanager.data.database.model.AccountSubType.CASH
                        ) {
                            selectedAssetAccountId = transferAccounts.firstOrNull {
                                it.id != targetId &&
                                        (it.subType == com.fidluc.moneymanager.data.database.model.AccountSubType.BANK ||
                                                it.subType == com.fidluc.moneymanager.data.database.model.AccountSubType.CASH)
                            }?.id
                        }
                    }
                },
                selectedIncomeCategoryId = selectedIncomeCategoryId,
                onSelectIncomeCategory = { selectedIncomeCategoryId = it },
                selectedExpenseCategoryId = selectedExpenseCategoryId,
                onSelectExpenseCategory = { catId ->
                    selectedExpenseCategoryId = catId
                    val defaultEnv = viewModel.getDefaultEnvelopeForExpenseCategory(catId)
                    if (defaultEnv != null) selectedEnvelopeId = defaultEnv
                },
                selectedEnvelopeId = selectedEnvelopeId,
                onSelectEnvelope = { selectedEnvelopeId = it },
                onProtectedEnvelopeClick = { pendingProtectedEnvelopeId = it },
                selectedLinkedAssetId = selectedLinkedAssetId,
                onSelectLinkedAsset = { selectedLinkedAssetId = it },
                amountText = amountText,
                taxAmount = taxAmount,
                frictionalCost = frictionalCost,
                onChargesChanged = { calcTax, calcFrict ->
                    val isAutoCompositionEmit =
                        (calcTax == taxAmount && calcFrict == frictionalCost) ||
                                (pendingInheritedTaxIsIncome != null && activeTaxProfile == null &&
                                        calcTax == 0.0 && calcFrict == 0.0)
                    if (!isAutoCompositionEmit) {
                        pendingInheritedTaxIsIncome = null
                        pendingInheritedTaxMode = null
                    }
                    taxAmount = calcTax
                    frictionalCost = calcFrict
                },
                showAdditionalDetails = showAdditionalDetails,
                onToggleAdditionalDetails = { showAdditionalDetails = !showAdditionalDetails },
                descriptionText = descriptionText,
                onDescriptionChange = { descriptionText = it },
                notesText = notesText,
                onNotesChange = { notesText = it },
                incomeAllocationPreview = incomeAllocationPreview,
                onOpenInlineAccountSheet = { targetField ->
                    inlineAccountTargetField = targetField
                    showInlineAccountSheet = true
                },
                onOpenInlineCategorySheet = { type ->
                    inlineCategoryType = type
                    showInlineCategorySheet = true
                },
                formatter = formatter,
                showSplitSection = true,
                isSplitEnabled = isSplitEnabled,
                onToggleSplit = { enabled ->
                    isSplitEnabled = enabled
                    if (!enabled) {
                        splitParticipants = emptyList()
                    }
                },
                splitMode = splitMode,
                onSplitModeChange = { splitMode = it },
                splitParticipants = splitParticipants,
                onParticipantExactShareChange = { name, text ->
                    splitParticipants = splitParticipants.map {
                        if (it.name.equals(
                                name,
                                ignoreCase = true
                            )
                        ) it.copy(exactShareText = text) else it
                    }
                },
                onRemoveSplitParticipant = { name ->
                    splitParticipants =
                        splitParticipants.filterNot { it.name.equals(name, ignoreCase = true) }
                },
                onOpenSplitFriendPicker = { showSplitFriendPicker = true }
            )

            Spacer(modifier = Modifier.height(24.dp))
        }
    }

    if (showSplitFriendPicker) {
        val selectedSplitNames = remember(splitParticipants) {
            splitParticipants.map { it.name }.toSet()
        }
        SplitFriendPickerSheet(
            availableContacts = personalDebtContacts,
            selectedNames = selectedSplitNames,
            onToggleContact = { contact ->
                val exists =
                    splitParticipants.any { it.name.equals(contact.name, ignoreCase = true) }
                splitParticipants = if (exists) {
                    splitParticipants.filterNot { it.name.equals(contact.name, ignoreCase = true) }
                } else {
                    splitParticipants + SplitParticipantUi(
                        name = contact.name,
                        netBalance = contact.netBalance
                    )
                }
            },
            onAddNewFriend = { newName ->
                val existing =
                    personalDebtContacts.firstOrNull { it.name.equals(newName, ignoreCase = true) }
                val alreadySelected =
                    splitParticipants.any { it.name.equals(newName, ignoreCase = true) }
                if (!alreadySelected) {
                    splitParticipants = splitParticipants + SplitParticipantUi(
                        name = existing?.name ?: newName,
                        netBalance = existing?.netBalance ?: 0.0
                    )
                }
            },
            onDismiss = { showSplitFriendPicker = false },
            formatter = formatter
        )
    }

    AddTransactionModals(
        showDatePickerDialog = showDatePickerDialog,
        selectedTimestamp = selectedTimestamp,
        onDateSelected = { selectedTimestamp = it },
        onDismissDatePicker = { showDatePickerDialog = false },
        pendingProtectedEnvelopeId = pendingProtectedEnvelopeId,
        envelopes = envelopes,
        onConfirmProtectedEnvelope = { envId ->
            selectedEnvelopeId = envId
            pendingProtectedEnvelopeId = null
        },
        onDismissProtectedEnvelope = { pendingProtectedEnvelopeId = null },
        showInlineAccountSheet = showInlineAccountSheet,
        onDismissInlineAccount = { showInlineAccountSheet = false },
        onCreateInlineAccount = { name, type, subType, initialBalance ->
            coroutineScope.launch {
                val createdId = viewModel.createInlineAccount(name, type, subType, initialBalance)
                if (createdId != null) {
                    if (inlineAccountTargetField == "TRANSFER_TO") {
                        selectedToAssetAccountId = createdId
                        if (subType == com.fidluc.moneymanager.data.database.model.AccountSubType.CREDIT_CARD) {
                            val currentFrom =
                                transferAccounts.find { it.id == selectedAssetAccountId }
                            if (currentFrom != null &&
                                currentFrom.subType != com.fidluc.moneymanager.data.database.model.AccountSubType.BANK &&
                                currentFrom.subType != com.fidluc.moneymanager.data.database.model.AccountSubType.CASH
                            ) {
                                selectedAssetAccountId = null
                            }
                        }
                    } else {
                        val target = transferAccounts.find { it.id == selectedToAssetAccountId }
                        val isCardBillTarget =
                            pagerState.currentPage == 2 &&
                                    target?.subType == com.fidluc.moneymanager.data.database.model.AccountSubType.CREDIT_CARD
                        val isEligibleSource =
                            subType == com.fidluc.moneymanager.data.database.model.AccountSubType.BANK ||
                                    subType == com.fidluc.moneymanager.data.database.model.AccountSubType.CASH
                        if (!isCardBillTarget || isEligibleSource) {
                            selectedAssetAccountId = createdId
                        }
                    }
                }
                showInlineAccountSheet = false
            }
        },
        showInlineCategorySheet = showInlineCategorySheet,
        inlineCategoryType = inlineCategoryType,
        incomeCategories = incomeCategories,
        expenseCategories = expenseCategories,
        onDismissInlineCategory = { showInlineCategorySheet = false },
        onCreateInlineCategory = { name, type, parentId ->
            coroutineScope.launch {
                val createdId = viewModel.createInlineCategory(name, type, parentId)
                if (createdId != null) {
                    if (type == AccountType.INCOME) selectedIncomeCategoryId = createdId
                    else selectedExpenseCategoryId = createdId
                }
                showInlineCategorySheet = false
            }
        }
    )
}
