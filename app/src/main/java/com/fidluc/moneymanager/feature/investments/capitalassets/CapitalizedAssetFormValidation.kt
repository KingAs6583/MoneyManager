package com.fidluc.moneymanager.feature.investments.capitalassets

import com.fidluc.moneymanager.core.utils.FinancialMathUtils
import com.fidluc.moneymanager.data.database.model.AssetCategory
import com.fidluc.moneymanager.data.database.model.DepreciationMethod
import kotlin.math.abs

internal data class CapitalizedAssetFormInput(
    val name: String,
    val selectedCategory: AssetCategory?,
    val isEditMode: Boolean,
    val canEditCost: Boolean,
    val existingPurchaseCost: Double? = null,
    val costText: String,
    val frictionalText: String,
    val salvageText: String,
    val quantityText: String,
    val expectedReturnRateText: String,
    val opportunityCostRateText: String,
    val enableSinkingFund: Boolean,
    val selectedEnvelopeId: Long?,
    val isOpeningBalance: Boolean,
    val paymentOption: String,
    val selectedBankAccountId: Long?,
    val downPaymentText: String,
    val financedText: String,
    val selectedLoanAccountId: Long?,
    val newLoanName: String,
    val loanInterestRateText: String,
    val loanTenureMonthsText: String,
    val loanPaymentDueDayText: String,
    val loanEmiAmountText: String,
    val selectedDepreciationMethod: DepreciationMethod = DepreciationMethod.STRAIGHT_LINE
)

internal object CapitalizedAssetFormValidation {

