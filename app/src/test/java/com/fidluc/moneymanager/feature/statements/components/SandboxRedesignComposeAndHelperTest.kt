package com.fidluc.moneymanager.feature.statements.components

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import com.fidluc.moneymanager.data.database.dao.StagedSandboxRowTuple
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.MerchantRuleEntity
import com.fidluc.moneymanager.data.database.entity.StagedDuplicateStatus
import com.fidluc.moneymanager.data.database.entity.StagedTriageBucket
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.NarrationQuality
import com.fidluc.moneymanager.data.database.model.StatementMatchSource
import com.fidluc.moneymanager.data.repository.StatementSandboxRepository
import com.fidluc.moneymanager.ui.theme.MoneyManagerTheme
import kotlinx.collections.immutable.persistentListOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Calendar
import java.util.TimeZone

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [34])
class SandboxRedesignComposeAndHelperTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun monthQuickPills_generatesDistinctYearMonthsFromMinMaxBounds() {
        val tz = TimeZone.getTimeZone("UTC")
        val cal = Calendar.getInstance(tz).apply {
            clear()
            set(2026, Calendar.APRIL, 12, 10, 0, 0)
        }
        val minTs = cal.timeInMillis
        cal.set(2026, Calendar.JUNE, 28, 18, 30, 0)
        val maxTs = cal.timeInMillis

        val pills = buildMonthQuickPills(minTs, maxTs, timeZone = tz)

