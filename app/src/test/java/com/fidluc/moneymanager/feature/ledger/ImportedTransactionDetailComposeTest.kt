package com.fidluc.moneymanager.feature.ledger

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import com.fidluc.moneymanager.core.ui.components.StandardTransactionCard
import com.fidluc.moneymanager.feature.ledger.components.EditImportedRuleSheet
import com.fidluc.moneymanager.feature.settings.HelpGlossaryScreen
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.JournalEntryEntity
import com.fidluc.moneymanager.data.database.entity.LedgerEntryEntity
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.EntryType
import com.fidluc.moneymanager.data.database.model.JournalWithLegs
import com.fidluc.moneymanager.data.database.model.SourceType
import com.fidluc.moneymanager.ui.theme.MoneyManagerTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [34])
class ImportedTransactionDetailComposeTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun standardTransactionCard_statementImport_showsImportedBadgeAndExpandedBankContext() {
        val bank = AccountEntity(
            id = 1L,
            name = "Main Bank",
            type = AccountType.ASSET,
            subType = AccountSubType.BANK
        )
        val food = AccountEntity(
            id = 2L,
            name = "Food & Dining",
            type = AccountType.EXPENSE,
            subType = AccountSubType.EXPENSE_CATEGORY
        )
        val tx = JournalWithLegs(
            journal = JournalEntryEntity(
                id = 10L,
                timestamp = 1_720_000_000_000L,
                description = "Corner Bakery · Food & Dining",
                referenceNo = "REF-UTR4123456789",
                sourceType = SourceType.STATEMENT_IMPORT,
                paymentRail = "UPI",
                bankNarration = "UPI/4123456789/CORNER BAKERY/order@bank"
            ),
            legs = listOf(
                LedgerEntryEntity(
                    journalId = 10L,
                    accountId = 2L,
                    amount = 320.0,
                    entryType = EntryType.DEBIT,
                    notes = ""
                ),
                LedgerEntryEntity(
                    journalId = 10L,
                    accountId = 1L,
                    amount = 320.0,
                    entryType = EntryType.CREDIT,
                    notes = ""
                )
            )
        )

        composeTestRule.setContent {
            MoneyManagerTheme {
                StandardTransactionCard(
                    transaction = tx,
                    accountMap = mapOf(1L to bank, 2L to food),
                    viewingAccountId = 1L,
                    onDetailClick = {}
                )
            }
        }

        composeTestRule.onNodeWithText("Corner Bakery · Food & Dining").assertIsDisplayed()
        composeTestRule.onNodeWithText("Main Bank • Imported", substring = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("Main Bank -> Food & Dining", substring = true)
            .assertDoesNotExist()

        // Expand card to inspect Payment Rail, Ref #, and Bank Narration
        composeTestRule.onNodeWithText("Corner Bakery · Food & Dining").performClick()
        composeTestRule.onNodeWithText("UPI").assertIsDisplayed()
        composeTestRule.onNodeWithText("Ref: UTR4123456789").assertIsDisplayed()
        composeTestRule.onNodeWithText("Bank: UPI/4123456789/CORNER BAKERY/order@bank")
            .assertIsDisplayed()
    }

    @Test
    fun standardTransactionCard_emiSplit_hidesRedundantSemanticNotesLine() {
        val bank = AccountEntity(
            id = 1L,
            name = "Main Bank",
            type = AccountType.ASSET,
            subType = AccountSubType.BANK
        )
        val loan = AccountEntity(
            id = 3L,
            name = "Home Loan",
            type = AccountType.LIABILITY,
            subType = AccountSubType.LOAN
        )
        val interest = AccountEntity(
            id = 4L,
            name = "Loan Interest",
            type = AccountType.EXPENSE,
            subType = AccountSubType.EXPENSE_CATEGORY
        )
        val tx = JournalWithLegs(
            journal = JournalEntryEntity(
                id = 11L,
                timestamp = 1_720_000_000_000L,
                description = "Transfer: Home Loan",
                sourceType = SourceType.STATEMENT_IMPORT
            ),
            legs = listOf(
                LedgerEntryEntity(
                    journalId = 11L,
                    accountId = 3L,
                    amount = 18000.0,
                    entryType = EntryType.DEBIT,
                    notes = "EMI Principal"
                ),
                LedgerEntryEntity(
                    journalId = 11L,
                    accountId = 4L,
                    amount = 6500.0,
                    entryType = EntryType.DEBIT,
                    notes = "EMI Interest"
                ),
                LedgerEntryEntity(
                    journalId = 11L,
                    accountId = 1L,
                    amount = 24500.0,
                    entryType = EntryType.CREDIT,
                    notes = ""
                )
            )
        )
        composeTestRule.setContent {
            MoneyManagerTheme {
                StandardTransactionCard(
                    transaction = tx,
                    accountMap = mapOf(1L to bank, 3L to loan, 4L to interest),
                    viewingAccountId = 1L
                )
            }
        }
        composeTestRule.onNodeWithText("Transfer: Home Loan").performClick()
        composeTestRule.onNodeWithText("Notes: EMI Principal").assertDoesNotExist()
    }

