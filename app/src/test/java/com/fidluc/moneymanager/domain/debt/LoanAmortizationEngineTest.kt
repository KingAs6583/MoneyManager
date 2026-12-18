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
}
