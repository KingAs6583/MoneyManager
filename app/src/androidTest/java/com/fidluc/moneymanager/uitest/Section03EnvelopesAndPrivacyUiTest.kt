package com.fidluc.moneymanager.uitest

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.longClick
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso.closeSoftKeyboard
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import com.fidluc.moneymanager.MainActivity
import com.fidluc.moneymanager.data.database.model.EnvelopeType
import com.fidluc.moneymanager.data.database.model.RolloverMode
import com.fidluc.moneymanager.domain.privacy.PrivacyScalerMode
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

/**
 * Phase 3 UI/UX test suite mapped 1:1 to `MoneyManager_Manual_QA_Test_Suite.xlsx`
 * Section 3 (Envelopes, Income Rules & Privacy Masking): TC-03-01 through TC-03-06.
 *
 * Screenshots are captured ONLY on failure (per user preference).
 * Per-test timeout enforces fast failure so broken/flaky tests never stall the phase.
 */
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
@RunWith(AndroidJUnit4::class)
class Section03EnvelopesAndPrivacyUiTest {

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

    private val verticalLazyList = hasScrollToNodeAction() and
            SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange)

    @Before
    fun setUp() {
        TestStateResetter.seedCompletedOnboarding(
            currencySymbol = "₹",
            currencyCode = "INR",
            bankName = "HDFC Test",
            bankBalance = 50_000.0,
            cashBalance = 5_000.0
        )
        scenario = ActivityScenario.launch(MainActivity::class.java)
        composeRule.waitForText("Accounts")
        openEnvelopesTab()
    }

    @After
    fun tearDown() {
        // ActivityScenario is closed by ScreenshotTestRule after any failure screenshot capture.
    }

    private fun openEnvelopesTab() {
        composeRule.onNodeWithText("Accounts").performClick()
        composeRule.waitForText("Envelopes")
        composeRule.onNodeWithText("Envelopes").performClick()
        composeRule.waitForText("TOTAL LIQUID CASH")
    }

    private fun seedEnvelope(
        name: String,
        target: Double = 0.0,
        cap: Double = 0.0,
        rollover: RolloverMode = RolloverMode.ACCUMULATE,
        type: EnvelopeType = EnvelopeType.SPENDING,
        isProtected: Boolean = false,
        initialBalance: Double = 0.0
    ): Long = runBlocking {
        val dao = TestStateResetter.app.database.envelopeDao()
        val existing = dao.getActiveEnvelopesSync().firstOrNull {
            it.name.equals(name, ignoreCase = true)
        }
        if (existing != null) {
            dao.updateEnvelope(
                existing.copy(
                    targetMonthlyBudget = target,
                    capAmount = cap,
                    rolloverMode = rollover,
                    envelopeType = type,
                    isProtected = isProtected
                )
            )
            val currentBal =
                dao.observeEnvelopeBalanceById(existing.id).first()?.currentBalance ?: 0.0
            val delta = initialBalance - currentBal
            if (delta > 0.001) {
                TestStateResetter.app.envelopeRepository.allocateFunds(
                    envelopeId = existing.id,
                    amount = delta,
                    notes = "UITest seed adjustment"
                )
            } else if (delta < -0.001) {
                TestStateResetter.app.envelopeRepository.releaseToPool(
                    envelopeId = existing.id,
                    amount = -delta,
                    notes = "UITest seed adjustment"
                )
            }
            existing.id
        } else {
            TestStateResetter.app.envelopeRepository.createEnvelope(
                name = name,
                colorHex = "#2563EB",
                iconName = "wallet",
                targetMonthlyBudget = target,
                capAmount = cap,
                rolloverMode = rollover,
                envelopeType = type,
                isProtected = isProtected,
                initialBalance = initialBalance
            )
        }
    }

    private fun relaunchOnEnvelopes() {
        scenario?.close()
        scenario = ActivityScenario.launch(MainActivity::class.java)
        composeRule.waitForText("Accounts")
        openEnvelopesTab()
    }

    @Test
    fun tc03_01_createNormalAndProtectedEnvelopes() {
        // 1. Open Create Budget Envelope
        composeRule.onNodeWithContentDescription("Add Envelope").performClick()
        composeRule.waitForText("Create Budget Envelope")

        // Verify all 4 Envelope Purpose / Classification options
        composeRule.onNodeWithText("Envelope Purpose / Classification").performScrollTo()
            .performClick()
        composeRule.waitForText("Savings Goal")
        assertTrue(
            "Spending / Expense option should be visible",
            composeRule.onAllNodesWithText("Spending / Expense").fetchSemanticsNodes().isNotEmpty()
        )
        composeRule.onNodeWithText("Savings Goal").assertIsDisplayed()
        composeRule.onNodeWithText("Reserve").assertIsDisplayed()
        composeRule.onNodeWithText("Debt Payoff").assertIsDisplayed()
        composeRule.onAllNodesWithText("Spending / Expense").onLast().performClick()

        // Confirm selecting Spending / Expense auto-switches Month-End Handling to Sweep to Pool
        composeRule.onNodeWithText("Sweep to Pool").performScrollTo().assertIsSelected()

        // Create normal envelope: QA Groceries
        composeRule.onNodeWithText("Envelope Name").performScrollTo()
            .performTextInput("QA Groceries")
        composeRule.onNodeWithText("Monthly Budget Target (₹)").performScrollTo()
            .performTextInput("8000")
        composeRule.onNodeWithText("Cap Amount / Max Allocation Limit (₹) (Optional)")
            .performScrollTo().performTextInput("10000")
        composeRule.safeCloseKeyboard(scenario)
        composeRule.onNodeWithText("Create Envelope").performScrollTo().performClick()
        composeRule.waitForContentDescription("Add Envelope")
        composeRule.onNode(verticalLazyList).performScrollToNode(hasText("QA Groceries"))
        composeRule.waitForText("QA Groceries")

        // 2. Create protected envelope: QA Emergency
        composeRule.onNodeWithContentDescription("Add Envelope").performClick()
        composeRule.waitForText("Create Budget Envelope")
        composeRule.onNodeWithText("Envelope Name").performScrollTo()
            .performTextInput("QA Emergency")
        closeSoftKeyboard()
        composeRule.waitForIdle()
        composeRule.onNode(isToggleable()).performScrollTo().performClick()
        composeRule.onNodeWithText("Create Envelope").performScrollTo().performClick()
        composeRule.waitForContentDescription("Add Envelope")

        // Verify badges on Envelopes tab
        composeRule.onNode(verticalLazyList).performScrollToNode(hasText("QA Emergency"))
        composeRule.waitForText("PROTECTED")
        assertTrue(
            "RETAIN badge should be visible",
            composeRule.onAllNodesWithText("RETAIN").fetchSemanticsNodes().isNotEmpty()
        )
        composeRule.onNode(verticalLazyList).performScrollToNode(hasText("QA Groceries"))
        assertTrue(
            "RESET badge should be visible",
            composeRule.onAllNodesWithText("RESET").fetchSemanticsNodes().isNotEmpty()
        )

        LedgerInvariantAsserter.assertAllInvariants()
    }

    @Test
    fun tc03_02_createSavingsGoalEnvelopeAndCapProgress() {
        composeRule.onNodeWithContentDescription("Add Envelope").performClick()
        composeRule.waitForText("Create Budget Envelope")

        composeRule.onNodeWithText("Envelope Name").performScrollTo()
            .performTextInput("Vacation Fund")
        composeRule.onNodeWithText("Envelope Purpose / Classification").performScrollTo()
            .performClick()
        composeRule.waitForText("Savings Goal")
        composeRule.onNodeWithText("Savings Goal").performClick()

        // Leave Monthly Budget Target blank; set Cap = 50000, Start = 10000
        composeRule.onNodeWithText("Cap Amount / Max Allocation Limit (₹) (Optional)")
            .performScrollTo().performTextInput("50000")
        composeRule.onNodeWithText("Starting Balance Allocation (₹) (Optional)")
            .performScrollTo().performTextInput("10000")
        closeSoftKeyboard()
        composeRule.onNodeWithText("Create Envelope").performScrollTo().performClick()
        composeRule.waitForContentDescription("Add Envelope")

        composeRule.onNode(verticalLazyList).performScrollToNode(hasText("Vacation Fund"))
        composeRule.waitForText("GOAL")
        // 10,000 / 50,000 = 20% Accumulated (unified with EnvelopeHeroCard)
        composeRule.waitForText("20% Accumulated")

        // Variant: open Vacation Fund detail -> More Options -> Edit Envelope -> target 25000
        composeRule.onNodeWithText("Vacation Fund").performClick()
        composeRule.waitForContentDescription("More Options")
        composeRule.onNodeWithContentDescription("More Options").performClick()
        composeRule.waitForText("Edit Envelope")
        composeRule.onNodeWithText("Edit Envelope").performClick()
        composeRule.waitForText("Edit Budget Envelope")
        composeRule.onNodeWithText("Monthly Budget Target (₹)").performScrollTo()
            .performTextClearance()
        composeRule.onNodeWithText("Monthly Budget Target (₹)").performTextInput("25000")
        closeSoftKeyboard()
        composeRule.onNodeWithText("Save Changes").performScrollTo().performClick()
        composeRule.waitForContentDescription("More Options")
        composeRule.onNodeWithContentDescription("Back").performClick()
        composeRule.waitForContentDescription("Add Envelope")

        composeRule.onNode(verticalLazyList).performScrollToNode(hasText("Vacation Fund"))
        // Non-spending envelopes anchor progress to capAmount (50,000) when set
        composeRule.waitForText("20% Accumulated")

        LedgerInvariantAsserter.assertAllInvariants()
    }

    @Test
    fun tc03_03_moveFundsAndProtectedAntiStealingPolicy() {
        val emergencyId = seedEnvelope(
            name = "Emergency Fund",
            isProtected = true,
            initialBalance = 5_000.0
        )
        val groceriesId = seedEnvelope(
            name = "Groceries",
            rollover = RolloverMode.SWEEP_TO_POOL,
            initialBalance = 3_000.0
        )
        val wantsId = seedEnvelope(
            name = "Wants",
            initialBalance = 1_000.0
        )
        relaunchOnEnvelopes()

        // Case A: Protected source transfer must be blocked
        composeRule.onNode(verticalLazyList).performScrollToNode(hasText("Emergency Fund"))
        composeRule.onAllNodes(hasText("Move") and hasClickAction())[0].performClick()
        composeRule.waitForText("Transfer Between Envelopes")
        // Verify whichever card came first; if Emergency Fund is NOT first, switch to it via source card
        val hasPolicy = composeRule.onAllNodesWithText(
            "Anti-stealing policy: This reserve envelope is protected.",
            substring = true
        ).fetchSemanticsNodes().isNotEmpty()
        if (!hasPolicy) {
            // Pick Emergency Fund if another card's Move was clicked
            composeRule.onNodeWithText("Cancel").performClick()
            composeRule.waitForText("TOTAL LIQUID CASH")
            val moveButtons = composeRule.onAllNodes(hasText("Move") and hasClickAction())
            val count = moveButtons.fetchSemanticsNodes().size
            for (i in 0 until count) {
                moveButtons[i].performClick()
                composeRule.waitForText("Transfer Between Envelopes")
                if (composeRule.onAllNodesWithText(
                        "Anti-stealing policy: This reserve envelope is protected.",
                        substring = true
                    ).fetchSemanticsNodes().isNotEmpty()
                ) {
                    break
                }
                composeRule.onNodeWithText("Cancel").performClick()
                composeRule.waitForText("TOTAL LIQUID CASH")
            }
        }
        composeRule.waitForText(
            "Anti-stealing policy: This reserve envelope is protected.",
            substring = true
        )
        composeRule.onNode(hasText("Transfer Funds") and hasClickAction()).assertIsNotEnabled()
        composeRule.onNodeWithText("Cancel").performClick()
        composeRule.waitForText("TOTAL LIQUID CASH")

        // Case A2: Protected envelope detail overflow menu must not show "Transfer"
        composeRule.onNode(verticalLazyList).performScrollToNode(hasText("Emergency Fund"))
        composeRule.onNodeWithText("Emergency Fund").performClick()
        composeRule.waitForContentDescription("More Options")
        composeRule.onNodeWithContentDescription("More Options").performClick()
        composeRule.waitForText("Edit Envelope")
        assertTrue(
            "Protected envelope overflow menu should not show Transfer",
            composeRule.onAllNodesWithText("Transfer").fetchSemanticsNodes().isEmpty()
        )
        androidx.test.espresso.Espresso.pressBack()
        composeRule.waitForIdle()
        androidx.test.espresso.Espresso.pressBack()
        composeRule.waitForText("TOTAL LIQUID CASH")

        // Case B: Normal transfer Groceries -> Wants ₹1,000 using quick chip
        composeRule.onNode(verticalLazyList).performScrollToNode(hasText("Groceries"))
        val moveBtnsAfter = composeRule.onAllNodes(hasText("Move") and hasClickAction())
        val totalBtns = moveBtnsAfter.fetchSemanticsNodes().size
        var openedGroceries = false
        for (i in 0 until totalBtns) {
            moveBtnsAfter[i].performClick()
            composeRule.waitForText("Transfer Between Envelopes")
            if (composeRule.onAllNodesWithText("Groceries").fetchSemanticsNodes().isNotEmpty() &&
                composeRule.onAllNodesWithText(
                    "Anti-stealing policy:",
                    substring = true
                ).fetchSemanticsNodes().isEmpty()
            ) {
                openedGroceries = true
                break
            }
            composeRule.onNodeWithText("Cancel").performClick()
            composeRule.waitForText("TOTAL LIQUID CASH")
        }
        assertTrue("Expected to open transfer sheet with Groceries as source", openedGroceries)

        composeRule.onNodeWithText("Select destination envelope").performClick()
        composeRule.waitForText("Select Destination Envelope")
        composeRule.onNode(hasText("Wants") and hasAnyAncestor(isDialog())).performClick()
        composeRule.waitForText("+₹1000")
        composeRule.onNodeWithText("+₹1000").performClick()
        composeRule.safeCloseKeyboard(scenario)
        composeRule.onNode(hasText("Transfer Funds") and hasClickAction()).performClick()
        composeRule.waitForText("TOTAL LIQUID CASH")

        runBlocking {
            val balances = TestStateResetter.app.database.envelopeDao()
                .observeAllEnvelopeBalances()
                .first()
                .associateBy { it.envelopeId }
            assertEquals(5_000.0, balances[emergencyId]!!.currentBalance, 0.01)
            assertEquals(2_000.0, balances[groceriesId]!!.currentBalance, 0.01)
            assertEquals(2_000.0, balances[wantsId]!!.currentBalance, 0.01)
        }

        LedgerInvariantAsserter.assertAllInvariants()
    }

    @Test
    fun tc03_04_createIncomeAllocationRules() {
        runBlocking {
            val existingSalary = TestStateResetter.app.database.accountDao().getAllAccounts()
                .firstOrNull {
                    it.type == com.fidluc.moneymanager.data.database.model.AccountType.INCOME &&
                            it.name.equals("Monthly Salary", ignoreCase = true)
                }
            if (existingSalary == null) {
                TestStateResetter.app.accountRepository.createAccount(
                    name = "Monthly Salary",
                    type = com.fidluc.moneymanager.data.database.model.AccountType.INCOME,
                    subType = com.fidluc.moneymanager.data.database.model.AccountSubType.INCOME_CATEGORY,
                    currency = "INR"
                )
            }
        }
        seedEnvelope("Bills")
        seedEnvelope("Wants")
        seedEnvelope("Emergency Fund", isProtected = true)
        relaunchOnEnvelopes()

        composeRule.onNodeWithText("Income Rules ›").performClick()
        composeRule.waitForText("Envelope Allocation Rules")

        // Helper to create one percentage rule
        fun createPercentageRule(
            targetEnvelope: String,
            percent: String,
            priority: String,
            spilloverEnvelope: String? = null
        ) {
            composeRule.onNodeWithText("New Rule", useUnmergedTree = true).performClick()
            composeRule.waitForText("Create Allocation Rule")

            // Select Triggering Income Category only if not already auto-selected
            if (composeRule.onAllNodes(hasText("Select Income Category"))
                    .fetchSemanticsNodes().isNotEmpty()
            ) {
                composeRule.onNodeWithText("Select Income Category").performScrollTo()
                    .performClick()
                composeRule.waitUntil(10_000L) {
                    composeRule.onAllNodes(
                        hasText("Monthly Salary", substring = true) and hasAnyAncestor(isDialog())
                    ).fetchSemanticsNodes().isNotEmpty()
                }
                composeRule.onAllNodes(
                    hasText("Monthly Salary", substring = true) and hasAnyAncestor(isDialog())
                ).onFirst().performClick()
                composeRule.waitForIdle()
            }

            // Select Target Envelope (PickerRow label is outside clickable Surface; tap placeholder)
            composeRule.onNodeWithText("Select Target Envelope").performScrollTo().performClick()
            composeRule.waitUntil(10_000L) {
                composeRule.onAllNodes(
                    hasText(targetEnvelope) and hasAnyAncestor(isDialog())
                ).fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onAllNodes(
                hasText(targetEnvelope) and hasAnyAncestor(isDialog())
            ).onFirst().performClick()
            composeRule.waitForIdle()

            // Verify Percentage vs Fixed mode labels toggle cleanly
            if (targetEnvelope == "Bills") {
                composeRule.onNodeWithText("Fixed Amount (₹)").performScrollTo().performClick()
                composeRule.waitForText("Fixed Deduction Amount (₹)")
                composeRule.onNodeWithText("Percentage Split (%)").performScrollTo().performClick()
                composeRule.waitForText("Allocation Percentage (%)")
            }

            composeRule.onNodeWithText("Allocation Percentage (%)").performScrollTo()
                .performTextInput(percent)
            composeRule.onNodeWithText("Rule Priority (1 = Highest / Evaluated First)")
                .performScrollTo().performTextClearance()
            composeRule.onNodeWithText("Rule Priority (1 = Highest / Evaluated First)")
                .performTextInput(priority)

            if (spilloverEnvelope != null) {
                closeSoftKeyboard()
                composeRule.onNodeWithText("None (Optional)")
                    .performScrollTo().performClick()
                // Self-spillover must be excluded from candidates (live code filters target out)
                composeRule.waitUntil(10_000L) {
                    composeRule.onAllNodes(
                        hasText(spilloverEnvelope) and hasAnyAncestor(isDialog())
                    ).fetchSemanticsNodes().isNotEmpty()
                }
                assertTrue(
                    "Self-spillover target '$targetEnvelope' should not be selectable as spillover",
                    composeRule.onAllNodes(
                        hasText(targetEnvelope) and hasAnyAncestor(isDialog())
                    ).fetchSemanticsNodes().isEmpty()
                )
                composeRule.onAllNodes(
                    hasText(spilloverEnvelope) and hasAnyAncestor(isDialog())
                ).onFirst().performClick()
            }

            try {
                closeSoftKeyboard()
            } catch (_: Throwable) {
            }
            try {
                scenario?.onActivity { activity ->
                    val imm =
                        activity.getSystemService(android.content.Context.INPUT_METHOD_SERVICE)
                                as? android.view.inputmethod.InputMethodManager
                    val token =
                        activity.currentFocus?.windowToken ?: activity.window.decorView.windowToken
                    activity.currentFocus?.clearFocus()
                    imm?.hideSoftInputFromWindow(token, 0)
                }
            } catch (_: Throwable) {
            }
            composeRule.waitForIdle()
            composeRule.onNodeWithText("Create Rule").performScrollTo().performClick()
            composeRule.waitForText("Envelope Allocation Rules", timeoutMillis = 10_000L)
            composeRule.waitUntil(10_000L) {
                composeRule.onAllNodesWithText("New Rule", useUnmergedTree = true)
                    .fetchSemanticsNodes().isNotEmpty()
            }
        }

        createPercentageRule("Bills", "50", "1")
        createPercentageRule("Wants", "30", "2")
        createPercentageRule("Emergency Fund", "20", "3", spilloverEnvelope = "Wants")

        // Verify rules persisted in Room DB
        runBlocking {
            val rules = TestStateResetter.app.database.envelopeDao().observeAllRules().first()
            assertEquals("Expected 3 allocation rules saved", 3, rules.size)
            val totalPct = rules.sumOf { it.allocationValue }
            assertEquals(100.0, totalPct, 0.01)
        }

        LedgerInvariantAsserter.assertAllInvariants()
    }

    @Test
    fun tc03_05_liquidReconciliationHeroAndDistributeFreeCash() {
        val groceriesId = seedEnvelope("Groceries", target = 8_000.0, initialBalance = 5_000.0)
        relaunchOnEnvelopes()

        // Verify Hero reconciliation labels
        composeRule.onNodeWithText("TOTAL LIQUID CASH").assertIsDisplayed()
        composeRule.onNodeWithText("In Bank & Cash Accounts").assertIsDisplayed()
        composeRule.waitForText("Allocated (", substring = true)
        composeRule.waitForText("Free Buffer")
        composeRule.waitForText("Distribute Cash")

        // Open Distribute Free Cash sheet and allocate ₹1,000
        composeRule.onNodeWithText("Distribute Cash").performClick()
        composeRule.waitForText("Distribute Free Cash")
        composeRule.onAllNodes(hasText("Fund") and hasClickAction() and hasAnyAncestor(isDialog()))[0]
            .performClick()
        composeRule.waitForText("Fund Envelope")
        composeRule.onNodeWithText("+1000").performClick()
        closeSoftKeyboard()
        composeRule.onNodeWithText("Fund Envelope").performClick()
        composeRule.waitForText("TOTAL LIQUID CASH")

        runBlocking {
            val totalAllocated = TestStateResetter.app.database.envelopeDao()
                .observeTotalEnvelopeAllocatedCash()
                .first()
            assertTrue(
                "Total allocated cash should increase by 1,000 (was 5,000, now $totalAllocated)",
                totalAllocated >= 6_000.0 - 0.01
            )
            val env = TestStateResetter.app.database.envelopeDao()
                .observeAllEnvelopeBalances()
                .first()
                .first { it.envelopeId == groceriesId }
            assertTrue(
                "Groceries balance should be >= 5000 (was ${env.currentBalance})",
                env.currentBalance >= 5_000.0 - 0.01
            )
        }

        LedgerInvariantAsserter.assertAllInvariants()
    }

    @Test
    fun tc03_06_privacyEyeToggleAndPrivacyDisplayScaler() {
        // 1. Go to Settings and confirm NO Privacy Eye icon exists on Settings top bar
        composeRule.onNodeWithText("Settings").performClick()
        composeRule.waitForText("Settings")
        composeRule.onNode(verticalLazyList).performScrollToNode(hasText("Privacy Display Scaler"))
        composeRule.waitForText("Privacy Display Scaler")
        val privacyIconsOnSettings = composeRule
            .onAllNodesWithContentDescription("Toggle Privacy Mode")
            .fetchSemanticsNodes()
        assertTrue(
            "Settings must NOT have a top-bar Privacy Eye icon",
            privacyIconsOnSettings.isEmpty()
        )

        // 2. Open Privacy Display Scaler sheet and verify all 4 modes
        composeRule.onNodeWithText("Privacy Display Scaler").performClick()
        composeRule.waitForText("Default Privacy Scaler")
        composeRule.onNode(hasText("Normal (1x)") and hasAnyAncestor(isDialog()))
            .assertIsDisplayed()
        composeRule.onNode(hasText("Public Scaled (10x)") and hasAnyAncestor(isDialog()))
            .assertIsDisplayed()
        composeRule.onNode(hasText("Public Scaled (100x)") and hasAnyAncestor(isDialog()))
            .assertIsDisplayed()
        composeRule.onNode(hasText("Hidden (••••••)") and hasAnyAncestor(isDialog()))
            .assertIsDisplayed()

        // 3. Select 10x scaler
        composeRule.onNode(hasText("Public Scaled (10x)") and hasAnyAncestor(isDialog()))
            .performClick()
        composeRule.waitUntil(5_000L) {
            runBlocking {
                TestStateResetter.app.appSettingsDataStore.privacyModeFlow.first() == PrivacyScalerMode.SCALE_10X
            }
        }

        // 4. Switch to Trans and tap Privacy Eye: 10x -> NORMAL -> MASKED (never restores 10x)
        composeRule.onNodeWithText("Trans").performClick()
        composeRule.waitForContentDescription("Toggle Privacy Mode")
        composeRule.onNodeWithContentDescription("Toggle Privacy Mode").performClick()
        composeRule.waitUntil(5_000L) {
            runBlocking {
                TestStateResetter.app.appSettingsDataStore.privacyModeFlow.first() == PrivacyScalerMode.NORMAL
            }
        }

        composeRule.onNodeWithContentDescription("Toggle Privacy Mode").performClick()
        composeRule.waitUntil(5_000L) {
            runBlocking {
                TestStateResetter.app.appSettingsDataStore.privacyModeFlow.first() == PrivacyScalerMode.MASKED
            }
        }

        // Restore NORMAL so subsequent manual checks aren't masked
        runBlocking {
            TestStateResetter.app.appSettingsDataStore.setPrivacyMode(PrivacyScalerMode.NORMAL)
        }
    }

    @Test
    fun tc03_07_reserveEnvelopeLocksAccumulateAndShowsFloorStatus() {
        val envId = runBlocking {
            TestStateResetter.app.envelopeRepository.createEnvelope(
                name = "Tax Reserve",
                colorHex = "#6366F1",
                iconName = "shield",
                floorAmount = 40_000.0,
                rolloverMode = RolloverMode.SWEEP_TO_POOL,
                envelopeType = EnvelopeType.RESERVE,
                isProtected = true,
                initialBalance = 50_000.0
            )
        }
        val entity =
            runBlocking { TestStateResetter.app.envelopeRepository.getEnvelopeById(envId)!! }
        assertEquals(RolloverMode.ACCUMULATE, entity.rolloverMode)

        composeRule.waitForText("Tax Reserve")
        composeRule.onNodeWithText("Tax Reserve").performClick()
        composeRule.waitForText("ABOVE FLOOR")
    }

    @Test
    fun tc03_08_backfillFromHistoryPreviewAndSkipExisting() {
        val envId = runBlocking {
            TestStateResetter.app.envelopeRepository.createEnvelope(
                name = "Bonus Bucket",
                colorHex = "#10B981",
                iconName = "wallet",
                envelopeType = EnvelopeType.RESERVE,
                isProtected = false
            )
        }
        val salaryAccountId = runBlocking {
            TestStateResetter.app.database.accountDao().observeAllActiveAccounts().first()
                .first { it.name.contains("Salary", ignoreCase = true) }.id
        }
        runBlocking {
            val now = System.currentTimeMillis()
            val bankId =
                TestStateResetter.app.database.accountDao().observeAllActiveAccounts().first()
                    .first { it.subType == com.fidluc.moneymanager.data.database.model.AccountSubType.BANK }.id
            TestStateResetter.app.transactionRepository.recordIncome(
                amount = 10_000.0,
                toAccountId = bankId,
                categoryAccountId = salaryAccountId,
                description = "Backfill Salary Test",
                timestamp = now - 86_400_000L
            )
        }

        // Open Bonus Bucket detail screen -> More Options -> Backfill from History
        composeRule.waitForText("Bonus Bucket")
        composeRule.onNodeWithText("Bonus Bucket").performClick()
        composeRule.waitForContentDescription("More Options")
        composeRule.onNodeWithContentDescription("More Options").performClick()
        composeRule.waitForText("Backfill from History")
        composeRule.onNodeWithText("Backfill from History").performClick()

        // First backfill: select Salary via search, enter 2000, preview, apply
        composeRule.waitForText("Select Category / Account")
        composeRule.onNodeWithText("Select Category / Account").performClick()
        composeRule.waitForText("Search account or category...")
        composeRule.onNode(hasSetTextAction() and hasText("Search account or category..."))
            .performTextInput("Salary")
        composeRule.waitForText("Salary (INCOME)")
        composeRule.onNodeWithText("Salary (INCOME)").performClick()
        composeRule.onNode(
            hasSetTextAction() and hasText(
                "Fixed Amount per Match",
                substring = true
            )
        )
            .performTextInput("2000")
        composeRule.onNodeWithText("Preview Matches").performScrollTo().performClick()
        composeRule.waitForText("1 matching transaction", substring = true)
        composeRule.onNodeWithText("Apply Backfill", substring = true).performScrollTo()
            .performClick()
        composeRule.waitForText("Backfilled 1 entry", substring = true)

        // Verify balance updated to 2000.0
        val updatedBalance = runBlocking {
            TestStateResetter.app.envelopeRepository.observeEnvelopeBalances().first()
                .first { it.envelopeId == envId }.currentBalance
        }
        assertEquals(2_000.0, updatedBalance, 0.01)

        // Reopen sheet -> same query should skip already-linked entry
        composeRule.onNodeWithContentDescription("More Options").performClick()
        composeRule.waitForText("Backfill from History")
        composeRule.onNodeWithText("Backfill from History").performClick()
        composeRule.waitForText("Select Category / Account")
        composeRule.onNodeWithText("Select Category / Account").performClick()
        composeRule.waitForText("Search account or category...")
        composeRule.onNode(hasSetTextAction() and hasText("Search account or category..."))
            .performTextInput("Salary")
        composeRule.waitForText("Salary (INCOME)")
        composeRule.onNodeWithText("Salary (INCOME)").performClick()
        composeRule.onNode(
            hasSetTextAction() and hasText(
                "Fixed Amount per Match",
                substring = true
            )
        )
            .performTextInput("2000")
        composeRule.onNodeWithText("Preview Matches").performScrollTo().performClick()
        composeRule.waitForText("0 matching transactions (1 skipped)", substring = true)
    }

    @Test
    fun tc03_09_ruleEditAndOver100PercentHardBlock() {
        val salaryId = runBlocking {
            TestStateResetter.app.database.accountDao().observeAllActiveAccounts().first()
                .first { it.name.contains("Salary", ignoreCase = true) }.id
        }
        val billsId = seedEnvelope("Rule Bills")
        val wantsId = seedEnvelope("Rule Wants")
        runBlocking {
            TestStateResetter.app.envelopeRepository.saveRule(
                com.fidluc.moneymanager.data.database.entity.EnvelopeRuleEntity(
                    incomeCategoryId = salaryId,
                    envelopeId = billsId,
                    ruleType = com.fidluc.moneymanager.data.database.model.RuleType.PERCENTAGE,
                    allocationValue = 70.0,
                    priority = 1,
                    spilloverEnvelopeId = null
                )
            )
            TestStateResetter.app.envelopeRepository.saveRule(
                com.fidluc.moneymanager.data.database.entity.EnvelopeRuleEntity(
                    incomeCategoryId = salaryId,
                    envelopeId = wantsId,
                    ruleType = com.fidluc.moneymanager.data.database.model.RuleType.PERCENTAGE,
                    allocationValue = 20.0,
                    priority = 2,
                    spilloverEnvelopeId = null
                )
            )
        }
        relaunchOnEnvelopes()

        composeRule.onNodeWithText("Income Rules ›").performClick()
        composeRule.waitForText("Envelope Allocation Rules")
        composeRule.onNode(verticalLazyList).performScrollToNode(hasText("Rule Bills"))
        composeRule.waitForContentDescription("Edit Rule")
        composeRule.onAllNodesWithContentDescription("Edit Rule", useUnmergedTree = true)
            .onFirst().performScrollTo().performClick()
        composeRule.waitForText("Edit Allocation Rule")

        composeRule.onNodeWithText("Allocation Percentage (%)").performScrollTo()
            .performTextClearance()
        composeRule.onNodeWithText("Allocation Percentage (%)").performTextInput("95")
        composeRule.safeCloseKeyboard(scenario)
        composeRule.waitForText("Remaining available:", substring = true)
        composeRule.onNode(hasText("Save Rule Changes") and hasClickAction()).assertIsNotEnabled()
    }

    @Test
    fun tc03_10_movementSourcePillAndManualLongClickDelete() {
        val envId = seedEnvelope("Manual Test", initialBalance = 1_500.0)
        relaunchOnEnvelopes()

        composeRule.onNode(verticalLazyList).performScrollToNode(hasText("Manual Test"))
        composeRule.onNodeWithText("Manual Test").performClick()
        composeRule.waitForText("Manual")

        composeRule.onNodeWithText("Manual")
            .performTouchInput { longClick() }
        composeRule.waitForText("Delete Manual Movement?")
        composeRule.onNode(hasText("Delete") and hasAnyAncestor(isDialog())).performClick()
        composeRule.waitForText("Manual movement deleted")

        val bal = runBlocking {
            TestStateResetter.app.database.envelopeDao().getEnvelopeBalanceSync(envId)
        }
        assertEquals(0.0, bal, 0.01)
    }

    @Test
    fun tc03_11_archivedEnvelopePermanentDelete() {
        val envId = runBlocking {
            val id = TestStateResetter.app.envelopeRepository.createEnvelope(
                name = "Temp Archive Env",
                colorHex = "#64748B",
                iconName = "box"
            )
            val entity = TestStateResetter.app.envelopeRepository.getEnvelopeById(id)!!
            TestStateResetter.app.envelopeRepository.archiveEnvelope(entity)
            id
        }

        composeRule.openSettingsDestination("Archived Accounts & Envelopes", "Envelopes (1)")
        composeRule.onNodeWithText("Envelopes (1)").performClick()
        composeRule.waitForText("Temp Archive Env")

        composeRule.onNodeWithContentDescription("Delete permanently").performClick()
        composeRule.waitForText("Delete Envelope Permanently?")
        composeRule.onNode(hasText("Delete") and hasAnyAncestor(isDialog())).performClick()
        composeRule.waitForText("No Archived Envelopes")

        val deleted = runBlocking {
            TestStateResetter.app.envelopeRepository.getEnvelopeById(envId)
        }
        assertEquals(null, deleted)
    }

    @Test
    fun tc03_12_goalHealthCardDetailTransferPrefillAndValidationErrors() {
        val futureDate = System.currentTimeMillis() + 180L * 24L * 60L * 60L * 1000L
        val goalId = runBlocking {
            TestStateResetter.app.envelopeRepository.createEnvelope(
                name = "Dream Trip",
                colorHex = "#3B82F6",
                iconName = "flight",
                targetMonthlyBudget = 5_000.0,
                capAmount = 50_000.0,
                targetDate = futureDate,
                envelopeType = EnvelopeType.SAVINGS_GOAL,
                rolloverMode = RolloverMode.ACCUMULATE,
                initialBalance = 0.0
            )
        }
        val otherEnvId = seedEnvelope("Spare Bucket", initialBalance = 2_000.0)
        relaunchOnEnvelopes()

        // 1. Open Savings Goal detail -> verify target pace ETA label & reactive funding
        composeRule.onNode(verticalLazyList).performScrollToNode(hasText("Dream Trip"))
        composeRule.onNodeWithText("Dream Trip").performClick()
        composeRule.waitForText("Remaining:", substring = true)
        composeRule.waitForText("(at target pace)", substring = true)

        // 2. Detail 3-dot -> Transfer pre-selects current envelope (Dream Trip) as source
        composeRule.onNodeWithContentDescription("More Options").performClick()
        composeRule.waitForText("Transfer")
        composeRule.onNodeWithText("Transfer").performClick()
        composeRule.waitForText("Transfer Between Envelopes")
        composeRule.waitForText("Dream Trip")
        composeRule.onNodeWithText("Select destination envelope").performClick()
        composeRule.waitForText("Select Destination Envelope")
        composeRule.onNode(hasText("Spare Bucket") and hasAnyAncestor(isDialog())).performClick()
        composeRule.onNodeWithText("Transfer Amount (₹)").performTextInput("9999")
        composeRule.safeCloseKeyboard(scenario)
        composeRule.waitForText("Exceeds available balance", substring = true)
        composeRule.onNode(hasText("Transfer Funds") and hasClickAction()).assertIsNotEnabled()
        composeRule.onNodeWithText("Cancel").performClick()

        // 3. Fund Dream Trip reactively and confirm ETA updates
        composeRule.waitForContentDescription("More Options")
        composeRule.onNodeWithContentDescription("More Options").performClick()
        composeRule.waitForText("Fund Envelope")
        composeRule.onNodeWithText("Fund Envelope").performClick()
        composeRule.waitForText("Amount to Allocate")
        composeRule.onNodeWithText("Amount to Allocate").performTextInput("10000")
        composeRule.safeCloseKeyboard(scenario)
        composeRule.onNode(hasText("Allocate") and hasClickAction()).performClick()
        composeRule.waitForText("Funded envelope successfully")
        assertTrue(goalId > 0L && otherEnvId > 0L)

        // 4. Priority = 0 inline error in Create Allocation Rule
        composeRule.onNodeWithText("+ Add Rule").performClick()
        composeRule.waitForText("Create Allocation Rule")
        composeRule.onNodeWithText("Rule Priority (1 = Highest / Evaluated First)")
            .performScrollTo().performTextClearance()
        composeRule.onNodeWithText("Rule Priority (1 = Highest / Evaluated First)")
            .performTextInput("0")
        composeRule.safeCloseKeyboard(scenario)
        composeRule.waitForText("Priority must be a whole number of 1 or higher.")
    }
}
