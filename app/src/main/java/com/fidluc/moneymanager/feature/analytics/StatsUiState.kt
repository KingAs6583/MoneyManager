package com.fidluc.moneymanager.feature.analytics

import androidx.compose.runtime.Immutable
import com.fidluc.moneymanager.data.database.model.CreditCardUtilizationTuple
import com.fidluc.moneymanager.data.database.model.TopExpenseDriverTuple
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

enum class BreakdownDomain {
    EXPENSES,
    INCOME
}

enum class TrendsChartMode {
    BAR,
    LINE,
    COMBO
}

@Immutable
data class CategoryBreakdownItem(
    val categoryId: Long,
    val categoryName: String,
    val totalAmount: Double,
    val transactionCount: Int,
    val percentage: Double,
    val deltaPctVsPrev: Double = 0.0,
    val isNewInPeriod: Boolean = false,
    val formattedPercentage: String = "",
    val formattedDelta: String = "",
    val sparklinePoints: ImmutableList<Double> = persistentListOf(),
    val scaledBudget: Double = 0.0,
    val budgetRatio: Float = 0f,
    val isOverBudget: Boolean = false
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
data class HealthScoreBreakdown(
    val savingsPts: Int = 0,
    val runwayPts: Int = 0,
    val debtPts: Int = 0,
    val creditPts: Int = 0,
    val topActionTip: String = "",
    val hasFinancialActivity: Boolean = false
)

@Immutable
data class NetWorthTrajectory(
    val monthLabels: ImmutableList<String> = persistentListOf(),
    val values: DoubleArray = DoubleArray(0),
    val delta6M: Double = 0.0
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is NetWorthTrajectory) return false
        return monthLabels == other.monthLabels &&
                values.contentEquals(other.values) &&
                delta6M == other.delta6M
    }

    override fun hashCode(): Int {
        var result = monthLabels.hashCode()
        result = 31 * result + values.contentHashCode()
        result = 31 * result + delta6M.hashCode()
        return result
    }
}

@Immutable
data class StatsOverviewUiState(
    val netWorth: Double = 0.0,
    val totalAssets: Double = 0.0,
    val totalLiabilities: Double = 0.0,
    val liquidCash: Double = 0.0,
    val creditCards: ImmutableList<CreditCardUtilizationTuple> = persistentListOf(),

    // Health Scorecard (Composite 0-100)
    val healthScore: Int = 0,
    val healthGrade: String = "-",
    val healthStatusLabel: String = "No Data Yet",
    val scoreBreakdown: HealthScoreBreakdown = HealthScoreBreakdown(),

    // Monthly Digest (last closed month)
    val digestMonthLabel: String = "",
    val digestIncome: Double = 0.0,
    val digestExpenses: Double = 0.0,
    val digestSaved: Double = 0.0,
    val digestSavingsRate: Double = 0.0,
    val digestNetWorthDelta: Double = 0.0,
    val trajectoryTimeframe: TrendsTimeframe = TrendsTimeframe.SIX_M,

    // KPI Trends (reference month vs previous month)
    val prevMonthIncome: Double = 0.0,
    val prevMonthExpenses: Double = 0.0,
    val liquidCashDays: Double = 0.0,
    val creditUtilizationPct: Double = 0.0,
    val isMtdFallback: Boolean = false,

    // Trading Intel
    val swingRealizedPnl: Double = 0.0,
    val swingClosedTradeCount: Int = 0,
    val longTermCagr: Double? = null,
    val longTermHoldingCount: Int = 0,
    val longTermCostBasis: Double = 0.0,
    val longTermCurrentValue: Double = 0.0,
    val isSimpleReturn: Boolean = false,
    val netWorthTrajectory: NetWorthTrajectory = NetWorthTrajectory(),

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
    val items: ImmutableList<CategoryBreakdownItem> = persistentListOf(),
    val totalAmount: Double = 0.0,
    val selectedCategory: CategoryBreakdownItem? = null,
    val isLoading: Boolean = false,

    val monthlyIncome: Double = 0.0,
    val monthlyExpenses: Double = 0.0,
    val netBalance: Double = 0.0,
    val avgDailySpend: Double = 0.0,
    val elapsedDays: Int = 30,
    val daysInMonth: Int = 30,

    val preset: SplitPeriodPreset = SplitPeriodPreset.MONTH,
    val comparisonBaseline: ComparisonBaseline = ComparisonBaseline.PREV_PERIOD,
    val comparisonLabel: String = "vs prev month",
    val totalDeltaPct: Double? = null,
    val formattedTotalDelta: String = "",
    val customRange: Pair<Long, Long>? = null,
    val customCompRange: Pair<Long, Long>? = null,
    val projectedTotal: Double? = null,
    val paceDeltaPct: Double? = null,
    val investedTotal: Double = 0.0,
    val debtPaidTotal: Double = 0.0,
    val isOngoing: Boolean = false
)

/**
 * Single period point (month or week) for historical trend analysis.
 */
@Immutable
data class MonthlyTrendPoint(
    val monthKey: String = "",
    val monthLabel: String,
    val income: Double,
    val expenses: Double,
    val savingsRate: Double,
    val netSurplus: Double = income - expenses,
    val startTime: Long = 0L,
    val endTime: Long = 0L,
    val formattedSavingsRate: String = ""
)

@Immutable
data class CategoryMoverItem(
    val categoryName: String,
    val deltaAmount: Double,
    val deltaPct: Double,
    val isExpense: Boolean
)

@Immutable
data class PeriodComparisonUiState(
    val labelA: String = "",
    val labelB: String = "",
    val incomeDelta: Double = 0.0,
    val expenseDelta: Double = 0.0,
    val netDelta: Double = 0.0,
    val rateDeltaPp: Double = 0.0,
    val formattedRateDelta: String = "",
    val topMovers: ImmutableList<CategoryMoverItem> = persistentListOf()
)

/**
 * Sliced UI State for the Trends Tab.
 */
@Immutable
data class StatsTrendsUiState(
    val trendPoints: ImmutableList<MonthlyTrendPoint> = persistentListOf(),
    val bestSavingsMonthIndex: Int = -1,
    val worstSavingsMonthIndex: Int = -1,
    val avgMonthlySpend: Double = 0.0,
    val avgSavingsRate: Double = 0.0,
    val netSixMonthSurplus: Double = 0.0,
    val isLoading: Boolean = false,
    val timeframe: TrendsTimeframe = TrendsTimeframe.SIX_M,
    val timeframeLabel: String = "Last 6 Months",
    val isWeekly: Boolean = false,
    val customRange: Pair<Long, Long>? = null,
    val hasData: Boolean = false,
    val expenseVsPrevPct: Double? = null,
    val formattedExpenseVsPrev: String = "",
    val savingsVsAvgPp: Double? = null,
    val formattedSavingsVsAvg: String = "",
    val formattedAvgSavingsRate: String = "",
    val customPeriodComparison: PeriodComparisonUiState? = null,
    val investedTotal: Double = 0.0,
    val debtPaidTotal: Double = 0.0
)

@Immutable
data class ExpandedTrendDetail(
    val key: String? = null,
    val topCategories: ImmutableList<CategoryBreakdownItem> = persistentListOf(),
    val biggestPurchase: TopExpenseDriverTuple? = null
)

@Immutable
data class CategoryTrendBar(
    val label: String,
    val amount: Double
)
