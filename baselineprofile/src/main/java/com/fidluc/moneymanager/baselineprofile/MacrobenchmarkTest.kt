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
        }
    ) {
        val tabs = listOf("Ledger", "Analytics", "Portfolio", "More", "Home")
        for (tabLabel in tabs) {
            val tab = device.wait(Until.findObject(By.text(tabLabel)), 1500) ?: continue
            tab.click()
            device.waitForIdle()

            // Exercise vertical scrolling on the active tab to capture LazyColumn/LazyRow frame timing.
            val scrollable = device.findObject(By.scrollable(true))
            if (scrollable != null) {
                scrollable.setGestureMargin(device.displayWidth / 5)
                scrollable.fling(Direction.DOWN)
                device.waitForIdle()
                scrollable.fling(Direction.UP)
                device.waitForIdle()
            }
        }
    }

    private companion object {
        const val TARGET_PACKAGE = "com.fidluc.moneymanager"
    }
}
