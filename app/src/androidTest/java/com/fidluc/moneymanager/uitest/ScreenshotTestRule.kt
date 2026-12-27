package com.fidluc.moneymanager.uitest

import android.util.Log
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import org.junit.rules.TestWatcher
import org.junit.runner.Description
import org.junit.runners.model.Statement
import java.io.File

/**
 * JUnit rule that saves PNG screenshots via official AndroidX `UiDevice.takeScreenshot(...)`
 * ONLY when a test fails (zero wasted storage/I/O on passing tests).
 *
 * Pass [closeAfterCapture] (e.g. `{ scenario?.close(); scenario = null }`) instead of closing
 * `ActivityScenario` in `@After` so failure screenshots capture the live app UI rather than
 * the Android launcher.
 *
 * Files are written to:
 * `/sdcard/Android/data/com.fidluc.moneymanager.uitest/files/uitest-screenshots/`
 */
class ScreenshotTestRule(
    private val closeAfterCapture: () -> Unit = {}
) : TestWatcher() {

    override fun apply(base: Statement, description: Description): Statement {
        return object : Statement() {
            override fun evaluate() {
                starting(description)
                try {
                    base.evaluate()
                    succeeded(description)
                } catch (t: Throwable) {
                    failed(t, description)
                    throw t
                } finally {
                    try {
                        closeAfterCapture()
                    } finally {
                        finished(description)
                    }
                }
            }
        }
    }

    private val screenshotDir: File by lazy {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        File(context.getExternalFilesDir(null), "uitest-screenshots").apply {
            if (!exists()) mkdirs()
        }
    }

    private var currentTestName: String = "unknown"

    override fun starting(description: Description) {
        currentTestName =
            sanitize("${description.className.substringAfterLast('.')}_${description.methodName}")
    }

    override fun failed(e: Throwable, description: Description) {
        capture("FAIL")
    }

    /**
     * Kept as an explicit opt-in helper, normally only invoked on failure.
     */
    fun capture(label: String): File {
        val safeLabel = sanitize(label)
        val file = File(screenshotDir, "${currentTestName}__${safeLabel}.png")
        val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
        device.waitForIdle()
        val ok = device.takeScreenshot(file)
        Log.i("UITestScreenshot", "Saved=${file.absolutePath} ok=$ok")
        return file
    }

    /**
     * Removes any previously saved screenshots on device so stale PNGs never pile up.
     */
    fun clearAll() {
        screenshotDir.listFiles()?.forEach { it.delete() }
    }

    private fun sanitize(value: String): String =
        value.replace(Regex("[^a-zA-Z0-9._-]"), "_")
}
