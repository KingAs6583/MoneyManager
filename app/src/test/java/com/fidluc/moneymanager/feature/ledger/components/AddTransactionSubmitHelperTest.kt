package com.fidluc.moneymanager.feature.ledger.components

import com.fidluc.moneymanager.data.database.entity.TransactionBookmarkEntity
import com.fidluc.moneymanager.domain.tax.TaxProfileModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AddTransactionSubmitHelperTest {

    private fun sampleTemplate(
        inheritTaxFromProfile: Boolean,
        transactionType: String = "EXPENSE",
        amount: Double = 1_000.0
    ) = TransactionBookmarkEntity(
        id = 1L,
        title = "Consulting Bill",
        transactionType = transactionType,
        amount = amount,
        fromAccountId = 10L,
        toAccountId = 20L,
        hasTax = true,
        inheritTaxFromProfile = inheritTaxFromProfile,
        taxRate = 0.0,
        taxMode = "EXCLUSIVE"
    )

    @Test
    fun resolveAppliedTemplate_inheritTaxWithNullProfile_setsPendingFlagAndLeavesTaxUnchanged() {
        val result = resolveAppliedTemplate(
            template = sampleTemplate(inheritTaxFromProfile = true),
            currentAmountText = "",
            currentTaxAmount = 0.0,
            currentShowAdditionalDetails = false,
            activeTaxProfile = null
        )

        assertTrue(result.pendingInheritedTaxProfile)
        assertEquals(0.0, result.taxAmount, 0.0001)
    }

    @Test
    fun resolveAppliedTemplate_inheritTaxWithLoadedProfile_appliesRateAndClearsPendingFlag() {
        val profile = TaxProfileModel(
            id = "test_in",
            displayName = "Test India",
            countryCode = "IN",
            currencyCode = "INR",
            isCustom = true,
            isDefault = false,
            fiscalYearStartMonth = 4,
            standardDeduction = 75_000.0,
            brackets = emptyList(),
            zeroTaxRebateLimit = 0.0,
            cessOrSurtaxPct = 4.0,
            equityHoldingPeriodDays = 365,
            otherAssetHoldingPeriodDays = 730,
            stcgRate = 0.20,
            ltcgRate = 0.125,
            ltcgAnnualExemption = 125_000.0,
            advanceTaxThreshold = 10_000.0,
            advanceTaxSchedule = emptyList(),
            defaultIndirectTaxRate = 18.0,
            defaultIndirectTaxMode = "EXCLUSIVE",
            indirectTaxName = "GST",
            defaultWithholdingRate = 10.0,
            withholdingTaxName = "TDS"
        )

        val result = resolveAppliedTemplate(
            template = sampleTemplate(inheritTaxFromProfile = true, amount = 1_000.0),
            currentAmountText = "",
            currentTaxAmount = 0.0,
            currentShowAdditionalDetails = false,
            activeTaxProfile = profile
        )

        assertFalse(result.pendingInheritedTaxProfile)
        assertEquals(180.0, result.taxAmount, 0.001)
        assertTrue(result.showAdditionalDetails)
    }
}
