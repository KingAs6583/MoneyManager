package com.fidluc.moneymanager.feature.tax

import com.fidluc.moneymanager.data.database.entity.InvestmentTradeEntity
import com.fidluc.moneymanager.data.database.entity.TaxTemplateEntity
import com.fidluc.moneymanager.data.database.model.IntentTag
import com.fidluc.moneymanager.data.database.model.TradeStatus
import com.fidluc.moneymanager.data.database.model.TradeType
import com.fidluc.moneymanager.domain.tax.AdvanceTaxMilestoneModel
import com.fidluc.moneymanager.domain.tax.TaxBracketModel
import com.fidluc.moneymanager.domain.tax.TaxProfileModel
import com.fidluc.moneymanager.domain.tax.TaxProfileParser
import com.fidluc.moneymanager.domain.tax.TaxRebateMode
import com.fidluc.moneymanager.domain.tax.TaxRegime
import com.fidluc.moneymanager.domain.tax.UniversalAdvanceTaxEngine
import com.fidluc.moneymanager.domain.tax.UniversalCapitalGainsEngine
import com.fidluc.moneymanager.domain.tax.UniversalTaxEngine
import com.fidluc.moneymanager.domain.tax.toTaxAssessmentResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class UniversalTaxEngineTest {

    private val indiaNewProfile = TaxProfileModel(
        id = "in_new_2024",
        displayName = "India - New Regime",
        countryCode = "IN",
        currencyCode = "INR",
        isCustom = false,
        isDefault = true,
        fiscalYearStartMonth = 4,
        standardDeduction = 75000.0,
        allowItemizedDeductions = false,
        rebateMode = TaxRebateMode.MARGINAL_RELIEF,
        brackets = listOf(
            TaxBracketModel(300000.0, 0.0),
            TaxBracketModel(700000.0, 5.0),
            TaxBracketModel(1000000.0, 10.0),
            TaxBracketModel(1200000.0, 15.0),
            TaxBracketModel(1500000.0, 20.0),
            TaxBracketModel(Double.MAX_VALUE, 30.0)
        ),
        zeroTaxRebateLimit = 700000.0,
        cessOrSurtaxPct = 4.0,
        equityHoldingPeriodDays = 365,
        otherAssetHoldingPeriodDays = 730,
        stcgRate = 0.20,
        ltcgRate = 0.125,
        ltcgAnnualExemption = 125000.0,
        advanceTaxThreshold = 10000.0,
        advanceTaxSchedule = listOf(
            AdvanceTaxMilestoneModel("Q1", 6, 15, 15.0),
            AdvanceTaxMilestoneModel("Q2", 9, 15, 45.0),
            AdvanceTaxMilestoneModel("Q3", 12, 15, 75.0),
            AdvanceTaxMilestoneModel("Q4", 3, 15, 100.0)
        ),
        defaultIndirectTaxRate = 18.0,
        defaultIndirectTaxMode = "EXCLUSIVE",
        indirectTaxName = "GST",
        defaultWithholdingRate = 10.0,
        withholdingTaxName = "TDS"
    )

    private val usFederalProfile = TaxProfileModel(
        id = "us_federal_2024",
        displayName = "US Federal Standard",
        countryCode = "US",
        currencyCode = "USD",
        isCustom = false,
        isDefault = true,
        fiscalYearStartMonth = 1,
        standardDeduction = 14600.0,
        brackets = listOf(
            TaxBracketModel(11600.0, 10.0),
            TaxBracketModel(47150.0, 12.0),
            TaxBracketModel(100525.0, 22.0),
            TaxBracketModel(191950.0, 24.0),
            TaxBracketModel(243725.0, 32.0),
            TaxBracketModel(609350.0, 35.0),
            TaxBracketModel(Double.MAX_VALUE, 37.0)
        ),
        zeroTaxRebateLimit = 0.0,
        cessOrSurtaxPct = 0.0,
        equityHoldingPeriodDays = 365,
        otherAssetHoldingPeriodDays = 365,
        stcgRate = 0.22,
        ltcgRate = 0.15,
        otherLtcgRate = 0.15,
        ltcgAnnualExemption = 0.0,
        advanceTaxThreshold = 1000.0,
        advanceTaxSchedule = listOf(
            AdvanceTaxMilestoneModel("Q1", 4, 15, 25.0),
            AdvanceTaxMilestoneModel("Q2", 6, 15, 50.0),
            AdvanceTaxMilestoneModel("Q3", 9, 15, 75.0),
            AdvanceTaxMilestoneModel("Q4", 1, 15, 100.0)
        ),
        defaultIndirectTaxRate = 0.0,
        defaultIndirectTaxMode = "EXCLUSIVE",
        indirectTaxName = "Sales Tax",
        defaultWithholdingRate = 0.0,
        withholdingTaxName = "Backup Withholding"
    )

    private val ukHmrcProfile = TaxProfileModel(
        id = "uk_hmrc_2024",
        displayName = "UK HMRC",
        countryCode = "GB",
        currencyCode = "GBP",
        isCustom = false,
        isDefault = true,
        fiscalYearStartMonth = 4,
        standardDeduction = 12570.0,
        brackets = listOf(
            TaxBracketModel(50270.0, 20.0),
            TaxBracketModel(125140.0, 40.0),
            TaxBracketModel(Double.MAX_VALUE, 45.0)
        ),
        zeroTaxRebateLimit = 0.0,
        cessOrSurtaxPct = 0.0,
        equityHoldingPeriodDays = 365,
        otherAssetHoldingPeriodDays = 365,
        stcgRate = 0.20,
        ltcgRate = 0.20,
        ltcgAnnualExemption = 3000.0,
        advanceTaxThreshold = 1000.0,
        advanceTaxSchedule = emptyList(),
        defaultIndirectTaxRate = 20.0,
        defaultIndirectTaxMode = "INCLUSIVE",
        indirectTaxName = "VAT",
        defaultWithholdingRate = 20.0,
        withholdingTaxName = "PAYE"
    )

    @Test
    fun testUniversalTaxEngine_IndiaNewRegimeRebateParity() {
        val result = UniversalTaxEngine.calculateTax(
            grossIncome = 775000.0,
            profile = indiaNewProfile
        )

        assertEquals(775000.0, result.grossIncome, 0.01)
        assertEquals(75000.0, result.standardDeduction, 0.01)
        assertEquals(700000.0, result.taxableIncome, 0.01)
        assertEquals(20000.0, result.baseSlabTax, 0.01)
        assertEquals(20000.0, result.rebateAmount, 0.01)
        assertEquals(0.0, result.taxAfterRebate, 0.01)
        assertEquals(0.0, result.totalTaxLiability, 0.01)
    }

    @Test
    fun testUniversalTaxEngine_USFederalSingleFiler() {
        // Gross income $60,000 -> Standard deduction $14,600 -> Taxable $45,400
        val result = UniversalTaxEngine.calculateTax(
            grossIncome = 60000.0,
            profile = usFederalProfile
        )

        assertEquals(60000.0, result.grossIncome, 0.01)
        assertEquals(14600.0, result.standardDeduction, 0.01)
        assertEquals(45400.0, result.taxableIncome, 0.01)
        // 10% on 11,600 = $1,160. 12% on (45,400 - 11,600 = 33,800) = $4,056. Total = $5,216
        assertEquals(5216.0, result.baseSlabTax, 0.01)
        assertEquals(0.0, result.rebateAmount, 0.01)
        assertEquals(5216.0, result.totalTaxLiability, 0.01)
        assertEquals(12.0, result.marginalRatePct, 0.01)
    }

    @Test
    fun testUniversalTaxEngine_UKHmrcPersonalAllowance() {
        // Gross £35,000 -> Personal allowance £12,570 -> Taxable £22,430 at 20% = £4,486
        val result = UniversalTaxEngine.calculateTax(
            grossIncome = 35000.0,
            profile = ukHmrcProfile
        )

        assertEquals(35000.0, result.grossIncome, 0.01)
        assertEquals(12570.0, result.standardDeduction, 0.01)
        assertEquals(22430.0, result.taxableIncome, 0.01)
        assertEquals(4486.0, result.totalTaxLiability, 0.01)
        assertEquals(20.0, result.marginalRatePct, 0.01)
    }

    @Test
    fun testUniversalCapitalGainsEngine_exemptionAndHoldingThreshold() {
        val now = System.currentTimeMillis()
        val oneYearAgo = now - (400L * 24 * 60 * 60 * 1000)
        val sixMonthsAgo = now - (180L * 24 * 60 * 60 * 1000)

        val trades = listOf(
            InvestmentTradeEntity(
                id = 1,
                accountId = 101L,
                symbol = "INFY",
                companyName = "Infosys Ltd",
                tradeType = TradeType.SELL,
                quantity = 10.0,
                entryPrice = 100.0,
                exitPrice = 200.0,
                netPnl = 200000.0,
                tradeTimestamp = oneYearAgo,
                exitTimestamp = now,
                tradeStatus = TradeStatus.CLOSED,
                intentTag = IntentTag.LONG_TERM,
                assetType = "EQUITY"
            ),
            InvestmentTradeEntity(
                id = 2,
                accountId = 101L,
                symbol = "TCS",
                companyName = "Tata Consultancy Services",
                tradeType = TradeType.SELL,
                quantity = 5.0,
                entryPrice = 100.0,
                exitPrice = 150.0,
                netPnl = 50000.0,
                tradeTimestamp = sixMonthsAgo,
                exitTimestamp = now,
                tradeStatus = TradeStatus.CLOSED,
                intentTag = IntentTag.LONG_TERM,
                assetType = "EQUITY"
            )
        )

        val summary = UniversalCapitalGainsEngine.computeCapitalGains(trades, indiaNewProfile)

        assertEquals(200000.0, summary.equityLtcg, 0.01)
        assertEquals(125000.0, summary.exemptLtcg, 0.01)
        assertEquals(75000.0, summary.taxableLtcg, 0.01)
        assertEquals(50000.0, summary.equityStcg, 0.01)
        // LTCG tax = 12.5% of 75,000 = 9,375. STCG tax = 20% of 50,000 = 10,000. Total = 19,375
        assertEquals(9375.0, summary.ltcgTax, 0.01)
        assertEquals(10000.0, summary.stcgTax, 0.01)
        assertEquals(19375.0, summary.totalCapitalGainsTax, 0.01)
    }

    @Test
    fun testUniversalAdvanceTaxEngine_milestonesGenerated() {
        val cal = Calendar.getInstance()
        cal.set(2026, Calendar.JANUARY, 1)
        val fyStart = cal.timeInMillis

        val milestones = UniversalAdvanceTaxEngine.computeMilestones(
            netEstimatedTaxLiability = 10000.0,
            cumulativeAdvanceTaxPaidSoFar = 4000.0,
            fiscalYearStartMillis = fyStart,
            profile = usFederalProfile
        )

        assertEquals(4, milestones.size)
        assertEquals("Q1", milestones[0].quarterName)
        assertEquals(2500.0, milestones[0].cumulativeTargetAmount, 0.01)
        assertTrue(milestones[0].isFulfilled)

        assertEquals("Q2", milestones[1].quarterName)
        assertEquals(5000.0, milestones[1].cumulativeTargetAmount, 0.01)
        assertEquals(1000.0, milestones[1].shortfallAmount, 0.01)
        assertFalse(milestones[1].isFulfilled)
    }

    @Test
    fun testTaxProfileParser_bracketsSerialization() {
        val brackets = listOf(
            TaxBracketModel(10000.0, 5.0),
            TaxBracketModel(50000.0, 15.0),
            TaxBracketModel(Double.MAX_VALUE, 25.0)
        )

        val json = TaxProfileParser.serializeBrackets(brackets)
        val parsed = TaxProfileParser.parseBrackets(json)

        assertEquals(3, parsed.size)
        assertEquals(10000.0, parsed[0].upTo, 0.01)
        assertEquals(5.0, parsed[0].rate, 0.01)
        assertEquals(50000.0, parsed[1].upTo, 0.01)
        assertEquals(15.0, parsed[1].rate, 0.01)
    }

    @Test
    fun testUniversalAdvanceTaxEngine_whenZeroLiabilityOrBelowThreshold_isFulfilledAndNotPastDue() {
        val cal = Calendar.getInstance()
        cal.set(2026, Calendar.JANUARY, 1)
        val fyStart = cal.timeInMillis

        // Net liability is 500, which is below US federal threshold of 1000
        val milestones = UniversalAdvanceTaxEngine.computeMilestones(
            netEstimatedTaxLiability = 500.0,
            cumulativeAdvanceTaxPaidSoFar = 0.0,
            fiscalYearStartMillis = fyStart,
            profile = usFederalProfile
        )

        assertEquals(4, milestones.size)
        // All milestones should be fulfilled with 0 target and not past due
        assertTrue(milestones.all { it.isFulfilled })
        assertFalse(milestones.any { it.isPastDue })
        assertEquals(0.0, milestones[0].cumulativeTargetAmount, 0.01)
    }

    @Test
    fun testUniversalCapitalGainsEngine_nonEquityAssetsTaxedProperly() {
        val now = System.currentTimeMillis()
        val twoYearsAgo = now - (750L * 24 * 60 * 60 * 1000)

        val nonEquityTrades = listOf(
            InvestmentTradeEntity(
                id = 10,
                accountId = 101L,
                symbol = "GOLD",
                companyName = "Sovereign Gold Bond",
                tradeType = TradeType.SELL,
                quantity = 1.0,
                entryPrice = 50000.0,
                exitPrice = 70000.0,
                netPnl = 20000.0,
                tradeTimestamp = twoYearsAgo,
                exitTimestamp = now,
                tradeStatus = TradeStatus.CLOSED,
                intentTag = IntentTag.LONG_TERM,
                assetType = "GOLD"
            )
        )

        val summary =
            UniversalCapitalGainsEngine.computeCapitalGains(nonEquityTrades, usFederalProfile)

        assertEquals(20000.0, summary.otherLtcg, 0.01)
        assertEquals(20000.0, summary.taxableLtcg, 0.01)
        // US LTCG rate is 15% -> 15% of 20,000 = 3,000
        assertEquals(3000.0, summary.ltcgTax, 0.01)
        assertEquals(3000.0, summary.totalCapitalGainsTax, 0.01)
    }

    @Test
    fun testUniversalCapitalGainsEngine_capitalLossSetOffAndCarryForward() {
        val now = System.currentTimeMillis()
        val twoYearsAgo = now - (750L * 24 * 60 * 60 * 1000)
        val thirtyDaysAgo = now - (30L * 24 * 60 * 60 * 1000)

        val trades = listOf(
            // LTCG +10,000
            InvestmentTradeEntity(
                id = 20,
                accountId = 101L,
                symbol = "AAPL",
                companyName = "Apple",
                tradeType = TradeType.SELL,
                quantity = 10.0,
                entryPrice = 100.0,
                exitPrice = 1100.0,
                netPnl = 10_000.0,
                tradeTimestamp = twoYearsAgo,
                exitTimestamp = now,
                tradeStatus = TradeStatus.CLOSED,
                intentTag = IntentTag.LONG_TERM,
                assetType = "EQUITY"
            ),
            // STCL -15,000 (10,000 offsets LTCG, 5,000 carried forward)
            InvestmentTradeEntity(
                id = 21,
                accountId = 101L,
                symbol = "TSLA",
                companyName = "Tesla",
                tradeType = TradeType.SELL,
                quantity = 10.0,
                entryPrice = 2000.0,
                exitPrice = 500.0,
                netPnl = -15_000.0,
                tradeTimestamp = thirtyDaysAgo,
                exitTimestamp = now,
                tradeStatus = TradeStatus.CLOSED,
                intentTag = IntentTag.LONG_TERM,
                assetType = "EQUITY"
            )
        )

        val summary = UniversalCapitalGainsEngine.computeCapitalGains(
            trades = trades,
            profile = usFederalProfile,
            priorYearStcl = 2_000.0,
            priorYearLtcl = 3_000.0
        )

        assertEquals(10_000.0, summary.stclSetOffAgainstLtcg, 0.01)
        assertEquals(0.0, summary.totalCapitalGainsTax, 0.01)
        assertEquals(7_000.0, summary.carryForwardStcl, 0.01)
        assertEquals(3_000.0, summary.carryForwardLtcgLoss, 0.01)
    }

    @Test
    fun testUniversalTaxEngine_finiteBrackets_excessTaxedAtTopMarginalRate() {
        val customProfile = TaxProfileModel(
            id = "custom_test",
            displayName = "Custom Finite Brackets",
            countryCode = "XX",
            currencyCode = "USD",
            isCustom = true,
            isDefault = false,
            fiscalYearStartMonth = 1,
            standardDeduction = 0.0,
            brackets = listOf(
                TaxBracketModel(10000.0, 10.0),
                TaxBracketModel(20000.0, 20.0) // Top bracket ends at 20,000 at 20%
            ),
            zeroTaxRebateLimit = 0.0,
            cessOrSurtaxPct = 0.0,
            equityHoldingPeriodDays = 365,
            otherAssetHoldingPeriodDays = 365,
            stcgRate = 0.0,
            ltcgRate = 0.0,
            ltcgAnnualExemption = 0.0,
            advanceTaxThreshold = 0.0,
            advanceTaxSchedule = emptyList(),
            defaultIndirectTaxRate = 0.0,
            defaultIndirectTaxMode = "EXCLUSIVE",
            indirectTaxName = "Tax",
            defaultWithholdingRate = 0.0,
            withholdingTaxName = "TDS"
        )

        // Income = 30,000:
        // First 10,000 @ 10% = 1,000
        // Next 10,000 (10k to 20k) @ 20% = 2,000
        // Remaining 10,000 (above 20k) @ top marginal rate 20% = 2,000
        // Total = 5,000
        val result = UniversalTaxEngine.calculateTax(grossIncome = 30000.0, profile = customProfile)

        assertEquals(30000.0, result.taxableIncome, 0.01)
        assertEquals(5000.0, result.totalTaxLiability, 0.01)
        assertEquals(3, result.slabBreakdown.size)
        assertEquals("Above 20000 (20.0%)", result.slabBreakdown[2].first)
        assertEquals(2000.0, result.slabBreakdown[2].second, 0.01)
    }

    @Test
    fun testTaxProfileParser_fullEntityRoundtrip() {
        val bracketsJson =
            """[{"upTo":50000.0,"rate":10.0},{"upTo":1.7976931348623157E308,"rate":25.0}]"""
        val scheduleJson =
            """[{"quarter":"H1","month":6,"day":30,"pct":50.0},{"quarter":"H2","month":12,"day":31,"pct":100.0}]"""

        val entity = TaxTemplateEntity(
            id = "custom_nz_2025",
            displayName = "New Zealand Custom",
            countryCode = "NZ",
            currencyCode = "NZD",
            isCustom = true,
            isDefault = false,
            fiscalYearStartMonth = 4,
            standardDeduction = 0.0,
            incomeTaxBracketsJson = bracketsJson,
            zeroTaxRebateLimit = 0.0,
            cessOrSurtaxPct = 2.0,
            equityHoldingPeriodDays = 180,
            otherAssetHoldingPeriodDays = 180,
            stcgRate = 0.28,
            ltcgRate = 0.15,
            ltcgAnnualExemption = 5000.0,
            advanceTaxThreshold = 2500.0,
            advanceTaxScheduleJson = scheduleJson,
            defaultIndirectTaxRate = 15.0,
            defaultIndirectTaxMode = "INCLUSIVE",
            indirectTaxName = "GST",
            defaultWithholdingRate = 15.0,
            withholdingTaxName = "RWT"
        )

        val profile = TaxProfileParser.toDomain(entity)

        assertEquals("custom_nz_2025", profile.id)
        assertEquals("New Zealand Custom", profile.displayName)
        assertEquals("NZ", profile.countryCode)
        assertEquals("NZD", profile.currencyCode)
        assertTrue(profile.isCustom)
        assertFalse(profile.isDefault)
        assertEquals(4, profile.fiscalYearStartMonth)
        assertEquals(2, profile.brackets.size)
        assertEquals(50000.0, profile.brackets[0].upTo, 0.01)
        assertEquals(10.0, profile.brackets[0].rate, 0.01)
        assertEquals(2.0, profile.cessOrSurtaxPct, 0.01)
        assertEquals(180, profile.equityHoldingPeriodDays)
        assertEquals(0.28, profile.stcgRate, 0.001)
        assertEquals(0.15, profile.ltcgRate, 0.001)
        assertEquals(5000.0, profile.ltcgAnnualExemption, 0.01)
        assertEquals(2500.0, profile.advanceTaxThreshold, 0.01)
        assertEquals(2, profile.advanceTaxSchedule.size)
        assertEquals("H1", profile.advanceTaxSchedule[0].quarter)
        assertEquals(50.0, profile.advanceTaxSchedule[0].pct, 0.01)
        assertEquals("GST", profile.indirectTaxName)
        assertEquals("RWT", profile.withholdingTaxName)
    }

    @Test
    fun testUniversalTaxEngine_toTaxAssessmentResult_mapping() {
        val assessment = UniversalTaxEngine.calculateTax(
            grossIncome = 100000.0,
            allowableDeductions = 5000.0,
            capitalGainsTax = 1500.0,
            prepaidCredits = 2000.0,
            profile = usFederalProfile
        )

        val result = assessment.toTaxAssessmentResult(
            regime = TaxRegime.NEW,
            customProfileName = "US Federal Custom",
            customProfileId = "us_custom"
        )

        assertEquals("US Federal Custom", result.profileName)
        assertEquals("us_custom", result.profileId)
        assertEquals(assessment.grossIncome, result.grossIncome, 0.01)
        assertEquals(assessment.standardDeduction, result.standardDeduction, 0.01)
        assertEquals(assessment.taxableIncome, result.netTaxableNormalIncome, 0.01)
        assertEquals(assessment.totalTaxLiability, result.totalTaxLiability, 0.01)
        assertEquals(assessment.netPayableOrRefund, result.netTaxPayableOrRefund, 0.01)
        assertEquals(assessment.slabBreakdown.size, result.slabBreakdown.size)
    }

    @Test
    fun testUniversalTaxEngine_oldRegimeZeroTaxRebate_noMarginalRelief() {
        val oldProfile = TaxProfileModel(
            id = "in_old_2024",
            displayName = "India - Old Regime",
            countryCode = "IN",
            currencyCode = "INR",
            isCustom = false,
            isDefault = true,
            fiscalYearStartMonth = 4,
            standardDeduction = 50000.0,
            rebateMode = TaxRebateMode.FULL_REBATE,
            maxRebateAmount = 12500.0,
            brackets = listOf(
                TaxBracketModel(250000.0, 0.0),
                TaxBracketModel(500000.0, 5.0),
                TaxBracketModel(1000000.0, 20.0),
                TaxBracketModel(Double.MAX_VALUE, 30.0)
            ),
            zeroTaxRebateLimit = 500000.0,
            cessOrSurtaxPct = 4.0,
            equityHoldingPeriodDays = 365,
            otherAssetHoldingPeriodDays = 730,
            stcgRate = 0.20,
            ltcgRate = 0.125,
            ltcgAnnualExemption = 125000.0,
            advanceTaxThreshold = 10000.0,
            advanceTaxSchedule = emptyList(),
            defaultIndirectTaxRate = 18.0,
            defaultIndirectTaxMode = "EXCLUSIVE",
            indirectTaxName = "GST",
            defaultWithholdingRate = 10.0,
            withholdingTaxName = "TDS"
        )

        // Taxable income = 500,000 -> Full rebate of 12,500 -> 0 tax
        val atLimit = UniversalTaxEngine.calculateTax(
            grossIncome = 550000.0, // after 50k std ded = 500k taxable
            profile = oldProfile
        )
        assertEquals(0.0, atLimit.totalTaxLiability, 0.01)

        // Taxable income = 510,000 -> No marginal relief under Old Regime -> Full tax of 14,500 + 4% cess = 15,080
        val aboveLimit = UniversalTaxEngine.calculateTax(
            grossIncome = 560000.0, // after 50k std ded = 510k taxable
            profile = oldProfile
        )
        // 250k @ 0% = 0. 250k @ 5% = 12,500. 10k @ 20% = 2,000. Base = 14,500. Cess 4% = 580. Total = 15,080
        assertEquals(14500.0, aboveLimit.baseSlabTax, 0.01)
        assertEquals(0.0, aboveLimit.rebateAmount, 0.01)
        assertEquals(15080.0, aboveLimit.totalTaxLiability, 0.01)
    }

    @Test
    fun testTaxProfileParser_fullProfileJsonRoundTripAndValidation() {
        val sgEntity = TaxTemplateEntity(
            id = "sg_custom_test",
            displayName = "Singapore Custom",
            countryCode = "SG",
            currencyCode = "SGD",
            isCustom = true,
            isDefault = false,
            fiscalYearStartMonth = 1,
            standardDeduction = 0.0,
            incomeTaxBracketsJson = """[{"upTo":20000.0,"rate":0.0},{"upTo":40000.0,"rate":3.5}]""",
            zeroTaxRebateLimit = 0.0,
            cessOrSurtaxPct = 0.0,
            equityHoldingPeriodDays = 365,
            otherAssetHoldingPeriodDays = 365,
            stcgRate = 0.0,
            ltcgRate = 0.0,
            ltcgAnnualExemption = 0.0,
            advanceTaxThreshold = 0.0,
            advanceTaxScheduleJson = "[]",
            defaultIndirectTaxRate = 9.0,
            defaultIndirectTaxMode = "INCLUSIVE",
            indirectTaxName = "GST",
            defaultWithholdingRate = 0.0,
            withholdingTaxName = "Withholding",
            rebateMode = TaxRebateMode.NONE.name,
            maxRebateAmount = 0.0,
            allowItemizedDeductions = true,
            allowStclAgainstLtcg = false,
            otherLtcgRate = 0.0,
            applyCessToCapitalGains = false
        )

        val json = TaxProfileParser.serializeFullProfileJson(sgEntity)
        val parsed = TaxProfileParser.parseFullProfileJson(json).getOrThrow()
        val domain = TaxProfileParser.toDomain(parsed)

        assertEquals("sg_custom_test", domain.id)
        assertEquals("SG", domain.countryCode)
        assertEquals("SGD", domain.currencyCode)
        assertEquals(false, domain.allowStclAgainstLtcg)
        assertEquals(false, domain.applyCessToCapitalGains)
        assertEquals(0.0, domain.otherLtcgRate, 0.001)
        assertEquals(9.0, domain.defaultIndirectTaxRate, 0.001)

        val invalid = json.replace("\"stcgRate\":0.0", "\"stcgRate\":-0.5")
        assertTrue(TaxProfileParser.parseFullProfileJson(invalid).isFailure)
    }

    @Test
    fun testUniversalTaxEngine_applyCessToCapitalGainsFlag() {
        val profileNoCgCess = indiaNewProfile.copy(
            id = "au_like_test",
            zeroTaxRebateLimit = 0.0,
            rebateMode = TaxRebateMode.NONE,
            standardDeduction = 0.0,
            cessOrSurtaxPct = 10.0,
            applyCessToCapitalGains = false,
            brackets = listOf(TaxBracketModel(Double.MAX_VALUE, 10.0))
        )

        val result = UniversalTaxEngine.calculateTax(
            grossIncome = 1000.0,
            capitalGainsTax = 500.0,
            profile = profileNoCgCess
        )

        // Normal tax = 100. Cess applies only to normal tax (10), NOT capital gains (500).
        assertEquals(100.0, result.taxAfterRebate, 0.01)
        assertEquals(10.0, result.surtaxOrCess, 0.01)
        assertEquals(610.0, result.totalTaxLiability, 0.01)
    }
}

