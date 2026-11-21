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
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.core.ui.charts.VisoColumnChart
import com.fidluc.moneymanager.core.ui.components.SectionHeader
import com.fidluc.moneymanager.core.ui.privacy.LocalCurrencySymbol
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
import java.util.Locale

/**
 * Trends Tab Content: 6-Month Historical Arc.
 * Features:
 * - Vico Grouped Bar Chart: Income (green) vs Expenses (rose) side-by-side across 6 months
 * - Color-coded series legend
 * - 6-Month Savings Rate History breakdown with Best and Watch month badges
 */
@Composable
fun TrendsTabContent(
    modifier: Modifier = Modifier,
    state: StatsTrendsUiState
) {
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors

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
            val idx = x.toInt()
            state.trendPoints.getOrNull(idx)?.monthLabel ?: ""
        }
    }

    val currencySymbol = LocalCurrencySymbol.current
    val verticalAxisFormatter = remember(currencySymbol) {
        CartesianValueFormatter { _, y, _ ->
            when {
                y >= 1_000_000 -> "$currencySymbol${
                    String.format(
                        Locale.US,
                        "%.1fM",
                        y / 1_000_000.0
                    )
                }"

                y >= 1_000 -> "$currencySymbol${(y / 1_000).toInt()}k"
                y == 0.0 -> "${currencySymbol}0"
                else -> "$currencySymbol${y.toInt()}"
            }
        }
    }

    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(16.dp),
        contentPadding = screenListContentPadding(hasFab = false),
        modifier = modifier.fillMaxSize()
    ) {
        // 1. Chart Section Header
        item(key = "trends_chart_header") {
            SectionHeader(
                title = "Income vs Expenses",
                badgeText = "Last 6 Months",
                badgeColor = finColors.walletBlue
            )
        }

        // 2. Vico Grouped Column Chart Card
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
                    // Legend Row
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

        // 3. Savings Rate History Header
        item(key = "trends_savings_header") {
            SectionHeader(
                title = "Savings Rate Arc",
                badgeText = "Retention %",
                badgeColor = finColors.income
            )
        }

        // 4. Monthly Savings Rate Rows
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
                key = { _, point -> "trend_${point.monthLabel}" }
            ) { index, point ->
                val isBest = index == state.bestSavingsMonthIndex && point.savingsRate > 0.0
                val isWorst = index == state.worstSavingsMonthIndex && point.savingsRate < 50.0

                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(
                        1.dp,
                        when {
                            isBest -> finColors.gold.copy(alpha = 0.5f)
                            isWorst -> finColors.expense.copy(alpha = 0.35f)
                            else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                        }
                    ),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = point.monthLabel,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )

                                if (isBest) {
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = finColors.gold.copy(alpha = 0.15f)
                                    ) {
                                        Text(
                                            text = "Best",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = finColors.gold,
                                            fontSize = 10.sp,
                                            modifier = Modifier.padding(
                                                horizontal = 6.dp,
                                                vertical = 2.dp
                                            )
                                        )
                                    }
                                } else if (isWorst) {
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = finColors.expense.copy(alpha = 0.15f)
                                    ) {
                                        Text(
                                            text = "Lowest",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = finColors.expense,
                                            fontSize = 10.sp,
                                            modifier = Modifier.padding(
                                                horizontal = 6.dp,
                                                vertical = 2.dp
                                            )
                                        )
                                    }
                                }
                            }

                            Text(
                                text = String.format(Locale.US, "%.1f%% Saved", point.savingsRate),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = if (point.savingsRate >= 20.0) finColors.income else if (point.savingsRate >= 10.0) finColors.gold else finColors.expense
                            )
                        }

                        Spacer(modifier = Modifier.height(4.dp))

                        Text(
                            text = "Earned ${formatter.formatOverview(point.income)} · Spent ${
                                formatter.formatOverview(
                                    point.expenses
                                )
                            }",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        val progressFraction =
                            (point.savingsRate / 100.0).toFloat().coerceIn(0f, 1f)
                        val barColor = when {
                            point.savingsRate >= 20.0 -> finColors.income
                            point.savingsRate >= 10.0 -> finColors.gold
                            else -> finColors.expense
                        }

                        LinearProgressIndicator(
                            progress = { progressFraction },
                            color = barColor,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp))
                        )
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(72.dp)) }
    }
}

