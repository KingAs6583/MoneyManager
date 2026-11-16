package com.fidluc.moneymanager.feature.portability

import androidx.compose.runtime.Immutable
import com.fidluc.moneymanager.core.data.portability.BackupProgressUiState
import com.fidluc.moneymanager.core.data.portability.DatePreset
import com.fidluc.moneymanager.core.data.portability.LocalBackupItem
import com.fidluc.moneymanager.core.data.portability.ReportType
import com.fidluc.moneymanager.core.data.portability.RestoreMode
import com.fidluc.moneymanager.core.data.portability.StatementColumnMapping
import com.fidluc.moneymanager.core.data.portability.StatementImportPreview
import com.fidluc.moneymanager.data.database.entity.AccountEntity

/**
 * Active tab within the Data Portability Hub.
 */
enum class PortabilityTab(val title: String) {
    REPORTS("Export Reports"),
    BACKUP("Backup & Restore"),
    IMPORT("Statement Ingestion")
}

/**
 * Sliced UI state for Tab 1: Financial Reports Export.
 */
@Immutable
data class PortabilityReportsUiState(
    val selectedReportType: ReportType = ReportType.PNL,
    val selectedDatePreset: DatePreset = DatePreset.CURRENT_FY,
    val customStartDate: Long = System.currentTimeMillis() - (30L * 24 * 60 * 60 * 1000),
    val customEndDate: Long = System.currentTimeMillis(),
    val fiscalYearStartMonth: String = "APRIL",
    val currencySymbol: String = "₹"
)

/**
 * Sliced UI state for Tab 2: Full Database Backup & Disaster Recovery.
 */
@Immutable
data class PortabilityBackupUiState(
    val showRestoreDialog: Boolean = false,
    val pendingRestoreMode: RestoreMode = RestoreMode.FULL_RESTORE,
    val activeAccountCount: Int = 0,
    val categoryCount: Int = 0,
    val transactionCount: Int = 0,
    val lastBackupTimestamp: Long? = null,
    val localBackups: List<LocalBackupItem> = emptyList(),
    val backupProgress: BackupProgressUiState = BackupProgressUiState(),
    val isEncryptionEnabled: Boolean = false,
    val fiscalYearLabel: String = ""
)

/**
 * Sliced UI state for Tab 3: Bank Statement Import & Ingestion Wizard.
 */
@Immutable
data class PortabilityImportUiState(
    val importStep: Int = 1, // 1: Pick File & Account, 2: Map Columns & Category, 3: Preview & Commit
    val selectedTargetAccountId: Long? = null,
    val selectedFallbackCategoryId: Long? = null,
    val columnMapping: StatementColumnMapping = StatementColumnMapping(),
    val sampleRows: List<List<String>> = emptyList(),
    val importPreview: StatementImportPreview? = null,
    val activeAccounts: List<AccountEntity> = emptyList(),
    val expenseCategories: List<AccountEntity> = emptyList(),
    val incomeCategories: List<AccountEntity> = emptyList(),
    val currencySymbol: String = "₹"
)

