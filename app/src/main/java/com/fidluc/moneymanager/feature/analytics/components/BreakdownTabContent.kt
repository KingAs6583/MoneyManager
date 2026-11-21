package com.fidluc.moneymanager.feature.analytics.components

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.core.ui.components.AccountAvatar
import com.fidluc.moneymanager.core.ui.components.StatCard
import com.fidluc.moneymanager.core.ui.icons.ChevronLeft
import com.fidluc.moneymanager.core.ui.icons.ChevronRight
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.core.utils.screenListContentPadding
import com.fidluc.moneymanager.feature.analytics.BreakdownDomain
import com.fidluc.moneymanager.feature.analytics.CategoryBreakdownItem
import com.fidluc.moneymanager.feature.analytics.StatsBreakdownUiState
import com.fidluc.moneymanager.ui.theme.financialColors
import java.util.Locale

/**
 * Breakdown Tab Content: Clean, chart-free monthly category breakdown.
 * Features:
 * - Local Month Stepper (< Previous | Month Year | Next >)
 * - Domain slicers (Expenses vs Income Streams)
 * - Summary cards (Total Spent/Income, Primary Category)
 * - Ranked category list with proportional LinearProgressIndicators and MoM deltas
 * - Non-destructive tap drilldown opening CategoryTransactionSheet
 */
@Composable
fun BreakdownTabContent(
    modifier: Modifier = Modifier,
    state: StatsBreakdownUiState,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onToggleDomain: (BreakdownDomain) -> Unit,
    onSelectCategory: (CategoryBreakdownItem) -> Unit
) {
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors
    val isExpenseMode = state.domain == BreakdownDomain.EXPENSES

    val barColors = remember(finColors) {
        listOf(
            finColors.rose,
            finColors.walletBlue,
            finColors.gold,
            finColors.income,
            finColors.transfer,
            finColors.coral,
            finColors.liability,
            Color(0xFF00BCD4),
            Color(0xFF0D9488),
            Color(0xFFD97706)
        )
    }

    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(14.dp),
        contentPadding = screenListContentPadding(hasFab = false),
        modifier = modifier.fillMaxSize()
    ) {
        // 1. Local Month Stepper (< Previous | Month Year | Next >)
        item(key = "breakdown_month_stepper") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onPreviousMonth,
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.ChevronLeft,
                        contentDescription = "Previous Month",
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = state.monthLabel,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (state.dateSubtitle.isNotBlank()) {
                        Text(
                            text = state.dateSubtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                IconButton(
                    onClick = onNextMonth,
                    enabled = state.canGoNext,
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.ChevronRight,
                        contentDescription = "Next Month",
                        tint = if (state.canGoNext) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(
                            alpha = 0.2f
                        )
                    )
                }
            }
        }

        // 2. Domain Slicers: [ Expenses | Income Streams ]
        item(key = "breakdown_domain_chips") {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                FilterChip(
                    selected = isExpenseMode,
                    onClick = { onToggleDomain(BreakdownDomain.EXPENSES) },
                    label = {
                        Text(
                            text = "Expenses (${formatter.formatOverview(state.monthlyExpenses)})",
                            fontSize = 12.sp,
                            fontWeight = if (isExpenseMode) FontWeight.Bold else FontWeight.Normal,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = finColors.expense.copy(alpha = 0.2f),
                        selectedLabelColor = finColors.expense
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                )

                FilterChip(
                    selected = !isExpenseMode,
                    onClick = { onToggleDomain(BreakdownDomain.INCOME) },
                    label = {
                        Text(
                            text = "Income (${formatter.formatOverview(state.monthlyIncome)})",
                            fontSize = 12.sp,
                            fontWeight = if (!isExpenseMode) FontWeight.Bold else FontWeight.Normal,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // 3. Summary StatCards (4 cards in 2 rows)
        item(key = "breakdown_summary_stat_cards_row1") {
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                StatCard(
                    title = if (isExpenseMode) "Total Spent" else "Total Inflow",
                    value = formatter.formatOverview(state.totalAmount),
                    containerColor = if (isExpenseMode) finColors.expense.copy(alpha = 0.12f) else finColors.income.copy(
                        alpha = 0.12f
                    ),
                    contentColor = if (isExpenseMode) finColors.expense else finColors.income,
                    modifier = Modifier.weight(1f)
                )

                val topCat = state.items.firstOrNull()
                StatCard(
                    title = if (isExpenseMode) "Top Category" else "Primary Source",
                    value = topCat?.categoryName ?: "N/A",
                    unit = if (topCat != null) String.format(
                        Locale.US,
                        "%.1f%% of total",
                        topCat.percentage
                    ) else null,
                    containerColor = finColors.gold.copy(alpha = 0.12f),
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        item(key = "breakdown_summary_stat_cards_row2") {
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                val isSurplus = state.netBalance >= 0.0
                val netColor = if (isSurplus) finColors.income else finColors.expense
                val netSign = if (isSurplus && state.netBalance > 0.0) "+" else ""

                StatCard(
                    title = "Net Balance",
                    value = "$netSign${formatter.formatOverview(state.netBalance)}",
                    unit = if (isSurplus) "Monthly Surplus" else "Monthly Deficit",
                    containerColor = netColor.copy(alpha = 0.12f),
                    contentColor = netColor,
                    modifier = Modifier.weight(1f)
                )

                val dailyAverage = if (isExpenseMode) {
                    state.avgDailySpend
                } else {
                    state.monthlyIncome / state.daysInMonth.coerceAtLeast(1)
                }
                val dailyTitle = if (isExpenseMode) "Avg Daily Burn" else "Avg Daily Inflow"

                StatCard(
                    title = dailyTitle,
                    value = "${formatter.formatOverview(dailyAverage)}/day",
                    unit = "Over ${state.daysInMonth} days",
                    containerColor = finColors.walletBlue.copy(alpha = 0.12f),
                    contentColor = finColors.walletBlue,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // 4. Ranked Category Header
        item(key = "breakdown_list_header") {
            Text(
                text = if (isExpenseMode) "RANKED EXPENSE CATEGORIES (TAP TO DRILL DOWN)" else "INCOME STREAMS (TAP TO DRILL DOWN)",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.ExtraBold,
                color = if (isExpenseMode) finColors.expense else finColors.income,
                letterSpacing = 1.sp
            )
        }

        // 5. Ranked Category Items with Always-Visible Linear Progress Indicators
        if (state.items.isEmpty()) {
            item(key = "breakdown_empty_category_list") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 36.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (isExpenseMode) "No spending records found for this month." else "No income stream records found for this month.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            itemsIndexed(
                items = state.items,
                key = { _, cat -> "cat_${cat.categoryId}" }
            ) { idx, cat ->
                val barColor = barColors[idx % barColors.size]

                Card(
                    onClick = { onSelectCategory(cat) },
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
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
                                modifier = Modifier.weight(1f)
                            ) {
                                AccountAvatar(name = cat.categoryName, size = 38.dp)
                                Spacer(modifier = Modifier.width(12.dp))
                                Column {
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
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            Text(
                                text = formatter.format(cat.totalAmount),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = if (isExpenseMode) finColors.expense else finColors.income
                            )
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        // Progress Bar & Delta - Always Visible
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
                                color = deltaColor
                            )

                            Text(
                                text = String.format(Locale.US, "%.1f%%", cat.percentage),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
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
        }

        item { Spacer(modifier = Modifier.height(72.dp)) }
    }
}
