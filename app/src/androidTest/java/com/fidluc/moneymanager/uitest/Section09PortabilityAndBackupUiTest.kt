package com.fidluc.moneymanager.uitest

import android.content.Context
import android.view.inputmethod.InputMethodManager
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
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
import com.fidluc.moneymanager.core.data.portability.BackupCryptoHelper
import com.fidluc.moneymanager.core.data.portability.DatabaseBackupEngine
import com.fidluc.moneymanager.core.data.portability.HoldingImportMode
import com.fidluc.moneymanager.data.database.MoneyManagerDatabase
import com.fidluc.moneymanager.data.database.entity.ImportBatchEntity
import com.fidluc.moneymanager.data.database.entity.StagedDuplicateStatus
import com.fidluc.moneymanager.data.database.entity.StagedRowStatus
import com.fidluc.moneymanager.data.database.entity.StagedTransactionEntity
import com.fidluc.moneymanager.data.database.entity.StagedTriageBucket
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
import org.junit.rules.Timeout
import org.junit.runner.RunWith
import org.junit.runners.MethodSorters
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

/**
 * Phase 9 UI/UX test suite mapped to `MoneyManager_Manual_QA_Test_Suite.xlsx`
 * Section 9 (Statement Import, Sandbox Triage, Holdings Import, Local & Encrypted Backups,
 * Restore Mode / Smart Merge Preview, FY Snapshot & P&L Flows): TC-09-01 through TC-09-08.
 *
 * Manual-only boundaries (per user directive & locked plan):
 * - TC-09-01 live SAF Downloads picker & encrypted PDF unlock remain manual.
 * - TC-09-03 live OS CSV/XLSX/PDF file picker remains manual.
 * - TC-09-05 live SAF workspace folder picker remains manual.
 * - TC-09-06 live Google Drive OAuth sign-in / cloud upload remains manual
 *   (only the "Disconnected" card entry point is checked here; Connect is NOT tapped).
 */
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
@RunWith(AndroidJUnit4::class)
class Section09PortabilityAndBackupUiTest {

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
        clearLocalBackupsDir()
        TestStateResetter.seedCompletedOnboarding(
            currencySymbol = "₹",
            currencyCode = "INR",
            bankName = "HDFC Bank",
            bankBalance = 150_000.0,
            cashBalance = 10_000.0
        )
        runBlocking {
            TestStateResetter.app.appSettingsDataStore.setBiometricLockEnabled(false)
        }
        scenario = null
    }

    @After
    fun tearDown() {
        clearLocalBackupsDir()
        // ActivityScenario is closed by ScreenshotTestRule after any failure screenshot capture.
    }

    private fun clearLocalBackupsDir() {
        val dir = File(TestStateResetter.context.filesDir, "backups")
        if (dir.exists()) {
            dir.listFiles()?.forEach { it.delete() }
        }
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
            // Already visible inside LazyColumn / scroll container
        }
    }

    private fun openSettingsDestination(rowTitle: String, expectedScreenTitle: String) {
        composeRule.onNodeWithText("Settings").performClick()
        composeRule.waitForText("DISPLAY & REGIONAL", ignoreCase = true)
        scrollToTextInMainList(rowTitle)
        composeRule.onNodeWithText(rowTitle).performClick()
        composeRule.waitForText(expectedScreenTitle)
    }

    private fun openDataPortabilityLocalTab() {
        openSettingsDestination("Backup & Cloud Sync", "Data Portability & Backup")
        composeRule.onNodeWithText("Local & Export").performClick()
        composeRule.waitForText("Designated Workspace Folder")
    }

    private fun dismissProgressDialogIfShown() {
        composeRule.waitForIdle()
        // Wait up to 10s for PortabilityProgressDialog to finish and show "Dismiss"
        composeRule.waitUntil(timeoutMillis = 10_000L) {
            val hasDismiss = composeRule.onAllNodes(
                (hasText("Dismiss") or hasText("Done") or hasText("OK") or hasText("Close")) and
                        hasAnyAncestor(isDialog())
            ).fetchSemanticsNodes().isNotEmpty()
            val hasProcessing = composeRule.onAllNodes(
                hasText("Processing Database", substring = true) or
                        hasText("Encrypting", substring = true) or
                        hasText("Copying", substring = true)
            ).fetchSemanticsNodes().isNotEmpty()
            hasDismiss || !hasProcessing
        }
        val dismissBtns = composeRule.onAllNodes(
            (hasText("Dismiss") or hasText("Done") or hasText("OK") or hasText("Close")) and
                    hasAnyAncestor(isDialog())
        )
        if (dismissBtns.fetchSemanticsNodes().isNotEmpty()) {
            dismissBtns.onFirst().performClick()
            composeRule.waitForIdle()
        }
    }

    private fun seedIncomeAndExpense(): Pair<Long, Long> = runBlocking {
        val app = TestStateResetter.app
        val all = app.database.accountDao().getAllAccounts()
        val bank = all.first { it.name == "HDFC Bank" }
        val incomeCat = all.firstOrNull { it.type == AccountType.INCOME && it.isActive }
            ?: app.accountRepository.getAccountById(
                app.accountRepository.createAccount(
                    name = "Monthly Salary",
                    type = AccountType.INCOME,
                    subType = AccountSubType.INCOME_CATEGORY,
                    currency = "INR"
                )
            )!!
        val expenseCat = all.firstOrNull { it.type == AccountType.EXPENSE && it.isActive }
            ?: app.accountRepository.getAccountById(
                app.accountRepository.createAccount(
                    name = "Dining",
                    type = AccountType.EXPENSE,
                    subType = AccountSubType.EXPENSE_CATEGORY,
                    currency = "INR"
                )
            )!!
        val now = System.currentTimeMillis()
        app.transactionRepository.recordIncome(
            amount = 100_000.0,
            toAccountId = bank.id,
            categoryAccountId = incomeCat.id,
            description = "Acme Corp Salary",
            timestamp = now - 2 * 86_400_000L
        )
        app.transactionRepository.recordExpense(
            amount = 15_000.0,
            fromAccountId = bank.id,
            categoryAccountId = expenseCat.id,
            description = "Spice Garden Dining",
            timestamp = now - 86_400_000L
        )
        bank.id to expenseCat.id
    }

    private fun seedStagedSandboxRows(bankId: Long, expenseCatId: Long, expenseCatName: String) =
        runBlocking {
            val db = TestStateResetter.app.database
            val now = System.currentTimeMillis()
            val batchId = db.importBatchDao().insertBatch(
                ImportBatchEntity(
                    fileName = "hdfc_test_statement.csv",
                    sourceName = "HDFC Bank",
                    importedAt = now,
                    rowCount = 3
                )
            )
            db.stagedImportDao().insertStagedBatch(
                listOf(
                    StagedTransactionEntity(
                        batchId = batchId,
                        targetAccountId = bankId,
                        timestamp = now - 3 * 86_400_000L,
                        description = "SWIGGY ORDER 9981",
                        rawDescription = "UPI/9981/SWIGGY ORDER 9981",
                        extractedReference = "UTR9981",
                        debitAmount = 450.0,
                        creditAmount = 0.0,
                        fingerprint = "fp_swiggy_9981",
                        duplicateStatus = StagedDuplicateStatus.NONE,
                        triageBucket = StagedTriageBucket.SANDBOX_GENERAL,
                        status = StagedRowStatus.UNCATEGORIZED
                    ),
                    StagedTransactionEntity(
                        batchId = batchId,
                        targetAccountId = bankId,
                        timestamp = now - 2 * 86_400_000L,
                        description = "DUPLICATE COFFEE 500",
                        rawDescription = "POS/DUP/COFFEE 500",
                        debitAmount = 500.0,
                        creditAmount = 0.0,
                        fingerprint = "fp_dup_500",
                        duplicateStatus = StagedDuplicateStatus.EXACT_DUPLICATE,
                        triageBucket = StagedTriageBucket.SANDBOX_GENERAL,
                        status = StagedRowStatus.UNCATEGORIZED
                    ),
                    StagedTransactionEntity(
                        batchId = batchId,
                        targetAccountId = bankId,
                        timestamp = now - 86_400_000L,
                        description = "METRO FARE",
                        rawDescription = "UPI/METRO FARE",
                        extractedReference = "UTRMETRO",
                        debitAmount = 120.0,
                        creditAmount = 0.0,
                        fingerprint = "fp_metro_120",
                        duplicateStatus = StagedDuplicateStatus.NONE,
                        suggestedCategoryId = expenseCatId,
                        suggestedCategoryName = expenseCatName,
                        triageBucket = StagedTriageBucket.SANDBOX_GENERAL,
                        status = StagedRowStatus.PENDING
                    )
                )
            )
        }

    /**
     * TC-09-01: Statement Import Step 1 Entry Points (Bank / Credit Card, Account Picker, Review Sandbox).
     * Live SAF Downloads picker and encrypted PDF unlock remain manual checks.
     */
    @Test
    fun tc09_01_statementImportStep1EntryPoints() {
        val (bankId, expenseCatId) = seedIncomeAndExpense()
        val expenseName = runBlocking {
            TestStateResetter.app.accountRepository.getAccountById(expenseCatId)?.name ?: "Dining"
        }
        seedStagedSandboxRows(bankId, expenseCatId, expenseName)

        launchMain()
        openSettingsDestination("Import Bank Statement", "Import Statement")

        composeRule.waitForText("Bank Statement")
        composeRule.onNodeWithText("Credit Card").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Bank Statement").performClick()

        composeRule.waitForText("Target Account for Ingestion")
        // Verify account selector row opens picker (auto-selected default may be Cash Wallet or HDFC Bank)
        val trigger = listOf("Select Target Account", "HDFC Bank", "Cash Wallet")
            .firstOrNull { composeRule.onAllNodesWithText(it).fetchSemanticsNodes().isNotEmpty() }
        assertTrue("Expected target account selector to be visible", trigger != null)
        composeRule.onAllNodesWithText(trigger!!).onFirst().performClick()
        composeRule.waitForText("HDFC Bank")
        composeRule.onAllNodesWithText("HDFC Bank").let { nodes ->
            nodes[nodes.fetchSemanticsNodes().lastIndex].performClick()
        }
        composeRule.waitForIdle()
        composeRule.waitForText("Select CSV / Excel / PDF")

        // Pending staged rows trigger the Resume Sandbox banner CTA
        composeRule.waitForText("Review Sandbox (3 pending)")
    }

    /**
     * TC-09-02: Statement Sandbox Triage, Classification Screen & Commit Ready to Ledger.
     */
    @Test
    fun tc09_02_statementSandboxTriageClassificationAndCommit() {
        val (bankId, expenseCatId) = seedIncomeAndExpense()
        val expenseName = runBlocking {
            TestStateResetter.app.accountRepository.getAccountById(expenseCatId)?.name ?: "Dining"
        }
        seedStagedSandboxRows(bankId, expenseCatId, expenseName)

        launchMain()
        openSettingsDestination("Import Bank Statement", "Import Statement")
        composeRule.waitForText("Review Sandbox (3 pending)")
        composeRule.onNodeWithText("Review Sandbox (3 pending)").performClick()

        // Verify Sandbox 2 tabs: Ready Preview & Uncategorized
        composeRule.waitForText("Ready Preview", substring = true)
        composeRule.waitForText("Uncategorized", substring = true)

        // Check Ready Preview has Import All Ready (1) CTA & Config sheet entry point
        composeRule.waitForText("Import All Ready (1)")
        assertTrue(
            "LEDGER TITLE STYLE should be hidden until Config sheet opens",
            composeRule.onAllNodesWithText("LEDGER TITLE STYLE").fetchSemanticsNodes().isEmpty()
        )
        composeRule.onNodeWithText("Config").performClick()
        composeRule.waitForText("Import Config")
        composeRule.waitForText("LEDGER TITLE STYLE")
        composeRule.onNodeWithText("Save raw bank narration (Ready)").assertIsDisplayed()
        composeRule.onNodeWithText("Save raw bank narration (Uncategorized)").assertIsDisplayed()
        androidx.test.espresso.Espresso.pressBack()
        composeRule.waitForIdle()
        assertTrue(
            "LEDGER TITLE STYLE should dismiss with Config sheet",
            composeRule.onAllNodesWithText("LEDGER TITLE STYLE").fetchSemanticsNodes().isEmpty()
        )

        // Switch to Uncategorized tab and verify filter chips & rows
        composeRule.onAllNodesWithText("Uncategorized", substring = true).onFirst().performClick()
        composeRule.waitForText("SWIGGY ORDER 9981", substring = true)
        composeRule.onNodeWithText("All").assertIsDisplayed()
        composeRule.onNodeWithText("Dups").assertIsDisplayed()
        composeRule.onNodeWithText("Inflow").assertIsDisplayed()
        composeRule.onNodeWithText("Outflow").assertIsDisplayed()

        // Open classification screen via the explicit "Classify All (N) ->" button on SandboxDescriptionGroupCard
        scrollToTextInMainList("SWIGGY ORDER 9981", substring = true)
        composeRule.waitForText("Classify All (", substring = true)
        composeRule.onAllNodesWithText("Classify All (", substring = true).onFirst().performClick()
        composeRule.waitForText("Classify & Map")
        composeRule.waitForText("Category")
        composeRule.onNodeWithText("Transfer / P2P").assertIsDisplayed()
        composeRule.onNodeWithText("Ignore").assertIsDisplayed()
        androidx.test.espresso.Espresso.pressBack()
        composeRule.waitForIdle()

        // Switch back to Ready Preview and commit ready row
        composeRule.onAllNodesWithText("Ready Preview", substring = true).onFirst().performClick()
        composeRule.waitForText("Import All Ready (1)")
        composeRule.onNodeWithText("Import All Ready (1)").performClick()
        composeRule.waitForIdle()

        // Handle confirmation dialog if shown
        val confirmBtns = composeRule.onAllNodes(
            (hasText("Confirm") or hasText("Move")) and hasAnyAncestor(isDialog())
        )
        if (confirmBtns.fetchSemanticsNodes().isNotEmpty()) {
            confirmBtns.onFirst().performClick()
            composeRule.waitForIdle()
        }

        LedgerInvariantAsserter.assertAllInvariants()
    }

    /**
     * TC-09-03: Import Holdings (CSV / Excel / PDF) options & defaults.
     * Live OS file picker remains manual.
     */
    @Test
    fun tc09_03_importHoldingsScreenOptions() {
        runBlocking {
            TestStateResetter.app.accountRepository.createAccount(
                name = "Zerodha",
                type = AccountType.ASSET,
                subType = AccountSubType.BROKERAGE,
                currency = "INR"
            )
        }
        launchMain()
        composeRule.onNodeWithText("Wealth").performClick()
        composeRule.waitForText("Invest")
        composeRule.onNodeWithContentDescription("More Options").performClick()
        composeRule.waitForText("Import Holdings (CSV)")
        composeRule.onNodeWithText("Import Holdings (CSV)").performClick()

        composeRule.waitForText("Choose Statement File")
        composeRule.waitForText("Zerodha")
        HoldingImportMode.entries.forEach { mode ->
            composeRule.waitForText(mode.label)
        }
        composeRule.waitForText("Long-Term")
        composeRule.waitForText("Trading")
        composeRule.waitForText("EQUITY")
        composeRule.waitForText("Pre-existing (Opening Balance)")
    }

    /**
     * TC-09-04 (& TC-09-06 manual boundary): Local Quick Backup (.db), AES-256 Encrypted Backup (.enc),
     * ENC badge, action icons & Delete rotation check.
     * Google Drive OAuth stays manual (only verifies Disconnected card entry point).
     */
    @Test
    fun tc09_04_localQuickAndAes256EncryptedBackups() {
        seedIncomeAndExpense()
        launchMain()

        // Verify Cloud Sync tab entry point without initiating Google OAuth sign-in
        openSettingsDestination("Backup & Cloud Sync", "Data Portability & Backup")
        composeRule.waitForText("Google Drive Cloud Backup")
        composeRule.waitForText("Disconnected")
        composeRule.waitForText("Connect Google Drive")

        // Switch to Local & Export tab
        composeRule.onNodeWithText("Local & Export").performClick()
        composeRule.waitForText("Quick Backup")

        // 1. Unencrypted Quick Backup (.db)
        scrollToTextInMainList("Create Quick Backup")
        composeRule.onNodeWithText("Create Quick Backup").performClick()
        dismissProgressDialogIfShown()
        scrollToTextInMainList("Saved Local Backups (1/5)")

        // 2. Toggle Password Protection ON -> Create Encrypted Backup (.enc)
        scrollToTextInMainList("Password Protection")
        composeRule.onAllNodes(isToggleable()).onFirst().performClick()
        composeRule.waitForText("Create Encrypted Backup")
        composeRule.onNodeWithText("Create Encrypted Backup").performClick()
        composeRule.waitForText("Set Backup Encryption Password")
        composeRule.onNode(hasSetTextAction() and hasAnyAncestor(isDialog()))
            .performTextInput("TestPass123!")
        safeCloseKeyboard()
        composeRule.onNode(hasText("Confirm") and hasAnyAncestor(isDialog())).performClick()
        dismissProgressDialogIfShown()

        // Confirm 2/5 saved & ENC badge visible
        scrollToTextInMainList("Saved Local Backups (2/5)")
        composeRule.waitForText("ENC")

        // Verify Restore / Share / Delete icons present
        composeRule.waitForContentDescription("Restore this backup")
        composeRule.waitForContentDescription("Share or Save to Google Drive")
        composeRule.waitForContentDescription("Delete backup")

        // Delete 1 backup (scroll clear of bottom bar/snackbar first) and confirm count drops to 1/5
        composeRule.waitUntil(timeoutMillis = 6_000L) {
            composeRule.onAllNodes(isDialog()).fetchSemanticsNodes().isEmpty()
        }
        composeRule.onAllNodes(verticalScrollable).onFirst().performTouchInput { swipeUp() }
        composeRule.waitForIdle()
        composeRule.onAllNodesWithContentDescription("Delete backup").onFirst().performScrollTo()
        composeRule.waitForIdle()
        composeRule.onAllNodesWithContentDescription("Delete backup").onFirst().performClick()
        composeRule.waitForText("Delete Local Backup")
        composeRule.onNode(
            hasText("Delete") and hasAnyAncestor(isDialog()) and hasClickAction()
        ).performClick()
        composeRule.waitForText("Saved Local Backups (1/5)")
    }

    /**
     * TC-09-05: Local Workspace Folder & External Export/Restore Entry Points.
     * Live SAF folder/document pickers remain manual.
     */
    @Test
    fun tc09_05_localWorkspaceAndExternalBackupEntryPoints() {
        launchMain()
        openDataPortabilityLocalTab()

        composeRule.waitForText("Designated Workspace Folder")
        composeRule.waitForText("Choose")
        composeRule.waitForText("Documents/MoneyManager", substring = true)

        scrollToTextInMainList("External File Export & Restore")
        composeRule.waitForText("Export File")
        composeRule.waitForText("Restore File")
        composeRule.waitForText("Export Full Backup (", substring = true)
    }

    /**
     * TC-09-07: Restore Mode Sheet (Full Restore vs Smart Merge) & Compare & Merge Preview Dialog.
     */
    @Test
    fun tc09_07_restoreModeSheetAndSmartMergePreview() {
        seedIncomeAndExpense()
        // Create a real local unencrypted backup snapshot first
        val snapshot = DatabaseBackupEngine.createQuickBackup(
            context = TestStateResetter.context,
            database = TestStateResetter.app.database,
            password = null
        )
        assertTrue(
            "Expected quick backup file to exist",
            snapshot.file.exists() && snapshot.file.length() > 0L
        )
        assertFalse(
            "Quick backup should be unencrypted",
            DatabaseBackupEngine.isEncryptedArchive(snapshot.file)
        )

        launchMain()
        openDataPortabilityLocalTab()
        scrollToTextInMainList("Saved Local Backups (1/5)")
        composeRule.onNodeWithContentDescription("Restore this backup").performScrollTo()
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("Restore this backup").performClick()

        // Verify both restore modes
        composeRule.waitForText("Select Database Restore Mode")
        composeRule.waitForText("Full Restore (Wipe & Replace)")
        composeRule.waitForText("Smart Merge & Append Records")

        // Open Compare & Merge Preview (does NOT wipe or restart)
        composeRule.onNodeWithText("Smart Merge & Append Records").performClick()
        composeRule.waitForText("Compare & Merge Preview")
        composeRule.waitForText("New accounts")
        composeRule.waitForText("Updated / renamed accounts")
        composeRule.waitForText("New transactions")
        composeRule.waitForText("Updated transactions")
        composeRule.waitForText("Duplicates skipped")

        composeRule.onNode(hasText("Cancel") and hasAnyAncestor(isDialog())).performClick()
        composeRule.waitForIdle()
    }

    /**
     * TC-09-08: FY Snapshot Export (.db / .enc validity) & Tax P&L Flows tab verification.
     */
    @Test
    fun tc09_08_fySnapshotExportAndPnlFlows() {
        seedIncomeAndExpense()
        val ctx = TestStateResetter.context
        val db = TestStateResetter.app.database
        val liveDbFile = ctx.getDatabasePath(MoneyManagerDatabase.DATABASE_NAME)
        val plainSnap = File(ctx.cacheDir, "tc09_08_fy_plain.db")
        val encSnap = File(ctx.cacheDir, "tc09_08_fy_enc.enc")
        try {
            DatabaseBackupEngine.checkpointWal(db)
            FileInputStream(liveDbFile).use { input ->
                FileOutputStream(plainSnap).use { output ->
                    BackupCryptoHelper.copyStream(input, output, liveDbFile.length()) {}
                }
            }
            val header = ByteArray(16)
            FileInputStream(plainSnap).use { it.read(header) }
            assertTrue(
                "Plain snapshot must start with SQLite magic header",
                String(header, Charsets.US_ASCII).startsWith("SQLite format 3")
            )
            assertFalse(DatabaseBackupEngine.isEncryptedArchive(plainSnap))

            FileInputStream(liveDbFile).use { input ->
                FileOutputStream(encSnap).use { output ->
                    BackupCryptoHelper.encryptStream(
                        input,
                        output,
                        "FyPass123!",
                        liveDbFile.length()
                    ) {}
                }
            }
            assertTrue(
                "Encrypted snapshot must be detected as encrypted",
                DatabaseBackupEngine.isEncryptedArchive(encSnap)
            )

            // Verify UI button + Tax P&L Flows tab
            launchMain()
            openDataPortabilityLocalTab()
            scrollToTextInMainList("Export Full Backup (", substring = true)
            composeRule.waitForText(")", substring = true)

            androidx.test.espresso.Espresso.pressBack()
            composeRule.waitForText("Settings")
            scrollToTextInMainList("Taxation & Profit/Loss (P&L)")
            composeRule.onNodeWithText("Taxation & Profit/Loss (P&L)").performClick()
            composeRule.waitForText("Tax & Profit/Loss")
            composeRule.onNodeWithText("P&L & Flows").performClick()
            composeRule.waitForText("FISCAL YEAR CATEGORY FLOWS")
            scrollToTextInMainList("Operating Revenue Streams")
            scrollToTextInMainList("Operating Expenses")

            LedgerInvariantAsserter.assertAllInvariants()
        } finally {
            plainSnap.delete()
            encSnap.delete()
        }
    }
}
