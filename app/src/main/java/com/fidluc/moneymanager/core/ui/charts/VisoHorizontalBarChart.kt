package com.fidluc.moneymanager.core.ui.charts

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Single segment inside a horizontal row bar.
 */
data class HorizontalBarSegment(
    val label: String,
    val value: Float,
    val color: Color = Color.Unspecified,
)

/**
 * Data for a category row in a horizontal bar/column chart.
 */
data class HorizontalRowData(
    val categoryLabel: String,
    val segments: List<HorizontalBarSegment>,
)

/**
 * High-Performance, Interactive Horizontal Bar / Row Chart Component (Stacked or Grouped).
 * Renders horizontal stacked/grouped column bars with animated sweep fills,
 * outer rounded corner caps, interactive tap highlights, and value tooltips.
 */
@Composable
fun VisoHorizontalBarChart(
    modifier: Modifier = Modifier,
    rows: List<HorizontalRowData> = listOf(
        HorizontalRowData(
            categoryLabel = "Q1 Revenue",
            segments = listOf(
                HorizontalBarSegment("Direct", 45f, Color(0xFF10B981)),
                HorizontalBarSegment("Partner", 30f, Color(0xFF06B6D4)),
                HorizontalBarSegment("Online", 25f, Color(0xFF8B5CF6)),
            ),
        ),
        HorizontalRowData(
            categoryLabel = "Q2 Revenue",
            segments = listOf(
                HorizontalBarSegment("Direct", 55f, Color(0xFF10B981)),
                HorizontalBarSegment("Partner", 25f, Color(0xFF06B6D4)),
                HorizontalBarSegment("Online", 35f, Color(0xFF8B5CF6)),
            ),
        ),
        HorizontalRowData(
            categoryLabel = "Q3 Revenue",
            segments = listOf(
                HorizontalBarSegment("Direct", 35f, Color(0xFF10B981)),
                HorizontalBarSegment("Partner", 40f, Color(0xFF06B6D4)),
                HorizontalBarSegment("Online", 40f, Color(0xFF8B5CF6)),
            ),
        ),
    ),
    barHeight: Dp = 22.dp,
    rowSpacing: Dp = 16.dp,
    showValues: Boolean = true,
    onSegmentClick: ((rowIndex: Int, segmentIndex: Int, segment: HorizontalBarSegment) -> Unit)? = null,
) {
    if (rows.isEmpty()) return

    // Selected segment tracker: Pair(rowIndex, segmentIndex)
    var selectedSegment by remember { mutableStateOf<Pair<Int, Int>?>(Pair(0, 0)) }

    // Animated progress load-in (0f -> 1f)
    val animProgress = remember { Animatable(0f) }
    val segmentPath = remember { Path() }
    LaunchedEffect(rows) {
        animProgress.snapTo(0f)
        animProgress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 850, easing = FastOutSlowInEasing),
        )
    }

    val defaultPalette = listOf(
        MaterialTheme.colorScheme.primary,
        MaterialTheme.colorScheme.secondary,
        MaterialTheme.colorScheme.tertiary,
        MaterialTheme.colorScheme.error,
    )

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(rowSpacing),
        ) {
            // Render each Horizontal Category Row
            rows.forEachIndexed { rowIdx, rowData ->
                Column(modifier = Modifier.fillMaxWidth()) {
                    // Row Label & Selected Metric Header
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = rowData.categoryLabel,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )

                        if (showValues) {
                            val activeSeg = if (selectedSegment?.first == rowIdx) {
                                rowData.segments.getOrNull(selectedSegment?.second ?: 0)
                            } else null

                            if (activeSeg != null) {
                                Text(
                                    text = "${activeSeg.label}: ${activeSeg.value.toInt()}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (activeSeg.color != Color.Unspecified) activeSeg.color else MaterialTheme.colorScheme.primary,
                                )
                            } else {
                                val totalVal =
                                    rowData.segments.sumOf { it.value.toDouble() }.toFloat()
                                Text(
                                    text = "Total: ${totalVal.toInt()}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    // Horizontal Row Bar Canvas
                    val totalRowValue =
                        rowData.segments.sumOf { it.value.toDouble() }.toFloat().coerceAtLeast(1f)

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(barHeight)
                            .pointerInput(rowData) {
                                detectTapGestures { tap ->
                                    val barWidth = size.width.toFloat()
                                    val tapX = tap.x.coerceIn(0f, barWidth)
                                    val progress = tapX / barWidth

                                    var accum = 0f
                                    var clickedSegIdx = 0
                                    for (i in rowData.segments.indices) {
                                        val segRatio = rowData.segments[i].value / totalRowValue
                                        if (progress >= accum && progress <= accum + segRatio) {
                                            clickedSegIdx = i
                                            break
                                        }
                                        accum += segRatio
                                    }

                                    selectedSegment = Pair(rowIdx, clickedSegIdx)
                                    onSegmentClick?.invoke(
                                        rowIdx,
                                        clickedSegIdx,
                                        rowData.segments[clickedSegIdx]
                                    )
                                }
                            },
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val width = size.width
                            val height = size.height
                            if (width <= 0f || height <= 0f) return@Canvas

                            val cornerRadiusPx = height / 2f
                            var currentLeft = 0f

                            // Draw Stacked Segments
                            rowData.segments.forEachIndexed { segIdx, segment ->
                                val segRatio = (segment.value / totalRowValue) * animProgress.value
                                val segWidth = width * segRatio
                                if (segWidth <= 0f) return@forEachIndexed

                                val segColor = if (segment.color != Color.Unspecified) {
                                    segment.color
                                } else {
                                    defaultPalette.getOrElse(segIdx) { Color.Gray }
                                }

                                val isSelected =
                                    (selectedSegment?.first == rowIdx && selectedSegment?.second == segIdx)
                                val drawColor =
                                    if (selectedSegment?.first == rowIdx && !isSelected) {
                                        segColor.copy(alpha = 0.45f)
                                    } else {
                                        segColor
                                    }

                                val isFirst = (segIdx == 0)
                                val isLast = (segIdx == rowData.segments.lastIndex)

                                segmentPath.reset()
                                segmentPath.addRoundRect(
                                    RoundRect(
                                        left = currentLeft,
                                        top = 0f,
                                        right = currentLeft + segWidth,
                                        bottom = height,
                                        topLeftCornerRadius = if (isFirst) CornerRadius(
                                            cornerRadiusPx
                                        ) else CornerRadius.Zero,
                                        bottomLeftCornerRadius = if (isFirst) CornerRadius(
                                            cornerRadiusPx
                                        ) else CornerRadius.Zero,
                                        topRightCornerRadius = if (isLast) CornerRadius(
                                            cornerRadiusPx
                                        ) else CornerRadius.Zero,
                                        bottomRightCornerRadius = if (isLast) CornerRadius(
                                            cornerRadiusPx
                                        ) else CornerRadius.Zero,
                                    )
                                )

                                drawPath(path = segmentPath, color = drawColor)

                                // Draw Highlight Border if Selected
                                if (isSelected) {
                                    drawPath(
                                        path = segmentPath,
                                        color = Color.White.copy(alpha = 0.85f),
                                        style = Stroke(width = 2.dp.toPx()),
                                    )
                                }

                                currentLeft += segWidth
                            }
                        }
                    }
                }
            }

            // Legend Row for Segments
            val allSegmentLabels = remember(rows) {
                rows.flatMap { it.segments }.distinctBy { it.label }
            }
            if (allSegmentLabels.isNotEmpty()) {
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    allSegmentLabels.forEachIndexed { index, seg ->
                        val color =
                            if (seg.color != Color.Unspecified) seg.color else defaultPalette.getOrElse(
                                index
                            ) { Color.Gray }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                shape = CircleShape,
                                color = color,
                                modifier = Modifier
                                    .width(8.dp)
                                    .height(8.dp),
                            ) {}
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = seg.label,
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}
