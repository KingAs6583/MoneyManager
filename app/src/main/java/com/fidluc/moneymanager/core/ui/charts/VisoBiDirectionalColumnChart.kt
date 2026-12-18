package com.fidluc.moneymanager.core.ui.charts

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.fidluc.moneymanager.ui.theme.financialColors
import com.patrykandpatrick.vico.compose.cartesian.CartesianChartHost
import com.patrykandpatrick.vico.compose.cartesian.axis.HorizontalAxis
import com.patrykandpatrick.vico.compose.cartesian.axis.VerticalAxis
import com.patrykandpatrick.vico.compose.cartesian.data.CartesianChartModelProducer
import com.patrykandpatrick.vico.compose.cartesian.data.CartesianLayerRangeProvider
import com.patrykandpatrick.vico.compose.cartesian.data.CartesianValueFormatter
import com.patrykandpatrick.vico.compose.cartesian.data.ColumnCartesianLayerModel
import com.patrykandpatrick.vico.compose.cartesian.layer.ColumnCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.layer.rememberColumnCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.marker.CartesianMarker
import com.patrykandpatrick.vico.compose.cartesian.marker.CartesianMarkerController
import com.patrykandpatrick.vico.compose.cartesian.rememberCartesianChart
import com.patrykandpatrick.vico.compose.common.Fill
import com.patrykandpatrick.vico.compose.common.component.LineComponent
import com.patrykandpatrick.vico.compose.common.component.rememberLineComponent
import com.patrykandpatrick.vico.compose.common.data.ExtraStore
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max

private const val RANGE_PROVIDER_BASE = 0.1

private val ZeroSymmetricRangeProvider = object : CartesianLayerRangeProvider {
    override fun getMinY(minY: Double, maxY: Double, extraStore: ExtraStore) =
        -RANGE_PROVIDER_BASE * ceil(max(abs(minY), maxY) / RANGE_PROVIDER_BASE)

    override fun getMaxY(minY: Double, maxY: Double, extraStore: ExtraStore) =
        -getMinY(minY, maxY, extraStore)
}

private fun getBiDirectionalColumnProvider(positive: LineComponent, negative: LineComponent) =
    object : ColumnCartesianLayer.ColumnProvider {
        override fun getColumn(entry: ColumnCartesianLayerModel.Entry, extraStore: ExtraStore) =
            if (entry.y >= 0) positive else negative

        override fun getWidestSeriesColumn(
            seriesKey: Any,
            seriesIndex: Int,
            extraStore: ExtraStore
        ) =
            positive
    }

/**
 * High-Performance, Interactive Viso Bi-Directional Column Chart Component.
 * Bi-directional positive/negative columns with top/bottom rounded corners
 * and automatic zero-symmetric range provider (useful for temperature anomalies, profit/loss, net deltas, etc.).
 */
@Composable
fun VisoBiDirectionalColumnChart(
    modelProducer: CartesianChartModelProducer,
    modifier: Modifier = Modifier,
    chartHeight: Dp = 240.dp,
    positiveColor: Color = MaterialTheme.financialColors.income,
    negativeColor: Color = MaterialTheme.financialColors.expense,
    valueSuffix: String = " °C",
    marker: CartesianMarker = rememberVisoMarker(showIndicator = false),
    markerController: CartesianMarkerController = rememberVisoMarkerController(),
) {
    val positiveColumn = rememberLineComponent(
        fill = Fill(positiveColor),
        thickness = 8.dp,
        shape = RoundedCornerShape(topStartPercent = 40, topEndPercent = 40),
    )
    val negativeColumn = rememberLineComponent(
        fill = Fill(negativeColor),
        thickness = 8.dp,
        shape = RoundedCornerShape(bottomStartPercent = 40, bottomEndPercent = 40),
    )

    val columnProvider = remember(positiveColumn, negativeColumn) {
        getBiDirectionalColumnProvider(positiveColumn, negativeColumn)
    }

    val axisValueFormatter = remember(valueSuffix) {
        CartesianValueFormatter.decimal(suffix = valueSuffix)
    }

    val columnLayer = rememberColumnCartesianLayer(
        columnProvider = columnProvider,
        columnCollectionSpacing = 4.dp,
        rangeProvider = ZeroSymmetricRangeProvider,
    )

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
    ) {
        CartesianChartHost(
            chart = rememberCartesianChart(
                columnLayer,
                startAxis = VerticalAxis.rememberStart(valueFormatter = axisValueFormatter),
                bottomAxis = HorizontalAxis.rememberBottom(labelRotationDegrees = 45f),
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
