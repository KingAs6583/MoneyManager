package com.fidluc.moneymanager.data.database.model

import androidx.compose.runtime.Immutable
import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Relation
import com.fidluc.moneymanager.data.database.entity.AssetHoldingEntity
import com.fidluc.moneymanager.data.database.entity.DepreciationScheduleEntity
import com.fidluc.moneymanager.data.database.entity.JournalEntryEntity
import com.fidluc.moneymanager.data.database.entity.LedgerEntryEntity

/**
 * Lightweight tuple for account balances calculated directly in SQLite.
 * Avoids loading full LedgerEntry entities into Kotlin heap memory.
 */
@Immutable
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
@Immutable
data class EnvelopeBalanceTuple(
    @ColumnInfo(name = "envelope_id") val envelopeId: Long,
    @ColumnInfo(name = "envelope_name") val envelopeName: String,
    @ColumnInfo(name = "color_hex", defaultValue = "#10B981") val colorHex: String = "#10B981",
    @ColumnInfo(name = "icon_name", defaultValue = "Envelope") val iconName: String = "Envelope",
    @ColumnInfo(name = "monthly_target") val monthlyTarget: Double = 0.0,
    @ColumnInfo(name = "cap_amount", defaultValue = "0.0") val capAmount: Double = 0.0,
    @ColumnInfo(name = "target_date") val targetDate: Long? = null,
    @ColumnInfo(name = "floor_amount", defaultValue = "0.0") val floorAmount: Double = 0.0,
    @ColumnInfo(name = "linked_account_id") val linkedAccountId: Long? = null,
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
 * Rich envelope cash movement item joining journal entry description and target envelope name.
 */
@Immutable
data class EnvelopeMovementLedgerItem(
    @ColumnInfo(name = "id") val id: Long,
    @ColumnInfo(name = "envelope_id") val envelopeId: Long,
    @ColumnInfo(name = "journal_entry_id") val journalEntryId: Long? = null,
    @ColumnInfo(name = "amount") val amount: Double,
    @ColumnInfo(name = "transfer_to_envelope_id") val transferToEnvelopeId: Long? = null,
    @ColumnInfo(name = "transfer_envelope_name") val transferEnvelopeName: String? = null,
    @ColumnInfo(name = "timestamp") val timestamp: Long,
    @ColumnInfo(name = "notes") val notes: String = "",
    @ColumnInfo(name = "journal_description") val journalDescription: String? = null,
    @ColumnInfo(name = "journal_source_type") val journalSourceType: String? = null,
    @ColumnInfo(name = "movement_source") val movementSource: String = "SYSTEM"
)

/**
 * Complete transaction with all double-entry line item legs.
 */
@Immutable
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
    @ColumnInfo(name = "unit_price") val unitPrice: Double = 0.0,
    @ColumnInfo(name = "current_market_rate") val currentMarketRate: Double = 0.0,
    @ColumnInfo(name = "accumulated_depreciation") val accumulatedDepreciation: Double,
    @ColumnInfo(name = "net_book_value") val netBookValue: Double,
    @ColumnInfo(name = "include_in_net_worth") val includeInNetWorth: Boolean = true,
    @ColumnInfo(name = "lifetime_maintenance_cost") val lifetimeMaintenanceCost: Double = 0.0
)

/**
 * Summary tuple for an asset's earmarked Sinking Fund investment basket.
 */
