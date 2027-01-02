package com.fidluc.moneymanager.uitest

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso
import androidx.test.espresso.Espresso.closeSoftKeyboard
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fidluc.moneymanager.MainActivity
import com.fidluc.moneymanager.core.security.BiometricStatus
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Phase 1 Pilot UI/UX test suite mapped 1:1 to `MoneyManager_Manual_QA_Test_Suite.xlsx`
 * Section 1 (Onboarding):
 * - TC-01-01: Carousel Slides & Skip Bypass
 * - TC-01-02: Quick Setup Balanced Opening Accounts
 * - TC-01-03: Backup Restore Card Entry Points (in-app entry points only; OAuth/SAF are manual)
 */
@RunWith(AndroidJUnit4::class)
class Section01OnboardingUiTest {

    @get:Rule
    val composeRule = createEmptyComposeRule()

    @get:Rule
    val screenshotRule = ScreenshotTestRule {
        scenario?.close()
        scenario = null
    }

    private var scenario: ActivityScenario<MainActivity>? = null

    @After
    fun tearDown() {
        // ActivityScenario is closed by ScreenshotTestRule after any failure screenshot capture.
    }

    private fun launchFreshApp() {
        TestStateResetter.resetFreshInstall()
        scenario = ActivityScenario.launch(MainActivity::class.java)
        composeRule.waitForIdle()
    }

    @Test
    fun tc01_01_carouselAndSkip() {
        launchFreshApp()

        // Slide 1
        composeRule.waitForText("Track Every Spend & Income")
        composeRule.onNodeWithText("Track Every Spend & Income").assertIsDisplayed()
        screenshotRule.capture("01_slide1")

        // Swipe to Slide 2
        composeRule.onNodeWithTag("onboarding_pager").performTouchInput { swipeLeft() }
        composeRule.waitForText("Plan with Virtual Envelopes")
        composeRule.onNodeWithText("Plan with Virtual Envelopes").assertIsDisplayed()
        screenshotRule.capture("02_slide2")

        // Swipe to Slide 3
        composeRule.onNodeWithTag("onboarding_pager").performTouchInput { swipeLeft() }
        composeRule.waitForText("Offline-First & Private")
        composeRule.onNodeWithText("Offline-First & Private").assertIsDisplayed()
        composeRule.onNodeWithText("Quick Setup").assertIsDisplayed()
        screenshotRule.capture("03_slide3")

        // Verify Quick Setup toolbar Back and system Back return to Slide 3
        composeRule.onNodeWithText("Quick Setup").performClick()
        composeRule.waitForText("Base Currency Symbol")
        composeRule.onNodeWithContentDescription("Back").performClick()
        composeRule.waitForText("Offline-First & Private")
        composeRule.onNodeWithText("Quick Setup").performClick()
        composeRule.waitForText("Base Currency Symbol")
        Espresso.pressBack()
        composeRule.waitForText("Offline-First & Private")

        // Tap Skip to bypass Quick Setup and land on Ledger
        composeRule.onNodeWithText("Skip").performClick()
        composeRule.waitForText("Trans")
        composeRule.onNodeWithText("Trans").assertIsDisplayed()
        composeRule.onNodeWithText("Accounts").assertIsDisplayed()
        composeRule.onNodeWithText("Settings").assertIsDisplayed()
        screenshotRule.capture("04_after_skip_ledger")

        // Verify onboarding persisted and DB invariants hold
        assertTrue(TestStateResetter.app.appConfigDataStore.isOnboardingCompletedSync)
        LedgerInvariantAsserter.assertAllInvariants()
    }

