package com.fidluc.moneymanager.domain.tax

import com.fidluc.moneymanager.core.utils.FinancialMathUtils
import com.fidluc.moneymanager.data.database.model.CategorySpendingTuple
import com.fidluc.moneymanager.data.database.model.PrepaidTaxTotalsTuple
import com.fidluc.moneymanager.domain.investment.SystemTradingAccounts
import com.fidluc.moneymanager.feature.tax.TaxpayerType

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

    /**
     * Excludes separately taxed realized capital gains from normal slab income categories.
     */
    fun excludeCapitalGainIncome(
        incomeCats: List<CategorySpendingTuple>
    ): List<CategorySpendingTuple> = incomeCats.filterNot {
        it.categoryName.equals(SystemTradingAccounts.REALIZED_CAPITAL_GAIN, ignoreCase = true)
    }

    fun run(
        profile: TaxProfileModel,
        policyConfig: TaxPolicyConfig,
        incomeCats: List<CategorySpendingTuple>,
        spendingCats: List<CategorySpendingTuple>,
        prepaid: PrepaidTaxTotalsTuple,
        capitalGainsSummary: CapitalGainsSummary,
        userDeductions: TaxDeductions? = null,
        useItemizedDeductions: Boolean = false,
        taxpayerType: TaxpayerType = TaxpayerType.SALARIED
    ): FiscalYearTaxRunResult {
        val effectivePolicy = profile.toPolicyConfig(policyConfig)
        val normalIncomeCats = excludeCapitalGainIncome(incomeCats)
        val grossIncome = normalIncomeCats.sumOf { it.totalAmount }
        val isBusiness = taxpayerType == TaxpayerType.BUSINESS
        val businessExpenses = if (isBusiness) {
            spendingCats.sumOf { it.totalAmount }
        } else {
            0.0
        }
        val taxableBaseIncome = (grossIncome - businessExpenses).coerceAtLeast(0.0)
        // Avoid double-counting operating expenses as personal itemized deductions for business taxpayers.
        val personalDeductionSpendingCats = if (isBusiness) emptyList() else spendingCats
        val allowableDeductions = if (useItemizedDeductions) {
            val deductions = resolveItemizedDeductions(
                profile = profile,
                spendingCats = personalDeductionSpendingCats,
                incomeCats = normalIncomeCats,
                userDeductions = userDeductions
            )
            if (profile.allowItemizedDeductions) deductions.totalAllowable(effectivePolicy) else 0.0
        } else {
            resolveAllowableDeductions(
                profile = profile,
                policyConfig = effectivePolicy,
                spendingCats = personalDeductionSpendingCats,
                incomeCats = normalIncomeCats
            )
        }
        val assessmentProfile = if (isBusiness) profile.copy(standardDeduction = 0.0) else profile
        val assessment = UniversalTaxEngine.calculateTax(
            grossIncome = taxableBaseIncome,
            allowableDeductions = allowableDeductions,
            capitalGainsTax = capitalGainsSummary.totalCapitalGainsTax,
            prepaidCredits = prepaid.tdsWithheld + prepaid.advanceTaxPaid,
            profile = assessmentProfile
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
