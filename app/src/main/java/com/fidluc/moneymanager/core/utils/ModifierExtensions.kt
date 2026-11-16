package com.fidluc.moneymanager.core.utils

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalLayoutDirection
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
 * Applies combined safe padding for both status bar and navigation bar.
 */
fun Modifier.safeSystemBarsPadding(): Modifier = this
    .statusBarsPadding()
    .navigationBarsPadding()

/**
 * Applies background color using centralized [MaterialTheme.colorScheme.background].
 */
fun Modifier.screenBackground(): Modifier = composed {
    this.background(MaterialTheme.colorScheme.background)
}

/**
 * Applies standardized screen content padding combining Scaffold [contentPadding] and
 * custom horizontal and vertical spacing.
 */
fun Modifier.screenPadding(
    contentPadding: PaddingValues,
    horizontal: Dp = 16.dp,
    topExtra: Dp = 8.dp,
    bottomExtra: Dp = 24.dp
): Modifier = composed {
    val layoutDirection = LocalLayoutDirection.current
    val startPadding = contentPadding.calculateStartPadding(layoutDirection) + horizontal
    val endPadding = contentPadding.calculateEndPadding(layoutDirection) + horizontal
    val topPadding = contentPadding.calculateTopPadding() + topExtra
    val bottomPadding = contentPadding.calculateBottomPadding() + bottomExtra

    this.padding(
        start = startPadding,
        top = topPadding,
        end = endPadding,
        bottom = bottomPadding
    )
}

/**
 * Applies standard card container background and border using centralized MaterialTheme colors.
 */
fun Modifier.cardContainer(
    shape: Shape = RoundedCornerShape(16.dp),
    borderAlpha: Float = 0.5f
): Modifier = composed {
    this
        .border(
            1.dp,
            MaterialTheme.colorScheme.outline.copy(alpha = borderAlpha),
            shape
        )
        .background(MaterialTheme.colorScheme.surface, shape)
}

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
 * Standard bottom spacer height for lists using an item-level trailing spacer instead of contentPadding.
 */
fun Modifier.fabSpacer(hasFab: Boolean = true): Modifier = composed {
    this.height(if (hasFab) 108.dp else 24.dp)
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
): Modifier = composed {
    val topOffset = if (hasTopHeader) (-20).dp else 0.dp
    val bottomClearance = if (hasFab) 88.dp else 16.dp
    this
        .fillMaxSize()
        .padding(horizontal = 24.dp)
        .padding(bottom = bottomClearance)
        .wrapContentSize(Alignment.Center)
        .offset(y = topOffset)
}

