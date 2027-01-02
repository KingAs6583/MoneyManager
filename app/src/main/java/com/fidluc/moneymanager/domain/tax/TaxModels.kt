package com.fidluc.moneymanager.domain.tax

import androidx.compose.runtime.Immutable

/**
 * Standard Indian and International Tax Regimes.
 */
enum class TaxRegime(val displayName: String, val description: String) {
    NEW(
        "New Regime (Sec 115BAC)",
        "Lower slab rates, ₹75,000 standard deduction, no Chapter VI-A deductions"
    ),
    OLD("Old Regime", "Classic slabs, ₹50,000 standard deduction, Section 80C/80D/24b deductions")
}

/**
 * Capital Gains classification and tax breakdown.
 */
@Immutable
data class CapitalGainsSummary(
    val equityStcg: Double = 0.0,
    val equityLtcg: Double = 0.0,
    val exemptLtcg: Double = 0.0,
    val taxableLtcg: Double = 0.0,
    val tradingBusinessGains: Double = 0.0,
    val otherStcg: Double = 0.0,
    val otherLtcg: Double = 0.0,
    val totalRealizedGains: Double = 0.0,
    val stcgTax: Double = 0.0,
    val ltcgTax: Double = 0.0,
    val totalCapitalGainsTax: Double = 0.0,
    val stclSetOffAgainstLtcg: Double = 0.0,
    val priorYearStclUsed: Double = 0.0,
    val priorYearLtclUsed: Double = 0.0,
    val carryForwardStcl: Double = 0.0,
    val carryForwardLtcgLoss: Double = 0.0
)

/**
 * Itemized Chapter VI-A allowable deductions.
 */
@Immutable
data class TaxDeductions(
    val section80C: Double = 0.0,      // Max ₹1,50,000 (EPF, PPF, ELSS, LIC, Home Loan Principal)
    val section80D: Double = 0.0,      // Health Insurance (Max ₹25,000 self/family + ₹50,000 senior parents)
    val section80CCD1B: Double = 0.0,  // Voluntary NPS (Max ₹50,000)
    val section24b: Double = 0.0,      // Home Loan Interest (Max ₹2,00,000)
    val section80TTA: Double = 0.0,    // Savings Bank Interest (Max ₹10,000 / ₹50,000 for seniors)
    val otherDeductions: Double = 0.0,
    val priorYearStcl: Double = 0.0,
    val priorYearLtcl: Double = 0.0
) {
    /**
     * Total eligible Chapter VI-A deductions under the Old Tax Regime.
     */
    fun totalAllowable(config: TaxPolicyConfig = TaxPolicyConfig()): Double {
        val capped80C = section80C.coerceIn(0.0, config.cap80C)
        val capped80D = section80D.coerceIn(0.0, config.cap80D)
        val capped80CCD = section80CCD1B.coerceIn(0.0, config.cap80CCD1B)
        val capped24b = section24b.coerceIn(0.0, config.cap24b)
        val capped80TTA = section80TTA.coerceIn(0.0, config.cap80TTA)
        return capped80C + capped80D + capped80CCD + capped24b + capped80TTA + otherDeductions.coerceAtLeast(
            0.0
        )
    }

    val totalAllowable: Double
        get() = totalAllowable(TaxPolicyConfig())
}

/**
 * Configurable statutory tax policy parameters.
 * Allows adjusting limits, exemptions, and tax rates when tax policies/budgets change.
 */
@Immutable
data class TaxPolicyConfig(
    val ltcgExemptionLimit: Double = 125_000.0,
    val stcgRate: Double = 0.20,
    val ltcgRate: Double = 0.125,
    val newRegimeStandardDeduction: Double = 75_000.0,
    val oldRegimeStandardDeduction: Double = 50_000.0,
    val newRegimeRebate87AIncomeLimit: Double = 700_000.0,
    val advanceTaxThreshold: Double = 10_000.0,
    val cap80C: Double = 150_000.0,
    val cap80D: Double = 75_000.0,
    val cap80CCD1B: Double = 50_000.0,
    val cap24b: Double = 200_000.0,
    val cap80TTA: Double = 10_000.0,
    val equityHoldingPeriodDays: Int = 365,
    val otherAssetHoldingPeriodDays: Int = 730,
    val otherLtcgRate: Double = 0.125,
    val allowStclAgainstLtcg: Boolean = true,
    val cessOrSurtaxPct: Double = 0.0,
    val applyCessToCapitalGains: Boolean = true
)

/**
 * Derives a country-adaptive [TaxPolicyConfig] from the active [TaxProfileModel],
 * preserving itemized deduction caps from [base].
 */
fun TaxProfileModel.toPolicyConfig(base: TaxPolicyConfig = TaxPolicyConfig()): TaxPolicyConfig =
    base.copy(
        ltcgExemptionLimit = ltcgAnnualExemption,
        stcgRate = stcgRate,
        ltcgRate = ltcgRate,
        advanceTaxThreshold = advanceTaxThreshold,
        equityHoldingPeriodDays = equityHoldingPeriodDays.coerceAtLeast(1),
        otherAssetHoldingPeriodDays = otherAssetHoldingPeriodDays.coerceAtLeast(1),
        otherLtcgRate = otherLtcgRate.coerceAtLeast(0.0),
        allowStclAgainstLtcg = allowStclAgainstLtcg,
        cessOrSurtaxPct = cessOrSurtaxPct.coerceAtLeast(0.0),
        applyCessToCapitalGains = applyCessToCapitalGains
    )

