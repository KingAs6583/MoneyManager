package com.fidluc.moneymanager.repository

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.fidluc.moneymanager.core.datastore.AppSettingsDataStore
import com.fidluc.moneymanager.data.database.entity.TaxTemplateEntity
import com.fidluc.moneymanager.data.repository.TaxTemplateRepository
import com.fidluc.moneymanager.database.BaseDatabaseTest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class TaxTemplateRepositoryTest : BaseDatabaseTest() {

    private lateinit var appSettingsDataStore: AppSettingsDataStore
    private lateinit var repository: TaxTemplateRepository

    @Before
    override fun setUp() {
        super.setUp()
        val context = ApplicationProvider.getApplicationContext<Context>()
        appSettingsDataStore = AppSettingsDataStore(context)
        repository = TaxTemplateRepository(
            taxTemplateDao = taxTemplateDao,
            appSettingsDataStore = appSettingsDataStore,
            ioDispatcher = Dispatchers.Unconfined
        )
    }

    private fun sampleTemplate(
        id: String = "custom_us_2025",
        displayName: String = "US Custom 2025",
        countryCode: String = "US",
        currencyCode: String = "USD",
        isCustom: Boolean = true,
        isDefault: Boolean = false
    ) = TaxTemplateEntity(
        id = id,
        displayName = displayName,
        countryCode = countryCode,
        currencyCode = currencyCode,
        isCustom = isCustom,
        isDefault = isDefault,
        incomeTaxBracketsJson = """[{"upTo":10000.0,"rate":10.0},{"upTo":100000000.0,"rate":20.0}]""",
        advanceTaxScheduleJson = """[]""",
        standardDeduction = 1000.0,
        stcgRate = 0.22,
        ltcgRate = 0.15
    )

    @Test
    fun insertOrUpdateTemplate_persistsAndUpdatesTimestamp() = runTest {
        val original =
            sampleTemplate(id = "custom_in_1", displayName = "Draft Regime").copy(updatedAt = 100L)
        repository.insertOrUpdateTemplate(original)

        val inserted = repository.getTemplateById("custom_in_1")
        assertNotNull(inserted)
        assertEquals("Draft Regime", inserted?.displayName)
        assertTrue((inserted?.updatedAt ?: 0L) > 100L)

        repository.insertOrUpdateTemplate(original.copy(displayName = "Final Regime"))
        val updated = repository.getTemplateById("custom_in_1")
        assertEquals("Final Regime", updated?.displayName)
        assertEquals(1, repository.observeAllTemplates().first().size)
    }

    @Test
    fun deleteCustomTemplate_deletesCustomOnlyAndProtectsSystemDefault() = runTest {
        repository.insertOrUpdateTemplate(
            sampleTemplate(id = "custom_del", isCustom = true, isDefault = false)
        )
        repository.insertOrUpdateTemplate(
            sampleTemplate(
                id = "sys_in_default",
                countryCode = "IN",
                currencyCode = "INR",
                isCustom = false,
                isDefault = true
            )
        )

        repository.deleteCustomTemplate("custom_del")
        assertNull(repository.getTemplateById("custom_del"))

        repository.deleteCustomTemplate("sys_in_default")
        assertNotNull(repository.getTemplateById("sys_in_default"))
    }

    @Test
    fun activeProfileFlow_emitsFallbackWhenDatabaseEmpty() = runTest {
        repository.setActiveTemplateId(null)

        val profile = repository.activeProfileFlow.first()
        assertEquals("fallback", profile.id)
        assertEquals("Standard Baseline", profile.displayName)
    }

    @Test
    fun activeProfileFlow_resolvesExplicitlySelectedTemplate() = runTest {
        repository.insertOrUpdateTemplate(
            sampleTemplate(
                id = "custom_uk",
                displayName = "UK Custom",
                countryCode = "GB",
                currencyCode = "GBP"
            )
        )
        repository.setActiveTemplateId("custom_uk")

        val profile = repository.activeProfileFlow.first()
        assertEquals("custom_uk", profile.id)
        assertEquals("UK Custom", profile.displayName)
        assertEquals("GBP", profile.currencyCode)
    }

    @Test
    fun activeProfileFlow_fallsBackToIndiaNewRegimeWhenActiveIdMissing() = runTest {
        repository.insertOrUpdateTemplate(
            sampleTemplate(
                id = "in_new_2024",
                displayName = "India New Regime",
                countryCode = "IN",
                currencyCode = "INR",
                isCustom = false,
                isDefault = true
            )
        )
        repository.setActiveTemplateId("non_existent_id")

        val profile = repository.activeProfileFlow.first()
        assertEquals("in_new_2024", profile.id)
        assertEquals("India New Regime", profile.displayName)
    }

    @Test
    fun deleteCustomTemplate_clearsActiveTemplateIdWhenDeleted() = runTest {
        repository.insertOrUpdateTemplate(
            sampleTemplate(id = "custom_active", isCustom = true, isDefault = false)
        )
        repository.setActiveTemplateId("custom_active")
        assertEquals("custom_active", appSettingsDataStore.activeTaxTemplateIdFlow.first())

        repository.deleteCustomTemplate("custom_active")
        assertNull(repository.getTemplateById("custom_active"))
        assertNull(appSettingsDataStore.activeTaxTemplateIdFlow.first())
    }
}
