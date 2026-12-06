package com.fidluc.moneymanager.feature.analytics.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.core.ui.components.AccountAvatar
import com.fidluc.moneymanager.core.ui.components.StatCard
import com.fidluc.moneymanager.core.ui.icons.ChevronRight
import com.fidluc.moneymanager.core.ui.privacy.FinancialPrivacyFormatter
import com.fidluc.moneymanager.feature.analytics.CategoryBreakdownItem
import com.fidluc.moneymanager.feature.analytics.StatsBreakdownUiState
import com.fidluc.moneymanager.ui.theme.financialColors
import java.util.Locale

@Composable
internal fun BreakdownSummaryRowOne(
    state: StatsBreakdownUiState,
    isExpenseMode: Boolean,
    formatter: FinancialPrivacyFormatter
) {
    val finColors = MaterialTheme.financialColors
    Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Max)
    ) {
        StatCard(
            title = if (isExpenseMode) "Total Spent" else "Total Inflow",
            value = formatter.formatOverview(state.totalAmount),
            containerColor = if (isExpenseMode) finColors.expense.copy(alpha = 0.12f) else finColors.income.copy(
                alpha = 0.12f
            ),
            contentColor = if (isExpenseMode) finColors.expense else finColors.income,
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
        )

        val topCat = state.items.firstOrNull()
        StatCard(
            title = if (isExpenseMode) "Top Category" else "Primary Source",
            value = topCat?.categoryName ?: "N/A",
            unit = topCat?.let { String.format(Locale.US, "%.1f%% of total", it.percentage) },
            containerColor = finColors.gold.copy(alpha = 0.12f),
            contentColor = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
        )
    }
}

@Composable
internal fun BreakdownSummaryRowTwo(
    state: StatsBreakdownUiState,
    isExpenseMode: Boolean,
    formatter: FinancialPrivacyFormatter
) {
    val finColors = MaterialTheme.financialColors
    Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Max)
    ) {
        val isSurplus = state.netBalance >= 0.0
        val netColor = if (isSurplus) finColors.income else finColors.expense
        val netSign = if (isSurplus && state.netBalance > 0.0) "+" else ""

        StatCard(
            title = "Net Balance",
            value = "$netSign${formatter.formatOverview(state.netBalance)}",
            unit = if (isSurplus) "Monthly Surplus" else "Monthly Deficit",
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = netColor,
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
        )

        val dailyAverage = if (isExpenseMode) {
            state.avgDailySpend
        } else {
            state.monthlyIncome / state.daysInMonth.coerceAtLeast(1)
        }
        StatCard(
            title = if (isExpenseMode) "Avg Daily Burn" else "Avg Daily Inflow",
            value = "${formatter.formatOverview(dailyAverage)}/day",
            unit = "Over ${state.daysInMonth} days",
            containerColor = finColors.walletBlue.copy(alpha = 0.12f),
            contentColor = finColors.walletBlue,
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
        )
    }
}

@Composable
internal fun CategoryBreakdownRowCard(
    cat: CategoryBreakdownItem,
    barColor: Color,
    isExpenseMode: Boolean,
    formatter: FinancialPrivacyFormatter,
    onClick: () -> Unit
) {
    val finColors = MaterialTheme.financialColors
    Card(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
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
                    AccountAvatar(name = cat.categoryName, size = 38.dp)
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = cat.categoryName,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${cat.transactionCount} transactions",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = formatter.format(cat.totalAmount),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (isExpenseMode) finColors.expense else finColors.income,
                        maxLines = 1,
                        softWrap = false
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(
                        imageVector = Icons.Outlined.ChevronRight,
                        contentDescription = "View transactions",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val deltaStr = when {
                    cat.deltaPctVsPrev > 0 -> String.format(
                        Locale.US,
                        "+%.1f%% vs prev",
                        cat.deltaPctVsPrev
                    )

                    cat.deltaPctVsPrev < 0 -> String.format(
                        Locale.US,
                        "%.1f%% vs prev",
                        cat.deltaPctVsPrev
                    )

                    else -> "No change"
                }
                val deltaColor = when {
                    cat.deltaPctVsPrev > 0 -> if (isExpenseMode) finColors.expense else finColors.income
                    cat.deltaPctVsPrev < 0 -> if (isExpenseMode) finColors.income else finColors.expense
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                }

                Text(
                    text = deltaStr,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    color = deltaColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )

                Text(
                    text = String.format(Locale.US, "%.1f%%", cat.percentage),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    softWrap = false
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            LinearProgressIndicator(
                progress = { (cat.percentage / 100.0).toFloat().coerceIn(0f, 1f) },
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
