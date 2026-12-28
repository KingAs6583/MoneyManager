package com.fidluc.moneymanager.feature.analytics

import com.fidluc.moneymanager.data.database.model.CategoryMonthlyTuple
import com.fidluc.moneymanager.data.database.model.CategorySpendingTuple
import com.fidluc.moneymanager.data.database.model.DailyCashFlowTuple
import com.fidluc.moneymanager.data.database.model.LongTermSummaryTuple
import com.fidluc.moneymanager.data.database.model.MonthlyAggregationTuple
import kotlinx.collections.immutable.toImmutableList
import java.text.SimpleDateFormat
import java.util.Locale
import kotlin.math.abs
import kotlin.math.pow

internal data class HealthScoreResult(
    val score: Int,
    val grade: String,
    val statusLabel: String,
    val breakdown: HealthScoreBreakdown = HealthScoreBreakdown()
)

/**
 * Pure, unit-testable financial health & portfolio return calculators for Stats & Analytics.
 */
internal object StatsHealthCalculator {

    private const val MILLIS_PER_DAY = 1000.0 * 60.0 * 60.0 * 24.0
    private const val DAYS_PER_YEAR = 365.25
    private val dayKeyFormat = object : ThreadLocal<SimpleDateFormat>() {
        override fun initialValue(): SimpleDateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    }

    fun computeLiquidRunwayDays(liquidCash: Double, monthlyExpenses: Double): Double {
        if (liquidCash <= 0.0 || monthlyExpenses <= 0.0) return 0.0
        val dailyBurn = monthlyExpenses / 30.0
        return (liquidCash / dailyBurn).coerceAtLeast(0.0)
    }

    /**
     * Reconstructs end-of-month Net Worth backwards from [currentNetWorth] using
     * actual monthly net ASSET/LIABILITY ledger deltas. Uses primitive DoubleArray for zero-boxing.
     */
    fun computeNetWorthTrajectoryFromDeltas(
        currentNetWorth: Double,
        schedule: SixMonthSchedule,
        deltaTuples: List<MonthlyAggregationTuple>
    ): NetWorthTrajectory {
        val months = schedule.windows
        val n = months.size
        if (n == 0) return NetWorthTrajectory()

        val deltas = DoubleArray(n)
        val labels = ArrayList<String>(n)
        for (i in 0 until n) {
            val key = months[i].key
            labels.add(months[i].label)
            for (t in deltaTuples) {
                if (t.monthKey == key) {
                    deltas[i] = t.total
                    break
                }
            }
        }

        val values = DoubleArray(n)
        values[n - 1] = currentNetWorth
        for (i in (n - 2) downTo 0) {
            values[i] = values[i + 1] - deltas[i + 1]
        }

        return NetWorthTrajectory(
            monthLabels = labels.toImmutableList(),
            values = values,
            delta6M = values[n - 1] - values[0]
        )
    }

