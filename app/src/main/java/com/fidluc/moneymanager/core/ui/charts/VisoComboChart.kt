package com.fidluc.moneymanager.core.ui.charts

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.ui.theme.Amber500
import com.patrykandpatrick.vico.compose.cartesian.CartesianChartHost
import com.patrykandpatrick.vico.compose.cartesian.axis.HorizontalAxis
import com.patrykandpatrick.vico.compose.cartesian.axis.VerticalAxis
import com.patrykandpatrick.vico.compose.cartesian.data.CartesianChartModelProducer
import com.patrykandpatrick.vico.compose.cartesian.data.CartesianValueFormatter
import com.patrykandpatrick.vico.compose.cartesian.decoration.Decoration
import com.patrykandpatrick.vico.compose.cartesian.layer.ColumnCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.layer.LineCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.layer.rememberColumnCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.layer.rememberLine
import com.patrykandpatrick.vico.compose.cartesian.layer.rememberLineCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.marker.CartesianMarker
import com.patrykandpatrick.vico.compose.cartesian.marker.CartesianMarkerController
import com.patrykandpatrick.vico.compose.cartesian.rememberCartesianChart
import com.patrykandpatrick.vico.compose.common.Fill
import com.patrykandpatrick.vico.compose.common.component.rememberLineComponent
import com.patrykandpatrick.vico.compose.common.component.rememberShapeComponent
import com.patrykandpatrick.vico.compose.common.component.rememberTextComponent

/**
 * High-Performance, Interactive Viso Combo Chart Component.
 * Combines both Column and Line layers with distinct, contrasting colors and tap value markers.
 */
@Composable
fun VisoComboChart(
    modelProducer: CartesianChartModelProducer,
    modifier: Modifier = Modifier,
    chartHeight: Dp = 240.dp,
    columnColor: Color = MaterialTheme.colorScheme.primary,
    lineColor: Color = Amber500, // Contrasting Amber / Orange for Line
    columnLayer: ColumnCartesianLayer? = null,
    lineLayer: LineCartesianLayer? = null,
    marker: CartesianMarker = rememberVisoMarker(),
    markerController: CartesianMarkerController = rememberVisoMarkerController(),
    horizontalAxisValueFormatter: CartesianValueFormatter? = null,
    verticalAxisValueFormatter: CartesianValueFormatter? = null,
    bottomAxisItemPlacer: HorizontalAxis.ItemPlacer? = null,
    decorations: List<Decoration> = emptyList(),
    containerColor: Color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
) {
    // 1. Column Layer with distinct column color
    val defaultColumnComp = rememberLineComponent(
        fill = Fill(columnColor),
        thickness = 12.dp,
    )
    val defaultColumnProvider = remember(defaultColumnComp) {
        ColumnCartesianLayer.ColumnProvider.series(defaultColumnComp)
    }
    val effectiveColumnLayer = columnLayer ?: rememberColumnCartesianLayer(
        columnProvider = defaultColumnProvider,
    )

    // 2. Line Layer with contrasting line color & point indicators
    val pointComponent = rememberShapeComponent(fill = Fill(lineColor), shape = CircleShape)
    val defaultLine = LineCartesianLayer.rememberLine(
        fill = LineCartesianLayer.LineFill.single(Fill(lineColor)),
        pointProvider = remember(pointComponent) {
            LineCartesianLayer.PointProvider.single(LineCartesianLayer.Point(pointComponent))
        },
    )
    val effectiveLineLayer = lineLayer ?: rememberLineCartesianLayer(
        lineProvider = LineCartesianLayer.LineProvider.series(defaultLine),
    )

    val axisLabel = rememberTextComponent(
        style = TextStyle(
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 11.sp,
        ),
    )

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = containerColor,
    ) {
        CartesianChartHost(
            chart = rememberCartesianChart(
                effectiveColumnLayer,
                effectiveLineLayer,
                startAxis = if (verticalAxisValueFormatter != null) {
                    VerticalAxis.rememberStart(
                        label = axisLabel,
                        valueFormatter = verticalAxisValueFormatter,
                    )
                } else {
                    VerticalAxis.rememberStart(label = axisLabel)
                },
                bottomAxis = if (horizontalAxisValueFormatter != null) {
                    HorizontalAxis.rememberBottom(
                        label = axisLabel,
                        valueFormatter = horizontalAxisValueFormatter,
                        itemPlacer = bottomAxisItemPlacer
                            ?: remember { HorizontalAxis.ItemPlacer.aligned() },
                    )
                } else {
                    HorizontalAxis.rememberBottom(
                        label = axisLabel,
                        itemPlacer = bottomAxisItemPlacer
                            ?: remember { HorizontalAxis.ItemPlacer.aligned() },
                    )
                },
                marker = marker,
                markerController = markerController,
                decorations = decorations,
            ),
            modelProducer = modelProducer,
            modifier = Modifier
                .fillMaxWidth()
                .height(chartHeight)
                .padding(16.dp),
        )
    }
}
