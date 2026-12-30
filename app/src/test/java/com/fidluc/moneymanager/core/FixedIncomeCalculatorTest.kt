package com.fidluc.moneymanager.core

import com.fidluc.moneymanager.core.utils.FixedIncomeCalculator
import org.junit.Assert.assertEquals
import org.junit.Test

class FixedIncomeCalculatorTest {

    @Test
    fun calculateFDMaturityAmount_quarterlyCompounding_calculatesAccurateYield() {
        // ₹1,00,000 for 12 months at 7.1% p.a. compounded quarterly (n = 4)
        // A = 100000 * (1 + 0.071/4)^4 = 100000 * (1.01775)^4 = 107291.28
        val maturity = FixedIncomeCalculator.calculateFDMaturityAmount(
            principal = 100000.0,
            annualRatePercent = 7.1,
            tenureMonths = 12,
            compoundingPerYear = 4
        )
        assertEquals(107291.28, maturity, 0.05)
    }

    @Test
    fun calculateAccruedInterest_halfYearElapsed_returnsAccurateAccrual() {
        val start = 1_000_000_000L
        val halfYearMs = (365.25 / 2.0 * 86_400_000L).toLong()
        val current = start + halfYearMs

        val accrued = FixedIncomeCalculator.calculateAccruedInterest(
            principal = 100000.0,
            annualRatePercent = 7.1,
            startDate = start,
            currentDate = current,
            compoundingPerYear = 4
        )
        // At 6 months (t = 0.5), (1 + 0.071/4)^2 = 1.0358155 -> ₹3581.55
        assertEquals(3581.55, accrued, 1.0)
    }

    @Test
    fun calculateBondCoupon_semiAnnualSgb_returnsCorrectCoupon() {
        // SGB Face Value ₹10,000 @ 2.5% p.a. semi-annually = ₹125
        val coupon = FixedIncomeCalculator.calculateBondCoupon(
            faceValue = 10000.0,
            annualCouponPercent = 2.5,
            frequencyPerYear = 2
        )
        assertEquals(125.0, coupon, 0.001)
    }

    @Test
    fun calculateDaysToMaturity_futureDate_returnsExactDays() {
        val now = 100_000_000L
        val future = now + (184L * 86_400_000L)
        val days = FixedIncomeCalculator.calculateDaysToMaturity(now, future)
        assertEquals(184L, days)

        val past = now - 1000L
        assertEquals(0L, FixedIncomeCalculator.calculateDaysToMaturity(now, past))
    }

    @Test
    fun parseCompoundingPerYear_mapsKnownFrequenciesWithQuarterlyDefault() {
        assertEquals(12, FixedIncomeCalculator.parseCompoundingPerYear("MONTHLY"))
        assertEquals(4, FixedIncomeCalculator.parseCompoundingPerYear("QUARTERLY"))
        assertEquals(2, FixedIncomeCalculator.parseCompoundingPerYear("SEMI_ANNUAL"))
        assertEquals(1, FixedIncomeCalculator.parseCompoundingPerYear("ANNUAL"))
        assertEquals(4, FixedIncomeCalculator.parseCompoundingPerYear("UNKNOWN"))
    }

    @Test
    fun calculateSimpleAccruedInterest_halfYearElapsed_returnsSimpleAccrual() {
        val start = 1_000_000_000L
        val halfYearMs = (365.25 / 2.0 * 86_400_000L).toLong()
        val accrued = FixedIncomeCalculator.calculateSimpleAccruedInterest(
            principal = 100000.0,
            annualRatePercent = 8.0,
            startDate = start,
            currentDate = start + halfYearMs
        )
        assertEquals(4000.0, accrued, 1.0)
    }

    @Test
    fun calculators_nonFiniteInputs_returnZeroSafely() {
        assertEquals(0.0, FixedIncomeCalculator.calculateFDMaturityAmount(Double.NaN, 7.0, 12), 0.0)
        assertEquals(
            1000.0,
            FixedIncomeCalculator.calculateFDMaturityAmount(1000.0, Double.POSITIVE_INFINITY, 12),
            0.0
        )
        assertEquals(
            0.0,
            FixedIncomeCalculator.calculateAccruedInterest(1000.0, Double.NaN, 0L, 1000L),
            0.0
        )
        assertEquals(
            0.0,
            FixedIncomeCalculator.calculateSimpleAccruedInterest(
                Double.POSITIVE_INFINITY,
                7.0,
                0L,
                1000L
            ),
            0.0
        )
        assertEquals(0.0, FixedIncomeCalculator.calculateBondCoupon(10000.0, Double.NaN), 0.0)
    }
}
