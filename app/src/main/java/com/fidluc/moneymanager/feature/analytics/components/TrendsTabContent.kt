package com.fidluc.moneymanager.feature.analytics.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.core.ui.charts.VisoColumnChart
import com.fidluc.moneymanager.core.ui.charts.VisoComboChart
import com.fidluc.moneymanager.core.ui.charts.VisoLineChart
import com.fidluc.moneymanager.core.ui.components.SectionHeader
import com.fidluc.moneymanager.core.ui.privacy.FinancialPrivacyFormatter
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.core.utils.screenListContentPadding
import com.fidluc.moneymanager.feature.analytics.ExpandedTrendDetail
import com.fidluc.moneymanager.feature.analytics.MonthlyTrendPoint
import com.fidluc.moneymanager.feature.analytics.PeriodComparisonUiState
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
import java.util.Locale

private val TnumTextStyle = TextStyle(fontFeatureSettings = "tnum")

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

    val bottomAxisFormatter = remember(state.trendPoints) {
        CartesianValueFormatter { _, x, _ ->
            state.trendPoints.getOrNull(x.toInt())?.monthLabel ?: ""
        }
    }
    val verticalAxisFormatter = remember(formatter) {
        CartesianValueFormatter { _, y, _ -> formatter.formatOverview(y) }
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
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            FilterChip(
                                selected = chartMode == TrendsChartMode.BAR,
                                onClick = { chartMode = TrendsChartMode.BAR },
                                label = { Text("Bar", fontSize = 11.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer
                                ),
                                modifier = Modifier.height(30.dp)
                            )
                            FilterChip(
                                selected = chartMode == TrendsChartMode.LINE,
                                onClick = { chartMode = TrendsChartMode.LINE },
                                enabled = canShowLineChart,
                                label = { Text("Line", fontSize = 11.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer
                                ),
                                modifier = Modifier.height(30.dp)
                            )
                            FilterChip(
                                selected = chartMode == TrendsChartMode.COMBO,
                                onClick = { chartMode = TrendsChartMode.COMBO },
                                enabled = canShowLineChart,
                                label = { Text("Combo", fontSize = 11.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer
                                ),
                                modifier = Modifier.height(30.dp)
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
                                .height(180.dp),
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
                            chartHeight = 195.dp,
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
                            chartHeight = 195.dp,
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
                            chartHeight = 195.dp,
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
                key = { idx, point -> "trend_${point.monthKey.ifBlank { idx.toString() }}" }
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
                                            modifier = Modifier.height(28.dp)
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
                                                maxLines = 1,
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
                                                maxLines = 1,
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
        val options = remember {
            listOf(
                TrendsTimeframe.THREE_M to "3M",
                TrendsTimeframe.SIX_M to "6M",
                TrendsTimeframe.TWELVE_M to "12M",
                TrendsTimeframe.FY to "FY",
                TrendsTimeframe.CUSTOM to "Custom"
            )
        }
        options.forEach { (tf, label) ->
            FilterChip(
                selected = selected == tf,
                onClick = {
                    if (tf == TrendsTimeframe.CUSTOM) onRequestCustomRange() else onSelectTimeframe(
                        tf
                    )
                },
                label = { Text(label, fontSize = 11.sp) },
                trailingIcon = if (tf == TrendsTimeframe.CUSTOM) {
                    {
                        Icon(
                            Icons.Default.DateRange,
                            contentDescription = null,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                } else null,
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer
                ),
                modifier = Modifier.height(30.dp)
            )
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

@Composable
private fun ComparePeriodsCard(
    trendPoints: List<MonthlyTrendPoint>,
    customComparison: PeriodComparisonUiState?,
    formatter: FinancialPrivacyFormatter,
    onRequestCustomComparison: () -> Unit,
    onRequestEditCompareA: () -> Unit,
    onRequestEditCompareB: () -> Unit,
    onClearCustomComparison: () -> Unit
) {
    val finColors = MaterialTheme.financialColors
    var indexA by rememberSaveable(trendPoints.size) {
        mutableIntStateOf((trendPoints.lastIndex).coerceAtLeast(0))
    }
    var indexB by rememberSaveable(trendPoints.size) {
        mutableIntStateOf((trendPoints.lastIndex - 1).coerceAtLeast(0))
    }

    val isCustom = customComparison != null
    val incomeDelta: Double
    val expenseDelta: Double
    val netDelta: Double
    val rateDeltaText: String
    val rateDeltaPositive: Boolean

    if (isCustom && customComparison != null) {
        incomeDelta = customComparison.incomeDelta
        expenseDelta = customComparison.expenseDelta
        netDelta = customComparison.netDelta
        rateDeltaText = customComparison.formattedRateDelta
        rateDeltaPositive = customComparison.rateDeltaPp >= 0.0
    } else if (trendPoints.size >= 2) {
        val safeA = indexA.coerceIn(0, trendPoints.lastIndex)
        val safeB = indexB.coerceIn(0, trendPoints.lastIndex)
        val pointA = trendPoints[safeA]
        val pointB = trendPoints[safeB]
        incomeDelta = pointA.income - pointB.income
        expenseDelta = pointA.expenses - pointB.expenses
        netDelta = pointA.netSurplus - pointB.netSurplus
        val srDelta = pointA.savingsRate - pointB.savingsRate
        rateDeltaText =
            "${if (srDelta > 0) "+" else ""}${String.format(Locale.US, "%.1f pp", srDelta)}"
        rateDeltaPositive = srDelta >= 0.0
    } else {
        return
    }

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "COMPARE PERIODS",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    letterSpacing = 1.sp
                )
                TextButton(
                    onClick = {
                        if (isCustom) onClearCustomComparison() else onRequestCustomComparison()
                    },
                    modifier = Modifier.height(28.dp)
                ) {
                    Text(
                        text = if (isCustom) "Reset to Months" else "Custom A vs B",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            if (isCustom && customComparison != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        onClick = onRequestEditCompareA,
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = customComparison.labelA,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                        )
                    }
                    Text(
                        text = "vs",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Surface(
                        onClick = onRequestEditCompareB,
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = customComparison.labelB,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                        )
                    }
                }
            } else {
                val safeA = indexA.coerceIn(0, trendPoints.lastIndex)
                val safeB = indexB.coerceIn(0, trendPoints.lastIndex)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    MonthPickerChip(
                        label = trendPoints[safeA].monthLabel,
                        trendPoints = trendPoints,
                        onSelectIndex = { indexA = it },
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "vs",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    MonthPickerChip(
                        label = trendPoints[safeB].monthLabel,
                        trendPoints = trendPoints,
                        onSelectIndex = { indexB = it },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                CompareDeltaMetric(
                    title = "Income",
                    value = "${if (incomeDelta > 0) "+" else ""}${
                        formatter.formatOverview(
                            incomeDelta
                        )
                    }",
                    color = if (incomeDelta >= 0.0) finColors.income else finColors.expense,
                    modifier = Modifier.weight(1f)
                )
                CompareDeltaMetric(
                    title = "Expenses",
                    value = "${if (expenseDelta > 0) "+" else ""}${
                        formatter.formatOverview(
                            expenseDelta
                        )
                    }",
                    color = if (expenseDelta <= 0.0) finColors.income else finColors.expense,
                    modifier = Modifier.weight(1f)
                )
                CompareDeltaMetric(
                    title = "Net",
                    value = "${if (netDelta > 0) "+" else ""}${formatter.formatOverview(netDelta)}",
                    color = if (netDelta >= 0.0) finColors.income else finColors.expense,
                    modifier = Modifier.weight(1f)
                )
                CompareDeltaMetric(
                    title = "Rate",
                    value = rateDeltaText,
                    color = if (rateDeltaPositive) finColors.income else finColors.expense,
                    modifier = Modifier.weight(1f)
                )
            }

            if (isCustom && customComparison != null && customComparison.topMovers.isNotEmpty()) {
                Spacer(modifier = Modifier.height(10.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "TOP CATEGORY SHIFTS",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 10.sp,
                    letterSpacing = 0.8.sp
                )
                Spacer(modifier = Modifier.height(4.dp))
                customComparison.topMovers.forEach { mover ->
                    val sign = if (mover.deltaAmount > 0) "+" else ""
                    val moverColor =
                        if (mover.deltaAmount <= 0.0) finColors.income else finColors.expense
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = mover.categoryName,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "$sign${formatter.formatOverview(mover.deltaAmount)}",
                            style = MaterialTheme.typography.bodySmall.merge(TnumTextStyle),
                            fontWeight = FontWeight.SemiBold,
                            color = moverColor
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MonthPickerChip(
    label: String,
    trendPoints: List<MonthlyTrendPoint>,
    onSelectIndex: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier = modifier) {
        Surface(
            onClick = { expanded = true },
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(
                1.dp,
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
            ),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Icon(
                    imageVector = Icons.Default.KeyboardArrowDown,
                    contentDescription = "Select month",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
        if (expanded) {
            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false }
            ) {
                trendPoints.forEachIndexed { idx, point ->
                    DropdownMenuItem(
                        text = { Text(point.monthLabel) },
                        onClick = {
                            onSelectIndex(idx)
                            expanded = false
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun CompareDeltaMetric(
    title: String,
    value: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier, horizontalAlignment = Alignment.Start) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge.merge(
                TextStyle(fontFeatureSettings = "tnum")
            ),
            fontWeight = FontWeight.Bold,
            color = color,
            maxLines = 1,
            softWrap = false
        )
    }
}


