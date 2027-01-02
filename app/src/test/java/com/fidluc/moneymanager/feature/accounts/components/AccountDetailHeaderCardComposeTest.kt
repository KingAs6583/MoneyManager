package com.fidluc.moneymanager.feature.accounts.components

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import com.fidluc.moneymanager.core.ui.privacy.FinancialPrivacyFormatter
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.domain.privacy.PrivacyScalerMode
import com.fidluc.moneymanager.feature.accounts.AccountDetailHeaderUiState
import com.fidluc.moneymanager.feature.accounts.AccountDetailViewMode
import com.fidluc.moneymanager.ui.theme.MoneyManagerTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [34])
class AccountDetailHeaderCardComposeTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun headerCard_showsOpeningAndClosingWhenCarryOverEnabled() {
        composeTestRule.setContent {
            MoneyManagerTheme {
                AccountDetailHeaderCard(
                    headerState = AccountDetailHeaderUiState(
                        balance = 7500.0,
                        viewMode = AccountDetailViewMode.MONTH,
                        openingBalance = 10000.0,
                        closingBalance = 7500.0,
                        showCarryOver = true
                    ),
                    onOpenEnvelopeTransfer = {},
                    onOpenAccountTransfer = {}
                )
            }
        }

        composeTestRule.onNodeWithText("Opening:", substring = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("Closing:", substring = true).assertIsDisplayed()
    }

    @Test
    fun headerCard_hidesOpeningAndClosingInAllTimeMode() {
        composeTestRule.setContent {
            MoneyManagerTheme {
                AccountDetailHeaderCard(
                    headerState = AccountDetailHeaderUiState(
                        balance = 7500.0,
                        viewMode = AccountDetailViewMode.ALL_TIME,
                        showCarryOver = false
                    ),
                    onOpenEnvelopeTransfer = {},
                    onOpenAccountTransfer = {}
                )
            }
        }

        composeTestRule.onNodeWithText("Opening:", substring = true).assertDoesNotExist()
        composeTestRule.onNodeWithText("Closing:", substring = true).assertDoesNotExist()
    }

    @Test
    fun headerCard_payablePositiveBalanceShowsYouOwe() {
        composeTestRule.setContent {
            MoneyManagerTheme {
                AccountDetailHeaderCard(
                    headerState = AccountDetailHeaderUiState(
                        account = AccountEntity(
                            name = "Rahul",
                            type = AccountType.LIABILITY,
                            subType = AccountSubType.PAYABLE
                        ),
                        balance = 1500.0,
                        isPersonAccount = true,
                        viewMode = AccountDetailViewMode.MONTH,
                        showCarryOver = false
                    ),
                    onOpenEnvelopeTransfer = {},
                    onOpenAccountTransfer = {}
                )
            }
        }

        composeTestRule.onNodeWithText("YOU OWE").assertIsDisplayed()
    }

    @Test
    fun headerCard_receivablePositiveBalanceShowsOwesYou() {
        composeTestRule.setContent {
            MoneyManagerTheme {
                AccountDetailHeaderCard(
                    headerState = AccountDetailHeaderUiState(
                        account = AccountEntity(
                            name = "Amit",
                            type = AccountType.ASSET,
                            subType = AccountSubType.RECEIVABLE
                        ),
                        balance = 2000.0,
                        isPersonAccount = true,
                        viewMode = AccountDetailViewMode.MONTH,
                        showCarryOver = false
                    ),
                    onOpenEnvelopeTransfer = {},
                    onOpenAccountTransfer = {}
                )
            }
        }

        composeTestRule.onNodeWithText("OWES YOU").assertIsDisplayed()
    }

    @Test
    fun headerCard_stealthModeScalesOpeningClosingAndBalanceWithTilde() {
        composeTestRule.setContent {
            MoneyManagerTheme {
                AccountDetailHeaderCard(
                    headerState = AccountDetailHeaderUiState(
                        account = AccountEntity(
                            name = "Main Bank",
                            type = AccountType.ASSET,
                            subType = AccountSubType.BANK,
                            displayPercentage = 50.0
                        ),
                        balance = 10000.0,
                        openingBalance = 8000.0,
                        closingBalance = 10000.0,
                        viewMode = AccountDetailViewMode.MONTH,
                        showCarryOver = true
                    ),
                    onOpenEnvelopeTransfer = {},
                    onOpenAccountTransfer = {}
                )
            }
        }

        composeTestRule.onNodeWithText("Opening: ~", substring = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("Closing: ~", substring = true).assertIsDisplayed()
        composeTestRule.onAllNodesWithText("~", substring = true).assertCountEquals(3)
    }

    @Test
    fun headerCard_maskedModeOmitsTildeOnStealthAccount() {
        composeTestRule.setContent {
            MoneyManagerTheme {
                CompositionLocalProvider(
                    LocalFinancialPrivacyFormatter provides FinancialPrivacyFormatter(
                        mode = PrivacyScalerMode.MASKED,
                        currencySymbol = "₹",
                        isStealthModeEnabled = true
                    )
                ) {
                    AccountDetailHeaderCard(
                        headerState = AccountDetailHeaderUiState(
                            account = AccountEntity(
                                name = "Main Bank",
                                type = AccountType.ASSET,
                                subType = AccountSubType.BANK,
                                displayPercentage = 50.0
                            ),
                            balance = 10000.0,
                            openingBalance = 8000.0,
                            closingBalance = 10000.0,
                            viewMode = AccountDetailViewMode.MONTH,
                            showCarryOver = true
                        ),
                        onOpenEnvelopeTransfer = {},
                        onOpenAccountTransfer = {}
                    )
                }
            }
        }

        composeTestRule.onAllNodesWithText("~", substring = true).assertCountEquals(0)
        composeTestRule.onNodeWithText("Opening: ₹ ••••••").assertIsDisplayed()
    }

    @Test
    fun headerCard_creditCardDoesNotStealthScaleOpeningOrClosing() {
        composeTestRule.setContent {
            MoneyManagerTheme {
                AccountDetailHeaderCard(
                    headerState = AccountDetailHeaderUiState(
                        account = AccountEntity(
                            name = "HDFC Card",
                            type = AccountType.LIABILITY,
                            subType = AccountSubType.CREDIT_CARD,
                            displayPercentage = 50.0
                        ),
                        balance = 10000.0,
                        openingBalance = 8000.0,
                        closingBalance = 10000.0,
                        isCreditCard = true,
                        viewMode = AccountDetailViewMode.MONTH,
                        showCarryOver = true
                    ),
                    onOpenEnvelopeTransfer = {},
                    onOpenAccountTransfer = {}
                )
            }
        }

        composeTestRule.onAllNodesWithText("~", substring = true).assertCountEquals(0)
    }

    @Test
    fun headerCard_longOpeningAndClosing_rendersWithLargeFiguresAndNoOverlapCrash() {
        composeTestRule.setContent {
            MoneyManagerTheme {
                AccountDetailHeaderCard(
                    headerState = AccountDetailHeaderUiState(
                        account = AccountEntity(
                            name = "Union Bank Primary Savings",
                            type = AccountType.ASSET,
                            subType = AccountSubType.BANK
                        ),
                        balance = 1_23_45_678.90,
                        openingBalance = 98_76_543.21,
                        closingBalance = 1_23_45_678.90,
                        viewMode = AccountDetailViewMode.MONTH,
                        showCarryOver = true
                    ),
                    onOpenEnvelopeTransfer = {},
                    onOpenAccountTransfer = {}
                )
            }
        }

        composeTestRule.onNodeWithText("Opening:", substring = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("Closing:", substring = true).assertIsDisplayed()
    }
}
