package com.fidluc.moneymanager.core.utils

import kotlin.math.pow

/**
 * Pure, zero-allocation financial math engine for Sinking Fund Depreciation
 * and Consumer Hedging / Investment-Backed Asset Replacement calculations.
 */
object SinkingFundCalculator {

    /**
     * Calculates the discounted monthly SIP/deposit amount needed to accumulate (cost - salvage)
     * over [usefulLifeMonths] at an annual return rate of [annualReturnPercent] (e.g. 12.0 for 12%).
     *
     * Formula:
     * P = (C - S) * [ i / ((1 + i)^N - 1) ]
     * where i = (annualReturnPercent / 100.0) / 12.0
     *
     * Falls back to Straight-Line Depreciation (C - S) / N if annualReturnPercent <= 0.0.
     */
    fun calculateMonthlySinkingDeposit(
        cost: Double,
        salvage: Double = 0.0,
        usefulLifeMonths: Int,
        annualReturnPercent: Double
    ): Double {
        if (usefulLifeMonths <= 0) return 0.0
        val depreciableAmount = (cost - salvage).coerceAtLeast(0.0)
        if (depreciableAmount <= 0.0) return 0.0

        if (annualReturnPercent <= 0.0) {
            return depreciableAmount / usefulLifeMonths
        }

        val monthlyRate = (annualReturnPercent / 100.0) / 12.0
        val compoundFactor = (1.0 + monthlyRate).pow(usefulLifeMonths.toDouble()) - 1.0

        return if (compoundFactor > 0.0) {
            depreciableAmount * (monthlyRate / compoundFactor)
        } else {
            depreciableAmount / usefulLifeMonths
        }
    }

    /**
     * Dynamically recalculates the remaining required monthly SIP based on market fluctuations.
     *
     * If [remainingDeficit] <= 0: The sinking fund is 100% funded (or ahead of schedule), returns 0.0.
     * If [remainingMonths] <= 0: Returns the full remaining deficit (immediate settlement needed).
     */
    fun calculateDynamicRebalancedDeposit(
        remainingDeficit: Double,
        remainingMonths: Int,
        annualReturnPercent: Double
    ): Double {
        if (remainingDeficit <= 0.0) return 0.0
        if (remainingMonths <= 0) return remainingDeficit

        if (annualReturnPercent <= 0.0) {
            return remainingDeficit / remainingMonths
        }

        val monthlyRate = (annualReturnPercent / 100.0) / 12.0
        val compoundFactor = (1.0 + monthlyRate).pow(remainingMonths.toDouble()) - 1.0

        return if (compoundFactor > 0.0) {
            remainingDeficit * (monthlyRate / compoundFactor)
        } else {
            remainingDeficit / remainingMonths
        }
    }

    /**
     * Calculates True Cost of Ownership (TCO) using the Annuity Method.
     *
     * Opportunity Cost = currentBookValue * (annualOpportunityRate / 100 / 12)
     * Total Economic Cost = monthlyDepreciation + opportunityCost
     *
     * Returns Pair(opportunityCost, trueEconomicCost).
     */
    fun calculateTrueCostOfOwnership(
        currentBookValue: Double,
        monthlyDepreciation: Double,
        annualOpportunityRate: Double
    ): Pair<Double, Double> {
        val safeBookValue = currentBookValue.coerceAtLeast(0.0)
        val safeDepreciation = monthlyDepreciation.coerceAtLeast(0.0)

        val monthlyOppRate = if (annualOpportunityRate > 0.0) {
            (annualOpportunityRate / 100.0) / 12.0
        } else {
            0.0
        }

        val opportunityCost = safeBookValue * monthlyOppRate
        val trueEconomicCost = safeDepreciation + opportunityCost

        return Pair(opportunityCost, trueEconomicCost)
    }
}
