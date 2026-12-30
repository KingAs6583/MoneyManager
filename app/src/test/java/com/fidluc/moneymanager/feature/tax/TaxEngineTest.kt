package com.fidluc.moneymanager.feature.tax

import com.fidluc.moneymanager.data.database.entity.InvestmentTradeEntity
import com.fidluc.moneymanager.data.database.model.IntentTag
import com.fidluc.moneymanager.data.database.model.TradeStatus
import com.fidluc.moneymanager.data.database.model.TradeType
import com.fidluc.moneymanager.domain.tax.AdvanceTaxEngine
import com.fidluc.moneymanager.domain.tax.CapitalGainsSummary
import com.fidluc.moneymanager.domain.tax.UniversalCapitalGainsEngine
import com.fidluc.moneymanager.domain.tax.toFallbackProfile
import com.fidluc.moneymanager.domain.tax.TaxBracketModel
import com.fidluc.moneymanager.domain.tax.TaxDeductions
import com.fidluc.moneymanager.domain.tax.TaxHarvestingEngine
import com.fidluc.moneymanager.domain.tax.TaxPolicyConfig
import com.fidluc.moneymanager.domain.tax.TaxProfileModel
import com.fidluc.moneymanager.domain.tax.TaxRebateMode
import com.fidluc.moneymanager.domain.tax.TaxRegime
import com.fidluc.moneymanager.domain.tax.UniversalTaxEngine
import com.fidluc.moneymanager.domain.tax.toTaxAssessmentResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TaxEngineTest {

    private fun indiaNewRegimeProfile(
        standardDeduction: Double = 75_000.0,
        zeroTaxRebateLimit: Double = 700_000.0
    ) = TaxProfileModel(
        id = "in_new_2024",
        displayName = "India New Regime (FY 24-25)",
        countryCode = "IN",
        currencyCode = "INR",
        isCustom = false,
        isDefault = true,
        fiscalYearStartMonth = 4,
        standardDeduction = standardDeduction,
        brackets = listOf(
            TaxBracketModel(300_000.0, 0.0),
            TaxBracketModel(700_000.0, 5.0),
            TaxBracketModel(1_000_000.0, 10.0),
            TaxBracketModel(1_200_000.0, 15.0),
            TaxBracketModel(1_500_000.0, 20.0),
            TaxBracketModel(1.0E12, 30.0)
        ),
        zeroTaxRebateLimit = zeroTaxRebateLimit,
        cessOrSurtaxPct = 4.0,
        equityHoldingPeriodDays = 365,
        otherAssetHoldingPeriodDays = 730,
        stcgRate = 0.20,
        ltcgRate = 0.125,
        ltcgAnnualExemption = 125_000.0,
        advanceTaxThreshold = 10_000.0,
        advanceTaxSchedule = emptyList(),
        defaultIndirectTaxRate = 18.0,
        defaultIndirectTaxMode = "EXCLUSIVE",
        indirectTaxName = "GST",
        defaultWithholdingRate = 10.0,
        withholdingTaxName = "TDS",
        rebateMode = TaxRebateMode.MARGINAL_RELIEF,
        maxRebateAmount = 25_000.0,
        allowItemizedDeductions = false
    )

    private fun indiaOldRegimeProfile(
        standardDeduction: Double = 50_000.0
    ) = TaxProfileModel(
        id = "in_old_2024",
        displayName = "India Old Regime (FY 24-25)",
        countryCode = "IN",
        currencyCode = "INR",
        isCustom = false,
        isDefault = false,
        fiscalYearStartMonth = 4,
        standardDeduction = standardDeduction,
        brackets = listOf(
            TaxBracketModel(250_000.0, 0.0),
            TaxBracketModel(500_000.0, 5.0),
            TaxBracketModel(1_000_000.0, 20.0),
            TaxBracketModel(1.0E12, 30.0)
        ),
        zeroTaxRebateLimit = 500_000.0,
        cessOrSurtaxPct = 4.0,
        equityHoldingPeriodDays = 365,
        otherAssetHoldingPeriodDays = 730,
        stcgRate = 0.20,
        ltcgRate = 0.125,
        ltcgAnnualExemption = 125_000.0,
        advanceTaxThreshold = 10_000.0,
        advanceTaxSchedule = emptyList(),
        defaultIndirectTaxRate = 18.0,
        defaultIndirectTaxMode = "EXCLUSIVE",
        indirectTaxName = "GST",
        defaultWithholdingRate = 10.0,
        withholdingTaxName = "TDS",
        rebateMode = TaxRebateMode.FULL_REBATE,
        maxRebateAmount = 12_500.0,
        allowItemizedDeductions = true
    )

    @Test
    fun testNewRegime_zeroTaxUpTo775kWithStandardDeduction() {
        // Income of 7.75L with 75k standard deduction leaves 7.00L taxable income -> 0 tax due to 87A rebate
        val result = UniversalTaxEngine.calculateTax(
            grossIncome = 775_000.0,
            allowableDeductions = 0.0,
            capitalGainsTax = 0.0,
            prepaidCredits = 0.0,
            profile = indiaNewRegimeProfile()
        ).toTaxAssessmentResult(TaxRegime.NEW)

        assertEquals(TaxRegime.NEW, result.regime)
        assertEquals(775_000.0, result.grossIncome, 0.01)
        assertEquals(75_000.0, result.standardDeduction, 0.01)
        assertEquals(700_000.0, result.netTaxableNormalIncome, 0.01)
        assertEquals(20_000.0, result.baseSlabTax, 0.01) // 5% on 4L
        assertEquals(20_000.0, result.rebate87A, 0.01)   // 100% 87A rebate
        assertEquals(0.0, result.taxAfterRebate, 0.01)
        assertEquals(0.0, result.totalTaxLiability, 0.01)
    }

    @Test
    fun testNewRegime_marginalReliefJustAbove700kTaxable() {
        // Income of 7.85L with 75k std deduction gives 7.10L taxable income (10,000 excess over 7L)
        val result = UniversalTaxEngine.calculateTax(
            grossIncome = 785_000.0,
            allowableDeductions = 0.0,
            capitalGainsTax = 0.0,
            prepaidCredits = 0.0,
            profile = indiaNewRegimeProfile()
        ).toTaxAssessmentResult(TaxRegime.NEW)

        assertEquals(710_000.0, result.netTaxableNormalIncome, 0.01)
        assertEquals(21_000.0, result.baseSlabTax, 0.01) // 20k + (10k * 10%) = 21,000
        // Marginal relief caps tax at excess income (10,000)
        assertEquals(10_000.0, result.taxAfterRebate, 0.01)
        assertEquals(11_000.0, result.rebate87A, 0.01)
        assertEquals(400.0, result.healthAndEducationCess, 0.01) // 4% on 10k
        assertEquals(10_400.0, result.totalTaxLiability, 0.01)
    }

    @Test
    fun testNewRegime_highIncomeSlabs() {
        // Income of 18L with 75k std deduction -> 17.25L taxable
        val result = UniversalTaxEngine.calculateTax(
            grossIncome = 1_800_000.0,
            allowableDeductions = 0.0,
            capitalGainsTax = 0.0,
            prepaidCredits = 0.0,
            profile = indiaNewRegimeProfile()
        ).toTaxAssessmentResult(TaxRegime.NEW)

        assertEquals(1_725_000.0, result.netTaxableNormalIncome, 0.01)
        // Slabs: 3-7L (5% = 20k), 7-10L (10% = 30k), 10-12L (15% = 30k), 12-15L (20% = 60k), 15-17.25L (30% = 67.5k)
        // Total base = 207,500. Cess = 4% on 207,500 = 8,300. Total = 215,800.
        assertEquals(207_500.0, result.baseSlabTax, 0.01)
        assertEquals(8_300.0, result.healthAndEducationCess, 0.01)
        assertEquals(215_800.0, result.totalTaxLiability, 0.01)
    }

    @Test
    fun testOldRegime_withDeductionsAndCapping() {
        val deductions = TaxDeductions(
            section80C = 180_000.0, // Should be capped at 1.5L
            section80D = 25_000.0,  // Standard self/family cap
            section24b = 250_000.0  // Should be capped at 2L
        )

        // Total allowable = 150k + 25k + 200k = 375,000
        assertEquals(375_000.0, deductions.totalAllowable, 0.01)

        val result = UniversalTaxEngine.calculateTax(
            grossIncome = 1_200_000.0,
            allowableDeductions = deductions.totalAllowable,
            capitalGainsTax = 0.0,
            prepaidCredits = 0.0,
            profile = indiaOldRegimeProfile()
        ).toTaxAssessmentResult(TaxRegime.OLD)

        assertEquals(TaxRegime.OLD, result.regime)
        assertEquals(50_000.0, result.standardDeduction, 0.01)
        assertEquals(375_000.0, result.allowableDeductions, 0.01)
        // Taxable = 1,200,000 - 50,000 - 375,000 = 775,000
        assertEquals(775_000.0, result.netTaxableNormalIncome, 0.01)
        // Slabs: 2.5-5L (5% = 12,500), 5-7.75L (20% on 275k = 55,000) -> 67,500
        assertEquals(67_500.0, result.baseSlabTax, 0.01)
        assertEquals(2_700.0, result.healthAndEducationCess, 0.01) // 4% on 67,500
        assertEquals(70_200.0, result.totalTaxLiability, 0.01)
    }

    @Test
    fun testCapitalGains_stcgAndLtcgWith125kExemption() {
        val now = System.currentTimeMillis()
        val oneYearAndMonth = 400L * 24 * 60 * 60 * 1000
        val sixMonths = 180L * 24 * 60 * 60 * 1000

        val trades = listOf(
            // Long Term Equity Trade (Held 400 days, Net PnL = +200,000)
            InvestmentTradeEntity(
                id = 1,
                accountId = 10,
                symbol = "INFY",
                companyName = "Infosys",
                assetType = "EQUITY",
                intentTag = IntentTag.LONG_TERM,
                tradeType = TradeType.SELL,
                tradeTimestamp = now - oneYearAndMonth,
                exitTimestamp = now,
                quantity = 100.0,
                entryPrice = 1000.0,
                exitPrice = 3000.0,
                netPnl = 200_000.0,
                tradeStatus = TradeStatus.CLOSED
            ),
            // Short Term Equity Trade (Held 180 days, Net PnL = +50,000)
            InvestmentTradeEntity(
                id = 2,
                accountId = 10,
                symbol = "TCS",
                companyName = "Tata Consultancy",
                assetType = "EQUITY",
                intentTag = IntentTag.LONG_TERM,
                tradeType = TradeType.SELL,
                tradeTimestamp = now - sixMonths,
                exitTimestamp = now,
                quantity = 50.0,
                entryPrice = 3000.0,
                exitPrice = 4000.0,
                netPnl = 50_000.0,
                tradeStatus = TradeStatus.CLOSED
            )
        )

        val cg = UniversalCapitalGainsEngine.computeCapitalGains(
            trades,
            profile = TaxPolicyConfig().toFallbackProfile()
        )

        assertEquals(50_000.0, cg.equityStcg, 0.01)
        assertEquals(200_000.0, cg.equityLtcg, 0.01)
        assertEquals(125_000.0, cg.exemptLtcg, 0.01) // Statutory 1.25L exemption
        assertEquals(75_000.0, cg.taxableLtcg, 0.01) // 200k - 125k = 75k

        // STCG @ 20% on 50k = 10,000
        assertEquals(10_000.0, cg.stcgTax, 0.01)
        // LTCG @ 12.5% on 75k = 9,375
        assertEquals(9_375.0, cg.ltcgTax, 0.01)
        // Total CG Tax = 19,375
        assertEquals(19_375.0, cg.totalCapitalGainsTax, 0.01)
    }

    @Test
    fun testAdvanceTax_statutoryMilestones() {
        val totalTax = 100_000.0
        val tds = 20_000.0
        val advancePaid = 40_000.0

        // Net tax subject to advance tax = 100k - 20k = 80,000
        val milestones = AdvanceTaxEngine.evaluateMilestones(
            totalTaxLiability = totalTax,
            tdsWithheld = tds,
            advanceTaxPaid = advancePaid
        )

        assertEquals(4, milestones.size)
        // Q1 target (15% of 80k = 12,000) -> Paid 40k -> Fulfilled!
        val q1 = milestones[0]
        assertEquals("Q1", q1.quarterName)
        assertEquals(12_000.0, q1.cumulativeTargetAmount, 0.01)
        assertTrue(q1.isFulfilled)

        // Q2 target (45% of 80k = 36,000) -> Paid 40k -> Fulfilled!
        val q2 = milestones[1]
        assertEquals("Q2", q2.quarterName)
        assertEquals(36_000.0, q2.cumulativeTargetAmount, 0.01)
        assertTrue(q2.isFulfilled)

        // Q3 target (75% of 80k = 60,000) -> Paid 40k -> Shortfall of 20,000
        val q3 = milestones[2]
        assertEquals("Q3", q3.quarterName)
        assertEquals(60_000.0, q3.cumulativeTargetAmount, 0.01)
        assertEquals(20_000.0, q3.shortfallAmount, 0.01)
        assertFalse(q3.isFulfilled)

        // Q4 target (100% of 80k = 80,000) -> Paid 40k -> Shortfall of 40,000
        val q4 = milestones[3]
        assertEquals("Q4", q4.quarterName)
        assertEquals(80_000.0, q4.cumulativeTargetAmount, 0.01)
        assertEquals(40_000.0, q4.shortfallAmount, 0.01)
        assertFalse(q4.isFulfilled)
    }

    @Test
    fun testTaxHarvesting_sec112AExemptionQuotaAndOpportunities() {
        val now = System.currentTimeMillis()
        val oneYearPlus = 400L * 24 * 60 * 60 * 1000
        val sixMonths = 180L * 24 * 60 * 60 * 1000

        val openPositions = listOf(
            // Position 1: Held 400 days, Unrealized profit +50,000
            com.fidluc.moneymanager.data.database.entity.InvestmentPositionEntity(
                id = 1,
                accountId = 10,
                symbol = "HDFCBANK",
                name = "HDFC Bank Ltd",
                assetType = "EQUITY",
                intentTag = IntentTag.LONG_TERM,
                quantity = 100.0,
                averageBuyPrice = 1400.0,
                currentPrice = 1900.0,
                unrealizedPnl = 50_000.0,
                startDate = now - oneYearPlus
            ),
            // Position 2: Held 180 days (Short-term), Unrealized profit +30,000 (Not eligible for 112A LTCG harvest)
            com.fidluc.moneymanager.data.database.entity.InvestmentPositionEntity(
                id = 2,
                accountId = 10,
                symbol = "RELIANCE",
                name = "Reliance Industries",
                assetType = "EQUITY",
                intentTag = IntentTag.LONG_TERM,
                quantity = 50.0,
                averageBuyPrice = 2400.0,
                currentPrice = 3000.0,
                unrealizedPnl = 30_000.0,
                startDate = now - sixMonths
            ),
            // Position 3: Held 400 days, Unrealized loss -20,000 (Eligible for Loss Harvesting)
            com.fidluc.moneymanager.data.database.entity.InvestmentPositionEntity(
                id = 3,
                accountId = 10,
                symbol = "WIPRO",
                name = "Wipro Ltd",
                assetType = "EQUITY",
                intentTag = IntentTag.LONG_TERM,
                quantity = 200.0,
                averageBuyPrice = 500.0,
                currentPrice = 400.0,
                unrealizedPnl = -20_000.0,
                startDate = now - oneYearPlus
            )
        )

        // Case A: Realized LTCG is 25,000 (exemptLtcg consumed = 25,000) so remaining exemption = 100,000
        val cgSummaryA = CapitalGainsSummary(
            equityLtcg = 25_000.0,
            exemptLtcg = 25_000.0
        )
        val summaryA =
            TaxHarvestingEngine.computeHarvestingOpportunities(
                positions = openPositions,
                realizedCgSummary = cgSummaryA,
                currentTimestamp = now
            )

        assertEquals(125_000.0, summaryA.annualLtcgExemptionLimit, 0.01)
        assertEquals(25_000.0, summaryA.realizedLtcgSoFar, 0.01)
        assertEquals(100_000.0, summaryA.remainingLtcgExemption, 0.01)

        // HDFCBANK is eligible (held 400d, +50k profit <= 100k remaining quota)
        assertEquals(1, summaryA.harvestableOpportunities.size)
        val hdfcOpp = summaryA.harvestableOpportunities[0]
        assertEquals("HDFCBANK", hdfcOpp.symbol)
        assertEquals(50_000.0, hdfcOpp.eligibleExemptionAmount, 0.01)
        assertEquals(50_000.0, summaryA.totalHarvestableGains, 0.01)

        // WIPRO is eligible for loss harvesting
        assertEquals(1, summaryA.taxLossOffsetOpportunities.size)
        val wiproLoss = summaryA.taxLossOffsetOpportunities[0]
        assertEquals("WIPRO", wiproLoss.symbol)
        assertEquals(-20_000.0, wiproLoss.unrealizedPnl, 0.01)
        assertEquals(20_000.0, summaryA.totalUnrealizedLosses, 0.01)

        // Case B: Realized LTCG is already 125,000 (exemptLtcg consumed = 125,000; quota exhausted)
        val cgSummaryB = CapitalGainsSummary(
            equityLtcg = 125_000.0,
            exemptLtcg = 125_000.0
        )
        val summaryB =
            TaxHarvestingEngine.computeHarvestingOpportunities(
                positions = openPositions,
                realizedCgSummary = cgSummaryB,
                currentTimestamp = now
            )
        assertEquals(0.0, summaryB.remainingLtcgExemption, 0.01)
        assertTrue(summaryB.harvestableOpportunities.isEmpty())
        assertEquals(0.0, summaryB.totalHarvestableGains, 0.01)
        // Loss harvesting should still be available
        assertEquals(1, summaryB.taxLossOffsetOpportunities.size)
    }

    @Test
    fun testTaxPolicyConfig_customPolicyLimits() {
        // Test future policy amendment: LTCG exemption raised to 1.5L, STCG to 25%, New Regime Std Deduction to 1.0L, 80C cap to 2.0L
        val customConfig = TaxPolicyConfig(
            ltcgExemptionLimit = 150_000.0,
            stcgRate = 0.25,
            ltcgRate = 0.15,
            newRegimeStandardDeduction = 100_000.0,
            oldRegimeStandardDeduction = 75_000.0,
            cap80C = 200_000.0
        )

        // 1. New Regime Std Deduction reflects custom 100,000
        val newRegimeResult = UniversalTaxEngine.calculateTax(
            grossIncome = 800_000.0,
            allowableDeductions = 0.0,
            capitalGainsTax = 0.0,
            prepaidCredits = 0.0,
            profile = indiaNewRegimeProfile(standardDeduction = customConfig.newRegimeStandardDeduction)
        ).toTaxAssessmentResult(TaxRegime.NEW)
        assertEquals(100_000.0, newRegimeResult.standardDeduction, 0.01)
        assertEquals(700_000.0, newRegimeResult.netTaxableNormalIncome, 0.01)
        assertEquals(0.0, newRegimeResult.totalTaxLiability, 0.01) // Fully rebated under 7L

        // 2. Chapter VI-A 80C Capping reflects custom 200,000
        val deductions = TaxDeductions(section80C = 180_000.0)
        // With default 1.5L cap, allowable is 150k; with custom 2.0L cap, allowable is 180k
        assertEquals(150_000.0, deductions.totalAllowable, 0.01) // Default config
        assertEquals(180_000.0, deductions.totalAllowable(customConfig), 0.01) // Custom config

        // 3. Capital Gains Engine uses custom 150k exemption & 25% STCG
        val now = System.currentTimeMillis()
        val trades = listOf(
            InvestmentTradeEntity(
                id = 1,
                accountId = 10,
                symbol = "INFY",
                companyName = "Infosys",
                assetType = "EQUITY",
                intentTag = IntentTag.LONG_TERM,
                tradeType = TradeType.SELL,
                tradeTimestamp = now - 400L * 24 * 60 * 60 * 1000,
                exitTimestamp = now,
                quantity = 100.0,
                entryPrice = 1000.0,
                exitPrice = 3000.0,
                netPnl = 200_000.0,
                tradeStatus = TradeStatus.CLOSED
            ),
            InvestmentTradeEntity(
                id = 2,
                accountId = 10,
                symbol = "TCS",
                companyName = "Tata Consultancy",
                assetType = "EQUITY",
                intentTag = IntentTag.LONG_TERM,
                tradeType = TradeType.SELL,
                tradeTimestamp = now - 100L * 24 * 60 * 60 * 1000,
                exitTimestamp = now,
                quantity = 50.0,
                entryPrice = 3000.0,
                exitPrice = 4000.0,
                netPnl = 40_000.0,
                tradeStatus = TradeStatus.CLOSED
            )
        )

        val cg = UniversalCapitalGainsEngine.computeCapitalGains(
            trades,
            profile = customConfig.toFallbackProfile()
        )
        assertEquals(150_000.0, cg.exemptLtcg, 0.01) // 1.5L exemption applied
        assertEquals(50_000.0, cg.taxableLtcg, 0.01) // 200k - 150k = 50k
        assertEquals(7_500.0, cg.ltcgTax, 0.01)     // 15% on 50k
        assertEquals(10_000.0, cg.stcgTax, 0.01)    // 25% on 40k
        assertEquals(17_500.0, cg.totalCapitalGainsTax, 0.01)
    }
}
