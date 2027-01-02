package com.fidluc.moneymanager.uitest

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.espresso.Espresso
import com.fidluc.moneymanager.MainActivity
import com.fidluc.moneymanager.data.database.entity.InvestmentTradeEntity
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.IntentTag
import com.fidluc.moneymanager.data.database.model.TradeStatus
import com.fidluc.moneymanager.data.database.model.TradeType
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
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/**
 * Deep on-device Compose UI test suite for `Stats` and its 3 tabs:
 * - **Health**: Monthly Digest, KPI scorecard, Net Worth trajectory chips (`6M` / `12M` / `FY`),
 *   zero-limit credit card neutral `10/15` score, and Trading Intel / Tax shortcut cards.
 * - **Split**: Expense <-> Income domain toggle, period presets (`Month` / `Quarter` / `FY` /
 *   `Custom`), prev/next stepper, comparison baseline dropdown, `Select Split Date Range` sheet,
 *   and `CategoryTransactionSheet` drilldown -> Transaction Detail navigation.
 * - **Trends**: chart modes (`Bar` / `Line` / `Combo`), timeframe chips (`3M` / `6M` / `12M` /
 *   `FY` / `Custom`), expanding a trend row (`Top Expenses` + `Biggest:`), `"Open in Split"`
 *   tab jump, and custom Period A vs Period B comparison flow.
 */
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
@RunWith(AndroidJUnit4::class)
class StatsTabsDeepUiTest {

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
            cashBalance = 15_000.0
        )
        runBlocking {
            TestStateResetter.app.appSettingsDataStore.setBiometricLockEnabled(false)
        }
        scenario = null
    }

    @After
    fun tearDown() {
        // ActivityScenario is closed by ScreenshotTestRule after any failure screenshot capture.
    }

    private fun launchToStatsTab() {
        scenario = ActivityScenario.launch(MainActivity::class.java)
        composeRule.waitForText("Stats")
        composeRule.onNodeWithText("Stats").performClick()
        composeRule.waitForText("Health")
        composeRule.waitForText("Split")
        composeRule.waitForText("Trends")
        composeRule.waitForText("FINANCIAL HEALTH", ignoreCase = true)
    }

    private fun scrollToText(
        text: String,
        substring: Boolean = false,
        ignoreCase: Boolean = false
    ) {
        val matcher = hasText(text, substring = substring, ignoreCase = ignoreCase)
        if (composeRule.onAllNodes(matcher).fetchSemanticsNodes().isEmpty()) {
            val scrollables = composeRule.onAllNodes(verticalScrollable)
            if (scrollables.fetchSemanticsNodes().isNotEmpty()) {
                try {
                    scrollables.onFirst().performScrollToNode(matcher)
                } catch (_: Throwable) {
                    repeat(6) {
                        if (composeRule.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty()) {
                            return
                        }
                        scrollables.onFirst().performTouchInput { swipeUp() }
                        composeRule.waitForIdle()
                    }
                }
            }
        }
        composeRule.waitForText(text, substring = substring, ignoreCase = ignoreCase)
    }

    private fun monthMidTimestamp(monthOffset: Int, dayOfMonth: Int = 10): Long {
        val cal = Calendar.getInstance()
        cal.set(Calendar.DAY_OF_MONTH, 1)
        cal.add(Calendar.MONTH, monthOffset)
        val maxDay = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
        val today = Calendar.getInstance()
        val safeDay = if (monthOffset == 0) {
            minOf(dayOfMonth, today.get(Calendar.DAY_OF_MONTH)).coerceAtLeast(1)
        } else {
            minOf(dayOfMonth, maxDay)
        }
        cal.set(Calendar.DAY_OF_MONTH, safeDay)
        cal.set(Calendar.HOUR_OF_DAY, 11)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }

    private fun monthShortLabel(monthOffset: Int): String {
        val cal = Calendar.getInstance()
        cal.set(Calendar.DAY_OF_MONTH, 1)
        cal.add(Calendar.MONTH, monthOffset)
        return SimpleDateFormat("MMM", Locale.US).format(cal.time)
    }

    private suspend fun getOrCreateCategory(
        name: String,
        type: AccountType,
        subType: AccountSubType
    ): Long {
        val app = TestStateResetter.app
        val existing = app.database.accountDao().getAllAccounts()
            .firstOrNull { it.type == type && it.name.equals(name, ignoreCase = true) }
        return existing?.id ?: app.accountRepository.createAccount(
            name = name,
            type = type,
            subType = subType,
            currency = "INR"
        )
    }

    private fun seedMultiMonthHistory(
        includeCreditCardZeroLimit: Boolean = false,
        includeSwingTrade: Boolean = false
    ) = runBlocking {
        val app = TestStateResetter.app
        val allAccounts = app.database.accountDao().getAllAccounts()
        val bank = allAccounts.first { it.name == "HDFC Bank" }

        val salaryId = getOrCreateCategory(
            "Salary Income", AccountType.INCOME, AccountSubType.INCOME_CATEGORY
        )
        val diningId = getOrCreateCategory(
            "Dining", AccountType.EXPENSE, AccountSubType.EXPENSE_CATEGORY
        )
        val groceriesId = getOrCreateCategory(
            "Groceries", AccountType.EXPENSE, AccountSubType.EXPENSE_CATEGORY
        )

        // -2 months: ₹90k in, ₹30k out
        app.transactionRepository.recordIncome(
            amount = 90_000.0,
            toAccountId = bank.id,
            categoryAccountId = salaryId,
            description = "Salary M-2",
            timestamp = monthMidTimestamp(-2, 5)
        )
        app.transactionRepository.recordExpense(
            amount = 30_000.0,
            fromAccountId = bank.id,
            categoryAccountId = groceriesId,
            description = "Market Haul M-2",
            timestamp = monthMidTimestamp(-2, 12)
        )

        // -1 month (last closed month used by Health Monthly Digest): ₹100k in, ₹40k out -> 60.0% Saved
        app.transactionRepository.recordIncome(
            amount = 100_000.0,
            toAccountId = bank.id,
            categoryAccountId = salaryId,
            description = "Salary Last Month",
            timestamp = monthMidTimestamp(-1, 5)
        )
        app.transactionRepository.recordExpense(
            amount = 25_000.0,
            fromAccountId = bank.id,
            categoryAccountId = diningId,
            description = "Team Dinner M-1",
            timestamp = monthMidTimestamp(-1, 10)
        )
        app.transactionRepository.recordExpense(
            amount = 15_000.0,
            fromAccountId = bank.id,
            categoryAccountId = groceriesId,
            description = "Fresh Mart M-1",
            timestamp = monthMidTimestamp(-1, 15)
        )

        // Current month: ₹80k in, ₹20k out across 2 categories + spike
        app.transactionRepository.recordIncome(
            amount = 80_000.0,
            toAccountId = bank.id,
            categoryAccountId = salaryId,
            description = "Current Salary",
            timestamp = monthMidTimestamp(0, 1)
        )
        app.transactionRepository.recordExpense(
            amount = 1_200.0,
            fromAccountId = bank.id,
            categoryAccountId = diningId,
            description = "Bistro Lunch",
            timestamp = monthMidTimestamp(0, 1)
        )
        app.transactionRepository.recordExpense(
            amount = 800.0,
            fromAccountId = bank.id,
            categoryAccountId = diningId,
            description = "Cafe Dinner",
            timestamp = monthMidTimestamp(0, 1)
        )
        app.transactionRepository.recordExpense(
            amount = 18_000.0,
            fromAccountId = bank.id,
            categoryAccountId = groceriesId,
            description = "Flight Ticket",
            timestamp = monthMidTimestamp(0, 1)
        )

        if (includeCreditCardZeroLimit) {
            app.accountRepository.createAccount(
                name = "NoLimit Platinum Card",
                type = AccountType.LIABILITY,
                subType = AccountSubType.CREDIT_CARD,
                currency = "INR"
            )
        }

        if (includeSwingTrade) {
            val now = System.currentTimeMillis()
            app.database.investmentTradeDao().insertTrade(
                InvestmentTradeEntity(
                    accountId = bank.id,
                    symbol = "INFY",
                    companyName = "Infosys Ltd",
                    intentTag = IntentTag.TRADING,
                    tradeType = TradeType.SELL,
                    tradeTimestamp = now - 10 * 86_400_000L,
                    exitTimestamp = now - 2 * 86_400_000L,
                    quantity = 10.0,
                    entryPrice = 1500.0,
                    exitPrice = 1750.0,
                    grossPnl = 2500.0,
                    netPnl = 2400.0,
                    tradeStatus = TradeStatus.CLOSED
                )
            )
        }
    }

    @Test
    fun st01_healthTabKpisAndTrajectoryTimeframes() {
        seedMultiMonthHistory()
        launchToStatsTab()

        // Monthly Digest reflects last closed month (100k income - 40k expense = 60.0% saved)
        composeRule.waitForText("60.0% Saved", substring = true)
        composeRule.onNodeWithText("Savings", substring = false).assertIsDisplayed()
        composeRule.onNodeWithText("Runway", substring = false).assertIsDisplayed()
        composeRule.onNodeWithText("Debt", substring = false).assertIsDisplayed()
        composeRule.onNodeWithText("Credit", substring = false).assertIsDisplayed()
        // Without credit cards and positive savings, both Debt and Credit pillars earn 15/15
        assertTrue(
            "Expected both Debt and Credit pillars to show 15/15",
            composeRule.onAllNodesWithText("15/15").fetchSemanticsNodes().size == 2
        )

        // Net Worth Position & Trajectory timeframe chip toggles
        composeRule.waitForText("NET WORTH")
        composeRule.onNodeWithText("ASSETS").assertIsDisplayed()
        composeRule.onNodeWithText("LIABILITIES").assertIsDisplayed()
        composeRule.waitForText("6M TRAJECTORY")

        composeRule.onNodeWithText("12M").performClick()
        composeRule.waitForText("12M TRAJECTORY")

        composeRule.onNodeWithText("FY").performClick()
        composeRule.waitForText("FY TRAJECTORY")

        composeRule.onNodeWithText("6M").performClick()
        composeRule.waitForText("6M TRAJECTORY")

        // KPI rows (HealthKpiCard uppercases titles)
        scrollToText("FINANCIAL HEALTH SCORECARD", ignoreCase = true)
        scrollToText("Savings Rate", ignoreCase = true)
        composeRule.onNodeWithText("Burn Rate", ignoreCase = true).assertIsDisplayed()
        scrollToText("Net Worth Δ", ignoreCase = true)
        composeRule.onNodeWithText("Liquid Runway", ignoreCase = true).assertIsDisplayed()
        scrollToText("Debt Position", ignoreCase = true)
        composeRule.onNodeWithText("Liquid Cash", ignoreCase = true).assertIsDisplayed()

        LedgerInvariantAsserter.assertAllInvariants()
    }

    @Test
    fun st02_healthTabZeroLimitCreditCardNeutralScoreAndShortcuts() {
        seedMultiMonthHistory(includeCreditCardZeroLimit = true, includeSwingTrade = true)
        launchToStatsTab()

        // Zero-limit credit card receives neutral 10/15 instead of 15/15
        composeRule.waitForText("10/15")
        composeRule.onNodeWithText("10/15").assertIsDisplayed()

        scrollToText("Credit Usage", ignoreCase = true)
        composeRule.onNodeWithText("Credit Usage", ignoreCase = true).assertIsDisplayed()
        composeRule.onNodeWithText("No Limit", ignoreCase = true).assertIsDisplayed()
        composeRule.onNodeWithText("Set card limit to track", ignoreCase = true).assertIsDisplayed()

        // Trading & Investment Intel shortcut card (TradingIntelTile uppercases titles)
        scrollToText("TRADING & INVESTMENT INTEL", ignoreCase = true)
        scrollToText("Swing P&L", ignoreCase = true)
        composeRule.onNodeWithText("1 closed trades", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("Swing P&L", ignoreCase = true).performClick()
        composeRule.waitUntil(timeoutMillis = 10_000L) {
            composeRule.onAllNodesWithText("Swing P&L", ignoreCase = true)
                .fetchSemanticsNodes().isEmpty() ||
                    composeRule.onAllNodesWithText("TRADING & INVESTMENT INTEL", ignoreCase = true)
                        .fetchSemanticsNodes().isEmpty()
        }
        Espresso.pressBack()
        composeRule.waitForText("TRADING & INVESTMENT INTEL", ignoreCase = true)

        // Taxation & Annual P&L shortcut card
        scrollToText("TAXATION & ANNUAL P&L", ignoreCase = true)
        composeRule.onNodeWithText("Taxation & Annual P&L", ignoreCase = true).performClick()
        composeRule.waitUntil(timeoutMillis = 10_000L) {
            composeRule.onAllNodesWithText("P&L & Flows", substring = true)
                .fetchSemanticsNodes().isNotEmpty() ||
                    composeRule.onAllNodesWithText("Tax", substring = true)
                        .fetchSemanticsNodes().isNotEmpty()
        }
        Espresso.pressBack()
        composeRule.waitForText("Health")

        LedgerInvariantAsserter.assertAllInvariants()
    }

    @Test
    fun st03_splitTabDomainTogglePeriodPresetsAndCustomRange() {
        seedMultiMonthHistory()
        launchToStatsTab()

        composeRule.onNodeWithText("Split").performClick()
        composeRule.waitForText("CATEGORIES")
        composeRule.waitForText("Total Spent")
        composeRule.onAllNodesWithText("Groceries", substring = true).onFirst().assertIsDisplayed()
        scrollToText("Dining", substring = true)
        composeRule.onAllNodesWithText("Dining", substring = true).onFirst().assertIsDisplayed()
        scrollToText("Income ·", substring = true)

        // Toggle Expenses <-> Income domain
        composeRule.onNodeWithText("Income ·", substring = true).performClick()
        composeRule.waitForText("INCOME STREAMS")
        composeRule.waitForText("Total Inflow")
        composeRule.onAllNodesWithText("Salary Income", substring = true).onFirst()
            .assertIsDisplayed()

        composeRule.onNodeWithText("Expenses ·", substring = true).performClick()
        composeRule.waitForText("CATEGORIES")

        // Period presets & month stepper
        composeRule.onNodeWithText("Quarter").performClick()
        composeRule.waitForText("vs prev quarter", substring = true)
        composeRule.onNodeWithText("FY").performClick()
        composeRule.waitForText("vs prev FY", substring = true)
        composeRule.onNodeWithText("Month").performClick()
        composeRule.waitForText("vs prev month", substring = true)

        composeRule.onNodeWithContentDescription("Previous Period").performClick()
        composeRule.waitForText("Dining", substring = true)
        composeRule.onNodeWithContentDescription("Next Period").performClick()
        composeRule.waitForText("Groceries", substring = true)

        // Comparison baseline picker dropdown (avoid matching category delta strings)
        composeRule.onAllNodesWithText("vs prev month", substring = true).onFirst().performClick()
        composeRule.waitForText("vs Previous Period")
        composeRule.onNodeWithText("vs Same Period Last Year").assertIsDisplayed()
        composeRule.onNodeWithText("vs Custom Period...").assertIsDisplayed()
        composeRule.onNodeWithText("vs Same Period Last Year").performClick()
        composeRule.waitForText("vs last year", substring = true)

        // Custom date range sheet
        composeRule.onNodeWithText("Custom").performClick()
        composeRule.waitForText("Select Split Date Range")
        composeRule.onNodeWithText("30D").performClick()
        composeRule.onNodeWithText("Apply").performClick()
        composeRule.waitUntil(timeoutMillis = 10_000L) {
            composeRule.onAllNodes(isDialog()).fetchSemanticsNodes().isEmpty()
        }
        composeRule.waitForText("CATEGORIES")

        LedgerInvariantAsserter.assertAllInvariants()
    }

    @Test
    fun st04_splitTabCategoryDrilldownAndTransactionDetail() {
        seedMultiMonthHistory()
        launchToStatsTab()

        composeRule.onNodeWithText("Split").performClick()
        composeRule.waitForText("CATEGORIES")
        scrollToText("Dining")
        composeRule.onNodeWithText("Dining", substring = false).performClick()

        // Verify CategoryTransactionSheet opens with both Dining transactions
        composeRule.waitForText("2 transactions")
        composeRule.waitForText("Bistro Lunch")
        composeRule.onNodeWithText("Cafe Dinner").assertIsDisplayed()

        // Click through into Transaction Detail
        composeRule.onNodeWithText("Bistro Lunch").performClick()
        composeRule.waitUntil(timeoutMillis = 10_000L) {
            composeRule.onAllNodesWithText("2 transactions").fetchSemanticsNodes().isEmpty()
        }
        composeRule.waitForText("Bistro Lunch")
        composeRule.onAllNodesWithText("1,200", substring = true).onFirst().assertIsDisplayed()

        Espresso.pressBack()
        composeRule.waitForText("CATEGORIES")

        LedgerInvariantAsserter.assertAllInvariants()
    }

    @Test
    fun st05_trendsTabChartModesTimeframesAndCustomRange() {
        seedMultiMonthHistory()
        launchToStatsTab()

        composeRule.onNodeWithText("Trends").performClick()
        composeRule.waitForText("INCOME VS EXPENSES", ignoreCase = true)

        // Chart mode chips: Bar -> Line -> Combo -> Bar
        composeRule.onNodeWithText("Line").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Combo").performClick()
        composeRule.waitForText("Net")
        composeRule.onNodeWithText("Bar").performClick()
        composeRule.waitForIdle()

        // Timeframe chips
        composeRule.onNodeWithText("3M").performClick()
        composeRule.waitForText("3M", substring = true)
        composeRule.onNodeWithText("12M").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("FY").performClick()
        composeRule.waitForIdle()

        // Custom date range sheet
        composeRule.onNodeWithText("Custom").performClick()
        composeRule.waitForText("Select Trends Date Range")
        composeRule.onNodeWithText("30D").performClick()
        composeRule.onNodeWithText("Apply").performClick()
        composeRule.waitUntil(timeoutMillis = 10_000L) {
            composeRule.onAllNodes(isDialog()).fetchSemanticsNodes().isEmpty()
        }
        composeRule.waitForText("INCOME VS EXPENSES", ignoreCase = true)

        LedgerInvariantAsserter.assertAllInvariants()
    }

    @Test
    fun st06_trendsTabExpandPointCustomComparisonAndOpenInSplit() {
        seedMultiMonthHistory()
        launchToStatsTab()

        composeRule.onNodeWithText("Trends").performClick()
        composeRule.waitForText("INCOME VS EXPENSES", ignoreCase = true)

        // Expand current month row under Savings Rate Arc
        val curMonth = monthShortLabel(0)
        val trendRowMatcher = hasClickAction() and
                hasText(curMonth, substring = true) and
                hasText("Earned ", substring = true)
        scrollToText("SAVINGS RATE ARC", ignoreCase = true)
        val scrollables = composeRule.onAllNodes(verticalScrollable)
        if (composeRule.onAllNodes(trendRowMatcher).fetchSemanticsNodes().isEmpty() &&
            scrollables.fetchSemanticsNodes().isNotEmpty()
        ) {
            try {
                scrollables.onFirst().performScrollToNode(trendRowMatcher)
            } catch (_: Throwable) {
                repeat(8) {
                    if (composeRule.onAllNodes(trendRowMatcher).fetchSemanticsNodes()
                            .isNotEmpty()
                    ) {
                        return@repeat
                    }
                    scrollables.onFirst().performTouchInput { swipeUp() }
                    composeRule.waitForIdle()
                }
            }
        }
        composeRule.waitUntil(timeoutMillis = 10_000L) {
            composeRule.onAllNodes(trendRowMatcher).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onAllNodes(trendRowMatcher).let { rowNodes ->
            val targetIdx = rowNodes.fetchSemanticsNodes().lastIndex
            rowNodes[targetIdx].performScrollTo()
        }
        composeRule.waitForIdle()
        // Nudge the row above the bottom navigation bar if it landed at the viewport edge.
        if (scrollables.fetchSemanticsNodes().isNotEmpty()) {
            scrollables.onFirst().performTouchInput {
                swipeUp(
                    startY = bottom * 0.72f,
                    endY = bottom * 0.42f
                )
            }
            composeRule.waitForIdle()
        }
        composeRule.onAllNodes(trendRowMatcher).let { rowNodes ->
            val targetIdx = rowNodes.fetchSemanticsNodes().lastIndex
            rowNodes[targetIdx].performScrollTo().performClick()
        }
        composeRule.waitForIdle()
        // Give async expandedDetail loading a moment before scrolling.
        runCatching {
            composeRule.waitUntil(timeoutMillis = 3_000L) {
                composeRule.onAllNodes(hasText("Top Expenses")).fetchSemanticsNodes().isNotEmpty()
            }
        }
        scrollToText("Top Expenses")
        composeRule.waitForText("Top Expenses")
        scrollToText("Open in Split")
        composeRule.waitForText("Biggest: Flight Ticket", substring = true)

        // Jump to Split via "Open in Split"
        composeRule.onNodeWithText("Open in Split").performClick()
        composeRule.waitForText("CATEGORIES")
        composeRule.waitForText("Total Spent")

        // Return to Trends (remains scrolled on the expanded row) and exercise Custom Period A vs Period B
        composeRule.onNodeWithText("Trends").performClick()
        composeRule.waitForText("Top Expenses")
        // Scroll ComparePeriodsCard fully below the sticky tab bar so "Custom A vs B" is never
        // clipped above the viewport when clicked (scrollToText skips scrolling if partially composed).
        if (scrollables.fetchSemanticsNodes().isNotEmpty()) {
            runCatching {
                scrollables.onFirst().performScrollToNode(hasText("COMPARE PERIODS"))
            }
            composeRule.waitForIdle()
            val tabBottom = composeRule.onNodeWithText("Trends")
                .fetchSemanticsNode().boundsInRoot.bottom
            repeat(3) {
                val btnBounds = composeRule.onAllNodesWithText("Custom A vs B")
                    .fetchSemanticsNodes().firstOrNull()?.boundsInRoot ?: return@repeat
                if (btnBounds.top >= tabBottom + 8f) return@repeat
                scrollables.onFirst().performTouchInput {
                    swipeDown(startY = top + height * 0.30f, endY = top + height * 0.55f)
                }
                composeRule.waitForIdle()
            }
        }
        composeRule.waitForText("Custom A vs B")
        composeRule.onNodeWithText("Custom A vs B").performClick()

        composeRule.waitForText("Select Period A")
        composeRule.onNodeWithText("30D").performClick()
        composeRule.onNodeWithText("Next: Period B").performClick()

        composeRule.waitForText("Select Period B")
        composeRule.onNodeWithText("7D").performClick()
        composeRule.onNodeWithText("Apply").performClick()

        composeRule.waitUntil(timeoutMillis = 10_000L) {
            composeRule.onAllNodes(isDialog()).fetchSemanticsNodes().isEmpty()
        }
        composeRule.waitForText("Reset to Months")
        composeRule.onNodeWithText("Reset to Months").performClick()
        composeRule.waitForText("Custom A vs B")

        LedgerInvariantAsserter.assertAllInvariants()
    }
}
