package com.fidluc.moneymanager.uitest

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.util.Xml
import android.view.inputmethod.InputMethodManager
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fidluc.moneymanager.MainActivity
import com.fidluc.moneymanager.core.achievements.AchievementBadge
import com.fidluc.moneymanager.core.data.portability.DatePreset
import com.fidluc.moneymanager.core.data.portability.ExcelWorkbookGenerator
import com.fidluc.moneymanager.core.data.portability.ReportType
import com.fidluc.moneymanager.data.database.entity.InvestmentTradeEntity
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.IntentTag
import com.fidluc.moneymanager.data.database.model.TradeStatus
import com.fidluc.moneymanager.data.database.model.TradeType
import com.fidluc.moneymanager.domain.tax.TaxPolicyConfig
import com.fidluc.moneymanager.domain.tax.TaxProfileParser
import com.fidluc.moneymanager.feature.tax.TaxpayerType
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
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.io.FileOutputStream
import java.util.Calendar
import java.util.zip.ZipFile

/**
 * Phase 8 UI/UX test suite mapped 1:1 to `MoneyManager_Manual_QA_Test_Suite.xlsx`
 * Section 8 (Navigation, Stats, Tax, Reports, Calculator, Achievements, QA Lab & Tax XLSX):
 * TC-08-01 through TC-08-07.
 *
 * Manual-only checks (intentionally NOT automated on CPH2665):
 * - TC-08-05 live OS fingerprint / PIN biometric prompt (preference toggle & timeout sheet ARE tested).
 * - TC-08-08 OS 720p @ 1.5x font scale display override (avoids mutating physical device display settings).
 * - Google Drive OAuth remains manual per user directive; local backup/reports only.
 *
 * Verified live-code note:
 * - `FinancialCalculatorKeypad.kt` doc comment mentions GST shortcut slabs, but no GST slab
 *   buttons exist in the rendered keypad (users compute `1200+18%` via arithmetic `+` and `%` keys).
 */
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
@RunWith(AndroidJUnit4::class)
class Section08NavStatsTaxReportsUiTest {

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

    private val horizontalScrollable = hasScrollAction() and
            SemanticsMatcher.keyIsDefined(SemanticsProperties.HorizontalScrollAxisRange)

    @Before
    fun setUp() {
        TestStateResetter.seedCompletedOnboarding(
            currencySymbol = "₹",
            currencyCode = "INR",
            bankName = "HDFC Bank",
            bankBalance = 200_000.0,
            cashBalance = 15_000.0
        )
        // Always ensure biometric lock starts off so tests never stall on OS prompt
        runBlocking {
            TestStateResetter.app.appSettingsDataStore.setBiometricLockEnabled(false)
            TestStateResetter.app.taxTemplateRepository.setActiveTemplateId("in_new_2024")
        }
        scenario = null
    }

    @After
    fun tearDown() {
        runBlocking {
            TestStateResetter.app.appSettingsDataStore.setBiometricLockEnabled(false)
            TestStateResetter.app.taxTemplateRepository.setActiveTemplateId("in_new_2024")
        }
        // ActivityScenario is closed by ScreenshotTestRule after any failure screenshot capture.
    }

