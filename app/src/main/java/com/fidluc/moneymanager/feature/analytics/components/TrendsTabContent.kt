package com.fidluc.moneymanager.feature.analytics.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.core.ui.charts.VisoColumnChart
import com.fidluc.moneymanager.core.ui.charts.VisoComboChart
import com.fidluc.moneymanager.core.ui.charts.VisoLineChart
import com.fidluc.moneymanager.core.ui.components.SectionHeader
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.core.utils.screenListContentPadding
import com.fidluc.moneymanager.feature.analytics.ExpandedTrendDetail
import com.fidluc.moneymanager.feature.analytics.MonthlyTrendPoint
import com.fidluc.moneymanager.feature.analytics.StatsTrendsUiState
import com.fidluc.moneymanager.feature.analytics.TrendsChartMode
import com.fidluc.moneymanager.feature.analytics.TrendsTimeframe
import com.fidluc.moneymanager.ui.theme.financialColors
import com.patrykandpatrick.vico.compose.cartesian.axis.HorizontalAxis
import com.patrykandpatrick.vico.compose.cartesian.data.CartesianChartModelProducer
import com.patrykandpatrick.vico.compose.cartesian.data.CartesianValueFormatter
import com.patrykandpatrick.vico.compose.cartesian.data.columnModel
import com.patrykandpatrick.vico.compose.cartesian.data.lineModel
import com.patrykandpatrick.vico.compose.cartesian.decoration.HorizontalLine
import com.patrykandpatrick.vico.compose.cartesian.layer.ColumnCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.layer.LineCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.layer.rememberColumnCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.layer.rememberLine
import com.patrykandpatrick.vico.compose.cartesian.layer.rememberLineCartesianLayer
import com.patrykandpatrick.vico.compose.common.Fill
import com.patrykandpatrick.vico.compose.common.component.rememberLineComponent
import com.patrykandpatrick.vico.compose.common.component.rememberShapeComponent
import com.patrykandpatrick.vico.compose.common.data.ExtraStore

private val TnumTextStyle = TextStyle(fontFeatureSettings = "tnum")
private val TrendLabelsKey = ExtraStore.Key<List<String>>()

/**
 * Trends Tab Content: 6-Month Historical Arc with grouped Vico bar chart,
 * 6-month averages summary, and monthly savings-rate rows.
 */
