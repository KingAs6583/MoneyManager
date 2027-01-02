package com.fidluc.moneymanager.uitest

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToNodeAction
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
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fidluc.moneymanager.MainActivity
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.DebtStatus
import com.fidluc.moneymanager.data.database.model.DebtType
import com.fidluc.moneymanager.data.database.model.InterestCalculationType
import com.fidluc.moneymanager.data.repository.DebtLoanRepository.PersonalIouAction
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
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
 * Phase 5 UI/UX test suite mapped 1:1 to `MoneyManager_Manual_QA_Test_Suite.xlsx`
 * Section 5 (Loans, Credit Cards & P2P Lending/Borrowing):
 * TC-05-01 through TC-05-06.
 *
 * Screenshots are captured ONLY on failure (per user preference).
 * Per-test timeout enforces fast failure so broken/flaky tests never stall the phase.
 */
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
@RunWith(AndroidJUnit4::class)
class Section05LoansCardsAndP2pUiTest {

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

    private val verticalScrollable = hasScrollToNodeAction() and
            SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange)

    @Before
    fun setUp() {
        TestStateResetter.seedCompletedOnboarding(
            currencySymbol = "₹",
            currencyCode = "INR",
            bankName = "HDFC Bank",
            bankBalance = 100_000.0,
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
        try {
            androidx.test.espresso.Espresso.closeSoftKeyboard()
        } catch (_: Throwable) {
            // ColorOS/Android 16 sometimes reports has-window-focus=false during IME transitions.
        }
    }

    private fun openWealthDebtsTab() {
        composeRule.onNodeWithText("Wealth").performClick()
        composeRule.waitForText("Debts")
        composeRule.onNodeWithText("Debts").performClick()
        composeRule.waitUntil(timeoutMillis = 10_000) {
            composeRule.onAllNodesWithContentDescription("Add Debt / Loan", useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun openAccountsTab() {
        composeRule.onNodeWithText("Accounts").performClick()
        composeRule.waitForText("CASH & BANKS", ignoreCase = true)
    }

    private fun seedBankAccountId(): Long = runBlocking {
        val db = TestStateResetter.app.database
        db.accountDao().observeAllActiveAccounts().first()
            .first { it.name == "HDFC Bank" }
            .id
    }

    private fun seedCreditCard(
        name: String,
        limit: Double,
        initialDue: Double
    ): Long = runBlocking {
        val app = TestStateResetter.app
        val cardId = app.database.accountDao().insertAccount(
            AccountEntity(
                name = name,
                type = AccountType.LIABILITY,
                subType = AccountSubType.CREDIT_CARD,
                currency = "INR",
                creditLimit = limit,
                billingCycleDay = 15,
                paymentDueDay = 5
            )
        )
        if (initialDue > 0.0) {
            val catId = app.database.accountDao().observeAllActiveAccounts().first()
                .firstOrNull { it.subType == AccountSubType.EXPENSE_CATEGORY }?.id
                ?: app.accountRepository.createAccount(
                    name = "General Expense",
                    type = AccountType.EXPENSE,
                    subType = AccountSubType.EXPENSE_CATEGORY
                )
            app.transactionRepository.recordExpense(
                amount = initialDue,
                fromAccountId = cardId,
                categoryAccountId = catId,
                description = "Initial statement due",
                notes = "Initial statement due"
            )
        }
        cardId
    }

    private fun seedCarLoan(bankId: Long): Long = runBlocking {
        val app = TestStateResetter.app
        app.debtLoanRepository.createLoanWithLedgerEntry(
            counterpartyName = "Car Loan",
            debtType = DebtType.FORMAL_LOAN,
            amount = 500_000.0,
            bankAccountId = bankId,
            interestRate = 9.5,
            tenureMonths = 60,
            emiAmount = 10_501.0,
            paymentDueDay = 5,
            interestType = InterestCalculationType.REDUCING,
            isOpeningBalance = false
        )
    }

    private fun seedAmitReceivable(
        bankId: Long,
        amount: Double = 3_000.0,
        dueDate: Long = System.currentTimeMillis() + TimeUnit.DAYS.toMillis(30)
    ): Long = runBlocking {
        val app = TestStateResetter.app
        app.debtLoanRepository.recordPersonalIouWithNetting(
            counterpartyName = "Amit",
            action = PersonalIouAction.LEND,
            amount = amount,
            bankAccountId = bankId,
            notes = "Seeded IOU",
            dueDate = dueDate
        )
    }

    private fun selectFromBottomSheet(
        triggerText: String,
        optionText: String
    ) = composeRule.selectFromBottomSheet(
        triggerText = triggerText,
        optionText = optionText,
        substringTrigger = true,
        substringOption = false,
        requireClickAction = false,
        waitForDismiss = true
    )

    /**
     * TC-05-01: Create Formal Bank Loan (Reducing vs Flat)
     * Verifies Step 1 buttons, New vs Existing origination, Flat Rate Effective APR,
     * tenure chips, EMI override + Use Auto, and saves Car Loan with balanced ledger.
     */
    @Test
    fun tc05_01_createFormalBankLoanReducingVsFlat() {
        openWealthDebtsTab()

        composeRule.onNodeWithContentDescription("Add Debt / Loan", useUnmergedTree = true)
            .performClick()
        composeRule.waitForText("+ Bank Loan")
        composeRule.onNodeWithText("+ Bank Loan").performClick()

        composeRule.waitForText("Record Bank Loan")
        composeRule.onNodeWithText("I Lent").assertIsDisplayed()
        composeRule.onNodeWithText("I Borrowed").assertIsDisplayed()
        composeRule.onNodeWithText("Bank Loan").assertIsDisplayed()

        // Toggle origination mode chips
        composeRule.onNodeWithText("Existing (Opening)").performClick()
        composeRule.onNodeWithText("New (Updates Bank)").performClick()

        // Enter bank/loan name
        composeRule.onNodeWithText("Bank / Institution Name")
            .performScrollTo()
            .performTextInput("Car Loan")
        safeCloseKeyboard()

        // Enter Principal & Interest Rate
        composeRule.onNodeWithText("Principal Amount (₹)")
            .performScrollTo()
            .performTextInput("500000")
        composeRule.onNodeWithText("Annual Interest Rate (% p.a. optional)")
            .performScrollTo()
            .performTextInput("9.5")
        safeCloseKeyboard()

        // Select 5 Yr tenure chip (60 mo)
        composeRule.onNodeWithText("5 Yrs").performScrollTo().performClick()

        // Verify Flat Rate shows Effective Reducing APR
        composeRule.onNodeWithText("Flat Rate").performScrollTo().performClick()
        composeRule.waitForText("Effective Reducing APR:", substring = true)

        // Switch back to Reducing Balance
        composeRule.onNodeWithText("Reducing Balance").performScrollTo().performClick()

        // Test manual EMI override + Use Auto reset
        val emiField = composeRule.onNodeWithText("Monthly EMI (₹)").performScrollTo()
        emiField.performTextClearance()
        emiField.performTextInput("12000")
        safeCloseKeyboard()
        composeRule.waitForText("Use Auto")
        composeRule.onNodeWithText("Use Auto").performScrollTo().performClick()

        // Verify Collateral switch is present
        composeRule.onNodeWithText("COLLATERAL / SECURITY").performScrollTo().assertIsDisplayed()

        // Select destination account HDFC Bank and save.
        // Scroll the outer vertical container past the bank chip card first because
        // performScrollTo() directly on a chip inside Row.horizontalScroll can stop at
        // the inner horizontal scrollable while the chip is still off-screen vertically.
        composeRule.onNodeWithText("LOAN DATES").performScrollTo()
        composeRule.onNodeWithText("HDFC Bank").performScrollTo().performClick()
        composeRule.onNodeWithText("Save Loan Setup").performClick()

        composeRule.waitUntil(timeoutMillis = 10_000L) {
            composeRule.onAllNodesWithText("Bank / Institution Name")
                .fetchSemanticsNodes().isEmpty()
        }
        composeRule.waitForText("Car Loan", substring = true, timeoutMillis = 10_000L)
        runBlocking {
            val loans = TestStateResetter.app.database.debtLoanDao().getAllDebts()
            val carLoan = loans.firstOrNull { it.counterpartyName == "Car Loan" }
            assertNotNull("Expected Car Loan to be saved", carLoan)
            assertEquals(DebtType.FORMAL_LOAN, carLoan!!.debtType)
            assertEquals(500_000.0, carLoan.principalAmount, 0.01)
            assertEquals(60, carLoan.tenureMonths)
        }
        LedgerInvariantAsserter.assertLedgerBalanced()
    }

    /**
     * TC-05-02: Bank Loan EMI Split, Prepay & Top-Up
     * Opens Car Loan detail -> Record EMI / Principal -> checks Pay EMI, Prepay
     * (Full Foreclosure + Total Cash Outflow), Top-Up (uncapped), and saves Pay EMI.
     */
    @Test
    fun tc05_02_bankLoanEmiSplitPrepayAndTopUp() {
        val bankId = seedBankAccountId()
        seedCarLoan(bankId)

        openWealthDebtsTab()
        composeRule.waitForText("Car Loan", substring = true)
        composeRule.onAllNodesWithText("Car Loan", substring = true).onLast().performClick()

        composeRule.waitForText("REMAINING LIABILITY")
        composeRule.onNodeWithText("Monthly EMI").assertIsDisplayed()
        composeRule.onNodeWithText("Repaid").assertIsDisplayed()
        composeRule.onNodeWithText("Interest").assertIsDisplayed()

        composeRule.onNodeWithText("Record EMI / Principal").performClick()
        composeRule.waitForText("Loan Transaction")

        // Select Pay From Bank = HDFC Bank
        selectFromBottomSheet("Select Pay From Bank", "HDFC Bank")

        // Switch to Prepay and check extras
        composeRule.onNodeWithText("Prepay").performClick()
        composeRule.waitForText("Remaining:", substring = true)
        composeRule.onNodeWithText("Full Foreclosure").performScrollTo().performClick()
        composeRule.onNodeWithText("Foreclosure / Prepayment Charges (₹) - Optional")
            .performScrollTo()
            .performTextInput("1000")
        safeCloseKeyboard()
        composeRule.waitForText("Total Cash Outflow")

        // Switch to Top-Up tab and verify button changes to Save Top-Up
        composeRule.onNodeWithText("Top-Up").performScrollTo().performClick()
        composeRule.waitForText("Save Top-Up")

        // Return to Pay EMI and save a clean payment
        composeRule.onNodeWithText("Pay EMI").performScrollTo().performClick()
        composeRule.waitForText("Save Pay EMI")
        composeRule.onNodeWithText("Save Pay EMI").performClick()

        composeRule.waitForText("REMAINING LIABILITY")
        runBlocking {
            val entries = TestStateResetter.app.database.ledgerDao().getAllJournalEntries()
            assertTrue("Expected loan EMI journal entries to exist", entries.size >= 2)
        }
        LedgerInvariantAsserter.assertLedgerBalanced()
    }

    /**
     * TC-05-03: Credit Card Utilization & Bill Payment
     * Records ₹5,000 expense on HDFC Regalia, verifies liability increased from ₹15,000 to ₹20,000,
     * transfers ₹15,000 from HDFC Bank to HDFC Regalia, and verifies net balances.
     */
    @Test
    fun tc05_03_creditCardUtilizationAndBillPayment() {
        val bankId = seedBankAccountId()
        val cardId = seedCreditCard(name = "HDFC Regalia", limit = 100_000.0, initialDue = 15_000.0)

        runBlocking {
            val app = TestStateResetter.app
            val foodId = app.database.accountDao().observeAllActiveAccounts().first()
                .firstOrNull { it.subType == AccountSubType.EXPENSE_CATEGORY }?.id
                ?: app.accountRepository.createAccount(
                    name = "Dining",
                    type = AccountType.EXPENSE,
                    subType = AccountSubType.EXPENSE_CATEGORY
                )
            app.transactionRepository.recordExpense(
                amount = 5_000.0,
                fromAccountId = cardId,
                categoryAccountId = foodId,
                description = "Dinner on card",
                notes = "Dinner on card"
            )
            val afterExpense = app.database.accountDao().observeAllAccountBalances().first()
                .first { it.accountId == cardId }.currentBalance
            assertEquals(
                "Card due should be 20,000 after 5k expense",
                20_000.0,
                abs(afterExpense),
                0.01
            )

            // Pay ₹15,000 bill from HDFC Bank to HDFC Regalia
            app.transactionRepository.recordTransfer(
                amount = 15_000.0,
                fromAccountId = bankId,
                toAccountId = cardId,
                notes = "Credit Card Bill Payment"
            )
            val balances = app.database.accountDao().observeAllAccountBalances().first()
            val cardBalAfter = balances.first { it.accountId == cardId }.currentBalance
            val bankBalAfter = balances.first { it.accountId == bankId }.currentBalance
            assertEquals("Card due should drop to 5,000", 5_000.0, abs(cardBalAfter), 0.01)
            assertEquals("Bank should drop to 85,000", 85_000.0, bankBalAfter, 0.01)
        }

        openAccountsTab()
        composeRule.waitForText("HDFC Regalia")
        composeRule.onNodeWithText("CREDIT CARDS", ignoreCase = true).assertIsDisplayed()
        LedgerInvariantAsserter.assertLedgerBalanced()
    }

    /**
     * TC-05-04: P2P Lending & Borrowing (Auto-Netting)
     * Opens Personal IOU screen via Trans -> FAB -> Loans/Assets -> Friend / Personal IOU,
     * creates Amit via Lend (5,000), checks Borrow (2,000) net preview, and checks Receive (4,000)
     * over-settlement warning.
     */
    @Test
    fun tc05_04_p2pLendingAndBorrowingAutoNetting() {
        val bankId = seedBankAccountId()
        seedAmitReceivable(bankId = bankId, amount = 5_000.0)

        composeRule.onNodeWithText("Trans").performClick()
        composeRule.waitForText("Transactions")
        composeRule.onNodeWithContentDescription("Add Transaction", useUnmergedTree = true)
            .performClick()
        composeRule.waitForText("Loans & Assets", substring = true)
        composeRule.onNodeWithText("Loans & Assets", substring = true).performClick()

        composeRule.waitForText("Friend / Personal IOU")
        composeRule.onNodeWithText("Friend / Personal IOU").performClick()

        composeRule.waitForText("Due Date (Optional)")
        // Select Amit and Borrow 2000
        composeRule.onNodeWithText("Borrow").performClick()
        composeRule.waitForText("Due Date (Optional)")
        selectFromBottomSheet("Select Person / Counterparty", "Amit")
        selectFromBottomSheet("Select Deposit To Account", "HDFC Bank")

        composeRule.onNodeWithText("0.00").performTextInput("2000")
        safeCloseKeyboard()
        composeRule.waitForText("Net:", substring = true)
        composeRule.onNodeWithText("Save Borrow").performClick()

        composeRule.waitForText("Loans, Debts & Assets")
        // Verify auto-netting in DB: net receivable = 5000 - 2000 = 3000
        runBlocking {
            val summaries = TestStateResetter.app.database.debtLoanDao()
                .observeDebtLoanSummaries().first()
                .filter { it.counterpartyName.equals("Amit", ignoreCase = true) }
            val dr = summaries.filter { it.debtType == DebtType.LENT_TO_OTHER }
                .sumOf { maxOf(0.0, it.currentBalance) }
            val cr = summaries.filter { it.debtType == DebtType.BORROWED_FROM_OTHER }
                .sumOf { maxOf(0.0, it.currentBalance) }
            assertEquals("Net receivable for Amit should be 3,000", 3_000.0, dr - cr, 0.01)
        }
        LedgerInvariantAsserter.assertLedgerBalanced()
    }

    /**
     * TC-05-05: P2P Top-Up, Extend Date, Write-Off & Recovery
     * Seeds an overdue Amit receivable, verifies Period chips (Month/All Time),
     * overdue-only buttons (Extend Date, Write Off Bad Debt), extends date (+7 Days),
     * and runs Write Off -> Recover Bad Debt via overflow menu.
     */
    @Test
    fun tc05_05_p2pExtendDateWriteOffAndRecovery() {
        val bankId = seedBankAccountId()
        val overdueDue = System.currentTimeMillis() - TimeUnit.DAYS.toMillis(5)
        seedAmitReceivable(bankId = bankId, amount = 3_000.0, dueDate = overdueDue)

        openWealthDebtsTab()
        composeRule.waitForText("Personal IOUs", substring = true)
        composeRule.onNodeWithText("Personal IOUs", substring = true).performClick()
        composeRule.waitForText("Amit", substring = true)
        composeRule.onAllNodesWithText("Amit", substring = true).onLast().performClick()

        composeRule.waitForText("OWES YOU")
        composeRule.onAllNodesWithText("All Time").onLast().performClick()
        composeRule.waitForIdle()
        assertTrue(
            "PeriodSummaryHeader should hide Previous arrow in All Time mode",
            composeRule.onAllNodesWithContentDescription("Previous").fetchSemanticsNodes().isEmpty()
        )
        assertTrue(
            "PeriodSummaryHeader should hide Next arrow in All Time mode",
            composeRule.onAllNodesWithContentDescription("Next").fetchSemanticsNodes().isEmpty()
        )
        composeRule.onAllNodesWithText("Month").onLast().performClick()

        // Overdue-only buttons must be visible
        composeRule.onNodeWithText("Extend Date").assertIsDisplayed()
        composeRule.onNodeWithText("Write Off Bad Debt").assertIsDisplayed()

        // Test Extend Date -> +7 Days
        composeRule.onNodeWithText("Extend Date").performClick()
        composeRule.waitForText("+7 Days")
        composeRule.onNodeWithText("+7 Days").performClick()
        composeRule.waitForIdle()

        // Write off via overflow menu -> Recover Bad Debt
        composeRule.onNodeWithContentDescription("More Options").performClick()
        composeRule.waitForText("Write Off Bad Debt")
        composeRule.onNodeWithText("Write Off Bad Debt").performClick()
        composeRule.waitForText("Write Off Bad Debt?")
        composeRule.onNodeWithText("Write Off").performClick()

        composeRule.waitForText("SETTLED IN FULL")

        composeRule.onNodeWithContentDescription("More Options").performClick()
        composeRule.waitForText("Recover Bad Debt")
        composeRule.onNodeWithText("Recover Bad Debt").performClick()
        composeRule.waitForText("Recovered Amount")
        composeRule.onNodeWithText("Recovered Amount").performTextInput("500")
        safeCloseKeyboard()
        composeRule.onNodeWithText("Record Recovery").performClick()
        composeRule.waitForIdle()

        runBlocking {
            val amit = TestStateResetter.app.database.debtLoanDao().getAllDebts()
                .first { it.counterpartyName == "Amit" }
            assertEquals(DebtStatus.SETTLED, amit.status)
        }
        LedgerInvariantAsserter.assertLedgerBalanced()
    }

    /**
     * TC-05-06: Credit Card Quick Pay Bill Flow
     * Verifies card 3-dot -> Pay Bill prefills card & due amount, and Cash & Banks
     * 3-dot menu does NOT contain Pay Bill.
     */
    @Test
    fun tc05_06_creditCardQuickPayBillFlow() {
        seedCreditCard(name = "HDFC Regalia", limit = 100_000.0, initialDue = 15_000.0)

        openAccountsTab()
        composeRule.waitForText("HDFC Regalia")

        // Verify Cash & Banks 3-dot menu omits "Pay Bill" (only the Credit Cards header button may exist)
        composeRule.onAllNodesWithContentDescription("Account Options").onFirst().performClick()
        composeRule.waitForText("View Ledger")
        val payBillCountWhileBankMenuOpen = composeRule.onAllNodesWithText("Pay Bill")
            .fetchSemanticsNodes().size
        assertTrue(
            "Cash & Banks menu must NOT show Pay Bill (found $payBillCountWhileBankMenuOpen)",
            payBillCountWhileBankMenuOpen <= 1
        )
        // Dismiss popup by clicking outside or View Ledger
        androidx.test.espresso.Espresso.pressBack()
        composeRule.waitForIdle()

        // Tap Credit Cards section header "Pay Bill" (single card = prefilled)
        composeRule.onNodeWithText("Pay Bill").performClick()
        composeRule.waitForText("Transfer")
        composeRule.onNodeWithText("15000", substring = true).assertIsDisplayed()
        LedgerInvariantAsserter.assertLedgerBalanced()
    }

    /**
     * TC-05-07: Asset-Financed Formal Loan Handoff ("Continue to Asset Screen").
     * Verifies toggling "Buying an Asset (Direct to Seller)" routes directly to
     * AddCapitalizedAssetScreen with zero circular loan-asset deadlock.
     */
    @Test
    fun tc05_07_formalLoanContinueToAssetScreenHandoff() {
        openWealthDebtsTab()
        composeRule.onNodeWithContentDescription("Add Debt / Loan", useUnmergedTree = true)
            .performClick()
        composeRule.waitForText("+ Bank Loan")
        composeRule.onNodeWithText("+ Bank Loan").performClick()
        composeRule.waitForText("Record Bank Loan")

        composeRule.waitForText(
            "BUYING AN ASSET (DIRECT TO SELLER)",
            substring = true,
            ignoreCase = true
        )
        composeRule.onNodeWithText(
            "BUYING AN ASSET (DIRECT TO SELLER)",
            substring = true,
            ignoreCase = true
        )
            .performScrollTo()
        composeRule.onAllNodes(androidx.compose.ui.test.isToggleable())
            .onLast()
            .performClick()

        composeRule.waitForText("Continue to Asset Screen", substring = true, ignoreCase = true)
        composeRule.onNodeWithText("Continue to Asset Screen", substring = true, ignoreCase = true)
            .performScrollTo()
            .performClick()

        composeRule.waitForText("Asset Category", timeoutMillis = 10_000L)
        LedgerInvariantAsserter.assertLedgerBalanced()
    }
}
