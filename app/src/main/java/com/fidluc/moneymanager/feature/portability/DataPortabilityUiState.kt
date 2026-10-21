package com.fidluc.moneymanager.feature.portability

import com.fidluc.moneymanager.core.data.portability.DatePreset
import com.fidluc.moneymanager.core.data.portability.ReportType
import com.fidluc.moneymanager.core.data.portability.RestoreMode
import com.fidluc.moneymanager.core.data.portability.StatementColumnMapping
import com.fidluc.moneymanager.core.data.portability.StatementImportPreview
import com.fidluc.moneymanager.database.entity.AccountEntity

/**
 * Active tab within the Data Portability Hub.
 */
enum class PortabilityTab(val title: String) {
    REPORTS("Export Reports"),
    BACKUP("Backup & Restore"),
    IMPORT("Statement Ingestion")
}

/**
 * Immutable UI State for the Data Portability and Statement Ingestion screen.
 */
data class DataPortabilityUiState(
    val activeTab: PortabilityTab = PortabilityTab.REPORTS,
    val isLoading: Boolean = false,
    val userMessage: String? = null,

    // Reference accounts
    val activeAccounts: List<AccountEntity> = emptyList(),
    val expenseCategories: List<AccountEntity> = emptyList(),
    val incomeCategories: List<AccountEntity> = emptyList(),

    // Reports export state
    val selectedReportType: ReportType = ReportType.PNL,
    val selectedDatePreset: DatePreset = DatePreset.CURRENT_FY,
    val customStartDate: Long = System.currentTimeMillis() - (30L * 24 * 60 * 60 * 1000),
    val customEndDate: Long = System.currentTimeMillis(),
    val fiscalYearStartMonth: String = "APRIL",
    val currencySymbol: String = "₹",

    // Backup & Restore state
    val showRestoreDialog: Boolean = false,
    val pendingRestoreMode: RestoreMode = RestoreMode.FULL_RESTORE,
    val activeAccountCount: Int = 0,
    val transactionCount: Int = 0,

    // Statement Import Wizard state
    val importStep: Int = 1, // 1: Pick File & Account, 2: Map Columns & Category, 3: Preview & Commit
    val selectedTargetAccountId: Long? = null,
    val columnMapping: StatementColumnMapping = StatementColumnMapping(),
    val sampleRows: List<List<String>> = emptyList(),
    val importPreview: StatementImportPreview? = null,
    val selectedFallbackCategoryId: Long? = null
)
