package com.fidluc.moneymanager.core.ui.charts

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import com.fidluc.moneymanager.ui.theme.Petrol500
import com.fidluc.moneymanager.ui.theme.Rose500
import com.fidluc.moneymanager.ui.theme.WalletBlue500
import com.patrykandpatrick.vico.compose.cartesian.CartesianChartHost
import com.patrykandpatrick.vico.compose.cartesian.axis.HorizontalAxis
import com.patrykandpatrick.vico.compose.cartesian.axis.VerticalAxis
import com.patrykandpatrick.vico.compose.cartesian.data.CartesianChartModelProducer
import com.patrykandpatrick.vico.compose.cartesian.decoration.HorizontalLine
import com.patrykandpatrick.vico.compose.cartesian.layer.LineCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.layer.rememberLine
import com.patrykandpatrick.vico.compose.cartesian.layer.rememberLineCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.marker.CartesianMarker
import com.patrykandpatrick.vico.compose.cartesian.marker.CartesianMarkerController
import com.patrykandpatrick.vico.compose.cartesian.rememberCartesianChart
import com.patrykandpatrick.vico.compose.common.Fill
import com.patrykandpatrick.vico.compose.common.Insets
import com.patrykandpatrick.vico.compose.common.Position
import com.patrykandpatrick.vico.compose.common.component.rememberLineComponent
import com.patrykandpatrick.vico.compose.common.component.rememberShapeComponent
import com.patrykandpatrick.vico.compose.common.component.rememberTextComponent

/**
 * High-Performance, Interactive Viso Threshold Line Chart Component.
 * Supports multi-series lines with point indicators and HorizontalLine decorations
 * (inspired by AI Test Scores chart with human baseline decoration).
 */
@Composable
fun VisoThresholdLineChart(
    modelProducer: CartesianChartModelProducer,
    modifier: Modifier = Modifier,
    chartHeight: Dp = 240.dp,
    thresholdValue: Double = 0.0,
    thresholdLabel: String = "Threshold",
    thresholdColor: Color = Rose500,
    lineColors: List<Color> = listOf(Petrol500, Amber500, WalletBlue500),
    marker: CartesianMarker = rememberVisoMarker(),
    markerController: CartesianMarkerController = rememberVisoMarkerController(),
) {
    val thresholdFill = Fill(thresholdColor)
    val thresholdLineComponent = rememberLineComponent(fill = thresholdFill, thickness = 2.dp)
    val thresholdLabelComponent = rememberTextComponent(
        style = TextStyle(color = MaterialTheme.colorScheme.onSurface, fontSize = 11.sp),
        margins = Insets(start = 6.dp),
        padding = Insets(start = 8.dp, top = 2.dp, end = 8.dp, bottom = 4.dp),
        background = rememberShapeComponent(
            thresholdFill,
            RoundedCornerShape(bottomStart = 4.dp, bottomEnd = 4.dp)
        ),
    )

    val horizontalThresholdDecoration = remember(thresholdValue, thresholdLabel) {
        HorizontalLine(
            y = { thresholdValue },
            line = thresholdLineComponent,
            labelComponent = thresholdLabelComponent,
            label = { thresholdLabel },
            verticalLabelPosition = Position.Vertical.Bottom,
        )
    }

    val lineLayer = rememberLineCartesianLayer(
        lineProvider = LineCartesianLayer.LineProvider.series(
            lineColors.map { color ->
                LineCartesianLayer.rememberLine(
                    fill = LineCartesianLayer.LineFill.single(Fill(color)),
                    areaFill = null,
                    pointProvider = LineCartesianLayer.PointProvider.single(
                        LineCartesianLayer.Point(rememberShapeComponent(Fill(color), CircleShape))
                    ),
                )
            }
        )
    )

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
    ) {
        CartesianChartHost(
            chart = rememberCartesianChart(
                lineLayer,
                startAxis = VerticalAxis.rememberStart(),
                bottomAxis = HorizontalAxis.rememberBottom(),
                decorations = listOf(horizontalThresholdDecoration),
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
