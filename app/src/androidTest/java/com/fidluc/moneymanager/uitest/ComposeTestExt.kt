package com.fidluc.moneymanager.uitest

import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput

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
        onAllNodes(hasText(text, substring = substring, ignoreCase = ignoreCase))
            .fetchSemanticsNodes().isNotEmpty()
    }
}

fun ComposeTestRule.waitForTag(
    tag: String,
    timeoutMillis: Long = 10_000L
) {
    waitUntil(timeoutMillis = timeoutMillis) {
        onAllNodes(hasTestTag(tag)).fetchSemanticsNodes().isNotEmpty()
    }
}

fun ComposeTestRule.waitForContentDescription(
    description: String,
    timeoutMillis: Long = 10_000L
) {
    waitUntil(timeoutMillis = timeoutMillis) {
        onAllNodes(hasContentDescription(description)).fetchSemanticsNodes().isNotEmpty()
    }
}

fun ComposeTestRule.scrollToAndReplaceText(labelText: String, value: String) {
    onNodeWithText(labelText)
        .performScrollTo()
        .performTextClearance()
    onNodeWithText(labelText)
        .performTextInput(value)
}
