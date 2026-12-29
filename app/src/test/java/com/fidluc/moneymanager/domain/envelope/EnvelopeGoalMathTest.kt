package com.fidluc.moneymanager.domain.envelope

import com.fidluc.moneymanager.data.database.model.EnvelopeType
import com.fidluc.moneymanager.data.database.model.RolloverMode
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

    @Test
    fun nonFiniteInputsAndBoundaryCases_returnSafeMetrics() {
        val goal = EnvelopeGoalMath.computeSavingsGoalMetrics(
            balance = Double.NaN,
            targetAmount = Double.POSITIVE_INFINITY,
            targetDate = 500L,
            avgMonthlyInflow = Double.NaN,
            nowMillis = 1_000L
        )
        assertEquals(0.0, goal.targetAmount, 0.001)
        assertEquals(0.0, goal.currentBalance, 0.001)
        assertEquals(0.0, goal.remainingGap, 0.001)
        assertEquals(null, goal.requiredMonthlyContribution)
        assertEquals(null, goal.estimatedCompletionMillis)

        val asset = EnvelopeGoalMath.computeAssetReserveMetrics(
            reserveBalance = Double.NEGATIVE_INFINITY,
            accumulatedDepreciation = Double.NaN,
            purchaseCost = Double.POSITIVE_INFINITY
        )
        assertEquals(0, asset.prefundedPercent)
        assertFalse(asset.isUnderfunded)

        // Negative-amortization EMI <= principal * monthlyRate falls back to 1-year simple estimate
        val fallbackDebt = EnvelopeGoalMath.computeDebtPayoffMetrics(
            reserveBalance = 10_000.0,
            remainingPrincipal = 100_000.0,
            annualInterestRatePct = 12.0,
            emiAmount = 500.0
        )
        assertEquals(1_200.0, fallbackDebt.estimatedInterestSaved, 0.01)

        val zeroInterest = EnvelopeGoalMath.computeDebtPayoffMetrics(
            reserveBalance = 10_000.0,
            remainingPrincipal = 0.0,
            annualInterestRatePct = 0.0,
            emiAmount = null
        )
        assertEquals(100, zeroInterest.payoffCoveragePercent)
        assertEquals(0.0, zeroInterest.estimatedInterestSaved, 0.01)

        val floor = EnvelopeGoalMath.computeReserveFloorMetrics(
            reserveBalance = Double.NaN,
            floorAmount = Double.POSITIVE_INFINITY
        )
        assertEquals(0.0, floor.bufferDelta, 0.01)
        assertFalse(floor.hasFloor)
    }

    @Test
    fun envelopeProgress_handlesSpendingSavingsCapOnlyAndNonFiniteInputs() {
        val spendingNormal = EnvelopeGoalMath.computeEnvelopeProgress(
            envelopeType = EnvelopeType.SPENDING,
            rolloverMode = RolloverMode.SWEEP_TO_POOL,
            currentBalance = 2_000.0,
            totalSpent = 3_000.0,
            monthlyTarget = 5_000.0,
            capAmount = 0.0
        )
        assertTrue(spendingNormal.isSpending)
        assertEquals(60, spendingNormal.progressPercent)
        assertEquals(0.6f, spendingNormal.progressRatio, 0.001f)
        assertEquals("60% Spent", spendingNormal.label)

        val spendingOver = EnvelopeGoalMath.computeEnvelopeProgress(
            envelopeType = EnvelopeType.SPENDING,
            rolloverMode = RolloverMode.SWEEP_TO_POOL,
            currentBalance = -500.0,
            totalSpent = 6_000.0,
            monthlyTarget = 5_000.0,
            capAmount = 0.0
        )
        assertEquals(120, spendingOver.progressPercent)
        assertEquals(1f, spendingOver.progressRatio, 0.001f)
        assertEquals("120% Spent", spendingOver.label)

        val savingsCapWins = EnvelopeGoalMath.computeEnvelopeProgress(
            envelopeType = EnvelopeType.SAVINGS_GOAL,
            rolloverMode = RolloverMode.ACCUMULATE,
            currentBalance = 20_000.0,
            totalSpent = 0.0,
            monthlyTarget = 10_000.0,
            capAmount = 100_000.0
        )
        assertFalse(savingsCapWins.isSpending)
        assertEquals(20, savingsCapWins.progressPercent)
        assertEquals("20% Accumulated", savingsCapWins.label)

        val savingsTargetFallback = EnvelopeGoalMath.computeEnvelopeProgress(
            envelopeType = EnvelopeType.SAVINGS_GOAL,
            rolloverMode = RolloverMode.ACCUMULATE,
            currentBalance = 2_500.0,
            totalSpent = 0.0,
            monthlyTarget = 10_000.0,
            capAmount = 0.0
        )
        assertEquals(25, savingsTargetFallback.progressPercent)
        assertEquals("25% Accumulated", savingsTargetFallback.label)

        val spendingCapOnly = EnvelopeGoalMath.computeEnvelopeProgress(
            envelopeType = EnvelopeType.SPENDING,
            rolloverMode = RolloverMode.SWEEP_TO_POOL,
            currentBalance = 3_000.0,
            totalSpent = 0.0,
            monthlyTarget = 0.0,
            capAmount = 6_000.0
        )
        assertEquals(50, spendingCapOnly.progressPercent)
        assertEquals("50%", spendingCapOnly.label)

        val nonFinite = EnvelopeGoalMath.computeEnvelopeProgress(
            envelopeType = EnvelopeType.SAVINGS_GOAL,
            rolloverMode = RolloverMode.ACCUMULATE,
            currentBalance = Double.NaN,
            totalSpent = Double.POSITIVE_INFINITY,
            monthlyTarget = Double.NEGATIVE_INFINITY,
            capAmount = Double.NaN
        )
        assertEquals(0, nonFinite.progressPercent)
        assertEquals(0f, nonFinite.progressRatio, 0.001f)
        assertEquals("0%", nonFinite.label)
    }
}
