package com.fidluc.moneymanager.feature.analytics

import com.fidluc.moneymanager.data.database.model.CategorySpendingTuple
import com.fidluc.moneymanager.data.database.model.DailyCashFlowTuple
import com.fidluc.moneymanager.data.database.model.LongTermSummaryTuple
import com.fidluc.moneymanager.data.database.model.MonthlyAggregationTuple
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class StatsHealthCalculatorTest {

    @Test
    fun computeLiquidRunwayDays_zeroExpenses_returnsZero() {
        val days = StatsHealthCalculator.computeLiquidRunwayDays(
            liquidCash = 100_000.0,
            monthlyExpenses = 0.0
        )
        assertEquals(0.0, days, 0.0001)
    }

    @Test
    fun computeLiquidRunwayDays_validExpenses_calculatesRunway() {
        val days = StatsHealthCalculator.computeLiquidRunwayDays(
            liquidCash = 60_000.0,
            monthlyExpenses = 30_000.0
        )
        assertEquals(60.0, days, 0.0001)
    }

    @Test
    fun computeHealthScore_highSavingsAndZeroDebt_returnsGradeAPlus() {
        val result = StatsHealthCalculator.computeHealthScore(
            savingsRate = 45.0,
            liquidCashDays = 200.0,
            totalAssets = 500_000.0,
            totalLiabilities = 0.0,
            creditUtilizationPct = 10.0
        )
        assertEquals(100, result.score)
        assertEquals("A+", result.grade)
    }

    @Test
    fun computeHealthScore_zeroMetricsWithDebt_returnsGradeD() {
        val result = StatsHealthCalculator.computeHealthScore(
            savingsRate = 0.0,
            liquidCashDays = 0.0,
            totalAssets = 100_000.0,
            totalLiabilities = 100_000.0,
            creditUtilizationPct = 100.0
        )
        assertEquals(0, result.score)
        assertEquals("D", result.grade)
    }

    @Test
    fun computeLongTermReturn_emptyHoldings_returnsNull() {
        val (value, isSimple) = StatsHealthCalculator.computeLongTermReturn(
            LongTermSummaryTuple(holdingCount = 0)
        )
        assertNull(value)
        assertFalse(isSimple)
    }

    @Test
    fun computeLongTermReturn_shortHolding_returnsSimpleReturn() {
        val now = System.currentTimeMillis()
        val sixtyDaysAgo = now - (60L * 24L * 60L * 60L * 1000L)
        val (value, isSimple) = StatsHealthCalculator.computeLongTermReturn(
            summary = LongTermSummaryTuple(
                totalCostBasis = 10_000.0,
                totalCurrentValue = 12_000.0,
                earliestBuyDate = sixtyDaysAgo,
                holdingCount = 1
            ),
            nowMillis = now
        )
        assertTrue(isSimple)
        assertEquals(20.0, value!!, 0.001)
    }

    @Test
    fun computeHealthScore_zeroData_returnsNoDataYet() {
        val result = StatsHealthCalculator.computeHealthScore(
            savingsRate = 0.0,
            liquidCashDays = 0.0,
            totalAssets = 0.0,
            totalLiabilities = 0.0,
            creditUtilizationPct = 0.0,
            hasCreditCards = false,
            hasFinancialActivity = false
        )
        assertEquals(0, result.score)
        assertEquals("-", result.grade)
        assertEquals("No Data Yet", result.statusLabel)
        assertFalse(result.breakdown.hasFinancialActivity)
    }

    @Test
    fun computePeriodBoundary_monthPrevPeriod_doesNotRecurseAndResolvesPrevMonth() {
        val nov15 = Calendar.getInstance().apply {
            clear()
            set(2026, Calendar.NOVEMBER, 15, 12, 0, 0)
        }.timeInMillis
        val boundary = StatsDateHelper.computePeriodBoundary(
            preset = SplitPeriodPreset.MONTH,
            offset = 0,
            comparisonBaseline = ComparisonBaseline.PREV_PERIOD,
            nowMillis = nov15
        )
        assertEquals("November 2026", boundary.label)
        assertEquals("vs prev month", boundary.prevLabel)
        assertEquals(30, boundary.daysCount)
    }

    @Test
    fun computePeriodBoundary_quarterAndLastYearBaseline_resolvesCorrectBounds() {
        val nov15 = Calendar.getInstance().apply {
            clear()
            set(2026, Calendar.NOVEMBER, 15, 12, 0, 0)
        }.timeInMillis
        val boundary = StatsDateHelper.computePeriodBoundary(
            preset = SplitPeriodPreset.QUARTER,
            offset = 0,
            comparisonBaseline = ComparisonBaseline.LAST_YEAR,
            nowMillis = nov15
        )
        assertEquals("Q4 2026", boundary.label)
        assertEquals("vs last year", boundary.prevLabel)
        assertEquals(92, boundary.daysCount)
    }

    @Test
    fun computeTrendsSchedule_customShortRange_usesWeeklyBuckets() {
        val start = Calendar.getInstance().apply {
            clear()
            set(2026, Calendar.OCTOBER, 1, 0, 0, 0)
        }.timeInMillis
        val end = Calendar.getInstance().apply {
            clear()
            set(2026, Calendar.OCTOBER, 21, 23, 59, 59)
        }.timeInMillis
        val schedule = StatsDateHelper.computeTrendsSchedule(
            timeframe = TrendsTimeframe.CUSTOM,
            customStart = start,
            customEnd = end
        )
        assertTrue(schedule.isWeekly)
        assertEquals(3, schedule.windows.size)
    }

    @Test
    fun buildBreakdownItems_marksNewCategoryAndFormatsDelta() {
        val items = StatsHealthCalculator.buildBreakdownItems(
            currentList = listOf(CategorySpendingTuple(1L, "Dining", 500.0, 2)),
            prevList = emptyList(),
            totalAmount = 500.0,
            comparisonLabel = "vs prev quarter"
        )
        assertEquals(1, items.size)
        assertTrue(items[0].isNewInPeriod)
        assertEquals("100.0%", items[0].formattedPercentage)
        assertEquals("New vs prev quarter", items[0].formattedDelta)
    }

    @Test
    fun buildBreakdownItems_scalesEnvelopeBudgetByMultiplier() {
        val items = StatsHealthCalculator.buildBreakdownItems(
            currentList = listOf(
                CategorySpendingTuple(
                    1L,
                    "Dining",
                    12_000.0,
                    4,
                    budgetTargetMonthly = 3_500.0
                )
            ),
            prevList = emptyList(),
            totalAmount = 12_000.0,
            budgetMultiplier = 3.0
        )
        assertEquals(10_500.0, items[0].scaledBudget, 0.001)
        assertTrue(items[0].isOverBudget)
    }

    @Test
    fun computePaceProjection_projectsAndComparesSameDaySpend() {
        val (projected, deltaPct) = StatsHealthCalculator.computePaceProjection(
            currentAmount = 15_000.0,
            sameDayPrevAmount = 10_000.0,
            elapsedDays = 10,
            totalDays = 30
        )
        assertEquals(45_000.0, projected, 0.001)
        assertEquals(50.0, deltaPct!!, 0.001)
    }

    @Test
    fun buildTrendsUiState_refundOnlyPeriod_setsHasDataAndCountsActiveMonth() {
        val nov15 = Calendar.getInstance().apply {
            clear()
            set(2026, Calendar.NOVEMBER, 15, 12, 0, 0)
        }.timeInMillis
        val schedule = StatsDateHelper.computeTrendsSchedule(
            timeframe = TrendsTimeframe.SIX_M,
            nowMillis = nov15
        )
        val prevMonthKey = schedule.windows[schedule.windows.size - 2].key
        val refundMonthKey = schedule.windows.last().key

        val expenseRefundState = StatsHealthCalculator.buildTrendsUiState(
            schedule = schedule,
            spendingTuples = listOf(
                com.fidluc.moneymanager.data.database.model.MonthlyAggregationTuple(
                    monthKey = refundMonthKey,
                    total = -250.0
                )
            ),
            incomeTuples = emptyList(),
            timeframe = TrendsTimeframe.SIX_M
        )
        assertTrue(expenseRefundState.hasData)
        assertEquals(-250.0, expenseRefundState.avgMonthlySpend, 0.001)

        // Two active months: +300 spend and -100 refund => net 200 / 2 = 100 avg (not 200 / 1)
        val mixedRefundState = StatsHealthCalculator.buildTrendsUiState(
            schedule = schedule,
            spendingTuples = listOf(
                com.fidluc.moneymanager.data.database.model.MonthlyAggregationTuple(
                    monthKey = prevMonthKey,
                    total = 300.0
                ),
                com.fidluc.moneymanager.data.database.model.MonthlyAggregationTuple(
                    monthKey = refundMonthKey,
                    total = -100.0
                )
            ),
            incomeTuples = emptyList(),
            timeframe = TrendsTimeframe.SIX_M
        )
        assertTrue(mixedRefundState.hasData)
        assertEquals(100.0, mixedRefundState.avgMonthlySpend, 0.001)

        val incomeChargebackState = StatsHealthCalculator.buildTrendsUiState(
            schedule = schedule,
            spendingTuples = emptyList(),
            incomeTuples = listOf(
                com.fidluc.moneymanager.data.database.model.MonthlyAggregationTuple(
                    monthKey = refundMonthKey,
                    total = -120.0
                )
            ),
            timeframe = TrendsTimeframe.SIX_M
        )
        assertTrue(incomeChargebackState.hasData)
        assertEquals(-120.0, incomeChargebackState.netSixMonthSurplus, 0.001)
    }

    @Test
    fun computeNetWorthTrajectoryFromDeltas_openingBalanceDoesNotLeakBackwards() {
        val nov15 = Calendar.getInstance().apply {
            clear()
            set(2026, Calendar.NOVEMBER, 15, 12, 0, 0)
        }.timeInMillis
        val schedule = StatsDateHelper.computeTrendsSchedule(
            timeframe = TrendsTimeframe.SIX_M,
            nowMillis = nov15
        )
        val latestKey = schedule.windows.last().key
        val trajectory = StatsHealthCalculator.computeNetWorthTrajectoryFromDeltas(
            currentNetWorth = 50_000.0,
            schedule = schedule,
            deltaTuples = listOf(
                com.fidluc.moneymanager.data.database.model.MonthlyAggregationTuple(
                    monthKey = latestKey,
                    total = 50_000.0
                )
            )
        )

        assertEquals(6, trajectory.values.size)
        assertEquals(0.0, trajectory.values[0], 0.001)
        assertEquals(0.0, trajectory.values[4], 0.001)
        assertEquals(50_000.0, trajectory.values[5], 0.001)
        assertEquals(50_000.0, trajectory.delta6M, 0.001)
    }

    @Test
    fun buildWeeklyTrendsUiState_runtimeTimeZoneChange_syncsDayKeyFormat() {
        val original = TimeZone.getDefault()
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("Asia/Kolkata"))
            val istDay = Calendar.getInstance().apply {
                clear()
                set(2026, Calendar.NOVEMBER, 10, 12, 0, 0)
            }.timeInMillis
            val istSchedule = StatsDateHelper.computeTrendsSchedule(
                timeframe = TrendsTimeframe.CUSTOM,
                customStart = istDay - 2 * 86_400_000L,
                customEnd = istDay + 2 * 86_400_000L,
                nowMillis = istDay + 86_400_000L
            )
            val firstIst = StatsHealthCalculator.buildWeeklyTrendsUiState(
                schedule = istSchedule,
                dailyFlows = listOf(DailyCashFlowTuple("2026-11-10", 0.0, 100.0))
            )
            assertEquals(100.0, firstIst.trendPoints.sumOf { it.expenses }, 0.001)

            // Switch runtime TZ to UTC-5 and verify cached ThreadLocal SimpleDateFormat re-syncs
            TimeZone.setDefault(TimeZone.getTimeZone("America/New_York"))
            val nyDay = Calendar.getInstance().apply {
                clear()
                set(2026, Calendar.NOVEMBER, 10, 0, 0, 0)
            }.timeInMillis
            val nySchedule = StatsDateHelper.computeTrendsSchedule(
                timeframe = TrendsTimeframe.CUSTOM,
                customStart = nyDay,
                customEnd = nyDay + 86_400_000L - 1L,
                nowMillis = nyDay + 2 * 86_400_000L
            )
            val afterTzSwitch = StatsHealthCalculator.buildWeeklyTrendsUiState(
                schedule = nySchedule,
                dailyFlows = listOf(DailyCashFlowTuple("2026-11-10", 0.0, 250.0))
            )
            assertEquals(250.0, afterTzSwitch.trendPoints.sumOf { it.expenses }, 0.001)
        } finally {
            TimeZone.setDefault(original)
        }
    }
}
