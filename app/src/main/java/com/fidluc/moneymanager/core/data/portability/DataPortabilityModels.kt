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
    val depreciationSchedules: List<DepreciationScheduleBackupDto> = emptyList(),
    val investmentPositions: List<InvestmentPositionBackupDto> = emptyList(),
    val investmentTrades: List<InvestmentTradeBackupDto> = emptyList(),
    val corporateActions: List<CorporateActionBackupDto> = emptyList(),
    val debtLoans: List<DebtLoanBackupDto> = emptyList(),
    val goals: List<GoalBackupDto> = emptyList(),
    val recurringTransactions: List<RecurringTransactionBackupDto> = emptyList(),
    val transactionBookmarks: List<TransactionBookmarkBackupDto> = emptyList()
)

@Serializable
data class AccountBackupDto(
    val id: Long,
    val parentId: Long?,
    val defaultEnvelopeId: Long? = null,
    val name: String,
    val type: String,
    val subType: String,
    val currency: String,
    val isActive: Boolean,
    val notes: String,
    val creditLimit: Double,
    val billingCycleDay: Int,
    val paymentDueDay: Int = 0,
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
    val rolloverMode: String = "ACCUMULATE",
    val envelopeType: String = "SPENDING",
    val isProtected: Boolean = false,
    val orderIndex: Int,
    val isArchived: Boolean,
    val createdAt: Long
)

@Serializable
data class EnvelopeRuleBackupDto(
    val id: Long,
    val incomeCategoryId: Long = 0L,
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
    val transferToEnvelopeId: Long? = null,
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
data class DepreciationScheduleBackupDto(
    val id: Long,
    val assetId: Long,
    val periodIndex: Int,
    val periodTimestamp: Long,
    val depreciationAmount: Double,
    val accumulatedDepreciation: Double,
    val bookValue: Double,
    val isExecuted: Boolean = false,
    val executedJournalId: Long? = null
)

@Serializable
data class InvestmentPositionBackupDto(
    val id: Long,
    val accountId: Long,
    val symbol: String,
    val name: String,
    val assetType: String = "EQUITY",
    val intentTag: String = "LONG_TERM",
    val quantity: Double,
    val averageBuyPrice: Double,
    val currentPrice: Double,
    val unrealizedPnl: Double = 0.0,
    val currency: String = "INR",
    val updatedAt: Long = System.currentTimeMillis(),
    val sinkingFundAssetId: Long? = null,
    val interestRate: Double = 0.0,
    val maturityDate: Long? = null,
    val startDate: Long = 0L,
    val compoundingFrequency: String = "QUARTERLY",
    val isCumulative: Boolean = true,
    val faceValue: Double = 0.0,
    val payoutBankAccountId: Long? = null,
    val notes: String = ""
)

@Serializable
data class InvestmentTradeBackupDto(
    val id: Long,
    val accountId: Long,
    val symbol: String,
    val companyName: String,
    val assetType: String = "EQUITY",
    val intentTag: String = "LONG_TERM",
    val tradeType: String,
    val tradeTimestamp: Long,
    val exitTimestamp: Long? = null,
    val quantity: Double,
    val entryPrice: Double,
    val exitPrice: Double = 0.0,
    val brokerageFee: Double = 0.0,
    val stt: Double = 0.0,
    val stampDuty: Double = 0.0,
    val exchangeTurnoverFee: Double = 0.0,
    val gst: Double = 0.0,
    val dpCharges: Double = 0.0,
    val totalCharges: Double = 0.0,
    val grossPnl: Double = 0.0,
    val netPnl: Double = 0.0,
    val tradeStatus: String = "CLOSED",
    val journalId: Long? = null,
    val sinkingFundAssetId: Long? = null,
    val notes: String = ""
)

@Serializable
data class CorporateActionBackupDto(
    val id: Long,
    val positionId: Long,
    val actionType: String,
    val timestamp: Long,
    val ratioNumerator: Double = 1.0,
    val ratioDenominator: Double = 1.0,
    val cashAmount: Double = 0.0,
    val quantityDelta: Double = 0.0,
    val journalId: Long? = null,
    val notes: String = ""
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
data class GoalBackupDto(
    val id: Long,
    val name: String,
    val targetAmount: Double,
    val savedAmount: Double = 0.0,
    val targetDate: Long? = null,
    val envelopeId: Long? = null,
    val iconName: String = "flag",
    val colorHex: String = "#10B981",
    val isCompleted: Boolean = false,
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

@Serializable
data class RecurringTransactionBackupDto(
    val id: Long,
    val title: String,
    val amount: Double,
    val fromAccountId: Long,
    val toAccountId: Long,
    val envelopeId: Long? = null,
    val frequency: String,
    val interval: Int = 1,
    val nextDueDate: Long,
    val lastExecutedDate: Long? = null,
    val autoPost: Boolean = false,
    val isReminderEnabled: Boolean = true,
    val reminderDaysBefore: Int = 1,
    val isActive: Boolean = true,
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis()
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

/**
 * Metadata representation of a locally stored quick database backup.
 */
data class LocalBackupItem(
    val fileName: String,
    val file: java.io.File,
    val sizeBytes: Long,
    val timestamp: Long,
    val isEncrypted: Boolean
)

/**
 * UI state for tracking asynchronous backup, export, and restore operations with live progress.
 */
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
 * Result metrics after executing an incremental SQLite ATTACH merge.
 */
data class DatabaseMergeResult(
    val isSuccess: Boolean,
    val importedTransactionsCount: Int = 0,
    val skippedDuplicatesCount: Int = 0,
    val newAccountsCount: Int = 0,
    val message: String = ""
)
