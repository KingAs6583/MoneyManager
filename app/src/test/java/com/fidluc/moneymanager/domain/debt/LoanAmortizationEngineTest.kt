package com.fidluc.moneymanager.domain.debt

import com.fidluc.moneymanager.data.database.model.InterestCalculationType
import org.junit.Assert.assertEquals
import org.junit.Test

class LoanAmortizationEngineTest {

    @Test
    fun testZeroInterestEmi() {
        // $12,000 for 12 months at 0% = $1,000 / mo
        val emi = LoanAmortizationEngine.calculateMonthlyEmi(
            principal = 12000.0,
            annualInterestRatePercent = 0.0,
            tenureMonths = 12
        )
        assertEquals(1000.0, emi, 0.01)
    }

    @Test
    fun testStandardEmiCalculation() {
        // $100,000 at 7.5% for 240 months (20 years) = $805.59 / mo
        val emi = LoanAmortizationEngine.calculateMonthlyEmi(
            principal = 100000.0,
            annualInterestRatePercent = 7.5,
            tenureMonths = 240
        )
        assertEquals(805.59, emi, 0.05)

        // $10,000 at 10% for 24 months = $461.45 / mo
        val emi2 = LoanAmortizationEngine.calculateMonthlyEmi(
            principal = 10000.0,
            annualInterestRatePercent = 10.0,
            tenureMonths = 24
        )
        assertEquals(461.45, emi2, 0.05)
    }

    @Test
    fun testEstimatePeriodInterest() {
        // $100,000 balance at 12% = $1,000 interest per month
        val interest = LoanAmortizationEngine.estimatePeriodInterest(
            outstandingBalance = 100000.0,
            annualInterestRatePercent = 12.0
        )
        assertEquals(1000.0, interest, 0.01)

        // $10,000 balance at 10% = 10,000 * (10 / 1200) = $83.33
        val interest2 = LoanAmortizationEngine.estimatePeriodInterest(
            outstandingBalance = 10000.0,
            annualInterestRatePercent = 10.0
        )
        assertEquals(83.33, interest2, 0.01)
    }

    @Test
    fun testSmartSplit() {
        // Outstanding $10,000, 10% interest -> period interest is $83.33
        // Total payment = $461.45 -> Principal = $378.12, Interest = $83.33
        val (principal, interest) = LoanAmortizationEngine.calculateSmartSplit(
            totalPayment = 461.45,
            outstandingBalance = 10000.0,
            annualInterestRatePercent = 10.0
        )
        assertEquals(83.33, interest, 0.01)
        assertEquals(378.12, principal, 0.01)
        assertEquals(461.45, principal + interest, 0.01)
    }

    @Test
    fun testFlatRateEmiAndEffectiveApr() {
        // $100,000 at 10% FLAT for 12 months -> Total Interest = 10,000, EMI = 110,000 / 12 = 9,166.67
        val flatEmi = LoanAmortizationEngine.calculateMonthlyEmi(
            principal = 100000.0,
            annualInterestRatePercent = 10.0,
            tenureMonths = 12,
            interestType = InterestCalculationType.FLAT
        )
        assertEquals(9166.67, flatEmi, 0.01)

        // Effective Reducing APR for 10% Flat over 12 months is ~17.97%
        val effectiveApr = LoanAmortizationEngine.calculateEffectiveReducingApr(
            principal = 100000.0,
            flatAnnualRatePercent = 10.0,
            tenureMonths = 12
        )
        assertEquals(17.97, effectiveApr, 0.15)
    }

