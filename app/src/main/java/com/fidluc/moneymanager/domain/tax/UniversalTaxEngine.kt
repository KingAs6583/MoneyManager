package com.fidluc.moneymanager.domain.tax

import com.fidluc.moneymanager.core.utils.FinancialMathUtils
import com.fidluc.moneymanager.core.utils.formatFixed

/**
 * Universal, thread-safe progressive income tax calculator supporting multi-jurisdiction tax profiles.
 */
object UniversalTaxEngine {

    fun calculateTax(
        grossIncome: Double,
        allowableDeductions: Double = 0.0,
        capitalGainsTax: Double = 0.0,
        prepaidCredits: Double = 0.0,
        profile: TaxProfileModel
    ): UniversalTaxAssessment {
        val roundedGross = FinancialMathUtils.roundFiat(grossIncome)
        val standardDed = FinancialMathUtils.roundFiat(profile.standardDeduction)
        val allowableDed = FinancialMathUtils.roundFiat(allowableDeductions)
        val totalDeductions = FinancialMathUtils.roundFiat(standardDed + allowableDed)
        val taxableNormalIncome = (roundedGross - totalDeductions).coerceAtLeast(0.0)

        val slabBreakdown = mutableListOf<Pair<String, Double>>()
        var runningTax = 0.0
        var previousThreshold = 0.0
        var marginalRate = 0.0

        for (bracket in profile.brackets) {
            if (taxableNormalIncome > previousThreshold) {
                val taxableInThisSlab =
                    (minOf(taxableNormalIncome, bracket.upTo) - previousThreshold).coerceAtLeast(
                        0.0
                    )
                val slabTax =
                    FinancialMathUtils.roundFiat((taxableInThisSlab * bracket.rate) / 100.0)
                runningTax += slabTax
                if (bracket.rate > 0.0 && taxableInThisSlab > 0.0) {
                    marginalRate = bracket.rate
                }
                val label = if (bracket.upTo >= 1.0E12) {
                    "Above ${formatThreshold(previousThreshold)} (${bracket.rate}%)"
                } else {
                    "${formatThreshold(previousThreshold)} - ${formatThreshold(bracket.upTo)} (${bracket.rate}%)"
                }
                slabBreakdown.add(label to slabTax)
            }
            previousThreshold = bracket.upTo
            if (bracket.upTo >= 1.0E12) break
        }

        // If income exceeds the highest specified bracket threshold and that bracket was finite,
        // tax the remaining excess at the highest (marginal) bracket rate
        if (taxableNormalIncome > previousThreshold && previousThreshold < 1.0E12 && marginalRate > 0.0) {
            val remainingExcess = taxableNormalIncome - previousThreshold
            val excessTax = FinancialMathUtils.roundFiat((remainingExcess * marginalRate) / 100.0)
            runningTax += excessTax
            slabBreakdown.add("Above ${formatThreshold(previousThreshold)} (${marginalRate}%)" to excessTax)
        }

        // Evaluate zero-tax rebate threshold & marginal relief
        var rebate = 0.0
        val effectiveRebateMode =
            if (profile.rebateMode == TaxRebateMode.NONE && profile.zeroTaxRebateLimit > 0.0) {
                if (profile.id.startsWith("in_new") || profile.id.contains(
                        "marginal",
                        ignoreCase = true
                    )
                ) {
                    TaxRebateMode.MARGINAL_RELIEF
                } else {
                    TaxRebateMode.FULL_REBATE
                }
            } else {
                profile.rebateMode
            }
        when (effectiveRebateMode) {
            TaxRebateMode.NONE -> {
                rebate = 0.0
            }

            TaxRebateMode.FULL_REBATE -> {
                if (profile.zeroTaxRebateLimit > 0.0 && taxableNormalIncome <= profile.zeroTaxRebateLimit) {
                    rebate = if (profile.maxRebateAmount > 0.0) {
                        runningTax.coerceAtMost(profile.maxRebateAmount)
                    } else {
                        runningTax
                    }
                }
            }

            TaxRebateMode.MARGINAL_RELIEF -> {
                if (profile.zeroTaxRebateLimit > 0.0) {
                    if (taxableNormalIncome <= profile.zeroTaxRebateLimit) {
                        rebate = runningTax
                    } else {
                        // Marginal relief: tax payable cannot exceed income exceeding the threshold
                        val excessIncome = taxableNormalIncome - profile.zeroTaxRebateLimit
                        if (runningTax > excessIncome) {
                            rebate = runningTax - excessIncome
                        }
                    }
                }
            }
        }

        val taxAfterRebate = (runningTax - rebate).coerceAtLeast(0.0)
        val taxBeforeCess = taxAfterRebate + capitalGainsTax
        val surtaxOrCess =
            FinancialMathUtils.roundFiat((taxBeforeCess * profile.cessOrSurtaxPct) / 100.0)
        val totalTaxLiability =
            FinancialMathUtils.roundFiat(taxBeforeCess + surtaxOrCess)
        val netPayableOrRefund = FinancialMathUtils.roundFiat(totalTaxLiability - prepaidCredits)
        val effectiveRate = if (roundedGross > 0.0) {
            FinancialMathUtils.roundFiat((totalTaxLiability / roundedGross) * 100.0)
        } else 0.0

        return UniversalTaxAssessment(
            profileName = profile.displayName,
            grossIncome = roundedGross,
            standardDeduction = standardDed,
            allowableDeductions = allowableDed,
            taxableIncome = taxableNormalIncome,
            baseSlabTax = runningTax,
            rebateAmount = rebate,
            taxAfterRebate = taxAfterRebate,
            capitalGainsTax = capitalGainsTax,
            surtaxOrCess = surtaxOrCess,
            totalTaxLiability = totalTaxLiability,
            prepaidCredits = prepaidCredits,
            netPayableOrRefund = netPayableOrRefund,
            effectiveRatePct = effectiveRate,
            marginalRatePct = marginalRate,
            slabBreakdown = slabBreakdown
        )
    }

    private fun formatThreshold(amount: Double): String {
        return if (amount % 1.0 == 0.0) {
            amount.toLong().toString()
        } else {
            formatFixed(amount, 0)
        }
    }
}

fun UniversalTaxAssessment.toTaxAssessmentResult(
    regime: TaxRegime = TaxRegime.NEW,
    customProfileName: String = this.profileName,
    customProfileId: String = ""
): TaxAssessmentResult {
    return TaxAssessmentResult(
        regime = regime,
        grossIncome = grossIncome,
        standardDeduction = standardDeduction,
        allowableDeductions = allowableDeductions,
        netTaxableNormalIncome = taxableIncome,
        baseSlabTax = baseSlabTax,
        rebate87A = rebateAmount,
        taxAfterRebate = taxAfterRebate,
        capitalGainsTax = capitalGainsTax,
        healthAndEducationCess = surtaxOrCess,
        totalTaxLiability = totalTaxLiability,
        prepaidTaxCredits = prepaidCredits,
        netTaxPayableOrRefund = netPayableOrRefund,
        effectiveTaxRatePct = effectiveRatePct,
        slabBreakdown = slabBreakdown,
        profileName = customProfileName,
        profileId = customProfileId
    )
}
