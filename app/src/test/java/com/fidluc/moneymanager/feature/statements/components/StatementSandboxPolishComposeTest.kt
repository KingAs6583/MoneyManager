package com.fidluc.moneymanager.feature.statements.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.fidluc.moneymanager.core.data.portability.ParsedStatementRow
import com.fidluc.moneymanager.core.ui.privacy.FinancialPrivacyFormatter
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.repository.StatementSandboxRepository
import com.fidluc.moneymanager.domain.statements.IncomeTriageKind
import com.fidluc.moneymanager.feature.statements.IncomeTriageGroup
import com.fidluc.moneymanager.feature.statements.TriageStage
import com.fidluc.moneymanager.feature.statements.TriageStageSummary
import com.fidluc.moneymanager.ui.theme.MoneyManagerTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [34])
class StatementSandboxPolishComposeTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun incomeTriageCard_allowsCategorySelectionForInterestDividendCashback() {
        val sampleRow = { id: Long, desc: String ->
            ParsedStatementRow(
                timestamp = 1_700_000_000_000L,
                formattedDate = "14 Nov 2023",
                description = desc,
                debitAmount = 0.0,
                creditAmount = 500.0,
                stagedId = id
            )
        }
        val incomeCategories = listOf(
            AccountEntity(
                id = 1L,
                name = "Salary & Wages",
                type = AccountType.INCOME,
                subType = AccountSubType.INCOME_CATEGORY
            ),
            AccountEntity(
                id = 2L,
                name = "FD Interest",
                type = AccountType.INCOME,
                subType = AccountSubType.INCOME_CATEGORY
            ),
            AccountEntity(
                id = 3L,
                name = "Equity Dividends",
                type = AccountType.INCOME,
                subType = AccountSubType.INCOME_CATEGORY
            ),
            AccountEntity(
                id = 4L,
                name = "Card Cashback",
                type = AccountType.INCOME,
                subType = AccountSubType.INCOME_CATEGORY
            )
        )
        val summary = TriageStageSummary(
            incomeGroups = listOf(
                IncomeTriageGroup(
                    IncomeTriageKind.SALARY,
                    listOf(sampleRow(1L, "ACME PAYROLL")),
                    1L,
                    "Salary & Wages"
                ),
                IncomeTriageGroup(
                    IncomeTriageKind.INTEREST,
                    listOf(sampleRow(2L, "INT CREDIT")),
                    2L,
                    "Interest Income"
                ),
                IncomeTriageGroup(
                    IncomeTriageKind.DIVIDEND,
                    listOf(sampleRow(3L, "DIV CREDIT")),
                    3L,
                    "Dividend Income"
                ),
                IncomeTriageGroup(
                    IncomeTriageKind.CASHBACK,
                    listOf(sampleRow(4L, "CASHBACK")),
                    4L,
                    "Cashback"
                )
            ),
            availableStages = listOf(TriageStage.INCOME),
            totalPendingCount = 4
        )

        composeTestRule.setContent {
            MoneyManagerTheme {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    IncomeTriageCard(
                        summary = summary,
                        incomeCategories = incomeCategories,
                        onConfirm = { _, _, _ -> },
                        onSkipStage = {},
                        onCreateCategoryClick = { _, _ -> }
                    )
                }
            }
        }

        // All 4 groups render a Category selector
        assertEquals(4, composeTestRule.onAllNodesWithText("Category").fetchSemanticsNodes().size)
        // Shortened salary employer sub-category label & placeholder (visible when focused)
        composeTestRule.onNodeWithText("Employer sub-category").performScrollTo()
            .assertIsDisplayed().performClick()
        composeTestRule.onNodeWithText("Leave blank for Salary & Wages", useUnmergedTree = true)
            .assertIsDisplayed()
    }

    @Test
    fun readyPreviewControlsCard_importOptionsCollapsedByDefaultAndExpands() {
        var expanded by mutableStateOf(false)
        composeTestRule.setContent {
            MoneyManagerTheme {
                SandboxReadyPreviewControlsCard(
                    scopedReadyCount = 5,
                    scopedReadyInflow = 10_000.0,
                    scopedReadyOutflow = 2_500.0,
                    ledgerTitleMode = StatementSandboxRepository.LedgerTitleMode.MERCHANT_AND_CATEGORY,
                    includeRawInNotesForClassified = true,
                    privacyFormatter = FinancialPrivacyFormatter(),
                    onSetLedgerTitleMode = {},
                    onToggleIncludeRawInNotesDefault = {},
                    onCommitReadyClick = {},
                    importOptionsExpanded = expanded,
                    onToggleImportOptions = { expanded = !expanded },
                    reconciliationContent = { Text("Closing balance") }
                )
            }
        }

        assertTrue(
            composeTestRule.onAllNodesWithText("LEDGER TITLE STYLE").fetchSemanticsNodes().isEmpty()
        )
        assertTrue(
            composeTestRule.onAllNodesWithText("Closing balance").fetchSemanticsNodes().isEmpty()
        )

        composeTestRule.onNodeWithText("Import options").performClick()
        composeTestRule.onNodeWithText("LEDGER TITLE STYLE").assertIsDisplayed()
        composeTestRule.onNodeWithText("Closing balance").assertIsDisplayed()
    }
}
