package com.fidluc.moneymanager.data.database.model

import androidx.compose.runtime.Immutable
import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Relation
import com.fidluc.moneymanager.data.database.entity.AssetHoldingEntity
import com.fidluc.moneymanager.data.database.entity.DepreciationScheduleEntity
import com.fidluc.moneymanager.data.database.entity.InvestmentPositionEntity
import com.fidluc.moneymanager.data.database.entity.JournalEntryEntity
import com.fidluc.moneymanager.data.database.entity.LedgerEntryEntity

/**
 * Lightweight tuple for account balances calculated directly in SQLite.
 * Avoids loading full LedgerEntry entities into Kotlin heap memory.
 */
data class AccountBalanceTuple(
    @ColumnInfo(name = "account_id") val accountId: Long,
    @ColumnInfo(name = "account_name") val accountName: String,
    @ColumnInfo(name = "account_type") val accountType: AccountType,
    @ColumnInfo(name = "account_sub_type") val accountSubType: AccountSubType,
    @ColumnInfo(name = "current_balance") val currentBalance: Double,
    @ColumnInfo(name = "total_debit") val totalDebit: Double,
    @ColumnInfo(name = "total_credit") val totalCredit: Double,
    @ColumnInfo(name = "include_in_net_worth") val includeInNetWorth: Boolean = true,
    @ColumnInfo(name = "display_percentage") val displayPercentage: Double = 100.0
)

/**
 * Lightweight tuple for virtual envelope balances calculated directly in SQLite.
 */
data class EnvelopeBalanceTuple(
    @ColumnInfo(name = "envelope_id") val envelopeId: Long,
    @ColumnInfo(name = "envelope_name") val envelopeName: String,
    @ColumnInfo(name = "color_hex", defaultValue = "#10B981") val colorHex: String = "#10B981",
    @ColumnInfo(name = "icon_name", defaultValue = "Envelope") val iconName: String = "Envelope",
    @ColumnInfo(name = "monthly_target") val monthlyTarget: Double = 0.0,
    @ColumnInfo(name = "cap_amount", defaultValue = "0.0") val capAmount: Double = 0.0,
    @ColumnInfo(
        name = "rollover_mode",
        defaultValue = "'ACCUMULATE'"
    ) val rolloverMode: RolloverMode = RolloverMode.ACCUMULATE,
    @ColumnInfo(
        name = "envelope_type",
        defaultValue = "'SPENDING'"
    ) val envelopeType: EnvelopeType = EnvelopeType.SPENDING,
    @ColumnInfo(name = "is_protected", defaultValue = "0") val isProtected: Boolean = false,
    @ColumnInfo(name = "current_balance") val currentBalance: Double,
    @ColumnInfo(name = "total_allocated") val totalAllocated: Double,
    @ColumnInfo(name = "total_spent") val totalSpent: Double
)

/**
 * Complete transaction with all double-entry line item legs.
 */
data class JournalWithLegs(
    @Embedded val journal: JournalEntryEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "journal_id"
    )
    val legs: List<LedgerEntryEntity>
)

/**
 * Capitalized physical asset with its pre-computed depreciation schedules.
 */
data class AssetWithSchedules(
    @Embedded val asset: AssetHoldingEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "asset_id"
    )
    val schedules: List<DepreciationScheduleEntity>
)

/**
 * Lightweight transaction summary for high-performance list rendering.
 */
data class TransactionSummaryTuple(
    @ColumnInfo(name = "id") val journalId: Long,
    @ColumnInfo(name = "timestamp") val timestamp: Long,
    @ColumnInfo(name = "description") val description: String,
    @ColumnInfo(name = "source_type") val sourceType: SourceType,
    @ColumnInfo(name = "total_amount") val totalAmount: Double
)

/**
 * Net book value tuple for capitalized physical assets.
 */
