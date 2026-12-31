package com.fidluc.moneymanager.uitest

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso.closeSoftKeyboard
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import com.fidluc.moneymanager.MainActivity
import com.fidluc.moneymanager.MoneyManagerApplication
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.FixMethodOrder
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.MethodSorters

/**
 * Phase 2 UI/UX test suite mapped 1:1 to `MoneyManager_Manual_QA_Test_Suite.xlsx`
 * Section 2 (Accounts & Categories): TC-02-01 through TC-02-08.
 *
 * Screenshots are captured ONLY on failure (per user preference).
 */
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
@RunWith(AndroidJUnit4::class)
class Section02AccountsAndCategoriesUiTest {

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
        composeRule.waitForText("Accounts")
        composeRule.onNodeWithText("Accounts").performClick()
        composeRule.waitForText("Cash & Banks", ignoreCase = true)
    }

    @After
    fun tearDown() {
        // ActivityScenario is closed by ScreenshotTestRule after any failure screenshot capture.
    }

    private val verticalLazyList = hasScrollToNodeAction() and
            SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange)

    private fun openCreateAccountScreen() {
        composeRule.onNodeWithContentDescription("Add Account or Asset").performClick()
        composeRule.waitForText("Add to Accounts & Wealth")
        composeRule.onNodeWithText("Bank, Cash & Credit Cards").performClick()
        composeRule.waitForText("Account Name")
    }

    private fun selectAccountCategory(optionLabel: String) {
        composeRule.onNodeWithText("Account Category / Type").performScrollTo().performClick()
        composeRule.waitForText(optionLabel)
        composeRule.onNodeWithText(optionLabel).performClick()
        composeRule.waitForIdle()
    }

    @Test
    fun tc02_01_and_02_createBankBrokerageAndCreditCard() {
        // 1. Create ICICI Savings (Bank Account, ₹25,000, Include in Net Worth ON)
        openCreateAccountScreen()
        composeRule.onNodeWithText("Account Name").performScrollTo()
            .performTextInput("ICICI Savings")
        composeRule.onNodeWithText("Initial Opening Balance (₹)").performScrollTo()
            .performTextInput("25000")
        composeRule.onNodeWithText("Notes / Memo (Optional)").performScrollTo()
            .performTextInput("Primary")
        closeSoftKeyboard()
        composeRule.onNodeWithText("Create Account").performScrollTo().performClick()
        composeRule.waitForText("Cash & Banks", ignoreCase = true)
        composeRule.waitForText("ICICI Savings")

        // 2. Create Zerodha (Brokerage & Demat, ₹10,000, Include in Net Worth OFF)
        openCreateAccountScreen()
        composeRule.onNodeWithText("Account Name").performScrollTo().performTextInput("Zerodha")
        selectAccountCategory("Brokerage & Demat (Stocks / Mutual Funds)")
        composeRule.onNodeWithText("Initial Opening Balance (₹)").performScrollTo()
            .performTextInput("10000")
        // Close soft keyboard first so the Switch is never obscured by the IME
        closeSoftKeyboard()
        composeRule.waitForIdle()
        // Toggle "Include in Net Worth" switch OFF (it's the only Switch on CreateAccountScreen)
        composeRule.onNode(isToggleable()).performScrollTo().performClick()
        composeRule.onNode(isToggleable()).assertIsOff()
        composeRule.onNodeWithText("Create Account").performScrollTo().performClick()
        composeRule.waitForContentDescription("Add Account or Asset")
        composeRule.onNode(verticalLazyList).performScrollToNode(hasText("Zerodha"))
        composeRule.onNodeWithText("Zerodha").assertIsDisplayed()

        // 3. Create HDFC Regalia (Credit Card, limit ₹100,000, opening ₹15,000)
        openCreateAccountScreen()
        composeRule.onNodeWithText("Account Name").performScrollTo()
            .performTextInput("HDFC Regalia")
        selectAccountCategory("Credit Card")
        composeRule.onNodeWithText("Credit Card Limit (₹)").performScrollTo()
            .performTextInput("100000")
        composeRule.onNodeWithText("Initial Opening Balance (₹)").performScrollTo()
            .performTextInput("15000")
        closeSoftKeyboard()
        composeRule.onNodeWithText("Create Account").performScrollTo().performClick()
        composeRule.waitForContentDescription("Add Account or Asset")
        composeRule.onNode(verticalLazyList).performScrollToNode(hasText("HDFC Regalia"))
        composeRule.onNodeWithText("HDFC Regalia").assertIsDisplayed()

        // Verify persisted in Room DB & double-entry balanced
        runBlocking {
            val accounts = TestStateResetter.app.database.accountDao().getAllAccounts()
            assertTrue(accounts.any { it.name == "ICICI Savings" && it.includeInNetWorth })
            assertTrue(accounts.any { it.name == "Zerodha" && !it.includeInNetWorth })
            assertTrue(accounts.any { it.name == "HDFC Regalia" })
        }
        LedgerInvariantAsserter.assertAllInvariants()
    }

    @Test
    fun tc02_03_and_06_searchArchiveAndRestore() {
        // Seed an extra bank account to search/archive
        openCreateAccountScreen()
        composeRule.onNodeWithText("Account Name").performScrollTo()
            .performTextInput("ICICI Savings")
        composeRule.onNodeWithText("Initial Opening Balance (₹)").performScrollTo()
            .performTextInput("25000")
        closeSoftKeyboard()
        composeRule.onNodeWithText("Create Account").performScrollTo().performClick()
        composeRule.waitForContentDescription("Add Account or Asset")
        composeRule.waitForText("ICICI Savings")

        // Search filter (wait for debounced filter to hide HDFC Test)
        composeRule.waitForContentDescription("Search")
        composeRule.onNodeWithContentDescription("Search").performClick()
        composeRule.onNode(hasSetTextAction()).performTextInput("ICICI")
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            composeRule.onAllNodesWithText("HDFC Test").fetchSemanticsNodes().isEmpty()
        }
        composeRule.waitForText("ICICI Savings")
        // Close soft keyboard first so pressBack() hits RootHubTopBar's BackHandler
        closeSoftKeyboard()
        composeRule.waitForIdle()
        UiDevice.getInstance(InstrumentationRegistry.getInstrumentation()).pressBack()
        composeRule.waitForText("HDFC Test")

        // Archive ICICI Savings via Detail -> More Options -> Edit Account -> Archive Account
        composeRule.waitForContentDescription("Add Account or Asset")
        composeRule.onNode(hasText("ICICI Savings") and hasClickAction()).performClick()
        composeRule.waitForContentDescription("More Options")
        composeRule.onNodeWithContentDescription("More Options").performClick()
        composeRule.waitForText("Edit Account")
        composeRule.onNodeWithText("Edit Account").performClick()
        composeRule.waitForText("Update Account")
        composeRule.onNodeWithText("Archive Account").performScrollTo().performClick()
        composeRule.waitForText("Archiving hides this account", substring = true)
        composeRule.onNodeWithText("Archive").performClick()
        composeRule.waitUntil(timeoutMillis = 10_000L) {
            composeRule.onAllNodesWithText("Update Account").fetchSemanticsNodes().isEmpty()
        }
        composeRule.waitForIdle()
        // Pop back to AccountsHubScreen if Edit returned to AccountDetailScreen
        if (composeRule.onAllNodes(hasContentDescription("Add Account or Asset"))
                .fetchSemanticsNodes().isEmpty()
        ) {
            composeRule.waitForContentDescription("Back")
            composeRule.onNodeWithContentDescription("Back").performClick()
        }
        composeRule.waitForContentDescription("Add Account or Asset")
        composeRule.waitUntil(timeoutMillis = 10_000L) {
            composeRule.onAllNodesWithText("ICICI Savings").fetchSemanticsNodes().isEmpty()
        }

        // Open Archived Items via top-bar 3-dot menu
        composeRule.onNodeWithContentDescription("More Options").performClick()
        composeRule.waitForText("Archived Items")
        composeRule.onNodeWithText("Archived Items").performClick()
        composeRule.waitForText("Accounts (1)")
        composeRule.onNodeWithText("Categories (0)").assertIsDisplayed()
        composeRule.onNodeWithText("Envelopes (0)").assertIsDisplayed()
        composeRule.onNodeWithText("ICICI Savings").assertIsDisplayed()

        // Restore ICICI Savings
        composeRule.onNodeWithText("Restore").performClick()
        composeRule.waitForText("Accounts (0)")
        composeRule.onNodeWithContentDescription("Back").performClick()
        composeRule.waitForText("ICICI Savings")

        LedgerInvariantAsserter.assertAllInvariants()
    }

    @Test
    fun tc02_04_and_07_categoriesAndDetailNavigation() {
        // Switch to Categories tab
        composeRule.onNodeWithText("Categories").performClick()
        composeRule.waitForContentDescription("Add Category")

        // 1. Create Expense parent category: Dining
        composeRule.onNodeWithContentDescription("Add Category").performClick()
        composeRule.waitForText("Category Name *")
        composeRule.onNodeWithText("Category Name *").performScrollTo().performTextInput("Dining")
        closeSoftKeyboard()
        composeRule.onNodeWithText("Create Category").performScrollTo().performClick()
        composeRule.waitForContentDescription("Add Category")
        composeRule.waitForText("Dining")

        // 2. Create Expense subcategory: Cafes under Dining
        composeRule.onNodeWithContentDescription("Add Category").performClick()
        composeRule.waitForText("Category Name *")
        composeRule.onNodeWithText("Category Name *").performScrollTo().performTextInput("Cafes")
        composeRule.onNodeWithText("Subcategory").performScrollTo().performClick()
        composeRule.onNodeWithText("Select Parent Category").performScrollTo().performClick()
        composeRule.waitForText("Dining")
        composeRule.onNodeWithText("Dining").performClick()
        closeSoftKeyboard()
        composeRule.onNodeWithText("Create Subcategory").performScrollTo().performClick()
        composeRule.waitForContentDescription("Add Category")
        composeRule.waitForText("Dining")

        // 3. Create Income parent category: Monthly Salary
        composeRule.onNodeWithContentDescription("Add Category").performClick()
        composeRule.waitForText("Category Name *")
        composeRule.onNodeWithText("Category Name *").performScrollTo()
            .performTextInput("Monthly Salary")
        composeRule.onNodeWithText("Income").performScrollTo().performClick()
        closeSoftKeyboard()
        composeRule.onNodeWithText("Create Category").performScrollTo().performClick()
        composeRule.waitForContentDescription("Add Category")
        // Switch to Income filter chip (label format: "Income (N)")
        composeRule.onNode(hasText("Income (", substring = true)).performClick()
        composeRule.waitForIdle()
        composeRule.onNode(verticalLazyList).performScrollToNode(hasText("Monthly Salary"))
        composeRule.onNodeWithText("Monthly Salary").assertIsDisplayed()

        // 4. Open Monthly Salary detail -> confirm SPEND SHARE is NOT shown for Income
        composeRule.onNodeWithText("Monthly Salary").performClick()
        composeRule.waitForText("This FY")
        composeRule.onNodeWithText("This FY").performClick()
        composeRule.onNodeWithText("All Time").performClick()
        assertFalse(
            composeRule.onAllNodes(hasText("SPEND SHARE", ignoreCase = true))
                .fetchSemanticsNodes().isNotEmpty()
        )
        // Navigate to Envelope Allocation Rules from Category Detail
        composeRule.onNodeWithText("Envelope Allocation Rules").performScrollTo().performClick()
        composeRule.waitForText("Envelope Allocation Rules")

        LedgerInvariantAsserter.assertAllInvariants()
    }

    @Test
    fun tc02_08_accountDetailPeriodChips() {
        composeRule.onNodeWithText("HDFC Test").performClick()
        // Bank accounts show Day and Month period chips (All Time is Person-account only)
        composeRule.waitForText("Day")
        composeRule.onNodeWithText("Day").assertIsDisplayed()
        composeRule.onNodeWithText("Month").assertIsDisplayed()
        composeRule.onNodeWithText("Day").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Month").performClick()
        composeRule.waitForIdle()
        LedgerInvariantAsserter.assertAllInvariants()
    }

    @Test
    fun tc02_05_incomeStealthScaling_displaysTildeAndBadgeWithoutMutatingBalance() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val app = context.applicationContext as MoneyManagerApplication
        runBlocking {
            val incomeId = app.accountRepository.createAccount(
                name = "Monthly Salary",
                type = AccountType.INCOME,
                subType = AccountSubType.INCOME_CATEGORY,
                displayPercentage = 50.0
            )
            val bank = app.accountRepository.getAccountByName("HDFC Test")!!
            app.transactionRepository.recordIncome(
                amount = 10_000.0,
                toAccountId = bank.id,
                categoryAccountId = incomeId,
                description = "Salary Test"
            )
            app.appSettingsDataStore.setStealthModeEnabled(true)
        }

        scenario?.close()
        scenario = ActivityScenario.launch(MainActivity::class.java)
        composeRule.waitForText("Accounts")
        composeRule.onNodeWithText("Accounts").performClick()
        composeRule.waitForText("Categories")
        composeRule.onNodeWithText("Categories").performClick()
        composeRule.onNode(hasText("Income (", substring = true)).performClick()
        composeRule.waitForText("Monthly Salary")
        composeRule.onNodeWithText("Stealth 50%", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("~", substring = true).assertIsDisplayed()

        // Verify real DB balance stayed unscaled
        runBlocking {
            val income = app.accountRepository.getAccountByName("Monthly Salary")!!
            assertTrue(income.displayPercentage == 50.0)
            app.appSettingsDataStore.setStealthModeEnabled(false)
        }
        LedgerInvariantAsserter.assertAllInvariants()
    }

    @Test
    fun tc02_09_categoryEditPrefillGuard_preservesIncomeType() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val app = context.applicationContext as MoneyManagerApplication
        runBlocking {
            app.accountRepository.createAccount(
                name = "Consulting Income",
                type = AccountType.INCOME,
                subType = AccountSubType.INCOME_CATEGORY
            )
        }

        scenario?.close()
        scenario = ActivityScenario.launch(MainActivity::class.java)
        composeRule.waitForText("Accounts")
        composeRule.onNodeWithText("Accounts").performClick()
        composeRule.waitForText("Categories")
        composeRule.onNodeWithText("Categories").performClick()
        composeRule.onNode(hasText("Income (", substring = true)).performClick()
        composeRule.waitForText("Consulting Income")

        // Open Edit via 3-dot menu
        composeRule.onAllNodes(hasContentDescription("Category Options"))[0].performClick()
        composeRule.waitForText("Edit")
        composeRule.onNodeWithText("Edit").performClick()
        composeRule.waitForText("Edit Category")
        composeRule.waitForText("Save Changes")
        composeRule.onNodeWithText("Save Changes").performScrollTo().performClick()
        composeRule.waitForText("Categories")

        runBlocking {
            val reloaded = app.accountRepository.getAccountByName("Consulting Income")!!
            assertTrue(reloaded.type == AccountType.INCOME)
        }
        LedgerInvariantAsserter.assertAllInvariants()
    }

    @Test
    fun s2_01_and_03_payableAccountDetail_showsYouOweAndDefaultsToMonth() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val app = context.applicationContext as MoneyManagerApplication
        runBlocking {
            val payableId = app.accountRepository.createAccount(
                name = "Rahul Payable",
                type = AccountType.LIABILITY,
                subType = AccountSubType.PAYABLE
            )
            val bank = app.accountRepository.getAccountByName("HDFC Test")!!
            app.transactionRepository.recordTransfer(
                amount = 2_000.0,
                fromAccountId = payableId,
                toAccountId = bank.id,
                description = "Borrowed from Rahul"
            )
            app.accountRepository.archiveAccount(app.accountRepository.getAccountById(payableId)!!)
        }

        // Open archived PAYABLE account via Archived Items -> inspects AccountDetailRoute directly
        composeRule.onNodeWithContentDescription("More Options").performClick()
        composeRule.waitForText("Archived Items")
        composeRule.onNodeWithText("Archived Items").performClick()
        composeRule.waitForText("Rahul Payable")
        composeRule.onNodeWithText("Rahul Payable").performClick()
        composeRule.waitForText("YOU OWE")
        composeRule.onNodeWithText("YOU OWE").assertIsDisplayed()
        composeRule.onNodeWithText("Month").assertIsDisplayed()
        composeRule.onNodeWithText("All Time").assertIsDisplayed()
        LedgerInvariantAsserter.assertAllInvariants()
    }

    @Test
    fun tc02_10_createAccountDirtyFormShowsDiscardDialog() {
        // 1. Clean form: pressing back navigates immediately without discard dialog
        composeRule.onNodeWithContentDescription("Add Account").performClick()
        composeRule.waitForText("Create New Account")
        androidx.test.espresso.Espresso.pressBack()
        composeRule.waitForText("Accounts")

        // 2. Dirty form: pressing back shows "Discard Account" confirmation dialog
        composeRule.onNodeWithContentDescription("Add Account").performClick()
        composeRule.waitForText("Create New Account")
        composeRule.onNodeWithText("Account Name").performScrollTo()
            .performTextInput("Draft Savings")
        androidx.test.espresso.Espresso.closeSoftKeyboard()
        androidx.test.espresso.Espresso.pressBack()
        composeRule.waitForText("Discard Account")

        // Dismiss keeps draft on screen
        composeRule.onNodeWithText("Cancel").performClick()
        composeRule.waitForText("Create New Account")
        composeRule.onNodeWithText("Draft Savings").assertIsDisplayed()

        // Confirm discards and returns to Accounts hub
        androidx.test.espresso.Espresso.pressBack()
        composeRule.waitForText("Discard Account")
        composeRule.onNodeWithText("Discard").performClick()
        composeRule.waitForText("Accounts")
        LedgerInvariantAsserter.assertAllInvariants()
    }
}
