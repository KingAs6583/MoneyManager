package com.fidluc.moneymanager.feature.accounts.components

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.fidluc.moneymanager.core.ui.privacy.FinancialPrivacyFormatter
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.core.ui.privacy.LocalUiPreferences
import com.fidluc.moneymanager.core.ui.privacy.UiPreferences
import com.fidluc.moneymanager.domain.privacy.PrivacyScalerMode
import com.fidluc.moneymanager.feature.accounts.AccountCategorySlice
import com.fidluc.moneymanager.feature.accounts.AccountCategorySliceSection
import com.fidluc.moneymanager.feature.accounts.AccountFlowRange
import com.fidluc.moneymanager.feature.accounts.AccountMonthlyFlowRow
import com.fidluc.moneymanager.feature.accounts.AccountMonthlyFlowTabUiState
import com.fidluc.moneymanager.feature.accounts.AccountSliceGroup
import com.fidluc.moneymanager.ui.theme.MoneyManagerTheme
import kotlinx.collections.immutable.persistentListOf
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [34])
class AccountDetailTabsComposeTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun breakdownTab_twoWayTransfer_rendersBothInAndOutRowsWithoutKeyCrash() {
        val sections = persistentListOf(
            AccountCategorySliceSection(
                group = AccountSliceGroup.TRANSFERS_AND_LOANS,
                totalAmount = 125_000.0,
                totalIn = 100_000.0,
                totalOut = 25_000.0,
                items = persistentListOf(
                    AccountCategorySlice(
                        categoryId = 7L,
                        categoryName = "ICICI Bank",
                        totalAmount = 100_000.0,
                        percentageOfTotal = 100.0,
                        isExpense = false,
                        group = AccountSliceGroup.TRANSFERS_AND_LOANS,
                        subTypeLabel = "Bank",
                        isOutflow = false,
                        directionLabel = "Received from",
                        directionKey = "IN"
                    ),
                    AccountCategorySlice(
                        categoryId = 7L,
                        categoryName = "ICICI Bank",
                        totalAmount = 25_000.0,
                        percentageOfTotal = 100.0,
                        isExpense = true,
                        group = AccountSliceGroup.TRANSFERS_AND_LOANS,
                        subTypeLabel = "Bank",
                        isOutflow = true,
                        directionLabel = "Paid to",
                        directionKey = "OUT"
                    )
                )
            )
        )

        composeTestRule.setContent {
            MoneyManagerTheme {
                AccountCategorySlicesTab(sections = sections)
            }
        }

        composeTestRule.onAllNodesWithText("ICICI Bank").assertCountEquals(2)
        composeTestRule.onNodeWithText("Bank • Received from").assertIsDisplayed().performClick()
        composeTestRule.onNodeWithText("Bank • Paid to").assertIsDisplayed().performClick()
        composeTestRule.onNodeWithText("100.0% of transfers & loans in").assertIsDisplayed()
        composeTestRule.onNodeWithText("100.0% of transfers & loans out").assertIsDisplayed()
        composeTestRule.onNodeWithText("In ", substring = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("Out ", substring = true).assertIsDisplayed()
    }

