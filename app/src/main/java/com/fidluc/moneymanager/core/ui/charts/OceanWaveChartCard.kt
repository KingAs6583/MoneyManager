package com.fidluc.moneymanager.core.ui.charts

import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.core.utils.formatFixed
import kotlin.math.abs
import kotlin.math.round
import kotlin.math.roundToInt

data class WavePoint(val label: String, val value: Float)

private fun formatCompactScaledUnit(value: Double, suffix: String): String {
    val scaled = round(abs(value) * 10.0).toLong()
    val isNegative = value < 0.0 && scaled > 0L
    val whole = scaled / 10L
    val frac = scaled % 10L
    return buildString(12) {
        if (isNegative) append('-')
        append(whole)
        if (frac != 0L) {
            append('.')
            append(frac)
        }
        append(suffix)
    }
}

private fun formatCompactChartNumber(number: Double): String {
    val absNum = abs(number)
    return when {
        absNum >= 1_000_000_000 -> formatCompactScaledUnit(number / 1_000_000_000.0, "B")
        absNum >= 1_000_000 -> formatCompactScaledUnit(number / 1_000_000.0, "M")
        absNum >= 1_000 -> formatCompactScaledUnit(number / 1_000.0, "K")
        else -> formatFixed(number, 0)
    }
}

/**
 * Highly Configurable, Performance-Effective, Memory-Safe Ocean Wave Area Trend Chart.
 * Upstream dependencies: Pure Jetpack Compose Canvas & Gestures (zero external overhead).
 * Features:
 * - Vertical Y-Axis line with left-aligned value labels (0, 5K, 10K)
 * - Clear vertical gap between chart baseline and X-axis labels
 * - Compact K/M/B number formatting on touch scrub badge & Y-axis
 * - Smooth continuous bezier curve interpolation for a fluid moving dot during touch drag.
 */
