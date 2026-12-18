package com.fidluc.moneymanager.feature.tax.engine

import androidx.compose.runtime.Immutable
import kotlinx.serialization.Serializable

/**
 * Standard bracket definition in an international progressive income tax system.
 */
@Immutable
@Serializable
data class TaxBracketModel(
    val upTo: Double,
    val rate: Double
)

/**
 * Statutory quarterly installment schedule for advance or estimated tax.
 */
@Immutable
@Serializable
data class AdvanceTaxMilestoneModel
    (
    val quarter: String,
    val month: Int,
    val day: Int,
    val pct: Double
)

/**
 * Mode for zero-tax rebate and marginal relief handling across regional tax systems.
 */
enum class TaxRebateMode {
    NONE,            // No zero-tax rebate
    FULL_REBATE,     // 100% tax waived up to maxRebateAmount if income <= zeroTaxRebateLimit
    MARGINAL_RELIEF  // Tax capped at (income - zeroTaxRebateLimit) if income > zeroTaxRebateLimit
}

/**
 * Full domain representation of an active regional or custom tax profile.
 */
@Immutable
data class TaxProfileModel(
    val id: String,
    val displayName: String,
    val countryCode: String,
    val currencyCode: String,
    val isCustom: Boolean,
    val isDefault: Boolean,
    val fiscalYearStartMonth: Int,
    val standardDeduction: Double,
    val allowItemizedDeductions: Boolean = true,
    val rebateMode: TaxRebateMode = TaxRebateMode.NONE,
    val maxRebateAmount: Double = 0.0,
    val allowStclAgainstLtcg: Boolean = true,
    val brackets: List<TaxBracketModel>,
    val zeroTaxRebateLimit: Double,
    val cessOrSurtaxPct: Double,
    val equityHoldingPeriodDays: Int,
    val otherAssetHoldingPeriodDays: Int,
    val stcgRate: Double,
    val ltcgRate: Double,
    val ltcgAnnualExemption: Double,
    val advanceTaxThreshold: Double,
    val advanceTaxSchedule: List<AdvanceTaxMilestoneModel>,
    val defaultIndirectTaxRate: Double,
    val defaultIndirectTaxMode: String,
    val indirectTaxName: String,
    val defaultWithholdingRate: Double,
    val withholdingTaxName: String
)

/**
 * Comprehensive assessment output for a universal multi-jurisdiction tax calculation.
 */
@Immutable
data class UniversalTaxAssessment(
    val profileName: String,
    val grossIncome: Double,
    val standardDeduction: Double,
    val allowableDeductions: Double,
    val taxableIncome: Double,
    val baseSlabTax: Double,
    val rebateAmount: Double,
    val taxAfterRebate: Double,
    val capitalGainsTax: Double,
    val surtaxOrCess: Double,
    val totalTaxLiability: Double,
    val prepaidCredits: Double,
    val netPayableOrRefund: Double,
    val effectiveRatePct: Double,
    val marginalRatePct: Double,
    val slabBreakdown: List<Pair<String, Double>> = emptyList()
)