    @Test
    @Config(qualifiers = "w412dp-h915dp-xxhdpi")
    fun editImportedRuleSheet_excludesRetainedAccountAndSavesSelectedCategory() {
        val food = AccountEntity(
            id = 2L,
            name = "Food & Dining",
            type = AccountType.EXPENSE,
            subType = AccountSubType.EXPENSE_CATEGORY
        )
        val savings = AccountEntity(
            id = 5L,
            name = "Savings Bank",
            type = AccountType.ASSET,
            subType = AccountSubType.BANK
        )
        var savedTitle: String? = null
        var savedTargetId: Long? = null

        composeTestRule.setContent {
            MoneyManagerTheme {
                EditImportedRuleSheet(
                    initialTitle = "Corner Bakery",
                    initialCategoryId = 2L,
                    initialRulePattern = "corner bakery",
                    isExpense = true,
                    isTransfer = false,
                    categories = listOf(food),
                    transferAccounts = listOf(savings),
                    onDismiss = {},
                    onSave = { title, targetId, _, _, _ ->
                        savedTitle = title
                        savedTargetId = targetId
                    }
                )
            }
        }

        composeTestRule.onNodeWithText("Edit & Save Import Rule").assertIsDisplayed()
        composeTestRule.onNodeWithText("Transfer / Loan").performClick()
        composeTestRule.onNodeWithText("Savings Bank").assertIsDisplayed()
        composeTestRule.onNodeWithText("Main Bank").assertDoesNotExist()
        composeTestRule.onNodeWithText("Savings Bank").performClick()
        composeTestRule.onNodeWithText("Save Changes").performClick()

        assert(savedTitle == "Corner Bakery")
        assert(savedTargetId == 5L)
    }

    @Test
    fun editImportedRuleSheet_transferKeepFixedChip_passesExplicitReplacedAccountId() {
        val union = AccountEntity(
            id = 64L,
            name = "Union Bank",
            type = AccountType.ASSET,
            subType = AccountSubType.BANK
        )
        val icici = AccountEntity(
            id = 66L,
            name = "ICICI Bank",
            type = AccountType.ASSET,
            subType = AccountSubType.BANK
        )
        val kotak = AccountEntity(
            id = 65L,
            name = "Kotak Bank",
            type = AccountType.ASSET,
            subType = AccountSubType.BANK
        )
        var savedTargetId: Long? = null
        var savedReplacedId: Long? = null

        composeTestRule.setContent {
            MoneyManagerTheme {
                EditImportedRuleSheet(
                    initialTitle = "Transfer: ICICI Bank",
                    initialCategoryId = 66L,
                    initialRulePattern = "icici",
                    isExpense = true,
                    isTransfer = true,
                    categories = emptyList(),
                    transferAccounts = listOf(union, icici, kotak),
                    debitLegAccount = 64L to "Union Bank",
                    creditLegAccount = 66L to "ICICI Bank",
                    onDismiss = {},
                    onSave = { _, targetId, _, _, replacedId ->
                        savedTargetId = targetId
                        savedReplacedId = replacedId
                    }
                )
            }
        }

        // Defaults to keeping Dr: Union Bank fixed and replacing Cr: ICICI Bank
        composeTestRule.onNodeWithText("Dr: Union Bank").assertIsDisplayed()
        composeTestRule.onNodeWithText("Cr: ICICI Bank").assertIsDisplayed()
        composeTestRule.onNodeWithText("Save Changes").performScrollTo()
        composeTestRule.onNodeWithText("Search account or category").performTextInput("Kotak")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Kotak Bank").performScrollTo().performClick()
        composeTestRule.onNodeWithText("Save Changes").performScrollTo().performClick()

        assert(savedTargetId == 65L) { "Expected target Kotak (65), got $savedTargetId" }
        assert(savedReplacedId == 66L) { "Expected replaced ICICI (66), got $savedReplacedId" }

        // Switching keep-fixed to Cr: ICICI Bank flips replaced leg explicitly to Union (64)
        composeTestRule.onNodeWithText("Cr: ICICI Bank").performScrollTo().performClick()
        composeTestRule.onNodeWithText("Save Changes").performScrollTo()
        composeTestRule.onNodeWithText("Kotak Bank").performScrollTo().performClick()
        composeTestRule.onNodeWithText("Save Changes").performScrollTo().performClick()

        assert(savedTargetId == 65L) { "Expected target Kotak (65), got $savedTargetId" }
        assert(savedReplacedId == 64L) { "Expected replaced Union (64), got $savedReplacedId" }
    }

