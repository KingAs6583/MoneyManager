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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.fidluc.moneymanager.ui.theme.Petrol500
import com.patrykandpatrick.vico.compose.cartesian.CartesianChartHost
import com.patrykandpatrick.vico.compose.cartesian.axis.HorizontalAxis
import com.patrykandpatrick.vico.compose.cartesian.axis.VerticalAxis
import com.patrykandpatrick.vico.compose.cartesian.data.CartesianChartModelProducer
import com.patrykandpatrick.vico.compose.cartesian.data.CartesianLayerRangeProvider
import com.patrykandpatrick.vico.compose.cartesian.data.CartesianValueFormatter
import com.patrykandpatrick.vico.compose.cartesian.layer.LineCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.layer.rememberLine
import com.patrykandpatrick.vico.compose.cartesian.layer.rememberLineCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.marker.CartesianMarker
import com.patrykandpatrick.vico.compose.cartesian.marker.CartesianMarkerController
import com.patrykandpatrick.vico.compose.cartesian.rememberCartesianChart
import com.patrykandpatrick.vico.compose.common.Fill
import com.patrykandpatrick.vico.compose.common.component.rememberShapeComponent

/**
 * High-Performance, Interactive Viso Area Line Chart Component.
 * Renders smooth spline/Catmull-Rom curved line charts with gradient area fills,
 * point indicator dots along the line, and moving tap marker indicators.
 */
@Composable
fun VisoAreaLineChart(
    modelProducer: CartesianChartModelProducer,
    modifier: Modifier = Modifier,
    chartHeight: Dp = 220.dp,
    lineColor: Color = Petrol500,
    valueSuffix: String = "%",
    showPointDots: Boolean = true,
    rangeProvider: CartesianLayerRangeProvider = CartesianLayerRangeProvider.auto(),
    interpolator: LineCartesianLayer.Interpolator = LineCartesianLayer.Interpolator.catmullRom(),
    marker: CartesianMarker = rememberVisoMarker(),
    markerController: CartesianMarkerController = rememberVisoMarkerController(),
) {
    val axisValueFormatter = remember(valueSuffix) {
        CartesianValueFormatter.decimal(suffix = valueSuffix)
    }

    val pointComponent = rememberShapeComponent(fill = Fill(lineColor), shape = CircleShape)
    val pointProvider = if (showPointDots) {
        remember(pointComponent) {
            LineCartesianLayer.PointProvider.single(LineCartesianLayer.Point(pointComponent))
        }
    } else null

    val lineLayer = rememberLineCartesianLayer(
        lineProvider = LineCartesianLayer.LineProvider.series(
            LineCartesianLayer.rememberLine(
                fill = LineCartesianLayer.LineFill.single(Fill(lineColor)),
                areaFill = LineCartesianLayer.AreaFill.single(
                    Fill(
                        Brush.verticalGradient(
                            listOf(
                                lineColor.copy(alpha = 0.45f),
                                lineColor.copy(alpha = 0.05f),
                            )
                        )
                    )
                ),
                pointProvider = pointProvider,
                interpolator = interpolator,
            )
        ),
        rangeProvider = rangeProvider,
    )

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
    ) {
        CartesianChartHost(
            chart = rememberCartesianChart(
                lineLayer,
                startAxis = VerticalAxis.rememberStart(valueFormatter = axisValueFormatter),
                bottomAxis = HorizontalAxis.rememberBottom(),
                marker = marker,
                markerController = markerController,
            ),
            modelProducer = modelProducer,
            modifier = Modifier
                .fillMaxWidth()
                .height(chartHeight)
                .padding(16.dp),
        )
    }
}
