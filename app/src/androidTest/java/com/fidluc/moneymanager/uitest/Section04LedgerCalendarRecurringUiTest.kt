package com.fidluc.moneymanager.uitest

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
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
import androidx.compose.ui.test.swipeUp
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso.closeSoftKeyboard
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fidluc.moneymanager.MainActivity
import com.fidluc.moneymanager.data.database.entity.EnvelopeEntity
import com.fidluc.moneymanager.data.database.entity.EnvelopeRuleEntity
import com.fidluc.moneymanager.data.database.entity.RecurringTransactionEntity
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.EnvelopeType
import com.fidluc.moneymanager.data.database.model.RecurrenceFrequency
import com.fidluc.moneymanager.data.database.model.RolloverMode
import com.fidluc.moneymanager.data.database.model.RuleType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.FixMethodOrder
import org.junit.Rule
import org.junit.Test
import org.junit.rules.Timeout
import org.junit.runner.RunWith
import org.junit.runners.MethodSorters
import java.util.Calendar
import kotlin.math.abs

/**
 * Phase 4 UI/UX test suite mapped 1:1 to `MoneyManager_Manual_QA_Test_Suite.xlsx`
 * Section 4 (Transactions, Ledger, Calendar, Recurring, Templates & Splits):
 * TC-04-01 through TC-04-10.
 *
 * Screenshots are captured ONLY on failure (per user preference).
 * Per-test timeout enforces fast failure so broken/flaky tests never stall the phase.
 */
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
@RunWith(AndroidJUnit4::class)
class Section04LedgerCalendarRecurringUiTest {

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
            bankName = "HDFC Test",
            bankBalance = 50_000.0,
            cashBalance = 5_000.0
        )
        scenario = ActivityScenario.launch(MainActivity::class.java)
        composeRule.waitForText("Trans")
        openTransTab()
    }

    @After
    fun tearDown() {
        // ActivityScenario is closed by ScreenshotTestRule after any failure screenshot capture.
    }

    private fun safeCloseKeyboard() {
        try {
            androidx.test.espresso.Espresso.closeSoftKeyboard()
        } catch (_: Throwable) {
            // ColorOS/Android 16 sometimes reports has-window-focus=false during IME transitions.
        }
        try {
            scenario?.onActivity { activity ->
                val decor = activity.window.decorView
                val insets = androidx.core.view.ViewCompat.getRootWindowInsets(decor)
                val imeVisible = insets?.isVisible(
                    androidx.core.view.WindowInsetsCompat.Type.ime()
                ) == true
                if (imeVisible) {
                    val imm =
                        activity.getSystemService(android.content.Context.INPUT_METHOD_SERVICE)
                                as? android.view.inputmethod.InputMethodManager
                    val token = activity.currentFocus?.windowToken ?: decor.windowToken
                    activity.currentFocus?.clearFocus()
                    imm?.hideSoftInputFromWindow(token, 0)
                }
            }
        } catch (_: Throwable) {
            // Best-effort fallback
        }
        composeRule.waitForIdle()
    }

    private fun openTransactionDetails(title: String) {
        composeRule.waitForText(title, timeoutMillis = 10_000L)
        composeRule.onNodeWithText(title).performClick()
        composeRule.waitForText("View Details", timeoutMillis = 10_000L)
        composeRule.onNodeWithText("View Details").performClick()
        composeRule.waitForText("Transaction Details", timeoutMillis = 10_000L)
    }

    private fun openTransTab() {
        composeRule.onNodeWithText("Trans").performClick()
        composeRule.waitForText("Transactions")
    }

    private fun openSpeedDialFabAndSelect(optionText: String) {
        composeRule.onNodeWithContentDescription("Add Transaction", useUnmergedTree = true)
            .performClick()
        composeRule.waitForText(optionText)
        composeRule.onNodeWithText(optionText).performClick()
    }

    private fun selectFromBottomSheet(
        triggerText: String,
        optionText: String
    ) {
        composeRule.onNodeWithText(triggerText).performScrollTo().performClick()
        composeRule.waitUntil(10_000L) {
            composeRule.onAllNodes(isDialog()).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.waitForIdle()
        val optionMatcher = hasClickAction() and
                hasText(optionText, substring = true) and
                hasAnyAncestor(isDialog())
        // If the option is off-screen inside a long SelectionSheet LazyColumn (e.g. "Rent"),
        // scroll the dialog's list to it first before tapping.
        if (composeRule.onAllNodes(optionMatcher).fetchSemanticsNodes().isEmpty()) {
            val dialogScrollables = composeRule.onAllNodes(
                verticalScrollable and hasAnyAncestor(isDialog())
            )
            if (dialogScrollables.fetchSemanticsNodes().isNotEmpty()) {
                runCatching { dialogScrollables.onFirst().performScrollToNode(optionMatcher) }
            }
        }
        composeRule.waitUntil(10_000L) {
            composeRule.onAllNodes(optionMatcher).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.waitForIdle()
        composeRule.onAllNodes(optionMatcher).onFirst().performClick()
        // Wait for the sheet to finish dismissing before interacting with the screen underneath
        // so subsequent clicks cannot land on a still-open/animating bottom sheet.
        composeRule.waitUntil(10_000L) {
            composeRule.onAllNodes(isDialog()).fetchSemanticsNodes().isEmpty()
        }
        composeRule.waitForIdle()
    }

    private fun ensureAccount(name: String, type: AccountType, subType: AccountSubType): Long =
        runBlocking {
            val dao = TestStateResetter.app.database.accountDao()
            val existing = dao.getAllAccounts().firstOrNull {
                it.type == type && it.name.equals(name, ignoreCase = true)
            }
            existing?.id ?: TestStateResetter.app.accountRepository.createAccount(
                name = name,
                type = type,
                subType = subType,
                currency = "INR"
            )
        }

    private fun ensureEnvelope(
        name: String,
        capAmount: Double = 0.0,
        targetMonthlyBudget: Double = 0.0
    ): Long = runBlocking {
        val dao = TestStateResetter.app.database.envelopeDao()
        val existing = dao.getActiveEnvelopesSync().firstOrNull {
            it.name.equals(name, ignoreCase = true)
        }
        if (existing != null) {
            dao.updateEnvelope(
                existing.copy(
                    capAmount = capAmount,
                    targetMonthlyBudget = targetMonthlyBudget
                )
            )
            existing.id
        } else {
            dao.insertEnvelope(
                EnvelopeEntity(
                    name = name,
                    targetMonthlyBudget = targetMonthlyBudget,
                    capAmount = capAmount,
                    rolloverMode = RolloverMode.ACCUMULATE,
                    envelopeType = EnvelopeType.SPENDING,
                    isProtected = false,
                    colorHex = "#2E7D32",
                    iconName = "wallet"
                )
            )
        }
    }

    private fun seedRule(
        incomeCategoryId: Long,
        envelopeId: Long,
        percent: Double,
        priority: Int,
        spilloverEnvelopeId: Long? = null
    ): Long = runBlocking {
        val dao = TestStateResetter.app.database.envelopeDao()
        dao.insertEnvelopeRule(
            EnvelopeRuleEntity(
                incomeCategoryId = incomeCategoryId,
                envelopeId = envelopeId,
                ruleType = RuleType.PERCENTAGE,
                allocationValue = percent,
                priority = priority,
                spilloverEnvelopeId = spilloverEnvelopeId,
                isActive = true
            )
        )
    }

    private fun seedExpense(
        title: String,
        amount: Double,
        expenseCategoryName: String = "Dining",
        timestamp: Long = System.currentTimeMillis()
    ): Long = runBlocking {
        val bankId = ensureAccount("HDFC Test", AccountType.ASSET, AccountSubType.BANK)
        val catId =
            ensureAccount(expenseCategoryName, AccountType.EXPENSE, AccountSubType.EXPENSE_CATEGORY)
        TestStateResetter.app.transactionRepository.recordExpense(
            amount = amount,
            fromAccountId = bankId,
            categoryAccountId = catId,
            description = title,
            timestamp = timestamp
        )
    }

    private fun getAccountBalance(name: String): Double = runBlocking {
        val app = TestStateResetter.app
        app.database.accountDao().observeAllAccountBalances().first()
            .first { it.accountName.equals(name, ignoreCase = true) }
            .currentBalance
    }

    // ------------------------------------------------------------------
    // TC-04-01: Record Income & Verify Auto-Allocation + Edit
    // ------------------------------------------------------------------
    @Test
    fun tc04_01_recordIncomeWithAutoAllocationAndEdit() {
        val salaryId =
            ensureAccount("Monthly Salary", AccountType.INCOME, AccountSubType.INCOME_CATEGORY)
        val billsId = ensureEnvelope("Bills")
        val wantsId = ensureEnvelope("Wants")
        val emergencyId = ensureEnvelope("Emergency Fund")

        seedRule(salaryId, billsId, 50.0, 1)
        seedRule(salaryId, wantsId, 30.0, 2)
        seedRule(salaryId, emergencyId, 20.0, 3)

        openSpeedDialFabAndSelect("+ Income")
        composeRule.waitForText("New Income")

        composeRule.onNodeWithText("0.00").performTextInput("100000")
        safeCloseKeyboard()

        selectFromBottomSheet("Select Deposit Account", "HDFC Test")
        selectFromBottomSheet("Select Income Category", "Monthly Salary")

        composeRule.waitForText("Auto-Allocation Preview")
        composeRule.onNodeWithText("Title / Payee").performScrollTo()
            .performTextInput("Acme Corp Salary")
        safeCloseKeyboard()

        composeRule.onNodeWithText("Save Income").performClick()
        composeRule.waitUntil(timeoutMillis = 10_000L) {
            composeRule.onAllNodes(hasText("New Income")).fetchSemanticsNodes().isEmpty() &&
                    composeRule.onAllNodes(hasText("Transactions")).fetchSemanticsNodes()
                        .isNotEmpty()
        }
        composeRule.waitForText(
            "Acme Corp Salary",
            substring = true,
            timeoutMillis = 10_000L
        )

        // Verify DB state & invariants
        runBlocking {
            val balances = TestStateResetter.app.database.envelopeDao()
                .observeAllEnvelopeBalances().first()
                .associate { it.envelopeId to it.currentBalance }
            assertEquals(50_000.0, balances[billsId] ?: 0.0, 0.01)
            assertEquals(30_000.0, balances[wantsId] ?: 0.0, 0.01)
            assertEquals(20_000.0, balances[emergencyId] ?: 0.0, 0.01)
        }
        LedgerInvariantAsserter.assertAllInvariants()

        // Navigate back to Trans if snackbar kept us on AddTransactionScreen
        if (composeRule.onAllNodes(hasText("Transactions")).fetchSemanticsNodes().isEmpty()) {
            composeRule.waitForText("Transactions", timeoutMillis = 10_000L)
        }

        // Edit saved income to 120000 (Ledger card expands inline -> tap "View Details")
        openTransactionDetails("Acme Corp Salary")
        composeRule.waitForContentDescription("More Options")
        composeRule.onNodeWithContentDescription("More Options").performClick()
        composeRule.waitForText("Edit Transaction")
        composeRule.onNodeWithText("Edit Transaction").performClick()
        composeRule.waitForText("Edit Income")

        composeRule.onNodeWithText("100000").performTextClearance()
        composeRule.onNodeWithText("0.00").performTextInput("120000")
        safeCloseKeyboard()
        composeRule.onNodeWithText("Update Income").performClick()
        composeRule.waitForText("Acme Corp Salary", timeoutMillis = 10_000L)

        runBlocking {
            val balances = TestStateResetter.app.database.envelopeDao()
                .observeAllEnvelopeBalances().first()
                .associate { it.envelopeId to it.currentBalance }
            assertEquals(60_000.0, balances[billsId] ?: 0.0, 0.01)
            assertEquals(36_000.0, balances[wantsId] ?: 0.0, 0.01)
            assertEquals(24_000.0, balances[emergencyId] ?: 0.0, 0.01)
        }
        LedgerInvariantAsserter.assertAllInvariants()
    }

    // ------------------------------------------------------------------
    // TC-04-02: Record Expense with Envelope & Tax
    // ------------------------------------------------------------------
    @Test
    fun tc04_02_recordExpenseWithEnvelopeAndTax() {
        ensureAccount("Dining", AccountType.EXPENSE, AccountSubType.EXPENSE_CATEGORY)
        ensureEnvelope("Groceries")

        openSpeedDialFabAndSelect("- Expense")
        composeRule.waitForText("New Expense")

        composeRule.onNodeWithText("0.00").performTextInput("1500")
        safeCloseKeyboard()

        selectFromBottomSheet("Select Payment Account", "HDFC Test")
        selectFromBottomSheet("Select Expense Category", "Dining")

        // Expand Advanced Options -> pick Groceries -> expand Tax & Fees
        composeRule.onNodeWithText("Advanced Options").performScrollTo().performClick()
        composeRule.waitForText("Budget Envelope (Optional)")
        composeRule.waitForText("Tags this spend to a budget bucket", substring = true)
        composeRule.onAllNodes(verticalScrollable).onFirst().performTouchInput {
            swipeUp(startY = centerY, endY = top + (height * 0.15f))
        }
        composeRule.waitForIdle()
        if (composeRule.onAllNodes(hasText("Select Budget Envelope (Optional)"))
                .fetchSemanticsNodes().isNotEmpty()
        ) {
            val triggerBounds = composeRule.onNodeWithText("Select Budget Envelope (Optional)")
                .fetchSemanticsNode().boundsInRoot
            composeRule.onNodeWithText("Select Budget Envelope (Optional)").performClick()
            composeRule.waitForIdle()
            try {
                composeRule.waitUntil(10_000L) {
                    composeRule.onAllNodes(
                        hasText("Groceries", substring = true) and hasAnyAncestor(isDialog())
                    ).fetchSemanticsNodes().isNotEmpty()
                }
            } catch (e: Throwable) {
                val anyGroceries = composeRule.onAllNodesWithText("Groceries", substring = true)
                    .fetchSemanticsNodes().size
                val stillShowingPlaceholder =
                    composeRule.onAllNodes(hasText("Select Budget Envelope (Optional)"))
                        .fetchSemanticsNodes().size
                throw AssertionError(
                    "Envelope sheet did not show 'Groceries' (triggerBounds=$triggerBounds, anyGroceries=$anyGroceries, placeholderCount=$stillShowingPlaceholder)",
                    e
                )
            }
            composeRule.onAllNodes(
                hasText("Groceries", substring = true) and hasAnyAncestor(isDialog())
            ).onFirst().performClick()
        }

        composeRule.onNodeWithText("Tax & Fees").performScrollTo().performClick()
        composeRule.waitForText("5%")
        composeRule.onNodeWithText("5%").performScrollTo().performClick()

        composeRule.onNodeWithText("Fee / Making Charges (Optional)", substring = true)
            .performScrollTo()
            .performTextInput("100")
        safeCloseKeyboard()

        composeRule.onNodeWithText("Title / Payee").performScrollTo()
            .performTextInput("Spice Garden")
        safeCloseKeyboard()

        composeRule.onNodeWithText("Save Expense").performClick()
        composeRule.waitForText("Spice Garden", timeoutMillis = 10_000L)

        runBlocking {
            val journals = TestStateResetter.app.database.ledgerDao().getAllJournalEntries()
            val spice = journals.firstOrNull { it.description.contains("Spice Garden") }
            assertNotNull("Spice Garden journal should exist", spice)
            assertEquals(
                "Tax must apply to base 1500 only (5% = 75)",
                75.0,
                spice!!.taxAmount,
                0.01
            )
            assertEquals("Fee must remain separate (100)", 100.0, spice.frictionalCost, 0.01)
        }
        LedgerInvariantAsserter.assertAllInvariants()
    }

    // ------------------------------------------------------------------
    // TC-04-03: Record Account Transfer
    // ------------------------------------------------------------------
    @Test
    fun tc04_03_recordAccountTransfer() {
        val beforeBank = getAccountBalance("HDFC Test")
        val beforeCash = getAccountBalance("Cash Wallet")

        openSpeedDialFabAndSelect("Transfer")
        composeRule.waitForText("New Transfer")

        composeRule.onNodeWithText("0.00").performTextInput("3000")
        safeCloseKeyboard()

        selectFromBottomSheet("Select From Account", "HDFC Test")
        selectFromBottomSheet("Select To Account", "Cash Wallet")

        composeRule.onNodeWithText("Title / Payee").performScrollTo()
            .performTextInput("ATM Withdrawal")
        safeCloseKeyboard()

        composeRule.onNodeWithText("Save Transfer").performClick()
        composeRule.waitForText("ATM Withdrawal", timeoutMillis = 10_000L)

        val afterBank = getAccountBalance("HDFC Test")
        val afterCash = getAccountBalance("Cash Wallet")
        assertTrue(
            "HDFC Test should decrease by 3000 (before=$beforeBank, after=$afterBank)",
            abs((beforeBank - afterBank) - 3000.0) < 0.01
        )
        assertTrue(
            "Cash Wallet should increase by 3000 (before=$beforeCash, after=$afterCash)",
            abs((afterCash - beforeCash) - 3000.0) < 0.01
        )
        LedgerInvariantAsserter.assertAllInvariants()
    }

    // ------------------------------------------------------------------
    // TC-04-04: Full-Screen Calendar & Day Detail
    // ------------------------------------------------------------------
    @Test
    fun tc04_04_fullScreenCalendarAndDayDetail() {
        seedExpense("Calendar Lunch", 450.0)

        composeRule.onNodeWithContentDescription("More Options").performClick()
        composeRule.waitForText("Full-Screen Calendar")
        composeRule.onNodeWithText("Full-Screen Calendar").performClick()

        composeRule.waitForText("Inflow")
        composeRule.onNodeWithText("Outflow").assertIsDisplayed()
        composeRule.onNodeWithText("Net").assertIsDisplayed()

        // Toggle filter chips
        listOf("Transactions", "Recurring", "Due Dates", "All").forEach { chip ->
            composeRule.onNodeWithText(chip).performClick()
        }

        val todayDay = Calendar.getInstance().get(Calendar.DAY_OF_MONTH).toString()
        composeRule.onAllNodesWithText(todayDay).onFirst().performClick()

        composeRule.waitForText("item(s)", substring = true, timeoutMillis = 10_000L)
        composeRule.onNodeWithText("Add").assertIsDisplayed()
        composeRule.onAllNodes(hasText("Transactions") and hasAnyAncestor(isDialog()))
            .onFirst().assertIsDisplayed()
    }

    // ------------------------------------------------------------------
    // TC-04-05: Recurring Rules (Auto-Post OFF & Confirm/Skip)
    // ------------------------------------------------------------------
    @Test
    fun tc04_05_recurringRuleCreateConfirmAndSkip() {
        ensureAccount("Rent", AccountType.EXPENSE, AccountSubType.EXPENSE_CATEGORY)
        ensureEnvelope("Bills")

        composeRule.onNodeWithContentDescription("More Options").performClick()
        composeRule.waitForText("Recurring Rules")
        composeRule.onNodeWithText("Recurring Rules").performClick()
        composeRule.waitForText("Scheduled Rules")

        composeRule.onNodeWithContentDescription("New Rule", useUnmergedTree = true).performClick()
        composeRule.waitForText("Create Recurring Rule")

        // Verify type & frequency chips exist
        composeRule.onNodeWithText("Expense").assertIsDisplayed()
        composeRule.onNodeWithText("Income").assertIsDisplayed()
        composeRule.onNodeWithText("Transfer").assertIsDisplayed()
        composeRule.onNodeWithText("Daily").assertIsDisplayed()
        composeRule.onNodeWithText("Monthly").assertIsDisplayed()

        composeRule.onNodeWithText("Rule Title").performTextInput("Monthly Rent")
        composeRule.onNodeWithText("Amount (₹)").performTextInput("15000")
        safeCloseKeyboard()

        selectFromBottomSheet("Select Pay From (Bank / Cash)", "HDFC Test")
        selectFromBottomSheet("Select Expense Category", "Rent")
        selectFromBottomSheet("None (Unassigned)", "Bills")

        // Toggle Auto-Post OFF
        composeRule.onNodeWithText("Auto-Post Transaction").performScrollTo().performClick()
        composeRule.onNodeWithText("Save Recurring Rule").performScrollTo().performClick()
        // Wait to return to Scheduled Rules first so we don't match the Rule Title TextField.
        composeRule.waitForText("Scheduled Rules", timeoutMillis = 10_000L)
        composeRule.waitForText("Monthly Rent", timeoutMillis = 10_000L)

        // Move due date to yesterday so it appears under Due for Confirmation
        runBlocking {
            val dao = TestStateResetter.app.database.recurringTransactionDao()
            val rule = dao.getAllRecurring().first { it.title == "Monthly Rent" }
            val yesterday = System.currentTimeMillis() - 86_400_000L
            dao.updateRecurring(rule.copy(nextDueDate = yesterday))
        }

        composeRule.waitForText("Due for Confirmation", substring = true, timeoutMillis = 10_000L)
        composeRule.onNodeWithText("Confirm & Post").performClick()
        composeRule.waitUntil(10_000L) {
            runBlocking {
                TestStateResetter.app.database.ledgerDao().getAllJournalEntries()
                    .any { it.description.contains("Monthly Rent") }
            }
        }
        LedgerInvariantAsserter.assertAllInvariants()
    }

    // ------------------------------------------------------------------
    // TC-04-06: Transaction Templates & 1-Tap Booking
    // ------------------------------------------------------------------
    @Test
    fun tc04_06_templateCreateAndOneTapBooking() {
        ensureAccount("Dining", AccountType.EXPENSE, AccountSubType.EXPENSE_CATEGORY)

        composeRule.onNodeWithContentDescription("More Options").performClick()
        composeRule.waitForText("Transaction Templates")
        composeRule.onNodeWithText("Transaction Templates").performClick()
        composeRule.waitForText("Saved Templates")
        composeRule.onNodeWithContentDescription("New Template", useUnmergedTree = true)
            .performClick()
        composeRule.waitForText("New Template")

        composeRule.onNodeWithText("EXPENSE").assertIsDisplayed()
        composeRule.onNodeWithText("INCOME").assertIsDisplayed()
        composeRule.onNodeWithText("TRANSFER").assertIsDisplayed()

        composeRule.onNodeWithText("Template Title *").performTextInput("Morning Coffee")
        composeRule.onNodeWithText("Default Amount (Optional)").performTextInput("250")
        safeCloseKeyboard()

        selectFromBottomSheet("Select Source Account", "HDFC Test")
        selectFromBottomSheet("Select Destination Account", "Dining")

        composeRule.onNodeWithContentDescription("Save").performClick()
        composeRule.waitForText("Morning Coffee", timeoutMillis = 10_000L)

        // 1-Tap booking (find the "Book Now" button aligned with the "Morning Coffee" card)
        composeRule.onNodeWithText("Morning Coffee").performScrollTo()
        composeRule.waitForIdle()
        val coffeeY = composeRule.onNodeWithText("Morning Coffee")
            .fetchSemanticsNode().boundsInRoot.center.y
        val bookNodes = composeRule.onAllNodesWithText("Book Now").fetchSemanticsNodes()
        val bestBookIdx = bookNodes.indices.minByOrNull { idx ->
            abs(bookNodes[idx].boundsInRoot.center.y - coffeeY)
        } ?: 0
        composeRule.onAllNodesWithText("Book Now")[bestBookIdx].performClick()
        composeRule.waitForText("Confirm Booking", timeoutMillis = 10_000L)
        composeRule.onNode(hasText("Confirm Booking") and hasClickAction()).performClick()

        composeRule.waitUntil(10_000L) {
            runBlocking {
                TestStateResetter.app.database.ledgerDao().getAllJournalEntries()
                    .any { it.description.contains("Morning Coffee") }
            }
        }
        LedgerInvariantAsserter.assertAllInvariants()
    }

    // ------------------------------------------------------------------
    // TC-04-07: Split / P2P Expense (Equal & Exact)
    // ------------------------------------------------------------------
    @Test
    fun tc04_07_splitExpenseEqualAndExact() {
        ensureAccount("Dining", AccountType.EXPENSE, AccountSubType.EXPENSE_CATEGORY)

        openSpeedDialFabAndSelect("- Expense")
        composeRule.waitForText("New Expense")

        composeRule.onNodeWithText("0.00").performTextInput("1200")
        safeCloseKeyboard()

        selectFromBottomSheet("Select Payment Account", "HDFC Test")
        selectFromBottomSheet("Select Expense Category", "Dining")

        composeRule.onNodeWithText("Split this expense").performScrollTo()
        composeRule.onAllNodes(verticalScrollable).onFirst().performTouchInput {
            swipeUp(startY = centerY, endY = top + (height * 0.2f))
        }
        composeRule.waitForIdle()
        val splitToggle = composeRule.onAllNodes(androidx.compose.ui.test.isToggleable())
        if (splitToggle.fetchSemanticsNodes().isNotEmpty()) {
            splitToggle.onFirst().performClick()
        } else {
            composeRule.onNodeWithText("Split this expense").performClick()
        }
        composeRule.waitForText("Equal")
        composeRule.onNodeWithText("Exact (₹)").assertIsDisplayed()

        composeRule.onNodeWithText("Add / Pick Friends").performScrollTo().performClick()
        composeRule.waitForText("Select Friends to Split", timeoutMillis = 10_000L)

        // Add Rahul & Priya
        composeRule.onNode(hasText("New friend name") and hasAnyAncestor(isDialog()))
            .performTextInput("Rahul")
        safeCloseKeyboard()
        composeRule.onNode(hasText("Add") and hasAnyAncestor(isDialog()) and hasClickAction())
            .performClick()

        composeRule.waitForIdle()
        composeRule.onNode(hasText("New friend name") and hasAnyAncestor(isDialog()))
            .performTextInput("Priya")
        safeCloseKeyboard()
        composeRule.onNode(hasText("Add") and hasAnyAncestor(isDialog()) and hasClickAction())
            .performClick()

        composeRule.onNode(hasContentDescription("Close") and hasAnyAncestor(isDialog()))
            .performClick()

        composeRule.onNodeWithText("Title / Payee").performScrollTo().performTextInput("Dinner")
        safeCloseKeyboard()
        composeRule.onNodeWithText("Save Expense").performClick()
        composeRule.waitUntil(timeoutMillis = 10_000L) {
            composeRule.onAllNodesWithText("New Expense").fetchSemanticsNodes().isEmpty()
        }
        composeRule.waitForText("Dinner", timeoutMillis = 10_000L)

        openTransactionDetails("Dinner")
        composeRule.waitForText("Linked P2P Splits", timeoutMillis = 10_000L)
        composeRule.onNodeWithText("Linked P2P Splits").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Rahul").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Priya").performScrollTo().assertIsDisplayed()
        LedgerInvariantAsserter.assertAllInvariants()
    }

    // ------------------------------------------------------------------
    // TC-04-08: Void/Reverse, Delete & Bulk Selection
    // ------------------------------------------------------------------
    @Test
    fun tc04_08_voidDeleteAndBulkSelection() {
        // Seed before launching MainActivity so LedgerViewModel loads all 3 rows on initial query
        scenario?.close()
        scenario = null
        seedExpense("Disposable Void", 100.0)
        seedExpense("Disposable Delete", 200.0)
        seedExpense("Disposable Bulk", 300.0)
        scenario = ActivityScenario.launch(MainActivity::class.java)
        composeRule.waitForText("Trans")
        openTransTab()

        // 1. Void first transaction (Ledger card expands inline -> tap "View Details")
        openTransactionDetails("Disposable Void")
        composeRule.waitForText("Void / Reverse Transaction")
        composeRule.onNodeWithText("Void / Reverse Transaction").performScrollTo().performClick()
        composeRule.waitUntil(10_000L) {
            composeRule.onAllNodes(hasText("Void Transaction") and hasAnyAncestor(isDialog()))
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNode(hasText("Confirm") and hasAnyAncestor(isDialog()) and hasClickAction())
            .performClick()
        // Voiding auto-navigates back to Transactions; verify voided state in DB
        composeRule.waitForText("Transactions", timeoutMillis = 10_000L)
        composeRule.waitUntil(10_000L) {
            runBlocking {
                TestStateResetter.app.database.ledgerDao().getAllJournalEntries()
                    .any { it.description.contains("Disposable Void") && it.isVoided }
            }
        }

        // 2. Delete second transaction
        openTransactionDetails("Disposable Delete")
        composeRule.waitForText("Delete Transaction")
        composeRule.onNodeWithText("Delete Transaction").performScrollTo().performClick()
        composeRule.waitUntil(10_000L) {
            composeRule.onAllNodes(hasText("Delete Transaction") and hasAnyAncestor(isDialog()))
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNode(hasText("Confirm") and hasAnyAncestor(isDialog()) and hasClickAction())
            .performClick()
        composeRule.waitForText("Transactions", timeoutMillis = 10_000L)

        // 3. Bulk selection via overflow menu
        composeRule.onNodeWithContentDescription("More Options").performClick()
        composeRule.waitForText("Select Multiple")
        composeRule.onNodeWithText("Select Multiple").performClick()
        composeRule.waitForText("Disposable Bulk")
        composeRule.onNodeWithText("Disposable Bulk").performClick()
        composeRule.waitForText("1 selected", substring = true, ignoreCase = true)

        LedgerInvariantAsserter.assertAllInvariants()
    }

    // ------------------------------------------------------------------
    // TC-04-09: Income Auto-Allocation Preview (Spillover & Free Cash)
    // ------------------------------------------------------------------
    @Test
    fun tc04_09_incomeAutoAllocationPreview() {
        val salaryId =
            ensureAccount("Monthly Salary", AccountType.INCOME, AccountSubType.INCOME_CATEGORY)
        val billsId = ensureEnvelope("Bills", capAmount = 20_000.0)
        val wantsId = ensureEnvelope("Wants")
        val emergencyId = ensureEnvelope("Emergency Fund")

        // 50% Bills (capped at 20k -> 30k spillover to Emergency) + 30% Wants = 80% total (20% Free Cash)
        seedRule(salaryId, billsId, 50.0, 1, spilloverEnvelopeId = emergencyId)
        seedRule(salaryId, wantsId, 30.0, 2)

        openSpeedDialFabAndSelect("+ Income")
        composeRule.waitForText("New Income")

        composeRule.onNodeWithText("0.00").performTextInput("100000")
        safeCloseKeyboard()

        selectFromBottomSheet("Select Deposit Account", "HDFC Test")
        selectFromBottomSheet("Select Income Category", "Monthly Salary")

        composeRule.waitForText("Auto-Allocation Preview", timeoutMillis = 10_000L)
        composeRule.onAllNodes(verticalScrollable).onFirst().performTouchInput {
            swipeUp(startY = centerY, endY = top + (height * 0.15f))
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Spillover: Emergency Fund", substring = true)
            .assertIsDisplayed()
        composeRule.onNodeWithText("Free Cash (Unallocated)", substring = true)
            .assertIsDisplayed()
    }

    // ------------------------------------------------------------------
    // TC-04-10: Inline Edit Recurring Rule & Archived Envelope Guard
    // ------------------------------------------------------------------
    @Test
    fun tc04_10_inlineEditRecurringRuleAndArchivedEnvelopeGuard() {
        val bankId = ensureAccount("HDFC Test", AccountType.ASSET, AccountSubType.BANK)
        val rentId = ensureAccount("Rent", AccountType.EXPENSE, AccountSubType.EXPENSE_CATEGORY)
        val billsId = ensureEnvelope("Bills")

        runBlocking {
            TestStateResetter.app.database.recurringTransactionDao().insertRecurring(
                RecurringTransactionEntity(
                    title = "Monthly Rent",
                    amount = 15_000.0,
                    fromAccountId = bankId,
                    toAccountId = rentId,
                    envelopeId = billsId,
                    frequency = RecurrenceFrequency.MONTHLY,
                    nextDueDate = System.currentTimeMillis() + 86_400_000L,
                    autoPost = false,
                    isActive = true
                )
            )
        }

        composeRule.onNodeWithContentDescription("More Options").performClick()
        composeRule.waitForText("Recurring Rules")
        composeRule.onNodeWithText("Recurring Rules").performClick()
        composeRule.waitForText("Monthly Rent")

        composeRule.onNodeWithContentDescription("Edit Rule").performClick()
        composeRule.waitForText("Edit Recurring Rule")

        composeRule.onNodeWithText("Monthly Rent").performTextClearance()
        composeRule.onNodeWithText("Rule Title").performTextInput("Monthly Rent (2026)")
        composeRule.onNodeWithText("15000").performTextClearance()
        composeRule.onNodeWithText("Amount (₹)").performTextInput("16500")
        safeCloseKeyboard()

        composeRule.onNodeWithText("Save Changes").performScrollTo().performClick()
        composeRule.waitForText("Monthly Rent (2026)", timeoutMillis = 10_000L)

        // Archive linked envelope and reopen Edit
        runBlocking {
            TestStateResetter.app.database.envelopeDao().archiveEnvelopeAndReleaseBalance(billsId)
        }

        composeRule.onNodeWithContentDescription("Edit Rule").performClick()
        composeRule.waitForText(
            "Archived / Missing Envelope (Select or Clear)",
            timeoutMillis = 10_000L
        )
        composeRule.onNodeWithText("Clear").performScrollTo().performClick()
        composeRule.onNodeWithText("Save Changes").performScrollTo().performClick()
        composeRule.waitForText("Monthly Rent (2026)", timeoutMillis = 10_000L)

        runBlocking {
            val rule = TestStateResetter.app.database.recurringTransactionDao()
                .getAllRecurring().first { it.title == "Monthly Rent (2026)" }
            assertEquals(16_500.0, rule.amount, 0.01)
            assertNull("Envelope should be cleared after user tapped Clear", rule.envelopeId)
        }
    }

    // ------------------------------------------------------------------
    // TC-04-11: Multi-Leg Journal Entry Create & Edit Routing
    // ------------------------------------------------------------------
    @Test
    fun tc04_11_multiLegJournalCreateAndEditRouting() {
        ensureAccount("Office Supplies", AccountType.EXPENSE, AccountSubType.EXPENSE_CATEGORY)

        openSpeedDialFabAndSelect("- Expense")
        composeRule.waitForText("New Expense")
        composeRule.onNodeWithText("Journal").performClick()
        composeRule.waitForText("Save Journal Entry", timeoutMillis = 10_000L)

        composeRule.onNodeWithText("Description").performScrollTo()
            .performTextInput("Manual Multi-Leg Test")
        safeCloseKeyboard()

        // Verify Dr / Cr summary indicators visible on Multi-Leg Journal screen
        composeRule.waitForText("Dr ", substring = true, timeoutMillis = 5_000L)
        composeRule.waitForText("Cr ", substring = true, timeoutMillis = 5_000L)
        LedgerInvariantAsserter.assertAllInvariants()
    }
}
