package com.fidluc.moneymanager.feature.envelopes

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.SuggestionChipDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material.icons.Icons
import com.fidluc.moneymanager.core.ui.icons.ChevronLeft
import com.fidluc.moneymanager.core.ui.icons.ChevronRight
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.ui.theme.financialColors
import kotlin.math.max

/**
 * Trends Tab composable featuring Month Switcher, Month-over-Month Cashflow KPIs with delta badges,
 * Top 5 Expense Categories dual-bar comparisons, and Credit Card Utilization widget.
 */
@Composable
fun TrendsTabContent(
    trendsData: MonthTrendsData,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onCurrentMonth: () -> Unit,
    modifier: Modifier = Modifier
) {
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 1. Month Switcher & Progress Header
        item {
            MonthSwitcherHeader(
                monthTitle = trendsData.monthTitle,
                isCurrentMonth = trendsData.isCurrentMonth,
                dayProgressText = trendsData.dayProgressText,
                isEmptyMonth = trendsData.isEmptyMonth,
                onPrevious = onPreviousMonth,
                onNext = onNextMonth,
                onToday = onCurrentMonth
            )
        }

        // 2. Month-over-Month Cashflow Hero Card
        item {
            CashflowMomHeroCard(
                trendsData = trendsData,
                formattedIncome = formatter.format(trendsData.currentIncome),
                formattedExpense = formatter.format(trendsData.currentExpense),
                formattedNet = formatter.format(trendsData.currentNet)
            )
        }

        // 3. Top 5 Expense Categories Dual Horizontal Bars
        item {
            TopCategoriesComparisonCard(
                topCategories = trendsData.topCategories
            )
        }

        // 4. Conditional Credit Card Utilization Meter
        if (trendsData.creditCardUtilization.hasCards) {
            item {
                CreditCardUtilizationCard(
                    utilization = trendsData.creditCardUtilization
                )
            }
        }
    }
}

@Composable
private fun MonthSwitcherHeader(
    monthTitle: String,
    isCurrentMonth: Boolean,
    dayProgressText: String,
    isEmptyMonth: Boolean,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onToday: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = CardDefaults.outlinedCardBorder()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onPrevious, modifier = Modifier.size(36.dp)) {
                    Icon(
                        imageVector = Icons.Outlined.ChevronLeft,
                        contentDescription = "Previous Month",
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
                Spacer(modifier = Modifier.width(4.dp))
                Column {
                    Text(
                        text = monthTitle,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = if (isEmptyMonth) "Empty Month" else dayProgressText,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isEmptyMonth) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.primary
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                if (!isCurrentMonth) {
                    SuggestionChip(
                        onClick = onToday,
                        label = { Text("Today", fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                        modifier = Modifier.height(28.dp),
                        colors = SuggestionChipDefaults.suggestionChipColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                        )
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                }
                IconButton(onClick = onNext, modifier = Modifier.size(36.dp)) {
                    Icon(
                        imageVector = Icons.Outlined.ChevronRight,
                        contentDescription = "Next Month",
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}

@Composable
private fun CashflowMomHeroCard(
    trendsData: MonthTrendsData,
    formattedIncome: String,
    formattedExpense: String,
    formattedNet: String
) {
    val finColors = MaterialTheme.financialColors

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = CardDefaults.outlinedCardBorder()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = "Monthly Performance",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // Top Row: Income vs Expense
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                // Income Column
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Income", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
                    Text(
                        text = "+$formattedIncome",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = finColors.income
                    )
                    DeltaBadge(
                        deltaPercent = trendsData.incomeDeltaPercent,
                        isPositiveGood = true
                    )
                }

                // Expense Column
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Expense", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
                    Text(
                        text = "-$formattedExpense",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = finColors.expense
                    )
                    DeltaBadge(
                        deltaPercent = trendsData.expenseDeltaPercent,
                        isPositiveGood = false
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f), thickness = 0.5.dp)

            // Bottom Row: Net Cash Flow & Savings Rate
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                // Net Cash Flow
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Net Cash Flow", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
                    Text(
                        text = formattedNet,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (trendsData.currentNet >= 0.0) finColors.income else finColors.expense
                    )
                    Text(
                        text = if (trendsData.currentNet >= 0.0) "Net Positive" else "Net Deficit",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (trendsData.currentNet >= 0.0) finColors.income else finColors.expense
                    )
                }

                // Savings Rate
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Savings Rate", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
                    Text(
                        text = String.format(java.util.Locale.US, "%.1f%%", trendsData.currentSavingsRate),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (trendsData.currentSavingsRate >= 0.0) finColors.walletBlue else finColors.expense
                    )
                    val deltaPts = trendsData.savingsRateDeltaPoints
                    val deltaPrefix = if (deltaPts >= 0.0) "↑ +" else "↓ "
                    Text(
                        text = "$deltaPrefix${String.format(java.util.Locale.US, "%.1f", deltaPts)}% pts",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (deltaPts >= 0.0) finColors.income else finColors.expense
                    )
                }
            }
        }
    }
}

