package com.fidluc.moneymanager.core.ui.charts

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.patrykandpatrick.vico.compose.common.Fill
import com.patrykandpatrick.vico.compose.common.Insets
import com.patrykandpatrick.vico.compose.common.component.TextComponent
import com.patrykandpatrick.vico.compose.pie.PieChart
import com.patrykandpatrick.vico.compose.pie.PieSize
import com.patrykandpatrick.vico.compose.pie.data.PieChartModelProducer
import com.patrykandpatrick.vico.compose.pie.data.PieValueFormatter

/**
 * High-Performance, Interactive Viso Donut Chart Component.
 * Donut chart with customizable inner hole size (`PieSize.Inner`), slice spacing,
 * and optional outside slice labels with connector lines (inspired by Vico BasicDonutChart sample).
 */
@Composable
fun VisoDonutChart(
    modelProducer: PieChartModelProducer,
    modifier: Modifier = Modifier,
    chartHeight: Dp = 260.dp,
    spacing: Dp = 8.dp,
    innerHoleSize: Dp = 128.dp,
    outsideLabels: Boolean = true,
    sliceProvider: PieChart.SliceProvider? = null,
    valueFormatter: PieValueFormatter = remember { PieValueFormatter { _, value, _ -> "${value.toInt()}%" } },
) {
    val textColor = MaterialTheme.colorScheme.onSurface
    val primaryColor = MaterialTheme.colorScheme.primary
    val secondaryColor = MaterialTheme.colorScheme.secondary
    val tertiaryColor = MaterialTheme.colorScheme.tertiary

    val effectiveSliceProvider = sliceProvider ?: if (outsideLabels) {
        remember(textColor, primaryColor, secondaryColor, tertiaryColor) {
            PieChart.SliceProvider.series(
                listOf(primaryColor, secondaryColor, tertiaryColor).map { color ->
                    PieChart.Slice(
                        fill = Fill(color),
                        label = PieChart.SliceLabel.Outside(
                            textComponent = TextComponent(
                                textStyle = TextStyle(color = textColor, fontSize = 12.sp),
                                margins = Insets(horizontal = 4.dp),
                            ),
                            lineColor = textColor,
                        ),
                    )
                }
            )
        }
    } else null

    VisoPieChart(
        modelProducer = modelProducer,
        modifier = modifier,
        chartHeight = chartHeight,
        spacing = spacing,
        sliceProvider = effectiveSliceProvider,
        valueFormatter = valueFormatter,
        innerSize = PieSize.Inner.fixed(innerHoleSize),
    )
}
