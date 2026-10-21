package com.fidluc.moneymanager.feature.dashboard

import androidx.compose.runtime.Immutable
import com.fidluc.moneymanager.core.ui.privacy.PrivacyScalerMode
import com.fidluc.moneymanager.database.model.CategorySpendingTuple
import com.fidluc.moneymanager.database.model.DailyCashFlowTuple
import com.fidluc.moneymanager.database.model.EnvelopeBalanceTuple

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
 * Single immutable UI state for the Stats & Charts Hub per jetpack-compose-viewmodel-standards.
 */
@Immutable
data class DashboardUiState(
    val selectedTimeRange: StatsTimeRange = StatsTimeRange.MONTH,
    val rangeLabel: String = "",
    val totalIncome: Double = 0.0,
    val totalExpense: Double = 0.0,
    val netSavings: Double = 0.0,
    val savingsRate: Double = 0.0,
    val inflowDeltaPct: Double = 0.0,
    val outflowDeltaPct: Double = 0.0,
    val dailyCashFlow: List<DailyCashFlowTuple> = emptyList(),
    val categorySpending: List<CategorySpendingTuple> = emptyList(),
    val categoryIncome: List<CategorySpendingTuple> = emptyList(),
    val categoryBreakdownMode: CategoryBreakdownMode = CategoryBreakdownMode.EXPENSES,
    val envelopeBalances: List<EnvelopeBalanceTuple> = emptyList(),
    val fiscalYearStartMonth: String = "APRIL",
    val privacyMode: PrivacyScalerMode = PrivacyScalerMode.NORMAL,
    val isLoading: Boolean = true,
    val userMessage: String? = null
)