    private fun launchMain() {
        scenario = ActivityScenario.launch(MainActivity::class.java)
        composeRule.waitForText("Trans")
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

    private fun scrollToTextInMainList(
        text: String,
        substring: Boolean = false,
        ignoreCase: Boolean = true
    ) {
        val matcher = hasText(text, substring = substring, ignoreCase = ignoreCase)
        val existing = composeRule.onAllNodes(matcher).fetchSemanticsNodes()
        if (existing.isEmpty()) {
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
        try {
            composeRule.onAllNodes(matcher).onFirst().performScrollTo()
        } catch (_: Throwable) {
            // Already visible or inside a LazyColumn item after performScrollToNode
        }
    }

    private fun openSettingsTab() {
        composeRule.onNodeWithText("Settings").performClick()
        composeRule.waitForText("DISPLAY & REGIONAL", ignoreCase = true)
    }

    private fun openSettingsDestination(rowTitle: String, expectedScreenTitle: String) {
        openSettingsTab()
        scrollToTextInMainList(rowTitle)
        composeRule.onNodeWithText(rowTitle).performClick()
        composeRule.waitForText(expectedScreenTitle)
    }

    private fun seedFinancialFixture(
        salaryAmount: Double = 100_000.0,
        expenseAmount: Double = 15_000.0,
        includeEquityAndTrades: Boolean = false
    ) = runBlocking {
        val app = TestStateResetter.app
        val allAccounts = app.database.accountDao().getAllAccounts()
        val bank = allAccounts.first { it.name == "HDFC Bank" }

        val incomeCat = allAccounts.firstOrNull {
            it.type == AccountType.INCOME && it.isActive
        } ?: app.accountRepository.getAccountById(
            app.accountRepository.createAccount(
                name = "Monthly Salary",
                type = AccountType.INCOME,
                subType = AccountSubType.INCOME_CATEGORY,
                currency = "INR"
            )
        )!!

        val expenseCat = allAccounts.firstOrNull {
            it.type == AccountType.EXPENSE && it.isActive
        } ?: app.accountRepository.getAccountById(
            app.accountRepository.createAccount(
                name = "Dining",
                type = AccountType.EXPENSE,
                subType = AccountSubType.EXPENSE_CATEGORY,
                currency = "INR"
            )
        )!!

        val now = System.currentTimeMillis()
        app.transactionRepository.recordIncome(
            amount = salaryAmount,
            toAccountId = bank.id,
            categoryAccountId = incomeCat.id,
            description = "Acme Corp Salary",
            timestamp = now - 2 * 86_400_000L
        )
        app.transactionRepository.recordExpense(
            amount = expenseAmount,
            fromAccountId = bank.id,
            categoryAccountId = expenseCat.id,
            description = "Spice Garden Dining",
            timestamp = now - 86_400_000L
        )

        if (includeEquityAndTrades) {
            val openingEquityId = allAccounts.firstOrNull {
                it.type == AccountType.EQUITY && it.subType == AccountSubType.CAPITAL
            }?.id ?: 1L
            val brokerId = allAccounts.firstOrNull {
                it.name == "Zerodha" && it.subType == AccountSubType.BROKERAGE
            }?.id ?: app.accountRepository.createAccount(
                name = "Zerodha",
                type = AccountType.ASSET,
                subType = AccountSubType.BROKERAGE,
                currency = "INR"
            )
            app.transactionRepository.setOrUpdateOpeningBalance(
                accountId = brokerId,
                amount = 100_000.0,
                openingEquityAccountId = openingEquityId,
                accountName = "Zerodha",
                accountType = AccountType.ASSET
            )
            // Open holding with unrealized loss so TaxHarvestingCard renders (Sec 70/71 tax-loss offset)
            app.investmentRepository.buySecurityFromBrokerageWallet(
                brokerageAccountId = brokerId,
                symbol = "TCS",
                name = "Tata Consultancy Services",
                assetType = "EQUITY",
                intentTag = IntentTag.LONG_TERM,
                quantity = 10.0,
                buyPrice = 3800.0,
                currentPrice = 3000.0
            )
            // Closed equity trade inside current FY so CapitalGainsCard renders
            app.database.investmentTradeDao().insertTrade(
                InvestmentTradeEntity(
                    accountId = brokerId,
                    symbol = "INFY",
                    companyName = "Infosys Limited",
                    assetType = "EQUITY",
                    intentTag = IntentTag.LONG_TERM,
                    tradeType = TradeType.SELL,
                    tradeTimestamp = now - 10 * 86_400_000L,
                    exitTimestamp = now - 86_400_000L,
                    quantity = 10.0,
                    entryPrice = 1500.0,
                    exitPrice = 1600.0,
                    grossPnl = 1000.0,
                    netPnl = 1000.0,
                    tradeStatus = TradeStatus.CLOSED
                )
            )
        }
    }

    private fun currentFyBounds(): Pair<Long, Long> {
        val now = Calendar.getInstance()
        val year = now.get(Calendar.YEAR)
        val month = now.get(Calendar.MONTH) // 0-indexed; April = 3
        val startYear = if (month >= Calendar.APRIL) year else year - 1
        val start = Calendar.getInstance().apply {
            set(startYear, Calendar.APRIL, 1, 0, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val end = Calendar.getInstance().apply {
            set(startYear + 1, Calendar.MARCH, 31, 23, 59, 59)
            set(Calendar.MILLISECOND, 999)
        }.timeInMillis
        return start to end
    }

    /**
     * TC-08-01: 5-Tab Bottom Navigation & Stats (Health | Split | Trends).
     */
    @Test
    fun tc08_01_fiveTabBottomNavAndStats() {
        seedFinancialFixture(salaryAmount = 100_000.0, expenseAmount = 15_000.0)
        launchMain()

        // Confirm 5 bottom tabs (no "Envelopes" bottom tab)
        listOf("Trans", "Accounts", "Wealth", "Stats", "Settings").forEach { label ->
            composeRule.onNodeWithText(label).assertIsDisplayed()
        }
        assertTrue(
            "Bottom nav should not contain 'Envelopes'",
            composeRule.onAllNodes(
                hasText("Envelopes") and hasClickAction()
            ).fetchSemanticsNodes().isEmpty()
        )

        // Cycle through all 5 bottom navigation tabs
        composeRule.onNodeWithText("Accounts").performClick()
        composeRule.waitForText("CASH & BANKS", ignoreCase = true)

        composeRule.onNodeWithText("Wealth").performClick()
        composeRule.waitForText("Invest")

        composeRule.onNodeWithText("Settings").performClick()
        composeRule.waitForText("DISPLAY & REGIONAL", ignoreCase = true)

        composeRule.onNodeWithText("Stats").performClick()
        composeRule.waitForText("Stats")
        scrollToTextInMainList("FINANCIAL HEALTH SCORECARD", ignoreCase = true)
        composeRule.onNodeWithText("Savings Rate", substring = true, ignoreCase = true)
            .assertIsDisplayed()

        // Verify Stats top-bar Reports icon button
        composeRule.waitForContentDescription("Financial Reports & Tax Statements")

        // Switch across Health | Split | Trends sub-tabs
        composeRule.onAllNodesWithText("Split").onFirst().performClick()
        composeRule.waitForIdle()
        composeRule.onAllNodesWithText("Trends").onFirst().performClick()
        composeRule.waitForIdle()
        composeRule.onAllNodesWithText("Health").onFirst().performClick()
        composeRule.waitForIdle()

        LedgerInvariantAsserter.assertAllInvariants()
    }

    /**
     * TC-08-02: Taxation & Annual P&L + Regime Benchmark + TaxHarvestingCard + Export Sheet.
     */
    @Test
    fun tc08_02_taxAndPnlTabsRegimesAndExportSheet() {
        seedFinancialFixture(
            salaryAmount = 1_200_000.0,
            expenseAmount = 25_000.0,
            includeEquityAndTrades = true
        )
        launchMain()
        openSettingsDestination("Taxation & Profit/Loss (P&L)", "Tax & Profit/Loss")

        // Verify both top tabs
        composeRule.onNodeWithText("Tax & Regimes").assertIsDisplayed()
        composeRule.onNodeWithText("P&L & Flows").assertIsDisplayed()

        // Toggle Salaried <-> Business chips
        composeRule.waitForText("Salaried")
        composeRule.onNodeWithText("Business").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Salaried").performClick()
        composeRule.waitForIdle()

        // Ongoing FY shows "Annualize YTD Income" switch
        composeRule.waitForText("Annualize YTD Income")

        // Benchmark comparison (India New auto-pairs with India Old -> "Change" shown by default)
        scrollToTextInMainList("TAX PROFILE COMPARISON & SAVINGS")
        val pickerTrigger =
            if (composeRule.onAllNodesWithText("Change").fetchSemanticsNodes().isNotEmpty()) {
                "Change"
            } else {
                "Compare"
            }
        composeRule.onNodeWithText(pickerTrigger).performClick()
        composeRule.waitForText("Compare Against Profile")
        composeRule.onNodeWithText("Flat 15% Universal Benchmark", substring = true).performClick()
        composeRule.waitForText("Change")
        composeRule.waitForText("Reset")
        composeRule.onNodeWithText("Reset").performClick()
        composeRule.waitForIdle()

        // India Chapter VI-A Deductions Adjust button
        scrollToTextInMainList("Chapter VI-A Deductions")
        composeRule.waitForText("Adjust")

        // TaxHarvestingCard with signed "Realized:" line
        scrollToTextInMainList("TAX HARVESTING & SEC 112A")
        composeRule.waitForText("Realized:", substring = true)

        // Top-bar Share icon -> Export Tax & Annual P&L (.xlsx) options sheet
        composeRule.onNodeWithContentDescription("Export Fiscal Year Excel").performClick()
        composeRule.waitForText("Export Tax & Annual P&L (.xlsx)")
        composeRule.onNodeWithText("Personal (Income-Only)").assertIsDisplayed()
        composeRule.onNodeWithText("Business (Income − Exp)").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Personal (Income-Only)").performClick()
        composeRule.onNodeWithText("Cancel").performClick()
        composeRule.waitForIdle()

        // Switch to P&L & Flows tab
        composeRule.onNodeWithText("P&L & Flows").performClick()
        composeRule.waitForText(
            "FISCAL YEAR CATEGORY FLOWS",
            substring = true,
            timeoutMillis = 10_000
        )

        LedgerInvariantAsserter.assertAllInvariants()
    }

    /**
     * TC-08-03: Financial Reports (6 ReportTypes, 7 DatePresets, CSV + XLSX local generation).
     */
    @Test
    fun tc08_03_financialReportsTypesPresetsAndLocalExports() {
        seedFinancialFixture(
            salaryAmount = 100_000.0,
            expenseAmount = 15_000.0,
            includeEquityAndTrades = true
        )
        launchMain()
        openSettingsDestination("Financial Reports & Tax Statements", "Financial Reports")

        // Verify all 6 ReportTypes are selectable and button switches CSV vs XLSX label
        ReportType.entries.forEach { reportType ->
            scrollToTextInMainList(reportType.displayName)
            composeRule.onNodeWithText(reportType.displayName).performClick()
            composeRule.waitForIdle()
        }
        // Fiscal-Year Workbook is currently selected -> export button omits "(CSV)"
        composeRule.waitForText("Export Fiscal-Year Workbook (.xlsx)")
        // Select Profit & Loss (P&L) -> export button includes "(CSV)"
        scrollToTextInMainList(ReportType.PNL.displayName)
        composeRule.onNodeWithText(ReportType.PNL.displayName).performClick()
        composeRule.waitForText("Export Profit & Loss (P&L) (CSV)")

        // Verify DatePreset chips (scroll horizontally for tail items)
        scrollToTextInMainList("Time-Scoping Range")
        val presetRow = composeRule.onAllNodes(horizontalScrollable).onFirst()
        DatePreset.entries.forEach { preset ->
            try {
                presetRow.performScrollToNode(hasText(preset.label))
            } catch (_: Throwable) {
                // Already visible
            }
            composeRule.waitForText(preset.label)
        }
        // Select This Month and verify live preview renders
        presetRow.performScrollToNode(hasText(DatePreset.THIS_MONTH.label))
        composeRule.onNodeWithText(DatePreset.THIS_MONTH.label).performClick()
        composeRule.waitForIdle()

        // Local generation check (bypasses OS SAF CreateDocument picker)
        val (fyStart, fyEnd) = currentFyBounds()
        val repo = TestStateResetter.app.dataPortabilityRepository
        val outFile = File(TestStateResetter.context.cacheDir, "tc08_03_fy_report.xlsx")
        try {
            runBlocking {
                val pnlCsv = repo.generatePnlReport(fyStart, fyEnd, "₹")
                val bsCsv = repo.generateBalanceSheetReport(fyEnd, "₹")
                val ledgerCsv = repo.generateLedgerLogReport(fyStart, fyEnd, "₹")
                val cgCsv = repo.generateTaxCapitalGainsReport(fyStart, fyEnd, "₹")
                val catCsv = repo.generateCategorySpendReport(fyStart, fyEnd, "₹")

                assertTrue(
                    "P&L CSV should contain content",
                    pnlCsv.isNotBlank() && pnlCsv.contains(",")
                )
                assertTrue(
                    "Balance Sheet CSV should contain content",
                    bsCsv.isNotBlank() && bsCsv.contains(",")
                )
                assertTrue(
                    "Ledger Audit CSV should contain transaction",
                    ledgerCsv.contains("Acme Corp Salary")
                )
                assertTrue(
                    "Capital Gains CSV should contain content",
                    cgCsv.isNotBlank() && cgCsv.contains(",")
                )
                assertTrue(
                    "Category Spend CSV should contain content",
                    catCsv.isNotBlank() && catCsv.contains(",")
                )

                val exportedRows = FileOutputStream(outFile).use { out ->
                    repo.exportFiscalYearWorkbookXlsx(fyStart, fyEnd, out)
                }
                assertTrue("Expected exported transaction count > 0", exportedRows > 0)
            }

            val sheets = readXlsxSheetNames(outFile)
            assertTrue(
                "Expected Tax_and_Annual_PnL sheet in $sheets",
                sheets.contains("Tax_and_Annual_PnL")
            )
            assertTrue(
                "Expected Profit_and_Loss sheet in $sheets",
                sheets.contains("Profit_and_Loss")
            )
            assertTrue("Expected Balance_Sheet sheet in $sheets", sheets.contains("Balance_Sheet"))
        } finally {
            outFile.delete()
        }
    }

    /**
     * TC-08-04: Financial Calculator & GST + Trophy Cabinet (Achievements).
     *
     * Note: Live keypad has no dedicated GST slab shortcut buttons (doc comment drift);
     * calculates `1200+18%` via standard arithmetic keys (`+` and `%`).
     */
    @Test
    fun tc08_04_calculatorAndTrophyCabinet() {
        // Seed one unlocked achievement so Trophy Cabinet exercises both Unlocked and Locked sheets
        runBlocking {
            TestStateResetter.app.appConfigDataStore.unlockBadge(
                AchievementBadge.FIRST_STEP.name
            )
        }
        launchMain()
        openSettingsDestination("Financial Calculator & GST", "Financial Calculator")

        // Tap 1200+18% =
        listOf("1", "2", "0", "0", "+", "1", "8", "%", "=").forEach { key ->
            composeRule.onNode(
                hasText(key) and hasClickAction()
            ).performClick()
        }
        composeRule.waitForText("CALCULATION TAPE (1)")
        composeRule.onNodeWithText("Copy Result").assertIsDisplayed()
        // Appears in both the tape card and the active live result display
        assertTrue(
            "Expected 1,416.00 in calculator display/tape",
            composeRule.onAllNodesWithText("1,416.00", substring = true)
                .fetchSemanticsNodes().isNotEmpty()
        )
        composeRule.onAllNodesWithText("1,416.00", substring = true).onFirst().assertIsDisplayed()
        composeRule.onNodeWithText("New Transaction").assertIsEnabled()

        // Overflow -> Clear Tape
        composeRule.onNodeWithContentDescription("More Options").performClick()
        composeRule.waitForText("Clear Tape")
        composeRule.onNodeWithText("Clear Tape").performClick()
        composeRule.waitForIdle()
        assertTrue(
            "Calculation tape should be cleared",
            composeRule.onAllNodesWithText("CALCULATION TAPE", substring = true)
                .fetchSemanticsNodes().isEmpty()
        )

        // Back to Settings -> Achievements & Milestones
        composeRule.onNodeWithContentDescription("Back").performClick()
        composeRule.waitForText("Settings")
        scrollToTextInMainList("Achievements & Milestones")
        composeRule.onNodeWithText("Achievements & Milestones").performClick()
        composeRule.waitForText("Trophy Cabinet")

        // Verify Debug-only "Milestone Test Lab" overflow item
        composeRule.onNodeWithContentDescription("More Options").performClick()
        composeRule.waitForText("Milestone Test Lab")
        // Dismiss overflow menu by clicking outside / pressing back
        androidx.test.espresso.Espresso.pressBack()
        composeRule.waitForIdle()

        // Verify Unlocked badge sheet
        composeRule.waitForText("All (", substring = true)
        val firstTxTitle = AchievementBadge.FIRST_STEP.title
        scrollToTextInMainList(firstTxTitle)
        composeRule.onNodeWithText(firstTxTitle).performClick()
        composeRule.waitForText("WHAT WAS ACCOMPLISHED")
        composeRule.onNodeWithText("Replay Celebration").assertIsDisplayed()
        composeRule.onNodeWithText("Close").performClick()
        composeRule.waitForIdle()

        // Verify Locked badge sheet (pick a high-tier badge unlikely to be unlocked on fresh seed)
        val lockedTitle = AchievementBadge.STREAK_365.title
        scrollToTextInMainList(lockedTitle)
        composeRule.onNodeWithText(lockedTitle).performClick()
        composeRule.waitForText("HOW TO UNLOCK")
        composeRule.onNodeWithText("Got It").performClick()
        composeRule.waitForIdle()
    }

    /**
     * TC-08-05: Privacy & Device Security + Inactivity Lock Timeout + QA Lab Integrity Audits.
     *
     * Live OS fingerprint / PIN prompt remains a manual check.
     */
    @Test
    fun tc08_05_settingsPrivacySecurityAndQaLabAudits() {
        seedFinancialFixture(salaryAmount = 80_000.0, expenseAmount = 12_000.0)
        launchMain()
        openSettingsTab()

        // Verify Privacy & Device Security section header and rows
        scrollToTextInMainList("PRIVACY & DEVICE SECURITY", ignoreCase = true)
        composeRule.waitForText("Biometric / PIN Screen Lock")

        // Enable Biometric lock via DataStore only if hardware enrolled, or click toggle safely
        runBlocking {
            TestStateResetter.app.appSettingsDataStore.setBiometricLockEnabled(true)
        }
        scrollToTextInMainList("Inactivity Lock Timeout")
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Inactivity Lock Timeout").performClick()
        // Wait for an option unique to the sheet ("Immediately" already appears as the row subtitle)
        composeRule.waitForText("30 seconds")
        listOf("Immediately", "30 seconds", "1 minute", "5 minutes").forEach { label ->
            assertTrue(
                "Expected '$label' timeout option",
                composeRule.onAllNodesWithText(label).fetchSemanticsNodes().isNotEmpty()
            )
        }
        // Pick "5 minutes" from the bottom sheet (onLast targets the top-layer modal sheet)
        composeRule.onAllNodesWithText("5 minutes").let { nodes ->
            nodes[nodes.fetchSemanticsNodes().lastIndex].performClick()
        }
        // Wait for the ModalBottomSheet exit animation to complete before interacting with Settings list
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            composeRule.onAllNodesWithText("Immediately").fetchSemanticsNodes().isEmpty()
        }

        // Turn biometric lock back OFF so subsequent screens/tests remain unlocked
        runBlocking {
            TestStateResetter.app.appSettingsDataStore.setBiometricLockEnabled(false)
        }
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            composeRule.onAllNodesWithText("Inactivity Lock Timeout").fetchSemanticsNodes()
                .isEmpty()
        }

        // Open Debug-only Developer & QA Hub
        scrollToTextInMainList("Open Developer & QA Hub")
        val qaRow = composeRule.onNode(
            hasText("Open Developer & QA Hub") and hasClickAction()
        )
        qaRow.performScrollTo()
        composeRule.waitForIdle()
        // Wait for any transient snackbar overlaying the bottom card row to clear
        composeRule.waitUntil(timeoutMillis = 6_000L) {
            composeRule.onAllNodesWithText("Inactivity lock timeout", substring = true)
                .fetchSemanticsNodes().isEmpty() &&
                    composeRule.onAllNodesWithText("Biometric app lock", substring = true)
                        .fetchSemanticsNodes().isEmpty()
        }
        qaRow.performClick()
        composeRule.waitForText("Testing & QA Lab")

        // Verify 4 tabs
        composeRule.onNodeWithText("DB & Audits").assertIsDisplayed()
        composeRule.onNodeWithText("Perf & Plans").assertIsDisplayed()
        composeRule.onNodeWithText("Workers").assertIsDisplayed()
        composeRule.onNodeWithText("Labs").assertIsDisplayed()

        // Toggle Verbose App Console Logging switch ON then OFF
        val loggingSwitch = composeRule.onAllNodes(isToggleable()).onFirst()
        loggingSwitch.performClick()
        composeRule.waitForIdle()
        loggingSwitch.performClick()
        composeRule.waitForIdle()

        // Run Double-Entry Parity Audit
        scrollToTextInMainList("Run Double-Entry Parity Audit")
        composeRule.onNodeWithText("Run Double-Entry Parity Audit").performClick()
        composeRule.waitForText("PASS: All active journal entries are balanced", substring = true)

        // Run Liquid vs Envelope Pool Audit
        scrollToTextInMainList("Run Liquid vs Envelope Pool Audit")
        composeRule.onNodeWithText("Run Liquid vs Envelope Pool Audit").performClick()
        composeRule.waitForText("PASS: Liquid=", substring = true)

        // Run updated_at Timestamp Audit
        scrollToTextInMainList("Run updated_at Timestamp Audit")
        composeRule.onNodeWithText("Run updated_at Timestamp Audit").performClick()
        composeRule.waitForText("PASS: All 12 audited tables", substring = true)

        // Visit remaining 3 tabs briefly to confirm clean rendering
        composeRule.onNodeWithText("Perf & Plans").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Workers").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Labs").performClick()
        composeRule.waitForIdle()
    }

    /**
     * TC-08-06: Country-Adaptive Tax Templates (8 seeded) & Full Profile JSON Editor.
     */
    @Test
    fun tc08_06_adaptiveTaxTemplatesAndJsonEditor() {
        seedFinancialFixture(salaryAmount = 1_000_000.0, expenseAmount = 20_000.0)
        launchMain()
        openSettingsDestination("Taxation & Profit/Loss (P&L)", "Tax & Profit/Loss")

        // Confirm all 8 seeded templates exist in Room DB
        val seededIds = runBlocking {
            TestStateResetter.app.database.taxTemplateDao().observeAllTemplates().first()
                .map { it.id }.toSet()
        }
        val expectedIds = setOf(
            "in_new_2024",
            "in_old_2024",
            "us_federal_2024",
            "uk_hmrc_2024",
            "sg_iras_2024",
            "au_ato_2024",
            "universal_custom",
            "universal_flat_15"
        )
        assertTrue(
            "Missing seeded tax templates: ${expectedIds - seededIds}",
            seededIds.containsAll(expectedIds)
        )

        // Open Tax Profile Picker & select Singapore - IRAS (Zero Capital Gains)
        composeRule.onNodeWithText("Profile:", substring = true).performClick()
        composeRule.waitForText("Select Tax Profile")
        scrollToTextInMainList("Singapore - IRAS (Zero Capital Gains)")
        composeRule.onNodeWithText("Singapore - IRAS (Zero Capital Gains)").performClick()
        composeRule.waitForText("Profile: Singapore - IRAS", substring = true)
        // Non-India profile renders UniversalTaxProgressiveCard
        scrollToTextInMainList("PROGRESSIVE TAX ASSESSMENT")

        // Switch to Australia - ATO (FY Jul-Jun + 2% Medicare)
        composeRule.onNodeWithText("Profile:", substring = true).performClick()
        composeRule.waitForText("Select Tax Profile")
        scrollToTextInMainList("Australia - ATO (FY Jul-Jun + 2% Medicare)")
        composeRule.onNodeWithText("Australia - ATO (FY Jul-Jun + 2% Medicare)").performClick()
        composeRule.waitForText("Profile: Australia - ATO", substring = true)

        // Open TaxTemplateEditorScreen via "New" button
        composeRule.onNodeWithText("Profile:", substring = true).performClick()
        composeRule.waitForText("Select Tax Profile")
        composeRule.onNodeWithText("New").performClick()
        composeRule.waitForText("Create Tax Profile")

        // Verify Multi-Row Builder adaptive rules chips
        composeRule.onNodeWithText("Multi-Row Builder").assertIsDisplayed()
        scrollToTextInMainList("Adaptive Country Rules")
        composeRule.waitForText("No Rebate")
        composeRule.waitForText("Full Rebate")
        composeRule.waitForText("Marginal")
        composeRule.waitForText("Itemized")
        composeRule.waitForText("STCL→LTCG")
        composeRule.waitForText("Cess on CG")

        // Switch to JSON Editor tab & test Full Profile JSON copy/import + malformed JSON rejection
        composeRule.onNodeWithText("JSON Editor").performClick()
        composeRule.waitForText("Copy Full Profile JSON")
        composeRule.onNodeWithText("Import Profile JSON").assertIsDisplayed()
        composeRule.onNodeWithText("Copy JSON").assertIsDisplayed()
        composeRule.onNodeWithText("Paste JSON").assertIsDisplayed()

        // Save existing clipboard so test never pollutes the physical device clipboard
        var previousClip: ClipData? = null
        scenario?.onActivity { activity ->
            val cm = activity.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            previousClip = cm.primaryClip
        }
        try {
            // Valid round-trip via clipboard
            composeRule.onNodeWithText("Copy Full Profile JSON").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithText("Import Profile JSON").performClick()
            composeRule.waitForIdle()

            // Malformed JSON shows error
            scenario?.onActivity { activity ->
                val cm = activity.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("Bad JSON", "{not valid json"))
            }
            composeRule.onNodeWithText("Import Profile JSON").performClick()
            composeRule.waitForIdle()
            assertTrue(
                "Expected JSON error message after importing malformed JSON",
                composeRule.onAllNodes(hasText("Invalid", substring = true, ignoreCase = true))
                    .fetchSemanticsNodes().isNotEmpty() ||
                        composeRule.onAllNodes(
                            hasText(
                                "Unexpected",
                                substring = true,
                                ignoreCase = true
                            )
                        )
                            .fetchSemanticsNodes().isNotEmpty() ||
                        composeRule.onAllNodes(
                            hasText(
                                "Expected",
                                substring = true,
                                ignoreCase = true
                            )
                        )
                            .fetchSemanticsNodes().isNotEmpty()
            )
        } finally {
            scenario?.onActivity { activity ->
                val cm = activity.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                val clip = previousClip
                if (clip != null) {
                    cm.setPrimaryClip(clip)
                } else if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
                    cm.clearPrimaryClip()
                }
            }
        }