    @Test
    fun tc01_02_quickSetupCreatesBalancedAccounts() {
        launchFreshApp()

        // Advance through slides using Continue button
        composeRule.waitForText("Continue")
        composeRule.onNodeWithText("Continue").performClick()
        composeRule.waitForText("Plan with Virtual Envelopes")
        composeRule.onNodeWithText("Continue").performClick()
        composeRule.waitForText("Quick Setup")
        composeRule.onNodeWithText("Quick Setup").performClick()

        // Stage 1: Quick Setup screen
        composeRule.waitForText("Base Currency Symbol")
        screenshotRule.capture("01_quick_setup_initial")

        // Generic currency symbol chip must not be shown
        assertTrue(
            composeRule.onAllNodes(hasText("¤")).fetchSemanticsNodes().isEmpty()
        )

        // Select INR currency chip
        composeRule.onNodeWithText("₹").performClick()

        // Enter bank account & test invalid negative / non-finite / text balances
        composeRule.onNodeWithText("Bank Name").performScrollTo().performTextInput("HDFC Test")
        val bankBalField = composeRule.onNodeWithText("Opening Bank Balance").performScrollTo()
        bankBalField.performTextInput("-500")
        closeSoftKeyboard()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Get Started").performClick()
        composeRule.waitForText("Enter a valid amount (0 or higher)")

        bankBalField.performScrollTo().performTextClearance()
        bankBalField.performTextInput("Infinity")
        closeSoftKeyboard()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Get Started").performClick()
        composeRule.waitForText("Enter a valid amount (0 or higher)")

        bankBalField.performScrollTo().performTextClearance()
        bankBalField.performTextInput("abc")
        closeSoftKeyboard()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Get Started").performClick()
        composeRule.waitForText("Enter a valid amount (0 or higher)")

        // Replace with comma-formatted valid balance
        bankBalField.performScrollTo().performTextClearance()
        bankBalField.performTextInput("50,000")
        composeRule.onNodeWithText("Physical Cash Amount").performScrollTo()
            .performTextInput("5000")

        // Verify biometric switch defaults to OFF and reflects hardware status
        val bioStatus = TestStateResetter.app.biometricAuthManager.checkBiometricAvailability()
        composeRule.onNodeWithTag("onboarding_biometric_switch")
            .performScrollTo()
            .assertIsOff()
        if (bioStatus != BiometricStatus.AVAILABLE) {
            val expectedHelper = if (bioStatus == BiometricStatus.NONE_ENROLLED) {
                "No fingerprint, face, or device PIN set up yet. Enable later in Settings."
            } else {
                "Biometric lock isn't available on this device."
            }
            composeRule.waitForText(expectedHelper)
        }
        screenshotRule.capture("02_quick_setup_filled")

        // Dismiss keyboard safely so Get Started button is cleanly clickable
        closeSoftKeyboard()
        composeRule.waitForIdle()

        // Complete setup
        composeRule.onNodeWithText("Get Started").performClick()

        // Wait for Ledger bottom nav destination
        composeRule.waitForText("Trans")
        composeRule.onNodeWithText("Trans").assertIsDisplayed()
        screenshotRule.capture("03_after_quick_setup_ledger")

        // Verify persisted preferences and balanced double-entry opening balances
        runBlocking {
            val app = TestStateResetter.app
            assertTrue(app.appConfigDataStore.isOnboardingCompletedSync)
            assertEquals("₹", app.appSettingsDataStore.currencySymbolFlow.first())

            val accounts = app.database.accountDao().getAllAccounts()
            val bank = accounts.firstOrNull { it.name == "HDFC Test" }
            assertTrue("Expected HDFC Test bank account to exist", bank != null)

            val db = app.database.openHelper.readableDatabase
            val totalBankBalance = db.query(
                """
                SELECT COALESCE(SUM(
                    CASE WHEN l.entry_type = 'DEBIT' THEN l.amount ELSE -l.amount END
                ), 0.0)
                FROM ledger_entries l
                INNER JOIN journal_entries j ON l.journal_id = j.id
                WHERE l.account_id = ? AND j.is_voided = 0
                """.trimIndent(),
                arrayOf(bank!!.id)
            ).use { c -> if (c.moveToFirst()) c.getDouble(0) else 0.0 }

            assertEquals("Bank opening balance mismatch", 50_000.0, totalBankBalance, 0.01)

            val cash = accounts.firstOrNull { it.name == "Cash Wallet" }
            assertTrue("Expected Cash Wallet account to exist", cash != null)
            val totalCashBalance = db.query(
                """
                SELECT COALESCE(SUM(
                    CASE WHEN l.entry_type = 'DEBIT' THEN l.amount ELSE -l.amount END
                ), 0.0)
                FROM ledger_entries l
                INNER JOIN journal_entries j ON l.journal_id = j.id
                WHERE l.account_id = ? AND j.is_voided = 0
                """.trimIndent(),
                arrayOf(cash!!.id)
            ).use { c -> if (c.moveToFirst()) c.getDouble(0) else 0.0 }

            assertEquals("Cash opening balance mismatch", 5_000.0, totalCashBalance, 0.01)
            assertTrue("Expected updated_at > 0 on bank account", bank.updatedAt > 0L)
        }

        LedgerInvariantAsserter.assertAllInvariants()
    }

    @Test
    fun tc01_04_emptyQuickSetupCompletesWithoutForcedBankAccount() {
        launchFreshApp()

        composeRule.waitForText("Continue")
        composeRule.onNodeWithText("Continue").performClick()
        composeRule.waitForText("Plan with Virtual Envelopes")
        composeRule.onNodeWithText("Continue").performClick()
        composeRule.waitForText("Quick Setup")
        composeRule.onNodeWithText("Quick Setup").performClick()

        composeRule.waitForText("Get Started")
        composeRule.onNodeWithText("Get Started").performClick()

        composeRule.waitForText("Trans")
        composeRule.onNodeWithText("Trans").assertIsDisplayed()

        runBlocking {
            val app = TestStateResetter.app
            assertTrue(app.appConfigDataStore.isOnboardingCompletedSync)
            val accounts = app.database.accountDao().getAllAccounts()
            val hasBank = accounts.any {
                it.type == AccountType.ASSET && it.subType == AccountSubType.BANK
            }
            assertTrue("Empty Quick Setup should not force-create a bank account", !hasBank)
        }

        LedgerInvariantAsserter.assertAllInvariants()
    }

    @Test
    fun tc01_03_restoreCardEntryPoints() {
        launchFreshApp()

        // Navigate to Quick Setup stage
        composeRule.waitForText("Continue")
        composeRule.onNodeWithText("Continue").performClick()
        composeRule.waitForText("Plan with Virtual Envelopes")
        composeRule.onNodeWithText("Continue").performClick()
        composeRule.waitForText("Quick Setup")
        composeRule.onNodeWithText("Quick Setup").performClick()

        // Verify Restore Card and its two entry-point buttons are visible
        composeRule.waitForText("Already have a backup?")
        composeRule.onNodeWithText("Already have a backup?").assertIsDisplayed()
        composeRule.onNodeWithText("Google Drive").assertIsDisplayed()
        composeRule.onNodeWithText("Local Folder").assertIsDisplayed()
        screenshotRule.capture("01_restore_card_visible")

        // Tap Google Drive -> should navigate to in-app Data Portability screen
        composeRule.onNodeWithText("Google Drive").performClick()
        composeRule.waitForContentDescription("Back")
        screenshotRule.capture("02_drive_restore_entry")

        // Return back to Onboarding Quick Setup via in-app Back button
        composeRule.onNodeWithContentDescription("Back").performClick()
        composeRule.waitForText("Already have a backup?")
        composeRule.onNodeWithText("Local Folder").assertIsDisplayed()
        screenshotRule.capture("03_back_to_restore_card")

        LedgerInvariantAsserter.assertAllInvariants()
    }
}
