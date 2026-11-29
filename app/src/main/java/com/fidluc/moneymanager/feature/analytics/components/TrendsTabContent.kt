package com.fidluc.moneymanager.feature.analytics.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.core.ui.charts.VisoColumnChart
import com.fidluc.moneymanager.core.ui.components.SectionHeader
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.core.utils.screenListContentPadding
import com.fidluc.moneymanager.feature.analytics.StatsTrendsUiState
import com.fidluc.moneymanager.ui.theme.financialColors
import com.patrykandpatrick.vico.compose.cartesian.data.CartesianChartModelProducer
import com.patrykandpatrick.vico.compose.cartesian.data.CartesianValueFormatter
import com.patrykandpatrick.vico.compose.cartesian.data.columnModel
import com.patrykandpatrick.vico.compose.cartesian.layer.ColumnCartesianLayer
import com.patrykandpatrick.vico.compose.common.Fill
import com.patrykandpatrick.vico.compose.common.component.rememberLineComponent

/**
 * Trends Tab Content: 6-Month Historical Arc with grouped Vico bar chart,
 * 6-month averages summary, and monthly savings-rate rows.
 */
@Composable
fun TrendsTabContent(
    modifier: Modifier = Modifier,
    state: StatsTrendsUiState
) {
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors

    if (state.isLoading) {
        Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }

    val modelProducer = remember { CartesianChartModelProducer() }

    LaunchedEffect(state.trendPoints) {
        if (state.trendPoints.isNotEmpty()) {
            modelProducer.runTransaction {
                columnModel {
                    series(state.trendPoints.map { it.income })
                    series(state.trendPoints.map { it.expenses })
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
    val bottomAxisFormatter = remember(state.trendPoints) {
        CartesianValueFormatter { _, x, _ ->
            state.trendPoints.getOrNull(x.toInt())?.monthLabel ?: ""
        }
    }
    val verticalAxisFormatter = remember(formatter) {
        CartesianValueFormatter { _, y, _ -> formatter.formatOverview(y) }
    }

    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(16.dp),
        contentPadding = screenListContentPadding(hasFab = false),
        modifier = modifier.fillMaxSize()
    ) {
        item(key = "trends_chart_header") {
            SectionHeader(
                title = "Income vs Expenses",
                badgeText = "Last 6 Months",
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
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(finColors.income)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Income",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = finColors.income,
                            fontSize = 11.sp
                        )
                        Spacer(modifier = Modifier.width(14.dp))
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(finColors.expense)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Expenses",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = finColors.expense,
                            fontSize = 11.sp
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    val hasData = state.trendPoints.any { it.income > 0.0 || it.expenses > 0.0 }
                    if (!hasData) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(180.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "No income or expense records found for the past 6 months.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        VisoColumnChart(
                            modelProducer = modelProducer,
                            columnProvider = columnProvider,
                            columnCollectionSpacing = 12.dp,
                            horizontalAxisValueFormatter = bottomAxisFormatter,
                            verticalAxisValueFormatter = verticalAxisFormatter,
                            chartHeight = 190.dp,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }

        item(key = "trends_six_month_summary") {
            TrendsSummaryCard(state = state, formatter = formatter)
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
                        text = "No historical monthly points available.",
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
                TrendMonthRowCard(
                    point = point,
                    isBest = index == state.bestSavingsMonthIndex && point.savingsRate > 0.0,
                    isWorst = index == state.worstSavingsMonthIndex && point.savingsRate < 50.0,
                    formatter = formatter
                )
            }
        }
    }
}
