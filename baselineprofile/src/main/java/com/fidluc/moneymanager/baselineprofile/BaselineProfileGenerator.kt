package com.fidluc.moneymanager.baselineprofile

import androidx.annotation.RequiresApi
import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Generates a Baseline Profile for Money Manager's cold startup and primary navigation tabs
 * so ART pre-compiles Compose layout and financial ledger paths during installation.
 *
 * Run with a connected device/emulator via:
 *   .\gradlew.bat :app:generateBaselineProfile
 */
@RequiresApi(28)
@RunWith(AndroidJUnit4::class)
class BaselineProfileGenerator {

    @get:Rule
    val rule = BaselineProfileRule()

    @Test
    fun generate() {
        rule.collect(
            packageName = "com.fidluc.moneymanager",
            includeInStartupProfile = true
        ) {
            pressHome()
            startActivityAndWait()
            device.waitForIdle()

            // Exercise primary navigation tabs if accessible on launch
            val tabs = listOf("Ledger", "Analytics", "Portfolio", "More", "Home")
            for (tabLabel in tabs) {
                device.findObject(By.text(tabLabel))?.let { tab ->
                    tab.click()
                    device.waitForIdle()
                }
            }
        }
    }
}
