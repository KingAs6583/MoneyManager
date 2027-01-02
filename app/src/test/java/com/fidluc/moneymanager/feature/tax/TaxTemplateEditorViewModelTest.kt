package com.fidluc.moneymanager.feature.tax

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.fidluc.moneymanager.core.datastore.AppSettingsDataStore
import com.fidluc.moneymanager.data.database.entity.TaxTemplateEntity
import com.fidluc.moneymanager.data.repository.TaxTemplateRepository
import com.fidluc.moneymanager.database.BaseDatabaseTest
import com.fidluc.moneymanager.domain.tax.TaxProfileParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TaxTemplateEditorViewModelTest : BaseDatabaseTest() {

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var repository: TaxTemplateRepository
    private lateinit var viewModel: TaxTemplateEditorViewModel

    @Before
    override fun setUp() {
        super.setUp()
        Dispatchers.setMain(testDispatcher)
        val context = ApplicationProvider.getApplicationContext<Context>()
        repository = TaxTemplateRepository(
            taxTemplateDao = taxTemplateDao,
            appSettingsDataStore = AppSettingsDataStore(context),
            ioDispatcher = testDispatcher
        )
        viewModel = TaxTemplateEditorViewModel(
            templateId = null,
            taxTemplateRepository = repository
        )
    }

    @After
    override fun tearDown() {
        Dispatchers.resetMain()
        super.tearDown()
    }

    @Test
    fun switchTabToBuilder_withInvalidJson_keepsRowsAndSetsWarning() = runTest(testDispatcher) {
        advanceUntilIdle()
        val originalRows = viewModel.uiState.value.bracketRows
        assertTrue(originalRows.isNotEmpty())

        viewModel.switchTab(1)
        viewModel.onRawBracketsJsonChange("{invalid")
        assertNotNull(viewModel.uiState.value.jsonError)

        viewModel.switchTab(0)

        val state = viewModel.uiState.value
        assertEquals(0, state.selectedTab)
        assertEquals(originalRows, state.bracketRows)
        assertNotNull(state.jsonError)
        assertEquals(TaxTemplateEditorViewModel.UNSYNCED_JSON_WARNING, state.validationError)
    }

    @Test
    fun switchTabToJson_withJsonError_preservesDraftAndClearsWarning() = runTest(testDispatcher) {
        advanceUntilIdle()
        val draft = "{invalid draft"

        viewModel.switchTab(1)
        viewModel.onRawBracketsJsonChange(draft)
        viewModel.switchTab(0)
        assertEquals(
            TaxTemplateEditorViewModel.UNSYNCED_JSON_WARNING,
            viewModel.uiState.value.validationError
        )

        viewModel.switchTab(1)

        val state = viewModel.uiState.value
        assertEquals(1, state.selectedTab)
        assertEquals(draft, state.rawBracketsJson)
        assertNotNull(state.jsonError)
        assertNull(state.validationError)
    }

    @Test
    fun discardJsonEdits_resyncsJsonAndClearsErrorAndWarning() = runTest(testDispatcher) {
        advanceUntilIdle()
        val expectedJson = TaxProfileParser.serializeBrackets(
            viewModel.uiState.value.bracketRows.map { it.bracket }
        )

        viewModel.switchTab(1)
        viewModel.onRawBracketsJsonChange("not-json")
        viewModel.switchTab(0)
        assertNotNull(viewModel.uiState.value.jsonError)
        assertEquals(
            TaxTemplateEditorViewModel.UNSYNCED_JSON_WARNING,
            viewModel.uiState.value.validationError
        )

        viewModel.discardJsonEdits()

        val state = viewModel.uiState.value
        assertEquals(expectedJson, state.rawBracketsJson)
        assertNull(state.jsonError)
        assertNull(state.validationError)
    }

    @Test
    fun onRawBracketsJsonChange_validJsonClearsUnsyncedWarning() = runTest(testDispatcher) {
        advanceUntilIdle()

        viewModel.switchTab(1)
        viewModel.onRawBracketsJsonChange("bad")
        viewModel.switchTab(0)
        assertEquals(
            TaxTemplateEditorViewModel.UNSYNCED_JSON_WARNING,
            viewModel.uiState.value.validationError
        )

        viewModel.onRawBracketsJsonChange("""[{"upTo":25000.0,"rate":5.0}]""")

        val state = viewModel.uiState.value
        assertNull(state.jsonError)
        assertNull(state.validationError)
    }

    @Test
    fun onRawBracketsJsonChange_blankJson_setsJsonError() = runTest(testDispatcher) {
        advanceUntilIdle()

        viewModel.switchTab(1)
        viewModel.onRawBracketsJsonChange("   ")

        val state = viewModel.uiState.value
        assertNotNull(state.jsonError)
        assertEquals("   ", state.rawBracketsJson)
    }

    @Test
    fun switchTabToBuilder_withBlankJson_keepsRowsSetsWarningAndKeepsJsonError() =
        runTest(testDispatcher) {
            advanceUntilIdle()
            val originalRows = viewModel.uiState.value.bracketRows

            viewModel.switchTab(1)
            viewModel.onRawBracketsJsonChange("")
            assertNotNull(viewModel.uiState.value.jsonError)

            viewModel.switchTab(0)

            val stateAfterToBuilder = viewModel.uiState.value
            assertEquals(0, stateAfterToBuilder.selectedTab)
            assertEquals(originalRows, stateAfterToBuilder.bracketRows)
            assertNotNull(stateAfterToBuilder.jsonError)
            assertEquals(
                TaxTemplateEditorViewModel.UNSYNCED_JSON_WARNING,
                stateAfterToBuilder.validationError
            )

            viewModel.switchTab(1)

            val stateAfterBackToJson = viewModel.uiState.value
            assertEquals(1, stateAfterBackToJson.selectedTab)
            assertEquals("", stateAfterBackToJson.rawBracketsJson)
            assertNotNull(stateAfterBackToJson.jsonError)
            assertNull(stateAfterBackToJson.validationError)
        }

    @Test
    fun discardJsonEdits_onLoadedTemplate_restoresOriginalJsonAndClearsDirty() =
        runTest(testDispatcher) {
            val originalJson =
                """[{"upTo": 50000, "rate": 0}, {"upTo": 1000000000000, "rate": 15}]"""
            val template = TaxTemplateEntity(
                id = "custom_spacing_test",
                displayName = "Custom Spacing Test",
                countryCode = "XX",
                currencyCode = "USD",
                isCustom = true,
                incomeTaxBracketsJson = originalJson,
                advanceTaxScheduleJson = "[]"
            )
            taxTemplateDao.insertOrUpdateTemplate(template)

            val loadedVm = TaxTemplateEditorViewModel(
                templateId = template.id,
                taxTemplateRepository = repository
            )
            val deadline = System.currentTimeMillis() + 5_000L
            while (!loadedVm.uiState.value.isLoaded && System.currentTimeMillis() < deadline) {
                advanceUntilIdle()
                if (!loadedVm.uiState.value.isLoaded) Thread.sleep(10)
            }
            assertTrue(loadedVm.uiState.value.isLoaded)
            assertNotNull(loadedVm.uiState.value.initialTemplate)
            assertFalse(loadedVm.isDirty())

            loadedVm.switchTab(1)
            loadedVm.onRawBracketsJsonChange("{broken")
            assertTrue(loadedVm.isDirty())
            assertNotNull(loadedVm.uiState.value.jsonError)

            loadedVm.discardJsonEdits()

            val state = loadedVm.uiState.value
            assertEquals(originalJson, state.rawBracketsJson)
            assertNull(state.jsonError)
            assertNull(state.validationError)
            assertFalse(loadedVm.isDirty())
        }

    @Test
    fun switchTabToBuilder_withEmptyBracketArray_setsJsonErrorAndKeepsRows() =
        runTest(testDispatcher) {
            advanceUntilIdle()
            val originalRows = viewModel.uiState.value.bracketRows
            assertTrue(originalRows.isNotEmpty())

            viewModel.switchTab(1)
            viewModel.onRawBracketsJsonChange("[]")
            assertNotNull(viewModel.uiState.value.jsonError)

            viewModel.switchTab(0)

            val state = viewModel.uiState.value
            assertEquals(0, state.selectedTab)
            assertEquals(originalRows, state.bracketRows)
            assertNotNull(state.jsonError)
            assertEquals(TaxTemplateEditorViewModel.UNSYNCED_JSON_WARNING, state.validationError)
        }

    @Test
    fun onBracketValidationChanged_keysOnRowIdAcrossDeleteShift() = runTest(testDispatcher) {
        advanceUntilIdle()
        viewModel.addBracketRow()
        val initialRows = viewModel.uiState.value.bracketRows
        assertTrue(initialRows.size >= 2)
        val targetRowId = initialRows[1].rowId
        val updatedBracket = initialRows[1].bracket.copy(rate = 33.0)

        viewModel.deleteBracketRow(initialRows[0].rowId)
        viewModel.updateBracketRow(targetRowId, updatedBracket)
        viewModel.onBracketValidationChanged(
            rowId = targetRowId,
            hasInvalidUpTo = true,
            hasInvalidRate = false
        )

        val updated = viewModel.uiState.value.bracketRows
        assertEquals(targetRowId, updated.first().rowId)
        assertEquals(33.0, updated.first().bracket.rate, 0.001)
        assertTrue(updated.first().hasInvalidUpTo)
        assertFalse(updated.first().hasInvalidRate)
    }
}
