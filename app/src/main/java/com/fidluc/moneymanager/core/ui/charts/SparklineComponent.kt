package com.fidluc.moneymanager.core.ui.charts

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.fidluc.moneymanager.ui.theme.financialColors

/**
 * Highly Customizable, Reusable, High-Performance Canvas Sparkline Component.
 * 
 * Supports smooth cubic bezier splines, vertical gradient area fills, trend-based color autoconfig,
 * end-point pulse indicators, and interactive touch scrubbing callbacks.
 */
@Composable
fun SparklineComponent(
    data: List<Float>,
    modifier: Modifier = Modifier,
    lineColor: Color = MaterialTheme.colorScheme.primary,
    strokeWidth: Dp = 2.5.dp,
    showGradientFill: Boolean = true,
    showEndDot: Boolean = true,
    isCurved: Boolean = true,
    autoTrendColor: Boolean = false,
    positiveColor: Color = MaterialTheme.financialColors.income,
    negativeColor: Color = MaterialTheme.financialColors.expense,
    onScrubValueChange: ((Float?, Int?) -> Unit)? = null
) {
    if (data.isEmpty()) return

    // Auto-calculate trend color if enabled
    val effectiveColor = remember(data, autoTrendColor, lineColor) {
        if (autoTrendColor && data.size >= 2) {
            if (data.last() >= data.first()) positiveColor else negativeColor
        } else {
            lineColor
        }
    }

    // Animation progress for smooth load-in
    val animationProgress = remember { Animatable(0f) }
    LaunchedEffect(data) {
        animationProgress.snapTo(0f)
        animationProgress.animateTo(1f, animationSpec = tween(durationMillis = 600))
    }

    var selectedIndex by remember { mutableStateOf<Int?>(null) }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
            .pointerInput(data, onScrubValueChange) {
                if (onScrubValueChange == null) return@pointerInput
                detectDragGestures(
                    onDragStart = { offset ->
                        val step = size.width / (data.size - 1).coerceAtLeast(1)
                        val idx = (offset.x / step).toInt().coerceIn(0, data.size - 1)
                        selectedIndex = idx
                        onScrubValueChange(data[idx], idx)
                    },
                    onDragEnd = {
                        selectedIndex = null
                        onScrubValueChange(null, null)
                    },
                    onDragCancel = {
                        selectedIndex = null
                        onScrubValueChange(null, null)
                    },
                    onDrag = { change, _ ->
                        val step = size.width / (data.size - 1).coerceAtLeast(1)
                        val idx = (change.position.x / step).toInt().coerceIn(0, data.size - 1)
                        selectedIndex = idx
                        onScrubValueChange(data[idx], idx)
                    }
                )
            }
            .pointerInput(data, onScrubValueChange) {
                if (onScrubValueChange == null) return@pointerInput
                detectTapGestures(
                    onTap = { offset ->
                        val step = size.width / (data.size - 1).coerceAtLeast(1)
                        val idx = (offset.x / step).toInt().coerceIn(0, data.size - 1)
                        selectedIndex = idx
                        onScrubValueChange(data[idx], idx)
                    }
                )
            }
    ) {
        val width = size.width
        val height = size.height
        val progress = animationProgress.value

        if (width <= 0f || height <= 0f) return@Canvas

        val minVal = data.minOrNull() ?: 0f
        val maxVal = data.maxOrNull() ?: 1f
        val range = (maxVal - minVal).let { if (it == 0f) 1f else it }
        val padding = strokeWidth.toPx() * 2f
        val drawableHeight = height - (padding * 2f)

        val stepX = width / (data.size - 1).coerceAtLeast(1)

        val points = data.mapIndexed { index, value ->
            val x = index * stepX
            val normalizedY = (value - minVal) / range
            val y = height - padding - (normalizedY * drawableHeight * progress)
            Offset(x, y)
        }

        if (points.isEmpty()) return@Canvas

        // Build Sparkline Path
        val strokePath = Path().apply {
            moveTo(points.first().x, points.first().y)
            if (isCurved && points.size > 2) {
                for (i in 0 until points.size - 1) {
                    val p1 = points[i]
                    val p2 = points[i + 1]
                    val controlX1 = p1.x + (p2.x - p1.x) / 2f
                    val controlY1 = p1.y
                    val controlX2 = p1.x + (p2.x - p1.x) / 2f
                    val controlY2 = p2.y
                    cubicTo(controlX1, controlY1, controlX2, controlY2, p2.x, p2.y)
                }
            } else {
                for (i in 1 until points.size) {
                    lineTo(points[i].x, points[i].y)
                }
            }
        }

        // Draw Gradient Area Fill below Sparkline
        if (showGradientFill) {
            val fillPath = Path().apply {
                addPath(strokePath)
                lineTo(width, height)
                lineTo(0f, height)
                close()
            }
            drawPath(
                path = fillPath,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        effectiveColor.copy(alpha = 0.35f),
                        effectiveColor.copy(alpha = 0.05f),
                        Color.Transparent
                    ),
                    startY = 0f,
                    endY = height
                )
            )
        }

        // Draw Sparkline Stroke
        drawPath(
            path = strokePath,
            color = effectiveColor,
            style = Stroke(width = strokeWidth.toPx())
        )

        // Draw End Point Indicator Dot or Touch Scrub Dot
        val targetDotIndex = selectedIndex ?: (points.size - 1)
        if (showEndDot && targetDotIndex in points.indices) {
            val endPoint = points[targetDotIndex]
            
            // Outer subtle halo
            drawCircle(
                color = effectiveColor.copy(alpha = 0.25f),
                radius = (strokeWidth.toPx() * 2.8f),
                center = endPoint
            )
            // Solid center dot
            drawCircle(
                color = effectiveColor,
                radius = (strokeWidth.toPx() * 1.5f),
                center = endPoint
            )
        }
    }
}