/**
 * Builds a consistent fallback [TaxProfileModel] from a [TaxPolicyConfig] for export/report/test
 * flows where no persisted user profile is available.
 */
fun TaxPolicyConfig.toFallbackProfile(
    id: String = "export_fallback",
    displayName: String = "Export Baseline",
    countryCode: String = "IN",
    currencyCode: String = "INR",
    fiscalYearStartMonth: Int = 4,
    standardDeduction: Double? = null,
    cessOrSurtaxPct: Double? = null,
    applyCessToCapitalGains: Boolean? = null
): TaxProfileModel = TaxProfileModel(
    id = id,
    displayName = displayName.ifBlank { "Export Baseline" },
    countryCode = countryCode,
    currencyCode = currencyCode,
    isCustom = false,
    isDefault = false,
    fiscalYearStartMonth = fiscalYearStartMonth,
    standardDeduction = standardDeduction ?: newRegimeStandardDeduction,
    brackets = emptyList(),
    zeroTaxRebateLimit = newRegimeRebate87AIncomeLimit,
    cessOrSurtaxPct = cessOrSurtaxPct ?: this.cessOrSurtaxPct,
    equityHoldingPeriodDays = equityHoldingPeriodDays,
    otherAssetHoldingPeriodDays = otherAssetHoldingPeriodDays,
    stcgRate = stcgRate,
    ltcgRate = ltcgRate,
    otherLtcgRate = otherLtcgRate,
    ltcgAnnualExemption = ltcgExemptionLimit,
    advanceTaxThreshold = advanceTaxThreshold,
    advanceTaxSchedule = emptyList(),
    defaultIndirectTaxRate = 0.0,
    defaultIndirectTaxMode = "EXCLUSIVE",
    indirectTaxName = "Tax",
    defaultWithholdingRate = 0.0,
    withholdingTaxName = "Tax Withholding",
    allowStclAgainstLtcg = allowStclAgainstLtcg,
    applyCessToCapitalGains = applyCessToCapitalGains ?: this.applyCessToCapitalGains
)

/**
 * Statutory Advance Tax installment milestone progress.
 */
@Immutable
data class AdvanceTaxMilestone(
    val quarterName: String,
    val dueDateLabel: String,
    val cumulativePercentage: Double, // 15%, 45%, 75%, 100%
    val cumulativeTargetAmount: Double,
    val cumulativePaidAmount: Double,
    val shortfallAmount: Double,
    val isFulfilled: Boolean,
    val isPastDue: Boolean,
    val dueDateTimestamp: Long = 0L
)

/**
 * Comprehensive assessment output for a single tax regime.
 */
@Immutable
data class TaxAssessmentResult(
    val regime: TaxRegime = TaxRegime.NEW,
    val grossIncome: Double,
    val standardDeduction: Double,
    val allowableDeductions: Double,
    val netTaxableNormalIncome: Double,
    val baseSlabTax: Double,
    val rebate87A: Double,
    val taxAfterRebate: Double,
    val capitalGainsTax: Double,
    val healthAndEducationCess: Double, // Surtax, cess, or local levy
    val totalTaxLiability: Double,
    val prepaidTaxCredits: Double,      // TDS / Withholding + Advance Tax paid
    val netTaxPayableOrRefund: Double,  // Positive = Payable, Negative = Refund Due
    val effectiveTaxRatePct: Double,
    val slabBreakdown: List<Pair<String, Double>> = emptyList(),
    val profileName: String = "",
    val profileId: String = ""
)

/**
 * Side-by-side Regime / Template Comparison Output.
 */
@Immutable
data class RegimeComparison(
    val newRegime: TaxAssessmentResult,
    val oldRegime: TaxAssessmentResult,
    val recommendedRegime: TaxRegime,
    val taxSavings: Double,
    val activeProfileName: String = "Active Profile",
    val comparisonProfileName: String = "Comparison Profile",
    val recommendedProfileName: String = ""
)

/**
 * Individual Tax Harvesting Opportunity (LTCG Exemption or Tax-Loss Offset).
 */
@Immutable
data class TaxHarvestingOpportunity(
    val symbol: String,
    val name: String,
    val assetType: String,
    val unrealizedPnl: Double,
    val eligibleExemptionAmount: Double = 0.0,
    val holdingPeriodDays: Long = 0L,
    val isLongTerm: Boolean = false,
    val isLossHarvest: Boolean = false,
    val recommendationText: String = ""
)

/**
 * Aggregated Tax Harvesting & Section 112A Exemption Intelligence Summary.
 */
@Immutable
data class TaxHarvestingSummary(
    val annualLtcgExemptionLimit: Double = 125_000.0,
    val realizedLtcgSoFar: Double = 0.0,
    val realizedEquityLtcg: Double = realizedLtcgSoFar,
    val remainingLtcgExemption: Double = 125_000.0,
    val harvestableOpportunities: List<TaxHarvestingOpportunity> = emptyList(),
    val totalHarvestableGains: Double = 0.0,
    val taxLossOffsetOpportunities: List<TaxHarvestingOpportunity> = emptyList(),
    val totalUnrealizedLosses: Double = 0.0
)
