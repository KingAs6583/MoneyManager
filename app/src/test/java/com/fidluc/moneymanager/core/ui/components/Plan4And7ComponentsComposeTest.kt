package com.fidluc.moneymanager.core.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.fidluc.moneymanager.feature.analytics.HealthStatus
import com.fidluc.moneymanager.feature.analytics.components.HealthKpiCard
import com.fidluc.moneymanager.ui.theme.MoneyManagerTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [34])
class Plan4And7ComponentsComposeTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun detailKeyValueRow_longLabelAndValueBothDisplayedWithWeight() {
        val longLabel = "Total Outstanding Principal Balance Amount"
        val longValue = "₹99,99,99,999.00"
        composeTestRule.setContent {
            MoneyManagerTheme {
                Box(modifier = Modifier.width(220.dp)) {
                    DetailKeyValueRow(label = longLabel, value = longValue)
                }
            }
        }

        val labelBounds =
            composeTestRule.onNodeWithText(longLabel).assertIsDisplayed().getUnclippedBoundsInRoot()
        val valueBounds =
            composeTestRule.onNodeWithText(longValue).assertIsDisplayed().getUnclippedBoundsInRoot()
        assertTrue("Label should keep positive width", labelBounds.right > labelBounds.left)
        assertTrue("Value should keep positive width", valueBounds.right > valueBounds.left)
    }

    @Test
    fun periodSummaryHeader_showSteppersFalseHidesArrowsAndDisablesDateClick() {
        var dateClicks = 0
        composeTestRule.setContent {
            MoneyManagerTheme {
                PeriodSummaryHeader(
                    dateLabel = "All Time",
                    onPreviousClick = {},
                    onNextClick = {},
                    onDateClick = { dateClicks++ },
                    showSteppers = false
                )
            }
        }

        assertTrue(
            composeTestRule.onAllNodesWithContentDescription("Previous").fetchSemanticsNodes()
                .isEmpty()
        )
        assertTrue(
            composeTestRule.onAllNodesWithContentDescription("Next").fetchSemanticsNodes().isEmpty()
        )
        composeTestRule.onNodeWithText("All Time").assertIsDisplayed().performClick()
        assertEquals(0, dateClicks)
    }

    @Test
    fun healthKpiCard_stacksSignalBadgeAboveTitle() {
        composeTestRule.setContent {
            MoneyManagerTheme {
                HealthKpiCard(
                    title = "Savings Rate",
                    value = "12%",
                    healthStatus = HealthStatus.CRITICAL,
                    healthLabel = "Low"
                )
            }
        }

        val badgeBounds =
            composeTestRule.onNodeWithText("Low").assertIsDisplayed().getUnclippedBoundsInRoot()
        val titleBounds =
            composeTestRule.onNodeWithText("Savings Rate", ignoreCase = true).assertIsDisplayed()
                .getUnclippedBoundsInRoot()
        assertTrue(
            "Expected badge (${badgeBounds.bottom}) to stack above title (${titleBounds.top})",
            badgeBounds.bottom <= titleBounds.top
        )
    }
}
