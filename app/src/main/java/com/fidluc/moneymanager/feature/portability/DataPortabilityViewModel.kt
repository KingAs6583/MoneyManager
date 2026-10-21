package com.fidluc.moneymanager.feature.portability

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fidluc.moneymanager.core.data.portability.BankStatementParser
import com.fidluc.moneymanager.core.data.portability.DatePreset
import com.fidluc.moneymanager.core.data.portability.ReportType
import com.fidluc.moneymanager.core.data.portability.RestoreMode
import com.fidluc.moneymanager.core.data.portability.StatementColumnMapping
import com.fidluc.moneymanager.core.datastore.AppSettingsDataStore
import com.fidluc.moneymanager.data.repository.AccountRepository
import com.fidluc.moneymanager.data.repository.DataPortabilityRepository
import com.fidluc.moneymanager.data.repository.TransactionRepository
import com.fidluc.moneymanager.database.model.AccountType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Calendar

/**
 * ViewModel managing report generation, full database backup/restore,
 * and 3-step statement CSV ingestion with duplicate protection.
 */
class DataPortabilityViewModel(
    private val dataPortabilityRepository: DataPortabilityRepository,
    private val accountRepository: AccountRepository,
    private val transactionRepository: TransactionRepository,
    private val appSettingsDataStore: AppSettingsDataStore
) : ViewModel() {

    private val _uiState = MutableStateFlow(DataPortabilityUiState())
    val uiState: StateFlow<DataPortabilityUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            combine(
                accountRepository.observeAllActiveAccounts(),
                transactionRepository.observeTransactionCount(),
                appSettingsDataStore.currencySymbolFlow,
                appSettingsDataStore.fiscalYearStartMonthFlow
            ) { accounts, txCount, currency, fyMonth ->
                val expenseCats = accounts.filter { it.type == AccountType.EXPENSE }
                val incomeCats = accounts.filter { it.type == AccountType.INCOME }
                val assetAccounts = accounts.filter { it.type == AccountType.ASSET || it.type == AccountType.LIABILITY }

                _uiState.update { current ->
                    current.copy(
                        activeAccounts = assetAccounts,
                        expenseCategories = expenseCats,
                        incomeCategories = incomeCats,
                        activeAccountCount = accounts.size,
                        transactionCount = txCount,
                        currencySymbol = currency,
                        fiscalYearStartMonth = fyMonth,
                        selectedTargetAccountId = current.selectedTargetAccountId ?: assetAccounts.firstOrNull()?.id,
                        selectedFallbackCategoryId = current.selectedFallbackCategoryId ?: expenseCats.firstOrNull()?.id
                    )
                }
            }.stateIn(viewModelScope, SharingStarted.Eagerly, null)
        }
    }

    fun setActiveTab(tab: PortabilityTab) {
        _uiState.update { it.copy(activeTab = tab) }
    }

    fun setReportType(type: ReportType) {
        _uiState.update { it.copy(selectedReportType = type) }
    }

    fun setDatePreset(preset: DatePreset) {
        _uiState.update { it.copy(selectedDatePreset = preset) }
    }

    fun setCustomDateRange(start: Long, end: Long) {
        _uiState.update { it.copy(customStartDate = start, customEndDate = end, selectedDatePreset = DatePreset.CUSTOM) }
    }

    fun setShowRestoreDialog(show: Boolean) {
        _uiState.update { it.copy(showRestoreDialog = show) }
    }

    fun setRestoreMode(mode: RestoreMode) {
        _uiState.update { it.copy(pendingRestoreMode = mode) }
    }

    fun clearUserMessage() {
        _uiState.update { it.copy(userMessage = null) }
    }

    /**
     * Calculates the time boundary [startTime, endTime] based on date preset and fiscal year setting.
     */
    fun computeDateRange(): Pair<Long, Long> {
        val state = _uiState.value
        val cal = Calendar.getInstance()

        return when (state.selectedDatePreset) {
            DatePreset.CURRENT_FY -> {
                val currentYear = cal.get(Calendar.YEAR)
                val currentMonth = cal.get(Calendar.MONTH) // 0-indexed (Jan=0, Apr=3)
                val isAprilFy = state.fiscalYearStartMonth.equals("APRIL", ignoreCase = true)

                if (isAprilFy) {
                    val fyStartYear = if (currentMonth >= Calendar.APRIL) currentYear else currentYear - 1
                    cal.set(fyStartYear, Calendar.APRIL, 1, 0, 0, 0)
                    cal.set(Calendar.MILLISECOND, 0)
                    val start = cal.timeInMillis

                    cal.set(fyStartYear + 1, Calendar.MARCH, 31, 23, 59, 59)
                    cal.set(Calendar.MILLISECOND, 999)
                    val end = cal.timeInMillis
                    Pair(start, end)
                } else {
                    cal.set(currentYear, Calendar.JANUARY, 1, 0, 0, 0)
                    cal.set(Calendar.MILLISECOND, 0)
                    val start = cal.timeInMillis

                    cal.set(currentYear, Calendar.DECEMBER, 31, 23, 59, 59)
                    cal.set(Calendar.MILLISECOND, 999)
                    val end = cal.timeInMillis
                    Pair(start, end)
                }
            }
            DatePreset.CURRENT_CY -> {
                val currentYear = cal.get(Calendar.YEAR)
                cal.set(currentYear, Calendar.JANUARY, 1, 0, 0, 0)
                cal.set(Calendar.MILLISECOND, 0)
                val start = cal.timeInMillis

                cal.set(currentYear, Calendar.DECEMBER, 31, 23, 59, 59)
                cal.set(Calendar.MILLISECOND, 999)
                val end = cal.timeInMillis
                Pair(start, end)
            }
            DatePreset.THIS_MONTH -> {
                cal.set(Calendar.DAY_OF_MONTH, 1)
                cal.set(Calendar.HOUR_OF_DAY, 0)
                cal.set(Calendar.MINUTE, 0)
                cal.set(Calendar.SECOND, 0)
                cal.set(Calendar.MILLISECOND, 0)
                val start = cal.timeInMillis

                cal.set(Calendar.DAY_OF_MONTH, cal.getActualMaximum(Calendar.DAY_OF_MONTH))
                cal.set(Calendar.HOUR_OF_DAY, 23)
                cal.set(Calendar.MINUTE, 59)
                cal.set(Calendar.SECOND, 59)
                cal.set(Calendar.MILLISECOND, 999)
                val end = cal.timeInMillis
                Pair(start, end)
            }
            DatePreset.LAST_MONTH -> {
                cal.add(Calendar.MONTH, -1)
                cal.set(Calendar.DAY_OF_MONTH, 1)
                cal.set(Calendar.HOUR_OF_DAY, 0)
                cal.set(Calendar.MINUTE, 0)
                cal.set(Calendar.SECOND, 0)
                cal.set(Calendar.MILLISECOND, 0)
                val start = cal.timeInMillis

                cal.set(Calendar.DAY_OF_MONTH, cal.getActualMaximum(Calendar.DAY_OF_MONTH))
                cal.set(Calendar.HOUR_OF_DAY, 23)
                cal.set(Calendar.MINUTE, 59)
                cal.set(Calendar.SECOND, 59)
                cal.set(Calendar.MILLISECOND, 999)
                val end = cal.timeInMillis
                Pair(start, end)
            }
            DatePreset.CUSTOM -> {
                Pair(state.customStartDate, state.customEndDate)
            }
        }
    }

    /**
     * Generates and writes the selected CSV report to the given SAF URI.
     */
    fun exportReportToUri(context: Context, uri: Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            try {
                val (startTime, endTime) = computeDateRange()
                val currency = _uiState.value.currencySymbol

                val csvContent = when (_uiState.value.selectedReportType) {
                    ReportType.PNL -> dataPortabilityRepository.generatePnlReport(startTime, endTime, currency)
                    ReportType.BALANCE_SHEET -> dataPortabilityRepository.generateBalanceSheetReport(endTime, currency)
                    ReportType.LEDGER_LOG -> dataPortabilityRepository.generateLedgerLogReport(startTime, endTime, currency)
                }

                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.bufferedWriter().use { it.write(csvContent) }
                }

                _uiState.update {
                    it.copy(
                        isLoading = false,
                        userMessage = "${it.selectedReportType.displayName} exported successfully."
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        userMessage = "Export failed: ${e.localizedMessage ?: "Unknown error"}"
                    )
                }
            }
        }
    }

    /**
     * Generates a full loss-free JSON database backup and writes it to the selected SAF URI.
     */
    fun exportBackupToUri(context: Context, uri: Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            try {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    dataPortabilityRepository.exportDatabaseBackupJson(out)
                }
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        userMessage = "Database backup saved successfully."
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        userMessage = "Backup failed: ${e.localizedMessage ?: "Unknown error"}"
                    )
                }
            }
        }
    }

    /**
     * Restores database from a selected JSON backup file.
     */
    fun restoreBackupFromUri(context: Context, uri: Uri, mode: RestoreMode) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, showRestoreDialog = false) }
            try {
                val result = context.contentResolver.openInputStream(uri)?.use { inputStream ->
                    dataPortabilityRepository.restoreDatabaseFromJson(context, inputStream, mode)
                } ?: Pair(0, 0)

                val message = if (mode == RestoreMode.FULL_RESTORE) {
                    "Full restore completed: ${result.first} transactions restored."
                } else {
                    "Merge completed: ${result.first} imported, ${result.second} duplicates skipped."
                }

                _uiState.update {
                    it.copy(
                        isLoading = false,
                        userMessage = message
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        userMessage = "Restore failed: ${e.localizedMessage ?: "Invalid backup file"}"
                    )
                }
            }
        }
    }

    // --- Statement Import Wizard Operations ---

    fun setSelectedTargetAccount(accountId: Long) {
        _uiState.update { it.copy(selectedTargetAccountId = accountId) }
    }

    fun setSelectedFallbackCategory(categoryId: Long) {
        _uiState.update { it.copy(selectedFallbackCategoryId = categoryId) }
    }

    fun updateColumnMapping(mapping: StatementColumnMapping) {
        _uiState.update { it.copy(columnMapping = mapping) }
    }

    fun setImportStep(step: Int) {
        _uiState.update { it.copy(importStep = step) }
    }

    /**
     * Inspects the selected bank CSV file to auto-detect header columns and format.
     */
    fun onStatementFileSelected(context: Context, uri: Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            try {
                val (mapping, sampleRows) = context.contentResolver.openInputStream(uri)?.use { inputStream ->
                    BankStatementParser.detectHeaderMapping(inputStream)
                } ?: Pair(StatementColumnMapping(), emptyList())

                _uiState.update {
                    it.copy(
                        isLoading = false,
                        sampleRows = sampleRows,
                        columnMapping = mapping,
                        importStep = 2
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        userMessage = "Failed to inspect statement: ${e.localizedMessage ?: "Unknown error"}"
                    )
                }
            }
        }
    }

    /**
     * Performs a dry-run parse on the statement file to compute preview metrics and identify duplicates.
     */
    fun generateImportPreview(context: Context, uri: Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            try {
                val targetAccId = _uiState.value.selectedTargetAccountId ?: 1L
                val existingFps = dataPortabilityRepository.getExistingFingerprints(targetAccId)

                val preview = context.contentResolver.openInputStream(uri)?.use { inputStream ->
                    BankStatementParser.parseStatementStream(
                        inputStream = inputStream,
                        mapping = _uiState.value.columnMapping,
                        targetAccountId = targetAccId,
                        existingFingerprints = existingFps
                    )
                }

                _uiState.update {
                    it.copy(
                        isLoading = false,
                        importPreview = preview,
                        importStep = 3
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        userMessage = "Parsing failed: ${e.localizedMessage ?: "Check format"}"
                    )
                }
            }
        }
    }

    /**
     * Atomically commits non-duplicate statement rows into the double-entry ledger.
     */
    fun commitImportedTransactions() {
        val preview = _uiState.value.importPreview ?: return
        val targetAccountId = _uiState.value.selectedTargetAccountId ?: return
        val fallbackCategoryId = _uiState.value.selectedFallbackCategoryId ?: return

        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            try {
                val count = dataPortabilityRepository.importStatementTransactions(
                    targetAccountId = targetAccountId,
                    fallbackCategoryId = fallbackCategoryId,
                    rows = preview.validRows
                )

                _uiState.update {
                    it.copy(
                        isLoading = false,
                        importStep = 1,
                        importPreview = null,
                        userMessage = "Imported $count transactions into double-entry ledger."
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        userMessage = "Import failed: ${e.localizedMessage ?: "Database error"}"
                    )
                }
            }
        }
    }
}
