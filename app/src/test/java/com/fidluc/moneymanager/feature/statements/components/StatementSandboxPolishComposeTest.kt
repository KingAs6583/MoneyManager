package com.fidluc.moneymanager.feature.statements.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.fidluc.moneymanager.core.ui.privacy.LocalDateFormat
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.data.database.dao.SandboxAccountSummaryTuple
import com.fidluc.moneymanager.data.database.dao.SandboxCategoryBreakdownTuple
import com.fidluc.moneymanager.data.database.dao.StagedSandboxRowTuple
import com.fidluc.moneymanager.data.database.entity.StagedDuplicateStatus
import com.fidluc.moneymanager.data.database.entity.StagedTriageBucket
import com.fidluc.moneymanager.domain.privacy.NumberScaleSystem
import com.fidluc.moneymanager.domain.privacy.PrivacyScalerMode
import kotlinx.collections.immutable.persistentListOf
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
    fun readyPreviewControlsCard_opensConfigSheetAndTogglesReconciliation() {
        var configClicks = 0
        composeTestRule.setContent {
            MoneyManagerTheme {
                SandboxReadyPreviewControlsCard(
                    scopedReadyCount = 5,
                    scopedReadyInflow = 10_000.0,
                    scopedReadyOutflow = 2_500.0,
                    privacyFormatter = FinancialPrivacyFormatter(),
                    onOpenConfigSheet = { configClicks++ },
                    showReconciliationToggle = true,
                    reconciliationContent = { Text("Closing balance") }
                )
            }
        }

        assertTrue(
            composeTestRule.onAllNodesWithText("Closing balance").fetchSemanticsNodes().isEmpty()
        )

        composeTestRule.onNodeWithText("Config").performClick()
        assertEquals(1, configClicks)

        composeTestRule.onNodeWithText("Reconcile closing balance").performClick()
        composeTestRule.onNodeWithText("Closing balance").assertIsDisplayed()
    }

    @Test
    fun previewCommitStep_duplicateBannerUsesExactAndPossibleCopy() {
        val summary = SandboxAccountSummaryTuple(
            accountId = 1L,
            accountName = "HDFC Bank",
            accountSubType = AccountSubType.BANK,
            totalCount = 2,
            selectedForMoveCount = 0,
            readyCount = 0,
            uncategorizedCount = 2,
            duplicateCount = 2,
            readyInflow = 0.0,
            readyOutflow = 0.0
        )
        val row = StagedSandboxRowTuple(
            id = 10L,
            batchId = 1L,
            targetAccountId = 1L,
            accountName = "HDFC Bank",
            accountSubType = AccountSubType.BANK,
            timestamp = 1_700_000_000_000L,
            description = "UPI/SWIGGY/123",
            customTitle = null,
            debitAmount = 450.0,
            creditAmount = 0.0,
            fingerprint = "fp-10",
            duplicateStatus = StagedDuplicateStatus.POSSIBLE_DUPLICATE,
            matchedDescription = "Same date & amt",
            suggestedCategoryId = null,
            suggestedCategoryName = "",
            linkedAssetId = null,
            linkedAssetName = null,
            splitLoanPrincipal = false,
            includeRawInNotes = true,
            isSelectedForMove = false,
            triageBucket = StagedTriageBucket.SANDBOX_GENERAL
        )

        composeTestRule.setContent {
            MoneyManagerTheme {
                CompositionLocalProvider(
                    LocalDateFormat provides "dd MMM yyyy",
                    LocalFinancialPrivacyFormatter provides FinancialPrivacyFormatter(
                        mode = PrivacyScalerMode.NORMAL,
                        currencySymbol = "₹"
                    )
                ) {
                    StatementPreviewCommitStep(
                        accountSummaries = persistentListOf(summary),
                        selectedAccountFilterId = 1L,
                        activeTab = com.fidluc.moneymanager.feature.statements.SandboxTab.UNCATEGORIZED,
                        pagedRows = persistentListOf(row),
                        hasMoreRows = false,
                        ledgerTitleMode = StatementSandboxRepository.LedgerTitleMode.MERCHANT_AND_CATEGORY,
                        includeRawInNotesForClassified = true,
                        includeRawInNotesForUncategorized = true,
                        searchQuery = "",
                        activeFilter = com.fidluc.moneymanager.feature.statements.SandboxRowFilter.ALL,
                        selectedStagedIds = emptySet(),
                        statementClosingBalanceInput = "",
                        targetAccountBalance = 0.0,
                        triagePendingCount = 0,
                        onSelectAccountFilter = {},
                        onSelectTab = {},
                        onLoadMoreClick = {},
                        onSetLedgerTitleMode = {},
                        onToggleIncludeRawInNotesDefault = {},
                        onSearchQueryChange = {},
                        onFilterSelected = {},
                        onToggleBulkRowSelect = {},
                        onSelectAllVisible = {},
                        onClearBulkSelection = {},
                        onClosingBalanceInputChange = {},
                        onRerunAutoMatch = {},
                        onOpenTriageClick = {},
                        onDiscardSelectedRows = {},
                        onOpenClassifier = {},
                        onRemoveDuplicates = {},
                        onCommitReadyClick = {},
                        onCommitRemainingUncatClick = {}
                    )
                }
            }
        }

        composeTestRule.onNodeWithText("2 duplicate(s) flagged (exact/possible).")
            .assertIsDisplayed()
        composeTestRule.onAllNodesWithText("calendar-date/exact", substring = true)
            .fetchSemanticsNodes().let { assertTrue(it.isEmpty()) }
    }

    @Test
    @Config(qualifiers = "w412dp-h915dp-xhdpi")
    fun configAndFilterSheets_renderWithImmutableListsAndSettingsLocals() {
        val sampleRow = StagedSandboxRowTuple(
            id = 11L,
            batchId = 1L,
            targetAccountId = 1L,
            accountName = "ICICI Bank",
            accountSubType = AccountSubType.BANK,
            timestamp = 1_700_000_000_000L,
            description = "UPI/AMAZON/999",
            customTitle = null,
            debitAmount = 1200.0,
            creditAmount = 0.0,
            fingerprint = "fp-11",
            duplicateStatus = StagedDuplicateStatus.NONE,
            matchedDescription = null,
            suggestedCategoryId = 5L,
            suggestedCategoryName = "Shopping",
            linkedAssetId = null,
            linkedAssetName = null,
            splitLoanPrincipal = false,
            includeRawInNotes = true,
            isSelectedForMove = true,
            triageBucket = StagedTriageBucket.SANDBOX_GENERAL
        )
        val catTuple = SandboxCategoryBreakdownTuple(
            categoryId = 5L,
            categoryName = "Shopping",
            rowCount = 3,
            totalDebit = 3_600.0,
            totalCredit = 0.0
        )

        var showCategorySheet by mutableStateOf(false)
        composeTestRule.setContent {
            MoneyManagerTheme {
                CompositionLocalProvider(
                    LocalDateFormat provides "dd MMM yyyy",
                    LocalFinancialPrivacyFormatter provides FinancialPrivacyFormatter(
                        mode = PrivacyScalerMode.MASKED,
                        currencySymbol = "₹"
                    )
                ) {
                    if (!showCategorySheet) {
                        SandboxImportConfigSheet(
                            ledgerTitleMode = StatementSandboxRepository.LedgerTitleMode.MERCHANT_AND_CATEGORY,
                            includeRawInNotesForClassified = true,
                            includeRawInNotesForUncategorized = true,
                            stagedRows = persistentListOf(sampleRow),
                            onSetLedgerTitleMode = {},
                            onToggleIncludeRawInNotesDefault = {},
                            onDismiss = {}
                        )
                    } else {
                        SandboxCategoryBreakdownSheet(
                            categories = persistentListOf(catTuple),
                            selectedCategoryId = null,
                            scopedReadyCount = 3,
                            onSelectCategory = {},
                            onDismiss = {}
                        )
                    }
                }
            }
        }

        composeTestRule.onNodeWithText("Import Config").assertIsDisplayed()
        composeTestRule.runOnIdle { showCategorySheet = true }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Filter by Category").assertIsDisplayed()
        composeTestRule.onNodeWithText("Shopping").assertIsDisplayed()
        composeTestRule.onNodeWithText("₹ ••••••", substring = true).assertIsDisplayed()
    }

    @Test
    fun readyPreviewControlsCard_recomposesWhenFormatterSettingsChange() {
        var formatter by mutableStateOf(
            FinancialPrivacyFormatter(
                mode = PrivacyScalerMode.NORMAL,
                locale = java.util.Locale.forLanguageTag("en-IN"),
                currencySymbol = "₹",
                numberScaleSystem = NumberScaleSystem.INDIAN,
                useCompactOnCards = true
            )
        )

        composeTestRule.setContent {
            MoneyManagerTheme {
                SandboxReadyPreviewControlsCard(
                    scopedReadyCount = 4,
                    scopedReadyInflow = 150_000.0,
                    scopedReadyOutflow = 25_000.0,
                    privacyFormatter = formatter,
                    onOpenConfigSheet = {}
                )
            }
        }

        // Initial compact Indian formatting
        composeTestRule.onNodeWithText("+₹1.50L", substring = true).assertIsDisplayed()

        // Toggle compact off with identical amounts & mode
        composeTestRule.runOnIdle {
            formatter = formatter.copy(useCompactOnCards = false)
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("+₹1,50,000", substring = true).assertIsDisplayed()

        // Switch scale system & currency symbol with identical amounts & mode
        composeTestRule.runOnIdle {
            formatter = formatter.copy(
                useCompactOnCards = true,
                numberScaleSystem = NumberScaleSystem.INTERNATIONAL,
                currencySymbol = "$"
            )
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("+$150.0k", substring = true).assertIsDisplayed()
    }

    @Test
    fun sandboxTupleRowCard_rendersTitleAndSubtitleWithWrapPreference() {
        val longTitle =
            "Very Long Merchant Payment Description For Monthly Household Groceries Order"
        val row = StagedSandboxRowTuple(
            id = 42L,
            batchId = 1L,
            targetAccountId = 1L,
            accountName = "Union Bank",
            accountSubType = AccountSubType.BANK,
            timestamp = 1_700_000_000_000L,
            description = longTitle,
            customTitle = longTitle,
            debitAmount = 950.0,
            creditAmount = 0.0,
            fingerprint = "fp-42",
            duplicateStatus = StagedDuplicateStatus.NONE,
            matchedDescription = null,
            suggestedCategoryId = 5L,
            suggestedCategoryName = "Groceries",
            linkedAssetId = null,
            linkedAssetName = null,
            splitLoanPrincipal = false,
            includeRawInNotes = true,
            isSelectedForMove = true,
            triageBucket = StagedTriageBucket.SANDBOX_GENERAL
        )

        var wrapText by mutableStateOf(false)
        composeTestRule.setContent {
            MoneyManagerTheme {
                CompositionLocalProvider(
                    LocalDateFormat provides "dd MMM yyyy",
                    LocalFinancialPrivacyFormatter provides FinancialPrivacyFormatter(
                        mode = PrivacyScalerMode.NORMAL,
                        currencySymbol = "₹",
                        wrapListItemText = wrapText
                    )
                ) {
                    Box(modifier = Modifier.width(240.dp)) {
                        SandboxTupleRowCard(
                            row = row,
                            isReadyPreviewTab = true,
                            ledgerTitleMode = StatementSandboxRepository.LedgerTitleMode.MERCHANT_AND_CATEGORY,
                            isSelected = false,
                            hasActiveSelection = false,
                            onToggleSelect = {},
                            onOpenClassifier = {}
                        )
                    }
                }
            }
        }

        fun titleMaxLines(): Int {
            val node = composeTestRule.onNodeWithText(longTitle, useUnmergedTree = true)
                .fetchSemanticsNode()
            val results = mutableListOf<TextLayoutResult>()
            val action = node.config[SemanticsActions.GetTextLayoutResult].action
            assertTrue("Expected GetTextLayoutResult action", action?.invoke(results) == true)
            return results.single().layoutInput.maxLines
        }

        assertEquals(1, titleMaxLines())

        composeTestRule.runOnIdle { wrapText = true }
        composeTestRule.waitForIdle()
        assertEquals(3, titleMaxLines())
    }
}
