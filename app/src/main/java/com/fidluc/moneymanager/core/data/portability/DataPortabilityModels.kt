package com.fidluc.moneymanager.core.data.portability

import kotlinx.serialization.Serializable

/**
 * Report types supported by the financial CSV exporter.
 */
enum class ReportType(val displayName: String, val filenamePrefix: String) {
    PNL("Profit & Loss (P&L)", "pnl_statement"),
    BALANCE_SHEET("Balance Sheet", "balance_sheet"),
    LEDGER_LOG("Detailed Ledger Audit", "ledger_transactions")
}

/**
 * Date range presets for scoped report generation.
 */
enum class DatePreset(val label: String) {
    CURRENT_FY("Current FY"),
    CURRENT_CY("Current Year"),
    THIS_MONTH("This Month"),
    LAST_MONTH("Last Month"),
    CUSTOM("Custom")
}

/**
 * Restore modes for system backups.
 */
enum class RestoreMode {
    FULL_RESTORE,
    MERGE_APPEND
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
    val dateFormat: String = "dd/MM/yyyy",
    val fallbackCategoryId: Long = 0L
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
    val fingerprint: String = ""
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
    val newRowsCount: Int
)

/**
 * Structured loss-free JSON payload for full database backup & restore.
 */
@Serializable
data class DatabaseBackupSnapshot(
    val exportedAt: Long = System.currentTimeMillis(),
    val appVersion: String = "1.0.0",
    val schemaVersion: Int = 1,
    val accounts: List<AccountBackupDto> = emptyList(),
    val journalEntries: List<JournalEntryBackupDto> = emptyList(),
    val ledgerEntries: List<LedgerEntryBackupDto> = emptyList(),
    val envelopes: List<EnvelopeBackupDto> = emptyList(),
    val envelopeRules: List<EnvelopeRuleBackupDto> = emptyList(),
    val envelopeTransactions: List<EnvelopeTransactionBackupDto> = emptyList(),
    val assetHoldings: List<AssetHoldingBackupDto> = emptyList(),
    val debtLoans: List<DebtLoanBackupDto> = emptyList(),
    val transactionBookmarks: List<TransactionBookmarkBackupDto> = emptyList()
)

@Serializable
data class AccountBackupDto(
    val id: Long,
    val parentId: Long?,
    val name: String,
    val type: String,
    val subType: String,
    val currency: String,
    val isActive: Boolean,
    val notes: String,
    val creditLimit: Double,
    val billingCycleDay: Int,
    val includeInNetWorth: Boolean = true,
    val displayPercentage: Double = 100.0
)

@Serializable
data class JournalEntryBackupDto(
    val id: Long,
    val timestamp: Long,
    val description: String,
    val referenceNo: String,
    val sourceType: String,
    val isVoided: Boolean,
    val reversalOfId: Long?,
    val linkedAssetId: Long?,
    val taxAmount: Double,
    val frictionalCost: Double
)

@Serializable
data class LedgerEntryBackupDto(
    val id: Long,
    val journalId: Long,
    val accountId: Long,
    val amount: Double,
    val entryType: String,
    val notes: String
)

@Serializable
data class EnvelopeBackupDto(
    val id: Long,
    val name: String,
    val colorHex: String,
    val iconName: String,
    val targetMonthlyBudget: Double,
    val capAmount: Double,
    val orderIndex: Int,
    val isArchived: Boolean,
    val createdAt: Long
)

@Serializable
data class EnvelopeRuleBackupDto(
    val id: Long,
    val envelopeId: Long,
    val ruleType: String,
    val allocationValue: Double,
    val priority: Int,
    val spilloverEnvelopeId: Long?,
    val isActive: Boolean
)

@Serializable
data class EnvelopeTransactionBackupDto(
    val id: Long,
    val envelopeId: Long,
    val journalEntryId: Long?,
    val amount: Double,
    val timestamp: Long,
    val notes: String
)

@Serializable
data class AssetHoldingBackupDto(
    val id: Long,
    val accountId: Long,
    val assetName: String,
    val category: String,
    val purchaseDate: Long,
    val purchaseCost: Double,
    val frictionalCost: Double,
    val salvageValue: Double,
    val usefulLifeMonths: Int,
    val depreciationMethod: String,
    val quantity: Double,
    val unit: String,
    val unitPrice: Double,
    val currentMarketRate: Double,
    val purity: String,
    val status: String,
    val reserveEnvelopeId: Long?,
    val includeInNetWorth: Boolean = true,
    val notes: String
)

@Serializable
data class DebtLoanBackupDto(
    val id: Long,
    val accountId: Long,
    val counterpartyName: String,
    val debtType: String,
    val principalAmount: Double,
    val interestRate: Double,
    val startDate: Long,
    val dueDate: Long?,
    val status: String,
    val notes: String
)

@Serializable
data class TransactionBookmarkBackupDto(
    val id: Long,
    val title: String,
    val amount: Double,
    val transactionType: String,
    val fromAccountId: Long,
    val toAccountId: Long,
    val envelopeId: Long?,
    val notes: String,
    val orderIndex: Int
)
