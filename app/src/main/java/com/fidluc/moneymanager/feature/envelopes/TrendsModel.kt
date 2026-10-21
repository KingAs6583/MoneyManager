package com.fidluc.moneymanager.feature.envelopes

/**
 * Data structures for Month-over-Month financial intelligence and category trends.
 */
data class CategoryTrendItem(
    val categoryId: Long,
    val categoryName: String,
    val currentAmount: Double,
    val previousAmount: Double,
    val deltaPercent: Double?,
    val isNew: Boolean = false
)

data class CreditCardAggregateUtilization(
    val hasCards: Boolean = false,
    val totalLimit: Double = 0.0,
    val totalUsed: Double = 0.0,
    val utilizationPercent: Double = 0.0
)

data class MonthTrendsData(
    val selectedYear: Int = 0,
    val selectedMonth: Int = 0, // 1..12
    val monthTitle: String = "",
    val isCurrentMonth: Boolean = true,
    val dayProgressText: String = "",
    val isEmptyMonth: Boolean = false,
    // Current Month Metrics
    val currentIncome: Double = 0.0,
    val currentExpense: Double = 0.0,
    val currentNet: Double = 0.0,
    val currentSavingsRate: Double = 0.0,
    // Previous Month Metrics
    val previousIncome: Double = 0.0,
    val previousExpense: Double = 0.0,
    val previousNet: Double = 0.0,
    val previousSavingsRate: Double = 0.0,
    // Deltas
    val incomeDeltaPercent: Double? = null,
    val expenseDeltaPercent: Double? = null,
    val savingsRateDeltaPoints: Double = 0.0,
    // Breakdown
    val topCategories: List<CategoryTrendItem> = emptyList(),
    // Credit Cards
    val creditCardUtilization: CreditCardAggregateUtilization = CreditCardAggregateUtilization()
)
