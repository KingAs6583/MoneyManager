package com.fidluc.moneymanager.core

import com.fidluc.moneymanager.core.utils.SinkingFundCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SinkingFundCalculatorTest {

    @Test
    fun calculateMonthlySinkingDeposit_matchesMathematicalTestVector() {
        // C = 48000, S = 0, N = 48, r = 12% -> Expected: ~784.03
        val deposit = SinkingFundCalculator.calculateMonthlySinkingDeposit(
            cost = 48000.0,
            salvage = 0.0,
            usefulLifeMonths = 48,
            annualReturnPercent = 12.0
        )
        assertEquals(784.03, deposit, 0.05)
    }

    @Test
    fun calculateMonthlySinkingDeposit_zeroReturnFallsBackToSLM() {
        val deposit = SinkingFundCalculator.calculateMonthlySinkingDeposit(
            cost = 48000.0,
            salvage = 0.0,
            usefulLifeMonths = 48,
            annualReturnPercent = 0.0
        )
        assertEquals(1000.0, deposit, 0.001)
    }

    @Test
    fun calculateMonthlySinkingDeposit_zeroUsefulLifeReturnsZero() {
        val deposit = SinkingFundCalculator.calculateMonthlySinkingDeposit(
            cost = 48000.0,
            salvage = 0.0,
            usefulLifeMonths = 0,
            annualReturnPercent = 12.0
        )
        assertEquals(0.0, deposit, 0.001)
    }

    @Test
    fun calculateDynamicRebalancedDeposit_fullyFundedReturnsZero() {
        val deposit = SinkingFundCalculator.calculateDynamicRebalancedDeposit(
            remainingDeficit = -2000.0,
            remainingMonths = 24,
            annualReturnPercent = 12.0
        )
        assertEquals(0.0, deposit, 0.001)
    }

    @Test
    fun calculateDynamicRebalancedDeposit_rebalancesAccurately() {
        // Deficit: 35000, Remaining: 36 months, Rate: 12%
        val deposit = SinkingFundCalculator.calculateDynamicRebalancedDeposit(
            remainingDeficit = 35000.0,
            remainingMonths = 36,
            annualReturnPercent = 12.0
        )
        assertTrue(deposit > 0.0)
        // Without return, it would be 35000 / 36 = 972.22; with 12% compounding, it should be lower (~812.56)
        assertTrue(deposit < 972.22)
    }

    @Test
    fun calculateTrueCostOfOwnership_calculatesAccurately() {
        val (oppCost, trueCost) = SinkingFundCalculator.calculateTrueCostOfOwnership(
            currentBookValue = 48000.0,
            monthlyDepreciation = 1000.0,
            annualOpportunityRate = 6.0
        )
        // Opp cost = 48000 * (0.06 / 12) = 240.0
        assertEquals(240.0, oppCost, 0.001)
        // True cost = 1000 + 240 = 1240.0
        assertEquals(1240.0, trueCost, 0.001)
    }

    @Test
    fun calculateMonthlySinkingDeposit_handlesEdgeAndInvalidBounds() {
        // Salvage >= cost returns 0
        assertEquals(
            0.0,
            SinkingFundCalculator.calculateMonthlySinkingDeposit(
                cost = 10_000.0,
                salvage = 12_000.0,
                usefulLifeMonths = 12,
                annualReturnPercent = 10.0
            ),
            0.001
        )
        // Negative annual return falls back to SLM
        assertEquals(
            1_000.0,
            SinkingFundCalculator.calculateMonthlySinkingDeposit(
                cost = 12_000.0,
                salvage = 0.0,
                usefulLifeMonths = 12,
                annualReturnPercent = -5.0
            ),
            0.001
        )
        // Negative cost returns 0
        assertEquals(
            0.0,
            SinkingFundCalculator.calculateMonthlySinkingDeposit(
                cost = -5_000.0,
                salvage = 0.0,
                usefulLifeMonths = 12,
                annualReturnPercent = 10.0
            ),
            0.001
        )
        // Negative salvage clamps safely without returning negative deposit
        val negSalvage = SinkingFundCalculator.calculateMonthlySinkingDeposit(
            cost = 12_000.0,
            salvage = -1_000.0,
            usefulLifeMonths = 12,
            annualReturnPercent = 0.0
        )
        assertTrue(negSalvage >= 0.0 && negSalvage.isFinite())
        // Extreme values stay finite
        val extreme = SinkingFundCalculator.calculateMonthlySinkingDeposit(
            cost = 100_000_000.0,
            salvage = 0.0,
            usefulLifeMonths = 360,
            annualReturnPercent = 50.0
        )
        assertTrue(extreme.isFinite() && extreme > 0.0)
    }

    @Test
    fun calculateDynamicRebalancedDeposit_handlesNonPositiveRemainingMonths() {
        val deposit = SinkingFundCalculator.calculateDynamicRebalancedDeposit(
            remainingDeficit = 10_000.0,
            remainingMonths = 0,
            annualReturnPercent = 12.0
        )
        assertTrue(deposit.isFinite() && deposit >= 0.0)
    }
}