@Composable
private fun DeltaBadge(
    deltaPercent: Double?,
    isPositiveGood: Boolean
) {
    val finColors = MaterialTheme.financialColors

    if (deltaPercent == null) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(4.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                .padding(horizontal = 6.dp, vertical = 2.dp)
        ) {
            Text("0.0%", fontSize = 10.sp, color = MaterialTheme.colorScheme.outline)
        }
        return
    }

    val isGood = if (isPositiveGood) deltaPercent >= 0.0 else deltaPercent <= 0.0
    val badgeColor = if (isGood) finColors.income else finColors.expense
    val prefix = if (deltaPercent >= 0.0) "↑ +" else "↓ "
    val text = "$prefix${String.format(java.util.Locale.US, "%.1f", deltaPercent)}% vs last mo"

    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(badgeColor.copy(alpha = 0.12f))
            .padding(horizontal = 6.dp, vertical = 2.dp)
    ) {
        Text(
            text = text,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            color = badgeColor
        )
    }
}

@Composable
private fun TopCategoriesComparisonCard(
    topCategories: List<CategoryTrendItem>
) {
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = CardDefaults.outlinedCardBorder()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "Top Expense Categories (vs Last Month)",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (topCategories.isEmpty()) {
                Text(
                    text = "No category expense recorded this month",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.outline,
                    modifier = Modifier.padding(vertical = 8.dp)
                )
            } else {
                val maxAmount = topCategories.maxOfOrNull { max(it.currentAmount, it.previousAmount) } ?: 1.0

                topCategories.forEach { item ->
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        // Title row: Category Name & Delta %
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = item.categoryName,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            if (item.isNew) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(finColors.expense.copy(alpha = 0.12f))
                                        .padding(horizontal = 5.dp, vertical = 1.dp)
                                ) {
                                    Text("New", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = finColors.expense)
                                }
                            } else if (item.deltaPercent != null) {
                                val isHigher = item.deltaPercent >= 0.0
                                val color = if (isHigher) finColors.expense else finColors.income
                                val prefix = if (isHigher) "↑ +" else "↓ "
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(color.copy(alpha = 0.12f))
                                        .padding(horizontal = 5.dp, vertical = 1.dp)
                                ) {
                                    Text(
                                        text = "$prefix${String.format(java.util.Locale.US, "%.1f", item.deltaPercent)}%",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = color
                                    )
                                }
                            }
                        }

                        // Bar 1: Current Month
                        val currentFraction = (item.currentAmount / maxAmount).toFloat().coerceIn(0f, 1f)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            LinearProgressIndicator(
                                progress = { currentFraction },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(4.dp)),
                                color = finColors.expense,
                                trackColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                            )
                            Text(
                                text = formatter.format(item.currentAmount),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }

                        // Bar 2: Previous Month (Dimmed)
                        val prevFraction = (item.previousAmount / maxAmount).toFloat().coerceIn(0f, 1f)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            LinearProgressIndicator(
                                progress = { prevFraction },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(5.dp)
                                    .clip(RoundedCornerShape(3.dp)),
                                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f),
                                trackColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.2f)
                            )
                            Text(
                                text = formatter.format(item.previousAmount),
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.outline
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CreditCardUtilizationCard(
    utilization: CreditCardAggregateUtilization
) {
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors

    val pct = utilization.utilizationPercent
    val (statusLabel, statusColor) = when {
        pct < 30.0 -> "Optimal (<30%)" to finColors.income
        pct <= 50.0 -> "Moderate (30-50%)" to finColors.gold
        else -> "High (>50%)" to finColors.expense
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = CardDefaults.outlinedCardBorder()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Credit Card Utilization",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(statusColor.copy(alpha = 0.15f))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = statusLabel,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = statusColor
                    )
                }
            }

            // Progress Bar
            val fraction = (pct / 100.0).toFloat().coerceIn(0f, 1f)
            LinearProgressIndicator(
                progress = { fraction },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(10.dp)
                    .clip(RoundedCornerShape(5.dp)),
                color = statusColor,
                trackColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
            )

            // Balance vs Limit detail
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "${String.format(java.util.Locale.US, "%.1f", pct)}% used",
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    color = statusColor
                )
                Text(
                    text = "${formatter.format(utilization.totalUsed)} of ${formatter.format(utilization.totalLimit)}",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
