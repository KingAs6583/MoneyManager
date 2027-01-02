package com.fidluc.moneymanager.core.utils

import kotlin.math.pow

/**
 * Pure, zero-allocation financial math engine for Fixed Deposits, Recurring Deposits,
 * and Government / SGB Bonds calculations.
 *
 * Designed to strictly adhere to .agent/skills/cpu-memory-cache-optimization/SKILL.md
 * (unboxed Double primitives, zero heap allocation, contiguous CPU register execution).
 */
object FixedIncomeCalculator {

    private const val MS_PER_DAY = 86_400_000.0
    private const val MS_PER_DAY_LONG = 86_400_000L
    private const val DAYS_PER_YEAR = 365.25

    /**
     * Calculates the maturity amount of a Fixed Deposit with periodic compounding.
     *
     * Formula:
     * A = P * (1 + r / n)^(n * (tenureMonths / 12))
     *
     * where:
     * - [principal] = Initial lump sum deposit
     * - [annualRatePercent] = Stated annual interest rate in percent (e.g. 7.1 for 7.1%)
     * - [tenureMonths] = Tenure in months
     * - [compoundingPerYear] = Compounding frequency (4 for quarterly, 12 for monthly, 1 for annual)
     */
    fun calculateFDMaturityAmount(
        principal: Double,
        annualRatePercent: Double,
        tenureMonths: Int,
        compoundingPerYear: Int = 4
    ): Double {
        if (!principal.isFinite() || principal <= 0.0 || tenureMonths <= 0) {
            return if (principal.isFinite()) principal else 0.0
        }
        if (!annualRatePercent.isFinite() || annualRatePercent <= 0.0) return principal

        val rateDecimal = (annualRatePercent / 100.0)
        val n = if (compoundingPerYear > 0) compoundingPerYear.toDouble() else 4.0
        val years = tenureMonths.toDouble() / 12.0

        val base = 1.0 + (rateDecimal / n)
        val exponent = n * years
        return principal * base.pow(exponent)
    }

    /**
     * Calculates the accrued interest from [startDate] up to [currentDate].
     *
     * Formula:
     * Accrued = P * (1 + r / n)^(n * (elapsedDays / 365.25)) - P
     */
    fun calculateAccruedInterest(
        principal: Double,
        annualRatePercent: Double,
        startDate: Long,
        currentDate: Long,
        compoundingPerYear: Int = 4
    ): Double {
        if (!principal.isFinite() || !annualRatePercent.isFinite() ||
            principal <= 0.0 || annualRatePercent <= 0.0 || currentDate <= startDate
        ) return 0.0

        val elapsedMs = (currentDate - startDate).toDouble()
        val elapsedDays = elapsedMs / MS_PER_DAY
        val years = elapsedDays / DAYS_PER_YEAR

        val rateDecimal = (annualRatePercent / 100.0)
        val n = if (compoundingPerYear > 0) compoundingPerYear.toDouble() else 4.0

        val base = 1.0 + (rateDecimal / n)
        val exponent = n * years
        val currentValue = principal * base.pow(exponent)

        return (currentValue - principal).coerceAtLeast(0.0)
    }

    /**
     * Calculates periodic coupon payment for a Bond (such as SGB or G-Sec).
     *
     * Formula:
     * Coupon = Face Value * (annualCouponPercent / 100) / frequencyPerYear
     *
     * Example: SGB Face Value ₹10,000, 2.5% p.a., semi-annual (2) -> ₹125.00
     */
    fun calculateBondCoupon(
        faceValue: Double,
        annualCouponPercent: Double,
        frequencyPerYear: Int = 2
    ): Double {
        if (!faceValue.isFinite() || !annualCouponPercent.isFinite() ||
            faceValue <= 0.0 || annualCouponPercent <= 0.0
        ) return 0.0
        val freq = if (frequencyPerYear > 0) frequencyPerYear.toDouble() else 2.0
        return (faceValue * (annualCouponPercent / 100.0)) / freq
    }

    /**
     * Parses stored compounding frequency string into periods per year with zero allocations.
     */
    fun parseCompoundingPerYear(frequency: String): Int = when (frequency) {
        "MONTHLY" -> 12
        "QUARTERLY" -> 4
        "SEMI_ANNUAL" -> 2
        "ANNUAL" -> 1
        else -> 4
    }

    /**
     * Calculates simple accrued interest for periodic-payout FDs and coupon-bearing Bonds.
     *
     * Formula:
     * Accrued = P * (r / 100) * (elapsedDays / 365.25)
     */
    fun calculateSimpleAccruedInterest(
        principal: Double,
        annualRatePercent: Double,
        startDate: Long,
        currentDate: Long
    ): Double {
        if (!principal.isFinite() || !annualRatePercent.isFinite() ||
            principal <= 0.0 || annualRatePercent <= 0.0 || currentDate <= startDate
        ) return 0.0
        val elapsedDays = (currentDate - startDate).toDouble() / MS_PER_DAY
        val years = elapsedDays / DAYS_PER_YEAR
        return (principal * (annualRatePercent / 100.0) * years).coerceAtLeast(0.0)
    }

    /**
     * Calculates remaining days to maturity. Returns 0 if already matured.
     */
    fun calculateDaysToMaturity(
        currentDate: Long,
        maturityDate: Long?
    ): Long {
        if (maturityDate == null || maturityDate <= currentDate) return 0L
        return ((maturityDate - currentDate) / MS_PER_DAY_LONG).coerceAtLeast(0L)
    }
}
