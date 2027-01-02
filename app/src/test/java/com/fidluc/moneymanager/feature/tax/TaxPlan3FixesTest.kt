package com.fidluc.moneymanager.feature.tax

import com.fidluc.moneymanager.core.utils.FiscalYearContext
import com.fidluc.moneymanager.core.utils.FiscalYearStartMonth
import com.fidluc.moneymanager.data.database.entity.InvestmentPositionEntity
import com.fidluc.moneymanager.data.database.entity.InvestmentTradeEntity
import com.fidluc.moneymanager.data.database.model.CategorySpendingTuple
import com.fidluc.moneymanager.data.database.model.IntentTag
import com.fidluc.moneymanager.data.database.model.PrepaidTaxTotalsTuple
import com.fidluc.moneymanager.data.database.model.TradeStatus
import com.fidluc.moneymanager.data.database.model.TradeType
import com.fidluc.moneymanager.domain.tax.AdvanceTaxEngine
import com.fidluc.moneymanager.domain.tax.CapitalGainsSummary
import com.fidluc.moneymanager.domain.tax.FiscalYearTaxRunner
import com.fidluc.moneymanager.domain.tax.TaxBracketModel
import com.fidluc.moneymanager.domain.tax.TaxDeductions
import com.fidluc.moneymanager.domain.tax.TaxHarvestingEngine
import com.fidluc.moneymanager.domain.tax.TaxPolicyConfig
import com.fidluc.moneymanager.domain.tax.TaxProfileModel
import com.fidluc.moneymanager.domain.tax.TaxProfileParser
import com.fidluc.moneymanager.domain.tax.UniversalCapitalGainsEngine
import com.fidluc.moneymanager.domain.tax.resolveAllowableDeductions
import com.fidluc.moneymanager.domain.tax.resolveItemizedDeductions
import com.fidluc.moneymanager.domain.tax.toFallbackProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.concurrent.TimeUnit

class TaxPlan3FixesTest {

    private fun usProfile() = TaxProfileModel(
        id = "us_fed_2025",
        displayName = "US Federal 2025",
        countryCode = "US",
        currencyCode = "USD",
        isCustom = false,
        isDefault = false,
        fiscalYearStartMonth = 1,
        standardDeduction = 15_000.0,
        brackets = emptyList(),
        zeroTaxRebateLimit = 0.0,
        cessOrSurtaxPct = 0.0,
        equityHoldingPeriodDays = 365,
        otherAssetHoldingPeriodDays = 365,
        stcgRate = 0.22,
        ltcgRate = 0.15,
        otherLtcgRate = 0.15,
        ltcgAnnualExemption = 50_000.0,
        advanceTaxThreshold = 1_000.0,
        advanceTaxSchedule = emptyList(),
        defaultIndirectTaxRate = 0.0,
        defaultIndirectTaxMode = "EXCLUSIVE",
        indirectTaxName = "Sales Tax",
        defaultWithholdingRate = 0.0,
        withholdingTaxName = "Withholding"
    )

