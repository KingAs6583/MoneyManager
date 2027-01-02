package com.fidluc.moneymanager.feature.statements

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.fidluc.moneymanager.core.data.portability.StatementColumnMapping
import com.fidluc.moneymanager.core.data.portability.StatementKind
import com.fidluc.moneymanager.core.data.portability.UserWorkspaceFolders
import com.fidluc.moneymanager.core.data.portability.WorkspaceSubfolder
import com.fidluc.moneymanager.core.datastore.AppSettingsDataStore
import com.fidluc.moneymanager.data.database.dao.SandboxAccountSummaryTuple
import com.fidluc.moneymanager.data.database.dao.SandboxCategoryBreakdownTuple
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.repository.AccountRepository
import com.fidluc.moneymanager.data.repository.StatementSandboxRepository
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.CancellationException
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
import kotlinx.coroutines.flow.shareIn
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
            subScreenState = _subScreenState,
            isLoading = _isLoading,
            lastImportedCount = _lastImportedCount,
            userMessage = _userMessage,
            rawDescriptionMap = rawDescriptionMap,
            wizardStateProvider = { wizardUiState.value },
            previewStateProvider = { sandboxPreviewState.value },
            accountSummariesProvider = { sandboxAccountSummariesState.value },
            triageSummaryProvider = { triageState.value.triageSummary },
            auxStateProvider = { triageAuxState.value }
        )
    }
    private val sessionDelegate by lazy {
        StatementImportSessionDelegate(
            scope = viewModelScope,
            parsingDelegate = parsingDelegate,
            wizardState = _wizardState,
            subScreenState = _subScreenState,
            isLoading = _isLoading,
            rawDescriptionMap = rawDescriptionMap,
            wizardStateProvider = { wizardUiState.value },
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
    private val _subScreenState = MutableStateFlow(SandboxSubScreenState())
    private val _isLoading = MutableStateFlow(false)
    private val _userMessage = Channel<String>(Channel.BUFFERED)
    private val _lastImportedCount = MutableStateFlow<Int?>(null)

    val subScreenState: StateFlow<SandboxSubScreenState> = _subScreenState.asStateFlow()
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()
    val userMessage = _userMessage.receiveAsFlow()

    val statementsFolderInitialUri: StateFlow<Uri?> =
        appSettingsDataStore.userWorkspaceTreeUriFlow
            .map { raw ->
                val treeUri = raw?.let(Uri::parse)
                if (treeUri != null) {
                    UserWorkspaceFolders.findSubfolderReadOnly(
                        context = appContext,
                        treeUri = treeUri,
                        subfolder = WorkspaceSubfolder.STATEMENTS
                    )?.uri ?: UserWorkspaceFolders.buildDefaultDownloadsInitialUri()
                } else {
                    UserWorkspaceFolders.buildDefaultDownloadsInitialUri()
                }
            }
            .flowOn(Dispatchers.IO)
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = UserWorkspaceFolders.buildDefaultDownloadsInitialUri()
            )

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
        .shareIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            replay = 1
        )

    private data class SummaryActiveKey(
        val active: Boolean,
        val startTimestamp: Long?,
        val endTimestamp: Long?
    )

    private data class ReadyBreakdownQueryKey(
        val batchId: Long?,
        val accountFilterId: Long?,
        val isAllSandbox: Boolean,
        val startTimestamp: Long?,
        val endTimestamp: Long?
    )

    private data class PageFilterInput(
        val activeBatchId: Long?,
        val isAllSandboxMode: Boolean,
        val importStep: Int,
        val sandboxAccountFilterId: Long?,
        val preferredSandboxTab: SandboxTab?,
        val readyCategoryFilterId: Long?,
        val activeFilter: SandboxRowFilter,
        val searchQuery: String,
        val sandboxPageLimit: Int,
        val groupByCleanDescription: Boolean,
        val dateRangeStartMillis: Long?,
        val dateRangeEndMillis: Long?
    )

    // Always observe account-level summaries across all pending Sandbox rows so multi-bank/card pills are live
    private val sandboxSummaryFlow = _wizardState
        .map { it.importStep == 4 || it.isAllSandboxMode || it.activeBatchId != null }
        .distinctUntilChanged()
        .flatMapLatest { active ->
            if (active) sandboxRepository.observeSandboxAccountSummaries(null) else flowOf(emptyList())
        }
        .shareIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            replay = 1
        )

    // Date-range-scoped summaries; reuses shared sandboxSummaryFlow when no date filter is active
    private val scopedSandboxSummaryFlow = _wizardState
        .map {
            SummaryActiveKey(
                active = it.importStep == 4 || it.isAllSandboxMode || it.activeBatchId != null,
                startTimestamp = it.dateRangeStartMillis,
                endTimestamp = it.dateRangeEndMillis
            )
        }
        .distinctUntilChanged()
        .flatMapLatest { key ->
            when {
                !key.active -> flowOf(emptyList())
                key.startTimestamp == null && key.endTimestamp == null -> sandboxSummaryFlow
                else -> sandboxRepository.observeSandboxAccountSummaries(
                    batchId = null,
                    startTimestamp = key.startTimestamp,
                    endTimestamp = key.endTimestamp
                )
            }
        }

    private val pageFilterInputFlow = _wizardState
        .map { wizard ->
            PageFilterInput(
                activeBatchId = wizard.activeBatchId,
                isAllSandboxMode = wizard.isAllSandboxMode,
                importStep = wizard.importStep,
                sandboxAccountFilterId = wizard.sandboxAccountFilterId,
                preferredSandboxTab = wizard.preferredSandboxTab,
                readyCategoryFilterId = wizard.readyCategoryFilterId,
                activeFilter = wizard.activeFilter,
                searchQuery = wizard.searchQuery,
                sandboxPageLimit = wizard.sandboxPageLimit,
                groupByCleanDescription = wizard.groupByCleanDescription,
                dateRangeStartMillis = wizard.dateRangeStartMillis,
                dateRangeEndMillis = wizard.dateRangeEndMillis
            )
        }
        .distinctUntilChanged()

    private val sandboxPageKeyFlow =
        combine(pageFilterInputFlow, scopedSandboxSummaryFlow) { input, summaries ->
            val scopedSummaries = if (input.sandboxAccountFilterId != null) {
                summaries.filter { it.accountId == input.sandboxAccountFilterId }
            } else {
                summaries
            }
            val readyTotal = scopedSummaries.sumOf { it.readyCount }
            val resolvedTab = input.preferredSandboxTab ?: if (readyTotal > 0) {
                SandboxTab.READY_PREVIEW
            } else {
                SandboxTab.UNCATEGORIZED
            }
            val tabMode = if (resolvedTab == SandboxTab.READY_PREVIEW) 0 else 1
            val filterMode = when (input.activeFilter) {
                SandboxRowFilter.DUPLICATES -> 1
                SandboxRowFilter.INFLOW -> 2
                SandboxRowFilter.OUTFLOW -> 3
                else -> 0
            }
            SandboxPageQueryKey(
                batchId = if (input.activeBatchId != null && input.sandboxAccountFilterId == null && !input.isAllSandboxMode) input.activeBatchId else null,
                isAllSandbox = input.isAllSandboxMode || input.importStep == 4,
                accountFilterId = input.sandboxAccountFilterId,
                categoryIdFilter = if (tabMode == 0) input.readyCategoryFilterId else null,
                tabMode = tabMode,
                filterMode = filterMode,
                searchQuery = input.searchQuery,
                fetchLimit = input.sandboxPageLimit + 1,
                groupByCleanDescription = input.groupByCleanDescription,
                startTimestamp = input.dateRangeStartMillis,
                endTimestamp = input.dateRangeEndMillis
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
                limit = key.fetchLimit,
                startTimestamp = key.startTimestamp,
                endTimestamp = key.endTimestamp
            )
        } else {
            flowOf(emptyList())
        }
    }

    private val readyBreakdownFlow = sandboxPageKeyFlow
        .map {
            ReadyBreakdownQueryKey(
                batchId = it.batchId,
                accountFilterId = it.accountFilterId,
                isAllSandbox = it.isAllSandbox,
                startTimestamp = it.startTimestamp,
                endTimestamp = it.endTimestamp
            )
        }
        .distinctUntilChanged()
        .flatMapLatest { key ->
            if (key.batchId != null || key.isAllSandbox) {
                sandboxRepository.observeReadyCategoryBreakdown(
                    batchId = key.batchId,
                    accountIdFilter = key.accountFilterId,
                    startTimestamp = key.startTimestamp,
                    endTimestamp = key.endTimestamp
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
                searchQuery = key.searchQuery,
                startTimestamp = key.startTimestamp,
                endTimestamp = key.endTimestamp
            ).map { rows -> buildSandboxDescriptionGroups(rows) }
                .flowOn(Dispatchers.Default)
        } else {
            flowOf(emptyList())
        }
    }

    private val triageWizardSliceFlow = _wizardState
        .map { wizard ->
            TriageWizardSlice(
                activeTriageStage = wizard.activeTriageStage,
                selectedTargetAccountId = wizard.selectedTargetAccountId,
                statementKind = wizard.columnMapping.statementKind
            )
        }
        .distinctUntilChanged()

    val triageAuxState: StateFlow<StatementTriageAuxUiState> = combine(
        accountRepository.observeAllActiveAccounts(),
        sandboxRepository.observeActiveCapitalAssets(),
        sandboxRepository.observeFormalLoanSummaries(),
        sandboxRepository.observeMerchantRules(),
        ::buildTriageAuxUiState
    ).flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = StatementTriageAuxUiState()
    )

    private val livePreviewFlow = combine(
        triageRowsFlow,
        triageAuxState.map { it.capitalAssets }.distinctUntilChanged(),
        _wizardState.map { it.importPreview }.distinctUntilChanged()
    ) { rows, capitalAssets, fallbackPreview ->
        resolveLivePreview(
            triageRows = rows,
            capitalAssets = capitalAssets,
            fallbackPreview = fallbackPreview,
            parsingDelegate = parsingDelegate,
            rawDescriptionMap = rawDescriptionMap
        )
    }.flowOn(Dispatchers.Default).shareIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        replay = 1
    )

    private val previewWizardSliceFlow = _wizardState
        .map { wizard ->
            SandboxPreviewWizardSlice(
                sandboxAccountFilterId = wizard.sandboxAccountFilterId,
                preferredSandboxTab = wizard.preferredSandboxTab,
                sandboxPageLimit = wizard.sandboxPageLimit
            )
        }
        .distinctUntilChanged()

    val sandboxAccountSummariesState: StateFlow<ImmutableList<SandboxAccountSummaryTuple>> =
        sandboxSummaryFlow
            .map { it.toImmutableList() }
            .flowOn(Dispatchers.Default)
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = persistentListOf()
            )

    val triageState: StateFlow<StatementTriageUiState> = combine(
        livePreviewFlow,
        triageAuxState,
        triageWizardSliceFlow
    ) { livePreview, aux, slice ->
        buildTriageUiState(
            livePreview = livePreview,
            aux = aux,
            slice = slice,
            triageDelegate = triageDelegate
        )
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = StatementTriageUiState()
    )

    val readyCategoryBreakdownState: StateFlow<ImmutableList<SandboxCategoryBreakdownTuple>> =
        readyBreakdownFlow
            .map { it.toImmutableList() }
            .flowOn(Dispatchers.Default)
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = persistentListOf()
            )

    val uncategorizedGroupsState: StateFlow<ImmutableList<SandboxDescriptionGroup>> =
        uncategorizedGroupsFlow
            .map { it.toImmutableList() }
            .flowOn(Dispatchers.Default)
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = persistentListOf()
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
        previewWizardSliceFlow,
        sandboxRepository.observePendingSandboxCount(),
        livePreviewFlow,
        scopedSandboxSummaryFlow,
        sandboxPageFlow,
        ::buildSandboxPreviewUiState
    ).flowOn(Dispatchers.Default).stateIn(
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
                selectedFileName = "All Pending Sandbox Items"
            )
        }
        _subScreenState.update {
            it.copy(
                activeSubScreen = SandboxSubScreen.WIZARD,
                classificationTarget = null,
                editingRule = null,
                ruleEditorSessionId = it.ruleEditorSessionId + 1L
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
            try {
                val ok = sandboxRepository.attachMetadataToMatchedLedgerRow(
                    stagedId = stagedId,
                    allowRawNarration = allowRawNarration
                )
                _userMessage.trySend(
                    if (ok) "Attached ref & narration to existing transaction."
                    else "Could not attach metadata to matched transaction."
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _userMessage.trySend(e.message ?: "Failed to attach metadata.")
            }
        }
    }

    fun openRulesScreen() {
        _subScreenState.update {
            it.copy(
                activeSubScreen = SandboxSubScreen.RULES_MANAGER,
                editingRule = null,
                ruleEditorSessionId = it.ruleEditorSessionId + 1L
            )
        }
    }

    fun openRuleEditor(rule: com.fidluc.moneymanager.data.database.entity.MerchantRuleEntity? = null) {
        _subScreenState.update {
            it.copy(
                activeSubScreen = SandboxSubScreen.RULE_EDITOR,
                editingRule = rule,
                ruleEditorSessionId = it.ruleEditorSessionId + 1L
            )
        }
    }

    fun closeRuleEditor() {
        _subScreenState.update {
            it.copy(
                activeSubScreen = SandboxSubScreen.RULES_MANAGER,
                editingRule = null,
                ruleEditorSessionId = it.ruleEditorSessionId + 1L
            )
        }
    }

    fun openClassifierScreen(target: SandboxClassificationTarget) {
        _subScreenState.update {
            it.copy(
                activeSubScreen = SandboxSubScreen.CLASSIFY_ITEM,
                classificationTarget = target
            )
        }
    }

    fun closeSubScreen() {
        _subScreenState.update {
            it.copy(
                activeSubScreen = SandboxSubScreen.WIZARD,
                classificationTarget = null,
                editingRule = null,
                ruleEditorSessionId = it.ruleEditorSessionId + 1L
            )
        }
    }

    fun toggleStagedRowIncluded(stagedId: Long, currentlySelected: Boolean) {
        if (stagedId <= 0L) return
        viewModelScope.launch {
            try {
                sandboxRepository.toggleStagedRowSelection(stagedId, !currentlySelected)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _userMessage.trySend(e.message ?: "Failed to update row selection.")
            }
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
                triageState.value.triageSummary.availableStages.firstOrNull()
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

    fun setDateRangeFilter(startMillis: Long?, endMillis: Long?) {
        _wizardState.update {
            it.copy(
                dateRangeStartMillis = startMillis,
                dateRangeEndMillis = endMillis,
                sandboxPageLimit = 60,
                selectedStagedIds = emptySet()
            )
        }
    }

    fun clearDateRangeFilter() {
        _wizardState.update {
            it.copy(
                dateRangeStartMillis = null,
                dateRangeEndMillis = null,
                sandboxPageLimit = 60,
                selectedStagedIds = emptySet()
            )
        }
    }

    fun toggleAdvancedOptions() {
        _wizardState.update { it.copy(advancedOptionsEnabled = !it.advancedOptionsEnabled) }
    }

    fun toggleShowImportOptions() {
        _wizardState.update { it.copy(showImportOptions = !it.showImportOptions) }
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
            state.copy(isMultiSelectMode = next.isNotEmpty(), selectedStagedIds = next)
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
            state.copy(isMultiSelectMode = next.isNotEmpty(), selectedStagedIds = next)
        }
    }

    fun selectAllVisibleRows(stagedIds: List<Long>) {
        val validIds = stagedIds.filter { it > 0L }.toSet()
        _wizardState.update {
            it.copy(
                isMultiSelectMode = validIds.isNotEmpty(),
                selectedStagedIds = validIds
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
        applyToBothDirections: Boolean = false,
        reapplyToSandbox: Boolean = true,
        returnToRulesManager: Boolean = false
    ) = actionsDelegate.saveAndApplyCustomRule(
        pattern = pattern,
        categoryId = categoryId,
        isExpense = isExpense,
        applyToBothDirections = applyToBothDirections,
        reapplyToSandbox = reapplyToSandbox,
        returnToRulesManager = returnToRulesManager
    )

    fun updateAndApplyCustomRule(
        ruleId: Long,
        pattern: String,
        categoryId: Long,
        isExpense: Boolean,
        reapplyToSandbox: Boolean = true,
        returnToRulesManager: Boolean = true
    ) = actionsDelegate.updateAndApplyCustomRule(
        ruleId = ruleId,
        pattern = pattern,
        categoryId = categoryId,
        isExpense = isExpense,
        reapplyToSandbox = reapplyToSandbox,
        returnToRulesManager = returnToRulesManager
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
        _wizardState.update {
            it.copy(
                pdfPassword = null,
                isPasswordPromptVisible = false,
                passwordError = null
            )
        }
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
    fun onStatementFileSelected(uri: Uri, password: String? = null) =
        sessionDelegate.onStatementFileSelected(uri, password)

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
    fun selectSheet(sheetIndex: Int) = sessionDelegate.selectSheet(sheetIndex)

    /**
     * Performs a streaming dry-run parse on the statement file to compute preview metrics and deduplicate.
     */
    fun generateImportPreview(uri: Uri) = sessionDelegate.generateImportPreview(uri)

    fun commitCategorizedOnly() {
        val selectedIds = _wizardState.value.selectedStagedIds.takeIf { it.isNotEmpty() }
        actionsDelegate.commitImportedTransactions(
            onlyCategorized = true,
            selectedStagedIds = selectedIds
        )
    }

    fun commitUncategorizedOnly() {
        val selectedIds = _wizardState.value.selectedStagedIds.takeIf { it.isNotEmpty() }
        actionsDelegate.commitImportedTransactions(
            onlyCategorized = false,
            onlyUncategorized = true,
            selectedStagedIds = selectedIds
        )
    }

    fun commitAllSelected() = commitImportedTransactions(onlyCategorized = false)

    fun commitImportedTransactions(
        onlyCategorized: Boolean = false,
        selectedStagedIds: Set<Long>? = null
    ) = actionsDelegate.commitImportedTransactions(
        onlyCategorized = onlyCategorized,
        selectedStagedIds = selectedStagedIds
    )

    fun resetSandbox(uncategorizedOnly: Boolean = false, clearAllAccounts: Boolean = false) {
        actionsDelegate.resetSandbox(
            uncategorizedOnly = uncategorizedOnly,
            clearAllAccounts = clearAllAccounts
        )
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
        annualInterestRate: Double = 0.0,
        onCreated: (Long, String) -> Unit
    ) = actionsDelegate.createAccountInline(
        name = name,
        type = type,
        subType = subType,
        initialBalance = initialBalance,
        annualInterestRate = annualInterestRate,
        onCreated = onCreated
    )
}
