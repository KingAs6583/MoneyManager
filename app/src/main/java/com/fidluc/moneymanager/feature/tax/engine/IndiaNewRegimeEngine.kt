package com.fidluc.moneymanager.feature.tax.engine

import com.fidluc.moneymanager.core.utils.FinancialMathUtils

object IndiaNewRegimeEngine {

    const val STANDARD_DEDUCTION = 75_000.0 // ₹75,000 as per Budget 2024
    const val REBATE_87A_LIMIT = 700_000.0  // Full rebate up to ₹7,00,000 taxable income
    const val CESS_RATE = 0.04              // 4% Health & Education Cess

    /**
     * Calculates tax under Section 115BAC (New Tax Regime).
     */
    fun calculateTax(
        grossOperatingIncome: Double,
        businessTradingGains: Double = 0.0,
        capitalGainsSummary: CapitalGainsSummary = CapitalGainsSummary(),
        prepaidTaxes: Double = 0.0,
        config: TaxPolicyConfig = TaxPolicyConfig()
    ): TaxAssessmentResult {
        // Gross Total Income (excluding special rate capital gains which are taxed separately)
        val grossIncome = (grossOperatingIncome + businessTradingGains).coerceAtLeast(0.0)

        // Standard deduction applies against gross income
        val standardDeduction =
            if (grossIncome > 0.0) config.newRegimeStandardDeduction.coerceAtMost(grossIncome) else 0.0
        val taxableIncome = (grossIncome - standardDeduction).coerceAtLeast(0.0)

        // Slabs calculation
        var slabTax = 0.0
        val breakdown = mutableListOf<Pair<String, Double>>()

        if (taxableIncome > 300_000.0) {
            val slab1 = (taxableIncome.coerceAtMost(700_000.0) - 300_000.0) * 0.05
            slabTax += slab1
            breakdown.add("₹3L - ₹7L (5%)" to FinancialMathUtils.roundTo(slab1, 2))
        }
        if (taxableIncome > 700_000.0) {
            val slab2 = (taxableIncome.coerceAtMost(1_000_000.0) - 700_000.0) * 0.10
            slabTax += slab2
            breakdown.add("₹7L - ₹10L (10%)" to FinancialMathUtils.roundTo(slab2, 2))
        }
        if (taxableIncome > 1_000_000.0) {
            val slab3 = (taxableIncome.coerceAtMost(1_200_000.0) - 1_000_000.0) * 0.15
            slabTax += slab3
            breakdown.add("₹10L - ₹12L (15%)" to FinancialMathUtils.roundTo(slab3, 2))
        }
        if (taxableIncome > 1_200_000.0) {
            val slab4 = (taxableIncome.coerceAtMost(1_500_000.0) - 1_200_000.0) * 0.20
            slabTax += slab4
            breakdown.add("₹12L - ₹15L (20%)" to FinancialMathUtils.roundTo(slab4, 2))
        }
        if (taxableIncome > 1_500_000.0) {
            val slab5 = (taxableIncome - 1_500_000.0) * 0.30
            slabTax += slab5
            breakdown.add("Above ₹15L (30%)" to FinancialMathUtils.roundTo(slab5, 2))
        }

        // Section 87A Rebate & Marginal Relief
        var rebate = 0.0
        var taxAfterRebate = slabTax

        if (taxableIncome <= config.newRegimeRebate87AIncomeLimit) {
            rebate = slabTax
            taxAfterRebate = 0.0
        } else {
            // Marginal relief: Tax on total income shall not exceed (income - ₹7,00,000)
            val excessIncome = taxableIncome - config.newRegimeRebate87AIncomeLimit
            if (slabTax > excessIncome) {
                rebate = slabTax - excessIncome
                taxAfterRebate = excessIncome
            }
        }

        val cgTax = capitalGainsSummary.totalCapitalGainsTax
        val taxBeforeCess = taxAfterRebate + cgTax
        val cess = FinancialMathUtils.roundTo(taxBeforeCess * CESS_RATE, 2)
        val totalTaxLiability = FinancialMathUtils.roundTo(taxBeforeCess + cess, 2)

        val netPayableOrRefund = FinancialMathUtils.roundTo(totalTaxLiability - prepaidTaxes, 2)
        val effectiveRate =
            if (grossIncome > 0.0) (totalTaxLiability / grossIncome) * 100.0 else 0.0

        return TaxAssessmentResult(
            regime = TaxRegime.NEW,
            grossIncome = FinancialMathUtils.roundTo(grossIncome, 2),
            standardDeduction = FinancialMathUtils.roundTo(standardDeduction, 2),
            allowableDeductions = 0.0, // No 80C/80D under New Regime
            netTaxableNormalIncome = FinancialMathUtils.roundTo(taxableIncome, 2),
            baseSlabTax = FinancialMathUtils.roundTo(slabTax, 2),
            rebate87A = FinancialMathUtils.roundTo(rebate, 2),
            taxAfterRebate = FinancialMathUtils.roundTo(taxAfterRebate, 2),
            capitalGainsTax = FinancialMathUtils.roundTo(cgTax, 2),
            healthAndEducationCess = cess,
            totalTaxLiability = totalTaxLiability,
            prepaidTaxCredits = FinancialMathUtils.roundTo(prepaidTaxes, 2),
            netTaxPayableOrRefund = netPayableOrRefund,
            effectiveTaxRatePct = FinancialMathUtils.roundTo(effectiveRate, 2),
            slabBreakdown = breakdown
        )
    }
}