data class SinkingFundBasketSummaryTuple(
    @ColumnInfo(name = "total_current_value") val totalCurrentValue: Double = 0.0,
    @ColumnInfo(name = "total_invested_amount") val totalInvestedAmount: Double = 0.0,
    @ColumnInfo(name = "total_unrealized_pnl") val totalUnrealizedPnl: Double = 0.0,
    @ColumnInfo(name = "holding_count") val holdingCount: Int = 0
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
    @ColumnInfo(name = "tx_count") val transactionCount: Int,
    @ColumnInfo(name = "budget_target_monthly") val budgetTargetMonthly: Double = 0.0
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
    @ColumnInfo(name = "asset_id") val assetId: Long? = null,
    @ColumnInfo(name = "counterparty_name") val counterpartyName: String,
    @ColumnInfo(name = "debt_type") val debtType: DebtType,
    @ColumnInfo(name = "principal_amount") val principalAmount: Double,
    @ColumnInfo(name = "interest_rate") val interestRate: Double,
    @ColumnInfo(name = "interest_type") val interestType: InterestCalculationType = InterestCalculationType.REDUCING,
    @ColumnInfo(name = "tenure_months") val tenureMonths: Int? = null,
    @ColumnInfo(name = "payment_due_day") val paymentDueDay: Int? = null,
    @ColumnInfo(name = "emi_amount") val emiAmount: Double? = null,
    @ColumnInfo(name = "start_date") val startDate: Long,
    @ColumnInfo(name = "due_date") val dueDate: Long?,
    @ColumnInfo(name = "status") val status: DebtStatus,
    @ColumnInfo(name = "notes") val notes: String,
    @ColumnInfo(name = "current_balance") val currentBalance: Double,
    @ColumnInfo(name = "asset_name") val assetName: String? = null,
    @ColumnInfo(name = "last_payment_timestamp") val lastPaymentTimestamp: Long? = null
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
    val brokerBadges: List<BrokerLotBadge>,
    val isSinkingFundEarmarked: Boolean = false,
    val isFixedIncome: Boolean = false,
    val interestRate: Double = 0.0,
    val maturityDate: Long? = null,
    val accruedInterest: Double = 0.0,
    val positionId: Long = 0L,
    val isCumulative: Boolean = true,
    val compoundingFrequency: String = "",
    val payoutBankAccountId: Long? = null,
    val startDate: Long? = null,
    val priceUpdatedAt: Long = 0L
)

/**
 * Period-scoped spending tuple for subcategories.
 * Fields aligned to 64-byte CPU cache lines (Long, Double, Reference).
 */
@Immutable
data class SubcategorySpendingTuple(
    @ColumnInfo(name = "account_id") val accountId: Long,
    @ColumnInfo(name = "account_name") val accountName: String,
    @ColumnInfo(name = "period_spent") val periodSpent: Double
)

/**
 * Summary tuple for long-term investments calculation (cost basis, current market value, earliest buy date).
 */
@Immutable
data class LongTermSummaryTuple(
    @ColumnInfo(name = "totalCostBasis") val totalCostBasis: Double = 0.0,
    @ColumnInfo(name = "totalCurrentValue") val totalCurrentValue: Double = 0.0,
    @ColumnInfo(name = "earliestBuyDate") val earliestBuyDate: Long? = null,
    @ColumnInfo(name = "holdingCount") val holdingCount: Int = 0
)

/**
 * Monthly aggregation tuple for historical multi-month trend analysis.
 */
@Immutable
data class MonthlyAggregationTuple(
    @ColumnInfo(name = "monthKey") val monthKey: String,
    @ColumnInfo(name = "total") val total: Double
)

/**
 * Aggregated prepaid tax credits (Advance Tax & TDS) computed directly in SQLite.
 */
@Immutable
data class PrepaidTaxTotalsTuple(
    @ColumnInfo(name = "advanceTaxPaid") val advanceTaxPaid: Double = 0.0,
    @ColumnInfo(name = "tdsWithheld") val tdsWithheld: Double = 0.0
)

/**
 * Category-by-month aggregation tuple for compact Split sparklines in a single query.
 */
@Immutable
data class CategoryMonthlyTuple(
    @ColumnInfo(name = "category_id") val categoryId: Long,
    @ColumnInfo(name = "monthKey") val monthKey: String,
    @ColumnInfo(name = "total_amount") val totalAmount: Double
)

/**
 * Period cash disposition summary (capital deployed to investments & debt principal paid).
 */
@Immutable
data class CashDispositionTuple(
    @ColumnInfo(name = "invested_amount") val investedAmount: Double = 0.0,
    @ColumnInfo(name = "debt_paid_amount") val debtPaidAmount: Double = 0.0
)

/**
 * Single largest expense transaction in a period (spike driver).
 */
@Immutable
data class TopExpenseDriverTuple(
    @ColumnInfo(name = "journal_id") val journalId: Long,
    @ColumnInfo(name = "description") val description: String,
    @ColumnInfo(name = "amount") val amount: Double,
    @ColumnInfo(name = "timestamp") val timestamp: Long
)



