package com.fidluc.moneymanager.core.ui.charts

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.patrykandpatrick.vico.compose.pie.PieChart
import com.patrykandpatrick.vico.compose.pie.PieChartHost
import com.patrykandpatrick.vico.compose.pie.PieSize
import com.patrykandpatrick.vico.compose.pie.data.PieChartModelProducer
import com.patrykandpatrick.vico.compose.pie.data.PieValueFormatter
import com.patrykandpatrick.vico.compose.pie.rememberPieChart

/**
 * High-Performance, Interactive Viso Pie Chart Component.
 * Supports custom slice providers, slice labels, value formatting, and slice spacing.
 */
@Composable
fun VisoPieChart(
    modelProducer: PieChartModelProducer,
    modifier: Modifier = Modifier,
    chartHeight: Dp = 240.dp,
    spacing: Dp = 2.dp,
    sliceProvider: PieChart.SliceProvider? = null,
    valueFormatter: PieValueFormatter = remember { PieValueFormatter { _, value, _ -> "${value.toInt()}%" } },
    innerSize: PieSize.Inner = PieSize.Inner.Zero,
) {
    val chart = if (sliceProvider != null) {
        rememberPieChart(
            sliceProvider = sliceProvider,
            spacing = spacing,
            innerSize = innerSize,
            valueFormatter = valueFormatter,
        )
    } else {
        rememberPieChart(
            spacing = spacing,
            innerSize = innerSize,
            valueFormatter = valueFormatter,
        )
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
    ) {
        PieChartHost(
            chart = chart,
            modelProducer = modelProducer,
            modifier = Modifier
                .fillMaxWidth()
                .height(chartHeight)
                .padding(16.dp),
        )
    }
}
