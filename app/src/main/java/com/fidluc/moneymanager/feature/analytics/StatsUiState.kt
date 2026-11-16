package com.fidluc.moneymanager.feature.analytics

import androidx.compose.runtime.Immutable
import com.fidluc.moneymanager.data.database.model.CreditCardUtilizationTuple

enum class BreakdownDomain {
    EXPENSES,
    INCOME
}

@Immutable
data class WealthAssetAllocation(
    val cashVal: Double = 0.0,
    val physicalVal: Double = 0.0,
    val portfolioVal: Double = 0.0,
    val debtVal: Double = 0.0,
    val cashPct: Int = 0,
    val physicalPct: Int = 0,
    val portfolioPct: Int = 0,
    val debtPct: Int = 0
)

@Immutable
data class CategoryBreakdownItem(
    val categoryId: Long,
    val categoryName: String,
    val totalAmount: Double,
    val transactionCount: Int,
    val percentage: Double,
    val deltaPctVsPrev: Double = 0.0
)

/**
 * Health status indicators for scorecard KPIs.
 */
enum class HealthStatus {
    HEALTHY,
    WARNING,
    CRITICAL,
    NEUTRAL
}

/**
 * Sliced UI State for the Overview Financial Health Scorecard.
 * Houses:
 * - Net Worth, Assets, Liabilities, Liquid Cash
 * - Monthly Digest narrative (last closed month)
 * - 6 Health KPIs with trends vs previous month (Savings Rate, Burn Rate, Net Worth Δ, Liquid Cash Days, Debt Velocity, Credit Utilization)
 * - Trading & Investment Intel (Swing Realized P&L, Long-Term CAGR/Return)
 */
@Immutable
data class StatsOverviewUiState(
    val netWorth: Double = 0.0,
    val totalAssets: Double = 0.0,
    val totalLiabilities: Double = 0.0,
    val liquidCash: Double = 0.0,
    val creditCards: List<CreditCardUtilizationTuple> = emptyList(),

    // Health Scorecard (Composite 0-100)
    val healthScore: Int = 0,
    val healthGrade: String = "A",
    val healthStatusLabel: String = "Strong",

    // Monthly Digest (last closed month)
    val digestMonthLabel: String = "",
    val digestIncome: Double = 0.0,
    val digestExpenses: Double = 0.0,
    val digestSaved: Double = 0.0,
    val digestSavingsRate: Double = 0.0,
    val digestNetWorthDelta: Double = 0.0,

    // KPI Trends (last closed month vs month before)
    val prevMonthIncome: Double = 0.0,
    val prevMonthExpenses: Double = 0.0,
    val liquidCashDays: Double = 0.0,
    val prevLiquidCashDays: Double = 0.0,
    val creditUtilizationPct: Double = 0.0,

    // Trading Intel
    val swingRealizedPnl: Double = 0.0,
    val swingClosedTradeCount: Int = 0,
    val longTermCagr: Double? = null,
    val longTermHoldingCount: Int = 0,
    val longTermCostBasis: Double = 0.0,
    val longTermCurrentValue: Double = 0.0,
    val isSimpleReturn: Boolean = false,

    val isLoading: Boolean = false
)

/**
 * Sliced UI State for the Monthly Category Breakdown.
 * Governed by the local Month Stepper (< Previous | Month | Next >).
 */
@Immutable
data class StatsBreakdownUiState(
    val monthLabel: String = "",
    val dateSubtitle: String = "",
    val canGoNext: Boolean = false,
    val domain: BreakdownDomain = BreakdownDomain.EXPENSES,
    val items: List<CategoryBreakdownItem> = emptyList(),
    val totalAmount: Double = 0.0,
    val selectedCategory: CategoryBreakdownItem? = null,
    val isLoading: Boolean = false,

    val monthlyIncome: Double = 0.0,
    val monthlyExpenses: Double = 0.0,
    val netBalance: Double = 0.0,
    val avgDailySpend: Double = 0.0,
    val daysInMonth: Int = 30
)

/**
 * Single month point for historical multi-month trends.
 */
@Immutable
data class MonthlyTrendPoint(
    val monthLabel: String,
    val income: Double,
    val expenses: Double,
    val savingsRate: Double
)

/**
 * Sliced UI State for the 6-Month Trends Tab.
 */
@Immutable
data class StatsTrendsUiState(
    val trendPoints: List<MonthlyTrendPoint> = emptyList(),
    val bestSavingsMonthIndex: Int = -1,
    val worstSavingsMonthIndex: Int = -1,
    val isLoading: Boolean = false
)

/**
 * Sliced UI State for the Taxation & Fiscal Snapshot Tab.
 */
@Immutable
data class StatsTaxSnapshotUiState(
    val fiscalYearLabel: String = "",
    val fiscalYearProgressPct: Float = 0f,
    val stcgRealized: Double = 0.0,
    val ltcgRealized: Double = 0.0,
    val estimatedTaxLiability: Double = 0.0,
    val advanceTaxPaid: Double = 0.0,
    val tdsWithheld: Double = 0.0,
    val totalPrepaidTax: Double = 0.0,
    val isRefundDue: Boolean = false,
    val netPayableOrRefund: Double = 0.0,
    val nextDueDateLabel: String = "",
    val daysUntilNextDue: Int = 0,
    val isLoading: Boolean = false
)
