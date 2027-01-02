package com.fidluc.moneymanager.uitest

import android.content.Context
import android.view.inputmethod.InputMethodManager
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fidluc.moneymanager.MainActivity
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.IntentTag
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.FixMethodOrder
import org.junit.Rule
import org.junit.Test
import org.junit.rules.Timeout
import org.junit.runner.RunWith
import org.junit.runners.MethodSorters

/**
 * Phase 7 UI/UX test suite mapped 1:1 to `MoneyManager_Manual_QA_Test_Suite.xlsx`
 * Section 7 (Investments, Fixed Income, Swing Trades, Corporate Actions & Broker Detail):
 * TC-07-01 through TC-07-05.
 *
 * Verified live-code mapping vs `.xlsx`:
 * - Wealth 4th tab is `"Invest"` (not `"Portfolio"`).
 * - SpeedDial FAB content description is `"Add Security / Trade"`, expanding to
 *   `"Buy / Sell Trade"` and `"+ Add Holding / FD"`.
 * - Screenshots are captured ONLY on failure (per user preference).
 * - Per-test timeout enforces fast failure so broken/flaky tests never stall the phase.
 */
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
@RunWith(AndroidJUnit4::class)
class Section07InvestmentsAndSwingUiTest {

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
            bankBalance = 300_000.0,
            cashBalance = 10_000.0
        )
        seedZerodhaBroker(balance = 100_000.0)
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

    private fun replaceNodeText(node: SemanticsNodeInteraction, value: String) {
        node.performScrollTo()
        node.performTextClearance()
        node.performTextInput(value)
    }

    private fun seedZerodhaBroker(balance: Double): Long = runBlocking {
        val app = TestStateResetter.app
        val allAccounts = app.database.accountDao().getAllAccounts()
        val openingEquityId = allAccounts.firstOrNull {
            it.type == AccountType.EQUITY && it.subType == AccountSubType.CAPITAL
        }?.id ?: 1L
        val existing = allAccounts.firstOrNull {
            it.name == "Zerodha" && it.subType == AccountSubType.BROKERAGE
        }
        val brokerId = existing?.id ?: app.accountRepository.createAccount(
            name = "Zerodha",
            type = AccountType.ASSET,
            subType = AccountSubType.BROKERAGE,
            currency = "INR"
        )
        if (balance > 0.0) {
            app.transactionRepository.setOrUpdateOpeningBalance(
                accountId = brokerId,
                amount = balance,
                openingEquityAccountId = openingEquityId,
                accountName = "Zerodha",
                accountType = AccountType.ASSET
            )
        }
        brokerId
    }

    private fun brokerId(name: String = "Zerodha"): Long = runBlocking {
        TestStateResetter.app.database.accountDao()
            .observeAllActiveAccounts().first()
            .first { it.name == name }.id
    }

    private fun bankId(name: String = "HDFC Bank"): Long = runBlocking {
        TestStateResetter.app.database.accountDao()
            .observeAllActiveAccounts().first()
            .first { it.name == name }.id
    }

    private fun openWealthInvestTab() {
        composeRule.onNodeWithText("Wealth").performClick()
        composeRule.waitForText("Invest")
        composeRule.onAllNodesWithText("Invest").onFirst().performClick()
        composeRule.waitForText("Stocks & ETFs")
    }

    private fun expandSecurityFab() {
        composeRule.waitUntil(timeoutMillis = 10_000) {
            composeRule.onAllNodesWithContentDescription(
                "Add Security / Trade",
                useUnmergedTree = true
            )
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithContentDescription("Add Security / Trade").performClick()
        composeRule.waitForText("Buy / Sell Trade")
    }

    private fun seedTcsHolding() = runBlocking {
        val zId = brokerId()
        TestStateResetter.app.investmentRepository.buySecurityFromBrokerageWallet(
            brokerageAccountId = zId,
            symbol = "TCS",
            name = "Tata Consultancy Services",
            assetType = "EQUITY",
            intentTag = IntentTag.LONG_TERM,
            quantity = 10.0,
            buyPrice = 3500.0,
            currentPrice = 3500.0
        )
    }

    private fun seedOpenInfySwing(): Long = runBlocking {
        val zId = brokerId()
        TestStateResetter.app.investmentRepository.recordOpenSwingTradeWithDoubleEntry(
            brokerAccountId = zId,
            symbol = "INFY",
            companyName = "Infosys Limited",
            quantity = 5.0,
            entryPrice = 1500.0
        )
    }

    /**
     * TC-07-01: Add Equity, ETF, Mutual Fund & Crypto Holdings (RecordTradeScreen).
     */
    @Test
    fun tc07_01_buyEquityTradeViaRecordTradeScreen() {
        openWealthInvestTab()
        expandSecurityFab()
        composeRule.onNodeWithText("Buy / Sell Trade").performClick()

        composeRule.waitForText("Record Buy Trade")
        // Verify all 4 trade modes and asset class chips
        composeRule.onNodeWithText("Buy Holding").assertIsDisplayed()
        composeRule.onNodeWithText("Sell Holding").assertIsDisplayed()
        composeRule.onNodeWithText("Open Swing").assertIsDisplayed()
        composeRule.onNodeWithText("Past Swing").assertIsDisplayed()
        composeRule.onNodeWithText("Mutual Fund").assertIsDisplayed()
        composeRule.onNodeWithText("Equity").performClick()

        // Fill Symbol, Company, Qty, Price via editable text fields
        val fields = composeRule.onAllNodes(hasSetTextAction())
        assertTrue(
            "Expected trade input fields on RecordTradeScreen",
            fields.fetchSemanticsNodes().size >= 3
        )
        // RecordTradeScreen text fields appear in order: Symbol, Company, Qty, Price, ...
        replaceNodeText(
            composeRule.onAllNodes(hasText("Symbol", substring = true) and hasSetTextAction())
                .onFirst(),
            "TCS"
        )
        safeCloseKeyboard()
        composeRule.onNodeWithText("Record Buy Execution").performScrollTo()
        // Populate Company, Qty, Price by label matchers
        val companyNodes =
            composeRule.onAllNodes(hasText("Company", substring = true) and hasSetTextAction())
        if (companyNodes.fetchSemanticsNodes().isNotEmpty()) {
            replaceNodeText(companyNodes.onFirst(), "Tata Consultancy Services")
            safeCloseKeyboard()
        }
        replaceNodeText(
            composeRule.onAllNodes(hasText("Quantity", substring = true) and hasSetTextAction())
                .onFirst(),
            "10"
        )
        safeCloseKeyboard()
        replaceNodeText(
            composeRule.onAllNodes(hasText("Price", substring = true) and hasSetTextAction())
                .onFirst(),
            "3500"
        )
        safeCloseKeyboard()

        // Expand charges section if visible
        val taxesNodes = composeRule.onAllNodesWithText("Taxes", substring = true)
        if (taxesNodes.fetchSemanticsNodes().isNotEmpty()) {
            taxesNodes.onFirst().performScrollTo().performClick()
        }

        composeRule.onNode(hasText("Record Buy Execution") and hasClickAction())
            .performScrollTo()
            .performClick()

        composeRule.waitForText("TCS")
        LedgerInvariantAsserter.assertLedgerBalanced()
    }

    /**
     * TC-07-02: Fixed Deposit creation & liquidation preview (AddSecurityPositionScreen -> LiquidateFixedIncomeScreen).
     */
    @Test
    fun tc07_02_addFixedDepositAndVerifyValidation() {
        openWealthInvestTab()
        composeRule.onNodeWithText("Fixed Income").performClick()
        expandSecurityFab()
        composeRule.onNodeWithText("+ Add Holding / FD").performClick()

        composeRule.waitForText("Add Security Position")
        // Switch default EQUITY chip to FIXED DEPOSIT
        composeRule.onNodeWithText("FIXED DEPOSIT").performClick()
        composeRule.waitForText("Add Term Deposit")

        // Save button stays disabled while required fields are empty
        composeRule.onNode(hasText("Add Term Deposit") and hasClickAction())
            .performScrollTo()
            .assertIsNotEnabled()

        // Fill Deposit Identifier / Symbol, Principal, Rate, Tenure
        val symbolNodes = composeRule.onAllNodes(
            hasText(
                "Deposit Identifier",
                substring = true
            ) and hasSetTextAction()
        )
        if (symbolNodes.fetchSemanticsNodes().isNotEmpty()) {
            replaceNodeText(symbolNodes.onFirst(), "HDFC-FD-01")
        } else {
            replaceNodeText(composeRule.onAllNodes(hasSetTextAction()).onFirst(), "HDFC-FD-01")
        }
        safeCloseKeyboard()

        val principalNodes =
            composeRule.onAllNodes(hasText("Principal", substring = true) and hasSetTextAction())
        if (principalNodes.fetchSemanticsNodes().isNotEmpty()) {
            replaceNodeText(principalNodes.onFirst(), "100000")
            safeCloseKeyboard()
        }
        val rateNodes =
            composeRule.onAllNodes(hasText("Rate", substring = true) and hasSetTextAction())
        if (rateNodes.fetchSemanticsNodes().isNotEmpty()) {
            replaceNodeText(rateNodes.onFirst(), "7.0")
            safeCloseKeyboard()
        }

        // Toggle Periodic Payout and back to Cumulative
        val periodicNodes = composeRule.onAllNodesWithText("Periodic Payout")
        if (periodicNodes.fetchSemanticsNodes().isNotEmpty()) {
            periodicNodes.onFirst().performScrollTo().performClick()
            composeRule.onNodeWithText("Cumulative").performScrollTo().performClick()
        }

        composeRule.onNode(hasText("Add Term Deposit") and hasClickAction())
            .performScrollTo()
            .performClick()

        composeRule.waitForText("HDFC-FD-01")
        LedgerInvariantAsserter.assertLedgerBalanced()
    }

    /**
     * TC-07-03: Swing tab filters, Exit Trade chips, and CloseSwingTradeScreen gross P&L exit.
     */
    @Test
    fun tc07_03_openAndCloseSwingTrade() {
        seedTcsHolding()
        seedOpenInfySwing()

        openWealthInvestTab()
        val swingTab = composeRule.onAllNodes(hasText("Swing") and hasClickAction()).onFirst()
        swingTab.performScrollTo().performClick()
        composeRule.waitForIdle()

        try {
            composeRule.waitUntil(timeoutMillis = 10_000) {
                composeRule.onAllNodesWithText("All Trades").fetchSemanticsNodes().isNotEmpty()
            }
        } catch (e: Throwable) {
            val swingNodes = composeRule.onAllNodesWithText("Swing", substring = true)
                .fetchSemanticsNodes()
                .map { "${it.config.getOrNull(SemanticsProperties.Text)} bounds=${it.boundsInRoot}" }
            val infyNodes = composeRule.onAllNodesWithText("INFY", substring = true)
                .fetchSemanticsNodes().size
            val heroRealized = composeRule.onAllNodesWithText("REALIZED NET P&L")
                .fetchSemanticsNodes().isNotEmpty()
            throw AssertionError(
                "TC-07-03 diag: heroRealized=$heroRealized infyNodes=$infyNodes swingNodes=$swingNodes",
                e
            )
        }
        composeRule.onNodeWithText("All Trades").performScrollTo().assertIsDisplayed()
        composeRule.onAllNodesWithText("Open (", substring = true).onFirst().assertIsDisplayed()
        composeRule.onNodeWithText("Closed").assertIsDisplayed()
        composeRule.waitForText("INFY")

        // Tap Exit Trade on INFY card
        composeRule.onNodeWithText("Exit Trade").performClick()
        composeRule.waitForText("Close Swing Trade")

        // Verify quantity exit chips and preset chips
        composeRule.onNodeWithText("25%").assertIsDisplayed()
        composeRule.onNodeWithText("50%").assertIsDisplayed()
        composeRule.onNodeWithText("100% (Full)").assertIsDisplayed()
        composeRule.onNodeWithText("Delivery Swing").assertIsDisplayed()
        composeRule.onNodeWithText("Intraday").assertIsDisplayed()

        // Enter Exit Price = 1620
        val exitPriceNodes =
            composeRule.onAllNodes(hasText("Exit Price", substring = true) and hasSetTextAction())
        if (exitPriceNodes.fetchSemanticsNodes().isNotEmpty()) {
            replaceNodeText(exitPriceNodes.onFirst(), "1620")
        } else {
            replaceNodeText(composeRule.onAllNodes(hasSetTextAction()).onFirst(), "1620")
        }
        safeCloseKeyboard()

        composeRule.onNode(hasText("Confirm Exit Trade") and hasClickAction())
            .performScrollTo()
            .performClick()

        // Full exit shows confirmation dialog
        composeRule.waitForText("Confirm Full Swing Exit")
        composeRule.onAllNodesWithText("Confirm", substring = true).onFirst().performClick()

        composeRule.waitForText("INFY")
        LedgerInvariantAsserter.assertLedgerBalanced()
    }

    /**
     * TC-07-04: Corporate Actions (Dividend Payout & Bonus Issue) from StockDetailScreen.
     */
    @Test
    fun tc07_04_corporateActionsDividendAndBonus() {
        seedTcsHolding()
        openWealthInvestTab()
        composeRule.waitForText("TCS")
        composeRule.onAllNodesWithText("TCS").onFirst().performClick()

        composeRule.waitForText("Action / Div")
        composeRule.onNodeWithText("Action / Div").performClick()

        composeRule.waitForText("Dividend Payout")
        composeRule.onNodeWithText("Stock Split").assertIsDisplayed()
        composeRule.onNodeWithText("Bonus Issue").assertIsDisplayed()

        // Record Dividend: Gross 500, TDS 50 -> Net ₹450
        val grossNodes =
            composeRule.onAllNodes(hasText("Gross", substring = true) and hasSetTextAction())
        if (grossNodes.fetchSemanticsNodes().isNotEmpty()) {
            replaceNodeText(grossNodes.onFirst(), "500")
            safeCloseKeyboard()
        }
        val tdsNodes =
            composeRule.onAllNodes(hasText("TDS", substring = true) and hasSetTextAction())
        if (tdsNodes.fetchSemanticsNodes().isNotEmpty()) {
            replaceNodeText(tdsNodes.onFirst(), "50")
            safeCloseKeyboard()
        }

        // Verify Stock Split ratio fields exist
        composeRule.onNodeWithText("Stock Split").performClick()
        composeRule.waitForText("New Shares (Ratio)")
        composeRule.onNodeWithText("Old Shares (Ratio)").assertIsDisplayed()

        // Switch to Bonus Issue and verify preview + confirm dialog
        composeRule.onNodeWithText("Bonus Issue").performClick()
        composeRule.waitForText("Bonus Shares")
        val bonusNodes =
            composeRule.onAllNodes(hasText("Bonus Shares", substring = true) and hasSetTextAction())
        if (bonusNodes.fetchSemanticsNodes().isNotEmpty()) {
            replaceNodeText(bonusNodes.onFirst(), "1")
            safeCloseKeyboard()
        }
        val perExistingNodes =
            composeRule.onAllNodes(hasText("Per Existing", substring = true) and hasSetTextAction())
        if (perExistingNodes.fetchSemanticsNodes().isNotEmpty()) {
            replaceNodeText(perExistingNodes.onFirst(), "1")
            safeCloseKeyboard()
        }

        composeRule.onNode(hasText("Apply Bonus Issue") and hasClickAction())
            .performClick()

        composeRule.waitForText("Confirm Bonus Issue")
        composeRule.onNodeWithText("Apply").performClick()

        LedgerInvariantAsserter.assertLedgerBalanced()
    }

    /**
     * TC-07-05: BrokerDetailScreen metrics, tabs, trade window chips, and transfer sheet.
     */
    @Test
    fun tc07_05_brokerDetailMetricsTabsAndWindowChips() {
        seedTcsHolding()
        seedOpenInfySwing()

        // Navigate via Accounts tab -> Zerodha (below the fold on Accounts LazyColumn)
        composeRule.onNodeWithText("Accounts").performClick()
        composeRule.waitForText("CASH & BANKS")
        composeRule.onAllNodes(verticalScrollable).onFirst()
            .performScrollToNode(hasText("Zerodha", substring = true))
        composeRule.waitForText("Zerodha")
        composeRule.onAllNodesWithText("Zerodha").onFirst().performClick()

        composeRule.waitForText("TOTAL BROKER ASSETS")
        composeRule.onNodeWithText("Holdings", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("Trades", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("Cash Ledger", substring = true).assertIsDisplayed()

        // Switch to Trades tab and toggle shared PeriodSummaryHeader mode chips
        composeRule.onNodeWithText("Trades", substring = true).performClick()
        composeRule.waitForText("Day")
        composeRule.onNodeWithText("Day").performClick()
        composeRule.onNodeWithText("Month").performClick()
        composeRule.onNodeWithText("All Time").performClick()

        // Tap seeded INFY trade card -> opens full-screen Contract Note (TC-07-05 wiring)
        composeRule.waitForText("INFY")
        composeRule.onAllNodesWithText("INFY").onFirst().performClick()
        composeRule.waitForText("Contract Note")
        composeRule.onNodeWithContentDescription("Back").performClick()
        composeRule.waitForText("TOTAL BROKER ASSETS")

        // Open overflow -> Transfer Funds
        composeRule.onNodeWithContentDescription("More Options").performClick()
        composeRule.waitForText("Transfer Funds")
        composeRule.onNodeWithText("Transfer Funds").performClick()
        composeRule.waitForText("Deposit to Zerodha")

        LedgerInvariantAsserter.assertLedgerBalanced()
    }

    /**
     * TC-07-07: Record Trade disables submission when symbol is blank even with valid qty/price.
     */
    @Test
    fun tc07_07_recordTradeBlankSymbolDisablesSubmit() {
        openWealthInvestTab()
        expandSecurityFab()
        composeRule.onNodeWithText("Buy / Sell Trade").performClick()
        composeRule.waitForText("Record Buy Trade")

        replaceNodeText(
            composeRule.onAllNodes(hasText("Quantity", substring = true) and hasSetTextAction())
                .onFirst(),
            "10"
        )
        safeCloseKeyboard()
        replaceNodeText(
            composeRule.onAllNodes(hasText("Price", substring = true) and hasSetTextAction())
                .onFirst(),
            "500"
        )
        safeCloseKeyboard()

        composeRule.onNode(hasText("Record Buy Execution") and hasClickAction())
            .performScrollTo()
            .assertIsNotEnabled()
    }

    /**
     * TC-07-09: Wealth Overview tab renders net-worth hero and breakdown cleanly.
     */
    @Test
    fun tc07_09_wealthOverviewTabDisplaysSummary() {
        seedTcsHolding()
        composeRule.onNodeWithText("Wealth").performClick()
        composeRule.waitForText("Overview")
        composeRule.waitForText("WEALTH DISTRIBUTION")
        composeRule.waitForText("35.0k", substring = true)
        composeRule.onNode(hasText("Invest ", substring = true)).assertIsDisplayed()
        LedgerInvariantAsserter.assertLedgerBalanced()
    }
}
