package com.fidluc.moneymanager.core.data.portability

import androidx.compose.runtime.Immutable
import com.fidluc.moneymanager.data.database.entity.StagedDuplicateStatus
import com.fidluc.moneymanager.data.database.entity.StagedTriageBucket
import com.fidluc.moneymanager.data.database.model.NarrationQuality
import com.fidluc.moneymanager.data.database.model.StatementMatchSource
import java.io.File

/**
 * Report types supported by the financial CSV & Excel exporters.
 */
enum class ReportType(val displayName: String, val filenamePrefix: String) {
    PNL("Profit & Loss (P&L)", "pnl_statement"),
    BALANCE_SHEET("Balance Sheet", "balance_sheet"),
    LEDGER_LOG("Detailed Ledger Audit", "ledger_transactions"),
    TAX_CAPITAL_GAINS("Capital Gains & Tax Summary", "tax_capital_gains"),
    CATEGORY_SPEND("Category Spend Summary", "category_spend"),
    FISCAL_YEAR_WORKBOOK("Fiscal-Year Workbook (.xlsx)", "fiscal_year_workbook")
}

/**
 * Date range presets for scoped report generation.
 */
enum class DatePreset(val label: String) {
    CURRENT_FY("Current FY"),
    LAST_FY("Previous FY"),
    CURRENT_CY("Current Year"),
    LAST_3_MONTHS("Last 3M"),
    THIS_MONTH("This Month"),
    LAST_MONTH("Last Month"),
    CUSTOM("Custom")
}

/**
 * How transaction amounts are represented in a bank statement CSV.
 */
enum class StatementAmountMode(val label: String) {
    SPLIT_DEBIT_CREDIT("Split Debit / Credit"),
    SINGLE_SIGNED_AMOUNT("Single Signed (+/-)"),
    AMOUNT_WITH_TYPE_COLUMN("Amount + Dr/Cr Column")
}

/**
 * Distinguishes between Bank (Asset) and Credit Card (Liability) statements
 * so sign conventions and bill-payment inflows are interpreted accurately.
 */
enum class StatementKind(val label: String) {
    BANK("Bank Statement"),
    CREDIT_CARD("Credit Card")
}

/**
 * Configuration mapping for CSV statement ingestion.
 */
data class StatementColumnMapping(
    val dateIndex: Int = 0,
    val descIndex: Int = 1,
    val debitIndex: Int = 2,
    val creditIndex: Int = 3,
    val balanceIndex: Int? = null,
    val amountTypeIndex: Int? = null,
    val referenceIndex: Int? = null,
    val amountMode: StatementAmountMode = StatementAmountMode.SPLIT_DEBIT_CREDIT,
    val headerRowIndex: Int = 0,
    val delimiter: Char = ',',
    val dateFormat: String = "dd/MM/yyyy",
    val fallbackCategoryId: Long = 0L,
    val fallbackIncomeCategoryId: Long = 0L,
    val sheetNames: List<String> = emptyList(),
    val selectedSheetIndex: Int = 0,
    val statementKind: StatementKind = StatementKind.BANK,
    val flipSigns: Boolean = false,
    val detectedFormat: String = "CSV"
)

/**
 * Represents a parsed row from an imported statement file.
 */
data class ParsedStatementRow(
    val timestamp: Long,
    val formattedDate: String,
    val description: String,
    val debitAmount: Double,
    val creditAmount: Double,
    val balance: Double? = null,
    val isDuplicate: Boolean = false,
    val fingerprint: String = "",
    val suggestedCategoryId: Long? = null,
    val suggestedCategoryName: String = "",
    val isIncluded: Boolean = true,
    val duplicateStatus: StagedDuplicateStatus = if (isDuplicate) StagedDuplicateStatus.EXACT_DUPLICATE else StagedDuplicateStatus.NONE,
    val matchedDescription: String? = null,
    val stagedId: Long = 0L,
    val rawDescription: String = description,
    val extractedReference: String? = null,
    val extractedMerchant: String? = null,
    val paymentRail: String? = null,
    val matchSource: StatementMatchSource = StatementMatchSource.NONE,
    val narrationQuality: NarrationQuality = NarrationQuality.CLEAR,
    val linkedAssetId: Long? = null,
    val linkedAssetName: String = "",
    val triageBucket: StagedTriageBucket = StagedTriageBucket.SANDBOX_GENERAL,
    val splitLoanPrincipal: Boolean = false
)

/**
 * Summary metrics of parsed statement rows for dry-run preview before commit.
 */
data class StatementImportPreview(
    val totalRows: Int,
    val validRows: List<ParsedStatementRow>,
    val totalInflow: Double,
    val totalOutflow: Double,
    val duplicateCount: Int,
    val newRowsCount: Int,
    val invalidDateCount: Int = 0
)

/**
 * Metadata representation of a locally stored quick database backup.
 */
data class LocalBackupItem(
    val fileName: String,
    val file: File,
    val sizeBytes: Long,
    val timestamp: Long,
    val isEncrypted: Boolean
)

/**
 * UI state for tracking asynchronous backup, export, and restore operations with live progress.
 */
@Immutable
data class BackupProgressUiState(
    val isProcessing: Boolean = false,
    val currentStep: String = "",
    val progress: Float = 0f,
    val isError: Boolean = false,
    val errorMessage: String? = null,
    val isSuccess: Boolean = false,
    val successMessage: String? = null
)

/**
 * Result metrics after executing a database restore.
 */
data class DatabaseRestoreResult(
    val isSuccess: Boolean,
    val accountsCount: Int = 0,
    val transactionsCount: Int = 0,
    val message: String = ""
)

/**
 * Relationship between an incoming backup's export version/device and the live database.
 */
enum class BackupVersionRelation {
    SAME_SNAPSHOT,
    OLDER_BACKUP,
    NEWER_BACKUP,
    DIFFERENT_DEVICE,
    LEGACY_UNVERSIONED
}

/**
 * Lightweight, O(1)-memory diff summary shown to the user before committing a .db merge.
 */
data class DatabaseMergePreview(
    val sessionFilePath: String,
    val liveExportVersion: Long,
    val backupExportVersion: Long,
    val backupExportedAt: Long,
    val isSameDevice: Boolean,
    val versionRelation: BackupVersionRelation,
    val newAccountsCount: Int,
    val updatedAccountsCount: Int,
    val newTransactionsCount: Int,
    val updatedTransactionsCount: Int,
    val duplicateTransactionsCount: Int,
    val blockingLinkedAssetCount: Int = 0,
    val accountRenameCollisions: List<String> = emptyList()
)

/**
 * Result metrics after executing an incremental SQLite ATTACH merge.
 */
data class DatabaseMergeResult(
    val isSuccess: Boolean,
    val importedTransactionsCount: Int = 0,
    val updatedTransactionsCount: Int = 0,
    val skippedDuplicatesCount: Int = 0,
    val newAccountsCount: Int = 0,
    val updatedAccountsCount: Int = 0,
    val message: String = ""
)
