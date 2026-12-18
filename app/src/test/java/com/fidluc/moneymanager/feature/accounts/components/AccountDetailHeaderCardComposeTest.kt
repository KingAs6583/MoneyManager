package com.fidluc.moneymanager.feature.accounts.components

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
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
}
