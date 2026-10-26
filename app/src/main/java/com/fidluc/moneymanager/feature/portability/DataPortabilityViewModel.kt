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
import com.fidluc.moneymanager.core.data.portability.StatementImportPreview
import com.fidluc.moneymanager.core.datastore.AppSettingsDataStore
import com.fidluc.moneymanager.data.repository.AccountRepository
import com.fidluc.moneymanager.data.repository.DataPortabilityRepository
import com.fidluc.moneymanager.data.repository.TransactionRepository
import com.fidluc.moneymanager.data.database.model.AccountType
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
import java.util.Calendar

/**
 * ViewModel managing report generation, full database backup/restore,
 * and 3-step statement CSV ingestion with duplicate protection.
 * Sliced across tabs to optimize memory and lifecycle subscriptions.
 */
class DataPortabilityViewModel(
    private val dataPortabilityRepository: DataPortabilityRepository,
    private val accountRepository: AccountRepository,
    private val transactionRepository: TransactionRepository,
    private val appSettingsDataStore: AppSettingsDataStore
) : ViewModel() {

    // Tab & Core Global State
    private val _activeTab = MutableStateFlow(PortabilityTab.REPORTS)
    val activeTab: StateFlow<PortabilityTab> = _activeTab.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _userMessage = MutableStateFlow<String?>(null)
    val userMessage: StateFlow<String?> = _userMessage.asStateFlow()

    // --- Tab 1: Financial Reports Export State ---
    private data class ReportsConfig(
        val selectedReportType: ReportType = ReportType.PNL,
        val selectedDatePreset: DatePreset = DatePreset.CURRENT_FY,
        val customStartDate: Long = System.currentTimeMillis() - (30L * 24 * 60 * 60 * 1000),
        val customEndDate: Long = System.currentTimeMillis()
    )

    private val _reportsConfig = MutableStateFlow(ReportsConfig())

    val reportsUiState: StateFlow<PortabilityReportsUiState> = combine(
        _reportsConfig,
        appSettingsDataStore.currencySymbolFlow,
        appSettingsDataStore.fiscalYearStartMonthFlow
    ) { config, currency, fyMonth ->
        PortabilityReportsUiState(
            selectedReportType = config.selectedReportType,
            selectedDatePreset = config.selectedDatePreset,
            customStartDate = config.customStartDate,
            customEndDate = config.customEndDate,
            fiscalYearStartMonth = fyMonth,
            currencySymbol = currency
        )
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = PortabilityReportsUiState()
    )

    // --- Tab 2: Full Database Backup & Restore State ---
    private data class BackupConfig(
        val showRestoreDialog: Boolean = false,
        val pendingRestoreMode: RestoreMode = RestoreMode.FULL_RESTORE
    )

    private val _backupConfig = MutableStateFlow(BackupConfig())

    val backupUiState: StateFlow<PortabilityBackupUiState> = combine(
        _backupConfig,
        accountRepository.observeAllActiveAccounts(),
        transactionRepository.observeTransactionCount()
    ) { config, accounts, txCount ->
        PortabilityBackupUiState(
            showRestoreDialog = config.showRestoreDialog,
            pendingRestoreMode = config.pendingRestoreMode,
            activeAccountCount = accounts.size,
            transactionCount = txCount
        )
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = PortabilityBackupUiState()
    )

    // --- Tab 3: Bank Statement Import & Ingestion Wizard State ---
    private data class ImportWizardState(
        val importStep: Int = 1,
        val selectedTargetAccountId: Long? = null,
        val selectedFallbackCategoryId: Long? = null,
        val columnMapping: StatementColumnMapping = StatementColumnMapping(),
        val sampleRows: List<List<String>> = emptyList(),
        val importPreview: StatementImportPreview? = null
    )

    private val _importWizardState = MutableStateFlow(ImportWizardState())

    val importUiState: StateFlow<PortabilityImportUiState> = combine(
        _importWizardState,
        accountRepository.observeAllActiveAccounts(),
        appSettingsDataStore.currencySymbolFlow
    ) { wizard, accounts, currency ->
        val expenseCats = accounts.filter { it.type == AccountType.EXPENSE }
        val incomeCats = accounts.filter { it.type == AccountType.INCOME }
        val assetAccounts =
            accounts.filter { it.type == AccountType.ASSET || it.type == AccountType.LIABILITY }

        PortabilityImportUiState(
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
            incomeCategories = incomeCats,
            currencySymbol = currency
        )
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = PortabilityImportUiState()
    )


    fun setActiveTab(tab: PortabilityTab) {
        _activeTab.value = tab
    }

    fun setReportType(type: ReportType) {
        _reportsConfig.update { it.copy(selectedReportType = type) }
    }

    fun setDatePreset(preset: DatePreset) {
        _reportsConfig.update { it.copy(selectedDatePreset = preset) }
    }

    fun setCustomDateRange(start: Long, end: Long) {
        _reportsConfig.update {
            it.copy(
                customStartDate = start,
                customEndDate = end,
                selectedDatePreset = DatePreset.CUSTOM
            )
        }
    }

    fun setShowRestoreDialog(show: Boolean) {
        _backupConfig.update { it.copy(showRestoreDialog = show) }
    }

    fun setRestoreMode(mode: RestoreMode) {
        _backupConfig.update { it.copy(pendingRestoreMode = mode) }
    }

    fun clearUserMessage() {
        _userMessage.value = null
    }

    /**
     * Calculates the time boundary [startTime, endTime] based on date preset and fiscal year setting.
     */
    fun computeDateRange(): Pair<Long, Long> {
        val rep = reportsUiState.value
        val cal = Calendar.getInstance()

        return when (rep.selectedDatePreset) {
            DatePreset.CURRENT_FY -> {
                val currentYear = cal.get(Calendar.YEAR)
                val currentMonth = cal.get(Calendar.MONTH) // 0-indexed (Jan=0, Apr=3)
                val isAprilFy = rep.fiscalYearStartMonth.equals("APRIL", ignoreCase = true)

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
                Pair(rep.customStartDate, rep.customEndDate)
            }
        }
    }

    /**
     * Generates and writes the selected CSV report to the given SAF URI.
     */
    fun exportReportToUri(context: Context, uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            _isLoading.value = true
            try {
                val (startTime, endTime) = computeDateRange()
                val rep = reportsUiState.value
                val currency = rep.currencySymbol

                val csvContent = when (rep.selectedReportType) {
                    ReportType.PNL -> dataPortabilityRepository.generatePnlReport(startTime, endTime, currency)
                    ReportType.BALANCE_SHEET -> dataPortabilityRepository.generateBalanceSheetReport(endTime, currency)
                    ReportType.LEDGER_LOG -> dataPortabilityRepository.generateLedgerLogReport(startTime, endTime, currency)
                }

                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.bufferedWriter().use { it.write(csvContent) }
                }

                _isLoading.value = false
                _userMessage.value = "${rep.selectedReportType.displayName} exported successfully."
            } catch (e: Exception) {
                _isLoading.value = false
                _userMessage.value = "Export failed: ${e.localizedMessage ?: "Unknown error"}"
            }
        }
    }

    /**
     * Generates a full loss-free JSON database backup and writes it to the selected SAF URI.
     */
    fun exportBackupToUri(context: Context, uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            _isLoading.value = true
            try {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    dataPortabilityRepository.exportDatabaseBackupJson(out)
                }
                _isLoading.value = false
                _userMessage.value = "Database backup saved successfully."
            } catch (e: Exception) {
                _isLoading.value = false
                _userMessage.value = "Backup failed: ${e.localizedMessage ?: "Unknown error"}"
            }
        }
    }

    /**
     * Restores database from a selected JSON backup file.
     */
    fun restoreBackupFromUri(context: Context, uri: Uri, mode: RestoreMode) {
        viewModelScope.launch(Dispatchers.IO) {
            _isLoading.value = true
            _backupConfig.update { it.copy(showRestoreDialog = false) }
            try {
                val result = context.contentResolver.openInputStream(uri)?.use { inputStream ->
                    dataPortabilityRepository.restoreDatabaseFromJson(context, inputStream, mode)
                } ?: Pair(0, 0)

                val message = if (mode == RestoreMode.FULL_RESTORE) {
                    "Full restore completed: ${result.first} transactions restored."
                } else {
                    "Merge completed: ${result.first} imported, ${result.second} duplicates skipped."
                }

                _isLoading.value = false
                _userMessage.value = message
            } catch (e: Exception) {
                _isLoading.value = false
                _userMessage.value =
                    "Restore failed: ${e.localizedMessage ?: "Invalid backup file"}"
            }
        }
    }

    // --- Statement Import Wizard Operations ---

    fun setSelectedTargetAccount(accountId: Long) {
        _importWizardState.update { it.copy(selectedTargetAccountId = accountId) }
    }

    fun setSelectedFallbackCategory(categoryId: Long) {
        _importWizardState.update { it.copy(selectedFallbackCategoryId = categoryId) }
    }

    fun updateColumnMapping(mapping: StatementColumnMapping) {
        _importWizardState.update { it.copy(columnMapping = mapping) }
    }

    fun setImportStep(step: Int) {
        _importWizardState.update { it.copy(importStep = step) }
    }

    /**
     * Inspects the selected bank CSV file to auto-detect header columns and format.
     */
    fun onStatementFileSelected(context: Context, uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            _isLoading.value = true
            try {
                val (mapping, sampleRows) = context.contentResolver.openInputStream(uri)?.use { inputStream ->
                    BankStatementParser.detectHeaderMapping(inputStream)
                } ?: Pair(StatementColumnMapping(), emptyList())

                _isLoading.value = false
                _importWizardState.update {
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
     * Performs a dry-run parse on the statement file to compute preview metrics and identify duplicates.
     */
    fun generateImportPreview(context: Context, uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            _isLoading.value = true
            try {
                val imp = importUiState.value
                val targetAccId = imp.selectedTargetAccountId ?: 1L
                val existingFps = dataPortabilityRepository.getExistingFingerprints(targetAccId)

                val preview = context.contentResolver.openInputStream(uri)?.use { inputStream ->
                    BankStatementParser.parseStatementStream(
                        inputStream = inputStream,
                        mapping = imp.columnMapping,
                        targetAccountId = targetAccId,
                        existingFingerprints = existingFps
                    )
                }

                _isLoading.value = false
                _importWizardState.update {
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
        val imp = importUiState.value
        val preview = imp.importPreview ?: return
        val targetAccountId = imp.selectedTargetAccountId ?: return
        val fallbackCategoryId = imp.selectedFallbackCategoryId ?: return

        viewModelScope.launch(Dispatchers.IO) {
            _isLoading.value = true
            try {
                val count = dataPortabilityRepository.importStatementTransactions(
                    targetAccountId = targetAccountId,
                    fallbackCategoryId = fallbackCategoryId,
                    rows = preview.validRows
                )

                _isLoading.value = false
                _importWizardState.update {
                    it.copy(
                        importStep = 1,
                        importPreview = null
                    )
                }
                _userMessage.value = "Imported $count transactions into double-entry ledger."
            } catch (e: Exception) {
                _isLoading.value = false
                _userMessage.value = "Import failed: ${e.localizedMessage ?: "Database error"}"
            }
        }
    }
}
