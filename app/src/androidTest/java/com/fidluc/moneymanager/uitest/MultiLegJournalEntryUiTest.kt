package com.fidluc.moneymanager.uitest

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso.closeSoftKeyboard
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fidluc.moneymanager.MainActivity
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.Timeout
import org.junit.runner.RunWith

/**
 * Connected Compose UI test covering Multi-Leg Journal Entry parity fixes,
 * validation guards, discard confirmation, and balanced save/edit round-trip.
 */
@RunWith(AndroidJUnit4::class)
class MultiLegJournalEntryUiTest {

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
        composeRule.waitForText("Trans")
        composeRule.onAllNodesWithText("Trans", useUnmergedTree = true).onFirst().performClick()
        composeRule.waitForIdle()
    }

    @After
    fun tearDown() {
        // ActivityScenario is closed by ScreenshotTestRule after any failure screenshot capture.
    }

    private fun openJournalEntryScreen() {
        composeRule.waitUntil(10_000L) {
            composeRule.onAllNodesWithContentDescription("Add Transaction", useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithContentDescription("Add Transaction", useUnmergedTree = true)
            .performClick()
        composeRule.waitForText("- Expense")
        composeRule.onNodeWithText("- Expense").performClick()
        composeRule.waitForText("Journal")
        composeRule.onNodeWithText("Journal").performClick()
        composeRule.waitForText("Journal Entry")
    }

    private fun safeCloseKeyboard() {
        try {
            closeSoftKeyboard()
        } catch (_: Throwable) {
            // Best-effort when IME is not shown or transitioning.
        }
        try {
            scenario?.onActivity { activity ->
                val decor = activity.window.decorView
                val imm =
                    activity.getSystemService(android.content.Context.INPUT_METHOD_SERVICE)
                            as? android.view.inputmethod.InputMethodManager
                val token = activity.currentFocus?.windowToken ?: decor.windowToken
                activity.currentFocus?.clearFocus()
                imm?.hideSoftInputFromWindow(token, 0)
            }
        } catch (_: Throwable) {
            // Best-effort fallback
        }
        composeRule.waitForIdle()
    }

    private val verticalScrollable = hasScrollAction() and
            SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange)

    private fun pickAccountOnLeg(legIndex: Int, accountName: String) {
        safeCloseKeyboard()
        val selectAccountMatcher = hasClickAction() and hasText("Select Account")
        val sheetSearchText = "Search accounts or categories"

        var sheetOpened = false
        for (attempt in 1..2) {
            val targetNode = composeRule.onAllNodes(selectAccountMatcher)[legIndex]
            targetNode.performScrollTo()
            composeRule.waitForIdle()
            if (attempt > 1) {
                val scrollables = composeRule.onAllNodes(verticalScrollable)
                if (scrollables.fetchSemanticsNodes().isNotEmpty()) {
                    scrollables.onFirst().performTouchInput {
                        swipeUp(startY = bottom * 0.72f, endY = bottom * 0.40f)
                    }
                    composeRule.waitForIdle()
                }
            }
            composeRule.onAllNodes(selectAccountMatcher)[legIndex].performClick()
            sheetOpened = runCatching {
                composeRule.waitUntil(3_500L) {
                    composeRule.onAllNodesWithText(sheetSearchText)
                        .fetchSemanticsNodes().isNotEmpty()
                }
                true
            }.getOrDefault(false)
            if (sheetOpened) break
        }
        check(sheetOpened) {
            "AccountPickerSheet did not open for legIndex=$legIndex ($accountName)"
        }
        composeRule.onNodeWithText(sheetSearchText).performTextInput(accountName)
        composeRule.waitForIdle()
        val accountRowMatcher = hasClickAction() and
                hasText(accountName, substring = true) and
                hasAnyAncestor(isDialog()) and
                !SemanticsMatcher.keyIsDefined(SemanticsProperties.EditableText)
        composeRule.waitUntil(10_000L) {
            composeRule.onAllNodes(accountRowMatcher).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onAllNodes(accountRowMatcher).onFirst().performClick()
        composeRule.waitUntil(10_000L) {
            composeRule.onAllNodes(isDialog()).fetchSemanticsNodes().isEmpty()
        }
        composeRule.waitForIdle()
    }

    @Test
    fun journalEntry_discardDialog_guardsUnsavedChanges() {
        openJournalEntryScreen()

        composeRule.onNodeWithText("Save Journal Entry").assertIsNotEnabled()
        composeRule.onNodeWithText("Select accounts and enter amounts").assertIsDisplayed()

        composeRule.onNodeWithText("Description").performTextInput("Unsaved dinner split")
        composeRule.onNodeWithContentDescription("Close Form").performClick()

        composeRule.waitForText("Discard Journal Entry")
        composeRule.onNodeWithText("Discard Journal Entry").assertIsDisplayed()
        composeRule.onNodeWithText("Discard").performClick()
        composeRule.waitForText("New Expense")
    }

    @Test
    fun journalEntry_unbalancedBlocked_thenBalancedThreeLegSavesAndEdits() {
        openJournalEntryScreen()

        composeRule.onNodeWithText("Description").performTextInput("Dinner with GST")
        pickAccountOnLeg(0, "Food")
        composeRule.onAllNodesWithText("Amount")[0].performScrollTo().performTextInput("100")

        pickAccountOnLeg(0, "HDFC Test")
        composeRule.onAllNodesWithText("Amount")[1].performScrollTo().performTextInput("118")

        // Unbalanced state blocks save and shows diff
        composeRule.onNodeWithText("Save Journal Entry").assertIsNotEnabled()
        composeRule.onNodeWithText("Diff", substring = true).assertIsDisplayed()

        // Add third leg to balance (Food 100 Dr + Cash 18 Dr = HDFC 118 Cr)
        safeCloseKeyboard()
        composeRule.onNodeWithText("Add Leg", substring = true).performScrollTo().performClick()
        composeRule.waitForText("Leg #3")
        pickAccountOnLeg(0, "Cash")
        composeRule.onAllNodesWithText("Amount")[2].performScrollTo().performTextInput("18")
        safeCloseKeyboard()

        composeRule.onNodeWithText("Balanced").assertIsDisplayed()
        composeRule.onNodeWithText("Save Journal Entry").assertIsEnabled().performClick()

        // Return to AddTransaction then back to Trans ledger to verify persistence
        composeRule.waitForText("New Expense")
        composeRule.onNodeWithContentDescription("Close Form").performClick()
        composeRule.waitForText("Dinner with GST")
        composeRule.onAllNodesWithText("Dinner with GST").onFirst().performClick()

        composeRule.waitForText("View Details")
        composeRule.onNodeWithText("View Details").performClick()
        composeRule.waitForText("Transaction Details")
        composeRule.waitForContentDescription("More Options")
        composeRule.onNodeWithContentDescription("More Options").performClick()
        composeRule.waitForText("Edit Transaction")
        composeRule.onNodeWithText("Edit Transaction").performClick()
        composeRule.waitForText("Edit Journal Entry")
        composeRule.onNodeWithText("Dinner with GST", ignoreCase = true).assertIsDisplayed()

        composeRule.onNodeWithText("Description").performTextClearance()
        composeRule.onNodeWithText("Description").performTextInput("Dinner with tax updated")
        safeCloseKeyboard()
        composeRule.onNodeWithText("Update Journal Entry").assertIsEnabled().performClick()

        composeRule.waitForText("Dinner with tax updated", ignoreCase = true)
        composeRule.onAllNodesWithText("Dinner with tax updated", ignoreCase = true)
            .onFirst().assertIsDisplayed()
    }
}