    @Test
    fun editImportedRuleSheet_togglingIncomeVsExpenseRefund_resetsSelectedCategory() {
        val union = AccountEntity(
            id = 64L,
            name = "Union Bank",
            type = AccountType.ASSET,
            subType = AccountSubType.BANK
        )
        val icici = AccountEntity(
            id = 66L,
            name = "ICICI Bank",
            type = AccountType.ASSET,
            subType = AccountSubType.BANK
        )
        val salary = AccountEntity(
            id = 10L,
            name = "Salary",
            type = AccountType.INCOME,
            subType = AccountSubType.INCOME_CATEGORY
        )
        val refund = AccountEntity(
            id = 20L,
            name = "Shopping",
            type = AccountType.EXPENSE,
            subType = AccountSubType.EXPENSE_CATEGORY
        )

        composeTestRule.setContent {
            MoneyManagerTheme {
                EditImportedRuleSheet(
                    initialTitle = "Refund",
                    initialCategoryId = 66L,
                    initialRulePattern = "refund",
                    isExpense = true,
                    isTransfer = true,
                    categories = emptyList(),
                    transferAccounts = listOf(union, icici),
                    expenseCategories = listOf(refund),
                    incomeCategories = listOf(salary),
                    debitLegAccount = 64L to "Union Bank",
                    creditLegAccount = 66L to "ICICI Bank",
                    onDismiss = {},
                    onSave = { _, _, _, _, _ -> }
                )
            }
        }

        // Switching to Category defaults to Income -> resets stale transfer ID (66) to Salary (10)
        composeTestRule.onNodeWithText("Category").performScrollTo().performClick()
        composeTestRule.onNodeWithText("Selected: Salary").performScrollTo().assertIsDisplayed()

        // Toggling Expense (Refund) resets selection to Shopping (20)
        composeTestRule.onNodeWithText("Expense (Refund)").performScrollTo().performClick()
        composeTestRule.onNodeWithText("Selected: Shopping").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun helpGlossaryScreen_normalizesHyphenAndEnDashInSearch() {
        composeTestRule.setContent {
            MoneyManagerTheme {
                HelpGlossaryScreen(onNavigateBack = {})
            }
        }

        composeTestRule.onNodeWithText("Search terms (e.g. Contra, STCG, Buffer)...")
            .performTextInput("0-100")
        composeTestRule.onNodeWithText("No Matching Topics").assertDoesNotExist()
        composeTestRule.onNodeWithContentDescription("Clear search").performClick()
        composeTestRule.onNodeWithText("Help & Financial Glossary").assertIsDisplayed()
    }

    @Test
    fun canOpenStatementImportInJournalEditor_allowsUnlinkedStatementImportAndBlocksRestrictedRows() {
        val bank = AccountEntity(
            id = 1L,
            name = "Union Bank",
            type = AccountType.ASSET,
            subType = AccountSubType.BANK
        )
        val food = AccountEntity(
            id = 2L,
            name = "Food & Dining",
            type = AccountType.EXPENSE,
            subType = AccountSubType.EXPENSE_CATEGORY
        )
        val baseLegs = listOf(
            LedgerEntryEntity(
                id = 1L,
                journalId = 10L,
                accountId = 2L,
                amount = 500.0,
                entryType = EntryType.DEBIT
            ),
            LedgerEntryEntity(
                id = 2L,
                journalId = 10L,
                accountId = 1L,
                amount = 500.0,
                entryType = EntryType.CREDIT
            )
        )
        val accountMap = mapOf(1L to bank, 2L to food)

        val unlinkedImported = JournalWithLegs(
            journal = JournalEntryEntity(
                id = 10L,
                timestamp = 1_720_000_000_000L,
                description = "Grocery",
                sourceType = SourceType.STATEMENT_IMPORT
            ),
            legs = baseLegs
        )
        assert(
            canOpenStatementImportInJournalEditor(
                unlinkedImported,
                resolveTransactionEditTarget(unlinkedImported, accountMap)
            )
        )

        val voidedImported = unlinkedImported.copy(
            journal = unlinkedImported.journal.copy(isVoided = true)
        )
        assert(
            !canOpenStatementImportInJournalEditor(
                voidedImported,
                resolveTransactionEditTarget(voidedImported, accountMap)
            )
        )

        val assetLinkedImported = unlinkedImported.copy(
            journal = unlinkedImported.journal.copy(linkedAssetId = 99L)
        )
        assert(
            !canOpenStatementImportInJournalEditor(
                assetLinkedImported,
                resolveTransactionEditTarget(assetLinkedImported, accountMap)
            )
        )

        val manualRow = unlinkedImported.copy(
            journal = unlinkedImported.journal.copy(sourceType = SourceType.MANUAL)
        )
        assert(
            !canOpenStatementImportInJournalEditor(
                manualRow,
                resolveTransactionEditTarget(manualRow, accountMap)
            )
        )

        val envelopeAllocationLinked = unlinkedImported
        assert(
            !canOpenStatementImportInJournalEditor(
                envelopeAllocationLinked,
                resolveTransactionEditTarget(envelopeAllocationLinked, accountMap),
                hasEnvelopeLinks = true
            )
        )

        val envelopeLegLinked = unlinkedImported.copy(
            legs = listOf(
                baseLegs[0].copy(envelopeId = 42L),
                baseLegs[1]
            )
        )
        assert(
            !canOpenStatementImportInJournalEditor(
                envelopeLegLinked,
                resolveTransactionEditTarget(envelopeLegLinked, accountMap)
            )
        )
    }
}
