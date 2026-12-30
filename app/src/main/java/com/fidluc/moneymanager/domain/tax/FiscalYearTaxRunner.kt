package com.fidluc.moneymanager.domain.tax

import com.fidluc.moneymanager.core.utils.FinancialMathUtils
import com.fidluc.moneymanager.data.database.model.CategorySpendingTuple
import com.fidluc.moneymanager.data.database.model.PrepaidTaxTotalsTuple

/**
 * Typed output of a single fiscal-year tax assessment run shared across ViewModels and repositories.
 */
data class FiscalYearTaxRunResult(
    val effectivePolicy: TaxPolicyConfig,
    val grossIncome: Double,
    val allowableDeductions: Double,
    val capitalGainsSummary: CapitalGainsSummary,
    val assessment: UniversalTaxAssessment,
    val ytdIncomeTaxOnly: Double
)

/**
 * Pure runner that centralizes FY deduction resolution, capital gains calculation,
 * universal tax assessment, and income-tax-with-cess rounding.
 */
object FiscalYearTaxRunner {

    fun run(
        profile: TaxProfileModel,
        policyConfig: TaxPolicyConfig,
        incomeCats: List<CategorySpendingTuple>,
        spendingCats: List<CategorySpendingTuple>,
        prepaid: PrepaidTaxTotalsTuple,
        capitalGainsSummary: CapitalGainsSummary,
        userDeductions: TaxDeductions? = null,
        useItemizedDeductions: Boolean = false
    ): FiscalYearTaxRunResult {
        val effectivePolicy = profile.toPolicyConfig(policyConfig)
        val grossIncome = incomeCats.sumOf { it.totalAmount }
        val allowableDeductions = if (useItemizedDeductions) {
            val deductions = resolveItemizedDeductions(
                profile = profile,
                spendingCats = spendingCats,
                incomeCats = incomeCats,
                userDeductions = userDeductions
            )
            if (profile.allowItemizedDeductions) deductions.totalAllowable(effectivePolicy) else 0.0
        } else {
            resolveAllowableDeductions(
                profile = profile,
                policyConfig = effectivePolicy,
                spendingCats = spendingCats,
                incomeCats = incomeCats
            )
        }
        val assessment = UniversalTaxEngine.calculateTax(
            grossIncome = grossIncome,
            allowableDeductions = allowableDeductions,
            capitalGainsTax = capitalGainsSummary.totalCapitalGainsTax,
            prepaidCredits = prepaid.tdsWithheld + prepaid.advanceTaxPaid,
            profile = profile
        )
        val ytdIncomeTaxOnly = if (profile.cessOrSurtaxPct > 0.0) {
            FinancialMathUtils.roundFiat(
                assessment.taxAfterRebate * (1.0 + profile.cessOrSurtaxPct / 100.0)
            )
        } else {
            FinancialMathUtils.roundFiat(assessment.taxAfterRebate)
        }
        return FiscalYearTaxRunResult(
            effectivePolicy = effectivePolicy,
            grossIncome = grossIncome,
            allowableDeductions = allowableDeductions,
            capitalGainsSummary = capitalGainsSummary,
            assessment = assessment,
            ytdIncomeTaxOnly = ytdIncomeTaxOnly
        )
    }
}
