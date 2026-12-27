package com.fidluc.moneymanager.feature.statements.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.fidluc.moneymanager.core.data.portability.ParsedStatementRow
import com.fidluc.moneymanager.ui.theme.MoneyManagerTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [34])
class TriageRowChecklistComposeTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun rowsBeyondTheOldTwelveItemLimitCanBeExcludedAndReincluded() {
        val rows = (1L..20L).map { id ->
            ParsedStatementRow(
                timestamp = 1_700_000_000_000L,
                formattedDate = "14 Nov 2023",
                description = "Statement transaction $id",
                debitAmount = 20.0,
                creditAmount = 0.0,
                stagedId = id
            )
        }
        val checkedRows = mutableStateMapOf(1L to false)
        composeTestRule.setContent {
            MoneyManagerTheme {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    TriageRowChecklist(rows = rows, checkedMap = checkedRows, isDebit = true)
                }
            }
        }

        val lastRow = composeTestRule.onNodeWithText(rows.last().description)
        lastRow.performScrollTo().assertIsDisplayed().performClick()
        composeTestRule.runOnIdle {
            assertEquals(mapOf(1L to false, 20L to false), checkedRows.toMap())
        }

        lastRow.performClick()
        composeTestRule.runOnIdle {
            assertEquals(mapOf(1L to false, 20L to true), checkedRows.toMap())
        }
    }
}