    @Test
    fun monthlyFlowTab_bankAccount_rendersLabelsAndDispatchesDrillDowns() {
        var selectedRange: AccountFlowRange? = null
        var openedTxMonth: String? = null
        var openedBreakdownMonth: String? = null

        val state = AccountMonthlyFlowTabUiState(
            range = AccountFlowRange.FY,
            fyLabel = "FY 2026-27",
            isLiability = false,
            rows = persistentListOf(
                AccountMonthlyFlowRow(
                    monthKey = "2026-11",
                    monthLabel = "Nov 2026",
                    primaryIn = 125_000.0,
                    primaryOut = 340_000.0,
                    netDelta = -215_000.0,
                    closingBalance = 4_849.22
                )
            ),
            isLoading = false
        )

        composeTestRule.setContent {
            MoneyManagerTheme {
                AccountMonthlyFlowTab(
                    state = state,
                    onRangeChange = { selectedRange = it },
                    onOpenTransactions = { openedTxMonth = it },
                    onOpenBreakdown = { openedBreakdownMonth = it }
                )
            }
        }

        composeTestRule.onNodeWithText("FY 2026-27").assertIsDisplayed()
        composeTestRule.onNodeWithText("All Months").performClick()
        assertEquals(AccountFlowRange.ALL_MONTHS, selectedRange)

        composeTestRule.onNodeWithText("Closing ", substring = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("In ", substring = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("Out ", substring = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("Net -", substring = true).assertIsDisplayed()

        composeTestRule.onNodeWithText("Breakdown").performClick()
        assertEquals("2026-11", openedBreakdownMonth)

        composeTestRule.onNodeWithText("Nov 2026").performClick()
        assertEquals("2026-11", openedTxMonth)
    }

    @Test
    fun monthlyFlowTab_creditCard_usesDedicatedCardLabels() {
        val state = AccountMonthlyFlowTabUiState(
            range = AccountFlowRange.FY,
            fyLabel = "FY 2026-27",
            isLiability = true,
            rows = persistentListOf(
                AccountMonthlyFlowRow(
                    monthKey = "2026-11",
                    monthLabel = "Nov 2026",
                    primaryIn = 18_500.0,
                    primaryOut = 10_000.0,
                    netDelta = 8_500.0,
                    closingBalance = 24_000.0
                )
            ),
            isLoading = false
        )

        composeTestRule.setContent {
            MoneyManagerTheme {
                AccountMonthlyFlowTab(
                    state = state,
                    onRangeChange = {},
                    onOpenTransactions = {},
                    onOpenBreakdown = {}
                )
            }
        }

        composeTestRule.onNodeWithText("Bal ", substring = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("Charges ", substring = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("Payments ", substring = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("Bal Δ +", substring = true).assertIsDisplayed()

        composeTestRule.onAllNodesWithText("Closing ", substring = true).assertCountEquals(0)
        composeTestRule.onAllNodesWithText("In ", substring = true).assertCountEquals(0)
        composeTestRule.onAllNodesWithText("Out ", substring = true).assertCountEquals(0)
    }

    @Test
    fun monthlyFlowTab_privacyMaskEnabled_masksAllFigures() {
        val state = AccountMonthlyFlowTabUiState(
            range = AccountFlowRange.FY,
            fyLabel = "FY 2026-27",
            isLiability = false,
            rows = persistentListOf(
                AccountMonthlyFlowRow(
                    monthKey = "2026-11",
                    monthLabel = "Nov 2026",
                    primaryIn = 50_000.0,
                    primaryOut = 12_345.0,
                    netDelta = 37_655.0,
                    closingBalance = 99_887.0
                )
            ),
            isLoading = false
        )

        composeTestRule.setContent {
            MoneyManagerTheme {
                CompositionLocalProvider(
                    LocalFinancialPrivacyFormatter provides FinancialPrivacyFormatter(
                        mode = PrivacyScalerMode.MASKED,
                        currencySymbol = "₹"
                    )
                ) {
                    AccountMonthlyFlowTab(
                        state = state,
                        onRangeChange = {},
                        onOpenTransactions = {},
                        onOpenBreakdown = {}
                    )
                }
            }
        }

        composeTestRule.onNodeWithText("Closing ₹ ••••••").assertIsDisplayed()
        composeTestRule.onNodeWithText("In ₹ ••••••").assertIsDisplayed()
        composeTestRule.onNodeWithText("Out ₹ ••••••").assertIsDisplayed()
        composeTestRule.onNodeWithText("Net ₹ ••••••").assertIsDisplayed()
        composeTestRule.onAllNodesWithText("50,000", substring = true).assertCountEquals(0)
        composeTestRule.onAllNodesWithText("99,887", substring = true).assertCountEquals(0)
    }

    @Test
    fun monthlyFlowTab_loadingState_doesNotFlashEmptyMessage() {
        val state = AccountMonthlyFlowTabUiState(
            range = AccountFlowRange.FY,
            fyLabel = "FY 2026-27",
            isLiability = false,
            rows = persistentListOf(),
            isLoading = true
        )

        composeTestRule.setContent {
            MoneyManagerTheme {
                AccountMonthlyFlowTab(
                    state = state,
                    onRangeChange = {},
                    onOpenTransactions = {},
                    onOpenBreakdown = {}
                )
            }
        }

        composeTestRule.onAllNodesWithText("No monthly activity found for this range.")
            .assertCountEquals(0)
    }

    @Test
    fun breakdownTab_negativeNetExpenseSection_rendersMinusSign() {
        val sections = persistentListOf(
            AccountCategorySliceSection(
                group = AccountSliceGroup.EXPENSES,
                totalAmount = -250.0,
                items = persistentListOf(
                    AccountCategorySlice(
                        categoryId = 11L,
                        categoryName = "Shopping",
                        totalAmount = -250.0,
                        percentageOfTotal = 100.0,
                        isExpense = false,
                        group = AccountSliceGroup.EXPENSES,
                        isOutflow = false,
                        directionLabel = "Refund",
                        directionKey = "NET"
                    )
                )
            )
        )

        composeTestRule.setContent {
            MoneyManagerTheme {
                CompositionLocalProvider(
                    LocalFinancialPrivacyFormatter provides FinancialPrivacyFormatter(
                        mode = PrivacyScalerMode.NORMAL,
                        currencySymbol = "₹"
                    )
                ) {
                    AccountCategorySlicesTab(sections = sections)
                }
            }
        }

        composeTestRule.onNodeWithText("1 • -₹250", substring = true).assertIsDisplayed()
        composeTestRule.onAllNodesWithText("net", substring = true).assertCountEquals(0)
    }

    @Test
    fun breakdownTab_loadingState_doesNotFlashEmptyMessage() {
        composeTestRule.setContent {
            MoneyManagerTheme {
                AccountCategorySlicesTab(
                    sections = persistentListOf(),
                    isLoading = true
                )
            }
        }

        composeTestRule.onAllNodesWithText(
            "No activity breakdowns available for this account for this period."
        ).assertCountEquals(0)
    }

    @Test
    fun breakdownTab_emptyState_usesPeriodCopy() {
        composeTestRule.setContent {
            MoneyManagerTheme {
                AccountCategorySlicesTab(
                    sections = persistentListOf(),
                    isLoading = false
                )
            }
        }

        composeTestRule.onNodeWithText(
            "No activity breakdowns available for this account for this period."
        ).assertIsDisplayed()
        composeTestRule.onAllNodesWithText("on this date", substring = true)
            .assertCountEquals(0)
    }

    @Test
    fun breakdownTab_wrapTextAndMaskedPreferences_renderCleanly() {
        val sections = persistentListOf(
            AccountCategorySliceSection(
                group = AccountSliceGroup.EXPENSES,
                totalAmount = 1_250.0,
                items = persistentListOf(
                    AccountCategorySlice(
                        categoryId = 21L,
                        categoryName = "Groceries and Household Supplies",
                        totalAmount = 1_250.0,
                        percentageOfTotal = 100.0,
                        isExpense = true,
                        group = AccountSliceGroup.EXPENSES,
                        subTypeLabel = "Expense",
                        isOutflow = true,
                        directionLabel = "Paid",
                        directionKey = "OUT"
                    )
                )
            )
        )

        composeTestRule.setContent {
            MoneyManagerTheme {
                CompositionLocalProvider(
                    LocalUiPreferences provides UiPreferences(wrapListItemText = true),
                    LocalFinancialPrivacyFormatter provides FinancialPrivacyFormatter(
                        mode = PrivacyScalerMode.MASKED,
                        currencySymbol = "₹",
                        wrapListItemText = true
                    )
                ) {
                    AccountCategorySlicesTab(sections = sections)
                }
            }
        }

        composeTestRule.onNodeWithText("Groceries and Household Supplies").assertIsDisplayed()
        composeTestRule.onNodeWithText("₹ ••••••").assertIsDisplayed()
        composeTestRule.onAllNodesWithText("1,250", substring = true).assertCountEquals(0)
    }

    @Test
    fun breakdownTab_mixedExpenseAndRefund_rendersNetSuffix() {
        val sections = persistentListOf(
            AccountCategorySliceSection(
                group = AccountSliceGroup.EXPENSES,
                totalAmount = 800.0,
                items = persistentListOf(
                    AccountCategorySlice(
                        categoryId = 12L,
                        categoryName = "Dining",
                        totalAmount = 1_000.0,
                        percentageOfTotal = 83.3,
                        isExpense = true,
                        group = AccountSliceGroup.EXPENSES,
                        isOutflow = true,
                        directionLabel = "",
                        directionKey = "NET"
                    ),
                    AccountCategorySlice(
                        categoryId = 13L,
                        categoryName = "Cashback",
                        totalAmount = -200.0,
                        percentageOfTotal = 16.7,
                        isExpense = false,
                        group = AccountSliceGroup.EXPENSES,
                        isOutflow = false,
                        directionLabel = "Refund",
                        directionKey = "NET"
                    )
                )
            )
        )

        composeTestRule.setContent {
            MoneyManagerTheme {
                CompositionLocalProvider(
                    LocalFinancialPrivacyFormatter provides FinancialPrivacyFormatter(
                        mode = PrivacyScalerMode.NORMAL,
                        currencySymbol = "₹"
                    )
                ) {
                    AccountCategorySlicesTab(sections = sections)
                }
            }
        }

        composeTestRule.onNodeWithText("2 • ₹800.00 net").assertIsDisplayed()
    }
}
