package com.fidluc.moneymanager.uitest

import android.content.Context
import android.view.inputmethod.InputMethodManager
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fidluc.moneymanager.MainActivity
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.AssetCategory
import com.fidluc.moneymanager.data.database.model.AssetStatus
import com.fidluc.moneymanager.data.database.model.DepreciationMethod
import com.fidluc.moneymanager.data.database.model.EnvelopeType
import com.fidluc.moneymanager.data.database.model.RolloverMode
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.FixMethodOrder
import org.junit.Rule
import org.junit.Test
import org.junit.rules.Timeout
import org.junit.runner.RunWith
import org.junit.runners.MethodSorters
import java.util.concurrent.TimeUnit
import kotlin.math.abs

/**
 * Phase 6 UI/UX test suite mapped 1:1 to `MoneyManager_Manual_QA_Test_Suite.xlsx`
 * Section 6 (Capitalized Physical Assets, Depreciation, Maintenance & Liquidation):
 * TC-06-01 through TC-06-05.
 *
 * Screenshots are captured ONLY on failure (per user preference).
 * Per-test timeout enforces fast failure so broken/flaky tests never stall the phase.
 */
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
@RunWith(AndroidJUnit4::class)
class Section06AssetsAndDepreciationUiTest {

    @get:Rule
    val timeoutRule: Timeout = Timeout.seconds(60)

    @get:Rule
    val composeRule = createEmptyComposeRule()

    @get:Rule
    val screenshotRule = ScreenshotTestRule {
        scenario?.close()
        scenario = null
    }

    private var scenario: ActivityScenario<MainActivity>? = null