data class AssetBookValueTuple(
    @ColumnInfo(name = "asset_id") val assetId: Long,
    @ColumnInfo(name = "name") val name: String,
    @ColumnInfo(name = "category") val category: AssetCategory = AssetCategory.OTHER,
    @ColumnInfo(name = "quantity") val quantity: Double = 1.0,
    @ColumnInfo(name = "unit") val unit: String = "UNITS",
    @ColumnInfo(name = "purity") val purity: String = "",
    @ColumnInfo(name = "purchase_cost") val purchaseCost: Double,
    @ColumnInfo(name = "accumulated_depreciation") val accumulatedDepreciation: Double,
    @ColumnInfo(name = "net_book_value") val netBookValue: Double,
    @ColumnInfo(name = "include_in_net_worth") val includeInNetWorth: Boolean = true,
    @ColumnInfo(name = "lifetime_maintenance_cost") val lifetimeMaintenanceCost: Double = 0.0
)

/**
 * Credit card utilization and billing cycle summary.
 */
data class CreditCardUtilizationTuple(
    @ColumnInfo(name = "account_id") val accountId: Long,
    @ColumnInfo(name = "account_name") val accountName: String,
    @ColumnInfo(name = "credit_limit") val creditLimit: Double,
    @ColumnInfo(name = "current_balance") val currentBalance: Double,
    @ColumnInfo(name = "billing_cycle_day") val billingCycleDay: Int,
    @ColumnInfo(name = "payment_due_day") val paymentDueDay: Int
) {
    val availableCredit: Double get() = (creditLimit - currentBalance).coerceAtLeast(0.0)
    val utilizationPercentage: Double
        get() = if (creditLimit > 0.0) ((currentBalance / creditLimit) * 100.0).coerceAtLeast(0.0) else 0.0
}

/**
 * Category spending summary for statistics and reports.
 */
data class CategorySpendingTuple(
    @ColumnInfo(name = "category_id") val categoryId: Long,
    @ColumnInfo(name = "category_name") val categoryName: String,
    @ColumnInfo(name = "total_amount") val totalAmount: Double,
    @ColumnInfo(name = "tx_count") val transactionCount: Int
)

/**
 * Daily cash flow aggregate for charts and calendar views.
 */
data class DailyCashFlowTuple(
    @ColumnInfo(name = "date_key") val dateKey: String,
    @ColumnInfo(name = "income_amount") val incomeAmount: Double,
    @ColumnInfo(name = "expense_amount") val expenseAmount: Double
)

/**
 * Personal loan/debt tuple with native double-entry ledger balance aggregation.
 */
data class DebtLoanSummaryTuple(
    @ColumnInfo(name = "id") val id: Long,
    @ColumnInfo(name = "account_id") val accountId: Long,
    @ColumnInfo(name = "counterparty_name") val counterpartyName: String,
    @ColumnInfo(name = "debt_type") val debtType: DebtType,
    @ColumnInfo(name = "principal_amount") val principalAmount: Double,
    @ColumnInfo(name = "interest_rate") val interestRate: Double,
    @ColumnInfo(name = "start_date") val startDate: Long,
    @ColumnInfo(name = "due_date") val dueDate: Long?,
    @ColumnInfo(name = "status") val status: DebtStatus,
    @ColumnInfo(name = "notes") val notes: String,
    @ColumnInfo(name = "current_balance") val currentBalance: Double
)

/**
 * Broker lot holding fragment for multi-broker badges.
 */
@Immutable
data class BrokerLotBadge(
    val accountId: Long,
    val brokerName: String,
    val quantity: Double,
    val averageBuyPrice: Double
)

/**
 * Aggregated scrip holding combining identical stocks across all brokers.
 */
@Immutable
data class AggregatedHolding(
    val symbol: String,
    val name: String,
    val assetType: String,
    val totalQuantity: Double,
    val weightedAveragePrice: Double,
    val currentPrice: Double,
    val totalInvestedAmount: Double,
    val currentMarketValue: Double,
    val unrealizedPnl: Double,
    val returnPercentage: Double,
    val brokerBadges: List<BrokerLotBadge>
)