@Composable
fun OceanWaveChartCard(
    modifier: Modifier = Modifier,
    title: String = "Ocean Wave Trend",
    subtitle: String = "Drag across wave to scrub live metrics",
    points: List<WavePoint> = listOf(
        WavePoint("Mon", 2400f),
        WavePoint("Tue", 5800f),
        WavePoint("Wed", 4200f),
        WavePoint("Thu", 8800f),
        WavePoint("Fri", 6500f),
        WavePoint("Sat", 9500f),
        WavePoint("Sun", 7800f),
    ),
    primaryWaveColor: Color = MaterialTheme.colorScheme.primary,
    secondaryWaveColor: Color = MaterialTheme.colorScheme.secondary,
    backgroundColor: Color = MaterialTheme.colorScheme.surface,
    chartHeight: Dp = 200.dp,
    unitSuffix: String? = null,
    showGridlines: Boolean = true,
    initialSelectedIndex: Int? = points.lastIndex,
    onPointSelected: ((WavePoint) -> Unit)? = null,
) {
    if (points.isEmpty()) return

    val resolvedUnit = unitSuffix ?: LocalFinancialPrivacyFormatter.current.currencySymbol
    val textMeasurer = rememberTextMeasurer()
    val strokePath = remember { Path() }
    val fillPath = remember { Path() }
    val coordsX = remember(points.size) { FloatArray(points.size) }
    val coordsY = remember(points.size) { FloatArray(points.size) }

    // Normalized touch drag X position (0f .. 1f)
    var dragProgress by remember(points) {
        val defaultProgress = if (initialSelectedIndex != null && points.isNotEmpty()) {
            (initialSelectedIndex.coerceIn(0, points.lastIndex) / (points.size - 1).coerceAtLeast(1)
                .toFloat())
        } else 1f
        mutableFloatStateOf(defaultProgress)
    }

    // Nearest point index derived from touch drag position
    val selectedIndex = remember(dragProgress, points) {
        (dragProgress * (points.size - 1)).roundToInt().coerceIn(0, points.lastIndex)
    }

    val activePoint = points.getOrNull(selectedIndex) ?: points.last()

    // Trigger selection callback on change
    LaunchedEffect(activePoint) {
        onPointSelected?.invoke(activePoint)
    }

    // Pulse animation for active touch scrub moving dot
    val infiniteTransition = rememberInfiniteTransition(label = "ScrubPulse")
    val pulseRadius by infiniteTransition.animateFloat(
        initialValue = 8f,
        targetValue = 18f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = LinearOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "PulseRadius",
    )

    val axisLineColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
    val axisLabelColor = MaterialTheme.colorScheme.onSurfaceVariant
    val gridlineColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.15f)
    val tooltipBgColor = MaterialTheme.colorScheme.surfaceVariant
    val tooltipTextColor = MaterialTheme.colorScheme.onSurfaceVariant
    val dotInnerColor = MaterialTheme.colorScheme.surface

    val verticalFillColors = remember(primaryWaveColor, secondaryWaveColor) {
        listOf(
            primaryWaveColor.copy(alpha = 0.35f),
            secondaryWaveColor.copy(alpha = 0.12f),
            Color.Transparent,
        )
    }
    val horizontalStrokeColors = remember(primaryWaveColor, secondaryWaveColor) {
        listOf(primaryWaveColor, secondaryWaveColor)
    }
    val horizontalStrokeBrush = remember(horizontalStrokeColors) {
        Brush.horizontalGradient(colors = horizontalStrokeColors)
    }
    val verticalFillBrushCache = remember(verticalFillColors) {
        object {
            var startY: Float = Float.NaN
            var endY: Float = Float.NaN
            var brush: Brush? = null
            fun get(top: Float, bottom: Float): Brush {
                val existing = brush
                if (existing != null && startY == top && endY == bottom) return existing
                return Brush.verticalGradient(
                    colors = verticalFillColors,
                    startY = top,
                    endY = bottom,
                ).also {
                    startY = top
                    endY = bottom
                    brush = it
                }
            }
        }
    }
    val yAxisLabelStyle = remember(axisLabelColor) {
        TextStyle(
            color = axisLabelColor,
            fontSize = 9.sp,
            fontWeight = FontWeight.Medium
        )
    }
    val xAxisLabelStyle = remember(axisLabelColor) {
        TextStyle(
            color = axisLabelColor.copy(alpha = 0.7f),
            fontSize = 10.sp,
            fontWeight = FontWeight.Normal
        )
    }
    val activeXAxisLabelStyle = remember(primaryWaveColor) {
        TextStyle(
            color = primaryWaveColor,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold
        )
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = backgroundColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
        ) {
            // Header Row: Title & Active Metric Callout with K/M formatting
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                val formattedActiveValue = formatCompactChartNumber(activePoint.value.toDouble())
                val displayCallout = formatWithUnit(formattedActiveValue, resolvedUnit)

                Surface(
                    color = primaryWaveColor.copy(alpha = 0.18f),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text(
                        text = "${activePoint.label}: $displayCallout",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = primaryWaveColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    )
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Wave Canvas Renderer with Y-Axis Values, Vico-Style Floating Marker Pill, & Fluid Scrubbing
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(chartHeight)
                    .pointerInput(points) {
                        detectDragGestures(
                            onDragStart = { offset ->
                                val leftOffset = 48.dp.toPx()
                                val rightOffset = 20.dp.toPx()
                                val availW =
                                    (size.width - leftOffset - rightOffset).coerceAtLeast(1f)
                                dragProgress = ((offset.x - leftOffset) / availW).coerceIn(0f, 1f)
                            },
                            onDrag = { change, _ ->
                                val leftOffset = 48.dp.toPx()
                                val rightOffset = 20.dp.toPx()
                                val availW =
                                    (size.width - leftOffset - rightOffset).coerceAtLeast(1f)
                                dragProgress =
                                    ((change.position.x - leftOffset) / availW).coerceIn(0f, 1f)
                            },
                        )
                    }
                    .pointerInput(points) {
                        detectTapGestures { offset ->
                            val leftOffset = 48.dp.toPx()
                            val rightOffset = 20.dp.toPx()
                            val availW = (size.width - leftOffset - rightOffset).coerceAtLeast(1f)
                            dragProgress = ((offset.x - leftOffset) / availW).coerceIn(0f, 1f)
                        }
                    },
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val totalW = size.width
                    val totalH = size.height
                    val leftPadding = 48.dp.toPx()
                    val rightPadding = 20.dp.toPx()
                    val topPadding = 24.dp.toPx()
                    val bottomPadding = 26.dp.toPx()
                    val chartW = totalW - leftPadding - rightPadding

                    if (chartW <= 0f || totalH <= 0f || points.size < 2) return@Canvas

                    val usableHeight = totalH - bottomPadding
                    val usableSpanY = (usableHeight - topPadding).coerceAtLeast(1f)
                    val maxVal = points.maxOf { it.value }.coerceAtLeast(1f)
                    val stepX = chartW / (points.size - 1)

                    // Compute Point Coordinates into unboxed primitive FloatArray (Zero GC nursery allocations)
                    val count = points.size
                    for (i in 0 until count) {
                        coordsX[i] = leftPadding + (i * stepX)
                        coordsY[i] =
                            usableHeight - ((points[i].value / maxVal) * (usableSpanY * 0.82f))
                    }

                    // Build Smooth Cubic Bezier Path
                    strokePath.reset()
                    strokePath.moveTo(coordsX[0], coordsY[0])
                    for (i in 0 until count - 1) {
                        val p1X = coordsX[i]
                        val p1Y = coordsY[i]
                        val p2X = coordsX[i + 1]
                        val p2Y = coordsY[i + 1]
                        val controlX = p1X + (p2X - p1X) / 2f
                        strokePath.cubicTo(controlX, p1Y, controlX, p2Y, p2X, p2Y)
                    }

                    // Build Gradient Area Fill Path (Strictly bounded by points)
                    fillPath.reset()
                    fillPath.addPath(strokePath)
                    fillPath.lineTo(coordsX[count - 1], usableHeight)
                    fillPath.lineTo(coordsX[0], usableHeight)
                    fillPath.close()

                    // 1. Draw Vertical Y-Axis Line
                    drawLine(
                        color = axisLineColor,
                        start = Offset(leftPadding, topPadding / 2f),
                        end = Offset(leftPadding, usableHeight),
                        strokeWidth = 1.dp.toPx(),
                    )

                    // Draw Horizontal Baseline (X-Axis)
                    drawLine(
                        color = axisLineColor,
                        start = Offset(leftPadding, usableHeight),
                        end = Offset(totalW - rightPadding, usableHeight),
                        strokeWidth = 1.dp.toPx(),
                    )

                    // 2. Draw Horizontal Gridlines & Left-Aligned Y-Axis Reference Values
                    if (showGridlines) {
                        val gridSteps = 3
                        for (i in 0..gridSteps) {
                            val ratio = i / gridSteps.toFloat()
                            val gy = usableHeight - (ratio * (usableSpanY * 0.82f))
                            val tickVal = (maxVal * ratio).toDouble()
                            val formattedTick = formatCompactChartNumber(tickVal)

                            // Horizontal Gridline
                            drawLine(
                                color = gridlineColor,
                                start = Offset(leftPadding, gy),
                                end = Offset(totalW - rightPadding, gy),
                                strokeWidth = 1.dp.toPx(),
                            )

                            // Left-aligned Y-Axis Value Label
                            val textLayoutResult = textMeasurer.measure(
                                text = formatWithUnit(formattedTick, resolvedUnit),
                                style = yAxisLabelStyle
                            )
                            drawText(
                                textLayoutResult = textLayoutResult,
                                topLeft = Offset(
                                    4.dp.toPx(),
                                    gy - (textLayoutResult.size.height / 2f)
                                )
                            )
                        }
                    }

                    // 3. Draw Vertical Gradient Fill
                    drawPath(
                        path = fillPath,
                        brush = verticalFillBrushCache.get(topPadding, usableHeight),
                    )

                    // 4. Draw Wave Stroke
                    drawPath(
                        path = strokePath,
                        brush = horizontalStrokeBrush,
                        style = Stroke(width = 3.dp.toPx()),
                    )

                    // 5. Draw Synchronized X-Axis Labels directly aligned with coords[i].x
                    points.forEachIndexed { idx, pt ->
                        val isSelected = selectedIndex == idx
                        val textLayout = textMeasurer.measure(
                            text = pt.label,
                            style = if (isSelected) activeXAxisLabelStyle else xAxisLabelStyle
                        )
                        val lx = coordsX[idx] - (textLayout.size.width / 2f)
                        val ly = usableHeight + 6.dp.toPx()
                        drawText(
                            textLayoutResult = textLayout,
                            topLeft = Offset(lx, ly)
                        )
                    }

                    // 6. Calculate Smooth Moving Dot Position (X, Y) along the Cubic Bezier Curve
                    val currentX = (leftPadding + (dragProgress * chartW)).coerceIn(
                        leftPadding,
                        coordsX[count - 1]
                    )
                    val segIndex = ((currentX - leftPadding) / stepX).toInt().coerceIn(0, count - 2)
                    val segP1X = coordsX[segIndex]
                    val segP1Y = coordsY[segIndex]
                    val segP2Y = coordsY[segIndex + 1]
                    val t = ((currentX - segP1X) / stepX).coerceIn(0f, 1f)

                    // Smooth Cubic Hermite / Bezier Y Interpolation matching control points
                    val smoothY =
                        (1f - t) * (1f - t) * (1f + 2f * t) * segP1Y + t * t * (3f - 2f * t) * segP2Y
                    val movingDotCenter = Offset(currentX, smoothY)

                    // Draw Vertical Guideline at moving dot X
                    drawLine(
                        color = primaryWaveColor.copy(alpha = 0.45f),
                        start = Offset(currentX, topPadding / 2f),
                        end = Offset(currentX, usableHeight),
                        strokeWidth = 1.dp.toPx(),
                    )

                    // Draw Pulse Outer Glow Ring around moving dot
                    drawCircle(
                        color = primaryWaveColor.copy(alpha = 0.20f),
                        radius = pulseRadius.dp.toPx(),
                        center = movingDotCenter,
                    )

                    // Draw Inner Solid Moving Dot
                    drawCircle(
                        color = dotInnerColor,
                        radius = 5.dp.toPx(),
                        center = movingDotCenter,
                    )
                    drawCircle(
                        color = primaryWaveColor,
                        radius = 3.5.dp.toPx(),
                        center = movingDotCenter,
                    )

                    // 7. Draw Vico-Style Floating Marker Pill Tooltip directly above the moving dot
                    val activeValFormatted = formatCompactChartNumber(activePoint.value.toDouble())
                    val displayCallout = formatWithUnit(activeValFormatted, resolvedUnit)
                    val pillText = "${activePoint.label}: $displayCallout"
                    val pillTextLayout = textMeasurer.measure(
                        text = pillText,
                        style = TextStyle(
                            color = tooltipTextColor,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    )
                    val pillPadH = 8.dp.toPx()
                    val pillPadV = 4.dp.toPx()
                    val pillW = pillTextLayout.size.width + pillPadH * 2f
                    val pillH = pillTextLayout.size.height + pillPadV * 2f

                    val rawPillX = currentX - (pillW / 2f)
                    val clampedPillX = rawPillX.coerceIn(
                        leftPadding,
                        (totalW - rightPadding - pillW).coerceAtLeast(leftPadding)
                    )
                    val pillY = (smoothY - pillH - 12.dp.toPx()).coerceAtLeast(2.dp.toPx())

                    // Pill container background
                    drawRoundRect(
                        color = tooltipBgColor,
                        topLeft = Offset(clampedPillX, pillY),
                        size = Size(pillW, pillH),
                        cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                    )
                    // Pill container border
                    drawRoundRect(
                        brush = horizontalStrokeBrush,
                        topLeft = Offset(clampedPillX, pillY),
                        size = Size(pillW, pillH),
                        cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx()),
                        style = Stroke(width = 1.dp.toPx())
                    )
                    // Pill text
                    drawText(
                        textLayoutResult = pillTextLayout,
                        topLeft = Offset(clampedPillX + pillPadH, pillY + pillPadV)
                    )
                }
            }
        }
    }
}

private fun formatWithUnit(value: String, unit: String): String {
    return if (unit in listOf("₹", "$", "€", "£", "¥", "₩", "₽", "฿", "₫")) {
        "$unit$value"
    } else {
        "$value $unit".trim()
    }
}
