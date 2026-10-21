package com.fidluc.moneymanager.core.utils

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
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
fun Modifier.safeSystemBarsPadding(): Modifier = this.statusBarsPadding().navigationBarsPadding()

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
