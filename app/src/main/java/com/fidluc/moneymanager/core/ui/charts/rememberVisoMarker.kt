package com.fidluc.moneymanager.core.ui.charts

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.patrykandpatrick.vico.compose.cartesian.marker.CartesianMarker
import com.patrykandpatrick.vico.compose.cartesian.marker.CartesianMarkerController
import com.patrykandpatrick.vico.compose.cartesian.marker.DefaultCartesianMarker
import com.patrykandpatrick.vico.compose.cartesian.marker.rememberDefaultCartesianMarker
import com.patrykandpatrick.vico.compose.common.Fill
import com.patrykandpatrick.vico.compose.common.Insets
import com.patrykandpatrick.vico.compose.common.component.ShapeComponent
import com.patrykandpatrick.vico.compose.common.component.rememberLineComponent
import com.patrykandpatrick.vico.compose.common.component.rememberShapeComponent
import com.patrykandpatrick.vico.compose.common.component.rememberTextComponent

/**
 * Creates and remembers a styled CartesianMarker for tap/click value inspection on Viso Charts.
 * Includes a dynamic moving point indicator dot and vertical guideline when scrubbing across line/area charts.
 */
@Composable
fun rememberVisoMarker(
    valueFormatter: DefaultCartesianMarker.ValueFormatter = remember { DefaultCartesianMarker.ValueFormatter.default() },
    showIndicator: Boolean = true,
    showGuideline: Boolean = true,
): CartesianMarker {
    val labelBackground = rememberShapeComponent(
        fill = Fill(MaterialTheme.colorScheme.surfaceContainerHigh),
        shape = RoundedCornerShape(8.dp),
    )
    val label = rememberTextComponent(
        style = TextStyle(color = MaterialTheme.colorScheme.onSurface, fontSize = 12.sp),
        background = labelBackground,
        padding = Insets(horizontal = 10.dp, vertical = 6.dp),
    )
    val guideline = if (showGuideline) {
        rememberLineComponent(
            fill = Fill(MaterialTheme.colorScheme.outlineVariant),
            thickness = 1.dp,
        )
    } else null

    val indicator = if (showIndicator) {
        { color: Color -> ShapeComponent(fill = Fill(color), shape = CircleShape) }
    } else null

    return rememberDefaultCartesianMarker(
        label = label,
        valueFormatter = valueFormatter,
        indicator = indicator,
        indicatorSize = 12.dp,
        guideline = guideline,
    )
}

/**
 * Convenience helper for tap-to-toggle marker controller.
 */
@Composable
fun rememberVisoMarkerController(): CartesianMarkerController {
    return CartesianMarkerController.rememberToggleOnTap()
}
