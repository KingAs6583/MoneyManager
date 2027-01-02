package com.fidluc.moneymanager.domain.debt

import com.fidluc.moneymanager.core.utils.FinancialMathUtils
import com.fidluc.moneymanager.data.database.model.InterestCalculationType
import kotlin.math.ceil
import kotlin.math.ln1p
import kotlin.math.pow

/**
 * Pure Kotlin zero-GC calculation engine for institutional bank loans, mortgages,
 * and monthly equated installments (EMI), supporting both Reducing Balance and Flat Rate loans.
 */
object LoanAmortizationEngine {

    /**
     * Calculates the monthly EMI for either Reducing Balance or Flat Rate loans:
     * - REDUCING: E = P * r * (1 + r)^n / ((1 + r)^n - 1)
     * - FLAT: Total Interest = P * (annualRate / 100) * (n / 12); E = (P + Total Interest) / n
     */
    fun calculateMonthlyEmi(
        principal: Double,
        annualInterestRatePercent: Double,
        tenureMonths: Int,
        interestType: InterestCalculationType = InterestCalculationType.REDUCING
    ): Double {
        if (!principal.isFinite() || !annualInterestRatePercent.isFinite()) return 0.0
        if (principal <= 0.0 || tenureMonths <= 0) return 0.0
        if (annualInterestRatePercent <= 0.0) {
            return roundTwoDecimals(principal / tenureMonths)
        }

        if (interestType == InterestCalculationType.FLAT) {
            val totalInterest =
                principal * (annualInterestRatePercent / 100.0) * (tenureMonths / 12.0)
            return roundTwoDecimals((principal + totalInterest) / tenureMonths)
        }

        val monthlyRate = annualInterestRatePercent / (12.0 * 100.0)
        val invRateFactor = (1.0 + monthlyRate).pow(-tenureMonths.toDouble())
        val denom = 1.0 - invRateFactor
        if (!denom.isFinite() || denom <= 0.0) {
            return roundTwoDecimals(principal / tenureMonths)
        }

        val emi = principal * monthlyRate / denom
        return roundTwoDecimals(emi)
    }

    /**
     * Estimates the remaining monthly installments to pay off [outstandingBalance] at [emiAmount].
     * Returns:
     * - `0` if [outstandingBalance] <= 0.005
     * - `null` if inputs are non-finite or [emiAmount] <= 0.0
     * - `-1` sentinel ("Won't amortize") for REDUCING loans when `emiAmount <= balance * r`
     * - positive ceiling month count otherwise.
     */
    fun estimateRemainingMonths(
        outstandingBalance: Double,
        annualInterestRatePercent: Double,
        emiAmount: Double,
        interestType: InterestCalculationType = InterestCalculationType.REDUCING
    ): Int? {
        if (!outstandingBalance.isFinite() || !annualInterestRatePercent.isFinite() || !emiAmount.isFinite()) {
            return null
        }
        if (outstandingBalance <= 0.005) return 0
        if (emiAmount <= 0.0) return null

        val monthlyRate = if (annualInterestRatePercent > 0.0) {
            annualInterestRatePercent / (12.0 * 100.0)
        } else {
            0.0
        }
        if (interestType == InterestCalculationType.FLAT || monthlyRate == 0.0) {
            return ceil(outstandingBalance / emiAmount).toInt().coerceAtLeast(1)
        }

        val monthlyInterest = outstandingBalance * monthlyRate
        if (emiAmount <= monthlyInterest) return -1
        if (emiAmount >= outstandingBalance + monthlyInterest) return 1
        val negRatio = -(monthlyInterest / emiAmount)
        if (negRatio <= -1.0 || !negRatio.isFinite()) return -1
        val denom = ln1p(monthlyRate)
        if (denom <= 0.0 || !denom.isFinite()) return -1
        val months = -ln1p(negRatio) / denom
        if (!months.isFinite() || months <= 0.0) return -1
        return ceil(months).toInt().coerceAtLeast(1)
    }

    /**
     * Solves for the equivalent Reducing Balance annual APR (%) that yields the same monthly EMI
     * as a Flat Rate loan, using binary search (bisection) over annual rates in [0%, 200%].
     */
    fun calculateEffectiveReducingApr(
        principal: Double,
        flatAnnualRatePercent: Double,
        tenureMonths: Int
    ): Double {
        if (!principal.isFinite() || !flatAnnualRatePercent.isFinite()) return 0.0
        if (principal <= 0.0 || flatAnnualRatePercent <= 0.0 || tenureMonths <= 0) return 0.0
        val targetEmi = calculateMonthlyEmi(
            principal = principal,
            annualInterestRatePercent = flatAnnualRatePercent,
            tenureMonths = tenureMonths,
            interestType = InterestCalculationType.FLAT
        )
        var low = 0.0
        var high = 200.0
        repeat(40) {
            val mid = (low + high) * 0.5
            val midEmi = calculateMonthlyEmi(
                principal = principal,
                annualInterestRatePercent = mid,
                tenureMonths = tenureMonths,
                interestType = InterestCalculationType.REDUCING
            )
            if (midEmi < targetEmi) {
                low = mid
            } else {
                high = mid
            }
        }
        return roundTwoDecimals((low + high) * 0.5)
    }

    /**
     * Estimates the interest portion for the current period:
     * - REDUCING: Outstanding Balance * (Annual Rate / 12 / 100)
     * - FLAT: Original Principal * (Annual Rate / 12 / 100)
     */
    fun estimatePeriodInterest(
        outstandingBalance: Double,
        annualInterestRatePercent: Double,
        interestType: InterestCalculationType = InterestCalculationType.REDUCING,
        originalPrincipal: Double = outstandingBalance
    ): Double {
        val base =
            if (interestType == InterestCalculationType.FLAT) originalPrincipal else outstandingBalance
        if (!base.isFinite() || !annualInterestRatePercent.isFinite()) return 0.0
        if (base <= 0.0 || annualInterestRatePercent <= 0.0) return 0.0
        val monthlyRate = annualInterestRatePercent / (12.0 * 100.0)
        return roundTwoDecimals(base * monthlyRate)
    }

    /**
     * Estimates the smart split of a total payment into (Principal, Interest).
     */
    fun calculateSmartSplit(
        totalPayment: Double,
        outstandingBalance: Double,
        annualInterestRatePercent: Double,
        interestType: InterestCalculationType = InterestCalculationType.REDUCING,
        originalPrincipal: Double = outstandingBalance
    ): Pair<Double, Double> {
        if (!totalPayment.isFinite() || totalPayment <= 0.0) return 0.0 to 0.0
        val estimatedInterest = estimatePeriodInterest(
            outstandingBalance = outstandingBalance,
            annualInterestRatePercent = annualInterestRatePercent,
            interestType = interestType,
            originalPrincipal = originalPrincipal
        )
        val interestPart = roundTwoDecimals(estimatedInterest.coerceAtMost(totalPayment))
        val principalPart = roundTwoDecimals((totalPayment - interestPart).coerceAtLeast(0.0))
        return principalPart to interestPart
    }

    /**
     * Helper to round to 2 decimal places with financial precision.
     */
    fun roundTwoDecimals(value: Double): Double {
        return FinancialMathUtils.roundFiat(value)
    }
}