    /**
     * Reconstructs end-of-month Net Worth backwards from [currentNetWorth] using
     * monthly net cashflows (income - expense). Uses primitive DoubleArray for zero-boxing.
     */
    fun computeNetWorthTrajectory(
        currentNetWorth: Double,
        schedule: SixMonthSchedule,
        incomeTuples: List<MonthlyAggregationTuple>,
        spendingTuples: List<MonthlyAggregationTuple>
    ): NetWorthTrajectory {
        val months = schedule.windows
        val n = months.size
        if (n == 0) return NetWorthTrajectory()

        val incomes = DoubleArray(n)
        val expenses = DoubleArray(n)
        val labels = ArrayList<String>(n)
        for (i in 0 until n) {
            val key = months[i].key
            labels.add(months[i].label)
            for (t in incomeTuples) {
                if (t.monthKey == key) {
                    incomes[i] = t.total
                    break
                }
            }
            for (t in spendingTuples) {
                if (t.monthKey == key) {
                    expenses[i] = t.total
                    break
                }
            }
        }

        val values = DoubleArray(n)
        values[n - 1] = currentNetWorth
        for (i in (n - 2) downTo 0) {
            val nextNetCashflow = incomes[i + 1] - expenses[i + 1]
            values[i] = values[i + 1] - nextNetCashflow
        }

        return NetWorthTrajectory(
            monthLabels = labels.toImmutableList(),
            values = values,
            delta6M = values[n - 1] - values[0]
        )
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
        creditUtilizationPct: Double,
        hasCreditCards: Boolean = true,
        hasFinancialActivity: Boolean = true,
        hasConfiguredCreditLimit: Boolean = true
    ): HealthScoreResult {
        if (!hasFinancialActivity) {
            return HealthScoreResult(
                score = 0,
                grade = "-",
                statusLabel = "No Data Yet",
                breakdown = HealthScoreBreakdown(
                    topActionTip = "Log income or expenses to unlock your health score.",
                    hasFinancialActivity = false
                )
            )
        }

        val srScore = if (savingsRate > 0.0) {
            40.0 * (savingsRate / 40.0).coerceIn(0.0, 1.0)
        } else {
            0.0
        }

        val runwayScore = 30.0 * (liquidCashDays / 180.0).coerceIn(0.0, 1.0)

        val debtRatio =
            if (totalAssets > 0.0) (totalLiabilities / totalAssets) else if (totalLiabilities > 0.0) 1.0 else 0.0
        val debtScore = 15.0 * (1.0 - debtRatio).coerceIn(0.0, 1.0)
        val creditScore = if (!hasCreditCards) {
            if (savingsRate > 0.0) 15.0 else 8.0
        } else if (!hasConfiguredCreditLimit) {
            // Card exists without a configured limit: neutral score rather than rewarding 0% utilization
            10.0
        } else if (creditUtilizationPct <= 30.0) {
            15.0
        } else {
            15.0 * (1.0 - ((creditUtilizationPct - 30.0) / 70.0)).coerceIn(0.0, 1.0)
        }

        val savingsPts = srScore.toInt().coerceIn(0, 40)
        val runwayPts = runwayScore.toInt().coerceIn(0, 30)
        val debtPts = debtScore.toInt().coerceIn(0, 15)
        val creditPts = creditScore.toInt().coerceIn(0, 15)

        val totalScore = (savingsPts + runwayPts + debtPts + creditPts).coerceIn(0, 100)
        val (grade, statusLabel) = when {
            totalScore >= 85 -> "A+" to "Exceptional"
            totalScore >= 75 -> "A" to "Excellent"
            totalScore >= 60 -> "B" to "Strong"
            totalScore >= 45 -> "C" to "Moderate"
            else -> "D" to "Needs Attention"
        }

        val lostSavings = 40 - savingsPts
        val lostRunway = 30 - runwayPts
        val lostDebt = 15 - debtPts
        val lostCredit = 15 - creditPts
        val topActionTip = when {
            lostSavings >= lostRunway && lostSavings >= lostDebt && lostSavings >= lostCredit && lostSavings > 3 ->
                "Boost savings rate toward 40% (+${lostSavings} pts)"

            lostRunway >= lostDebt && lostRunway >= lostCredit && lostRunway > 3 ->
                "Build liquid runway to 180 days (+${lostRunway} pts)"

            lostCredit >= lostDebt && lostCredit > 2 ->
                if (hasCreditCards && !hasConfiguredCreditLimit) {
                    "Set credit card limit to track utilization (+${lostCredit} pts)"
                } else {
                    "Keep credit card usage under 30% (+${lostCredit} pts)"
                }

            lostDebt > 2 ->
                "Pay down liabilities to raise net worth (+${lostDebt} pts)"

            else -> "Strong balance across savings, runway, and debt."
        }

        return HealthScoreResult(
            score = totalScore,
            grade = grade,
            statusLabel = statusLabel,
            breakdown = HealthScoreBreakdown(
                savingsPts = savingsPts,
                runwayPts = runwayPts,
                debtPts = debtPts,
                creditPts = creditPts,
                topActionTip = topActionTip,
                hasFinancialActivity = true
            )
        )
    }