        assertEquals(listOf("Apr 26", "May 26", "Jun 26"), pills.map { it.label })
        assertTrue(pills.all { it.startMillis < it.endMillis })
        assertEquals(3, pills.map { "${it.year}-${it.monthZeroBased}" }.toSet().size)
    }

    @Test
    fun ledgerTitlePreview_rendersThreeDistinctSampleRowsPerMode() {
        val rows = listOf(
            StagedSandboxRowTuple(
                id = 1L,
                batchId = 1L,
                targetAccountId = 10L,
                accountName = "Main Bank",
                accountSubType = AccountSubType.BANK,
                timestamp = 1_772_389_800_000L,
                description = "UPI-SWIGGY-ORDER123",
                debitAmount = 320.0,
                creditAmount = 0.0,
                fingerprint = "fp-1",
                triageBucket = StagedTriageBucket.SANDBOX_GENERAL,
                suggestedCategoryId = 100L,
                suggestedCategoryName = "Food & Dining",
                linkedAssetId = null,
                linkedAssetName = null,
                duplicateStatus = StagedDuplicateStatus.NONE,
                matchedJournalId = null,
                matchedDescription = null,
                isSelectedForMove = true,
                customTitle = null,
                includeRawInNotes = true,
                splitLoanPrincipal = false,
                rawDescription = "UPI-SWIGGY-ORDER123",
                extractedReference = "REF123",
                extractedMerchant = "Swiggy",
                paymentRail = "UPI",
                matchSource = StatementMatchSource.LEARNED_RULE,
                narrationQuality = NarrationQuality.CLEAR
            ),
            StagedSandboxRowTuple(
                id = 2L,
                batchId = 1L,
                targetAccountId = 10L,
                accountName = "Main Bank",
                accountSubType = AccountSubType.BANK,
                timestamp = 1_772_389_800_000L,
                description = "UPI-RAHUL-PAY",
                debitAmount = 1000.0,
                creditAmount = 0.0,
                fingerprint = "fp-2",
                triageBucket = StagedTriageBucket.SANDBOX_GENERAL,
                suggestedCategoryId = 200L,
                suggestedCategoryName = "Transfer: Rahul",
                linkedAssetId = null,
                linkedAssetName = null,
                duplicateStatus = StagedDuplicateStatus.NONE,
                matchedJournalId = null,
                matchedDescription = null,
                isSelectedForMove = true,
                customTitle = null,
                includeRawInNotes = true,
                splitLoanPrincipal = false,
                rawDescription = "UPI-RAHUL-PAY",
                extractedReference = null,
                extractedMerchant = "Rahul",
                paymentRail = "UPI",
                matchSource = StatementMatchSource.TRANSFER_GUARD,
                narrationQuality = NarrationQuality.CLEAR
            ),
            StagedSandboxRowTuple(
                id = 3L,
                batchId = 1L,
                targetAccountId = 10L,
                accountName = "Main Bank",
                accountSubType = AccountSubType.BANK,
                timestamp = 1_772_389_800_000L,
                description = "UPI-CORNER BAKERY-ORDER",
                debitAmount = 180.0,
                creditAmount = 0.0,
                fingerprint = "fp-3",
                triageBucket = StagedTriageBucket.SANDBOX_GENERAL,
                suggestedCategoryId = null,
                suggestedCategoryName = "Uncategorized",
                linkedAssetId = null,
                linkedAssetName = null,
                duplicateStatus = StagedDuplicateStatus.NONE,
                matchedJournalId = null,
                matchedDescription = null,
                isSelectedForMove = true,
                customTitle = null,
                includeRawInNotes = true,
                splitLoanPrincipal = false,
                rawDescription = "UPI-CORNER BAKERY-ORDER",
                extractedReference = null,
                extractedMerchant = "Corner Bakery",
                paymentRail = "UPI",
                matchSource = StatementMatchSource.NONE,
                narrationQuality = NarrationQuality.CLEAR
            )
        )

        val merchantAndCat = buildLedgerTitlePreviewRows(
            StatementSandboxRepository.LedgerTitleMode.MERCHANT_AND_CATEGORY,
            rows
        )
        val rawMode = buildLedgerTitlePreviewRows(
            StatementSandboxRepository.LedgerTitleMode.BANK_NARRATION,
            rows
        )

        assertEquals(3, merchantAndCat.size)
        assertEquals(3, rawMode.size)
        assertEquals("Swiggy - Food & Dining", merchantAndCat[0].title)
        assertEquals("Transfer: Rahul", merchantAndCat[1].title)
        assertNotEquals(merchantAndCat[0].title, rawMode[0].title)
        assertEquals("UPI-SWIGGY-ORDER123", rawMode[0].title)
        assertEquals("UPI-CORNER BAKERY-ORDER", rawMode[2].title)
    }

    @Test
    fun rememberRuleDefault_falseForRuleMatchedRow_trueForUncategorizedRow() {
        assertFalse(defaultRememberRuleForRow(currentCategoryId = 100L))
        assertTrue(defaultRememberRuleForRow(currentCategoryId = null))
    }

    @Test
    fun groupedRules_expandsCategoryAndAutoExpandsOnSearch() {
        val food = AccountEntity(
            id = 10L,
            name = "Food & Dining",
            type = AccountType.EXPENSE,
            subType = AccountSubType.EXPENSE_CATEGORY
        )
        val travel = AccountEntity(
            id = 20L,
            name = "Travel",
            type = AccountType.EXPENSE,
            subType = AccountSubType.EXPENSE_CATEGORY
        )
        val rules = listOf(
            MerchantRuleEntity(
                id = 1L,
                normalizedPattern = "swiggy",
                categoryId = 10L,
                isExpense = true,
                hitCount = 5
            ),
            MerchantRuleEntity(
                id = 2L,
                normalizedPattern = "zomato",
                categoryId = 10L,
                isExpense = true,
                hitCount = 3
            ),
            MerchantRuleEntity(
                id = 3L,
                normalizedPattern = "uber",
                categoryId = 20L,
                isExpense = true,
                hitCount = 2
            )
        )

        composeTestRule.setContent {
            MoneyManagerTheme {
                SandboxMerchantRulesScreen(
                    rules = rules,
                    expenseCategories = listOf(food, travel),
                    incomeCategories = emptyList(),
                    transferAccounts = emptyList(),
                    onClose = {},
                    onAddRuleClick = {},
                    onEditRuleClick = {},
                    onReapplyAllRules = {},
                    onDeleteRule = {}
                )
            }
        }

        // Initially collapsed
        composeTestRule.onNodeWithText("Food & Dining").assertIsDisplayed()
        composeTestRule.onNodeWithText("2 rules").assertIsDisplayed()
        composeTestRule.onNodeWithText("\"swiggy\"").assertDoesNotExist()

        // Tap header to expand
        composeTestRule.onNodeWithText("Food & Dining").performClick()
        composeTestRule.onNodeWithText("\"swiggy\"").assertIsDisplayed()
        composeTestRule.onNodeWithText("\"zomato\"").assertIsDisplayed()

        // Search auto-expands matching Travel group
        composeTestRule.onNode(hasSetTextAction()).performTextInput("uber")
        composeTestRule.mainClock.advanceTimeBy(300)
        composeTestRule.waitUntil(timeoutMillis = 2_000) {
            composeTestRule.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("\"uber\"").assertIsDisplayed()
    }

    @Test
    fun importConfigSheet_rendersLivePreviewAndCheckDuplicatesCopy() {
        composeTestRule.setContent {
            MoneyManagerTheme {
                SandboxImportConfigSheet(
                    ledgerTitleMode = StatementSandboxRepository.LedgerTitleMode.MERCHANT_AND_CATEGORY,
                    includeRawInNotesForClassified = true,
                    includeRawInNotesForUncategorized = true,
                    stagedRows = persistentListOf(),
                    onSetLedgerTitleMode = {},
                    onToggleIncludeRawInNotesDefault = {},
                    onDismiss = {}
                )
            }
        }

        composeTestRule.onNodeWithText("LIVE PREVIEW").assertIsDisplayed()
        composeTestRule.onNodeWithText(
            "Duplicate Check: Active on import (re-run via \"Check Duplicates\" in the overflow menu)."
        ).performScrollTo().assertIsDisplayed()
    }
}
