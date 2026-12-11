package com.fidluc.moneymanager.database

import com.fidluc.moneymanager.data.database.entity.TaxTemplateEntity
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class TaxTemplateDaoTest : BaseDatabaseTest() {

    @Test
    fun insertAndGetTemplateById() = runBlocking {
        val template = TaxTemplateEntity(
            id = "IND_NEW_2024",
            displayName = "India New Regime 2024",
            countryCode = "IN",
            currencyCode = "INR",
            isCustom = false,
            isDefault = true,
            incomeTaxBracketsJson = "[]",
            advanceTaxScheduleJson = "[]"
        )

        taxTemplateDao.insertOrUpdateTemplate(template)

        val retrieved = taxTemplateDao.getTemplateById("IND_NEW_2024")
        assertNotNull(retrieved)
        assertEquals("India New Regime 2024", retrieved?.displayName)
        assertEquals("INR", retrieved?.currencyCode)
    }

    @Test
    fun getDefaultTemplateForCurrency() = runBlocking {
        val templateINR = TaxTemplateEntity(
            id = "IND_NEW_2024",
            displayName = "India New Regime 2024",
            countryCode = "IN",
            currencyCode = "INR",
            isDefault = true,
            incomeTaxBracketsJson = "[]",
            advanceTaxScheduleJson = "[]"
        )
        val templateUSD = TaxTemplateEntity(
            id = "US_FED_2024",
            displayName = "US Federal Tax 2024",
            countryCode = "US",
            currencyCode = "USD",
            isDefault = true,
            incomeTaxBracketsJson = "[]",
            advanceTaxScheduleJson = "[]"
        )

        taxTemplateDao.insertDefaultTemplates(listOf(templateINR, templateUSD))

        val retrievedINR = taxTemplateDao.getDefaultTemplateForCurrency("INR")
        assertNotNull(retrievedINR)
        assertEquals("IND_NEW_2024", retrievedINR?.id)
    }

    @Test
    fun deleteCustomTemplate() = runBlocking {
        val customTemplate = TaxTemplateEntity(
            id = "CUSTOM_TAX_1",
            displayName = "My Custom Tax",
            countryCode = "US",
            currencyCode = "USD",
            isCustom = true,
            incomeTaxBracketsJson = "[]",
            advanceTaxScheduleJson = "[]"
        )

        taxTemplateDao.insertOrUpdateTemplate(customTemplate)
        taxTemplateDao.deleteCustomTemplate("CUSTOM_TAX_1")

        val retrieved = taxTemplateDao.getTemplateById("CUSTOM_TAX_1")
        assertNull(retrieved)
    }
}