    fun buildBreakdownItems(
        currentList: List<CategorySpendingTuple>,
        prevList: List<CategorySpendingTuple>,
        totalAmount: Double,
        comparisonLabel: String = "vs prev month",
        sparklineByCategory: Map<Long, List<Double>> = emptyMap(),
        budgetMultiplier: Double = 1.0
    ): List<CategoryBreakdownItem> {
        val prevMap = prevList.associateBy { it.categoryId }
        return currentList.map { cat ->
            val prevAmount = prevMap[cat.categoryId]?.totalAmount ?: 0.0
            val isNew = prevAmount <= 0.0 && cat.totalAmount > 0.0
            val deltaPct = when {
                prevAmount > 0.0 -> ((cat.totalAmount - prevAmount) / prevAmount) * 100.0
                cat.totalAmount > 0.0 -> 100.0
                else -> 0.0
            }
            val pct = if (totalAmount > 0.0) (cat.totalAmount / totalAmount) * 100.0 else 0.0
            val formattedPct = "${com.fidluc.moneymanager.core.utils.formatFixed(pct, 1)}%"
            val formattedDelta = when {
                isNew -> "New $comparisonLabel"
                deltaPct > 0.0 -> "+${
                    com.fidluc.moneymanager.core.utils.formatFixed(
                        deltaPct,
                        1
                    )
                }% $comparisonLabel"

                deltaPct < 0.0 -> "${
                    com.fidluc.moneymanager.core.utils.formatFixed(
                        deltaPct,
                        1
                    )
                }% $comparisonLabel"

                else -> ""
            }
            val scaledBudget = if (cat.budgetTargetMonthly > 0.0) {
                cat.budgetTargetMonthly * budgetMultiplier
            } else {
                0.0
            }
            val budgetRatio = if (scaledBudget > 0.0) {
                (cat.totalAmount / scaledBudget).toFloat().coerceAtLeast(0f)
            } else {
                0f
            }
            CategoryBreakdownItem(
                categoryId = cat.categoryId,
                categoryName = cat.categoryName,
                totalAmount = cat.totalAmount,
                transactionCount = cat.transactionCount,
                percentage = pct,
                deltaPctVsPrev = deltaPct,
                isNewInPeriod = isNew,
                formattedPercentage = formattedPct,
                formattedDelta = formattedDelta,
                sparklinePoints = sparklineByCategory[cat.categoryId].orEmpty().toImmutableList(),
                scaledBudget = scaledBudget,
                budgetRatio = budgetRatio,
                isOverBudget = scaledBudget > 0.0 && cat.totalAmount > scaledBudget
            )
        }.sortedByDescending { it.totalAmount }
    }

    fun computePaceProjection(
        currentAmount: Double,
        sameDayPrevAmount: Double,
        elapsedDays: Int,
        totalDays: Int
    ): Pair<Double, Double?> {
        val safeElapsed = elapsedDays.coerceAtLeast(1)
        val safeTotal = totalDays.coerceAtLeast(safeElapsed)
        val projected = (currentAmount / safeElapsed) * safeTotal
        val paceDeltaPct = if (sameDayPrevAmount > 0.0) {
            ((currentAmount - sameDayPrevAmount) / sameDayPrevAmount) * 100.0
        } else {
            null
        }
        return projected to paceDeltaPct
    }

    fun buildSparklineMap(
        rows: List<CategoryMonthlyTuple>,
        monthKeys: List<String>
    ): Map<Long, List<Double>> {
        if (rows.isEmpty() || monthKeys.isEmpty()) return emptyMap()
        val byCat = HashMap<Long, MutableMap<String, Double>>()
        for (row in rows) {
            val map = byCat.getOrPut(row.categoryId) { HashMap(monthKeys.size) }
            map[row.monthKey] = (map[row.monthKey] ?: 0.0) + row.totalAmount
        }
        val result = HashMap<Long, List<Double>>(byCat.size)
        for ((catId, monthMap) in byCat) {
            result[catId] = monthKeys.map { key -> monthMap[key] ?: 0.0 }
        }
        return result
    }

    fun buildTrendsUiState(
        schedule: SixMonthSchedule,
        spendingTuples: List<MonthlyAggregationTuple>,
        incomeTuples: List<MonthlyAggregationTuple>,
        timeframe: TrendsTimeframe = TrendsTimeframe.SIX_M,
        customRange: Pair<Long, Long>? = null,
        customPeriodComparison: PeriodComparisonUiState? = null,
        investedTotal: Double = 0.0,
        debtPaidTotal: Double = 0.0
    ): StatsTrendsUiState {
        val spendingMap = spendingTuples.associate { it.monthKey to it.total }
        val incomeMap = incomeTuples.associate { it.monthKey to it.total }
        return buildTrendsUiStateFromMaps(
            schedule = schedule,
            spendingMap = spendingMap,
            incomeMap = incomeMap,
            timeframe = timeframe,
            customRange = customRange,
            customPeriodComparison = customPeriodComparison,
            investedTotal = investedTotal,
            debtPaidTotal = debtPaidTotal
        )
    }

    fun buildWeeklyTrendsUiState(
        schedule: SixMonthSchedule,
        dailyFlows: List<DailyCashFlowTuple>,
        timeframe: TrendsTimeframe = TrendsTimeframe.CUSTOM,
        customRange: Pair<Long, Long>? = null,
        customPeriodComparison: PeriodComparisonUiState? = null,
        investedTotal: Double = 0.0,
        debtPaidTotal: Double = 0.0
    ): StatsTrendsUiState {
        val dayFmt = dayKeyFormat.get()!!
        val spendingMap = HashMap<String, Double>(schedule.windows.size)
        val incomeMap = HashMap<String, Double>(schedule.windows.size)
        for (flow in dailyFlows) {
            val ts = try {
                dayFmt.parse(flow.dateKey)?.time
            } catch (_: Exception) {
                null
            } ?: continue
            val bucket =
                schedule.windows.firstOrNull { ts >= it.startTime && ts <= it.endTime } ?: continue
            spendingMap[bucket.key] = (spendingMap[bucket.key] ?: 0.0) + flow.expenseAmount
            incomeMap[bucket.key] = (incomeMap[bucket.key] ?: 0.0) + flow.incomeAmount
        }
        return buildTrendsUiStateFromMaps(
            schedule = schedule,
            spendingMap = spendingMap,
            incomeMap = incomeMap,
            timeframe = timeframe,
            customRange = customRange,
            customPeriodComparison = customPeriodComparison,
            investedTotal = investedTotal,
            debtPaidTotal = debtPaidTotal
        )
    }

    private fun buildTrendsUiStateFromMaps(
        schedule: SixMonthSchedule,
        spendingMap: Map<String, Double>,
        incomeMap: Map<String, Double>,
        timeframe: TrendsTimeframe,
        customRange: Pair<Long, Long>?,
        customPeriodComparison: PeriodComparisonUiState?,
        investedTotal: Double,
        debtPaidTotal: Double
    ): StatsTrendsUiState {
        val points = schedule.windows.map { win ->
            val inc = incomeMap[win.key] ?: 0.0
            val exp = spendingMap[win.key] ?: 0.0
            val sr = if (inc > 0.0) ((inc - exp) / inc) * 100.0 else 0.0
            MonthlyTrendPoint(
                monthKey = win.key,
                monthLabel = win.label,
                income = inc,
                expenses = exp,
                savingsRate = sr,
                netSurplus = inc - exp,
                startTime = win.startTime,
                endTime = win.endTime,
                formattedSavingsRate = "${
                    com.fidluc.moneymanager.core.utils.formatFixed(
                        sr,
                        1
                    )
                }% Saved"
            )
        }

        var bestIdx = -1
        var worstIdx = -1
        var maxSr = Double.NEGATIVE_INFINITY
        var minSr = Double.POSITIVE_INFINITY
        var activeMonths = 0
        var incomeMonths = 0
        var totalSpend = 0.0
        var totalIncome = 0.0
        var sumSavingsRate = 0.0
        var hasData = false

        points.forEachIndexed { idx, pt ->
            totalSpend += pt.expenses
            totalIncome += pt.income
            if (abs(pt.income) > 0.0001 || abs(pt.expenses) > 0.0001) {
                hasData = true
                activeMonths++
            }
            if (pt.income > 0.0) {
                incomeMonths++
                sumSavingsRate += pt.savingsRate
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

        val latest = points.lastOrNull()
        val prev = if (points.size >= 2) points[points.size - 2] else null
        val expPct = if (latest != null && prev != null && prev.expenses > 0.0) {
            ((latest.expenses - prev.expenses) / prev.expenses) * 100.0
        } else null
        val meanPointSr = if (incomeMonths > 0) sumSavingsRate / incomeMonths else null
        val srPp =
            if (latest != null && latest.income > 0.0 && meanPointSr != null) latest.savingsRate - meanPointSr else null

        return StatsTrendsUiState(
            trendPoints = points.toImmutableList(),
            bestSavingsMonthIndex = bestIdx,
            worstSavingsMonthIndex = worstIdx,
            avgMonthlySpend = avgSpend,
            avgSavingsRate = avgSavingsRate,
            netSixMonthSurplus = totalIncome - totalSpend,
            isLoading = false,
            timeframe = timeframe,
            timeframeLabel = schedule.label,
            isWeekly = schedule.isWeekly,
            customRange = customRange,
            hasData = hasData,
            expenseVsPrevPct = expPct,
            formattedExpenseVsPrev = expPct?.let {
                val sign = if (it > 0.0) "+" else ""
                "$sign${com.fidluc.moneymanager.core.utils.formatFixed(it, 1)}%"
            } ?: "",
            savingsVsAvgPp = srPp,
            formattedSavingsVsAvg = srPp?.let {
                val sign = if (it > 0.0) "+" else ""
                "$sign${com.fidluc.moneymanager.core.utils.formatFixed(it, 1)} pp"
            } ?: "",
            formattedAvgSavingsRate = "${
                com.fidluc.moneymanager.core.utils.formatFixed(
                    avgSavingsRate,
                    1
                )
            }%",
            customPeriodComparison = customPeriodComparison,
            investedTotal = investedTotal,
            debtPaidTotal = debtPaidTotal
        )
    }

    fun computeTopCategoryMovers(
        current: List<CategorySpendingTuple>,
        previous: List<CategorySpendingTuple>,
        isExpense: Boolean = true,
        limit: Int = 3
    ): List<CategoryMoverItem> {
        val curMap = current.associateBy { it.categoryId }
        val prevMap = previous.associateBy { it.categoryId }
        val allIds = (curMap.keys + prevMap.keys).distinct()
        return allIds.mapNotNull { id ->
            val cur = curMap[id]
            val prev = prevMap[id]
            val curAmt = cur?.totalAmount ?: 0.0
            val prevAmt = prev?.totalAmount ?: 0.0
            val delta = curAmt - prevAmt
            if (abs(delta) < 0.01) return@mapNotNull null
            val pct = if (prevAmt > 0.0) (delta / prevAmt) * 100.0 else 100.0
            CategoryMoverItem(
                categoryName = cur?.categoryName ?: prev?.categoryName ?: "Other",
                deltaAmount = delta,
                deltaPct = pct,
                isExpense = isExpense
            )
        }.sortedByDescending { abs(it.deltaAmount) }.take(limit)
    }
}
