package com.fidluc.moneymanager.feature.statements

import android.app.Application
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.fidluc.moneymanager.core.data.portability.BankStatementParser
import com.fidluc.moneymanager.core.data.portability.EncryptedStatementFileException
import com.fidluc.moneymanager.core.data.portability.ParsedStatementRow
import com.fidluc.moneymanager.core.data.portability.StatementCategoryMatcher
import com.fidluc.moneymanager.core.data.portability.StatementColumnMapping
import com.fidluc.moneymanager.core.data.portability.StatementImportPreview
import com.fidluc.moneymanager.core.data.portability.StatementKind
import com.fidluc.moneymanager.core.data.portability.UserWorkspaceFolders
import com.fidluc.moneymanager.core.data.portability.WorkspaceSubfolder
import com.fidluc.moneymanager.core.datastore.AppSettingsDataStore
import com.fidluc.moneymanager.data.database.entity.StagedDuplicateStatus
import com.fidluc.moneymanager.data.database.entity.StagedTransactionEntity
import com.fidluc.moneymanager.data.database.entity.isInternalSecurityAccount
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
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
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
    appSettingsDataStore: AppSettingsDataStore,
    initialTargetAccountId: Long? = null,
    initialOpenSandbox: Boolean = false
) : AndroidViewModel(application) {

    private val appContext: Context get() = getApplication<Application>().applicationContext

    private data class WizardState(
        val importStep: Int = 1,
        val selectedFileUri: Uri? = null,
        val selectedTargetAccountId: Long? = null,
        val selectedFallbackCategoryId: Long? = null,
        val selectedFallbackIncomeCategoryId: Long? = null,
        val columnMapping: StatementColumnMapping = StatementColumnMapping(),
        val sampleRows: List<List<String>> = emptyList(),
        val importPreview: StatementImportPreview? = null,
        val encryptedFileMessage: String? = null,
        val activeBatchId: Long? = null,
        val selectedFileName: String = "",
        val detectedFileFormat: String = "",
        val showUncategorizedOnly: Boolean = false,
        val isAllSandboxMode: Boolean = false,
        val isStatementKindOverridden: Boolean = false,
        val useRawDescriptions: Boolean = false,
        val pdfPassword: String? = null,
        val isPasswordPromptVisible: Boolean = false,
        val passwordError: String? = null,
        val errorMessage: String? = null
    )

    private val rawDescriptionMap = ConcurrentHashMap<String, Pair<String, String?>>()

    private val _wizardState = MutableStateFlow(
        WizardState(
            importStep = if (initialOpenSandbox) 3 else 1,
            selectedTargetAccountId = initialTargetAccountId,
            isAllSandboxMode = initialOpenSandbox
        )
    )
    private val _isLoading = MutableStateFlow(false)
    private val _userMessage = Channel<String>(Channel.BUFFERED)
    private val _lastImportedCount = MutableStateFlow<Int?>(null)

    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()
    val userMessage = _userMessage.receiveAsFlow()

    val statementsFolderInitialUri: StateFlow<Uri?> = appSettingsDataStore.userWorkspaceTreeUriFlow
        .map { raw ->
            UserWorkspaceFolders.resolveSubfolderUri(
                context = appContext,
                treeUri = raw?.let(Uri::parse),
                subfolder = WorkspaceSubfolder.STATEMENTS
            )
        }
        .flowOn(Dispatchers.IO)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = null
        )

    private val stagedPreviewFlow = _wizardState
        .map { it.activeBatchId to it.isAllSandboxMode }
        .flatMapLatest { (batchId, isAllSandbox) ->
            when {
                batchId != null -> sandboxRepository.observeStagedRows(batchId)
                isAllSandbox -> sandboxRepository.observeAllPendingStagedRows()
                else -> flowOf(emptyList())
            }
        }

    private val loadingAndPendingCountFlow = combine(
        _isLoading,
        sandboxRepository.observePendingSandboxCount()
    ) { loading, pendingCount -> loading to pendingCount }

    val uiState: StateFlow<StatementImportUiState> = combine(
        _wizardState,
        accountRepository.observeAllActiveAccounts(),
        appSettingsDataStore.currencySymbolFlow,
        loadingAndPendingCountFlow,
        stagedPreviewFlow
    ) { wizard, accounts, currency, (loading, pendingCount), stagedRows ->
        val expenseCats = accounts.filter { it.type == AccountType.EXPENSE }
        val incomeCats = accounts.filter { it.type == AccountType.INCOME }
        val eligibleSubTypes = setOf(
            AccountSubType.BANK,
            AccountSubType.CASH,
            AccountSubType.CREDIT_CARD,
            AccountSubType.BROKERAGE
        )
        val assetAccounts = accounts.filter {
            it.subType in eligibleSubTypes && !it.isInternalSecurityAccount()
        }
        val selectedTargetId = wizard.selectedTargetAccountId ?: assetAccounts.firstOrNull()?.id
        val transferAssets = accounts.filter {
            it.type == AccountType.ASSET && !it.isInternalSecurityAccount() && it.id != selectedTargetId
        }
        val liabilities = accounts.filter { it.type == AccountType.LIABILITY }

        val livePreview = if (wizard.activeBatchId != null || wizard.isAllSandboxMode) {
            buildPreviewFromStaged(stagedRows)
        } else {
            wizard.importPreview
        }

        StatementImportUiState(
            importStep = wizard.importStep,
            selectedTargetAccountId = selectedTargetId,
            selectedFallbackCategoryId = wizard.selectedFallbackCategoryId
                ?: expenseCats.firstOrNull()?.id,
            selectedFallbackIncomeCategoryId = wizard.selectedFallbackIncomeCategoryId
                ?: incomeCats.firstOrNull()?.id,
            columnMapping = wizard.columnMapping,
            sampleRows = wizard.sampleRows,
            importPreview = livePreview,
            activeAccounts = assetAccounts,
            expenseCategories = expenseCats,
            incomeCategories = incomeCats,
            assetAccounts = transferAssets,
            liabilityAccounts = liabilities,
            currencySymbol = currency,
            isLoading = loading,
            userMessage = null,
            lastImportedCount = _lastImportedCount.value,
            encryptedFileMessage = wizard.encryptedFileMessage,
            activeBatchId = wizard.activeBatchId,
            selectedFileName = wizard.selectedFileName,
            detectedFileFormat = wizard.detectedFileFormat,
            pendingSandboxCount = pendingCount,
            showUncategorizedOnly = wizard.showUncategorizedOnly,
            isAllSandboxMode = wizard.isAllSandboxMode,
            isStatementKindOverridden = wizard.isStatementKindOverridden,
            useRawDescriptions = wizard.useRawDescriptions,
            isPasswordPromptVisible = wizard.isPasswordPromptVisible,
            passwordError = wizard.passwordError,
            errorMessage = wizard.errorMessage
        )
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = StatementImportUiState(selectedTargetAccountId = initialTargetAccountId)
    )

    private val previewDateFormat = ThreadLocal.withInitial {
        SimpleDateFormat("dd MMM yyyy", Locale.US)
    }

    private fun buildPreviewFromStaged(staged: List<StagedTransactionEntity>): StatementImportPreview {
        val fmt = previewDateFormat.get()!!
        var totalInflow = 0.0
        var totalOutflow = 0.0
        var dupCount = 0
        var selectedCount = 0
        val mapped = staged.map { row ->
            val isDup = row.duplicateStatus != StagedDuplicateStatus.NONE
            if (isDup) dupCount++
            if (row.isSelectedForMove) {
                selectedCount++
                if (row.creditAmount > 0.0) totalInflow += row.creditAmount
                if (row.debitAmount > 0.0) totalOutflow += row.debitAmount
            }
            ParsedStatementRow(
                timestamp = row.timestamp,
                formattedDate = fmt.format(Date(row.timestamp)),
                description = row.description,
                debitAmount = row.debitAmount,
                creditAmount = row.creditAmount,
                balance = row.balance,
                isDuplicate = isDup,
                fingerprint = row.fingerprint,
                suggestedCategoryId = row.suggestedCategoryId,
                suggestedCategoryName = row.suggestedCategoryName.ifBlank { "Uncategorized" },
                isIncluded = row.isSelectedForMove,
                duplicateStatus = row.duplicateStatus,
                matchedDescription = row.matchedDescription,
                stagedId = row.id,
                rawDescription = rawDescriptionMap[row.fingerprint]?.first ?: row.description,
                extractedReference = rawDescriptionMap[row.fingerprint]?.second
            )
        }
        return StatementImportPreview(
            totalRows = staged.size,
            validRows = mapped,
            totalInflow = totalInflow,
            totalOutflow = totalOutflow,
            duplicateCount = dupCount,
            newRowsCount = selectedCount
        )
    }

    fun setSelectedTargetAccount(accountId: Long) {
        _wizardState.update { it.copy(selectedTargetAccountId = accountId) }
    }

    fun setSelectedFallbackCategory(categoryId: Long) {
        _wizardState.update { it.copy(selectedFallbackCategoryId = categoryId) }
    }

    fun openPersistentSandbox() {
        _wizardState.update {
            it.copy(
                importStep = 3,
                activeBatchId = null,
                isAllSandboxMode = true,
                selectedFileName = "All Pending Sandbox Items"
            )
        }
    }

    fun toggleUncategorizedFilter() {
        _wizardState.update { it.copy(showUncategorizedOnly = !it.showUncategorizedOnly) }
    }

    fun toggleUseRawDescriptions() {
        _wizardState.update { it.copy(useRawDescriptions = !it.useRawDescriptions) }
    }

    fun overrideRowCategory(rowIndex: Int, categoryId: Long?, categoryName: String) {
        val row = uiState.value.importPreview?.validRows?.getOrNull(rowIndex) ?: return
        if (row.stagedId > 0L) {
            val isExpense = row.debitAmount > 0.0 || row.creditAmount == 0.0
            viewModelScope.launch {
                sandboxRepository.overrideStagedCategory(
                    stagedId = row.stagedId,
                    categoryId = categoryId,
                    categoryName = categoryName,
                    description = row.description,
                    isExpense = isExpense,
                    learnRule = categoryId != null
                )
            }
            return
        }
        _wizardState.update { state ->
            val preview = state.importPreview ?: return@update state
            if (rowIndex !in preview.validRows.indices) return@update state
            val updatedRows = preview.validRows.toMutableList()
            updatedRows[rowIndex] = updatedRows[rowIndex].copy(
                suggestedCategoryId = categoryId,
                suggestedCategoryName = categoryName
            )
            state.copy(importPreview = preview.copy(validRows = updatedRows))
        }
    }

    fun toggleRowIncluded(rowIndex: Int) {
        val row = uiState.value.importPreview?.validRows?.getOrNull(rowIndex) ?: return
        if (row.stagedId > 0L) {
            viewModelScope.launch {
                sandboxRepository.toggleStagedRowSelection(row.stagedId, !row.isIncluded)
            }
            return
        }
        _wizardState.update { state ->
            val preview = state.importPreview ?: return@update state
            if (rowIndex !in preview.validRows.indices) return@update state
            val updatedRows = preview.validRows.toMutableList()
            val target = updatedRows[rowIndex]
            if (target.isDuplicate) return@update state
            updatedRows[rowIndex] = target.copy(isIncluded = !target.isIncluded)
            val includedActive = updatedRows.filter { !it.isDuplicate && it.isIncluded }
            state.copy(
                importPreview = preview.copy(
                    validRows = updatedRows,
                    newRowsCount = includedActive.size,
                    totalInflow = includedActive.sumOf { it.creditAmount },
                    totalOutflow = includedActive.sumOf { it.debitAmount }
                )
            )
        }
    }

    fun overrideGroupCategory(
        pattern: String,
        categoryId: Long?,
        categoryName: String,
        isExpense: Boolean
    ) {
        val rows = uiState.value.importPreview?.validRows.orEmpty()
        val matchingRows = rows.filter { row ->
            val rowIsExpense = row.debitAmount > 0.0 || row.creditAmount == 0.0
            row.stagedId > 0L &&
                    rowIsExpense == isExpense &&
                    StatementCategoryMatcher.extractMerchantPattern(row.description) == pattern
        }
        if (matchingRows.isEmpty()) return
        viewModelScope.launch {
            matchingRows.forEachIndexed { idx, row ->
                sandboxRepository.overrideStagedCategory(
                    stagedId = row.stagedId,
                    categoryId = categoryId,
                    categoryName = categoryName,
                    description = row.description,
                    isExpense = isExpense,
                    learnRule = (idx == 0 && categoryId != null)
                )
            }
        }
    }

    fun removeAllDuplicatesFromSandbox() {
        val batchId = _wizardState.value.activeBatchId
        if (batchId == null && !_wizardState.value.isAllSandboxMode) return
        viewModelScope.launch {
            val removed = sandboxRepository.deleteDuplicatesInStagedBatch(batchId)
            if (removed > 0) {
                _userMessage.trySend("Removed $removed duplicate rows from Sandbox.")
            }
        }
    }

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
        _wizardState.update { it.copy(errorMessage = null) }
        viewModelScope.launch(Dispatchers.IO) {
            _isLoading.value = true
            var displayName = ""
            try {
                displayName = resolveDisplayName(uri)
                val (mapping, sampleRows) = BankStatementParser.detectHeaderMapping(
                    openStream = {
                        appContext.contentResolver.openInputStream(uri)
                            ?: throw IllegalStateException("Unable to open selected file")
                    },
                    password = password
                )
                val formatLabel = when {
                    mapping.sheetNames.isNotEmpty() -> "Excel"
                    displayName.endsWith(".pdf", ignoreCase = true) -> "PDF"
                    displayName.endsWith(".xls", ignoreCase = true) ||
                            displayName.endsWith(".xlsx", ignoreCase = true) -> "Excel"

                    else -> "CSV"
                }

                _isLoading.value = false
                if (sampleRows.isEmpty()) {
                    _wizardState.update {
                        it.copy(
                            errorMessage = "No readable table rows found. For PDFs, please use a digital (text-based) PDF, Excel, or CSV."
                        )
                    }
                    return@launch
                }

                _wizardState.update { state ->
                    val currentTarget = uiState.value.activeAccounts.firstOrNull {
                        it.id == (state.selectedTargetAccountId
                            ?: uiState.value.selectedTargetAccountId)
                    }
                    val effectiveKind = when {
                        state.isStatementKindOverridden -> state.columnMapping.statementKind
                        mapping.statementKind == StatementKind.CREDIT_CARD -> StatementKind.CREDIT_CARD
                        currentTarget?.subType == AccountSubType.CREDIT_CARD -> StatementKind.CREDIT_CARD
                        else -> mapping.statementKind
                    }
                    val autoTargetId = if (
                        effectiveKind == StatementKind.CREDIT_CARD &&
                        currentTarget?.subType != AccountSubType.CREDIT_CARD
                    ) {
                        uiState.value.activeAccounts.firstOrNull { it.subType == AccountSubType.CREDIT_CARD }?.id
                            ?: state.selectedTargetAccountId
                    } else {
                        state.selectedTargetAccountId
                    }
                    state.copy(
                        selectedFileUri = uri,
                        selectedFileName = displayName,
                        detectedFileFormat = formatLabel,
                        sampleRows = sampleRows,
                        columnMapping = mapping.copy(statementKind = effectiveKind),
                        selectedTargetAccountId = autoTargetId,
                        importStep = 2,
                        encryptedFileMessage = null,
                        pdfPassword = password,
                        isPasswordPromptVisible = false,
                        passwordError = null
                    )
                }
            } catch (e: EncryptedStatementFileException) {
                _isLoading.value = false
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
                _isLoading.value = false
                _wizardState.update {
                    it.copy(
                        errorMessage = "Failed to inspect statement: ${e.localizedMessage ?: "Unknown error"}"
                    )
                }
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
        _wizardState.update { it.copy(errorMessage = null) }
        viewModelScope.launch(Dispatchers.IO) {
            _isLoading.value = true
            try {
                val (mapping, sampleRows) = BankStatementParser.detectHeaderMapping(
                    openStream = {
                        appContext.contentResolver.openInputStream(uri)
                            ?: throw IllegalStateException("Unable to open selected file")
                    },
                    preferredSheetIndex = sheetIndex
                )
                _isLoading.value = false
                _wizardState.update {
                    it.copy(
                        sampleRows = sampleRows,
                        columnMapping = mapping
                    )
                }
            } catch (e: Exception) {
                _isLoading.value = false
                _wizardState.update {
                    it.copy(
                        errorMessage = "Failed to switch sheet: ${e.localizedMessage ?: "Unknown error"}"
                    )
                }
            }
        }
    }

    /**
     * Performs a streaming dry-run parse on the statement file to compute preview metrics and deduplicate.
     */
    fun generateImportPreview(uri: Uri) {
        _wizardState.update { it.copy(errorMessage = null) }
        viewModelScope.launch(Dispatchers.IO) {
            _isLoading.value = true
            try {
                val current = uiState.value
                val targetAccId = current.selectedTargetAccountId ?: 1L
                val learnedRules = sandboxRepository.getMerchantRules()

                val rawPreview = BankStatementParser.parseStatementSource(
                    openStream = {
                        appContext.contentResolver.openInputStream(uri)
                            ?: throw IllegalStateException("Unable to open selected file")
                    },
                    mapping = current.columnMapping,
                    targetAccountId = targetAccId,
                    existingFingerprints = emptySet(),
                    password = _wizardState.value.pdfPassword
                )

                val preview = StatementCategoryMatcher.applyAutoCategorization(
                    preview = rawPreview,
                    expenseCategories = current.expenseCategories,
                    incomeCategories = current.incomeCategories,
                    fallbackExpenseId = current.selectedFallbackCategoryId ?: 0L,
                    fallbackIncomeId = current.selectedFallbackIncomeCategoryId ?: 0L,
                    learnedRules = learnedRules,
                    allowUnrecognizedNull = true,
                    isCreditCard = current.columnMapping.statementKind == StatementKind.CREDIT_CARD,
                    primaryBankAccount = current.assetAccounts.firstOrNull { it.subType == AccountSubType.BANK },
                    formalLoans = current.liabilityAccounts.filter { it.subType == AccountSubType.LOAN },
                    brokerageAccounts = current.assetAccounts.filter { it.subType == AccountSubType.BROKERAGE },
                    primaryCashAccount = current.assetAccounts.firstOrNull { it.subType == AccountSubType.CASH }
                )

                if (preview.validRows.isEmpty()) {
                    _isLoading.value = false
                    _wizardState.update {
                        it.copy(
                            errorMessage = "No transaction rows matched your mapping. Check Header Row or Column selection."
                        )
                    }
                    return@launch
                }

                rawDescriptionMap.clear()
                preview.validRows.forEach { row ->
                    rawDescriptionMap[row.fingerprint] =
                        row.rawDescription to row.extractedReference
                }

                val minTs = preview.validRows.minOf { it.timestamp }
                val maxTs = preview.validRows.maxOf { it.timestamp }
                val existingCandidates = sandboxRepository.getExistingLedgerCandidates(
                    accountId = targetAccId,
                    minTimestamp = minTs,
                    maxTimestamp = maxTs
                )

                val fileName = uri.lastPathSegment ?: "statement"
                val batchId = sandboxRepository.stageStatementRows(
                    targetAccountId = targetAccId,
                    fileName = fileName,
                    rows = preview.validRows,
                    existingCandidates = existingCandidates
                )

                _isLoading.value = false
                _wizardState.update {
                    it.copy(
                        activeBatchId = batchId,
                        importPreview = preview,
                        importStep = 3
                    )
                }
            } catch (e: EncryptedStatementFileException) {
                _isLoading.value = false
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
                _isLoading.value = false
                _wizardState.update {
                    it.copy(errorMessage = "Parsing failed: ${e.localizedMessage ?: "Check format"}")
                }
            }
        }
    }

    fun commitCategorizedOnly() = commitImportedTransactions(onlyCategorized = true)

    fun commitAllSelected() = commitImportedTransactions(onlyCategorized = false)

    /**
     * Atomically bulk-moves selected Sandbox rows into the double-entry ledger.
     */
    fun commitImportedTransactions(onlyCategorized: Boolean = false) {
        if (_isLoading.value) return
        val current = uiState.value
        val preview = current.importPreview
        val targetAccountId = current.selectedTargetAccountId

        if (preview == null || preview.validRows.none { it.isIncluded }) {
            _wizardState.update {
                it.copy(errorMessage = "No transactions selected to move into ledger.")
            }
            return
        }
        if (targetAccountId == null) {
            _wizardState.update {
                it.copy(errorMessage = "Please select a target account for statement ingestion.")
            }
            return
        }
        _wizardState.update { it.copy(errorMessage = null) }

        viewModelScope.launch(Dispatchers.IO) {
            _isLoading.value = true
            try {
                val batchId = _wizardState.value.activeBatchId
                val isAllSandbox = _wizardState.value.isAllSandboxMode
                val useRaw = _wizardState.value.useRawDescriptions
                val count = if (batchId != null || isAllSandbox) {
                    sandboxRepository.bulkMoveStagedToLedger(
                        batchId = batchId,
                        targetAccountId = targetAccountId,
                        fallbackExpenseId = 0L,
                        fallbackIncomeId = 0L,
                        onlyCategorized = onlyCategorized,
                        useRawDescriptions = useRaw,
                        rawDetailsByFingerprint = rawDescriptionMap.toMap()
                    )
                } else {
                    val (defaultUncatExpenseId, _) = sandboxRepository.ensureUncategorizedCategoryIds()
                    sandboxRepository.importStatementTransactions(
                        targetAccountId = targetAccountId,
                        fallbackCategoryId = current.selectedFallbackCategoryId
                            ?: defaultUncatExpenseId,
                        rows = if (onlyCategorized) {
                            preview.validRows.filter { it.suggestedCategoryId != null }
                        } else {
                            preview.validRows
                        }
                    )
                }

                _lastImportedCount.value = count
                _isLoading.value = false
                if (!onlyCategorized) {
                    rawDescriptionMap.clear()
                    _wizardState.update {
                        it.copy(
                            importStep = 1,
                            importPreview = null,
                            activeBatchId = null,
                            isAllSandboxMode = false,
                            showUncategorizedOnly = false
                        )
                    }
                    _userMessage.trySend(
                        "Bulk moved $count transactions from Sandbox into double-entry ledger."
                    )
                } else {
                    _userMessage.trySend(
                        "Moved $count categorized transactions to ledger. Remaining items stay in Sandbox."
                    )
                }
            } catch (e: Exception) {
                _isLoading.value = false
                _wizardState.update {
                    it.copy(errorMessage = "Bulk move failed: ${e.localizedMessage ?: "Database error"}")
                }
            }
        }
    }

    fun resetSandbox() {
        viewModelScope.launch(Dispatchers.IO) {
            val batchId = _wizardState.value.activeBatchId
            val removed = sandboxRepository.resetSandbox(batchId)
            rawDescriptionMap.clear()
            _wizardState.update {
                it.copy(
                    importStep = 1,
                    importPreview = null,
                    activeBatchId = null,
                    isAllSandboxMode = false,
                    showUncategorizedOnly = false
                )
            }
            _userMessage.trySend("Cleared $removed staged items from Sandbox.")
        }
    }

    fun createCategoryInline(
        name: String,
        isExpense: Boolean,
        onCreated: (Long, String) -> Unit
    ) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val type = if (isExpense) AccountType.EXPENSE else AccountType.INCOME
                val subType =
                    if (isExpense) AccountSubType.EXPENSE_CATEGORY else AccountSubType.INCOME_CATEGORY
                val id = accountRepository.createAccount(
                    name = trimmed,
                    type = type,
                    subType = subType
                )
                onCreated(id, trimmed)
            } catch (e: Exception) {
                _userMessage.trySend(e.localizedMessage ?: "Could not create category")
            }
        }
    }

    fun createAccountInline(
        name: String,
        type: AccountType,
        subType: AccountSubType,
        onCreated: (Long, String) -> Unit
    ) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val id = accountRepository.createAccount(
                    name = trimmed,
                    type = type,
                    subType = subType
                )
                onCreated(id, trimmed)
            } catch (e: Exception) {
                _userMessage.trySend(e.localizedMessage ?: "Could not create account")
            }
        }
    }

    private fun resolveDisplayName(uri: Uri): String {
        return try {
            appContext.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (cursor.moveToFirst() && idx >= 0) cursor.getString(idx) else null
            } ?: uri.lastPathSegment ?: "statement"
        } catch (_: Exception) {
            uri.lastPathSegment ?: "statement"
        }
    }
}