    fun validate(input: CapitalizedAssetFormInput): String? {
        if (input.selectedCategory == null) {
            return "Please select an asset category."
        }
        if (input.name.isBlank()) {
            return "Please enter an asset name."
        }

        val effectiveCost: Double? = if (input.isEditMode && !input.canEditCost) {
            input.existingPurchaseCost?.takeIf { it.isFinite() && it > 0.0 }
        } else {
            val parsedCost = FinancialMathUtils.parseDecimalInput(input.costText)
            if (parsedCost == null || !parsedCost.isFinite() || parsedCost <= 0.0) {
                return "Please enter a valid purchase cost greater than 0."
            }
            parsedCost
        }

        val salvageTrimmed = input.salvageText.trim()
        if (salvageTrimmed.isNotEmpty()) {
            val salvage = FinancialMathUtils.parseDecimalInput(salvageTrimmed)
                ?: return "Please enter a valid salvage value."
            if (!salvage.isFinite() || salvage < 0.0) {
                return "Salvage value cannot be negative."
            }
            if (effectiveCost != null && salvage > effectiveCost + 0.005) {
                return "Salvage value cannot exceed purchase cost."
            }
        }

        val qtyTrimmed = input.quantityText.trim()
        if (qtyTrimmed.isNotEmpty()) {
            val qty = FinancialMathUtils.parseDecimalInput(qtyTrimmed)
                ?: return "Please enter a valid quantity."
            if (!qty.isFinite() || qty <= 0.0) {
                return "Quantity must be greater than 0."
            }
        }

        val isDepreciating =
            input.selectedCategory != AssetCategory.GOLD &&
                    input.selectedCategory != AssetCategory.REAL_ESTATE
        if (isDepreciating && input.selectedDepreciationMethod == DepreciationMethod.SINKING_FUND) {
            val expRateTrimmed = input.expectedReturnRateText.trim()
            if (expRateTrimmed.isNotEmpty()) {
                val r = FinancialMathUtils.parseDecimalInput(expRateTrimmed)
                if (r == null || !r.isFinite() || r !in 0.0..100.0) {
                    return "Expected return rate must be between 0 and 100."
                }
            }
        }
        if (isDepreciating && input.selectedDepreciationMethod == DepreciationMethod.ANNUITY) {
            val oppRateTrimmed = input.opportunityCostRateText.trim()
            if (oppRateTrimmed.isNotEmpty()) {
                val r = FinancialMathUtils.parseDecimalInput(oppRateTrimmed)
                if (r == null || !r.isFinite() || r !in 0.0..100.0) {
                    return "Opportunity cost rate must be between 0 and 100."
                }
            }
        }

        if (input.enableSinkingFund && input.selectedEnvelopeId == null) {
            return "Please select a target replacement envelope."
        }

        val frictionalTrimmed = input.frictionalText.trim()
        val frictionalAmt = if (frictionalTrimmed.isEmpty()) {
            0.0
        } else {
            val parsed = FinancialMathUtils.parseDecimalInput(frictionalTrimmed)
                ?: return "Please enter a valid frictional cost."
            if (!parsed.isFinite() || parsed < 0.0) {
                return "Frictional cost cannot be negative."
            }
            parsed
        }

        if (input.isEditMode || input.isOpeningBalance) {
            return null
        }

        val cost = effectiveCost ?: return "Please enter a valid purchase cost greater than 0."

        if (input.paymentOption == "CASH") {
            return if (input.selectedBankAccountId == null) {
                "Please select a bank or cash account."
            } else {
                null
            }
        }

        if (input.paymentOption == "LOAN") {
            if (input.selectedLoanAccountId == null && input.newLoanName.isBlank()) {
                return "Please select an existing loan or enter a new lender name."
            }
            if (input.selectedLoanAccountId == null) {
                return validateNewLoanTerms(input)
            }
            return null
        }

        if (input.paymentOption != "SPLIT") {
            return null
        }

        val total = cost + frictionalAmt
        val downTrimmed = input.downPaymentText.trim()
        val downPaymentAmt = if (downTrimmed.isEmpty()) {
            0.0
        } else {
            FinancialMathUtils.parseDecimalInput(downTrimmed)
                ?: return "Please enter a valid down payment amount."
        }
        val financedTrimmed = input.financedText.trim()
        val financedAmt = if (financedTrimmed.isEmpty()) {
            0.0
        } else {
            FinancialMathUtils.parseDecimalInput(financedTrimmed)
                ?: return "Please enter a valid financed amount."
        }

        if (!downPaymentAmt.isFinite() || downPaymentAmt < 0.0) {
            return "Down payment cannot be negative."
        }
        if (!financedAmt.isFinite() || financedAmt < 0.0) {
            return "Financed amount cannot be negative."
        }
        if (abs(total - (downPaymentAmt + financedAmt)) >= 0.01) {
            return "Down payment + financed amount must equal total cost."
        }
        if (downPaymentAmt > 0.0 && input.selectedBankAccountId == null) {
            return "Please select a bank or cash account for the down payment."
        }
        if (financedAmt > 0.0 && input.selectedLoanAccountId == null && input.newLoanName.isBlank()) {
            return "Please select an existing loan or enter a new lender name."
        }
        if (financedAmt > 0.0 && input.selectedLoanAccountId == null) {
            return validateNewLoanTerms(input)
        }
        return null
    }

    private fun validateNewLoanTerms(input: CapitalizedAssetFormInput): String? {
        val rateTrimmed = input.loanInterestRateText.trim()
        if (rateTrimmed.isNotEmpty()) {
            val r = FinancialMathUtils.parseDecimalInput(rateTrimmed)
            if (r == null || !r.isFinite() || r !in 0.0..100.0) {
                return "Interest rate must be a valid number between 0 and 100."
            }
        }
        val tenureTrimmed = input.loanTenureMonthsText.trim()
        if (tenureTrimmed.isNotEmpty()) {
            val t = tenureTrimmed.toIntOrNull()
            if (t == null || t !in 1..600) {
                return "Tenure must be a whole number between 1 and 600 months."
            }
        }
        val dueDayTrimmed = input.loanPaymentDueDayText.trim()
        if (dueDayTrimmed.isNotEmpty()) {
            val d = dueDayTrimmed.toIntOrNull()
            if (d == null || d !in 1..31) {
                return "EMI due day must be a whole number between 1 and 31."
            }
        }
        val emiTrimmed = input.loanEmiAmountText.trim()
        if (emiTrimmed.isNotEmpty()) {
            val e = FinancialMathUtils.parseDecimalInput(emiTrimmed)
            if (e == null || !e.isFinite() || e <= 0.0) {
                return "EMI amount must be a valid number greater than 0."
            }
        }
        return null
    }
}
