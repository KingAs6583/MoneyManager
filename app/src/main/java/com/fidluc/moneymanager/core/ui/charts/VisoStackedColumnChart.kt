package com.fidluc.moneymanager.core.ui.charts

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.patrykandpatrick.vico.compose.cartesian.data.CartesianChartModelProducer
import com.patrykandpatrick.vico.compose.cartesian.layer.ColumnCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.marker.CartesianMarker
import com.patrykandpatrick.vico.compose.cartesian.marker.CartesianMarkerController
import com.patrykandpatrick.vico.compose.common.component.TextComponent

/**
 * High-Performance, Interactive Viso Stacked Column Chart Component.
 * Stacks multiple series vertically with tap/click inspection markers (without column indicator dot).
 */
@Composable
fun VisoStackedColumnChart(
    modelProducer: CartesianChartModelProducer,
    modifier: Modifier = Modifier,
    chartHeight: Dp = 220.dp,
    columnCollectionSpacing: Dp = 24.dp,
    dataLabel: TextComponent? = null,
    columnProvider: ColumnCartesianLayer.ColumnProvider? = null,
    marker: CartesianMarker = rememberVisoMarker(showIndicator = false),
    markerController: CartesianMarkerController = rememberVisoMarkerController(),
) {
    VisoColumnChart(
        modelProducer = modelProducer,
        modifier = modifier,
        chartHeight = chartHeight,
        columnCollectionSpacing = columnCollectionSpacing,
        dataLabel = dataLabel,
        columnProvider = columnProvider,
        mergeMode = { ColumnCartesianLayer.MergeMode.Stacked },
        marker = marker,
        markerController = markerController,
    )
}
