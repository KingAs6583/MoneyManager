package com.fidluc.moneymanager.feature.analytics

import com.fidluc.moneymanager.data.database.model.LongTermSummaryTuple
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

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
    fun computeNextAdvanceTaxDue_afterDecember15_resolvesMarch15() {
        val dec20 = Calendar.getInstance().apply {
            clear()
            set(2026, Calendar.DECEMBER, 20, 10, 0, 0)
        }.timeInMillis
        val due = StatsDateHelper.computeNextAdvanceTaxDue(dec20)
        assertEquals("15 Mar 2027", due.dueDateLabel)
        assertTrue(due.daysUntilDue in 84..86)
    }
}
