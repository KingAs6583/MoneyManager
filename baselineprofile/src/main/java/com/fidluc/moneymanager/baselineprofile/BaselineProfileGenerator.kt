package com.fidluc.moneymanager.baselineprofile

import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Direction
import androidx.test.uiautomator.Until
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Generates a Baseline Profile for Money Manager's cold startup, primary navigation tabs,
 * hub sub-tabs, and list scrolling so ART pre-compiles Compose layout and financial ledger paths
 * during installation.
 *
 * Run with a connected device/emulator via:
 *   .\gradlew.bat :app:generateBaselineProfile
 */
@SdkSuppress(minSdkVersion = 28)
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

            // Exercise primary navigation tabs, key sub-tabs, and scrollable lists.
            val tabSubTabs = linkedMapOf(
                "Ledger" to emptyList(),
                "Accounts" to listOf("Accounts", "Categories", "Envelopes"),
                "Wealth" to listOf("Overview", "Assets", "Debts", "Invest"),
                "Stats" to listOf("Health", "Split", "Trends"),
                "Settings" to emptyList()
            )
            for ((tabLabel, subTabs) in tabSubTabs) {
                val tab = device.wait(Until.findObject(By.text(tabLabel)), 1500) ?: continue
                tab.click()
                device.waitForIdle()
                scrollActiveList()

                for (subTabLabel in subTabs) {
                    val subTab =
                        device.wait(Until.findObject(By.text(subTabLabel)), 1000) ?: continue
                    subTab.click()
                    device.waitForIdle()
                    scrollActiveList()
                }
            }
        }
    }

    private fun androidx.benchmark.macro.MacrobenchmarkScope.scrollActiveList() {
        val scrollable = device.findObject(By.scrollable(true)) ?: return
        scrollable.setGestureMargin(device.displayWidth / 5)
        scrollable.fling(Direction.DOWN)
        device.waitForIdle()
        scrollable.fling(Direction.UP)
        device.waitForIdle()
    }
}