        // Direct parser check on SG/AU templates
        val sgEntity = runBlocking {
            TestStateResetter.app.taxTemplateRepository.getTemplateById("sg_iras_2024")
        }
        val auEntity = runBlocking {
            TestStateResetter.app.taxTemplateRepository.getTemplateById("au_ato_2024")
        }
        assertNotNull(sgEntity)
        assertNotNull(auEntity)
        assertEquals(1, sgEntity!!.fiscalYearStartMonth)
        assertEquals(0.0, sgEntity.ltcgRate, 0.0001)
        assertEquals(7, auEntity!!.fiscalYearStartMonth)
        assertEquals(2.0, auEntity.cessOrSurtaxPct, 0.0001)
        assertEquals(false, auEntity.applyCessToCapitalGains)
        assertTrue(TaxProfileParser.parseFullProfileJson("not json").isFailure)
        val roundTrippedAu = TaxProfileParser.parseFullProfileJson(
            TaxProfileParser.serializeFullProfileJson(auEntity)
        ).getOrThrow()
        assertEquals(auEntity.fiscalYearStartMonth, roundTrippedAu.fiscalYearStartMonth)
        assertEquals(auEntity.applyCessToCapitalGains, roundTrippedAu.applyCessToCapitalGains)

        // Make an actual edit so back navigation triggers the unsaved-changes discard dialog
        scrollToTextInMainList("Custom Tax Profile")
        composeRule.onNodeWithText("Custom Tax Profile").performTextInput(" Modified")
        safeCloseKeyboard()
        androidx.test.espresso.Espresso.pressBack()
        composeRule.waitForText("Discard Changes?")
        composeRule.onNode(hasText("Discard") and hasAnyAncestor(isDialog())).performClick()
        composeRule.waitForIdle()
    }

    /**
     * TC-08-07: Tax .xlsx Export C5/C8 Cess Split & C9-C14 Formula Integrity.
     *
     * Verifies BOTH:
     * - Test A: India profile (cess 4%, applyCessToCapitalGains = true) -> C8 includes 4% cess.
     * - Test B: au_ato_2024 (2% Medicare, applyCessToCapitalGains = false) -> C8 omits Medicare levy.
     */
    @Test
    fun tc08_07_taxXlsxExportCessSplitAndFormulaIntegrity() {
        val (fyStart, fyEnd) = currentFyBounds()
        val bankId = runBlocking {
            val app = TestStateResetter.app
            val bank = app.database.accountDao().getAllAccounts().first { it.name == "HDFC Bank" }
            app.database.investmentTradeDao().insertTrade(
                InvestmentTradeEntity(
                    accountId = bank.id,
                    symbol = "TESTEQ",
                    companyName = "Test Equity",
                    assetType = "EQUITY",
                    intentTag = IntentTag.LONG_TERM,
                    tradeType = TradeType.SELL,
                    tradeTimestamp = fyStart + 86_400_000L,
                    exitTimestamp = fyStart + 10L * 86_400_000L,
                    quantity = 10.0,
                    entryPrice = 100.0,
                    exitPrice = 200.0,
                    grossPnl = 1000.0,
                    netPnl = 1000.0,
                    tradeStatus = TradeStatus.CLOSED
                )
            )
            bank.id
        }
        assertTrue(bankId > 0L)

        val fileIndia = File(TestStateResetter.context.cacheDir, "tc08_07_india.xlsx")
        val fileAu = File(TestStateResetter.context.cacheDir, "tc08_07_au.xlsx")
        try {
            val db = TestStateResetter.app.database
            runBlocking {
                // Test A: India (4% cess applied to CG)
                FileOutputStream(fileIndia).use { out ->
                    ExcelWorkbookGenerator.generateFiscalYearWorkbook(
                        database = db,
                        startTime = fyStart,
                        endTime = fyEnd,
                        outputStream = out,
                        taxContext = ExcelWorkbookGenerator.TaxWorkbookExportContext(
                            taxpayerType = TaxpayerType.SALARIED,
                            profileName = "India New",
                            estimatedIncomeTax = 1040.0,
                            allowableDeductions = 0.0,
                            taxPolicyConfig = TaxPolicyConfig(
                                stcgRate = 0.20,
                                ltcgRate = 0.125,
                                cessOrSurtaxPct = 4.0,
                                applyCessToCapitalGains = true
                            ),
                            cessOrSurtaxPct = 4.0,
                            applyCessToCapitalGains = true
                        )
                    )
                }

                // Test B: Australia (2% Medicare NOT applied to CG)
                FileOutputStream(fileAu).use { out ->
                    ExcelWorkbookGenerator.generateFiscalYearWorkbook(
                        database = db,
                        startTime = fyStart,
                        endTime = fyEnd,
                        outputStream = out,
                        taxContext = ExcelWorkbookGenerator.TaxWorkbookExportContext(
                            taxpayerType = TaxpayerType.SALARIED,
                            profileName = "Australia - ATO",
                            estimatedIncomeTax = 1020.0,
                            allowableDeductions = 0.0,
                            taxPolicyConfig = TaxPolicyConfig(
                                stcgRate = 0.30,
                                ltcgRate = 0.15,
                                cessOrSurtaxPct = 2.0,
                                applyCessToCapitalGains = false
                            ),
                            cessOrSurtaxPct = 2.0,
                            applyCessToCapitalGains = false
                        )
                    )
                }
            }

            // Verify Test A (India): C5=1040, C8=208 (= 1000 * 0.20 * 1.04), formulas intact
            val indiaCells = readXlsxSheetCells(fileIndia, "Tax_and_Annual_PnL")
            assertEquals(
                "India C5",
                1040.0,
                indiaCells["C5"]?.value?.toDoubleOrNull() ?: -1.0,
                0.01
            )
            assertEquals(
                "India C8 (incl. 4% cess)",
                208.0,
                indiaCells["C8"]?.value?.toDoubleOrNull() ?: -1.0,
                0.01
            )
            assertEquals("India C11 formula", "SUM(C9:C10)", indiaCells["C11"]?.formula)
            assertEquals("India C12 formula", "C5+C8-C11", indiaCells["C12"]?.formula)
            assertEquals("India C14 formula", "C2-C13-C5-C8", indiaCells["C14"]?.formula)

            // Verify Test B (Australia): C5=1020, C8=300 (= 1000 * 0.30, NO 2% Medicare), formulas intact
            val auCells = readXlsxSheetCells(fileAu, "Tax_and_Annual_PnL")
            assertEquals("AU C5", 1020.0, auCells["C5"]?.value?.toDoubleOrNull() ?: -1.0, 0.01)
            assertEquals(
                "AU C8 (no Medicare levy)",
                300.0,
                auCells["C8"]?.value?.toDoubleOrNull() ?: -1.0,
                0.01
            )
            assertEquals("AU C11 formula", "SUM(C9:C10)", auCells["C11"]?.formula)
            assertEquals("AU C12 formula", "C5+C8-C11", auCells["C12"]?.formula)
            assertEquals("AU C14 formula", "C2-C13-C5-C8", auCells["C14"]?.formula)
        } finally {
            fileIndia.delete()
            fileAu.delete()
        }
    }

    // --- Minimal zero-dependency OOXML (.xlsx) inspection helpers ---

    private data class XlsxCell(
        val value: String?,
        val formula: String?
    )

    private fun readXlsxSheetNames(file: File): List<String> {
        ZipFile(file).use { zip ->
            val entry = zip.getEntry("xl/workbook.xml") ?: return emptyList()
            val names = mutableListOf<String>()
            zip.getInputStream(entry).use { stream ->
                val parser = Xml.newPullParser()
                parser.setInput(stream, "UTF-8")
                var event = parser.eventType
                while (event != XmlPullParser.END_DOCUMENT) {
                    if (event == XmlPullParser.START_TAG && parser.name == "sheet") {
                        parser.getAttributeValue(null, "name")?.let { names.add(it) }
                    }
                    event = parser.next()
                }
            }
            return names
        }
    }

    private fun readXlsxSheetCells(file: File, targetSheetName: String): Map<String, XlsxCell> {
        ZipFile(file).use { zip ->
            // 1. Resolve sheetName -> r:id from xl/workbook.xml
            var targetRid: String? = null
            var sheetIndex = 0
            var matchedIndex = -1
            zip.getEntry("xl/workbook.xml")?.let { entry ->
                zip.getInputStream(entry).use { stream ->
                    val parser = Xml.newPullParser()
                    parser.setInput(stream, "UTF-8")
                    var event = parser.eventType
                    while (event != XmlPullParser.END_DOCUMENT) {
                        if (event == XmlPullParser.START_TAG && parser.name == "sheet") {
                            sheetIndex++
                            val name = parser.getAttributeValue(null, "name")
                            if (name == targetSheetName) {
                                targetRid = parser.getAttributeValue(
                                    "http://schemas.openxmlformats.org/officeDocument/2006/relationships",
                                    "id"
                                ) ?: parser.getAttributeValue(null, "r:id")
                                matchedIndex = sheetIndex
                            }
                        }
                        event = parser.next()
                    }
                }
            }

            // 2. Resolve r:id -> worksheet path from xl/_rels/workbook.xml.rels
            var sheetPath = if (matchedIndex > 0) "xl/worksheets/sheet$matchedIndex.xml" else null
            if (targetRid != null) {
                zip.getEntry("xl/_rels/workbook.xml.rels")?.let { entry ->
                    zip.getInputStream(entry).use { stream ->
                        val parser = Xml.newPullParser()
                        parser.setInput(stream, "UTF-8")
                        var event = parser.eventType
                        while (event != XmlPullParser.END_DOCUMENT) {
                            if (event == XmlPullParser.START_TAG && parser.name == "Relationship") {
                                if (parser.getAttributeValue(null, "Id") == targetRid) {
                                    val target = parser.getAttributeValue(null, "Target")
                                        ?.trimStart('/')
                                    if (!target.isNullOrBlank()) {
                                        sheetPath =
                                            if (target.startsWith("xl/")) target else "xl/$target"
                                    }
                                }
                            }
                            event = parser.next()
                        }
                    }
                }
            }
            requireNotNull(sheetPath) { "Sheet '$targetSheetName' not found in ${file.name}" }

            // 3. Optional sharedStrings table
            val sharedStrings = mutableListOf<String>()
            zip.getEntry("xl/sharedStrings.xml")?.let { entry ->
                zip.getInputStream(entry).use { stream ->
                    val parser = Xml.newPullParser()
                    parser.setInput(stream, "UTF-8")
                    var inT = false
                    val buf = StringBuilder()
                    var event = parser.eventType
                    while (event != XmlPullParser.END_DOCUMENT) {
                        when (event) {
                            XmlPullParser.START_TAG -> {
                                if (parser.name == "si") buf.setLength(0)
                                if (parser.name == "t") inT = true
                            }

                            XmlPullParser.TEXT -> if (inT) buf.append(parser.text)
                            XmlPullParser.END_TAG -> {
                                if (parser.name == "t") inT = false
                                if (parser.name == "si") sharedStrings.add(buf.toString())
                            }
                        }
                        event = parser.next()
                    }
                }
            }

            // 4. Parse cells (reference -> value & formula)
            val result = mutableMapOf<String, XlsxCell>()
            val sheetEntry = zip.getEntry(sheetPath)
                ?: throw IllegalStateException("Entry $sheetPath missing in ${file.name}")
            zip.getInputStream(sheetEntry).use { stream ->
                val parser = Xml.newPullParser()
                parser.setInput(stream, "UTF-8")
                var currentRef: String? = null
                var currentType: String? = null
                var currentFormula: String? = null
                var currentValue: String? = null
                var inTag: String? = null
                var event = parser.eventType
                while (event != XmlPullParser.END_DOCUMENT) {
                    when (event) {
                        XmlPullParser.START_TAG -> when (parser.name) {
                            "c" -> {
                                currentRef = parser.getAttributeValue(null, "r")
                                currentType = parser.getAttributeValue(null, "t")
                                currentFormula = null
                                currentValue = null
                            }

                            "f", "v", "t" -> inTag = parser.name
                        }

                        XmlPullParser.TEXT -> when (inTag) {
                            "f" -> currentFormula = (currentFormula ?: "") + parser.text
                            "v" -> currentValue = (currentValue ?: "") + parser.text
                            "t" -> if (currentType == "inlineStr") {
                                currentValue = (currentValue ?: "") + parser.text
                            }
                        }

                        XmlPullParser.END_TAG -> when (parser.name) {
                            "f", "v", "t" -> inTag = null
                            "c" -> {
                                val resolvedVal = if (currentType == "s") {
                                    currentValue?.toIntOrNull()?.let { sharedStrings.getOrNull(it) }
                                } else {
                                    currentValue
                                }
                                if (currentRef != null) {
                                    result[currentRef] = XlsxCell(
                                        value = resolvedVal,
                                        formula = currentFormula
                                    )
                                }
                                currentRef = null
                            }
                        }
                    }
                    event = parser.next()
                }
            }
            return result
        }
    }
}
