package com.fidluc.moneymanager.feature.investments.capitalassets

import com.fidluc.moneymanager.data.database.model.AssetCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CapitalizedAssetFormValidationTest {

    private fun baseInput(
        name: String = "MacBook Pro",
        selectedCategory: AssetCategory? = AssetCategory.ELECTRONICS,
        isEditMode: Boolean = false,
        canEditCost: Boolean = true,
        existingPurchaseCost: Double? = null,
        costText: String = "120000",
        frictionalText: String = "",
        salvageText: String = "",
        quantityText: String = "1",
        expectedReturnRateText: String = "",
        opportunityCostRateText: String = "",
        enableSinkingFund: Boolean = false,
        selectedEnvelopeId: Long? = null,
        isOpeningBalance: Boolean = false,
        paymentOption: String = "CASH",
        selectedBankAccountId: Long? = 1L,
        downPaymentText: String = "",
        financedText: String = "",
        selectedLoanAccountId: Long? = null,
        newLoanName: String = "",
        loanInterestRateText: String = "",
        loanTenureMonthsText: String = "",
        loanPaymentDueDayText: String = "",
        loanEmiAmountText: String = ""
    ) = CapitalizedAssetFormInput(
        name = name,
        selectedCategory = selectedCategory,
        isEditMode = isEditMode,
        canEditCost = canEditCost,
        existingPurchaseCost = existingPurchaseCost,
        costText = costText,
        frictionalText = frictionalText,
        salvageText = salvageText,
        quantityText = quantityText,
        expectedReturnRateText = expectedReturnRateText,
        opportunityCostRateText = opportunityCostRateText,
        enableSinkingFund = enableSinkingFund,
        selectedEnvelopeId = selectedEnvelopeId,
        isOpeningBalance = isOpeningBalance,
        paymentOption = paymentOption,
        selectedBankAccountId = selectedBankAccountId,
        downPaymentText = downPaymentText,
        financedText = financedText,
        selectedLoanAccountId = selectedLoanAccountId,
        newLoanName = newLoanName,
        loanInterestRateText = loanInterestRateText,
        loanTenureMonthsText = loanTenureMonthsText,
        loanPaymentDueDayText = loanPaymentDueDayText,
        loanEmiAmountText = loanEmiAmountText
    )

    @Test
    fun validate_rejectsBlankCategoryNameAndInvalidCost() {
        assertEquals(
            "Please select an asset category.",
            CapitalizedAssetFormValidation.validate(baseInput(selectedCategory = null))
        )
        assertEquals(
            "Please enter an asset name.",
            CapitalizedAssetFormValidation.validate(baseInput(name = "   "))
        )
        assertEquals(
            "Please enter a valid purchase cost greater than 0.",
            CapitalizedAssetFormValidation.validate(baseInput(costText = "0"))
        )
        assertEquals(
            "Please enter a valid purchase cost greater than 0.",
            CapitalizedAssetFormValidation.validate(baseInput(costText = "NaN"))
        )
    }

    @Test
    fun validate_acceptsCommaGroupedIndianCost() {
        assertNull(
            CapitalizedAssetFormValidation.validate(baseInput(costText = "1,20,000"))
        )
    }

    @Test
    fun validate_rejectsInvalidFrictionalSalvageQuantityAndSinkingFund() {
        assertNotNull(CapitalizedAssetFormValidation.validate(baseInput(frictionalText = "abc")))
        assertNotNull(CapitalizedAssetFormValidation.validate(baseInput(frictionalText = "-50")))
        assertEquals(
            "Salvage value cannot exceed purchase cost.",
            CapitalizedAssetFormValidation.validate(
                baseInput(
                    costText = "50000",
                    salvageText = "60000"
                )
            )
        )
        assertEquals(
            "Quantity must be greater than 0.",
            CapitalizedAssetFormValidation.validate(baseInput(quantityText = "0"))
        )
        assertEquals(
            "Please select a target replacement envelope.",
            CapitalizedAssetFormValidation.validate(
                baseInput(enableSinkingFund = true, selectedEnvelopeId = null)
            )
        )
    }

    @Test
    fun validate_existingLoanIgnoresHiddenInvalidNewLoanTerms() {
        val result = CapitalizedAssetFormValidation.validate(
            baseInput(
                paymentOption = "LOAN",
                selectedLoanAccountId = 42L,
                loanInterestRateText = "-5",
                loanTenureMonthsText = "0",
                loanPaymentDueDayText = "32",
                loanEmiAmountText = "abc"
            )
        )
        assertNull("Existing loan must ignore hidden new-loan term fields", result)
    }

    @Test
    fun validate_newLoanChecksTermBounds() {
        assertNotNull(
            CapitalizedAssetFormValidation.validate(
                baseInput(
                    paymentOption = "LOAN",
                    newLoanName = "HDFC",
                    loanInterestRateText = "120"
                )
            )
        )
        assertNotNull(
            CapitalizedAssetFormValidation.validate(
                baseInput(
                    paymentOption = "LOAN",
                    newLoanName = "HDFC",
                    loanTenureMonthsText = "0"
                )
            )
        )
        assertNotNull(
            CapitalizedAssetFormValidation.validate(
                baseInput(
                    paymentOption = "LOAN",
                    newLoanName = "HDFC",
                    loanPaymentDueDayText = "32"
                )
            )
        )
        assertNotNull(
            CapitalizedAssetFormValidation.validate(
                baseInput(
                    paymentOption = "LOAN",
                    newLoanName = "HDFC",
                    loanEmiAmountText = "abc"
                )
            )
        )
    }

    @Test
    fun validate_splitModeBlankDownPaymentDefaultsToZero() {
        // Blank down payment + full financed = valid (0 + 120000 == 120000)
        assertNull(
            CapitalizedAssetFormValidation.validate(
                baseInput(
                    paymentOption = "SPLIT",
                    costText = "120000",
                    downPaymentText = "",
                    financedText = "120000",
                    newLoanName = "ICICI"
                )
            )
        )
        // Mismatch rejected
        val mismatch = CapitalizedAssetFormValidation.validate(
            baseInput(
                paymentOption = "SPLIT",
                costText = "120000",
                downPaymentText = "20000",
                financedText = "90000",
                newLoanName = "ICICI"
            )
        )
        assertNotNull(mismatch)
        assertTrue(mismatch!!.contains("must equal total cost"))
    }

    @Test
    fun validate_editModeValidatesFrictionalCost() {
        assertEquals(
            "Please enter a valid frictional cost.",
            CapitalizedAssetFormValidation.validate(
                baseInput(
                    isEditMode = true,
                    canEditCost = true,
                    frictionalText = "abc"
                )
            )
        )
        assertEquals(
            "Frictional cost cannot be negative.",
            CapitalizedAssetFormValidation.validate(
                baseInput(
                    isEditMode = true,
                    canEditCost = true,
                    frictionalText = "-250"
                )
            )
        )
        assertNull(
            CapitalizedAssetFormValidation.validate(
                baseInput(
                    isEditMode = true,
                    canEditCost = true,
                    frictionalText = "2,500"
                )
            )
        )
    }
}
