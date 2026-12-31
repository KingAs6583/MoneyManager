package com.fidluc.moneymanager.feature.analytics.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.core.ui.components.FinanceCard
import com.fidluc.moneymanager.core.ui.privacy.FinancialPrivacyFormatter
import com.fidluc.moneymanager.core.utils.formatFixed
import com.fidluc.moneymanager.feature.analytics.MonthlyTrendPoint
import com.fidluc.moneymanager.feature.analytics.StatsTrendsUiState
import com.fidluc.moneymanager.ui.theme.financialColors

@Composable
internal fun TrendsSummaryCard(
    state: StatsTrendsUiState,
    formatter: FinancialPrivacyFormatter
) {
    val finColors = MaterialTheme.financialColors
    FinanceCard(contentPadding = 14.dp, modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "AVG SPEND / MO",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = formatter.formatOverview(state.avgMonthlySpend),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                state.expenseVsPrevPct?.let { pct ->
                    val deltaColor = if (pct <= 0.0) finColors.income else finColors.expense
                    Text(
                        text = "${state.formattedExpenseVsPrev} vs prev",
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 11.sp,
                        color = deltaColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "AVG SAVED",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = state.formattedAvgSavingsRate.ifBlank {
                        "${formatFixed(state.avgSavingsRate, 1)}%"
                    },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = when {
                        state.avgSavingsRate >= 20.0 -> finColors.income
                        state.avgSavingsRate >= 10.0 -> finColors.gold
                        else -> finColors.expense
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                state.savingsVsAvgPp?.let { pp ->
                    val deltaColor = if (pp >= 0.0) finColors.income else finColors.expense
                    Text(
                        text = "${state.formattedSavingsVsAvg} vs avg",
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 11.sp,
                        color = deltaColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                Text(
                    text = "NET SURPLUS",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val surplusPrefix = if (state.netSixMonthSurplus > 0.0) "+" else ""
                Text(
                    text = "$surplusPrefix${formatter.formatOverview(state.netSixMonthSurplus)}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = if (state.netSixMonthSurplus >= 0.0) finColors.income else finColors.expense,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
internal fun TrendMonthRowCard(
    point: MonthlyTrendPoint,
    isBest: Boolean,
    isWorst: Boolean,
    formatter: FinancialPrivacyFormatter
) {
    val finColors = MaterialTheme.financialColors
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
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp)
                ) {
                    Text(
                        text = point.monthLabel,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        softWrap = false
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
                                fontSize = 11.sp,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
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
                                fontSize = 11.sp,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }

                Text(
                    text = point.formattedSavingsRate.ifBlank {
                        "${formatFixed(point.savingsRate, 1)}% Saved"
                    },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    softWrap = false,
                    color = when {
                        point.netSurplus < 0.0 -> finColors.expense
                        point.savingsRate >= 20.0 -> finColors.income
                        point.savingsRate >= 10.0 -> finColors.gold
                        else -> finColors.expense
                    }
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = "Earned ${formatter.formatOverview(point.income)} · Spent ${
                    formatter.formatOverview(point.expenses)
                }",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(8.dp))

            val isDeficit = point.netSurplus < 0.0
            val progressFraction = if (isDeficit && point.income > 0.0) {
                ((point.expenses - point.income) / point.income).toFloat().coerceIn(0.08f, 1f)
            } else if (isDeficit && point.expenses > 0.0) {
                1f
            } else {
                (point.savingsRate / 100.0).toFloat().coerceIn(0f, 1f)
            }
            val barColor = when {
                isDeficit -> finColors.expense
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
