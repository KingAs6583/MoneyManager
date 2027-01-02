package com.fidluc.moneymanager.feature.statements

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fidluc.moneymanager.core.data.portability.OpenDocumentWithInitialUriContract
import com.fidluc.moneymanager.core.security.securityManager
import com.fidluc.moneymanager.core.ui.components.AppScreenContainer
import com.fidluc.moneymanager.core.ui.components.ConfirmationDialog
import com.fidluc.moneymanager.core.ui.components.DrilldownTopBar
import com.fidluc.moneymanager.core.ui.components.MoneyManagerAlertDialog
import com.fidluc.moneymanager.core.ui.components.PasswordPromptDialog
import com.fidluc.moneymanager.core.ui.help.HelpTopic
import com.fidluc.moneymanager.core.ui.help.InfoIconButton
import com.fidluc.moneymanager.core.ui.util.launchWithAutoLockSuppression
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.feature.accounts.components.InlineAccountCreationSheet
import com.fidluc.moneymanager.feature.statements.components.SandboxClassificationScreen
import com.fidluc.moneymanager.feature.statements.components.SandboxMerchantRulesScreen
import com.fidluc.moneymanager.feature.statements.components.StatementColumnMappingStep
import com.fidluc.moneymanager.feature.statements.components.StatementGuidedTriageStep
import com.fidluc.moneymanager.feature.statements.components.StatementPreviewCommitStep
import com.fidluc.moneymanager.feature.statements.components.StatementTargetFileStep
import com.fidluc.moneymanager.ui.theme.financialColors

private data class InlineCategoryPromptState(
    val isExpense: Boolean,
    val initialParentName: String? = null,
    val onCreated: (Long, String) -> Unit
)

private data class InlineAccountPromptState(
    val prefillName: String,
    val initialSubType: AccountSubType,
    val onCreated: (Long, String) -> Unit,
    val allowSpecializedTypes: Boolean = false
)