    @Test
    fun advanceTaxEngine_fulfilledMilestoneIsNotPastDue() {
        val dec20 = Calendar.getInstance().apply {
            set(2025, Calendar.DECEMBER, 20, 12, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val milestones = AdvanceTaxEngine.evaluateMilestones(
            totalTaxLiability = 100_000.0,
            tdsWithheld = 0.0,
            advanceTaxPaid = 100_000.0,
            currentTimestamp = dec20,
            fyContext = FiscalYearContext(FiscalYearStartMonth.APRIL),
            config = TaxPolicyConfig(advanceTaxThreshold = 10_000.0)
        )

        assertTrue(milestones.all { it.isFulfilled })
        assertFalse(milestones.any { it.isPastDue })
    }

    @Test
    fun advanceTaxEngine_usesMidMonthDatesAcrossAprilFy() {
        val jan31 = Calendar.getInstance().apply {
            set(2026, Calendar.JANUARY, 31, 12, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val milestones = AdvanceTaxEngine.evaluateMilestones(
            totalTaxLiability = 100_000.0,
            tdsWithheld = 0.0,
            advanceTaxPaid = 0.0,
            currentTimestamp = jan31,
            fyContext = FiscalYearContext(FiscalYearStartMonth.APRIL),
            config = TaxPolicyConfig(advanceTaxThreshold = 10_000.0)
        )

        val q1Cal = Calendar.getInstance().apply { timeInMillis = milestones[0].dueDateTimestamp }
        assertEquals(Calendar.JUNE, q1Cal.get(Calendar.MONTH))
        assertEquals(15, q1Cal.get(Calendar.DAY_OF_MONTH))
        val q4Cal = Calendar.getInstance().apply { timeInMillis = milestones[3].dueDateTimestamp }
        assertEquals(Calendar.MARCH, q4Cal.get(Calendar.MONTH))
        assertEquals(15, q4Cal.get(Calendar.DAY_OF_MONTH))
    }

    @Test
    fun universalCapitalGains_ignoresNonFiniteAndClampsNegativeHoldingDays() {
        val now = 1_760_000_000_000L
        val trades = listOf(
            InvestmentTradeEntity(
                id = 1,
                accountId = 1,
                symbol = "BAD",
                companyName = "NaN Trade",
                assetType = "EQUITY",
                intentTag = IntentTag.LONG_TERM,
                tradeType = TradeType.SELL,
                tradeTimestamp = now,
                exitTimestamp = now,
                quantity = 10.0,
                entryPrice = 100.0,
                exitPrice = 120.0,
                netPnl = Double.NaN,
                tradeStatus = TradeStatus.CLOSED
            ),
            InvestmentTradeEntity(
                id = 2,
                accountId = 1,
                symbol = "GOLD",
                companyName = "Gold ETF",
                assetType = "COMMODITY",
                intentTag = IntentTag.LONG_TERM,
                tradeType = TradeType.SELL,
                tradeTimestamp = now + TimeUnit.DAYS.toMillis(10),
                exitTimestamp = now,
                quantity = 1.0,
                entryPrice = 100.0,
                exitPrice = 200.0,
                netPnl = 100.0,
                tradeStatus = TradeStatus.CLOSED
            )
        )

        val summary = UniversalCapitalGainsEngine.computeCapitalGains(
            trades = trades,
            profile = usProfile(),
            priorYearStcl = Double.POSITIVE_INFINITY,
            priorYearLtcl = Double.NaN
        )

        assertEquals(100.0, summary.otherStcg, 0.01)
        assertEquals(22.0, summary.stcgTax, 0.01)
        assertTrue(summary.totalCapitalGainsTax.isFinite())
        assertEquals(0.0, summary.carryForwardStcl, 0.01)
        assertEquals(0.0, summary.carryForwardLtcgLoss, 0.01)
    }

    @Test
    fun taxProfileParser_rejectsInvalidScheduleMonthDayAndRates() {
        val badMonthJson = """
            {"id":"t1","displayName":"Bad","countryCode":"US","currencyCode":"USD",
             "fiscalYearStartMonth":1,"standardDeduction":0,"brackets":[],
             "advanceTaxSchedule":[{"quarter":"Q1","month":13,"day":15,"pct":25}]}
        """.trimIndent()
        assertTrue(TaxProfileParser.parseFullProfileJson(badMonthJson).isFailure)

        val badDayJson = """
            {"id":"t2","displayName":"Bad","countryCode":"US","currencyCode":"USD",
             "fiscalYearStartMonth":1,"standardDeduction":0,"brackets":[],
             "advanceTaxSchedule":[{"quarter":"Q1","month":4,"day":32,"pct":25}]}
        """.trimIndent()
        assertTrue(TaxProfileParser.parseFullProfileJson(badDayJson).isFailure)

        val badRateJson = """
            {"id":"t3","displayName":"Bad","countryCode":"US","currencyCode":"USD",
             "fiscalYearStartMonth":1,"standardDeduction":0,"brackets":[],
             "stcgRate":20.0}
        """.trimIndent()
        assertTrue(TaxProfileParser.parseFullProfileJson(badRateJson).isFailure)
    }

    @Test
    fun taxHarvesting_allowsNonEquityLtcgForNonIndiaProfile() {
        val now = 1_760_000_000_000L
        val goldPosition = InvestmentPositionEntity(
            id = 1,
            accountId = 1,
            symbol = "GLD",
            name = "Physical Gold",
            assetType = "GOLD",
            intentTag = IntentTag.LONG_TERM,
            quantity = 10.0,
            averageBuyPrice = 100.0,
            currentPrice = 200.0,
            unrealizedPnl = 1_000.0,
            startDate = now - TimeUnit.DAYS.toMillis(400)
        )

        val summary = TaxHarvestingEngine.computeHarvestingOpportunities(
            positions = listOf(goldPosition),
            realizedCgSummary = CapitalGainsSummary(),
            profile = usProfile(),
            currentTimestamp = now
        )

        assertEquals(1, summary.harvestableOpportunities.size)
        assertEquals(1_000.0, summary.totalHarvestableGains, 0.01)
    }

    @Test
    fun toFallbackProfile_preservesPolicyConfigFieldsAndOverrides() {
        val config = TaxPolicyConfig(
            ltcgExemptionLimit = 200_000.0,
            stcgRate = 0.25,
            ltcgRate = 0.15,
            newRegimeStandardDeduction = 75_000.0,
            cessOrSurtaxPct = 4.0,
            equityHoldingPeriodDays = 365,
            otherAssetHoldingPeriodDays = 730,
            otherLtcgRate = 0.125,
            allowStclAgainstLtcg = false,
            applyCessToCapitalGains = false
        )
        val fallback = config.toFallbackProfile()
        assertEquals(75_000.0, fallback.standardDeduction, 0.01)
        assertEquals(4.0, fallback.cessOrSurtaxPct, 0.01)
        assertEquals(0.25, fallback.stcgRate, 0.0001)
        assertEquals(0.15, fallback.ltcgRate, 0.0001)
        assertEquals(200_000.0, fallback.ltcgAnnualExemption, 0.01)
        assertFalse(fallback.allowStclAgainstLtcg)
        assertFalse(fallback.applyCessToCapitalGains)

        val overridden =
            config.toFallbackProfile(standardDeduction = 50_000.0, cessOrSurtaxPct = 0.0)
        assertEquals(50_000.0, overridden.standardDeduction, 0.01)
        assertEquals(0.0, overridden.cessOrSurtaxPct, 0.01)
    }

    @Test
    fun resolveItemizedDeductions_respectsCountryFlagAndOverride() {
        val policy = TaxPolicyConfig()
        val spending = listOf(
            CategorySpendingTuple(
                categoryId = 1L,
                categoryName = "PPF 80C",
                totalAmount = 200_000.0,
                transactionCount = 1
            )
        )
        val income = listOf(
            CategorySpendingTuple(
                categoryId = 2L,
                categoryName = "Savings Interest",
                totalAmount = 12_000.0,
                transactionCount = 1
            )
        )

        val inProfile =
            policy.toFallbackProfile(countryCode = "IN").copy(allowItemizedDeductions = true)
        val inResolved = resolveItemizedDeductions(inProfile, spending, income)
        assertEquals(200_000.0, inResolved.section80C, 0.01)
        assertEquals(12_000.0, inResolved.section80TTA, 0.01)
        assertEquals(
            160_000.0,
            resolveAllowableDeductions(inProfile, policy, spending, income),
            0.01
        )

        val usResolved = resolveItemizedDeductions(usProfile(), spending, income)
        assertEquals(0.0, usResolved.section80C, 0.01)
        assertEquals(0.0, resolveAllowableDeductions(usProfile(), policy, spending, income), 0.01)

        val disabledIn = inProfile.copy(allowItemizedDeductions = false)
        assertEquals(0.0, resolveAllowableDeductions(disabledIn, policy, spending, income), 0.01)

        val override = TaxDeductions(section80D = 25_000.0)
        assertEquals(
            25_000.0,
            resolveAllowableDeductions(inProfile, policy, spending, income, override),
            0.01
        )
    }

    @Test
    fun fiscalYearTaxRunner_reincludesTradingBusinessGains_andHandlesBusinessTaxpayer() {
        val flatProfile = usProfile().copy(
            standardDeduction = 50_000.0,
            allowItemizedDeductions = true,
            brackets = listOf(TaxBracketModel(upTo = 1.0E12, rate = 10.0))
        )
        val income = listOf(
            CategorySpendingTuple(1L, "Salary", 100_000.0, 1)
        )
        val expenses = listOf(
            CategorySpendingTuple(2L, "Operating Expense", 40_000.0, 1)
        )
        val cgSummary = CapitalGainsSummary(
            tradingBusinessGains = 25_000.0,
            totalCapitalGainsTax = 0.0
        )

        val salaried = FiscalYearTaxRunner.run(
            profile = flatProfile,
            policyConfig = TaxPolicyConfig(),
            incomeCats = income,
            spendingCats = expenses,
            prepaid = PrepaidTaxTotalsTuple(0.0, 0.0),
            capitalGainsSummary = cgSummary,
            taxpayerType = TaxpayerType.SALARIED
        )
        // Gross = 100,000 + 25,000 tradingBusinessGains = 125,000; std ded = 50,000 -> taxable = 75,000 -> tax = 7,500
        assertEquals(125_000.0, salaried.grossIncome, 0.01)
        assertEquals(75_000.0, salaried.assessment.taxableIncome, 0.01)
        assertEquals(7_500.0, salaried.assessment.totalTaxLiability, 0.01)

        val business = FiscalYearTaxRunner.run(
            profile = flatProfile,
            policyConfig = TaxPolicyConfig(),
            incomeCats = income,
            spendingCats = expenses,
            prepaid = PrepaidTaxTotalsTuple(0.0, 0.0),
            capitalGainsSummary = cgSummary,
            taxpayerType = TaxpayerType.BUSINESS
        )
        // Business base = 125,000 - 40,000 = 85,000; standard deduction forced to 0 -> tax = 8,500
        assertEquals(125_000.0, business.grossIncome, 0.01)
        assertEquals(85_000.0, business.assessment.taxableIncome, 0.01)
        assertEquals(8_500.0, business.assessment.totalTaxLiability, 0.01)
    }

    @Test
    fun fiscalYearTaxRunner_signedNetting_handlesNegativeGrossIncomeWithRefunds() {
        val flatProfile = usProfile().copy(
            standardDeduction = 0.0,
            allowItemizedDeductions = false,
            brackets = listOf(TaxBracketModel(upTo = 1.0E12, rate = 10.0))
        )
        val result = FiscalYearTaxRunner.run(
            profile = flatProfile,
            policyConfig = TaxPolicyConfig(),
            incomeCats = listOf(CategorySpendingTuple(1L, "Business", -100.0, 1)),
            spendingCats = listOf(CategorySpendingTuple(2L, "Vendor Refund", -200.0, 1)),
            prepaid = PrepaidTaxTotalsTuple(0.0, 0.0),
            capitalGainsSummary = CapitalGainsSummary(),
            taxpayerType = TaxpayerType.BUSINESS
        )
        assertEquals(-100.0, result.grossIncome, 0.01)
        assertEquals(100.0, result.assessment.taxableIncome, 0.01)
        assertEquals(10.0, result.assessment.totalTaxLiability, 0.01)
    }
}
