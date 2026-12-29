package com.fidluc.moneymanager.uitest

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode

/**
 * Shared Compose UI test helper for opening a bottom-sheet selector, optionally scrolling
 * long modal lists to [optionText], clicking it, and waiting for sheet dismissal.
 */
fun ComposeTestRule.selectFromBottomSheet(
    triggerText: String,
    optionText: String,
    substringTrigger: Boolean = false,
    substringOption: Boolean = true,
    requireClickAction: Boolean = true,
    waitForDismiss: Boolean = true
) {
    onNodeWithText(triggerText, substring = substringTrigger).performScrollTo().performClick()
    waitUntil(10_000L) {
        onAllNodes(isDialog()).fetchSemanticsNodes().isNotEmpty()
    }
    waitForIdle()
    val optionMatcher = if (requireClickAction) {
        hasClickAction() and hasText(optionText, substring = substringOption) and hasAnyAncestor(
            isDialog()
        )
    } else {
        hasText(optionText, substring = substringOption) and hasAnyAncestor(isDialog())
    }
    if (onAllNodes(optionMatcher).fetchSemanticsNodes().isEmpty()) {
        val verticalScrollable = hasScrollAction() and
                SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange)
        val dialogScrollables = onAllNodes(verticalScrollable and hasAnyAncestor(isDialog()))
        if (dialogScrollables.fetchSemanticsNodes().isNotEmpty()) {
            runCatching { dialogScrollables.onFirst().performScrollToNode(optionMatcher) }
        }
    }
    waitUntil(10_000L) {
        onAllNodes(optionMatcher).fetchSemanticsNodes().isNotEmpty()
    }
    waitForIdle()
    onAllNodes(optionMatcher).onFirst().performClick()
    if (waitForDismiss) {
        waitUntil(10_000L) {
            onAllNodes(isDialog()).fetchSemanticsNodes().isEmpty()
        }
    }
    waitForIdle()
}
