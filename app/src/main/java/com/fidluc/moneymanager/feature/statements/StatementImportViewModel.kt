package com.fidluc.moneymanager.feature.statements

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.fidluc.moneymanager.core.data.portability.BankStatementParser
import com.fidluc.moneymanager.core.data.portability.StatementCategoryMatcher
import com.fidluc.moneymanager.core.data.portability.StatementColumnMapping
import com.fidluc.moneymanager.core.data.portability.StatementImportPreview
import com.fidluc.moneymanager.core.data.portability.UserWorkspaceFolders
import com.fidluc.moneymanager.core.data.portability.WorkspaceSubfolder
import com.fidluc.moneymanager.core.datastore.AppSettingsDataStore
import com.fidluc.moneymanager.data.database.entity.isInternalSecurityAccount
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.repository.AccountRepository
import com.fidluc.moneymanager.data.repository.DataPortabilityRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Dedicated ViewModel for Bank Statement Ingestion & Reconciliation.
 * Anti-God Object: strictly manages 3-step CSV parsing, column mapping, and atomic double-entry commit.
 */
class StatementImportViewModel(
    application: Application,
    private val dataPortabilityRepository: DataPortabilityRepository,
    accountRepository: AccountRepository,
    private val appSettingsDataStore: AppSettingsDataStore,
    initialTargetAccountId: Long? = null
) : AndroidViewModel(application) {

    private val appContext: Context get() = getApplication<Application>().applicationContext

    private data class WizardState(
        val importStep: Int = 1,
        val selectedTargetAccountId: Long? = null,
        val selectedFallbackCategoryId: Long? = null,
        val selectedFallbackIncomeCategoryId: Long? = null,
        val columnMapping: StatementColumnMapping = StatementColumnMapping(),
        val sampleRows: List<List<String>> = emptyList(),
        val importPreview: StatementImportPreview? = null
    )

    private val _wizardState = MutableStateFlow(
        WizardState(selectedTargetAccountId = initialTargetAccountId)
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

    val uiState: StateFlow<StatementImportUiState> = combine(
        _wizardState,
        accountRepository.observeAllActiveAccounts(),
        appSettingsDataStore.currencySymbolFlow,
        _isLoading
    ) { wizard, accounts, currency, loading ->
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

        StatementImportUiState(
            importStep = wizard.importStep,
            selectedTargetAccountId = wizard.selectedTargetAccountId
                ?: assetAccounts.firstOrNull()?.id,
            selectedFallbackCategoryId = wizard.selectedFallbackCategoryId
                ?: expenseCats.firstOrNull()?.id,
            selectedFallbackIncomeCategoryId = wizard.selectedFallbackIncomeCategoryId
                ?: incomeCats.firstOrNull()?.id,
            columnMapping = wizard.columnMapping,
            sampleRows = wizard.sampleRows,
            importPreview = wizard.importPreview,
            activeAccounts = assetAccounts,
            expenseCategories = expenseCats,
            incomeCategories = incomeCats,
            currencySymbol = currency,
            isLoading = loading,
            userMessage = null,
            lastImportedCount = _lastImportedCount.value
        )
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = StatementImportUiState(selectedTargetAccountId = initialTargetAccountId)
    )

    fun setSelectedTargetAccount(accountId: Long) {
        _wizardState.update { it.copy(selectedTargetAccountId = accountId) }
    }

    fun setSelectedFallbackCategory(categoryId: Long) {
        _wizardState.update { it.copy(selectedFallbackCategoryId = categoryId) }
    }

    fun overrideRowCategory(rowIndex: Int, categoryId: Long, categoryName: String) {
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

    fun updateColumnMapping(mapping: StatementColumnMapping) {
        _wizardState.update { it.copy(columnMapping = mapping) }
    }

    fun setImportStep(step: Int) {
        _wizardState.update { it.copy(importStep = step) }
    }

    fun clearUserMessage() {
        // Channel consumes messages upon receipt; maintained for API compatibility
    }

    /**
     * Inspects the selected bank CSV file to auto-detect header columns and format via buffered stream.
     */
    fun onStatementFileSelected(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            _isLoading.value = true
            try {
                val (mapping, sampleRows) = appContext.contentResolver.openInputStream(uri)
                    ?.use { inputStream ->
                        BankStatementParser.detectHeaderMapping(inputStream)
                    } ?: Pair(StatementColumnMapping(), emptyList())

                _isLoading.value = false
                _wizardState.update {
                    it.copy(
                        sampleRows = sampleRows,
                        columnMapping = mapping,
                        importStep = 2
                    )
                }
            } catch (e: Exception) {
                _isLoading.value = false
                _userMessage.trySend(
                    "Failed to inspect statement: ${e.localizedMessage ?: "Unknown error"}"
                )
            }
        }
    }

    /**
     * Performs a streaming dry-run parse on the statement file to compute preview metrics and deduplicate.
     */
    fun generateImportPreview(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            _isLoading.value = true
            try {
                val current = uiState.value
                val targetAccId = current.selectedTargetAccountId ?: 1L
                val existingFps = dataPortabilityRepository.getExistingFingerprints(targetAccId)

                val rawPreview =
                    appContext.contentResolver.openInputStream(uri)?.use { inputStream ->
                    BankStatementParser.parseStatementStream(
                        inputStream = inputStream,
                        mapping = current.columnMapping,
                        targetAccountId = targetAccId,
                        existingFingerprints = existingFps
                    )
                }

                val preview = rawPreview?.let {
                    StatementCategoryMatcher.applyAutoCategorization(
                        preview = it,
                        expenseCategories = current.expenseCategories,
                        incomeCategories = current.incomeCategories,
                        fallbackExpenseId = current.selectedFallbackCategoryId ?: 0L,
                        fallbackIncomeId = current.selectedFallbackIncomeCategoryId ?: 0L
                    )
                }

                _isLoading.value = false
                _wizardState.update {
                    it.copy(
                        importPreview = preview,
                        importStep = 3
                    )
                }
            } catch (e: Exception) {
                _isLoading.value = false
                _userMessage.trySend("Parsing failed: ${e.localizedMessage ?: "Check format"}")
            }
        }
    }

    /**
     * Atomically commits non-duplicate statement rows into the double-entry ledger.
     */
    fun commitImportedTransactions() {
        if (_isLoading.value) return
        val current = uiState.value
        val preview = current.importPreview
        val targetAccountId = current.selectedTargetAccountId
        val fallbackCategoryId = current.selectedFallbackCategoryId

        if (preview == null || preview.validRows.none { !it.isDuplicate && it.isIncluded }) {
            _userMessage.trySend("No valid transactions selected to import.")
            return
        }
        if (targetAccountId == null) {
            _userMessage.trySend("Please select a target account for statement ingestion.")
            return
        }
        if (fallbackCategoryId == null) {
            _userMessage.trySend("Please select a fallback expense category.")
            return
        }

        viewModelScope.launch(Dispatchers.IO) {
            _isLoading.value = true
            try {
                val count = dataPortabilityRepository.importStatementTransactions(
                    targetAccountId = targetAccountId,
                    fallbackCategoryId = fallbackCategoryId,
                    rows = preview.validRows
                )

                _lastImportedCount.value = count
                _isLoading.value = false
                _wizardState.update {
                    it.copy(
                        importStep = 1,
                        importPreview = null
                    )
                }
                _userMessage.trySend(
                    "Successfully imported $count transactions into double-entry ledger."
                )
            } catch (e: Exception) {
                _isLoading.value = false
                _userMessage.trySend("Import failed: ${e.localizedMessage ?: "Database error"}")
            }
        }
    }
}
