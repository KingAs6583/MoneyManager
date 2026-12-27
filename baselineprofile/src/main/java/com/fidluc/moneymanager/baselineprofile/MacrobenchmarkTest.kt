package com.fidluc.moneymanager.baselineprofile

import androidx.benchmark.macro.CompilationMode
import androidx.benchmark.macro.FrameTimingMetric
import androidx.benchmark.macro.StartupMode
import androidx.benchmark.macro.StartupTimingMetric
import androidx.benchmark.macro.junit4.MacrobenchmarkRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Direction
import androidx.test.uiautomator.Until
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Macrobenchmark suite measuring real device/emulator cold startup latency and UI frame timing
 * (60 fps / 16.6 ms budget) across primary tabs and scrollable lists.
 *
 * Run on a connected device/emulator (avoid running on debuggable builds):
 *   .\gradlew.bat :baselineprofile:connectedBenchmarkAndroidTest
 */
@RunWith(AndroidJUnit4::class)
class MacrobenchmarkTest {

    @get:Rule
    val benchmarkRule = MacrobenchmarkRule()

    @Test
    fun coldStartup() = benchmarkRule.measureRepeated(
        packageName = TARGET_PACKAGE,
        metrics = listOf(StartupTimingMetric()),
        compilationMode = CompilationMode.Partial(),
        iterations = 5,
        startupMode = StartupMode.COLD
    ) {
        pressHome()
        startActivityAndWait()
        device.waitForIdle()
    }

    @Test
    fun warmStartup() = benchmarkRule.measureRepeated(
        packageName = TARGET_PACKAGE,
        metrics = listOf(StartupTimingMetric()),
        compilationMode = CompilationMode.Partial(),
        iterations = 5,
        startupMode = StartupMode.WARM,
        setupBlock = {
            pressHome()
            startActivityAndWait()
            device.waitForIdle()
            dismissOnboardingIfPresent()
        }
    ) {
        pressHome()
        startActivityAndWait()
        device.waitForIdle()
    }

    @Test
    fun navigationAndScrollFrameTiming() = benchmarkRule.measureRepeated(
        packageName = TARGET_PACKAGE,
        metrics = listOf(FrameTimingMetric()),
        compilationMode = CompilationMode.Partial(),
        iterations = 5,
        startupMode = StartupMode.WARM,
        setupBlock = {
            pressHome()
            startActivityAndWait()
            device.waitForIdle()
            dismissOnboardingIfPresent()
        }
    ) {
        val tabSubTabs = linkedMapOf(
            "Trans" to emptyList(),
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
                val subTab = device.wait(Until.findObject(By.text(subTabLabel)), 1000) ?: continue
                subTab.click()
                device.waitForIdle()
                if (tabLabel == "Stats" && (subTabLabel == "Health" || subTabLabel == "Trends")) {
                    cycleTimeframeChips()
                }
                scrollActiveList()
            }
        }
    }

    @Test
    fun envelopesAndStatsDeepScrollTiming() = benchmarkRule.measureRepeated(
        packageName = TARGET_PACKAGE,
        metrics = listOf(FrameTimingMetric()),
        compilationMode = CompilationMode.Partial(),
        iterations = 5,
        startupMode = StartupMode.WARM,
        setupBlock = {
            pressHome()
            startActivityAndWait()
            device.waitForIdle()
            dismissOnboardingIfPresent()
        }
    ) {
        val accountsTab = device.wait(Until.findObject(By.text("Accounts")), 1500)
        accountsTab?.click()
        device.waitForIdle()
        device.wait(Until.findObject(By.text("Envelopes")), 1000)?.click()
        device.waitForIdle()
        scrollActiveList()

        val statsTab = device.wait(Until.findObject(By.text("Stats")), 1500)
        statsTab?.click()
        device.waitForIdle()
        for (sub in listOf("Split", "Trends")) {
            device.wait(Until.findObject(By.text(sub)), 1000)?.click()
            device.waitForIdle()
            cycleTimeframeChips()
            scrollActiveList()
        }
    }

    private fun androidx.benchmark.macro.MacrobenchmarkScope.dismissOnboardingIfPresent() {
        val labels = listOf("Skip", "Get Started", "Continue")
        for (label in labels) {
            val btn = device.wait(Until.findObject(By.textContains(label)), 800)
            if (btn != null && btn.isClickable) {
                runCatching { btn.click() }
                device.waitForIdle()
            }
        }
    }

    private fun androidx.benchmark.macro.MacrobenchmarkScope.cycleTimeframeChips() {
        for (chip in listOf("6M", "12M", "FY")) {
            val node = device.wait(Until.findObject(By.text(chip)), 600) ?: continue
            runCatching { node.click() }
            device.waitForIdle()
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

    private companion object {
        const val TARGET_PACKAGE = "com.fidluc.moneymanager.benchmark"
    }
}
