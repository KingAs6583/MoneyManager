package com.fidluc.moneymanager.core.ui.charts

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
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
import com.patrykandpatrick.vico.compose.cartesian.CartesianChartHost
import com.patrykandpatrick.vico.compose.cartesian.axis.HorizontalAxis
import com.patrykandpatrick.vico.compose.cartesian.axis.VerticalAxis
import com.patrykandpatrick.vico.compose.cartesian.data.CartesianChartModelProducer
import com.patrykandpatrick.vico.compose.cartesian.data.CartesianValueFormatter
import com.patrykandpatrick.vico.compose.cartesian.decoration.Decoration
import com.patrykandpatrick.vico.compose.cartesian.layer.ColumnCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.layer.rememberColumnCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.marker.CartesianMarker
import com.patrykandpatrick.vico.compose.cartesian.marker.CartesianMarkerController
import com.patrykandpatrick.vico.compose.cartesian.rememberCartesianChart
import com.patrykandpatrick.vico.compose.common.Fill
import com.patrykandpatrick.vico.compose.common.component.TextComponent
import com.patrykandpatrick.vico.compose.common.component.rememberLineComponent
import com.patrykandpatrick.vico.compose.common.component.rememberTextComponent
import com.patrykandpatrick.vico.compose.common.data.ExtraStore

/**
 * High-Performance, Interactive Viso Column Chart Component.
 * Supports tap/click inspection marker without dot indicator on columns.
 */
@Composable
fun VisoColumnChart(
    modelProducer: CartesianChartModelProducer,
    modifier: Modifier = Modifier,
    chartHeight: Dp = 220.dp,
    columnCollectionSpacing: Dp = 16.dp,
    dataLabel: TextComponent? = null,
    columnProvider: ColumnCartesianLayer.ColumnProvider? = null,
    mergeMode: (ExtraStore) -> ColumnCartesianLayer.MergeMode = { ColumnCartesianLayer.MergeMode.Grouped() },
    marker: CartesianMarker = rememberVisoMarker(showIndicator = false),
    markerController: CartesianMarkerController = rememberVisoMarkerController(),
    horizontalAxisValueFormatter: CartesianValueFormatter? = null,
    verticalAxisValueFormatter: CartesianValueFormatter? = null,
    bottomAxisItemPlacer: HorizontalAxis.ItemPlacer? = null,
    decorations: List<Decoration> = emptyList(),
    containerColor: Color = Color.Transparent,
) {
    val defaultLineComp = rememberLineComponent(
        fill = Fill(MaterialTheme.colorScheme.primary),
        thickness = 12.dp,
    )
    val effectiveColumnProvider = columnProvider ?: remember(defaultLineComp) {
        ColumnCartesianLayer.ColumnProvider.series(defaultLineComp)
    }

    val columnLayer = rememberColumnCartesianLayer(
        columnProvider = effectiveColumnProvider,
        columnCollectionSpacing = columnCollectionSpacing,
        mergeMode = mergeMode,
        dataLabel = dataLabel,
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
                columnLayer,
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
