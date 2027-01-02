package com.fidluc.moneymanager.domain.tax

import com.fidluc.moneymanager.core.utils.FinancialMathUtils
import com.fidluc.moneymanager.data.database.model.CategorySpendingTuple

private val LIC_REGEX = Regex("\\blic\\b")

/**
 * Infers India Chapter VI-A itemized deductions from categorized spending and income tuples.
 */
fun extractAutoTaxDeductions(
    spendingCats: List<CategorySpendingTuple>,
    incomeCats: List<CategorySpendingTuple>
): TaxDeductions {
    var sec80C = 0.0
    var sec80D = 0.0
    var sec80CCD = 0.0
    var sec24b = 0.0
    var sec80TTA = 0.0
    for (cat in spendingCats) {
        val name = cat.categoryName.lowercase()
        when {
            name.contains("nps") || name.contains("national pension") || name.contains("80ccd") -> sec80CCD += cat.totalAmount
            name.contains("80c") || name.contains("ppf") || name.contains("epf") ||
                    name.contains("elss") || LIC_REGEX.containsMatchIn(name) || name.contains("life insurance") ||
                    name.contains("provident fund") -> sec80C += cat.totalAmount

            name.contains("80d") || name.contains("health insurance") ||
                    name.contains("medical insurance") || name.contains("mediclaim") -> sec80D += cat.totalAmount

            name.contains("home loan interest") || name.contains("housing loan interest") ||
                    name.contains("sec 24") || name.contains("section 24") -> sec24b += cat.totalAmount
        }
    }
    for (cat in incomeCats) {
        val name = cat.categoryName.lowercase()
        if (name.contains("savings interest") || name.contains("bank interest") || name.contains("80tta")) {
            sec80TTA += cat.totalAmount
        }
    }
    return TaxDeductions(
        section80C = FinancialMathUtils.roundTo(sec80C, 2),
        section80D = FinancialMathUtils.roundTo(sec80D, 2),
        section80CCD1B = FinancialMathUtils.roundTo(sec80CCD, 2),
        section24b = FinancialMathUtils.roundTo(sec24b, 2),
        section80TTA = FinancialMathUtils.roundTo(sec80TTA, 2)
    )
}

/**
 * Resolves itemized deductions for [profile]: prefers explicit [userDeductions],
 * otherwise auto-extracts India Chapter VI-A deductions only for `IN` profiles with
 * [TaxProfileModel.allowItemizedDeductions] enabled.
 */
fun resolveItemizedDeductions(
    profile: TaxProfileModel,
    spendingCats: List<CategorySpendingTuple>,
    incomeCats: List<CategorySpendingTuple>,
    userDeductions: TaxDeductions? = null
): TaxDeductions {
    if (userDeductions != null) return userDeductions
    if (profile.allowItemizedDeductions && profile.countryCode.equals("IN", ignoreCase = true)) {
        return extractAutoTaxDeductions(spendingCats, incomeCats)
    }
    return TaxDeductions()
}

/**
 * Resolves the capped allowable itemized deduction total for [profile] under [policyConfig].
 */
fun resolveAllowableDeductions(
    profile: TaxProfileModel,
    policyConfig: TaxPolicyConfig,
    spendingCats: List<CategorySpendingTuple>,
    incomeCats: List<CategorySpendingTuple>,
    userDeductions: TaxDeductions? = null
): Double = if (profile.allowItemizedDeductions) {
    resolveItemizedDeductions(profile, spendingCats, incomeCats, userDeductions)
        .totalAllowable(policyConfig)
} else {
    0.0
}
