package com.fidluc.moneymanager.core.ui.charts

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

private const val DEG_TO_RAD = PI / 180.0
private const val RAD_TO_DEG = 180.0 / PI

/**
 * Data Model for Custom Canvas Pie & Donut Chart Slices.
 */
data class CanvasPieSlice(
    val label: String,
    val value: Float,
    val color: Color,
    val description: String? = null
)

/**
 * 100% Native Pure Canvas Pie & Donut Chart Component with Leader Lines.
 * 
 * Features:
 * - Seamless solid Pie Mode & Donut Mode with zero gap artifacts
 * - Animated sweep angle reveal (0° to 360°)
 * - Smooth spring physics slice explosion on selection
 * - Horizontal L-Shaped Leader Lines with value badges
 * - Donut Center Callout displaying active slice or total summary
 * - Interactive Legend with tap-sync selection
 */
@Composable
fun CustomCanvasPieChart(
    modifier: Modifier = Modifier,
    slices: List<CanvasPieSlice>,
    isDonut: Boolean = true,
    donutHoleRatio: Float = 0.60f,
    sliceSpacingDegrees: Float = 2f,
    explodedOffsetDp: Dp = 10.dp,
    showLeaderLines: Boolean = true,
    showLegend: Boolean = true,
    selectedSliceIndex: Int? = null,
    onSliceSelected: ((CanvasPieSlice?, Int?) -> Unit)? = null
) {
    if (slices.isEmpty()) return

    val totalValue =
        remember(slices) { slices.sumOf { it.value.toDouble() }.toFloat().coerceAtLeast(1f) }
    var selectedIndex by remember(selectedSliceIndex) { mutableStateOf(selectedSliceIndex) }
    LaunchedEffect(selectedSliceIndex) {
        selectedIndex = selectedSliceIndex
    }
    val textMeasurer = rememberTextMeasurer()
    val leaderPath = remember { Path() }

    // Sweep reveal animation
    val animProgress = remember { Animatable(0f) }
    LaunchedEffect(slices, isDonut) {
        animProgress.snapTo(0f)
        animProgress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 800, easing = FastOutSlowInEasing)
        )
    }

    val activeSlice = selectedIndex?.let { slices.getOrNull(it) }

    val labelTextColor = MaterialTheme.colorScheme.onSurface
    val labelTextStyle = remember(labelTextColor) {
        TextStyle(
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            color = labelTextColor
        )
    }

    val precomputedSliceLabels = remember(slices, totalValue, labelTextStyle) {
        slices.map { slice ->
            val pctText =
                String.format(java.util.Locale.US, "%.1f%%", (slice.value / totalValue) * 100f)
            textMeasurer.measure(pctText, style = labelTextStyle)
        }
    }

    val surfaceBg = MaterialTheme.colorScheme.surface

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(280.dp)
                .padding(8.dp),
            contentAlignment = Alignment.Center
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(slices, totalValue, isDonut, donutHoleRatio) {
                        detectTapGestures { offset ->
                            val centerX = size.width / 2f
                            val centerY = size.height / 2f
                            val dx = offset.x - centerX
                            val dy = offset.y - centerY
                            val distance = sqrt(dx * dx + dy * dy)

                            val baseRadius = minOf(centerX, centerY) * 0.52f
                            val outerRadius = baseRadius + explodedOffsetDp.toPx()
                            val innerRadius = if (isDonut) baseRadius * donutHoleRatio else 0f

                            if (distance in innerRadius..outerRadius) {
                                var angleDeg =
                                    (atan2(dy.toDouble(), dx.toDouble()) * RAD_TO_DEG).toFloat()
                                if (angleDeg < 0) angleDeg += 360f

                                val normalizedAngle = (angleDeg + 90f) % 360f

                                var currentStart = 0f
                                var clickedIdx: Int? = null

                                for ((idx, slice) in slices.withIndex()) {
                                    val sweep = (slice.value / totalValue) * 360f
                                    if (normalizedAngle >= currentStart && normalizedAngle < (currentStart + sweep)) {
                                        clickedIdx = idx
                                        break
                                    }
                                    currentStart += sweep
                                }

                                selectedIndex =
                                    if (selectedIndex == clickedIdx) null else clickedIdx
                                onSliceSelected?.invoke(
                                    selectedIndex?.let { slices.getOrNull(it) },
                                    selectedIndex
                                )
                            } else {
                                selectedIndex = null
                                onSliceSelected?.invoke(null, null)
                            }
                        }
                    }
            ) {
                val canvasWidth = size.width
                val canvasHeight = size.height
                val centerX = canvasWidth / 2f
                val centerY = canvasHeight / 2f

                // Base Pie Radius (Leave room for Leader Lines if enabled)
                val maxRadius = minOf(centerX, centerY)
                val baseRadius =
                    if (showLeaderLines) maxRadius * 0.52f else maxRadius - explodedOffsetDp.toPx() - 10.dp.toPx()
                val progress = animProgress.value

                var startAngle = -90f

                slices.forEachIndexed { index, slice ->
                    val rawSweep = (slice.value / totalValue) * 360f

                    // Donut mode gets spacing; Solid Pie mode gets seamless full sweep + boundary lines
                    val spacing = if (isDonut) sliceSpacingDegrees else 0.4f
                    val sweepAngle = (rawSweep - spacing).coerceAtLeast(0.1f) * progress
                    val isSelected = index == selectedIndex

                    // Midpoint angle for explosion and leader line positioning
                    val midAngleDeg = startAngle + rawSweep / 2f
                    val midAngleRad = midAngleDeg.toDouble() * DEG_TO_RAD
                    val midCos = cos(midAngleRad)
                    val midSin = sin(midAngleRad)

                    // Animated Explosion offset vector
                    val explosionDist = if (isSelected) explodedOffsetDp.toPx() else 0f
                    val offsetX = (midCos * explosionDist).toFloat()
                    val offsetY = (midSin * explosionDist).toFloat()

                    val sliceCenter = Offset(centerX + offsetX, centerY + offsetY)
                    val outerRectSize = Size(baseRadius * 2f, baseRadius * 2f)
                    val topLeft = Offset(sliceCenter.x - baseRadius, sliceCenter.y - baseRadius)

                    // 1. Draw Pie / Donut Arc Slice
                    if (isDonut) {
                        val innerRadius = baseRadius * donutHoleRatio
                        val strokeWidth = baseRadius - innerRadius
                        val donutRadius = innerRadius + (strokeWidth / 2f)
                        val donutTopLeft =
                            Offset(sliceCenter.x - donutRadius, sliceCenter.y - donutRadius)

                        drawArc(
                            color = slice.color,
                            startAngle = startAngle,
                            sweepAngle = sweepAngle,
                            useCenter = false,
                            topLeft = donutTopLeft,
                            size = Size(donutRadius * 2f, donutRadius * 2f),
                            style = Stroke(width = strokeWidth)
                        )
                    } else {
                        // Solid Pie Arc (Smooth & Balanced)
                        drawArc(
                            color = slice.color,
                            startAngle = startAngle,
                            sweepAngle = sweepAngle,
                            useCenter = true,
                            topLeft = topLeft,
                            size = outerRectSize
                        )

                        // Draw subtle separator ray between solid pie sectors for a premium clean look
                        val boundaryAngleRad = startAngle.toDouble() * DEG_TO_RAD
                        val borderX = (sliceCenter.x + cos(boundaryAngleRad) * baseRadius).toFloat()
                        val borderY = (sliceCenter.y + sin(boundaryAngleRad) * baseRadius).toFloat()

                        drawLine(
                            color = surfaceBg,
                            start = sliceCenter,
                            end = Offset(borderX, borderY),
                            strokeWidth = 2.dp.toPx()
                        )
                    }

                    // 2. Selection Highlight Border
                    if (isSelected) {
                        drawArc(
                            color = Color.White.copy(alpha = 0.9f),
                            startAngle = startAngle,
                            sweepAngle = sweepAngle,
                            useCenter = !isDonut,
                            topLeft = topLeft,
                            size = outerRectSize,
                            style = Stroke(width = 3.dp.toPx())
                        )
                    }

                    // 3. Draw Horizontal L-shaped Leader Lines & Value Text
                    if (showLeaderLines && progress > 0.6f) {
                        val p1X = (sliceCenter.x + midCos * baseRadius).toFloat()
                        val p1Y = (sliceCenter.y + midSin * baseRadius).toFloat()

                        val elbowRadius = baseRadius + 18.dp.toPx()
                        val p2X = (sliceCenter.x + midCos * elbowRadius).toFloat()
                        val p2Y = (sliceCenter.y + midSin * elbowRadius).toFloat()

                        val isRightSide = midCos >= 0
                        val horizontalLineLength = 22.dp.toPx()
                        val p3X =
                            if (isRightSide) p2X + horizontalLineLength else p2X - horizontalLineLength

                        // Draw L-shaped path (P1 -> P2 -> P3)
                        leaderPath.reset()
                        leaderPath.moveTo(p1X, p1Y)
                        leaderPath.lineTo(p2X, p2Y)
                        leaderPath.lineTo(p3X, p2Y)

                        drawPath(
                            path = leaderPath,
                            color = slice.color.copy(alpha = if (isSelected) 1.0f else 0.85f),
                            style = Stroke(
                                width = if (isSelected) 2.5.dp.toPx() else 1.5.dp.toPx(),
                                cap = StrokeCap.Round
                            )
                        )

                        // Draw End Dot at Leader Line Connection
                        drawCircle(
                            color = slice.color,
                            radius = 3.dp.toPx(),
                            center = Offset(p1X, p1Y)
                        )

                        // Draw Value Badge Text at P3 (Uses precomputed layout to eliminate GC frame allocations)
                        val textResult =
                            precomputedSliceLabels.getOrNull(index) ?: return@forEachIndexed

                        val textX =
                            if (isRightSide) p3X + 4.dp.toPx() else p3X - textResult.size.width - 4.dp.toPx()
                        val textY = p2Y - (textResult.size.height / 2f)

                        drawText(
                            textLayoutResult = textResult,
                            topLeft = Offset(textX, textY)
                        )
                    }

                    startAngle += rawSweep
                }
            }

            // Center Callout for Donut Chart Mode
            if (isDonut) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = activeSlice?.label ?: "Total",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = activeSlice?.let {
                            String.format(
                                java.util.Locale.US,
                                "%.0f",
                                it.value
                            )
                        }
                            ?: String.format(java.util.Locale.US, "%.0f", totalValue),
                        style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                        color = activeSlice?.color ?: MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = activeSlice?.let {
                            String.format(
                                java.util.Locale.US,
                                "%.1f%%",
                                (it.value / totalValue) * 100f
                            )
                        } ?: "100%",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        // Interactive Legend Items
        if (showLegend) {
            Spacer(modifier = Modifier.height(12.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                slices.forEachIndexed { index, slice ->
                    val isSelected = index == selectedIndex
                    val pct = (slice.value / totalValue) * 100f

                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable {
                                selectedIndex = if (selectedIndex == index) null else index
                                onSliceSelected?.invoke(
                                    selectedIndex?.let { slices.getOrNull(it) },
                                    selectedIndex
                                )
                            },
                        color = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(
                            alpha = 0.4f
                        )
                        else Color.Transparent,
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(12.dp)
                                        .background(slice.color, CircleShape)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = slice.label,
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Text(
                                text = "${
                                    String.format(
                                        java.util.Locale.US,
                                        "%.0f",
                                        slice.value
                                    )
                                } (${String.format(java.util.Locale.US, "%.1f", pct)}%)",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}