@Composable
fun TrendsTabContent(
    modifier: Modifier = Modifier,
    state: StatsTrendsUiState,
    expandedDetail: ExpandedTrendDetail = ExpandedTrendDetail(),
    onSelectTimeframe: (TrendsTimeframe) -> Unit = {},
    onRequestCustomRange: () -> Unit = {},
    onToggleExpandPoint: (MonthlyTrendPoint) -> Unit = {},
    onRequestCustomComparison: () -> Unit = {},
    onRequestEditCompareA: () -> Unit = onRequestCustomComparison,
    onRequestEditCompareB: () -> Unit = onRequestCustomComparison,
    onClearCustomComparison: () -> Unit = {},
    onOpenMonthInSplit: (monthOffset: Int) -> Unit = {}
) {
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors

    if (state.isLoading) {
        Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }

    var chartMode by rememberSaveable { mutableStateOf(TrendsChartMode.BAR) }
    val canShowLineChart = state.trendPoints.size >= 2
    val modelProducer = remember(chartMode, canShowLineChart) { CartesianChartModelProducer() }

    LaunchedEffect(state.trendPoints, chartMode, canShowLineChart) {
        if (state.hasData) {
            val incomes = state.trendPoints.map { it.income }
            val expenses = state.trendPoints.map { it.expenses }
            val netSurplus = state.trendPoints.map { it.netSurplus }
            val labels = state.trendPoints.map { it.monthLabel.ifBlank { "-" } }
            modelProducer.runTransaction {
                when (chartMode) {
                    TrendsChartMode.COMBO if canShowLineChart -> {
                        columnModel {
                            series(incomes)
                            series(expenses)
                        }
                        lineModel {
                            series(netSurplus)
                        }
                    }

                    TrendsChartMode.LINE if canShowLineChart -> {
                        lineModel {
                            series(incomes)
                            series(expenses)
                        }
                    }

                    else -> {
                        columnModel {
                            series(incomes)
                            series(expenses)
                        }
                    }
                }
                extras { it[TrendLabelsKey] = labels }
            }
        }
    }

    val incomeLine = rememberLineComponent(
        fill = Fill(finColors.income),
        thickness = 8.dp,
        shape = RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp)
    )
    val expenseLine = rememberLineComponent(
        fill = Fill(finColors.expense),
        thickness = 8.dp,
        shape = RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp)
    )
    val columnProvider = remember(incomeLine, expenseLine) {
        ColumnCartesianLayer.ColumnProvider.series(incomeLine, expenseLine)
    }
    val comboColumnLayer = rememberColumnCartesianLayer(
        columnProvider = columnProvider,
        columnCollectionSpacing = 12.dp
    )

    val incomeDot = rememberShapeComponent(fill = Fill(finColors.income), shape = CircleShape)
    val expenseDot = rememberShapeComponent(fill = Fill(finColors.expense), shape = CircleShape)
    val netDot = rememberShapeComponent(fill = Fill(finColors.walletBlue), shape = CircleShape)
    val incomeDotProvider = remember(incomeDot) {
        LineCartesianLayer.PointProvider.single(LineCartesianLayer.Point(incomeDot))
    }
    val expenseDotProvider = remember(expenseDot) {
        LineCartesianLayer.PointProvider.single(LineCartesianLayer.Point(expenseDot))
    }
    val netDotProvider = remember(netDot) {
        LineCartesianLayer.PointProvider.single(LineCartesianLayer.Point(netDot))
    }
    val dualLineLayer = rememberLineCartesianLayer(
        lineProvider = LineCartesianLayer.LineProvider.series(
            LineCartesianLayer.rememberLine(
                fill = LineCartesianLayer.LineFill.single(Fill(finColors.income)),
                pointProvider = incomeDotProvider
            ),
            LineCartesianLayer.rememberLine(
                fill = LineCartesianLayer.LineFill.single(Fill(finColors.expense)),
                pointProvider = expenseDotProvider
            )
        )
    )
    val netComboLineLayer = rememberLineCartesianLayer(
        lineProvider = LineCartesianLayer.LineProvider.series(
            LineCartesianLayer.rememberLine(
                fill = LineCartesianLayer.LineFill.single(Fill(finColors.walletBlue)),
                pointProvider = netDotProvider
            )
        )
    )

    val avgLineComp = rememberLineComponent(
        fill = Fill(finColors.expense.copy(alpha = 0.5f)),
        thickness = 1.5.dp
    )
    val chartDecorations = remember(state.avgMonthlySpend, avgLineComp) {
        if (state.avgMonthlySpend > 0.0) {
            listOf(
                HorizontalLine(
                    y = { state.avgMonthlySpend },
                    line = avgLineComp
                )
            )
        } else {
            emptyList()
        }
    }

    val pointCount = state.trendPoints.size
    val bottomItemPlacer = remember(pointCount) {
        HorizontalAxis.ItemPlacer.aligned(
            spacing = {
                when {
                    pointCount <= 10 -> 1
                    pointCount <= 20 -> 2
                    else -> 3
                }
            },
            addExtremeLabelPadding = true
        )
    }

    val bottomAxisFormatter = remember {
        CartesianValueFormatter { context, x, _ ->
            context.model.extraStore.getOrNull(TrendLabelsKey)
                ?.getOrNull(x.toInt())
                ?.takeIf { it.isNotBlank() }
                ?: "-"
        }
    }
    val verticalAxisFormatter = remember(formatter) {
        CartesianValueFormatter { _, y, _ -> formatter.formatOverview(y).ifBlank { "0" } }
    }

    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(14.dp),
        contentPadding = screenListContentPadding(hasFab = false),
        modifier = modifier.fillMaxSize()
    ) {
        item(key = "trends_timeframe_chips") {
            TrendsTimeframeRow(
                selected = state.timeframe,
                onSelectTimeframe = onSelectTimeframe,
                onRequestCustomRange = onRequestCustomRange
            )
        }

        item(key = "trends_chart_header") {
            SectionHeader(
                title = "Income vs Expenses",
                badgeText = state.timeframeLabel,
                badgeColor = finColors.walletBlue
            )
        }

        item(key = "trends_vico_chart_card") {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(
                    1.dp,
                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                ),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    @OptIn(ExperimentalLayoutApi::class)
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        itemVerticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            TrendsCompactPill(
                                label = "Bar",
                                selected = chartMode == TrendsChartMode.BAR,
                                onClick = { chartMode = TrendsChartMode.BAR }
                            )
                            TrendsCompactPill(
                                label = "Line",
                                selected = chartMode == TrendsChartMode.LINE,
                                enabled = canShowLineChart,
                                onClick = { chartMode = TrendsChartMode.LINE }
                            )
                            TrendsCompactPill(
                                label = "Combo",
                                selected = chartMode == TrendsChartMode.COMBO,
                                enabled = canShowLineChart,
                                onClick = { chartMode = TrendsChartMode.COMBO }
                            )
                        }

                        if (state.hasData) {
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                                shape = CircleShape
                            ) {
                                Text(
                                    text = "Avg: ${formatter.formatOverview(state.avgMonthlySpend)}",
                                    style = MaterialTheme.typography.labelSmall.merge(TnumTextStyle),
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        LegendDotLabel(color = finColors.income, label = "Income")
                        LegendDotLabel(color = finColors.expense, label = "Expenses")
                        if (chartMode == TrendsChartMode.COMBO) {
                            LegendDotLabel(color = finColors.walletBlue, label = "Net")
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    if (!state.hasData) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(235.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "No income or expense records found for this period.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else if (chartMode == TrendsChartMode.COMBO && canShowLineChart) {
                        VisoComboChart(
                            modelProducer = modelProducer,
                            columnLayer = comboColumnLayer,
                            lineLayer = netComboLineLayer,
                            horizontalAxisValueFormatter = bottomAxisFormatter,
                            verticalAxisValueFormatter = verticalAxisFormatter,
                            bottomAxisItemPlacer = bottomItemPlacer,
                            decorations = chartDecorations,
                            containerColor = Color.Transparent,
                            chartHeight = 235.dp,
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else if (chartMode == TrendsChartMode.LINE && canShowLineChart) {
                        VisoLineChart(
                            modelProducer = modelProducer,
                            lineLayer = dualLineLayer,
                            horizontalAxisValueFormatter = bottomAxisFormatter,
                            verticalAxisValueFormatter = verticalAxisFormatter,
                            bottomAxisItemPlacer = bottomItemPlacer,
                            decorations = chartDecorations,
                            chartHeight = 235.dp,
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        VisoColumnChart(
                            modelProducer = modelProducer,
                            columnProvider = columnProvider,
                            columnCollectionSpacing = 12.dp,
                            horizontalAxisValueFormatter = bottomAxisFormatter,
                            verticalAxisValueFormatter = verticalAxisFormatter,
                            bottomAxisItemPlacer = bottomItemPlacer,
                            decorations = chartDecorations,
                            chartHeight = 235.dp,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }

        item(key = "trends_six_month_summary") {
            TrendsSummaryCard(state = state, formatter = formatter)
        }

        if (state.investedTotal > 0.0 || state.debtPaidTotal > 0.0) {
            item(key = "trends_cash_disposition") {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (state.investedTotal > 0.0) {
                            Text(
                                text = "Invested: ${formatter.formatOverview(state.investedTotal)}",
                                style = MaterialTheme.typography.labelMedium.merge(TnumTextStyle),
                                fontWeight = FontWeight.SemiBold,
                                color = finColors.income
                            )
                        }
                        if (state.debtPaidTotal > 0.0) {
                            Text(
                                text = "Debt Paid: ${formatter.formatOverview(state.debtPaidTotal)}",
                                style = MaterialTheme.typography.labelMedium.merge(TnumTextStyle),
                                fontWeight = FontWeight.SemiBold,
                                color = finColors.walletBlue
                            )
                        }
                    }
                }
            }
        }

        if (state.trendPoints.size >= 2 || state.customPeriodComparison != null) {
            item(key = "trends_compare_periods") {
                ComparePeriodsCard(
                    trendPoints = state.trendPoints,
                    customComparison = state.customPeriodComparison,
                    formatter = formatter,
                    onRequestCustomComparison = onRequestCustomComparison,
                    onRequestEditCompareA = onRequestEditCompareA,
                    onRequestEditCompareB = onRequestEditCompareB,
                    onClearCustomComparison = onClearCustomComparison
                )
            }
        }

        item(key = "trends_savings_header") {
            SectionHeader(
                title = "Savings Rate Arc",
                badgeText = "Retention %",
                badgeColor = finColors.income
            )
        }

        if (state.trendPoints.isEmpty()) {
            item(key = "trends_empty_list") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "No historical points available.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            itemsIndexed(
                items = state.trendPoints,
                key = { idx, point -> "trend_${point.monthKey.ifBlank { idx.toString() }}" },
                contentType = { _, _ -> "trend_point_row" }
            ) { index, point ->
                val rowKey = point.monthKey.ifBlank { index.toString() }
                val isExpanded = expandedDetail.key == rowKey
                val monthOffset = -(state.trendPoints.lastIndex - index)

                Column {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { onToggleExpandPoint(point) }
                    ) {
                        TrendMonthRowCard(
                            point = point,
                            isBest = index == state.bestSavingsMonthIndex && point.savingsRate > 0.0,
                            isWorst = index == state.worstSavingsMonthIndex && point.netSurplus < 0.0,
                            formatter = formatter
                        )
                    }

                    if (isExpanded) {
                        Surface(
                            shape = RoundedCornerShape(bottomStart = 14.dp, bottomEnd = 14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(
                                1.dp,
                                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Top Expenses",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (!state.isWeekly && state.timeframe != TrendsTimeframe.CUSTOM) {
                                        TextButton(
                                            onClick = { onOpenMonthInSplit(monthOffset) },
                                            contentPadding = PaddingValues(
                                                horizontal = 8.dp,
                                                vertical = 2.dp
                                            ),
                                            modifier = Modifier.heightIn(min = 36.dp)
                                        ) {
                                            Text(
                                                "Open in Split",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                    }
                                }

                                expandedDetail.biggestPurchase?.let { spike ->
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = finColors.expense.copy(alpha = 0.08f),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 10.dp, vertical = 6.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "Biggest: ${spike.description}",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Medium,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = formatter.subtitleMaxLines,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = formatter.formatOverview(spike.amount),
                                                style = MaterialTheme.typography.labelSmall.merge(
                                                    TnumTextStyle
                                                ),
                                                fontWeight = FontWeight.Bold,
                                                color = finColors.expense
                                            )
                                        }
                                    }
                                }

                                if (expandedDetail.topCategories.isEmpty()) {
                                    Text(
                                        text = "No expense categories recorded.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                } else {
                                    expandedDetail.topCategories.forEach { cat ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "${cat.categoryName} (${cat.formattedPercentage})",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = formatter.titleMaxLines,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Text(
                                                text = formatter.formatOverview(cat.totalAmount),
                                                style = MaterialTheme.typography.bodySmall.merge(
                                                    TnumTextStyle
                                                ),
                                                fontWeight = FontWeight.SemiBold,
                                                color = finColors.expense
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TrendsTimeframeRow(
    selected: TrendsTimeframe,
    onSelectTimeframe: (TrendsTimeframe) -> Unit,
    onRequestCustomRange: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        TRENDS_TIMEFRAME_OPTIONS.forEach { (tf, label) ->
            TrendsCompactPill(
                label = label,
                selected = selected == tf,
                trailingIcon = if (tf == TrendsTimeframe.CUSTOM) {
                    {
                        Icon(
                            Icons.Default.DateRange,
                            contentDescription = null,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                } else null,
                onClick = {
                    if (tf == TrendsTimeframe.CUSTOM) onRequestCustomRange() else onSelectTimeframe(
                        tf
                    )
                }
            )
        }
    }
}

@Composable
private fun TrendsCompactPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    enabled: Boolean = true,
    trailingIcon: (@Composable () -> Unit)? = null
) {
    val containerColor = when {
        !enabled -> MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.25f)
        selected -> MaterialTheme.colorScheme.primaryContainer
        else -> MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.5f)
    }
    val contentColor = when {
        !enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f)
        selected -> MaterialTheme.colorScheme.onPrimaryContainer
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    // 30dp visual pill centered inside a >=44dp touch target for budget/720p screens.
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .sizeIn(minWidth = 44.dp, minHeight = 44.dp)
            .clip(RoundedCornerShape(8.dp))
            .selectable(
                selected = selected,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick
            )
    ) {
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = containerColor,
            contentColor = contentColor,
            border = if (selected) {
                BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
            } else {
                null
            },
            modifier = Modifier.height(30.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.padding(horizontal = 10.dp)
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    color = contentColor,
                    maxLines = 1,
                    softWrap = false
                )
                if (trailingIcon != null) {
                    trailingIcon()
                }
            }
        }
    }
}

@Composable
private fun LegendDotLabel(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = color,
            fontSize = 11.sp
        )
    }
}

private val TRENDS_TIMEFRAME_OPTIONS = listOf(
    TrendsTimeframe.THREE_M to "3M",
    TrendsTimeframe.SIX_M to "6M",
    TrendsTimeframe.TWELVE_M to "12M",
    TrendsTimeframe.FY to "FY",
    TrendsTimeframe.CUSTOM to "Custom"
)