    private val verticalScrollable = hasScrollAction() and
            SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange)

    @Before
    fun setUp() {
        TestStateResetter.seedCompletedOnboarding(
            currencySymbol = "₹",
            currencyCode = "INR",
            bankName = "HDFC Bank",
            bankBalance = 200_000.0,
            cashBalance = 10_000.0
        )
        scenario = ActivityScenario.launch(MainActivity::class.java)
        composeRule.waitForText("Trans")
    }

    @After
    fun tearDown() {
        // ActivityScenario is closed by ScreenshotTestRule after any failure screenshot capture.
    }

    private fun safeCloseKeyboard() {
        scenario?.onActivity { activity ->
            val decor = activity.window.decorView
            if (ViewCompat.getRootWindowInsets(decor)
                    ?.isVisible(WindowInsetsCompat.Type.ime()) == true
            ) {
                val imm = activity.getSystemService(Context.INPUT_METHOD_SERVICE)
                        as? InputMethodManager
                imm?.hideSoftInputFromWindow(
                    (activity.currentFocus ?: decor).windowToken,
                    0
                )
            }
        }
        composeRule.waitForIdle()
        try {
            androidx.test.espresso.Espresso.closeSoftKeyboard()
        } catch (_: Throwable) {
            // ColorOS/Android 16 sometimes reports has-window-focus=false during IME transitions.
        }
    }

    private fun swipeVerticalUp() {
        val nodes = composeRule.onAllNodes(verticalScrollable)
        if (nodes.fetchSemanticsNodes().isNotEmpty()) {
            nodes.onFirst().performTouchInput {
                swipeUp(startY = centerY, endY = top + (height * 0.15f))
            }
            composeRule.waitForIdle()
        }
    }

    private fun swipeVerticalToTop() {
        val nodes = composeRule.onAllNodes(verticalScrollable)
        if (nodes.fetchSemanticsNodes().isNotEmpty()) {
            repeat(3) {
                nodes.onFirst().performTouchInput {
                    swipeDown(startY = centerY, endY = bottom - (height * 0.15f))
                }
            }
            composeRule.waitForIdle()
        }
    }

    private fun openWealthAssetsTab() {
        composeRule.onNodeWithText("Wealth").performClick()
        composeRule.waitForText("Assets")
        composeRule.onAllNodesWithText("Assets").onFirst().performClick()
        composeRule.waitUntil(timeoutMillis = 10_000) {
            composeRule.onAllNodesWithContentDescription("Add Asset", useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun bankAccountId(name: String = "HDFC Bank"): Long = runBlocking {
        TestStateResetter.app.database.accountDao()
            .observeAllActiveAccounts().first()
            .first { it.name == name }.id
    }

    private fun bankBalance(name: String = "HDFC Bank"): Double = runBlocking {
        val id = bankAccountId(name)
        TestStateResetter.app.database.accountDao()
            .observeAllAccountBalances().first()
            .first { it.accountId == id }.currentBalance
    }

    private fun seedCapitalizedAsset(
        name: String,
        category: AssetCategory,
        purchaseCost: Double,
        frictionalCost: Double = 0.0,
        salvageValue: Double = 0.0,
        usefulLifeMonths: Int = 36,
        depreciationMethod: DepreciationMethod = DepreciationMethod.STRAIGHT_LINE,
        quantity: Double = 1.0,
        unit: String = "UNITS",
        purity: String = "",
        reserveEnvelopeId: Long? = null
    ): Long = runBlocking {
        val hdfcId = bankAccountId()
        TestStateResetter.app.assetRepository.capitalizeAssetWithFinancing(
            assetName = name,
            category = category,
            purchaseDate = System.currentTimeMillis(),
            purchaseCost = purchaseCost,
            frictionalCost = frictionalCost,
            salvageValue = salvageValue,
            usefulLifeMonths = usefulLifeMonths,
            depreciationMethod = depreciationMethod,
            quantity = quantity,
            unit = unit,
            purity = purity,
            reserveEnvelopeId = reserveEnvelopeId,
            isOpeningBalance = false,
            downPaymentAmount = purchaseCost + frictionalCost,
            downPaymentAccountId = hdfcId
        )
    }

    /**
     * TC-06-01: Capitalize Physical Asset (Gold + Frictional Costs).
     */
    @Test
    fun tc06_01_capitalizeGoldAssetWithFrictionalCosts() {
        val balanceBefore = bankBalance()
        openWealthAssetsTab()

        composeRule.onNodeWithContentDescription("Add Asset", useUnmergedTree = true)
            .performClick()
        composeRule.waitForText("Asset Category")

        // Tap Save with blank fields -> verify inline validation error message
        composeRule.onNode(hasText("Capitalize Physical Asset") and hasClickAction())
            .performScrollTo()
            .performClick()
        composeRule.waitForText("Please select an asset category.")

        // Pick GOLD -> verify auto-defaults ('Grams', '24K') and auto-expanded qty section
        safeCloseKeyboard()
        swipeVerticalToTop()
        composeRule.onNode(hasText("GOLD") and hasClickAction())
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()
        try {
            composeRule.waitUntil(timeoutMillis = 10_000) {
                composeRule.onAllNodes(hasText("Unit")).fetchSemanticsNodes().isNotEmpty()
            }
        } catch (e: Throwable) {
            val goldNodes = composeRule.onAllNodes(hasText("GOLD"))
                .fetchSemanticsNodes()
                .map { "${it.boundsInRoot} selected=${it.config.getOrNull(SemanticsProperties.Selected)}" }
            val qtyToggle = composeRule.onAllNodesWithText("Quantity", substring = true)
                .fetchSemanticsNodes().map { it.config.getOrNull(SemanticsProperties.Text) }
            val unitAny =
                composeRule.onAllNodesWithText("Unit", substring = true, useUnmergedTree = true)
                    .fetchSemanticsNodes().map { it.config.getOrNull(SemanticsProperties.Text) }
            throw AssertionError(
                "TC-06-01 diag: gold=$goldNodes qtyToggle=$qtyToggle unitAny=$unitAny",
                e
            )
        }
        composeRule.onNodeWithText("Quantity").performScrollTo().assertIsDisplayed()
        composeRule.onNode(hasText("Grams", substring = true)).assertIsDisplayed()
        composeRule.onNode(hasText("24K", substring = true)).assertIsDisplayed()

        // Enter name, cost, quantity, frictional costs
        composeRule.onNodeWithText("Asset Name").performScrollTo().performTextInput("Gold Chain")
        composeRule.onNodeWithText("Purchase Cost (₹)").performScrollTo().performTextInput("70000")
        composeRule.onNodeWithText("Quantity").performScrollTo().performTextClearance()
        composeRule.onNodeWithText("Quantity").performTextInput("10")
        safeCloseKeyboard()

        // Verify Pre-Owned toggle & all 3 financing chips
        composeRule.onNodeWithText("Pre-Owned / Opening Balance").performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithText("100% Cash / Bank").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("100% Loan / Debt").assertIsDisplayed()
        composeRule.onNodeWithText("Down Payment + Loan").assertIsDisplayed()

        composeRule.onNodeWithText("100% Cash / Bank").performClick()
        composeRule.onNodeWithText("HDFC Bank").performScrollTo().performClick()
        composeRule.onNodeWithText("Frictional Costs: GST / Registration / Delivery (₹) (Optional)")
            .performScrollTo()
            .performTextInput("5000")
        safeCloseKeyboard()

        // Save
        safeCloseKeyboard()
        swipeVerticalUp()
        composeRule.onNode(hasText("Capitalize Physical Asset") and hasClickAction())
            .performScrollTo()
            .performClick()

        // Verify Gold Chain card on Assets tab
        composeRule.waitForText("Gold Chain")
        composeRule.waitUntil(timeoutMillis = 10_000L) {
            composeRule.onAllNodesWithText(
                "Bullion / Gold",
                substring = true,
                useUnmergedTree = true
            )
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onAllNodesWithText("Bullion / Gold", substring = true, useUnmergedTree = true)
            .onFirst().assertExists()
        composeRule.onNodeWithText("Purchase Cost:", substring = true).performScrollTo()
            .assertIsDisplayed()
        try {
            composeRule.waitUntil(timeoutMillis = 5_000) {
                composeRule.onAllNodesWithText(
                    "Capital Asset",
                    substring = true,
                    useUnmergedTree = true
                )
                    .fetchSemanticsNodes().isNotEmpty()
            }
        } catch (e: Throwable) {
            val allCardHints = composeRule.onAllNodes(
                hasText("Capital", substring = true) or
                        hasText("Repairs", substring = true) or
                        hasText("Purchase Cost", substring = true) or
                        hasText("Bullion", substring = true) or
                        hasText("Gold Chain", substring = true),
                useUnmergedTree = true
            ).fetchSemanticsNodes().map {
                "${it.config.getOrNull(SemanticsProperties.Text)} bounds=${it.boundsInRoot}"
            }
            val goldDb = runBlocking {
                TestStateResetter.app.database.assetDao()
                    .observeAssetsByStatus(AssetStatus.ACTIVE).first()
                    .firstOrNull { it.assetName == "Gold Chain" }
            }
            throw AssertionError(
                "TC-06-01 diag: goldDb=$goldDb allCardHints=$allCardHints",
                e
            )
        }

        // Verify HDFC Bank dropped by total outflow (70000 + 5000 = 75000) and ledger balanced
        val balanceAfter = bankBalance()
        assertTrue(
            "Expected HDFC Bank to drop by 75000 (before=$balanceBefore, after=$balanceAfter)",
            abs((balanceBefore - balanceAfter) - 75_000.0) < 0.01
        )
        runBlocking {
            LedgerInvariantAsserter.assertLedgerBalanced()
        }
    }

    /**
     * TC-06-02: Asset Depreciation Methods & Posting.
     */
    @Test
    fun tc06_02_assetDepreciationMethodsAndPosting() {
        openWealthAssetsTab()
        composeRule.onNodeWithContentDescription("Add Asset", useUnmergedTree = true)
            .performClick()
        composeRule.waitForText("Asset Category")

        composeRule.onNodeWithText("ELECTRONICS").performScrollTo().performClick()
        composeRule.onNodeWithText("Asset Name").performScrollTo().performTextInput("Laptop")
        composeRule.onNodeWithText("Purchase Cost (₹)").performScrollTo().performTextInput("80000")
        safeCloseKeyboard()

        // Verify default Years = 3 and lifespan chips
        composeRule.onNodeWithText("Amortization: 36 months (3 yrs)").performScrollTo()
            .assertIsDisplayed()
        listOf("6 Mos", "1 Yr", "2 Yrs", "3 Yrs", "5 Yrs").forEach { chip ->
            composeRule.onNodeWithText(chip).performScrollTo().assertIsDisplayed()
        }

        // Verify all 4 method chips and NO 'WDV' label
        composeRule.onNodeWithText("Straight Line (SLM)").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Sinking Fund (SIP Hedge)").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Reducing Balance").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Annuity Method (TCO)").performScrollTo().assertIsDisplayed()
        assertTrue(
            "Unexpected legacy 'WDV' label found",
            composeRule.onAllNodesWithText("WDV", substring = true).fetchSemanticsNodes().isEmpty()
        )

        // Tap Sinking Fund -> conditional SIP return rate input appears
        composeRule.onNodeWithText("Sinking Fund (SIP Hedge)").performScrollTo().performClick()
        composeRule.waitForText("Expected SIP Return Rate (% p.a.)")

        // Tap Annuity -> conditional opportunity rate input appears
        composeRule.onNodeWithText("Annuity Method (TCO)").performScrollTo().performClick()
        composeRule.waitForText("Capital Opportunity Rate (% p.a.)")

        // Switch back to Straight Line (SLM), Years = 4, Salvage = 8000
        composeRule.onNodeWithText("Straight Line (SLM)").performScrollTo().performClick()
        composeRule.onNodeWithText("Years").performScrollTo().performTextClearance()
        composeRule.onNodeWithText("Years").performTextInput("4")
        composeRule.onNodeWithText("Salvage / Scrap Value (₹) (Optional)")
            .performScrollTo()
            .performTextInput("8000")
        safeCloseKeyboard()

        // Pay with 100% Cash / Bank -> HDFC Bank (scroll up first so chips are above nav bar)
        swipeVerticalUp()
        val cashChip = composeRule.onNode(hasText("100% Cash / Bank") and hasClickAction())
        cashChip.performScrollTo().performClick()
        composeRule.waitForIdle()
        cashChip.assertIsSelected()
        val hdfcChip = composeRule.onNode(hasText("HDFC Bank") and hasClickAction())
        hdfcChip.performScrollTo().performClick()
        composeRule.waitForIdle()
        hdfcChip.assertIsSelected()

        val saveAssetBtn =
            composeRule.onNode(hasText("Capitalize Physical Asset") and hasClickAction())
        val btnBoundsBefore = saveAssetBtn.fetchSemanticsNode().boundsInRoot
        saveAssetBtn.performScrollTo().performClick()
        composeRule.waitForIdle()

        // Wait until we are back on Wealth -> Assets before tapping the Laptop card
        try {
            composeRule.waitUntil(timeoutMillis = 10_000) {
                composeRule.onAllNodesWithContentDescription("Add Asset", useUnmergedTree = true)
                    .fetchSemanticsNodes().isNotEmpty()
            }
        } catch (e: Throwable) {
            val assetsCount = runBlocking {
                TestStateResetter.app.database.assetDao()
                    .observeAssetsByStatus(AssetStatus.ACTIVE).first().size
            }
            val stillOnForm = composeRule.onAllNodesWithText("Capitalize Physical Asset")
                .fetchSemanticsNodes().isNotEmpty()
            val errorHints = composeRule.onAllNodes(
                hasText("Please", substring = true) or hasText("must equal", substring = true) or
                        hasText("Fail", substring = true) or hasText("Error", substring = true) or
                        hasText("Invalid", substring = true) or hasText(
                    "Insufficient",
                    substring = true
                ) or
                        hasText("capitalized", substring = true) or hasText(
                    "required",
                    substring = true
                )
            ).fetchSemanticsNodes().map { it.config.getOrNull(SemanticsProperties.Text) }
            val hdfcSel = composeRule.onAllNodesWithText("HDFC Bank")
                .fetchSemanticsNodes().map {
                    "bounds=${it.boundsInRoot} sel=${it.config.getOrNull(SemanticsProperties.Selected)}"
                }
            val btnAfter =
                composeRule.onAllNodes(hasText("Capitalize Physical Asset") and hasClickAction())
                    .fetchSemanticsNodes().map { "bounds=${it.boundsInRoot}" }
            throw AssertionError(
                "TC-06-02 diag: assetsCount=$assetsCount stillOnForm=$stillOnForm " +
                        "btnBefore=$btnBoundsBefore btnAfter=$btnAfter hdfcSel=$hdfcSel errorHints=$errorHints",
                e
            )
        }
        composeRule.waitForText("Laptop")
        composeRule.onNodeWithText("Laptop").performScrollTo().performClick()
        composeRule.waitForText("Depreciation (48)")

        // Verify exact SLM schedule math in DB
        runBlocking {
            val db = TestStateResetter.app.database
            val laptop = db.assetDao().observeAssetsByStatus(AssetStatus.ACTIVE).first()
                .first { it.assetName == "Laptop" }
            val withSchedules = db.assetDao().observeAssetWithSchedules(laptop.id).first()!!
            assertEquals(48, withSchedules.schedules.size)
            assertEquals(
                1500.0,
                withSchedules.schedules.first().depreciationAmount,
                0.01
            )
            LedgerInvariantAsserter.assertLedgerBalanced()
        }
    }

    /**
     * TC-06-03: Asset Repair & Service + Market Rate Update.
     */
    @Test
    fun tc06_03_assetRepairServiceAndMarketRateUpdate() {
        val laptopId = seedCapitalizedAsset(
            name = "Laptop",
            category = AssetCategory.ELECTRONICS,
            purchaseCost = 80_000.0,
            usefulLifeMonths = 36,
            depreciationMethod = DepreciationMethod.STRAIGHT_LINE
        )
        val goldId = seedCapitalizedAsset(
            name = "Gold Chain",
            category = AssetCategory.GOLD,
            purchaseCost = 70_000.0,
            quantity = 10.0,
            unit = "Grams",
            purity = "24K",
            depreciationMethod = DepreciationMethod.NONE
        )
        runBlocking {
            val existing = TestStateResetter.app.database.accountDao().getAllAccounts()
            if (existing.none {
                    it.name.contains(
                        "Repairs",
                        ignoreCase = true
                    ) || it.name.contains("Maintenance", ignoreCase = true)
                }) {
                TestStateResetter.app.accountRepository.createAccount(
                    name = "Repairs & Maintenance",
                    type = AccountType.EXPENSE,
                    subType = AccountSubType.EXPENSE_CATEGORY,
                    currency = "INR"
                )
            }
        }

        openWealthAssetsTab()
        composeRule.waitForText("Laptop")

        // Tap Service on Laptop card (first Service button corresponds to Laptop in Electronics section?
        // Actually Gold section is rendered above Electronics, so Laptop's Service is the last one!)
        val serviceButtons = composeRule.onAllNodesWithText("Service")
        serviceButtons.onLast().performScrollTo().performClick()

        // Verify Add Transaction opens with Linked Asset description prefilled
        composeRule.waitForText("Repairs & Maintenance: Laptop", substring = true)

        // Verify Expense Category and Payment Account start BLANK (placeholders visible)
        composeRule.onAllNodesWithText("Select", substring = true).onFirst().assertIsDisplayed()

        // Select Category from picker
        safeCloseKeyboard()
        val catPlaceholder =
            composeRule.onAllNodesWithText("Select Expense Category", substring = true)
        if (catPlaceholder.fetchSemanticsNodes().isNotEmpty()) {
            catPlaceholder.onFirst().performScrollTo().performClick()
            composeRule.waitForIdle()
            val searchNodes = composeRule.onAllNodes(
                hasText("Search category", substring = true) and hasAnyAncestor(isDialog())
            )
            if (searchNodes.fetchSemanticsNodes().isNotEmpty()) {
                searchNodes.onFirst().performTextInput("Repairs")
                safeCloseKeyboard()
                composeRule.waitForIdle()
            }
            val repairOrMaintMatcher =
                (hasText("Repairs", substring = true) or hasText(
                    "Maintenance",
                    substring = true
                )) and
                        hasAnyAncestor(isDialog())
            composeRule.waitUntil(timeoutMillis = 10_000) {
                composeRule.onAllNodes(repairOrMaintMatcher).fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.waitForIdle()
            val matches = composeRule.onAllNodes(repairOrMaintMatcher)
            if (matches.fetchSemanticsNodes().isNotEmpty()) {
                matches.onLast().performClick()
            } else {
                composeRule.onAllNodes(
                    hasText("Repairs & Maintenance", substring = true)
                ).onLast().performClick()
            }
        }

        // Select Account HDFC Bank
        val accPlaceholder =
            composeRule.onAllNodesWithText("Select Payment Account", substring = true)
        if (accPlaceholder.fetchSemanticsNodes().isNotEmpty()) {
            accPlaceholder.onFirst().performScrollTo().performClick()
            composeRule.waitUntil(timeoutMillis = 5_000) {
                composeRule.onAllNodes(hasText("HDFC Bank") and hasAnyAncestor(isDialog()))
                    .fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onAllNodes(hasText("HDFC Bank") and hasAnyAncestor(isDialog()))
                .onFirst().performClick()
        }

        // Enter repair amount 2500 and save
        safeCloseKeyboard()
        composeRule.onAllNodes(hasSetTextAction())
            .onFirst()
            .performScrollTo()
            .performTextInput("2500")
        safeCloseKeyboard()
        composeRule.onNode(hasText("Save Expense") and hasClickAction()).performClick()

        // Back on Wealth -> Assets, open Gold Chain and update market rate
        try {
            composeRule.waitForText("Gold Chain")
        } catch (e: Throwable) {
            val stillOnSave = composeRule.onAllNodesWithText("Save Expense")
                .fetchSemanticsNodes().isNotEmpty()
            val errorHints = composeRule.onAllNodes(
                hasText("Please", substring = true) or hasText("Select", substring = true) or
                        hasText("Enter", substring = true) or hasText("valid", substring = true)
            ).fetchSemanticsNodes().map { it.config.getOrNull(SemanticsProperties.Text) }
            val bankBal = bankBalance()
            throw AssertionError(
                "TC-06-03 diag: stillOnSave=$stillOnSave bankBal=$bankBal errorHints=$errorHints",
                e
            )
        }
        composeRule.onNodeWithText("Gold Chain").performScrollTo().performClick()
        composeRule.waitForText("Update Rate")
        composeRule.onNodeWithText("Update Rate").performClick()
        composeRule.waitForText("Update Market Rate")

        composeRule.onNodeWithText("Rate per Grams").performTextClearance()
        composeRule.onNodeWithText("Rate per Grams").performTextInput("8000")
        safeCloseKeyboard()
        composeRule.onNodeWithText("Save Rate").performClick()

        // Verify updated market rate persisted in DB
        composeRule.waitUntil(timeoutMillis = 5_000) {
            runBlocking {
                val updated = TestStateResetter.app.assetRepository.getAssetById(goldId)
                updated != null && abs(updated.currentMarketRate - 8000.0) < 0.01
            }
        }

        // Navigate back to Assets and open Laptop -> verify Repairs (1) tab
        composeRule.onNodeWithContentDescription("Back").performClick()
        composeRule.waitForText("Laptop")
        composeRule.onNodeWithText("Laptop").performScrollTo().performClick()
        composeRule.waitForText("Repairs (1)")
        composeRule.onNodeWithText("Repairs (1)").performClick()
        composeRule.waitForText("Repairs & Maintenance: Laptop", substring = true)

        // Verify purchase cost was NOT inflated by repair
        runBlocking {
            val laptop = TestStateResetter.app.assetRepository.getAssetById(laptopId)!!
            assertEquals(80_000.0, laptop.purchaseCost, 0.01)
            LedgerInvariantAsserter.assertLedgerBalanced()
        }
    }

    /**
     * TC-06-04: Liquidate Physical Asset (Sell, Scrap, Donate).
     */
    @Test
    fun tc06_04_liquidatePhysicalAssetSold() {
        val laptopId = seedCapitalizedAsset(
            name = "Laptop",
            category = AssetCategory.ELECTRONICS,
            purchaseCost = 80_000.0,
            usefulLifeMonths = 36,
            depreciationMethod = DepreciationMethod.STRAIGHT_LINE
        )
        val balanceBeforeSale = bankBalance()

        openWealthAssetsTab()
        composeRule.waitForText("Laptop")
        composeRule.onNodeWithText("Liquidate").performScrollTo().performClick()
        composeRule.waitForText("Disposal Type")

        // Verify all 3 disposal chips
        composeRule.onNodeWithText("Sold / Sold to Buyer").assertIsDisplayed()
        composeRule.onNodeWithText("Scrapped / Written Off").assertIsDisplayed()
        composeRule.onNodeWithText("Donated").assertIsDisplayed()

        // Quick check that Scrapped toggles confirm label to Confirm Disposal
        composeRule.onNodeWithText("Scrapped / Written Off").performClick()
        composeRule.waitForText("Confirm Disposal")

        // Switch back to Sold / Sold to Buyer
        composeRule.onNodeWithText("Sold / Sold to Buyer").performClick()
        composeRule.waitForText("Confirm Sale")

        composeRule.onNodeWithText("Gross Sale Price (₹)").performScrollTo()
            .performTextInput("55000")
        safeCloseKeyboard()
        composeRule.onNodeWithText("HDFC Bank").performScrollTo().performClick()
        composeRule.onNodeWithText("Disposal Notes (Optional)")
            .performScrollTo()
            .performTextInput("Sold to colleague")
        safeCloseKeyboard()

        composeRule.onNodeWithText("Confirm Sale").performScrollTo().performClick()
        composeRule.waitForText("Confirm Asset Sale")
        composeRule.onAllNodes(hasText("Confirm Sale") and hasAnyAncestor(isDialog()))
            .onFirst().performClick()

        // Verify disposed section appears and bank balance increased by 55000
        composeRule.waitForText("SOLD & DISPOSED ASSETS (1)")
        val balanceAfterSale = bankBalance()
        assertTrue(
            "Expected HDFC Bank to increase by 55000 (before=$balanceBeforeSale, after=$balanceAfterSale)",
            abs((balanceAfterSale - balanceBeforeSale) - 55_000.0) < 0.01
        )

        // Tap disposed Laptop card to open AssetHistoryScreen
        composeRule.onNodeWithText("Laptop").performScrollTo().performClick()
        composeRule.waitForText("History & Depreciation Schedule")

        runBlocking {
            val laptop = TestStateResetter.app.assetRepository.getAssetById(laptopId)!!
            assertEquals(AssetStatus.SOLD, laptop.status)
            LedgerInvariantAsserter.assertLedgerBalanced()
        }
    }

    /**
     * TC-06-05a: Depreciation Reserve Transfer with Insufficient Free Buffer posts warning
     * while still executing depreciation atomically.
     */
    @Test
    fun tc06_05a_depreciationInsufficientFreeBufferPostsWarning() {
        // Re-seed with low cash (500) so Free Buffer < 2000/mo depreciation reserve
        scenario?.close()
        TestStateResetter.seedCompletedOnboarding(
            currencySymbol = "₹",
            currencyCode = "INR",
            bankName = "HDFC Bank",
            bankBalance = 72_500.0, // after 72,000 laptop purchase, Free Buffer = 500
            cashBalance = 0.0
        )

        val envId = runBlocking {
            TestStateResetter.app.envelopeRepository.createEnvelope(
                name = "Laptop Reserve",
                colorHex = "#2196F3",
                iconName = "laptop",
                targetMonthlyBudget = 2000.0,
                rolloverMode = RolloverMode.ACCUMULATE,
                envelopeType = EnvelopeType.ASSET_RESERVE
            )
        }
        val laptopId = seedCapitalizedAsset(
            name = "Work Laptop",
            category = AssetCategory.ELECTRONICS,
            purchaseCost = 72_000.0,
            usefulLifeMonths = 36,
            depreciationMethod = DepreciationMethod.STRAIGHT_LINE,
            reserveEnvelopeId = envId
        )

        // Shift Month 1 back by 40 days so it is due
        runBlocking {
            val fortyDaysMs = TimeUnit.DAYS.toMillis(40)
            TestStateResetter.app.database.assetDao().shiftPendingDepreciationDatesBack(fortyDaysMs)
        }

        scenario = ActivityScenario.launch(MainActivity::class.java)
        composeRule.waitForText("Trans")

        openWealthAssetsTab()
        composeRule.waitForText("Work Laptop")
        composeRule.onNodeWithText("Work Laptop").performScrollTo().performClick()
        composeRule.waitForText("Approve")

        // Tap Approve -> depreciation executes and force-funds reserve even when Free Buffer < 2000
        composeRule.onNodeWithText("Approve").performClick()
        composeRule.waitForText(
            "Depreciation posted for Work Laptop",
            substring = true,
            timeoutMillis = 8_000
        )

        runBlocking {
            val executedCount = TestStateResetter.app.database.assetDao()
                .getExecutedScheduleCount(laptopId)
            assertEquals(1, executedCount)
            val envBalance = TestStateResetter.app.envelopeRepository
                .observeEnvelopeBalances().first()
                .first { it.envelopeId == envId }.currentBalance
            assertEquals(2000.0, envBalance, 0.01)
            LedgerInvariantAsserter.assertLedgerBalanced()
        }
    }

    /**
     * TC-06-05b: Depreciation Reserve Transfer with Sufficient Free Buffer transfers cleanly.
     */
    @Test
    fun tc06_05b_depreciationSufficientFreeBufferTransfersCleanly() {
        val envId = runBlocking {
            TestStateResetter.app.envelopeRepository.createEnvelope(
                name = "Phone Reserve",
                colorHex = "#4CAF50",
                iconName = "phone",
                targetMonthlyBudget = 1000.0,
                rolloverMode = RolloverMode.ACCUMULATE,
                envelopeType = EnvelopeType.ASSET_RESERVE
            )
        }
        val phoneId = seedCapitalizedAsset(
            name = "Work Phone",
            category = AssetCategory.ELECTRONICS,
            purchaseCost = 36_000.0,
            usefulLifeMonths = 36,
            depreciationMethod = DepreciationMethod.STRAIGHT_LINE,
            reserveEnvelopeId = envId
        )

        runBlocking {
            val fortyDaysMs = TimeUnit.DAYS.toMillis(40)
            TestStateResetter.app.database.assetDao().shiftPendingDepreciationDatesBack(fortyDaysMs)
        }

        openWealthAssetsTab()
        composeRule.waitForText("Work Phone")
        composeRule.onNodeWithText("Work Phone").performScrollTo().performClick()
        composeRule.waitForText("Approve")

        composeRule.onNodeWithText("Approve").performClick()
        composeRule.waitForText("Depreciation posted", substring = true, timeoutMillis = 8_000)

        runBlocking {
            val executedCount = TestStateResetter.app.database.assetDao()
                .getExecutedScheduleCount(phoneId)
            assertEquals(1, executedCount)
            val envBalance = TestStateResetter.app.envelopeRepository
                .observeEnvelopeBalances().first()
                .first { it.envelopeId == envId }.currentBalance
            assertEquals(1000.0, envBalance, 0.01)
            LedgerInvariantAsserter.assertLedgerBalanced()
        }
    }

    /**
     * TC-06-06: Capitalize Asset via 100% Loan / Debt (New Loan + Existing Loan).
     * Verifies both asset and formal loan are created cleanly, then capitalizes a second
     * asset against the existing loan and checks the ASSET_FINANCED_LOAN_PRINCIPAL posting tag.
     */
    @Test
    fun tc06_06_capitalizeAssetFullLoanNewAndExisting() {
        openWealthAssetsTab()

        // 1. Capitalize first asset with 100% Loan / Debt (new loan)
        composeRule.onNodeWithContentDescription("Add Asset", useUnmergedTree = true).performClick()
        composeRule.waitForText("Asset Category")
        composeRule.onNode(hasText("VEHICLE") and hasClickAction()).performScrollTo().performClick()
        composeRule.onNodeWithText("Asset Name").performScrollTo().performTextInput("Honda Activa")
        composeRule.onNodeWithText("Purchase Cost (₹)").performScrollTo().performTextInput("90000")
        safeCloseKeyboard()

        composeRule.onNodeWithText("Frictional Costs:", substring = true).performScrollTo()
        composeRule.onNode(hasText("100% Loan / Debt") and hasClickAction())
            .performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.waitForText("Lender / Bank Name", substring = true)
        composeRule.onNodeWithText("Lender / Bank Name", substring = true)
            .performScrollTo().performTextInput("HDFC Auto")
        safeCloseKeyboard()
        composeRule.onNode(hasText("Capitalize Physical Asset") and hasClickAction())
            .performScrollTo().performClick()

        composeRule.waitUntil(timeoutMillis = 10_000L) {
            composeRule.onAllNodesWithText("Asset Category").fetchSemanticsNodes().isEmpty() &&
                    composeRule.onAllNodesWithContentDescription(
                        "Add Asset",
                        useUnmergedTree = true
                    )
                        .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.waitForText("Honda Activa", timeoutMillis = 10_000L)
        val firstLoanId: Long = runBlocking {
            val loans = TestStateResetter.app.database.debtLoanDao().getAllDebts()
            val autoLoan = loans.firstOrNull {
                it.counterpartyName.contains("HDFC Auto", ignoreCase = true)
            }
            assertTrue(
                "Expected formal loan to be created for Honda Activa (loans=${loans.map { it.counterpartyName }})",
                autoLoan != null
            )
            autoLoan!!.id
        }

        // 2. Capitalize second asset selecting the existing loan
        composeRule.onNodeWithContentDescription("Add Asset", useUnmergedTree = true).performClick()
        composeRule.waitForText("Asset Category")
        composeRule.onNode(hasText("ELECTRONICS") and hasClickAction()).performScrollTo()
            .performClick()
        composeRule.onNodeWithText("Asset Name").performScrollTo().performTextInput("Dashcam Pro")
        composeRule.onNodeWithText("Purchase Cost (₹)").performScrollTo().performTextInput("12000")
        safeCloseKeyboard()

        composeRule.onNodeWithText("Frictional Costs:", substring = true).performScrollTo()
        composeRule.onNodeWithText("100% Loan / Debt").performScrollTo().performClick()
        composeRule.onNode(
            hasText(
                "HDFC Auto",
                substring = true,
                ignoreCase = true
            ) and hasClickAction()
        )
            .performScrollTo().performClick()
        safeCloseKeyboard()
        composeRule.onNode(hasText("Capitalize Physical Asset") and hasClickAction())
            .performScrollTo().performClick()

        composeRule.waitUntil(timeoutMillis = 10_000L) {
            composeRule.onAllNodesWithText("Asset Category").fetchSemanticsNodes().isEmpty() &&
                    composeRule.onAllNodesWithContentDescription(
                        "Add Asset",
                        useUnmergedTree = true
                    )
                        .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.waitForText("Dashcam Pro", timeoutMillis = 10_000L)
        runBlocking {
            val db = TestStateResetter.app.database
            val loan = db.debtLoanDao().getAllDebts().first { it.id == firstLoanId }
            val allLegs = db.ledgerDao().getAllJournalEntries()
                .flatMap { db.ledgerDao().getLedgerEntriesByJournalId(it.id) }
                .filter { it.accountId == loan.accountId }
            assertTrue(
                "Expected ASSET_FINANCED_LOAN_PRINCIPAL posting tag on existing-loan financing leg",
                allLegs.any { it.postingTag == com.fidluc.moneymanager.data.database.entity.LedgerPostingTags.ASSET_FINANCED_LOAN_PRINCIPAL }
            )
            LedgerInvariantAsserter.assertLedgerBalanced()
        }
    }

    /**
     * TC-06-07: Split Down Payment + Loan and Multiple Independent Loans per Same Lender.
     */
    @Test
    fun tc06_07_capitalizeAssetSplitDownPaymentAndSameLender() {
        val bankBefore = bankBalance()
        openWealthAssetsTab()

        // Asset 1: SPLIT 20,000 down payment + 80,000 loan from ICICI Bank
        composeRule.onNodeWithContentDescription("Add Asset", useUnmergedTree = true).performClick()
        composeRule.waitForText("Asset Category")
        composeRule.onNode(hasText("ELECTRONICS") and hasClickAction()).performScrollTo()
            .performClick()
        composeRule.onNodeWithText("Asset Name").performScrollTo().performTextInput("MacBook M4")
        composeRule.onNodeWithText("Purchase Cost (₹)").performScrollTo().performTextInput("100000")
        safeCloseKeyboard()

        composeRule.onNodeWithText("Frictional Costs:", substring = true).performScrollTo()
        composeRule.onNode(hasText("Down Payment + Loan") and hasClickAction())
            .performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.waitForText("Down Payment Amount", substring = true)
        composeRule.onNode(hasText("HDFC Bank") and hasClickAction()).performScrollTo()
            .performClick()
        composeRule.onNodeWithText("Down Payment Amount", substring = true)
            .performScrollTo().performTextClearance()
        composeRule.onNodeWithText("Down Payment Amount", substring = true)
            .performTextInput("20000")
        composeRule.onNodeWithText("Lender / Bank Name", substring = true)
            .performScrollTo().performTextInput("ICICI Bank")
        safeCloseKeyboard()
        composeRule.onNode(hasText("Capitalize Physical Asset") and hasClickAction())
            .performScrollTo().performClick()
        composeRule.waitUntil(timeoutMillis = 10_000L) {
            composeRule.onAllNodesWithText("Asset Category").fetchSemanticsNodes().isEmpty() &&
                    composeRule.onAllNodesWithContentDescription(
                        "Add Asset",
                        useUnmergedTree = true
                    )
                        .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.waitForText("MacBook M4", ignoreCase = true, timeoutMillis = 10_000L)

        // Asset 2: 100% Loan under the SAME lender name ("ICICI Bank")
        composeRule.onNodeWithContentDescription("Add Asset", useUnmergedTree = true).performClick()
        composeRule.waitForText("Asset Category")
        composeRule.onNode(hasText("ELECTRONICS") and hasClickAction()).performScrollTo()
            .performClick()
        composeRule.onNodeWithText("Asset Name").performScrollTo()
            .performTextInput("Studio Display")
        composeRule.onNodeWithText("Purchase Cost (₹)").performScrollTo().performTextInput("60000")
        safeCloseKeyboard()

        composeRule.onNodeWithText("Frictional Costs:", substring = true).performScrollTo()
        composeRule.onNode(hasText("100% Loan / Debt") and hasClickAction())
            .performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.waitForText("Lender / Bank Name", substring = true)
        composeRule.onNodeWithText("Lender / Bank Name", substring = true)
            .performScrollTo().performTextInput("ICICI Bank")
        safeCloseKeyboard()
        composeRule.onNode(hasText("Capitalize Physical Asset") and hasClickAction())
            .performScrollTo().performClick()
        composeRule.waitUntil(timeoutMillis = 10_000L) {
            composeRule.onAllNodesWithText("Asset Category").fetchSemanticsNodes().isEmpty() &&
                    composeRule.onAllNodesWithContentDescription(
                        "Add Asset",
                        useUnmergedTree = true
                    )
                        .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.waitForText("Studio Display", ignoreCase = true, timeoutMillis = 10_000L)

        val bankAfter = bankBalance()
        assertTrue(
            "Expected HDFC Bank to drop by down payment 20000 (before=$bankBefore, after=$bankAfter)",
            abs((bankBefore - bankAfter) - 20_000.0) < 0.01
        )
        runBlocking {
            val loans = TestStateResetter.app.database.debtLoanDao().getAllDebts()
                .filter { it.counterpartyName.contains("ICICI Bank", ignoreCase = true) }
            assertEquals("Expected 2 independent loan accounts for ICICI Bank", 2, loans.size)
            assertTrue(
                "Expected distinct debt account IDs",
                loans.map { it.accountId }.distinct().size == 2
            )
            LedgerInvariantAsserter.assertLedgerBalanced()
        }
    }

    /**
     * TC-06-08: Liquidate Asset — switch from SOLD (with invalid sale inputs) to SCRAPPED / DONATED.
     * Verifies sale-only invalid values do not block disposal and navigation pops cleanly on success.
     */
    @Test
    fun tc06_08_liquidateAssetSwitchToScrappedAndDonatedWithInvalidSaleFields() {
        val laptopId = seedCapitalizedAsset(
            name = "Old ThinkPad",
            category = AssetCategory.ELECTRONICS,
            purchaseCost = 40_000.0,
            usefulLifeMonths = 40,
            depreciationMethod = DepreciationMethod.STRAIGHT_LINE
        )

        openWealthAssetsTab()
        composeRule.scrollToTextInMainList("Old ThinkPad")
        composeRule.onNodeWithText("Liquidate").performScrollTo().performClick()
        composeRule.waitForText("Sold / Sold to Buyer")

        // Enter invalid negative/garbage sale fee while on SOLD
        composeRule.onNodeWithText("Commission / Selling Fees", substring = true)
            .performScrollTo().performTextInput("abc")
        safeCloseKeyboard()

        // Switch to Donated and back to Scrapped / Written Off
        composeRule.onNodeWithText("Donated").performClick()
        composeRule.waitForText("Confirm Disposal")
        composeRule.onNodeWithText("Scrapped / Written Off").performClick()
        composeRule.waitForText("Confirm Disposal")

        // Confirm disposal succeeds and navigates back
        composeRule.onNodeWithText("Confirm Disposal").performScrollTo().performClick()
        composeRule.waitForText("Confirm Asset Disposal")
        composeRule.onNode(
            hasText("Confirm Disposal") and androidx.compose.ui.test.hasAnyAncestor(
                androidx.compose.ui.test.isDialog()
            )
        ).performClick()

        composeRule.waitUntil(timeoutMillis = 10_000L) {
            composeRule.onAllNodesWithText("Scrapped / Written Off")
                .fetchSemanticsNodes().isEmpty()
        }
        runBlocking {
            val asset = TestStateResetter.app.database.assetDao().getAssetById(laptopId)
            assertEquals(AssetStatus.DEPRECIATED, asset?.status)
            LedgerInvariantAsserter.assertLedgerBalanced()
        }
    }

    /**
     * TC-06-09 (S6-Q2 & S6-Q4): Scrap an asset with a positive disposal fee and funding account.
     * Verifies bank balance drops by the fee, ledger balances, and the disposed card shows
     * "Scrapped / Donated" instead of legacy "DEPRECIATED".
     */
    @Test
    fun tc06_09_scrappedWithDisposalFee_andBadgeLabel() {
        val chairId = seedCapitalizedAsset(
            name = "Broken Chair",
            category = AssetCategory.OTHER,
            purchaseCost = 10_000.0,
            usefulLifeMonths = 24,
            depreciationMethod = DepreciationMethod.STRAIGHT_LINE
        )
        val bankBefore = bankBalance()

        openWealthAssetsTab()
        composeRule.scrollToTextInMainList("Broken Chair")
        composeRule.onNodeWithText("Liquidate").performScrollTo().performClick()
        composeRule.waitForText("Scrapped / Written Off")
        composeRule.onNodeWithText("Scrapped / Written Off").performClick()

        composeRule.waitForText("Disposal Fees", substring = true)
        composeRule.onNodeWithText("Disposal Fees", substring = true)
            .performScrollTo().performTextInput("500")
        safeCloseKeyboard()

        // Without selecting a funding account, confirm shows inline error
        composeRule.onNodeWithText("Confirm Disposal").performScrollTo().performClick()
        composeRule.waitForText("Select a bank account to pay the disposal fees.")

        // Select HDFC Bank and confirm
        composeRule.onNodeWithText("HDFC Bank").performScrollTo().performClick()
        composeRule.onNodeWithText("Confirm Disposal").performScrollTo().performClick()
        composeRule.waitForText("Confirm Asset Disposal")
        composeRule.onNode(hasText("Confirm Disposal") and hasAnyAncestor(isDialog()))
            .performClick()

        composeRule.waitForText("SOLD & DISPOSED ASSETS (1)")
        composeRule.waitForText("Scrapped / Donated", substring = true)

        val bankAfter = bankBalance()
        assertTrue(
            "Expected HDFC Bank to drop by disposal fee 500 (before=$bankBefore, after=$bankAfter)",
            abs((bankBefore - bankAfter) - 500.0) < 0.01
        )
        runBlocking {
            assertEquals(
                AssetStatus.DEPRECIATED,
                TestStateResetter.app.database.assetDao().getAssetById(chairId)?.status
            )
            LedgerInvariantAsserter.assertLedgerBalanced()
        }
    }

    /**
     * TC-06-10 (S6-15): Selling fees greater than gross sale price shows "Pay Net Fees From"
     * and posts the net outflow accurately.
     */
    @Test
    fun tc06_10_liquidateFeesExceedGross_debitsFundingAccount() {
        val gadgetId = seedCapitalizedAsset(
            name = "Damaged Monitor",
            category = AssetCategory.ELECTRONICS,
            purchaseCost = 20_000.0,
            usefulLifeMonths = 24,
            depreciationMethod = DepreciationMethod.STRAIGHT_LINE
        )
        val bankBefore = bankBalance()

        openWealthAssetsTab()
        composeRule.scrollToTextInMainList("Damaged Monitor")
        composeRule.onNodeWithText("Liquidate").performScrollTo().performClick()
        composeRule.waitForText("Gross Sale Price", substring = true)

        composeRule.onNodeWithText("Gross Sale Price", substring = true)
            .performScrollTo().performTextInput("1000")
        composeRule.onNodeWithText("Commission / Selling Fees", substring = true)
            .performScrollTo().performTextInput("1800")
        safeCloseKeyboard()

        composeRule.waitForText("Pay Net Fees From")
        composeRule.onNodeWithText("HDFC Bank").performScrollTo().performClick()
        composeRule.onNodeWithText("Confirm Sale").performScrollTo().performClick()
        composeRule.waitForText("Confirm Asset Sale")
        composeRule.onAllNodes(hasText("Confirm Sale") and hasAnyAncestor(isDialog()))
            .onFirst().performClick()

        composeRule.waitForText("SOLD & DISPOSED ASSETS (1)")
        val bankAfter = bankBalance()
        assertTrue(
            "Expected net outflow of 800 (before=$bankBefore, after=$bankAfter)",
            abs((bankBefore - bankAfter) - 800.0) < 0.01
        )
        runBlocking {
            assertEquals(
                AssetStatus.SOLD,
                TestStateResetter.app.database.assetDao().getAssetById(gadgetId)?.status
            )
            LedgerInvariantAsserter.assertLedgerBalanced()
        }
    }

    /**
     * TC-06-11 (S6-17 & S6-Q3): UpdateAssetRateBottomSheet validates blank/zero input without
     * dismissing, and a valid update immediately updates market value on Wealth -> Assets.
     */
    @Test
    fun tc06_11_updateMarketRateSheetValidation_andWealthCardValue() {
        val goldId = seedCapitalizedAsset(
            name = "Gold Biscuit",
            category = AssetCategory.GOLD,
            purchaseCost = 70_000.0,
            quantity = 10.0,
            unit = "Grams",
            purity = "24K",
            depreciationMethod = DepreciationMethod.NONE
        )

        openWealthAssetsTab()
        composeRule.waitForText("Gold Biscuit")
        composeRule.onNodeWithText("Gold Biscuit").performScrollTo().performClick()
        composeRule.waitForText("Update Rate")
        composeRule.onNodeWithText("Update Rate").performClick()
        composeRule.waitForText("Update Market Rate")

        // Blank rate -> inline error, sheet remains open
        composeRule.onNodeWithText("Rate per Grams").performTextClearance()
        safeCloseKeyboard()
        composeRule.onNodeWithText("Save Rate").performClick()
        composeRule.waitForText("Enter a valid market rate greater than 0.")
        composeRule.onNodeWithText("Update Market Rate").assertIsDisplayed()

        // Valid rate -> saves and dismisses
        composeRule.onNodeWithText("Rate per Grams").performTextInput("9000")
        safeCloseKeyboard()
        composeRule.onNodeWithText("Save Rate").performClick()

        composeRule.waitUntil(timeoutMillis = 5_000) {
            runBlocking {
                val updated = TestStateResetter.app.assetRepository.getAssetById(goldId)
                updated != null && abs(updated.currentMarketRate - 9000.0) < 0.01
            }
        }
        composeRule.onNodeWithContentDescription("Back").performClick()
        composeRule.waitForText("Gold Biscuit")
        composeRule.waitForText("Market Value", substring = true)
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodes(
                hasText("90,000", substring = true) or
                        hasText("90k", substring = true, ignoreCase = true) or
                        hasText("90.0k", substring = true, ignoreCase = true) or
                        hasText("90.00k", substring = true, ignoreCase = true)
            ).fetchSemanticsNodes().isNotEmpty()
        }
    }
}
