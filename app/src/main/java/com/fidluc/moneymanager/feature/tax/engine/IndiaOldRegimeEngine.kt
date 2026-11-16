package com.fidluc.moneymanager.feature.tax.engine

import com.fidluc.moneymanager.core.utils.FinancialMathUtils

object IndiaOldRegimeEngine {

    const val STANDARD_DEDUCTION = 50_000.0 // ₹50,000 standard deduction under Old Regime
    const val REBATE_87A_LIMIT = 500_000.0  // Rebate up to ₹5,00,000 taxable income (max ₹12,500)
    const val MAX_REBATE_87A = 12_500.0
    const val CESS_RATE = 0.04              // 4% Health & Education Cess

    /**
     * Calculates tax under the Old Tax Regime with Chapter VI-A deductions.
     */
    fun calculateTax(
        grossOperatingIncome: Double,
        businessTradingGains: Double = 0.0,
        deductions: TaxDeductions = TaxDeductions(),
        capitalGainsSummary: CapitalGainsSummary = CapitalGainsSummary(),
        prepaidTaxes: Double = 0.0,
        config: TaxPolicyConfig = TaxPolicyConfig()
    ): TaxAssessmentResult {
        val grossIncome = (grossOperatingIncome + businessTradingGains).coerceAtLeast(0.0)

        // Standard deduction applies
        val standardDeduction =
            if (grossIncome > 0.0) config.oldRegimeStandardDeduction.coerceAtMost(grossIncome) else 0.0
        val incomeAfterStdDeduction = (grossIncome - standardDeduction).coerceAtLeast(0.0)

        // Chapter VI-A deductions apply
        val allowableDeductions =
            deductions.totalAllowable(config).coerceAtMost(incomeAfterStdDeduction)
        val taxableIncome = (incomeAfterStdDeduction - allowableDeductions).coerceAtLeast(0.0)

        // Slabs calculation
        var slabTax = 0.0
        val breakdown = mutableListOf<Pair<String, Double>>()

        if (taxableIncome > 250_000.0) {
            val slab1 = (taxableIncome.coerceAtMost(500_000.0) - 250_000.0) * 0.05
            slabTax += slab1
            breakdown.add("₹2.5L - ₹5L (5%)" to FinancialMathUtils.roundTo(slab1, 2))
        }
        if (taxableIncome > 500_000.0) {
            val slab2 = (taxableIncome.coerceAtMost(1_000_000.0) - 500_000.0) * 0.20
            slabTax += slab2
            breakdown.add("₹5L - ₹10L (20%)" to FinancialMathUtils.roundTo(slab2, 2))
        }
        if (taxableIncome > 1_000_000.0) {
            val slab3 = (taxableIncome - 1_000_000.0) * 0.30
            slabTax += slab3
            breakdown.add("Above ₹10L (30%)" to FinancialMathUtils.roundTo(slab3, 2))
        }

        // Section 87A Rebate (up to ₹12,500 if taxable income <= ₹5,00,000)
        var rebate = 0.0
        var taxAfterRebate = slabTax

        if (taxableIncome <= REBATE_87A_LIMIT) {
            rebate = slabTax.coerceAtMost(MAX_REBATE_87A)
            taxAfterRebate = (slabTax - rebate).coerceAtLeast(0.0)
        }

        val cgTax = capitalGainsSummary.totalCapitalGainsTax
        val taxBeforeCess = taxAfterRebate + cgTax
        val cess = FinancialMathUtils.roundTo(taxBeforeCess * CESS_RATE, 2)
        val totalTaxLiability = FinancialMathUtils.roundTo(taxBeforeCess + cess, 2)

        val netPayableOrRefund = FinancialMathUtils.roundTo(totalTaxLiability - prepaidTaxes, 2)
        val effectiveRate =
            if (grossIncome > 0.0) (totalTaxLiability / grossIncome) * 100.0 else 0.0

        return TaxAssessmentResult(
            regime = TaxRegime.OLD,
            grossIncome = FinancialMathUtils.roundTo(grossIncome, 2),
            standardDeduction = FinancialMathUtils.roundTo(standardDeduction, 2),
            allowableDeductions = FinancialMathUtils.roundTo(allowableDeductions, 2),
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
