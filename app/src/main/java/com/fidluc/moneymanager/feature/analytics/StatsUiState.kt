package com.fidluc.moneymanager.feature.analytics

import androidx.compose.runtime.Immutable
import com.fidluc.moneymanager.data.database.model.CategorySpendingTuple
import com.fidluc.moneymanager.data.database.model.DailyCashFlowTuple
import com.fidluc.moneymanager.data.database.model.EnvelopeBalanceTuple

enum class StatsTimeRange {
    MONTH,
    QUARTER,
    YEAR,
    ALL_TIME
}

enum class CategoryBreakdownMode {
    EXPENSES,
    INCOME
}

/**
 * Sliced UI State for Dashboard KPI Metric Summary & Period Selection
 */
@Immutable
data class StatsKpiUiState(
    val selectedTimeRange: StatsTimeRange = StatsTimeRange.MONTH,
    val rangeLabel: String = "",
    val fiscalYearStartMonth: String = "APRIL",
    val totalIncome: Double = 0.0,
    val totalExpense: Double = 0.0,
    val netSavings: Double = 0.0,
    val savingsRate: Double = 0.0,
    val inflowDeltaPct: Double = 0.0,
    val outflowDeltaPct: Double = 0.0,
    val isLoading: Boolean = false
)

/**
 * Sliced UI State for Daily Cash Flow Visual Charts
 */
@Immutable
data class StatsChartUiState(
    val dailyCashFlow: List<DailyCashFlowTuple> = emptyList(),
    val isLoading: Boolean = false
)

/**
 * Sliced UI State for Category Income/Expense Breakdown
 */
@Immutable
data class StatsCategoryBreakdownUiState(
    val categorySpending: List<CategorySpendingTuple> = emptyList(),
    val categoryIncome: List<CategorySpendingTuple> = emptyList(),
    val categoryBreakdownMode: CategoryBreakdownMode = CategoryBreakdownMode.EXPENSES,
    val isLoading: Boolean = false
) {
    val totalExpense: Double get() = categorySpending.sumOf { it.totalAmount }
    val totalIncome: Double get() = categoryIncome.sumOf { it.totalAmount }
}

/**
 * Sliced UI State for Virtual Envelopes Budget Overlay
 */
@Immutable
data class StatsEnvelopesUiState(
    val envelopeBalances: List<EnvelopeBalanceTuple> = emptyList(),
    val isLoading: Boolean = false
)
