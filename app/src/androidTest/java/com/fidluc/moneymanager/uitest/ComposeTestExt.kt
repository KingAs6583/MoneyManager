package com.fidluc.moneymanager.uitest

import android.content.Context
import android.view.inputmethod.InputMethodManager
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso
import com.fidluc.moneymanager.MainActivity

/**
 * Small Compose UI test helper extensions for physical-device stability.
 */
fun ComposeTestRule.waitForText(
    text: String,
    substring: Boolean = false,
    ignoreCase: Boolean = false,
    timeoutMillis: Long = 10_000L
) {
    waitUntil(timeoutMillis = timeoutMillis) {
        try {
            onAllNodes(hasText(text, substring = substring, ignoreCase = ignoreCase))
                .fetchSemanticsNodes().isNotEmpty()
        } catch (_: IllegalStateException) {
            false
        }
    }
}

fun ComposeTestRule.waitForTag(
    tag: String,
    timeoutMillis: Long = 10_000L
) {
    waitUntil(timeoutMillis = timeoutMillis) {
        try {
            onAllNodes(hasTestTag(tag)).fetchSemanticsNodes().isNotEmpty()
        } catch (_: IllegalStateException) {
            false
        }
    }
}

fun ComposeTestRule.waitForContentDescription(
    description: String,
    timeoutMillis: Long = 10_000L
) {
    waitUntil(timeoutMillis = timeoutMillis) {
        try {
            onAllNodes(hasContentDescription(description)).fetchSemanticsNodes().isNotEmpty()
        } catch (_: IllegalStateException) {
            false
        }
    }
}

fun ComposeTestRule.scrollToAndReplaceText(labelText: String, value: String) {
    onNodeWithText(labelText)
        .performScrollTo()
        .performTextClearance()
    onNodeWithText(labelText)
        .performTextInput(value)
}

/**
 * Reliably closes the soft keyboard on ColorOS / Android 16 devices without
 * failing when Espresso reports transient focus loss during IME transitions.
 */
fun ComposeTestRule.safeCloseKeyboard(scenario: ActivityScenario<MainActivity>?) {
    scenario?.onActivity { activity ->
        val decor = activity.window.decorView
        if (ViewCompat.getRootWindowInsets(decor)
                ?.isVisible(WindowInsetsCompat.Type.ime()) == true
        ) {
            val imm = activity.getSystemService(Context.INPUT_METHOD_SERVICE)
                    as? InputMethodManager
            imm?.hideSoftInputFromWindow(
                (activity.currentFocus ?: decor).windowToken,
                0
            )
        }
    }
    waitForIdle()
    try {
        Espresso.closeSoftKeyboard()
    } catch (_: Throwable) {
        // ColorOS/Android 16 sometimes reports has-window-focus=false during IME transitions.
    }
}

fun ComposeTestRule.scrollToTextInMainList(
    text: String,
    substring: Boolean = false,
    ignoreCase: Boolean = true
) {
    val verticalScrollable = hasScrollAction() and
            SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange)
    val matcher = hasText(text, substring = substring, ignoreCase = ignoreCase)
    if (onAllNodes(matcher).fetchSemanticsNodes().isEmpty()) {
        val scrollables = onAllNodes(verticalScrollable)
        if (scrollables.fetchSemanticsNodes().isNotEmpty()) {
            try {
                scrollables.onFirst().performScrollToNode(matcher)
            } catch (_: Throwable) {
                repeat(6) {
                    if (onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty()) return
                    scrollables.onFirst().performTouchInput { swipeUp() }
                    waitForIdle()
                }
            }
        }
    }
    waitForText(text, substring = substring, ignoreCase = ignoreCase)
    try {
        onAllNodes(matcher).onFirst().performScrollTo()
    } catch (_: Throwable) {
        // Already visible inside LazyColumn / scroll container
    }
}

fun ComposeTestRule.openSettingsDestination(
    rowTitle: String,
    expectedScreenTitle: String
) {
    onNodeWithText("Settings").performClick()
    waitForText("DISPLAY & REGIONAL", ignoreCase = true)
    scrollToTextInMainList(rowTitle)
    onNodeWithText(rowTitle).performClick()
    waitForText(expectedScreenTitle)
}
