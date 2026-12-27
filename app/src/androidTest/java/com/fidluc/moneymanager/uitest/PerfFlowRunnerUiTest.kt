package com.fidluc.moneymanager.uitest

import android.content.Context
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.io.FileInputStream
import com.fidluc.moneymanager.MainActivity
import com.fidluc.moneymanager.data.database.DatabaseSeeder
import com.fidluc.moneymanager.data.database.stresstest.StressDataSeeder
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.FixMethodOrder
import org.junit.Rule
import org.junit.Test
import org.junit.rules.Timeout
import org.junit.runner.RunWith
import org.junit.runners.MethodSorters

/**
 * Deterministic performance flow runner executed by `scripts/run_perf_suite.ps1`
 * inside the isolated `com.fidluc.moneymanager.uitest` package.
 *
 * Seeding is isolated in `seedDemoOnly` / `seedStress10kOnly` so individual flow
 * benchmarks only measure runtime UI, rendering, memory, and CPU hotspots.
 */
@PerfBenchmark
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
@RunWith(AndroidJUnit4::class)
class PerfFlowRunnerUiTest {

    @get:Rule
    val timeoutRule: Timeout = Timeout.seconds(120)

    @get:Rule
    val composeRule = createEmptyComposeRule()

    private var scenario: ActivityScenario<MainActivity>? = null

