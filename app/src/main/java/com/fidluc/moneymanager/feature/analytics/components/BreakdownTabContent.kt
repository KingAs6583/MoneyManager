package com.fidluc.moneymanager.feature.analytics.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.core.ui.icons.ChevronLeft
import com.fidluc.moneymanager.core.ui.icons.ChevronRight
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.core.utils.screenListContentPadding
import com.fidluc.moneymanager.feature.analytics.BreakdownDomain
import com.fidluc.moneymanager.feature.analytics.CategoryBreakdownItem
import com.fidluc.moneymanager.feature.analytics.StatsBreakdownUiState
import com.fidluc.moneymanager.ui.theme.financialColors

/**
 * Breakdown Tab Content: Clean monthly category breakdown with month stepper,
 * Expenses vs Income domain chips, summary grid, and drilldown category rows.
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

    if (state.isLoading) {
        Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }

    val barColors = remember(finColors) {
        listOf(
            finColors.rose,
            finColors.walletBlue,
            finColors.gold,
            finColors.income,
            finColors.transfer,
            finColors.coral,
            finColors.liability
        )
    }

    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(14.dp),
        contentPadding = screenListContentPadding(hasFab = false),
        modifier = modifier.fillMaxSize()
    ) {
        item(key = "breakdown_month_stepper") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onPreviousMonth, modifier = Modifier.size(36.dp)) {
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
                        tint = if (state.canGoNext) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                        }
                    )
                }
            }
        }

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
                            fontSize = 11.sp,
                            fontWeight = if (isExpenseMode) FontWeight.Bold else FontWeight.Normal,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = finColors.expense.copy(alpha = 0.18f),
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
                            fontSize = 11.sp,
                            fontWeight = if (!isExpenseMode) FontWeight.Bold else FontWeight.Normal,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = finColors.income.copy(alpha = 0.18f),
                        selectedLabelColor = finColors.income
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                )
            }
        }

        item(key = "breakdown_summary_stat_cards_row1") {
            BreakdownSummaryRowOne(state, isExpenseMode, formatter)
        }
        item(key = "breakdown_summary_stat_cards_row2") {
            BreakdownSummaryRowTwo(state, isExpenseMode, formatter)
        }

        item(key = "breakdown_list_header") {
            Text(
                text = if (isExpenseMode) "RANKED EXPENSE CATEGORIES" else "INCOME STREAMS",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.ExtraBold,
                color = if (isExpenseMode) finColors.expense else finColors.income,
                letterSpacing = 1.sp
            )
        }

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
                CategoryBreakdownRowCard(
                    cat = cat,
                    barColor = barColors[idx % barColors.size],
                    isExpenseMode = isExpenseMode,
                    formatter = formatter,
                    onClick = { onSelectCategory(cat) }
                )
            }
        }
    }
}
