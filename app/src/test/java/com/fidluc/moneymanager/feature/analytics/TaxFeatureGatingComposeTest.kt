package com.fidluc.moneymanager.feature.analytics

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToKeyAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToKey
import com.fidluc.moneymanager.core.data.portability.ReportType
import com.fidluc.moneymanager.data.database.entity.AssetHoldingEntity
import com.fidluc.moneymanager.data.database.model.AssetCategory
import com.fidluc.moneymanager.data.database.model.DepreciationMethod
import com.fidluc.moneymanager.feature.analytics.components.StatsOverviewTabContent
import com.fidluc.moneymanager.feature.investments.capitalassets.AddCapitalizedAssetScreen
import com.fidluc.moneymanager.feature.reports.components.ReportTypeSelectorCard
import com.fidluc.moneymanager.ui.theme.MoneyManagerTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [34])
class TaxFeatureGatingComposeTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun statsOverviewTabContent_hidesTaxCardWhenDisabled_showsWhenEnabled() {
        composeTestRule.setContent {
            MoneyManagerTheme {
                StatsOverviewTabContent(
                    state = StatsOverviewUiState(isLoading = false),
                    showTaxEntry = false,
                    onNavigateToTradingPnL = {},
                    onNavigateToTaxAndPnl = {}
                )
            }
        }
        assertTrue(
            composeTestRule
                .onAllNodesWithText("Taxation & Annual P&L", substring = true, ignoreCase = true)
                .fetchSemanticsNodes()
                .isEmpty()
        )
    }

    @Test
    fun statsOverviewTabContent_showsTaxCardWhenEnabled() {
        composeTestRule.setContent {
            MoneyManagerTheme {
                StatsOverviewTabContent(
                    state = StatsOverviewUiState(isLoading = false),
                    showTaxEntry = true,
                    onNavigateToTradingPnL = {},
                    onNavigateToTaxAndPnl = {}
                )
            }
        }
        composeTestRule
            .onNode(hasScrollToKeyAction())
            .performScrollToKey("overview_action_taxation")
        composeTestRule
            .onNodeWithText("Taxation & Annual P&L", substring = true, ignoreCase = true)
            .assertIsDisplayed()
    }

    @Test
    fun reportTypeSelectorCard_hidesTaxCapitalGainsWhenDisabled() {
        composeTestRule.setContent {
            MoneyManagerTheme {
                ReportTypeSelectorCard(
                    selectedReportType = ReportType.PNL,
                    showTaxReports = false,
                    onSelectReportType = {}
                )
            }
        }
        assertTrue(
            composeTestRule
                .onAllNodesWithText(ReportType.TAX_CAPITAL_GAINS.displayName)
                .fetchSemanticsNodes()
                .isEmpty()
        )
        composeTestRule
            .onNodeWithText(ReportType.PNL.displayName)
            .assertIsDisplayed()
    }

    @Test
    fun reportTypeSelectorCard_showsTaxCapitalGainsWhenEnabled() {
        composeTestRule.setContent {
            MoneyManagerTheme {
                ReportTypeSelectorCard(
                    selectedReportType = ReportType.PNL,
                    showTaxReports = true,
                    onSelectReportType = {}
                )
            }
        }
        composeTestRule
            .onNodeWithText(ReportType.TAX_CAPITAL_GAINS.displayName)
            .assertIsDisplayed()
    }

    @Test
    fun addCapitalizedAssetScreen_editModeOpeningBalanceShowsReadOnlySunkCostNote() {
        val openingAsset = AssetHoldingEntity(
            id = 42L,
            accountId = 10L,
            assetName = "Pre-Owned Desk",
            category = AssetCategory.OTHER,
            purchaseDate = 1_700_000_000_000L,
            purchaseCost = 15_000.0,
            frictionalCost = 0.0,
            salvageValue = 0.0,
            usefulLifeMonths = 60,
            depreciationMethod = DepreciationMethod.STRAIGHT_LINE
        )
        composeTestRule.setContent {
            MoneyManagerTheme {
                AddCapitalizedAssetScreen(
                    assetId = openingAsset.id,
                    existingAsset = openingAsset,
                    canEditCost = true,
                    canEditFrictionalCost = false,
                    hasCapitalizationJournal = false,
                    canEditPurchaseDate = true,
                    onNavigateBack = {},
                    onConfirm = { _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _ -> }
                )
            }
        }
        composeTestRule
            .onNodeWithText("Acquisition & Sunk Cost")
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule
            .onNodeWithText("Opening balance asset", substring = true)
            .performScrollTo()
            .assertIsDisplayed()
    }
}
