package com.fidluc.moneymanager.feature.ledger

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.fidluc.moneymanager.core.ui.components.StandardTransactionCard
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
}