    private val verticalScrollable = hasScrollAction() and
            SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange)

    @After
    fun tearDown() {
        scenario?.close()
        scenario = null
    }

    private fun markOnboardingComplete() = runBlocking {
        val targetApp = TestStateResetter.app
        targetApp.getSharedPreferences("app_config_sync", Context.MODE_PRIVATE)
            .edit()
            .putBoolean("onboarding_completed", true)
            .commit()
        targetApp.appConfigDataStore.setOnboardingCompleted(true)
        targetApp.appSettingsDataStore.setBiometricLockEnabled(false)
        targetApp.appSettingsDataStore.setMilestoneCelebrationsEnabled(false)
        targetApp.biometricSecurityManager.unlock()
    }

    @Test
    fun seedDemoOnly() {
        TestStateResetter.resetFreshInstall()
        val db = TestStateResetter.app.database.openHelper.writableDatabase
        DatabaseSeeder.seedDatabase(db)
        markOnboardingComplete()
    }

    @Test
    fun seedStress10kOnly() {
        TestStateResetter.resetFreshInstall()
        val db = TestStateResetter.app.database.openHelper.writableDatabase
        StressDataSeeder.seedStressData(db, journalCount = 10_000, stagedRowCount = 500)
        markOnboardingComplete()
    }

    private fun execShellToText(command: String): String {
        val pfd =
            InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand(command)
        return FileInputStream(pfd.fileDescriptor).bufferedReader().use { it.readText() }
            .also { pfd.close() }
    }

    private fun resetGfxInfo() {
        val pkg = TestStateResetter.context.packageName
        runCatching { execShellToText("dumpsys gfxinfo $pkg reset") }
    }

    private fun captureLiveMetrics(flowName: String) {
        val ctx = TestStateResetter.context
        val pkg = ctx.packageName
        val dir = File(ctx.getExternalFilesDir(null), "perf").apply { mkdirs() }
        runCatching {
            val gfx = execShellToText("dumpsys gfxinfo $pkg framestats")
            File(dir, "gfx_${flowName}.txt").writeText(gfx)
        }
        runCatching {
            val mem = execShellToText("dumpsys meminfo $pkg")
            File(dir, "mem_${flowName}.txt").writeText(mem)
        }
    }

    private fun launchApp() {
        scenario = ActivityScenario.launch(MainActivity::class.java)
        composeRule.waitForText("Trans", timeoutMillis = 15_000L)
        composeRule.waitForIdle()
        resetGfxInfo()
    }

    private fun flingActiveList(repeats: Int = 2) {
        val scrollables = composeRule.onAllNodes(verticalScrollable)
        if (scrollables.fetchSemanticsNodes().isEmpty()) return
        repeat(repeats) {
            runCatching {
                scrollables.onFirst().performTouchInput {
                    swipeUp(
                        startY = bottom * 0.8f,
                        endY = top * 1.2f,
                        durationMillis = 250
                    )
                }
                composeRule.waitForIdle()
            }
        }
        repeat(repeats) {
            runCatching {
                scrollables.onFirst().performTouchInput {
                    swipeDown(
                        startY = top * 1.2f,
                        endY = bottom * 0.8f,
                        durationMillis = 250
                    )
                }
                composeRule.waitForIdle()
            }
        }
    }

    private fun clickTextIfPresent(label: String, ignoreCase: Boolean = false): Boolean {
        val nodes = composeRule.onAllNodesWithText(label, ignoreCase = ignoreCase)
        if (nodes.fetchSemanticsNodes().isEmpty()) return false
        return runCatching {
            nodes.onFirst().performClick()
            composeRule.waitForIdle()
            true
        }.getOrDefault(false)
    }

    @Test
    fun flow_ledgerScrollAndSearch() {
        launchApp()
        clickTextIfPresent("Trans")
        flingActiveList(repeats = 4)

        val searchBtn = composeRule.onAllNodes(
            hasContentDescription(
                "Search",
                substring = true,
                ignoreCase = true
            )
        )
        if (searchBtn.fetchSemanticsNodes().isNotEmpty()) {
            runCatching {
                searchBtn.onFirst().performClick()
                composeRule.waitForIdle()
                val textFields = composeRule.onAllNodes(hasSetTextAction())
                if (textFields.fetchSemanticsNodes().isNotEmpty()) {
                    textFields.onFirst().performTextInput("Starbucks")
                    Thread.sleep(600)
                    composeRule.waitForIdle()
                    flingActiveList(repeats = 2)
                    textFields.onFirst().performTextClearance()
                    composeRule.waitForIdle()
                }
            }
        }
        captureLiveMetrics("flow_ledgerScrollAndSearch")
    }

    @Test
    fun flow_statsTabsAndTimeframes() {
        launchApp()
        clickTextIfPresent("Stats")
        composeRule.waitForText("Health", timeoutMillis = 10_000L)

        // Health tab + timeframe chips
        clickTextIfPresent("Health")
        for (chip in listOf("6M", "12M", "FY")) {
            clickTextIfPresent(chip)
        }
        flingActiveList(repeats = 2)

        // Split tab + domain toggle + presets
        clickTextIfPresent("Split")
        flingActiveList(repeats = 2)
        clickTextIfPresent("Income")
        clickTextIfPresent("Expense")
        for (chip in listOf("Quarter", "FY", "Month")) {
            clickTextIfPresent(chip)
        }

        // Trends tab + chart modes + timeframes
        clickTextIfPresent("Trends")
        for (mode in listOf("Line", "Combo", "Bar")) {
            clickTextIfPresent(mode)
        }
        for (chip in listOf("3M", "6M", "12M", "FY")) {
            clickTextIfPresent(chip)
        }
        flingActiveList(repeats = 2)
        captureLiveMetrics("flow_statsTabsAndTimeframes")
    }

    @Test
    fun flow_accountsEnvelopesWealth() {
        launchApp()
        clickTextIfPresent("Accounts")
        for (subTab in listOf("Accounts", "Categories", "Envelopes")) {
            clickTextIfPresent(subTab)
            flingActiveList(repeats = 2)
        }

        clickTextIfPresent("Wealth")
        for (subTab in listOf("Overview", "Assets", "Debts", "Invest")) {
            clickTextIfPresent(subTab)
            flingActiveList(repeats = 2)
        }
        captureLiveMetrics("flow_accountsEnvelopesWealth")
    }

    @Test
    fun flow_settingsAndPortability() {
        launchApp()
        clickTextIfPresent("Settings")
        flingActiveList(repeats = 2)
        if (clickTextIfPresent("Backup & Restore") || clickTextIfPresent(
                "Backup",
                ignoreCase = true
            )
        ) {
            flingActiveList(repeats = 2)
        }
        captureLiveMetrics("flow_settingsAndPortability")
    }
}
