package com.fidluc.moneymanager.domain.debt

import com.fidluc.moneymanager.core.utils.FinancialMathUtils
import kotlin.math.pow

/**
 * Pure Kotlin zero-GC calculation engine for institutional bank loans, mortgages,
 * and monthly equated installments (EMI).
 */
object LoanAmortizationEngine {

    /**
     * Calculates the monthly EMI using the standard reducing balance formula:
     * E = P * r * (1 + r)^n / ((1 + r)^n - 1)
     * where:
     *   P = Principal amount
     *   r = Monthly interest rate (annualRate / 12 / 100)
     *   n = Loan tenure in months
     *
     * If annualRate <= 0.0, returns P / n.
     * If tenureMonths <= 0 or principal <= 0.0, returns 0.0.
     */
    fun calculateMonthlyEmi(
        principal: Double,
        annualInterestRatePercent: Double,
        tenureMonths: Int
    ): Double {
        if (principal <= 0.0 || tenureMonths <= 0) return 0.0
        if (annualInterestRatePercent <= 0.0) {
            return roundTwoDecimals(principal / tenureMonths)
        }

        val monthlyRate = annualInterestRatePercent / (12.0 * 100.0)
        val rateFactor = (1.0 + monthlyRate).pow(tenureMonths.toDouble())
        if (rateFactor - 1.0 == 0.0) return roundTwoDecimals(principal / tenureMonths)

        val emi = principal * monthlyRate * rateFactor / (rateFactor - 1.0)
        return roundTwoDecimals(emi)
    }

    /**
     * Estimates the interest portion for the current period based on the outstanding principal balance.
     * Period Interest = Outstanding Balance * (Annual Rate / 12 / 100)
     */
    fun estimatePeriodInterest(
        outstandingBalance: Double,
        annualInterestRatePercent: Double
    ): Double {
        if (outstandingBalance <= 0.0 || annualInterestRatePercent <= 0.0) return 0.0
        val monthlyRate = annualInterestRatePercent / (12.0 * 100.0)
        return roundTwoDecimals(outstandingBalance * monthlyRate)
    }

    /**
     * Estimates the smart split of a total payment into (Principal, Interest).
     * If totalPayment <= periodInterest, all of totalPayment is treated as interest.
     * Otherwise:
     *   Interest = min(periodInterest, totalPayment)
     *   Principal = totalPayment - Interest
     */
    fun calculateSmartSplit(
        totalPayment: Double,
        outstandingBalance: Double,
        annualInterestRatePercent: Double
    ): Pair<Double, Double> {
        if (totalPayment <= 0.0) return 0.0 to 0.0
        val estimatedInterest =
            estimatePeriodInterest(outstandingBalance, annualInterestRatePercent)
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
