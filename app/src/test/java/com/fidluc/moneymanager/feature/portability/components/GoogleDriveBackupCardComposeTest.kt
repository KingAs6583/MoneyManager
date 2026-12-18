package com.fidluc.moneymanager.feature.portability.components

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.fidluc.moneymanager.ui.theme.MoneyManagerTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [34])
class GoogleDriveBackupCardComposeTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun dailyAutoBackup_requiresConfirmationToEnableButNotToDisable() {
        val toggleRequests = mutableListOf<Boolean>()
        composeTestRule.setContent {
            var enabled by remember { mutableStateOf(false) }
            MoneyManagerTheme {
                GoogleDriveBackupCard(
                    isConnected = true,
                    accountEmail = null,
                    isBusy = false,
                    cloudBackups = emptyList(),
                    onConnectClick = {},
                    onDisconnectClick = {},
                    onBackupClick = {},
                    onRestoreClick = {},
                    onDeleteClick = {},
                    onRefreshClick = {},
                    isAutoBackupEnabled = enabled,
                    onAutoBackupToggle = {
                        toggleRequests += it
                        enabled = it
                    }
                )
            }
        }

        val warning = composeTestRule.onNodeWithText("Enable Unencrypted Auto-Backup?")
        val autoBackupSwitch = composeTestRule.onNode(isToggleable())
        composeTestRule.onNodeWithText("Unencrypted").assertIsDisplayed()

        autoBackupSwitch.assertIsOff().performClick()
        warning.assertIsDisplayed()
        composeTestRule.runOnIdle { assertEquals(emptyList<Boolean>(), toggleRequests) }

        composeTestRule.onNodeWithText("Cancel").performClick()
        warning.assertDoesNotExist()
        autoBackupSwitch.assertIsOff()
        composeTestRule.runOnIdle { assertEquals(emptyList<Boolean>(), toggleRequests) }

        autoBackupSwitch.performClick()
        composeTestRule.onNodeWithText("Enable Anyway").performClick()
        warning.assertDoesNotExist()
        autoBackupSwitch.assertIsOn()
        composeTestRule.runOnIdle { assertEquals(listOf(true), toggleRequests) }

        autoBackupSwitch.performClick()
        warning.assertDoesNotExist()
        autoBackupSwitch.assertIsOff()
        composeTestRule.runOnIdle { assertEquals(listOf(true, false), toggleRequests) }
    }
}
