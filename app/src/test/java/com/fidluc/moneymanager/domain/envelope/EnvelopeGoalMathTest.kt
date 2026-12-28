package com.fidluc.moneymanager.domain.envelope

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EnvelopeGoalMathTest {

    @Test
    fun savingsGoal_computesGapRequiredMonthlyAndEta() {
        val now = 1_700_000_000_000L
        val sixMonthsLater = now + (6.0 * 30.4375 * 24.0 * 60.0 * 60.0 * 1000.0).toLong()

        val result = EnvelopeGoalMath.computeSavingsGoalMetrics(
            balance = 100_000.0,
            targetAmount = 400_000.0,
            targetDate = sixMonthsLater,
            avgMonthlyInflow = 50_000.0,
            nowMillis = now
        )

        assertFalse(result.isComplete)
        assertEquals(300_000.0, result.remainingGap, 0.01)
        assertEquals(25, result.progressPercent)
        assertNotNull(result.requiredMonthlyContribution)
        assertEquals(50_000.0, result.requiredMonthlyContribution!!, 1.0)
        assertNotNull(result.estimatedCompletionMillis)
    }

    @Test
    fun savingsGoal_marksCompleteWhenBalanceMeetsTarget() {
        val result = EnvelopeGoalMath.computeSavingsGoalMetrics(
            balance = 50_000.0,
            targetAmount = 50_000.0,
            targetDate = null,
            avgMonthlyInflow = 10_000.0
        )

        assertTrue(result.isComplete)
        assertEquals(0.0, result.remainingGap, 0.01)
        assertEquals(100, result.progressPercent)
        assertNull(result.requiredMonthlyContribution)
        assertNull(result.estimatedCompletionMillis)
    }

    @Test
    fun assetReserve_flagsUnderfundedVsAccumulatedDepreciation() {
        val result = EnvelopeGoalMath.computeAssetReserveMetrics(
            reserveBalance = 30_000.0,
            accumulatedDepreciation = 45_000.0,
            purchaseCost = 100_000.0
        )

        assertTrue(result.isUnderfunded)
        assertEquals(15_000.0, result.shortfallVsDepreciation, 0.01)
        assertEquals(30, result.prefundedPercent)
    }

    @Test
    fun debtPayoff_capsApplicableAmountAndEstimatesInterestSavings() {
        val result = EnvelopeGoalMath.computeDebtPayoffMetrics(
            reserveBalance = 300_000.0,
            remainingPrincipal = 240_000.0,
            annualInterestRatePct = 10.0,
            emiAmount = 15_000.0
        )

        assertEquals(240_000.0, result.cappedApplicableAmount, 0.01)
        assertEquals(0.0, result.remainingGap, 0.01)
        assertEquals(100, result.payoffCoveragePercent)
        assertTrue(result.estimatedInterestSaved > 0.0)
    }

    @Test
    fun reserveFloor_reportsAboveAndBelowFloorAccurately() {
        val above = EnvelopeGoalMath.computeReserveFloorMetrics(
            reserveBalance = 350_000.0,
            floorAmount = 300_000.0
        )
        assertTrue(above.hasFloor)
        assertTrue(above.isAboveFloor)
        assertEquals(50_000.0, above.bufferDelta, 0.01)

        val below = EnvelopeGoalMath.computeReserveFloorMetrics(
            reserveBalance = 260_000.0,
            floorAmount = 300_000.0
        )
        assertTrue(below.hasFloor)
        assertFalse(below.isAboveFloor)
        assertEquals(-40_000.0, below.bufferDelta, 0.01)

        val none = EnvelopeGoalMath.computeReserveFloorMetrics(
            reserveBalance = 10_000.0,
            floorAmount = 0.0
        )
        assertFalse(none.hasFloor)
    }
}