    @Test
    fun testNonFiniteAndExtremeInputs_returnZeroSafely() {
        assertEquals(0.0, LoanAmortizationEngine.calculateMonthlyEmi(Double.NaN, 10.0, 12), 0.0)
        assertEquals(
            0.0,
            LoanAmortizationEngine.calculateMonthlyEmi(Double.POSITIVE_INFINITY, 10.0, 12),
            0.0
        )
        assertEquals(0.0, LoanAmortizationEngine.calculateMonthlyEmi(10000.0, Double.NaN, 12), 0.0)
        assertEquals(0.0, LoanAmortizationEngine.calculateMonthlyEmi(-5000.0, 10.0, 12), 0.0)
        assertEquals(
            0.0,
            LoanAmortizationEngine.calculateEffectiveReducingApr(
                Double.POSITIVE_INFINITY,
                10.0,
                12
            ),
            0.0
        )
        assertEquals(0.0, LoanAmortizationEngine.estimatePeriodInterest(Double.NaN, 10.0), 0.0)
        val (p, i) = LoanAmortizationEngine.calculateSmartSplit(
            Double.POSITIVE_INFINITY,
            10000.0,
            10.0
        )
        assertEquals(0.0, p, 0.0)
        assertEquals(0.0, i, 0.0)
        // Extreme tenure/rate where (1 + r)^n overflows: overflow-safe form approaches P * r
        val overflowEmi = LoanAmortizationEngine.calculateMonthlyEmi(12000.0, 10000.0, 1200)
        assertEquals(100000.0, overflowEmi, 0.01)
        val highRateEmi = LoanAmortizationEngine.calculateMonthlyEmi(1_000_000.0, 100.0, 10_000)
        assertEquals(83333.33, highRateEmi, 0.01)
    }

    @Test
    fun testEstimateRemainingMonths_edgeCasesAndAmortization() {
        // Zero balance -> 0
        assertEquals(0, LoanAmortizationEngine.estimateRemainingMonths(0.0, 10.0, 500.0))
        // Non-finite or non-positive EMI -> null
        assertEquals(null, LoanAmortizationEngine.estimateRemainingMonths(10000.0, 10.0, 0.0))
        assertEquals(null, LoanAmortizationEngine.estimateRemainingMonths(10000.0, 10.0, -100.0))
        assertEquals(null, LoanAmortizationEngine.estimateRemainingMonths(Double.NaN, 10.0, 500.0))
        // 0% loan -> ceil(10000 / 3000) = 4
        assertEquals(4, LoanAmortizationEngine.estimateRemainingMonths(10000.0, 0.0, 3000.0))
        // Very small positive rate stays numerically stable via ln1p
        assertEquals(
            21,
            LoanAmortizationEngine.estimateRemainingMonths(10000.0, 0.00000000000001, 500.0)
        )
        // EMI <= monthly interest on REDUCING loan -> -1 ("Won't amortize")
        assertEquals(
            -1,
            LoanAmortizationEngine.estimateRemainingMonths(
                100000.0,
                12.0,
                1000.0,
                InterestCalculationType.REDUCING
            )
        )
        assertEquals(
            -1,
            LoanAmortizationEngine.estimateRemainingMonths(
                100000.0,
                12.0,
                500.0,
                InterestCalculationType.REDUCING
            )
        )
        // Standard 24-month REDUCING loan: $10,000 at 10% with $461.45 EMI -> 24 months
        assertEquals(
            24,
            LoanAmortizationEngine.estimateRemainingMonths(
                10000.0,
                10.0,
                461.45,
                InterestCalculationType.REDUCING
            )
        )
        // FLAT loan ignores compounding -> ceil(10000 / 2500) = 4
        assertEquals(
            4,
            LoanAmortizationEngine.estimateRemainingMonths(
                10000.0,
                12.0,
                2500.0,
                InterestCalculationType.FLAT
            )
        )
        // Exact one-month payoff boundary: $1,200 at 11% APR -> $11.00 monthly interest, $1,211.00 total due
        assertEquals(
            2,
            LoanAmortizationEngine.estimateRemainingMonths(
                1200.0,
                11.0,
                1210.99,
                InterestCalculationType.REDUCING
            )
        )
        assertEquals(
            1,
            LoanAmortizationEngine.estimateRemainingMonths(
                1200.0,
                11.0,
                1211.0,
                InterestCalculationType.REDUCING
            )
        )
    }
}
