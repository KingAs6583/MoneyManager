package com.fidluc.moneymanager.feature.statements

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fidluc.moneymanager.core.data.portability.BankStatementParser
import com.fidluc.moneymanager.core.data.portability.StatementColumnMapping
import com.fidluc.moneymanager.core.data.portability.StatementImportPreview
import com.fidluc.moneymanager.core.datastore.AppSettingsDataStore
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.repository.AccountRepository
import com.fidluc.moneymanager.data.repository.DataPortabilityRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Dedicated ViewModel for Bank Statement Ingestion & Reconciliation.
 * Anti-God Object: strictly manages 3-step CSV parsing, column mapping, and atomic double-entry commit.
 */
class StatementImportViewModel(
    private val dataPortabilityRepository: DataPortabilityRepository,
    accountRepository: AccountRepository,
    private val appSettingsDataStore: AppSettingsDataStore,
    initialTargetAccountId: Long? = null
) : ViewModel() {

    private data class WizardState(
        val importStep: Int = 1,
        val selectedTargetAccountId: Long? = null,
        val selectedFallbackCategoryId: Long? = null,
        val columnMapping: StatementColumnMapping = StatementColumnMapping(),
        val sampleRows: List<List<String>> = emptyList(),
        val importPreview: StatementImportPreview? = null
    )

    private val _wizardState = MutableStateFlow(
        WizardState(selectedTargetAccountId = initialTargetAccountId)
    )
    private val _isLoading = MutableStateFlow(false)
    private val _userMessage = MutableStateFlow<String?>(null)
    private val _lastImportedCount = MutableStateFlow<Int?>(null)

    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()
    val userMessage: StateFlow<String?> = _userMessage.asStateFlow()

    val uiState: StateFlow<StatementImportUiState> = combine(
        _wizardState,
        accountRepository.observeAllActiveAccounts(),
        appSettingsDataStore.currencySymbolFlow,
        _isLoading,
        _userMessage
    ) { wizard, accounts, currency, loading, message ->
        val expenseCats = accounts.filter { it.type == AccountType.EXPENSE }
        val assetAccounts = accounts.filter {
            it.type == AccountType.ASSET || it.type == AccountType.LIABILITY
        }

        StatementImportUiState(
            importStep = wizard.importStep,
            selectedTargetAccountId = wizard.selectedTargetAccountId
                ?: assetAccounts.firstOrNull()?.id,
            selectedFallbackCategoryId = wizard.selectedFallbackCategoryId
                ?: expenseCats.firstOrNull()?.id,
            columnMapping = wizard.columnMapping,
            sampleRows = wizard.sampleRows,
            importPreview = wizard.importPreview,
            activeAccounts = assetAccounts,
            expenseCategories = expenseCats,
            currencySymbol = currency,
            isLoading = loading,
            userMessage = message,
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

    fun updateColumnMapping(mapping: StatementColumnMapping) {
        _wizardState.update { it.copy(columnMapping = mapping) }
    }

    fun setImportStep(step: Int) {
        _wizardState.update { it.copy(importStep = step) }
    }

    fun clearUserMessage() {
        _userMessage.value = null
    }

    /**
     * Inspects the selected bank CSV file to auto-detect header columns and format via buffered stream.
     */
    fun onStatementFileSelected(context: Context, uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            _isLoading.value = true
            try {
                val (mapping, sampleRows) = context.contentResolver.openInputStream(uri)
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
                _userMessage.value =
                    "Failed to inspect statement: ${e.localizedMessage ?: "Unknown error"}"
            }
        }
    }

    /**
     * Performs a streaming dry-run parse on the statement file to compute preview metrics and deduplicate.
     */
    fun generateImportPreview(context: Context, uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            _isLoading.value = true
            try {
                val current = uiState.value
                val targetAccId = current.selectedTargetAccountId ?: 1L
                val existingFps = dataPortabilityRepository.getExistingFingerprints(targetAccId)

                val preview = context.contentResolver.openInputStream(uri)?.use { inputStream ->
                    BankStatementParser.parseStatementStream(
                        inputStream = inputStream,
                        mapping = current.columnMapping,
                        targetAccountId = targetAccId,
                        existingFingerprints = existingFps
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
                _userMessage.value = "Parsing failed: ${e.localizedMessage ?: "Check format"}"
            }
        }
    }

    /**
     * Atomically commits non-duplicate statement rows into the double-entry ledger.
     */
    fun commitImportedTransactions() {
        val current = uiState.value
        val preview = current.importPreview
        val targetAccountId = current.selectedTargetAccountId
        val fallbackCategoryId = current.selectedFallbackCategoryId

        if (preview == null || preview.validRows.isEmpty()) {
            _userMessage.value = "No valid transactions to import."
            return
        }
        if (targetAccountId == null) {
            _userMessage.value = "Please select a target account for statement ingestion."
            return
        }
        if (fallbackCategoryId == null) {
            _userMessage.value = "Please select a fallback expense category."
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
                _userMessage.value =
                    "Successfully imported $count transactions into double-entry ledger."
            } catch (e: Exception) {
                _isLoading.value = false
                _userMessage.value = "Import failed: ${e.localizedMessage ?: "Database error"}"
            }
        }
    }
}
