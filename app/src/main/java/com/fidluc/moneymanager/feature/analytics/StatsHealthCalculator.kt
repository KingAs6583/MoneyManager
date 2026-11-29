package com.fidluc.moneymanager.feature.analytics

import com.fidluc.moneymanager.data.database.model.CategorySpendingTuple
import com.fidluc.moneymanager.data.database.model.LongTermSummaryTuple
import com.fidluc.moneymanager.data.database.model.MonthlyAggregationTuple
import kotlin.math.pow

internal data class HealthScoreResult(
    val score: Int,
    val grade: String,
    val statusLabel: String
)

/**
 * Pure, unit-testable financial health & portfolio return calculators for Stats & Analytics.
 */
internal object StatsHealthCalculator {

    private const val MILLIS_PER_DAY = 1000.0 * 60.0 * 60.0 * 24.0
    private const val DAYS_PER_YEAR = 365.25

    fun computeLiquidRunwayDays(liquidCash: Double, monthlyExpenses: Double): Double {
        if (liquidCash <= 0.0 || monthlyExpenses <= 0.0) return 0.0
        val dailyBurn = monthlyExpenses / 30.0
        return (liquidCash / dailyBurn).coerceAtLeast(0.0)
    }

    fun computeLongTermReturn(
        summary: LongTermSummaryTuple,
        nowMillis: Long = System.currentTimeMillis()
    ): Pair<Double?, Boolean> {
        val earliest = summary.earliestBuyDate
        if (summary.holdingCount <= 0 || summary.totalCostBasis <= 0.0 || earliest == null || earliest <= 0L) {
            return null to false
        }
        val holdingDays = ((nowMillis - earliest) / MILLIS_PER_DAY).coerceAtLeast(1.0)
        val holdingYears = holdingDays / DAYS_PER_YEAR
        return if (holdingYears >= 1.0) {
            val ratio = (summary.totalCurrentValue / summary.totalCostBasis).coerceAtLeast(0.0001)
            val cagr = (ratio.pow(1.0 / holdingYears) - 1.0) * 100.0
            cagr to false
        } else {
            val simpleReturn =
                ((summary.totalCurrentValue - summary.totalCostBasis) / summary.totalCostBasis) * 100.0
            simpleReturn to true
        }
    }

    fun computeHealthScore(
        savingsRate: Double,
        liquidCashDays: Double,
        totalAssets: Double,
        totalLiabilities: Double,
        creditUtilizationPct: Double
    ): HealthScoreResult {
        val srScore = if (savingsRate > 0.0) {
            40.0 * (savingsRate / 40.0).coerceIn(0.0, 1.0)
        } else {
            0.0
        }

        val runwayScore = 30.0 * (liquidCashDays / 180.0).coerceIn(0.0, 1.0)

        val debtRatio = if (totalAssets > 0.0) (totalLiabilities / totalAssets) else 0.0
        val debtScore = 15.0 * (1.0 - debtRatio).coerceIn(0.0, 1.0)
        val creditScore = if (creditUtilizationPct <= 30.0) {
            15.0
        } else {
            15.0 * (1.0 - ((creditUtilizationPct - 30.0) / 70.0)).coerceIn(0.0, 1.0)
        }

        val totalScore = (srScore + runwayScore + debtScore + creditScore).toInt().coerceIn(0, 100)
        val (grade, statusLabel) = when {
            totalScore >= 85 -> "A+" to "Exceptional"
            totalScore >= 75 -> "A" to "Excellent"
            totalScore >= 60 -> "B" to "Strong"
            totalScore >= 45 -> "C" to "Moderate"
            else -> "D" to "Needs Attention"
        }

        return HealthScoreResult(
            score = totalScore,
            grade = grade,
            statusLabel = statusLabel
        )
    }

    fun buildBreakdownItems(
        currentList: List<CategorySpendingTuple>,
        prevList: List<CategorySpendingTuple>,
        totalAmount: Double
    ): List<CategoryBreakdownItem> {
        val prevMap = prevList.associateBy { it.categoryId }
        return currentList.map { cat ->
            val prevAmount = prevMap[cat.categoryId]?.totalAmount ?: 0.0
            val deltaPct = when {
                prevAmount > 0.0 -> ((cat.totalAmount - prevAmount) / prevAmount) * 100.0
                cat.totalAmount > 0.0 -> 100.0
                else -> 0.0
            }
            val pct = if (totalAmount > 0.0) (cat.totalAmount / totalAmount) * 100.0 else 0.0
            CategoryBreakdownItem(
                categoryId = cat.categoryId,
                categoryName = cat.categoryName,
                totalAmount = cat.totalAmount,
                transactionCount = cat.transactionCount,
                percentage = pct,
                deltaPctVsPrev = deltaPct
            )
        }.sortedByDescending { it.totalAmount }
    }

    fun buildTrendsUiState(
        schedule: SixMonthSchedule,
        spendingTuples: List<MonthlyAggregationTuple>,
        incomeTuples: List<MonthlyAggregationTuple>
    ): StatsTrendsUiState {
        val spendingMap = spendingTuples.associate { it.monthKey to it.total }
        val incomeMap = incomeTuples.associate { it.monthKey to it.total }
        val points = schedule.windows.map { win ->
            val inc = incomeMap[win.key] ?: 0.0
            val exp = spendingMap[win.key] ?: 0.0
            val sr = if (inc > 0.0) ((inc - exp) / inc) * 100.0 else 0.0
            MonthlyTrendPoint(win.key, win.label, inc, exp, sr)
        }

        var bestIdx = -1
        var worstIdx = -1
        var maxSr = Double.NEGATIVE_INFINITY
        var minSr = Double.POSITIVE_INFINITY
        var activeMonths = 0
        var totalSpend = 0.0
        var totalIncome = 0.0

        points.forEachIndexed { idx, pt ->
            totalSpend += pt.expenses
            totalIncome += pt.income
            if (pt.income > 0.0 || pt.expenses > 0.0) {
                activeMonths++
                if (pt.savingsRate > maxSr) {
                    maxSr = pt.savingsRate
                    bestIdx = idx
                }
                if (pt.savingsRate < minSr) {
                    minSr = pt.savingsRate
                    worstIdx = idx
                }
            }
        }

        val divisor = activeMonths.coerceAtLeast(1)
        val avgSpend = totalSpend / divisor
        val avgSavingsRate =
            if (totalIncome > 0.0) ((totalIncome - totalSpend) / totalIncome) * 100.0 else 0.0

        return StatsTrendsUiState(
            trendPoints = points,
            bestSavingsMonthIndex = bestIdx,
            worstSavingsMonthIndex = worstIdx,
            avgMonthlySpend = avgSpend,
            avgSavingsRate = avgSavingsRate,
            netSixMonthSurplus = totalIncome - totalSpend,
            isLoading = false
        )
    }
}
