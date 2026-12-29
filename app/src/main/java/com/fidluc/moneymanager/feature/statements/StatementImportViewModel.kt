package com.fidluc.moneymanager.feature.statements

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.fidluc.moneymanager.core.data.portability.EncryptedStatementFileException
import com.fidluc.moneymanager.core.data.portability.StatementColumnMapping
import com.fidluc.moneymanager.core.data.portability.StatementKind
import com.fidluc.moneymanager.core.data.portability.UserWorkspaceFolders
import com.fidluc.moneymanager.core.datastore.AppSettingsDataStore
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.repository.AccountRepository
import com.fidluc.moneymanager.data.repository.StatementSandboxRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

/**
 * Dedicated ViewModel for Bank Statement Ingestion & Reconciliation.
 * Anti-God Object: strictly manages 3-step CSV parsing, column mapping, and atomic double-entry commit.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class StatementImportViewModel(
    application: Application,
    private val sandboxRepository: StatementSandboxRepository,
    private val accountRepository: AccountRepository,
    private val appSettingsDataStore: AppSettingsDataStore,
    initialTargetAccountId: Long? = null,
    initialOpenSandbox: Boolean = false
) : AndroidViewModel(application) {

    private val appContext: Context get() = getApplication<Application>().applicationContext
    private val parsingDelegate = StatementParsingDelegate(appContext, sandboxRepository)
    private val triageDelegate = StatementTriageDelegate(sandboxRepository)
    private val actionsDelegate by lazy {
        StatementSandboxActionsDelegate(
            scope = viewModelScope,
            sandboxRepository = sandboxRepository,
            accountRepository = accountRepository,
            parsingDelegate = parsingDelegate,
            triageDelegate = triageDelegate,
            wizardState = _wizardState,
            isLoading = _isLoading,
            lastImportedCount = _lastImportedCount,
            userMessage = _userMessage,
            rawDescriptionMap = rawDescriptionMap,
            wizardStateProvider = { wizardUiState.value },
            previewStateProvider = { sandboxPreviewState.value },
            auxStateProvider = { triageAuxState.value }
        )
    }

    private val rawDescriptionMap = ConcurrentHashMap<String, Pair<String, String?>>()

    private val _wizardState = MutableStateFlow(
        WizardState(
            importStep = if (initialOpenSandbox) 4 else 1,
            selectedTargetAccountId = initialTargetAccountId,
            sandboxAccountFilterId = if (initialOpenSandbox) initialTargetAccountId else null,
            isAllSandboxMode = initialOpenSandbox
        )
    )
    private val _isLoading = MutableStateFlow(false)
    private val _userMessage = Channel<String>(Channel.BUFFERED)
    private val _lastImportedCount = MutableStateFlow<Int?>(null)

    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()
    val userMessage = _userMessage.receiveAsFlow()

    val statementsFolderInitialUri: StateFlow<Uri?> =
        MutableStateFlow(UserWorkspaceFolders.buildDefaultDownloadsInitialUri()).asStateFlow()

    private val triageRowsFlow = _wizardState
        .map { StagedQueryKey(it.activeBatchId, it.isAllSandboxMode) }
        .distinctUntilChanged()
        .flatMapLatest { (batchId, isAllSandbox) ->
            when {
                batchId != null -> sandboxRepository.observeTriageRows(batchId)
                isAllSandbox -> sandboxRepository.observeTriageRows(null)
                else -> flowOf(emptyList())
            }
        }

    // Always observe account-level summaries across all pending Sandbox rows so multi-bank/card pills are live
    private val sandboxSummaryFlow = _wizardState
        .map { it.importStep == 4 || it.isAllSandboxMode || it.activeBatchId != null }
        .distinctUntilChanged()
        .flatMapLatest { active ->
            if (active) sandboxRepository.observeSandboxAccountSummaries(null) else flowOf(emptyList())
        }

    private val sandboxPageKeyFlow =
        combine(_wizardState, sandboxSummaryFlow) { wizard, summaries ->
            val effectiveBatchFilter =
                if (wizard.isAllSandboxMode || wizard.sandboxAccountFilterId != null) null else wizard.activeBatchId
            val scopedSummaries = if (wizard.sandboxAccountFilterId != null) {
                summaries.filter { it.accountId == wizard.sandboxAccountFilterId }
            } else {
                summaries
            }
            val readyTotal = scopedSummaries.sumOf { it.readyCount }
            val resolvedTab = wizard.preferredSandboxTab ?: if (readyTotal > 0) {
                SandboxTab.READY_PREVIEW
            } else {
                SandboxTab.UNCATEGORIZED
            }
            val tabMode = if (resolvedTab == SandboxTab.READY_PREVIEW) 0 else 1
            val filterMode = when (wizard.activeFilter) {
                SandboxRowFilter.DUPLICATES -> 1
                SandboxRowFilter.INFLOW -> 2
                SandboxRowFilter.OUTFLOW -> 3
                else -> 0
            }
            SandboxPageQueryKey(
                batchId = if (wizard.activeBatchId != null && wizard.sandboxAccountFilterId == null && !wizard.isAllSandboxMode) wizard.activeBatchId else effectiveBatchFilter,
                isAllSandbox = wizard.isAllSandboxMode || wizard.importStep == 4,
                accountFilterId = wizard.sandboxAccountFilterId,
                categoryIdFilter = if (tabMode == 0) wizard.readyCategoryFilterId else null,
                tabMode = tabMode,
                filterMode = filterMode,
                searchQuery = wizard.searchQuery,
                fetchLimit = wizard.sandboxPageLimit + 1,
                groupByCleanDescription = wizard.groupByCleanDescription
            )
        }.distinctUntilChanged()

    private val sandboxPageFlow = sandboxPageKeyFlow.flatMapLatest { key ->
        if ((key.batchId != null || key.isAllSandbox) && !(key.tabMode == 1 && key.groupByCleanDescription)) {
            sandboxRepository.observePagedSandboxRows(
                batchId = key.batchId,
                accountIdFilter = key.accountFilterId,
                categoryIdFilter = key.categoryIdFilter,
                tabMode = key.tabMode,
                filterMode = key.filterMode,
                searchQuery = key.searchQuery,
                limit = key.fetchLimit
            )
        } else {
            flowOf(emptyList())
        }
    }

    private val readyBreakdownFlow = sandboxPageKeyFlow
        .map { ReadyBreakdownKey(it.batchId, it.accountFilterId, it.isAllSandbox) }
        .distinctUntilChanged()
        .flatMapLatest { key ->
            if (key.batchId != null || key.isAllSandbox) {
                sandboxRepository.observeReadyCategoryBreakdown(
                    batchId = key.batchId,
                    accountIdFilter = key.accountFilterId
                )
            } else {
                flowOf(emptyList())
            }
        }

    private val uncategorizedGroupsFlow = sandboxPageKeyFlow.flatMapLatest { key ->
        if ((key.batchId != null || key.isAllSandbox) && key.tabMode == 1 && key.groupByCleanDescription) {
            sandboxRepository.observeUncategorizedForGrouping(
                batchId = key.batchId,
                accountIdFilter = key.accountFilterId,
                filterMode = key.filterMode,
                searchQuery = key.searchQuery
            ).map { rows -> buildSandboxDescriptionGroups(rows) }
                .flowOn(Dispatchers.Default)
        } else {
            flowOf(emptyList())
        }
    }

    private val stagedPreviewFlow = combine(
        triageRowsFlow,
        sandboxSummaryFlow,
        sandboxPageFlow,
        readyBreakdownFlow,
        uncategorizedGroupsFlow
    ) { triageRows, summaries, pagedRows, breakdown, groups ->
        SandboxDataStreams(
            triageRows = triageRows,
            accountSummaries = summaries,
            rawPagedRows = pagedRows,
            readyBreakdown = breakdown,
            uncategorizedGroups = groups
        )
    }

    private val sandboxAuxFlow = combine(
        sandboxRepository.observeActiveCapitalAssets(),
        sandboxRepository.observeFormalLoanSummaries(),
        sandboxRepository.observeMerchantRules()
    ) { capitalAssets, loanSummaries, merchantRules ->
        SandboxAuxStreams(
            capitalAssets = capitalAssets,
            loanSummaries = loanSummaries,
            merchantRules = merchantRules
        )
    }

    val triageAuxState: StateFlow<StatementTriageAuxUiState> = combine(
        accountRepository.observeAllActiveAccounts(),
        sandboxAuxFlow
    ) { accounts, aux ->
        buildTriageAuxUiState(
            accounts = accounts,
            capitalAssets = aux.capitalAssets,
            loanSummaries = aux.loanSummaries,
            merchantRules = aux.merchantRules
        )
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = StatementTriageAuxUiState()
    )

    val wizardUiState: StateFlow<StatementWizardUiState> = combine(
        _wizardState,
        triageAuxState,
        accountRepository.observeAccountBalances(),
        appSettingsDataStore.currencySymbolFlow,
        _lastImportedCount
    ) { wizard, aux, balances, currency, lastImportedCount ->
        buildWizardUiState(
            wizard = wizard,
            aux = aux,
            balances = balances,
            currency = currency,
            lastImportedCount = lastImportedCount
        )
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = StatementWizardUiState(selectedTargetAccountId = initialTargetAccountId)
    )

    val sandboxPreviewState: StateFlow<StatementSandboxPreviewUiState> = combine(
        _wizardState,
        triageAuxState,
        sandboxRepository.observePendingSandboxCount(),
        stagedPreviewFlow
    ) { wizard, aux, pendingCount, stagedData ->
        buildSandboxPreviewUiState(
            wizard = wizard,
            aux = aux,
            pendingCount = pendingCount,
            stagedData = stagedData,
            parsingDelegate = parsingDelegate,
            triageDelegate = triageDelegate,
            rawDescriptionMap = rawDescriptionMap
        )
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = StatementSandboxPreviewUiState()
    )

    init {
        viewModelScope.launch {
            appSettingsDataStore.statementLedgerTitleModeFlow.collect { modeName ->
                val mode = StatementSandboxRepository.LedgerTitleMode.entries
                    .firstOrNull { it.name == modeName }
                    ?: StatementSandboxRepository.LedgerTitleMode.MERCHANT_AND_CATEGORY
                _wizardState.update { it.copy(ledgerTitleMode = mode) }
            }
        }
        viewModelScope.launch {
            appSettingsDataStore.statementIncludeRawClassifiedFlow.collect { enabled ->
                _wizardState.update { it.copy(includeRawInNotesForClassified = enabled) }
            }
        }
        viewModelScope.launch {
            appSettingsDataStore.statementIncludeRawUncategorizedFlow.collect { enabled ->
                _wizardState.update { it.copy(includeRawInNotesForUncategorized = enabled) }
            }
        }
    }

    fun setSelectedTargetAccount(accountId: Long) {
        val selectedAcc = triageAuxState.value.activeAccounts.firstOrNull { it.id == accountId }
        val autoKind = if (selectedAcc?.subType == AccountSubType.CREDIT_CARD) {
            StatementKind.CREDIT_CARD
        } else {
            StatementKind.BANK
        }
        _wizardState.update { state ->
            state.copy(
                selectedTargetAccountId = accountId,
                columnMapping = state.columnMapping.copy(statementKind = autoKind),
                isStatementKindOverridden = false
            )
        }
    }

    fun setSelectedFallbackCategory(categoryId: Long) {
        _wizardState.update { it.copy(selectedFallbackCategoryId = categoryId) }
    }

    fun openPersistentSandbox() {
        _wizardState.update {
            it.copy(
                importStep = 4,
                activeBatchId = null,
                isAllSandboxMode = true,
                sandboxAccountFilterId = null,
                preferredSandboxTab = null,
                sandboxPageLimit = 60,
                activeSubScreen = SandboxSubScreen.WIZARD,
                selectedFileName = "All Pending Sandbox Items"
            )
        }
    }

    fun selectSandboxAccountFilter(accountId: Long?) {
        _wizardState.update {
            it.copy(
                sandboxAccountFilterId = accountId,
                readyCategoryFilterId = null,
                sandboxPageLimit = 60,
                isMultiSelectMode = false,
                selectedStagedIds = emptySet()
            )
        }
    }

    fun selectSandboxTab(tab: SandboxTab) {
        _wizardState.update {
            it.copy(
                preferredSandboxTab = tab,
                sandboxPageLimit = 60,
                activeFilter = SandboxRowFilter.ALL,
                isMultiSelectMode = false,
                selectedStagedIds = emptySet()
            )
        }
    }

    fun loadMoreSandboxRows() {
        _wizardState.update { it.copy(sandboxPageLimit = it.sandboxPageLimit + 60) }
    }

    fun setLedgerTitleMode(mode: StatementSandboxRepository.LedgerTitleMode) {
        _wizardState.update { it.copy(ledgerTitleMode = mode) }
        viewModelScope.launch {
            appSettingsDataStore.setStatementLedgerTitleMode(mode.name)
        }
    }

    fun toggleIncludeRawInNotesDefault(isClassifiedTab: Boolean) {
        var nextValue = true
        _wizardState.update { state ->
            if (isClassifiedTab) {
                nextValue = !state.includeRawInNotesForClassified
                state.copy(includeRawInNotesForClassified = nextValue)
            } else {
                nextValue = !state.includeRawInNotesForUncategorized
                state.copy(includeRawInNotesForUncategorized = nextValue)
            }
        }
        viewModelScope.launch {
            if (isClassifiedTab) {
                appSettingsDataStore.setStatementIncludeRawClassified(nextValue)
            } else {
                appSettingsDataStore.setStatementIncludeRawUncategorized(nextValue)
            }
        }
    }

    fun attachDuplicateMetadataToExisting(stagedId: Long) {
        val state = _wizardState.value
        val activeTab = sandboxPreviewState.value.activeSandboxTab
        val allowRawNarration = if (activeTab == SandboxTab.READY_PREVIEW) {
            state.includeRawInNotesForClassified
        } else {
            state.includeRawInNotesForUncategorized
        }
        viewModelScope.launch {
            val ok = sandboxRepository.attachMetadataToMatchedLedgerRow(
                stagedId = stagedId,
                allowRawNarration = allowRawNarration
            )
            _userMessage.trySend(
                if (ok) "Attached ref & narration to existing transaction."
                else "Could not attach metadata to matched transaction."
            )
        }
    }

    fun openRulesScreen() {
        _wizardState.update { it.copy(activeSubScreen = SandboxSubScreen.RULES_MANAGER) }
    }

    fun openClassifierScreen(target: SandboxClassificationTarget) {
        _wizardState.update {
            it.copy(
                activeSubScreen = SandboxSubScreen.CLASSIFY_ITEM,
                classificationTarget = target
            )
        }
    }

    fun closeSubScreen() {
        _wizardState.update {
            it.copy(
                activeSubScreen = SandboxSubScreen.WIZARD,
                classificationTarget = null
            )
        }
    }

    fun toggleStagedRowIncluded(stagedId: Long, currentlySelected: Boolean) {
        if (stagedId <= 0L) return
        viewModelScope.launch {
            sandboxRepository.toggleStagedRowSelection(stagedId, !currentlySelected)
        }
    }

    fun setActiveTriageStage(stage: TriageStage) {
        _wizardState.update { it.copy(activeTriageStage = stage) }
    }

    fun skipAllTriageToSandbox() {
        _wizardState.update { it.copy(importStep = 4) }
    }

    fun reopenGuidedTriage() {
        _wizardState.update { state ->
            val firstStage =
                sandboxPreviewState.value.triageSummary.availableStages.firstOrNull()
                    ?: TriageStage.CHARGES
            state.copy(importStep = 3, activeTriageStage = firstStage)
        }
    }

    fun skipStageToSandbox(stage: TriageStage) = actionsDelegate.skipStageToSandbox(stage)

    fun confirmBankChargesStage(
        selectedRows: List<com.fidluc.moneymanager.core.data.portability.ParsedStatementRow>,
        unselectedRows: List<com.fidluc.moneymanager.core.data.portability.ParsedStatementRow>,
        customCategoryId: Long?,
        customCategoryName: String,
        saveRule: Boolean
    ) = actionsDelegate.confirmBankChargesStage(
        selectedRows,
        unselectedRows,
        customCategoryId,
        customCategoryName,
        saveRule
    )

    fun confirmEmiStage(
        selectedRows: List<com.fidluc.moneymanager.core.data.portability.ParsedStatementRow>,
        unselectedRows: List<com.fidluc.moneymanager.core.data.portability.ParsedStatementRow>,
        loanAccountId: Long,
        loanAccountName: String,
        splitLoanPrincipal: Boolean,
        saveRule: Boolean
    ) = actionsDelegate.confirmEmiStage(
        selectedRows,
        unselectedRows,
        loanAccountId,
        loanAccountName,
        splitLoanPrincipal,
        saveRule
    )

    fun confirmIncomeStage(
        selections: List<IncomeStageConfirmInput>,
        unselectedRows: List<com.fidluc.moneymanager.core.data.portability.ParsedStatementRow>,
        saveRule: Boolean
    ) = actionsDelegate.confirmIncomeStage(selections, unselectedRows, saveRule)

    fun confirmUtilitiesStage(
        selections: List<UtilityStageConfirmInput>,
        unselectedRows: List<com.fidluc.moneymanager.core.data.portability.ParsedStatementRow>,
        saveRule: Boolean
    ) = actionsDelegate.confirmUtilitiesStage(selections, unselectedRows, saveRule)

    fun toggleUncategorizedFilter() {
        _wizardState.update { it.copy(showUncategorizedOnly = !it.showUncategorizedOnly) }
    }

    fun toggleUseRawDescriptions() {
        _wizardState.update { it.copy(useRawDescriptions = !it.useRawDescriptions) }
    }

    fun setSearchQuery(query: String) {
        _wizardState.update { it.copy(searchQuery = query) }
    }

    fun setSandboxFilter(filter: SandboxRowFilter) {
        _wizardState.update {
            it.copy(
                activeFilter = filter,
                showUncategorizedOnly = filter == SandboxRowFilter.UNCATEGORIZED
            )
        }
    }

    fun toggleAdvancedOptions() {
        _wizardState.update { it.copy(advancedOptionsEnabled = !it.advancedOptionsEnabled) }
    }

    fun toggleMultiSelectMode() {
        _wizardState.update { state ->
            val next = !state.isMultiSelectMode
            state.copy(
                isMultiSelectMode = next,
                selectedStagedIds = if (next) state.selectedStagedIds else emptySet()
            )
        }
    }

    fun toggleBulkRowSelection(stagedId: Long) {
        if (stagedId <= 0L) return
        _wizardState.update { state ->
            val next = if (stagedId in state.selectedStagedIds) {
                state.selectedStagedIds - stagedId
            } else {
                state.selectedStagedIds + stagedId
            }
            state.copy(isMultiSelectMode = true, selectedStagedIds = next)
        }
    }

    fun toggleBulkGroupSelection(stagedIds: List<Long>) {
        val validIds = stagedIds.filter { it > 0L }
        if (validIds.isEmpty()) return
        _wizardState.update { state ->
            val allSelected = validIds.all { it in state.selectedStagedIds }
            val next = if (allSelected) {
                state.selectedStagedIds - validIds.toSet()
            } else {
                state.selectedStagedIds + validIds
            }
            state.copy(isMultiSelectMode = true, selectedStagedIds = next)
        }
    }

    fun selectAllVisibleRows(stagedIds: List<Long>) {
        val validIds = stagedIds.filter { it > 0L }
        _wizardState.update {
            it.copy(
                isMultiSelectMode = true,
                selectedStagedIds = validIds.toSet()
            )
        }
    }

    fun clearBulkSelection() {
        _wizardState.update { it.copy(isMultiSelectMode = false, selectedStagedIds = emptySet()) }
    }

    fun updateClosingBalanceInput(value: String) {
        _wizardState.update { it.copy(statementClosingBalanceInput = value) }
    }

    fun applyClassification(
        stagedIds: List<Long>,
        categoryId: Long?,
        categoryName: String,
        linkedAssetId: Long? = null,
        keywordPattern: String? = null,
        applyToAllMatching: Boolean = false,
        saveRule: Boolean = false,
        isExpense: Boolean = true,
        splitLoanPrincipal: Boolean = false,
        customTitle: String? = null,
        updateCustomTitle: Boolean = false,
        includeRawInNotes: Boolean = true,
        updateIncludeRaw: Boolean = false
    ) = actionsDelegate.applyClassification(
        stagedIds = stagedIds,
        categoryId = categoryId,
        categoryName = categoryName,
        linkedAssetId = linkedAssetId,
        keywordPattern = keywordPattern,
        applyToAllMatching = applyToAllMatching,
        saveRule = saveRule,
        isExpense = isExpense,
        splitLoanPrincipal = splitLoanPrincipal,
        customTitle = customTitle,
        updateCustomTitle = updateCustomTitle,
        includeRawInNotes = includeRawInNotes,
        updateIncludeRaw = updateIncludeRaw
    )

    fun selectReadyCategoryFilter(categoryId: Long?) {
        _wizardState.update { state ->
            val next =
                if (categoryId != null && state.readyCategoryFilterId == categoryId) null else categoryId
            state.copy(
                readyCategoryFilterId = next,
                sandboxPageLimit = 60,
                selectedStagedIds = emptySet()
            )
        }
    }

    fun toggleGroupByCleanDescription() {
        _wizardState.update { state ->
            state.copy(
                groupByCleanDescription = !state.groupByCleanDescription,
                isMultiSelectMode = false,
                selectedStagedIds = emptySet()
            )
        }
    }

    fun unclassifyStagedRows(stagedIds: List<Long>) =
        actionsDelegate.unclassifyStagedRows(stagedIds)

    fun capitalizeStagedRowAsAsset(stagedId: Long, assetName: String, purchaseDate: Long) =
        actionsDelegate.capitalizeStagedRowAsAsset(stagedId, assetName, purchaseDate)

    fun discardStagedRows(stagedIds: List<Long>) = actionsDelegate.discardStagedRows(stagedIds)

    fun rerunAutoMatch(overrideWithLearnedRules: Boolean = false) =
        actionsDelegate.rerunAutoMatch(overrideWithLearnedRules)

    fun recheckSandboxDuplicates() = actionsDelegate.recheckSandboxDuplicates()

    fun saveAndApplyCustomRule(
        pattern: String,
        categoryId: Long,
        isExpense: Boolean,
        applyToBothDirections: Boolean = false
    ) = actionsDelegate.saveAndApplyCustomRule(
        pattern,
        categoryId,
        isExpense,
        applyToBothDirections
    )

    fun deleteMerchantRule(ruleId: Long) = actionsDelegate.deleteMerchantRule(ruleId)

    fun overrideRowCategory(rowIndex: Int, categoryId: Long?, categoryName: String) =
        actionsDelegate.overrideRowCategory(rowIndex, categoryId, categoryName)

    fun toggleRowIncluded(rowIndex: Int) = actionsDelegate.toggleRowIncluded(rowIndex)

    fun overrideGroupCategory(
        pattern: String,
        categoryId: Long?,
        categoryName: String,
        isExpense: Boolean
    ) = actionsDelegate.overrideGroupCategory(pattern, categoryId, categoryName, isExpense)

    fun removeAllDuplicatesFromSandbox() = actionsDelegate.removeAllDuplicatesFromSandbox()

    fun updateColumnMapping(mapping: StatementColumnMapping) {
        _wizardState.update { it.copy(columnMapping = mapping, errorMessage = null) }
    }

    fun setImportStep(step: Int) {
        _wizardState.update { it.copy(importStep = step, errorMessage = null) }
    }

    fun dismissError() {
        _wizardState.update { it.copy(errorMessage = null) }
    }

    fun dismissEncryptedFilePrompt() {
        _wizardState.update { it.copy(encryptedFileMessage = null) }
    }

    fun dismissPasswordPrompt() {
        _wizardState.update { it.copy(isPasswordPromptVisible = false, passwordError = null) }
    }

    fun submitPdfPassword(password: String) {
        val uri = _wizardState.value.selectedFileUri ?: return
        val step = _wizardState.value.importStep
        _wizardState.update {
            it.copy(
                pdfPassword = password,
                isPasswordPromptVisible = false,
                passwordError = null
            )
        }
        if (step == 2) {
            generateImportPreview(uri)
        } else {
            onStatementFileSelected(uri, password = password)
        }
    }

    /**
     * Inspects the selected bank statement file (CSV, Excel, or digital PDF) to auto-detect
     * header columns and format via streaming readers.
     */
    fun onStatementFileSelected(uri: Uri, password: String? = null) {
        if (!_isLoading.compareAndSet(expect = false, update = true)) return
        _wizardState.update { it.copy(errorMessage = null) }
        viewModelScope.launch(Dispatchers.IO) {
            val displayName = parsingDelegate.resolveDisplayName(uri)
            try {
                val auxSnapshot = triageAuxState.value
                val wizardSnapshot = wizardUiState.value
                val wizard = _wizardState.value
                val result = parsingDelegate.inspectFile(
                    uri = uri,
                    password = password,
                    activeAccounts = auxSnapshot.activeAccounts,
                    selectedTargetAccountId = wizard.selectedTargetAccountId
                        ?: wizardSnapshot.selectedTargetAccountId,
                    isStatementKindOverridden = wizard.isStatementKindOverridden,
                    currentKind = wizard.columnMapping.statementKind
                )
                when (result) {
                    StatementInspectResult.EmptyTable -> {
                        _wizardState.update {
                            it.copy(
                                errorMessage = "No readable table rows found. For PDFs, please use a digital (text-based) PDF, Excel, or CSV."
                            )
                        }
                    }

                    is StatementInspectResult.Success -> {
                        _wizardState.update {
                            it.copy(
                                selectedFileUri = uri,
                                selectedFileName = result.displayName,
                                detectedFileFormat = result.formatLabel,
                                sampleRows = result.sampleRows,
                                columnMapping = result.effectiveMapping,
                                selectedTargetAccountId = result.autoTargetAccountId,
                                importStep = 2,
                                encryptedFileMessage = null,
                                pdfPassword = password,
                                isPasswordPromptVisible = false,
                                passwordError = null
                            )
                        }
                    }
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: EncryptedStatementFileException) {
                if (displayName.endsWith(".pdf", ignoreCase = true)) {
                    _wizardState.update {
                        it.copy(
                            selectedFileUri = uri,
                            selectedFileName = displayName,
                            isPasswordPromptVisible = true,
                            passwordError = if (password != null) "Incorrect password. Please try again." else null
                        )
                    }
                } else {
                    _wizardState.update { it.copy(encryptedFileMessage = e.message) }
                }
            } catch (e: Exception) {
                _wizardState.update {
                    it.copy(
                        errorMessage = "Failed to inspect statement: ${e.localizedMessage ?: "Unknown error"}"
                    )
                }
            } finally {
                _isLoading.value = false
            }
        }
    }

    fun onStatementKindSelected(kind: StatementKind) {
        _wizardState.update { state ->
            state.copy(
                columnMapping = state.columnMapping.copy(statementKind = kind),
                isStatementKindOverridden = true
            )
        }
    }

    fun onToggleFlipSigns(flip: Boolean) {
        _wizardState.update { state ->
            state.copy(
                columnMapping = state.columnMapping.copy(flipSigns = flip)
            )
        }
    }

    /**
     * Switches the active sheet in a multi-sheet Excel workbook and immediately re-runs
     * header & column auto-detection for that sheet.
     */
    fun selectSheet(sheetIndex: Int) {
        val uri = _wizardState.value.selectedFileUri ?: return
        if (!_isLoading.compareAndSet(expect = false, update = true)) return
        _wizardState.update { it.copy(errorMessage = null) }
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val (mapping, sampleRows) = parsingDelegate.detectSheet(uri, sheetIndex)
                _wizardState.update {
                    val mergedMapping = mapping.copy(
                        statementKind = if (it.isStatementKindOverridden) {
                            it.columnMapping.statementKind
                        } else {
                            mapping.statementKind
                        },
                        flipSigns = it.columnMapping.flipSigns
                    )
                    it.copy(
                        sampleRows = sampleRows,
                        columnMapping = mergedMapping
                    )
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                _wizardState.update {
                    it.copy(
                        errorMessage = "Failed to switch sheet: ${e.localizedMessage ?: "Unknown error"}"
                    )
                }
            } finally {
                _isLoading.value = false
            }
        }
    }

    /**
     * Performs a streaming dry-run parse on the statement file to compute preview metrics and deduplicate.
     */
    fun generateImportPreview(uri: Uri) {
        if (!_isLoading.compareAndSet(expect = false, update = true)) return
        _wizardState.update { it.copy(errorMessage = null) }
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val result = parsingDelegate.parseAndStage(
                    uri = uri,
                    wizard = wizardUiState.value,
                    aux = triageAuxState.value,
                    pdfPassword = _wizardState.value.pdfPassword,
                    rawDescriptionMap = rawDescriptionMap
                )
                when (result) {
                    StatementStageResult.EmptyRows -> {
                        _wizardState.update {
                            it.copy(
                                errorMessage = "No transaction rows matched your mapping. Check Header Row or Column selection."
                            )
                        }
                    }

                    is StatementStageResult.Success -> {
                        _wizardState.update { state ->
                            state.copy(
                                activeBatchId = result.batchId,
                                importPreview = result.preview,
                                sandboxAccountFilterId = wizardUiState.value.selectedTargetAccountId,
                                preferredSandboxTab = null,
                                sandboxPageLimit = 60,
                                activeSubScreen = SandboxSubScreen.WIZARD,
                                activeTriageStage = TriageStage.CHARGES,
                                importStep = if (result.hasTriageItems) 3 else 4,
                                pdfPassword = null
                            )
                        }
                    }
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: EncryptedStatementFileException) {
                if (_wizardState.value.selectedFileName.endsWith(".pdf", ignoreCase = true)) {
                    _wizardState.update {
                        it.copy(
                            isPasswordPromptVisible = true,
                            passwordError = if (it.pdfPassword != null) "Incorrect password. Please try again." else null
                        )
                    }
                } else {
                    _wizardState.update { it.copy(encryptedFileMessage = e.message) }
                }
            } catch (e: Exception) {
                _wizardState.update {
                    it.copy(errorMessage = "Parsing failed: ${e.localizedMessage ?: "Check format"}")
                }
            } finally {
                _isLoading.value = false
            }
        }
    }

    fun commitCategorizedOnly() = commitImportedTransactions(onlyCategorized = true)

    fun commitAllSelected() = commitImportedTransactions(onlyCategorized = false)

    fun commitImportedTransactions(onlyCategorized: Boolean = false) =
        actionsDelegate.commitImportedTransactions(onlyCategorized)

    fun resetSandbox() {
        actionsDelegate.resetSandbox()
    }

    override fun onCleared() {
        _wizardState.update { it.copy(pdfPassword = null) }
        rawDescriptionMap.clear()
    }

    fun createCategoryInline(
        name: String,
        isExpense: Boolean,
        parentId: Long? = null,
        onCreated: (Long, String) -> Unit
    ) = actionsDelegate.createCategoryInline(name, isExpense, parentId, onCreated)

    fun createAccountInline(
        name: String,
        type: AccountType,
        subType: AccountSubType,
        initialBalance: Double = 0.0,
        onCreated: (Long, String) -> Unit
    ) = actionsDelegate.createAccountInline(name, type, subType, initialBalance, onCreated)
}