/**
 * Dedicated 4-step Bank Statement Ingestion, Guided Triage & Reconciliation Screen.
 * Anti-God Object: composes focused step subcomponents.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatementImportScreen(
    modifier: Modifier = Modifier,
    viewModel: StatementImportViewModel,
    onNavigateBack: () -> Unit
) {
    val wizardState by viewModel.wizardUiState.collectAsStateWithLifecycle()
    val previewState by viewModel.sandboxPreviewState.collectAsStateWithLifecycle()
    val auxState by viewModel.triageAuxState.collectAsStateWithLifecycle()
    val isLoading by viewModel.isLoading.collectAsStateWithLifecycle()
    val statementsInitialUri by viewModel.statementsFolderInitialUri.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    var inlineAccountPrefill by remember {
        mutableStateOf<InlineAccountPromptState?>(null)
    }
    var inlineCategoryPrompt by remember {
        mutableStateOf<InlineCategoryPromptState?>(null)
    }

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = OpenDocumentWithInitialUriContract(
            arrayOf(
                "text/*",
                "text/csv",
                "application/csv",
                "application/vnd.ms-excel",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                "application/pdf",
                "*/*"
            )
        )
    ) { uri ->
        context.securityManager.clearAutoLockSuppression()
        if (uri != null) {
            viewModel.onStatementFileSelected(uri)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.userMessage.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    when (wizardState.activeSubScreen) {
        SandboxSubScreen.RULES_MANAGER -> {
            SandboxMerchantRulesScreen(
                rules = auxState.merchantRules,
                expenseCategories = auxState.expenseCategories,
                incomeCategories = auxState.incomeCategories,
                transferAccounts = auxState.assetAccounts + auxState.liabilityAccounts,
                onClose = { viewModel.closeSubScreen() },
                onSaveAndApplyRule = { pattern, targetId, isExpense, applyToBoth ->
                    viewModel.saveAndApplyCustomRule(pattern, targetId, isExpense, applyToBoth)
                },
                onReapplyAllRules = { viewModel.rerunAutoMatch(overrideWithLearnedRules = true) },
                onDeleteRule = { ruleId -> viewModel.deleteMerchantRule(ruleId) },
                onCreateCategoryClick = { isExp, onCreated ->
                    inlineCategoryPrompt = InlineCategoryPromptState(isExp, null, onCreated)
                },
                onCreateAccountClick = { prefillName, onCreated ->
                    inlineAccountPrefill =
                        InlineAccountPromptState(prefillName, AccountSubType.RECEIVABLE, onCreated)
                },
                snackbarHostState = snackbarHostState
            )
        }

        SandboxSubScreen.CLASSIFY_ITEM -> {
            val target = wizardState.classificationTarget
            if (target != null) {
                SandboxClassificationScreen(
                    target = target,
                    categories = if (target.isExpense) auxState.expenseCategories else auxState.incomeCategories,
                    expenseCategories = auxState.expenseCategories,
                    assetAccounts = auxState.assetAccounts,
                    liabilityAccounts = auxState.liabilityAccounts,
                    capitalAssets = auxState.capitalAssets,
                    advancedOptionsEnabled = wizardState.advancedOptionsEnabled,
                    onClose = { viewModel.closeSubScreen() },
                    onApply = { categoryId, categoryName, linkedAssetId, applyToAllMatching, saveRule, keywordPattern, customTitle, includeRawInNotes, splitLoanPrincipal ->
                        viewModel.applyClassification(
                            stagedIds = target.stagedIds,
                            categoryId = categoryId,
                            categoryName = categoryName,
                            linkedAssetId = linkedAssetId,
                            keywordPattern = keywordPattern,
                            applyToAllMatching = applyToAllMatching,
                            saveRule = saveRule,
                            isExpense = target.isExpense,
                            splitLoanPrincipal = splitLoanPrincipal,
                            customTitle = customTitle,
                            updateCustomTitle = true,
                            includeRawInNotes = includeRawInNotes,
                            updateIncludeRaw = true
                        )
                    },
                    onDiscard = { viewModel.discardStagedRows(target.stagedIds) },
                    onCapitalizeAsset = { stagedId, assetName, purchaseDate ->
                        viewModel.capitalizeStagedRowAsAsset(stagedId, assetName, purchaseDate)
                    },
                    onCreateCategoryClick = { isExp, onCreated ->
                        inlineCategoryPrompt = InlineCategoryPromptState(isExp, null, onCreated)
                    },
                    onCreateAccountClick = { prefillName, onCreated ->
                        inlineAccountPrefill = InlineAccountPromptState(
                            prefillName,
                            AccountSubType.RECEIVABLE,
                            onCreated
                        )
                    },
                    snackbarHostState = snackbarHostState
                )
            } else {
                androidx.compose.runtime.LaunchedEffect(Unit) {
                    viewModel.closeSubScreen()
                }
            }
        }

        SandboxSubScreen.WIZARD -> {
            BackHandler(enabled = wizardState.importStep > 1) {
                when (wizardState.importStep) {
                    4 -> when {
                        previewState.triageSummary.availableStages.isNotEmpty() -> viewModel.setImportStep(
                            3
                        )

                        wizardState.isAllSandboxMode -> viewModel.setImportStep(1)
                        else -> viewModel.setImportStep(2)
                    }

                    3 -> if (wizardState.isAllSandboxMode) viewModel.setImportStep(1) else viewModel.setImportStep(
                        2
                    )

                    2 -> viewModel.setImportStep(1)
                }
            }
            AppScreenContainer(
                isStandalone = true,
                topBar = {
                    DrilldownTopBar(
                        title = "Import Statement",
                        onNavigateBack = onNavigateBack,
                        actions = {
                            InfoIconButton(
                                topic = HelpTopic.STATEMENT_IMPORT_GUIDE,
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    )
                },
                snackbarHostState = snackbarHostState,
                modifier = modifier
            ) { innerPadding ->
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    StepProgressHeader(currentStep = wizardState.importStep)

                    wizardState.errorMessage?.let { errorText ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.errorContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Warning,
                                    contentDescription = "Error",
                                    tint = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = errorText,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(onClick = { viewModel.dismissError() }) {
                                    Text(
                                        text = "Dismiss",
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }

                    if (isLoading) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                        }
                    } else if (wizardState.importStep == 4) {
                        var showCommitUncatDialog by remember { mutableStateOf(false) }
                        var showResetDialog by remember { mutableStateOf(false) }
                        val baseScopedSummaries =
                            if (wizardState.dateRangeStartMillis != null || wizardState.dateRangeEndMillis != null) {
                                previewState.scopedSandboxAccountSummaries
                            } else {
                                previewState.sandboxAccountSummaries
                            }
                        val scopedSummaries = remember(
                            baseScopedSummaries,
                            previewState.sandboxAccountFilterId
                        ) {
                            if (previewState.sandboxAccountFilterId != null) {
                                baseScopedSummaries.filter { it.accountId == previewState.sandboxAccountFilterId }
                            } else {
                                baseScopedSummaries
                            }
                        }
                        val scopedUncatCount = remember(scopedSummaries) {
                            scopedSummaries.sumOf { it.selectedUncategorizedCount }
                        }

                        StatementPreviewCommitStep(
                            accountSummaries = previewState.sandboxAccountSummaries,
                            scopedAccountSummaries = baseScopedSummaries,
                            selectedAccountFilterId = previewState.sandboxAccountFilterId,
                            activeTab = previewState.activeSandboxTab,
                            pagedRows = previewState.pagedSandboxRows,
                            hasMoreRows = previewState.hasMoreSandboxRows,
                            ledgerTitleMode = wizardState.ledgerTitleMode,
                            includeRawInNotesForClassified = wizardState.includeRawInNotesForClassified,
                            includeRawInNotesForUncategorized = wizardState.includeRawInNotesForUncategorized,
                            searchQuery = wizardState.searchQuery,
                            activeFilter = wizardState.activeFilter,
                            isMultiSelectMode = wizardState.isMultiSelectMode,
                            selectedStagedIds = wizardState.selectedStagedIds,
                            statementClosingBalanceInput = wizardState.statementClosingBalanceInput,
                            targetAccountBalance = wizardState.targetAccountBalance,
                            triagePendingCount = previewState.triageSummary.totalPendingCount,
                            merchantRulesCount = auxState.merchantRules.size,
                            onSelectAccountFilter = { viewModel.selectSandboxAccountFilter(it) },
                            onSelectTab = { viewModel.selectSandboxTab(it) },
                            onLoadMoreClick = { viewModel.loadMoreSandboxRows() },
                            onSetLedgerTitleMode = { viewModel.setLedgerTitleMode(it) },
                            onToggleIncludeRawInNotesDefault = {
                                viewModel.toggleIncludeRawInNotesDefault(
                                    it
                                )
                            },
                            onSearchQueryChange = { viewModel.setSearchQuery(it) },
                            onFilterSelected = { viewModel.setSandboxFilter(it) },
                            onToggleMultiSelectMode = { viewModel.toggleMultiSelectMode() },
                            onToggleBulkRowSelect = { viewModel.toggleBulkRowSelection(it) },
                            onSelectAllVisible = { viewModel.selectAllVisibleRows(it) },
                            onClearBulkSelection = { viewModel.clearBulkSelection() },
                            onClosingBalanceInputChange = { viewModel.updateClosingBalanceInput(it) },
                            onRerunAutoMatch = { viewModel.rerunAutoMatch() },
                            onRecheckDuplicates = { viewModel.recheckSandboxDuplicates() },
                            onOpenRulesScreen = { viewModel.openRulesScreen() },
                            onOpenTriageClick = { viewModel.reopenGuidedTriage() },
                            onDiscardSelectedRows = { viewModel.discardStagedRows(it) },
                            onOpenClassifier = { viewModel.openClassifierScreen(it) },
                            onToggleRowIncluded = { id, cur ->
                                viewModel.toggleStagedRowIncluded(
                                    id,
                                    cur
                                )
                            },
                            onRemoveDuplicates = { viewModel.removeAllDuplicatesFromSandbox() },
                            onResetSandboxClick = { showResetDialog = true },
                            onSaveAndExitClick = onNavigateBack,
                            onBackClick = {
                                when {
                                    previewState.triageSummary.availableStages.isNotEmpty() -> viewModel.setImportStep(
                                        3
                                    )

                                    wizardState.isAllSandboxMode -> viewModel.setImportStep(1)
                                    else -> viewModel.setImportStep(2)
                                }
                            },
                            onCommitReadyClick = { viewModel.commitCategorizedOnly() },
                            onCommitRemainingUncatClick = { showCommitUncatDialog = true },
                            readyCategoryBreakdown = previewState.readyCategoryBreakdown,
                            readyCategoryFilterId = wizardState.readyCategoryFilterId,
                            groupByCleanDescription = wizardState.groupByCleanDescription,
                            uncategorizedGroups = previewState.uncategorizedGroups,
                            onSelectReadyCategoryFilter = { viewModel.selectReadyCategoryFilter(it) },
                            onToggleGroupByCleanDescription = { viewModel.toggleGroupByCleanDescription() },
                            onUnclassifySelectedRows = { viewModel.unclassifyStagedRows(it) },
                            onAttachDuplicateToExisting = {
                                viewModel.attachDuplicateMetadataToExisting(
                                    it
                                )
                            },
                            dateRangeStartMillis = wizardState.dateRangeStartMillis,
                            dateRangeEndMillis = wizardState.dateRangeEndMillis,
                            showImportOptions = wizardState.showImportOptions,
                            onToggleImportOptions = { viewModel.toggleShowImportOptions() },
                            onDateRangeChange = { start, end ->
                                viewModel.setDateRangeFilter(start, end)
                            },
                            onClearDateRange = { viewModel.clearDateRangeFilter() },
                            modifier = Modifier.weight(1f)
                        )
                        if (showCommitUncatDialog) {
                            ConfirmationDialog(
                                title = "Move Uncategorized to Ledger",
                                message = "Move $scopedUncatCount uncategorized row(s) directly into the ledger as Uncategorized / Uncategorized Income? Ready categorized rows remain untouched in Sandbox.",
                                confirmButtonText = "Move Uncategorized ($scopedUncatCount)",
                                onConfirm = {
                                    showCommitUncatDialog = false
                                    viewModel.commitUncategorizedOnly()
                                },
                                onDismiss = { showCommitUncatDialog = false }
                            )
                        }
                        if (showResetDialog) {
                            androidx.compose.material3.AlertDialog(
                                onDismissRequest = { showResetDialog = false },
                                title = { Text("Reset Sandbox") },
                                text = {
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text(
                                            text = "Choose which pending Sandbox rows to clear. Committed ledger and manual entries are never affected.",
                                            style = MaterialTheme.typography.bodyMedium
                                        )
                                        OutlinedButton(
                                            onClick = {
                                                showResetDialog = false
                                                viewModel.resetSandbox(uncategorizedOnly = true)
                                            },
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text("Clear Uncategorized Only")
                                        }
                                        if (previewState.sandboxAccountFilterId != null) {
                                            OutlinedButton(
                                                onClick = {
                                                    showResetDialog = false
                                                    viewModel.resetSandbox(
                                                        uncategorizedOnly = false,
                                                        clearAllAccounts = false
                                                    )
                                                },
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Text("Clear Selected Account")
                                            }
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                showResetDialog = false
                                                viewModel.resetSandbox(
                                                    uncategorizedOnly = false,
                                                    clearAllAccounts = true
                                                )
                                            },
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text(
                                                "Clear All Pending Sandbox",
                                                color = MaterialTheme.colorScheme.error
                                            )
                                        }
                                    }
                                },
                                confirmButton = {},
                                dismissButton = {
                                    TextButton(onClick = { showResetDialog = false }) {
                                        Text("Cancel")
                                    }
                                }
                            )
                        }
                    } else {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            when (wizardState.importStep) {
                                1 -> StatementTargetFileStep(
                                    activeAccounts = auxState.activeAccounts,
                                    selectedAccountId = wizardState.selectedTargetAccountId,
                                    pendingSandboxCount = previewState.pendingSandboxCount,
                                    statementKind = wizardState.detectedStatementKind,
                                    onStatementKindSelected = { viewModel.onStatementKindSelected(it) },
                                    onAccountSelected = { viewModel.setSelectedTargetAccount(it) },
                                    onSelectFileClick = {
                                        launchWithAutoLockSuppression(context) {
                                            filePickerLauncher.launch(statementsInitialUri)
                                        }
                                    },
                                    onOpenSandbox = { viewModel.openPersistentSandbox() },
                                    onCreateAccountClick = {
                                        inlineAccountPrefill = InlineAccountPromptState(
                                            prefillName = "",
                                            initialSubType = AccountSubType.BANK,
                                            onCreated = { newId, _ ->
                                                viewModel.setSelectedTargetAccount(newId)
                                            }
                                        )
                                    }
                                )

                                2 -> StatementColumnMappingStep(
                                    columnMapping = wizardState.columnMapping,
                                    sampleRows = wizardState.sampleRows,
                                    fileName = wizardState.selectedFileName,
                                    detectedFormat = wizardState.detectedFileFormat,
                                    onMappingUpdated = { viewModel.updateColumnMapping(it) },
                                    onSheetSelected = { viewModel.selectSheet(it) },
                                    onStatementKindSelected = { viewModel.onStatementKindSelected(it) },
                                    onToggleFlipSigns = { viewModel.onToggleFlipSigns(it) },
                                    onBackClick = { viewModel.setImportStep(1) },
                                    onDryRunClick = {
                                        wizardState.selectedFileUri?.let { uri ->
                                            viewModel.generateImportPreview(uri)
                                        }
                                    }
                                )

                                3 -> {
                                    val targetName = auxState.activeAccounts
                                        .firstOrNull { it.id == wizardState.selectedTargetAccountId }
                                        ?.name ?: "Bank"
                                    val loanAccounts = remember(auxState.liabilityAccounts) {
                                        auxState.liabilityAccounts.filter { it.subType == AccountSubType.LOAN }
                                    }
                                    StatementGuidedTriageStep(
                                        summary = previewState.triageSummary,
                                        activeStage = previewState.activeTriageStage,
                                        targetAccountName = targetName,
                                        expenseCategories = auxState.expenseCategories,
                                        incomeCategories = auxState.incomeCategories,
                                        formalLoanSummaries = auxState.formalLoanSummaries,
                                        loanAccounts = loanAccounts,
                                        onSelectStage = { viewModel.setActiveTriageStage(it) },
                                        onConfirmCharges = { selected, unselected, customId, customName, saveRule ->
                                            viewModel.confirmBankChargesStage(
                                                selected,
                                                unselected,
                                                customId,
                                                customName,
                                                saveRule
                                            )
                                        },
                                        onConfirmEmis = { selected, unselected, loanId, loanName, splitPrincipal, saveRule ->
                                            viewModel.confirmEmiStage(
                                                selected,
                                                unselected,
                                                loanId,
                                                loanName,
                                                splitPrincipal,
                                                saveRule
                                            )
                                        },
                                        onConfirmIncome = { selections, unselected, saveRule ->
                                            viewModel.confirmIncomeStage(
                                                selections,
                                                unselected,
                                                saveRule
                                            )
                                        },
                                        onConfirmUtilities = { selections, unselected, saveRule ->
                                            viewModel.confirmUtilitiesStage(
                                                selections,
                                                unselected,
                                                saveRule
                                            )
                                        },
                                        onSkipStageToSandbox = { viewModel.skipStageToSandbox(it) },
                                        onSkipAllToSandbox = { viewModel.skipAllTriageToSandbox() },
                                        onBackToMapping = {
                                            if (wizardState.isAllSandboxMode) viewModel.setImportStep(
                                                1
                                            ) else viewModel.setImportStep(
                                                2
                                            )
                                        },
                                        onCreateCategoryClick = { isExp, parentHint, onCreated ->
                                            inlineCategoryPrompt = InlineCategoryPromptState(
                                                isExp,
                                                parentHint,
                                                onCreated
                                            )
                                        },
                                        onCreateLoanAccountClick = { prefillName, onCreated ->
                                            inlineAccountPrefill = InlineAccountPromptState(
                                                prefillName = prefillName,
                                                initialSubType = AccountSubType.LOAN,
                                                allowSpecializedTypes = true,
                                                onCreated = onCreated
                                            )
                                        }
                                    )
                                }
                            }
                        }
                    }

                    if (wizardState.encryptedFileMessage != null) {
                        ConfirmationDialog(
                            title = "Password-Protected File",
                            message = wizardState.encryptedFileMessage
                                ?: "This file is encrypted. Please unlock it or export an unencrypted PDF, Excel, or CSV file.",
                            confirmButtonText = "Pick Another File",
                            onConfirm = {
                                viewModel.dismissEncryptedFilePrompt()
                                launchWithAutoLockSuppression(context) {
                                    filePickerLauncher.launch(statementsInitialUri)
                                }
                            },
                            onDismiss = { viewModel.dismissEncryptedFilePrompt() }
                        )
                    }
                }
            }
        }
    }

    inlineAccountPrefill?.let { prompt ->
        InlineAccountCreationSheet(
            initialName = prompt.prefillName,
            initialSubType = prompt.initialSubType,
            allowSpecializedTypes = prompt.allowSpecializedTypes,
            onDismiss = { inlineAccountPrefill = null },
            onAccountCreated = { name, type, subType, initialBalance, annualInterestRate ->
                inlineAccountPrefill = null
                viewModel.createAccountInline(
                    name = name,
                    type = type,
                    subType = subType,
                    initialBalance = initialBalance,
                    annualInterestRate = annualInterestRate,
                    onCreated = prompt.onCreated
                )
            }
        )
    }

    inlineCategoryPrompt?.let { prompt ->
        var catName by remember { mutableStateOf("") }
        val pool = if (prompt.isExpense) auxState.expenseCategories else auxState.incomeCategories
        val topParents = remember(pool) { pool.filter { it.parentId == null } }
        var selectedParentId by remember(prompt.initialParentName, topParents) {
            mutableStateOf(
                prompt.initialParentName?.let { hint ->
                    topParents.firstOrNull { it.name.equals(hint, ignoreCase = true) }?.id
                }
            )
        }
        MoneyManagerAlertDialog(
            onDismissRequest = { inlineCategoryPrompt = null },
            title = { Text(if (prompt.isExpense) "New Expense Category" else "New Income Category") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = catName,
                        onValueChange = { catName = it },
                        label = { Text("Category Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (topParents.isNotEmpty()) {
                        Text(
                            text = "Parent Category (Optional)",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            FilterChip(
                                selected = selectedParentId == null,
                                onClick = { selectedParentId = null },
                                label = { Text("Top-level", fontSize = 11.sp) }
                            )
                            topParents.forEach { parent ->
                                FilterChip(
                                    selected = selectedParentId == parent.id,
                                    onClick = { selectedParentId = parent.id },
                                    label = { Text(parent.name, fontSize = 11.sp) }
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val trimmed = catName.trim()
                        if (trimmed.isNotEmpty()) {
                            inlineCategoryPrompt = null
                            viewModel.createCategoryInline(
                                trimmed,
                                prompt.isExpense,
                                selectedParentId,
                                prompt.onCreated
                            )
                        }
                    },
                    enabled = catName.isNotBlank()
                ) {
                    Text("Create")
                }
            },
            dismissButton = {
                TextButton(onClick = { inlineCategoryPrompt = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (wizardState.isPasswordPromptVisible) {
        PasswordPromptDialog(
            title = "Unlock Protected PDF",
            description = "Enter the password for ${wizardState.selectedFileName.ifBlank { "this PDF" }}.",
            label = "PDF Password",
            confirmLabel = "Unlock",
            errorMessage = wizardState.passwordError,
            allowWhitespace = true,
            onConfirm = { passwordInput ->
                viewModel.submitPdfPassword(passwordInput)
            },
            onDismiss = { viewModel.dismissPasswordPrompt() }
        )
    }
}

private val WIZARD_STEPS = listOf(
    "1. Account",
    "2. Columns",
    "3. Triage",
    "4. Sandbox"
)

@Composable
private fun StepProgressHeader(currentStep: Int) {
    val finColors = MaterialTheme.financialColors
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        WIZARD_STEPS.forEachIndexed { index, label ->
            val stepNumber = index + 1
            val isCurrent = currentStep == stepNumber
            val isDone = currentStep > stepNumber

            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(
                            when {
                                isDone -> finColors.income
                                isCurrent -> finColors.walletBlue
                                else -> MaterialTheme.colorScheme.surfaceVariant
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (isDone) {
                        Icon(
                            Icons.Default.Check,
                            contentDescription = null,
                            tint = finColors.onIncome,
                            modifier = Modifier.size(16.dp)
                        )
                    } else {
                        Text(
                            text = "$stepNumber",
                            color = if (isCurrent) finColors.onWalletBlue else MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp
                        )
                    }
                }
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    fontSize = 11.sp,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 2.dp)
                )
            }
        }
    }
}
