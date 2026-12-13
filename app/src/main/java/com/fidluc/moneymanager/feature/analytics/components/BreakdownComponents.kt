package com.fidluc.moneymanager.feature.analytics.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.core.ui.components.AccountAvatar
import com.fidluc.moneymanager.core.ui.icons.ChevronRight
import com.fidluc.moneymanager.core.ui.privacy.FinancialPrivacyFormatter
import com.fidluc.moneymanager.feature.analytics.BreakdownDomain
import com.fidluc.moneymanager.feature.analytics.CategoryBreakdownItem
import com.fidluc.moneymanager.feature.analytics.StatsBreakdownUiState
import com.fidluc.moneymanager.ui.theme.financialColors
import java.util.Locale

private val TnumTextStyle = TextStyle(fontFeatureSettings = "tnum")

@Composable
internal fun BreakdownHeroSummaryCard(
    state: StatsBreakdownUiState,
    topItems: List<CategoryBreakdownItem>,
    tailTotalAmount: Double,
    barColors: List<Color>,
    otherColor: Color,
    isExpenseMode: Boolean,
    formatter: FinancialPrivacyFormatter,
    onToggleDomain: (BreakdownDomain) -> Unit
) {
    val finColors = MaterialTheme.financialColors
    val accentColor = if (isExpenseMode) finColors.expense else finColors.income

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            // Segmented domain toggle inside theme-adaptive track
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.08f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    DomainSegmentPill(
                        label = "Expenses",
                        amount = formatter.formatOverview(state.monthlyExpenses),
                        selected = isExpenseMode,
                        selectedTextColor = finColors.expense,
                        onClick = { onToggleDomain(BreakdownDomain.EXPENSES) },
                        modifier = Modifier.weight(1f)
                    )
                    DomainSegmentPill(
                        label = "Income",
                        amount = formatter.formatOverview(state.monthlyIncome),
                        selected = !isExpenseMode,
                        selectedTextColor = finColors.income,
                        onClick = { onToggleDomain(BreakdownDomain.INCOME) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Total + Top Category share
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isExpenseMode) "Total Spent" else "Total Inflow",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = formatter.format(state.totalAmount),
                        style = MaterialTheme.typography.headlineSmall.merge(TnumTextStyle),
                        fontWeight = FontWeight.Bold,
                        color = accentColor,
                        maxLines = 1,
                        softWrap = false
                    )
                    if (state.formattedTotalDelta.isNotBlank() && state.totalDeltaPct != null) {
                        val deltaColor = if (isExpenseMode) {
                            if (state.totalDeltaPct <= 0.0) finColors.income else finColors.expense
                        } else {
                            if (state.totalDeltaPct >= 0.0) finColors.income else finColors.expense
                        }
                        Text(
                            text = state.formattedTotalDelta,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Medium,
                            color = deltaColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    state.projectedTotal?.let { projected ->
                        val paceStr = buildString {
                            append("On pace: ")
                            append(formatter.formatOverview(projected))
                            state.paceDeltaPct?.let { pace ->
                                val sign = if (pace > 0.0) "+" else ""
                                append(" (")
                                append(sign)
                                append(String.format(Locale.US, "%.0f%%", pace))
                                append(" vs same day)")
                            }
                        }
                        Text(
                            text = paceStr,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                val topCat = state.items.firstOrNull()
                if (topCat != null) {
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = if (isExpenseMode) "Top Category" else "Top Source",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "${topCat.categoryName} (${
                                String.format(
                                    Locale.US,
                                    "%.0f%%",
                                    topCat.percentage
                                )
                            })",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Proportional 100% Stacked Segment Bar (no pie/donut)
            if (state.totalAmount > 0.0 && topItems.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    topItems.forEachIndexed { idx, item ->
                        val weight =
                            (item.totalAmount / state.totalAmount).toFloat().coerceAtLeast(0.02f)
                        Box(
                            modifier = Modifier
                                .weight(weight)
                                .fillMaxHeight()
                                .background(barColors[idx % barColors.size])
                        )
                    }
                    if (tailTotalAmount > 0.0) {
                        val tailWeight =
                            (tailTotalAmount / state.totalAmount).toFloat().coerceAtLeast(0.02f)
                        Box(
                            modifier = Modifier
                                .weight(tailWeight)
                                .fillMaxHeight()
                                .background(otherColor)
                        )
                    }
                }
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                )
            }

            Spacer(modifier = Modifier.height(14.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
            Spacer(modifier = Modifier.height(12.dp))

            // 2 inline metrics: Net Balance (softened to Outflow MTD if ongoing & no income yet) & Daily Avg
            val isOngoingAwaitingIncome =
                state.isOngoing && state.monthlyIncome == 0.0 && state.netBalance < 0.0
            val isSurplus = state.netBalance >= 0.0
            val netColor = when {
                isOngoingAwaitingIncome -> MaterialTheme.colorScheme.onSurface
                isSurplus -> finColors.income
                else -> finColors.expense
            }
            val netSign = if (isSurplus && state.netBalance > 0.0) "+" else ""
            val netLabel = when {
                isOngoingAwaitingIncome -> "Outflow MTD"
                isSurplus -> "Net Surplus"
                else -> "Net Deficit"
            }
            val dailyAvg = if (isExpenseMode) {
                state.avgDailySpend
            } else {
                state.monthlyIncome / state.daysInMonth.coerceAtLeast(1)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = netLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "$netSign${formatter.formatOverview(state.netBalance)}",
                        style = MaterialTheme.typography.titleSmall.merge(TnumTextStyle),
                        fontWeight = FontWeight.Bold,
                        color = netColor,
                        maxLines = 1,
                        softWrap = false
                    )
                }

                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = if (isExpenseMode) "Daily Avg" else "Daily Inflow",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "${formatter.formatOverview(dailyAvg)}/day",
                        style = MaterialTheme.typography.titleSmall.merge(TnumTextStyle),
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            if (state.investedTotal > 0.0 || state.debtPaidTotal > 0.0) {
                Spacer(modifier = Modifier.height(10.dp))
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (state.investedTotal > 0.0) {
                            Text(
                                text = "Invested: ${formatter.formatOverview(state.investedTotal)}",
                                style = MaterialTheme.typography.labelSmall.merge(TnumTextStyle),
                                fontWeight = FontWeight.SemiBold,
                                color = finColors.income
                            )
                        }
                        if (state.debtPaidTotal > 0.0) {
                            Text(
                                text = "Debt Paid: ${formatter.formatOverview(state.debtPaidTotal)}",
                                style = MaterialTheme.typography.labelSmall.merge(TnumTextStyle),
                                fontWeight = FontWeight.SemiBold,
                                color = finColors.walletBlue
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DomainSegmentPill(
    label: String,
    amount: String,
    selected: Boolean,
    selectedTextColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(9.dp),
        color = if (selected) selectedTextColor.copy(alpha = 0.14f) else Color.Transparent,
        border = if (selected) BorderStroke(1.dp, selectedTextColor.copy(alpha = 0.50f)) else null,
        shadowElevation = 0.dp,
        modifier = modifier
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "$label · $amount",
                style = MaterialTheme.typography.labelMedium.merge(
                    TextStyle(fontFeatureSettings = "tnum")
                ),
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) selectedTextColor else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
internal fun CategoryBreakdownRow(
    cat: CategoryBreakdownItem,
    barColor: Color,
    isExpenseMode: Boolean,
    isHighlighted: Boolean,
    formatter: FinancialPrivacyFormatter,
    onClick: () -> Unit
) {
    val finColors = MaterialTheme.financialColors
    val bgColor = if (isHighlighted) {
        MaterialTheme.colorScheme.surfaceContainerLow
    } else {
        Color.Transparent
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(bgColor)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp)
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
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(barColor)
                )
                Spacer(modifier = Modifier.width(10.dp))
                AccountAvatar(name = cat.categoryName, size = 34.dp)
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = cat.categoryName,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = formatter.titleMaxLines,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${cat.transactionCount} transactions",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = formatter.subtitleMaxLines,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                if (cat.sparklinePoints.size >= 2) {
                    CategorySparkline(
                        points = cat.sparklinePoints,
                        color = barColor,
                        modifier = Modifier
                            .width(44.dp)
                            .height(18.dp)
                            .padding(end = 8.dp)
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = formatter.formatOverview(cat.totalAmount),
                        style = MaterialTheme.typography.titleSmall.merge(TnumTextStyle),
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        softWrap = false
                    )
                    Text(
                        text = cat.formattedPercentage.ifBlank {
                            String.format(Locale.US, "%.1f%%", cat.percentage)
                        },
                        style = MaterialTheme.typography.labelSmall.merge(TnumTextStyle),
                        color = if (isExpenseMode) finColors.expense else finColors.income,
                        maxLines = 1,
                        softWrap = false
                    )
                }
                Spacer(modifier = Modifier.width(4.dp))
                Icon(
                    imageVector = Icons.Outlined.ChevronRight,
                    contentDescription = "View transactions",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                    modifier = Modifier.size(16.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        LinearProgressIndicator(
            progress = { (cat.percentage / 100.0).toFloat().coerceIn(0f, 1f) },
            color = barColor,
            trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier
                .fillMaxWidth()
                .height(5.dp)
                .clip(RoundedCornerShape(3.dp))
        )

        if (cat.formattedDelta.isNotBlank() || cat.deltaPctVsPrev != 0.0) {
            Spacer(modifier = Modifier.height(4.dp))
            val deltaStr = cat.formattedDelta.ifBlank {
                if (cat.deltaPctVsPrev > 0) {
                    String.format(Locale.US, "+%.1f%% vs prev month", cat.deltaPctVsPrev)
                } else {
                    String.format(Locale.US, "%.1f%% vs prev month", cat.deltaPctVsPrev)
                }
            }
            val deltaColor = when {
                cat.isNewInPeriod -> MaterialTheme.colorScheme.primary
                cat.deltaPctVsPrev > 0 -> if (isExpenseMode) finColors.expense else finColors.income
                else -> if (isExpenseMode) finColors.income else finColors.expense
            }
            Text(
                text = deltaStr,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                color = deltaColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (cat.scaledBudget > 0.0 && isExpenseMode) {
            Spacer(modifier = Modifier.height(3.dp))
            val budgetColor = when {
                cat.isOverBudget -> finColors.expense
                cat.budgetRatio >= 0.85f -> finColors.gold
                else -> finColors.income
            }
            val pctUsed = (cat.budgetRatio * 100f).toInt()
            Text(
                text = "Budget: ${formatter.formatOverview(cat.totalAmount)} / ${
                    formatter.formatOverview(
                        cat.scaledBudget
                    )
                } ($pctUsed%)",
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                color = budgetColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun CategorySparkline(
    points: List<Double>,
    color: Color,
    modifier: Modifier = Modifier
) {
    if (points.size < 2) return
    val maxVal = remember(points) { points.maxOrNull()?.coerceAtLeast(1.0) ?: 1.0 }
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val step = w / (points.size - 1)
        val strokePx = 1.6.dp.toPx()
        for (i in 0 until points.lastIndex) {
            val x1 = i * step
            val y1 = h - ((points[i] / maxVal).toFloat().coerceIn(0f, 1f) * h)
            val x2 = (i + 1) * step
            val y2 = h - ((points[i + 1] / maxVal).toFloat().coerceIn(0f, 1f) * h)
            drawLine(
                color = color,
                start = Offset(x1, y1),
                end = Offset(x2, y2),
                strokeWidth = strokePx,
                cap = StrokeCap.Round
            )
        }
    }
}
