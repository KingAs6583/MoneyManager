package com.fidluc.moneymanager.core.utils

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Applies top padding matching the status bar height to prevent content overlap.
 */
fun Modifier.safeStatusBarPadding(): Modifier = this.statusBarsPadding()

/**
 * Applies bottom padding matching the navigation bar height to prevent content overlap.
 */
fun Modifier.safeNavigationBarsPadding(): Modifier = this.navigationBarsPadding()

/**
 * Standard content padding for LazyColumn / LazyRow across screens.
 * Ensures the last list item scrolls completely above any Floating Action Button and bottom nav bar,
 * leaving a clean margin below the last item.
 *
 * @param hasFab True if the screen hosts a Floating Action Button or Extended FAB.
 * @param horizontal Horizontal padding for list items (default 16.dp).
 * @param top Top padding for the first list item (default 6.dp).
 * @param extraBottom Additional bottom padding to append if required.
 */
fun screenListContentPadding(
    hasFab: Boolean = false,
    horizontal: Dp = 16.dp,
    top: Dp = 6.dp,
    extraBottom: Dp = 0.dp
): PaddingValues {
    val bottom = if (hasFab) 108.dp + extraBottom else 24.dp + extraBottom
    return PaddingValues(
        start = horizontal,
        top = top,
        end = horizontal,
        bottom = bottom
    )
}

/**
 * Balances and optically centers an empty state card in the available viewport.
 * Compensates for top headers/toolbars and reserves bottom clearance so empty state CTAs
 * never collide with bottom navigation or Floating Action Buttons.
 *
 * @param hasTopHeader True if a header, tab row, or filter strip sits above the empty state.
 * @param hasFab True if a Floating Action Button is displayed on screen.
 */
fun Modifier.emptyStateCentered(
    hasTopHeader: Boolean = true,
    hasFab: Boolean = false
): Modifier {
    val topOffset = if (hasTopHeader) (-20).dp else 0.dp
    val bottomClearance = if (hasFab) 88.dp else 16.dp
    return this
        .fillMaxSize()
        .padding(horizontal = 24.dp)
        .padding(bottom = bottomClearance)
        .wrapContentSize(Alignment.Center)
        .offset(y = topOffset)
}
