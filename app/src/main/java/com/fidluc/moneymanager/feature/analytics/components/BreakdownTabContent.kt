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
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import com.fidluc.moneymanager.feature.analytics.ComparisonBaseline
import com.fidluc.moneymanager.feature.analytics.SplitPeriodPreset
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
    onSelectPreset: (SplitPeriodPreset) -> Unit = {},
    onRequestCustomRange: () -> Unit = {},
    onSelectComparisonBaseline: (ComparisonBaseline) -> Unit = {},
    onRequestCustomCompRange: () -> Unit = {},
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

    // Tonal semantic palette derived from active domain color (no rainbow)
    val baseAccent = if (isExpenseMode) finColors.expense else finColors.income
    val otherColor = MaterialTheme.colorScheme.outlineVariant
    val barColors = remember(baseAccent) {
        listOf(
            baseAccent,
            baseAccent.copy(alpha = 0.78f),
            baseAccent.copy(alpha = 0.58f),
            baseAccent.copy(alpha = 0.42f),
            baseAccent.copy(alpha = 0.28f)
        )
    }

    var showAllTailCategories by remember(
        state.monthLabel,
        state.dateSubtitle,
        state.domain
    ) { mutableStateOf(false) }
    val highlightedCategoryId = state.selectedCategory?.categoryId

    val (topItems, tailItems, tailTotalAmount) = remember(state.items) {
        if (state.items.size > 6) {
            val top = state.items.take(5)
            val tail = state.items.drop(5)
            Triple(top, tail, tail.sumOf { it.totalAmount })
        } else {
            Triple(state.items, emptyList(), 0.0)
        }
    }
    val displayedItems = remember(state.items, topItems, showAllTailCategories) {
        if (showAllTailCategories) state.items else topItems
    }

    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = screenListContentPadding(hasFab = false),
        modifier = modifier.fillMaxSize()
    ) {
        item(key = "breakdown_period_chips") {
            SplitPeriodControlsRow(
                preset = state.preset,
                comparisonBaseline = state.comparisonBaseline,
                comparisonLabel = state.comparisonLabel,
                onSelectPreset = onSelectPreset,
                onRequestCustomRange = onRequestCustomRange,
                onSelectComparisonBaseline = onSelectComparisonBaseline,
                onRequestCustomCompRange = onRequestCustomCompRange
            )
        }

        item(key = "breakdown_month_stepper") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (state.preset != SplitPeriodPreset.CUSTOM) {
                    IconButton(
                        onClick = onPreviousMonth,
                        modifier = Modifier
                            .size(36.dp)
                            .background(
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                shape = CircleShape
                            )
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ChevronLeft,
                            contentDescription = "Previous Period",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                } else {
                    Spacer(modifier = Modifier.size(36.dp))
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .weight(1f)
                        .then(
                            if (state.preset == SplitPeriodPreset.CUSTOM) {
                                Modifier.clickable(onClick = onRequestCustomRange)
                            } else {
                                Modifier
                            }
                        )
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
                            color = if (state.preset == SplitPeriodPreset.CUSTOM) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (state.preset != SplitPeriodPreset.CUSTOM) {
                    IconButton(
                        onClick = onNextMonth,
                        enabled = state.canGoNext,
                        modifier = Modifier
                            .size(36.dp)
                            .background(
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(
                                    alpha = if (state.canGoNext) 0.5f else 0.25f
                                ),
                                shape = CircleShape
                            )
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ChevronRight,
                            contentDescription = "Next Period",
                            tint = if (state.canGoNext) {
                                MaterialTheme.colorScheme.onSurface
                            } else {
                                MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                            },
                            modifier = Modifier.size(20.dp)
                        )
                    }
                } else {
                    Spacer(modifier = Modifier.size(36.dp))
                }
            }
        }

        item(key = "breakdown_hero_summary") {
            BreakdownHeroSummaryCard(
                state = state,
                topItems = topItems,
                tailTotalAmount = tailTotalAmount,
                barColors = barColors,
                otherColor = otherColor,
                isExpenseMode = isExpenseMode,
                formatter = formatter,
                onToggleDomain = onToggleDomain
            )
        }

        item(key = "breakdown_list_header") {
            Text(
                text = if (isExpenseMode) "CATEGORIES" else "INCOME STREAMS",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                        text = if (isExpenseMode) "No spending records found for this period." else "No income stream records found for this period.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            itemsIndexed(
                items = displayedItems,
                key = { _, cat -> "cat_${cat.categoryId}" },
                contentType = { _, _ -> "category_breakdown_row" }
            ) { idx, cat ->
                val color = if (idx < barColors.size) barColors[idx] else otherColor
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                    ),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    CategoryBreakdownRow(
                        cat = cat,
                        barColor = color,
                        isExpenseMode = isExpenseMode,
                        isHighlighted = highlightedCategoryId == cat.categoryId,
                        formatter = formatter,
                        onClick = { onSelectCategory(cat) }
                    )
                }
            }

            if (tailItems.isNotEmpty()) {
                item(key = "breakdown_tail_toggle") {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(
                            1.dp,
                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                        ),
                        onClick = { showAllTailCategories = !showAllTailCategories },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = if (showAllTailCategories) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = if (showAllTailCategories) "Hide ${tailItems.size} smaller categories"
                                    else "Other (${tailItems.size} smaller categories)",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Text(
                                text = formatter.formatOverview(tailTotalAmount),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SplitPeriodControlsRow(
    preset: SplitPeriodPreset,
    comparisonBaseline: ComparisonBaseline,
    comparisonLabel: String,
    onSelectPreset: (SplitPeriodPreset) -> Unit,
    onRequestCustomRange: () -> Unit,
    onSelectComparisonBaseline: (ComparisonBaseline) -> Unit,
    onRequestCustomCompRange: () -> Unit
) {
    var compMenuExpanded by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val presets = remember {
            listOf(
                SplitPeriodPreset.MONTH to "Month",
                SplitPeriodPreset.QUARTER to "Quarter",
                SplitPeriodPreset.FY to "FY",
                SplitPeriodPreset.CUSTOM to "Custom"
            )
        }
        presets.forEach { (item, label) ->
            FilterChip(
                selected = preset == item,
                onClick = {
                    if (item == SplitPeriodPreset.CUSTOM) onRequestCustomRange() else onSelectPreset(
                        item
                    )
                },
                label = { Text(label, fontSize = 11.sp, maxLines = 1, softWrap = false) },
                trailingIcon = if (item == SplitPeriodPreset.CUSTOM) {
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
                modifier = Modifier.heightIn(min = 36.dp)
            )
        }

        Box {
            FilterChip(
                selected = comparisonBaseline != ComparisonBaseline.PREV_PERIOD,
                onClick = { compMenuExpanded = true },
                label = {
                    Text(
                        comparisonLabel,
                        fontSize = 11.sp,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                trailingIcon = {
                    Icon(
                        Icons.Default.KeyboardArrowDown,
                        contentDescription = "Comparison baseline",
                        modifier = Modifier.size(14.dp)
                    )
                },
                modifier = Modifier.heightIn(min = 36.dp)
            )
            DropdownMenu(
                expanded = compMenuExpanded,
                onDismissRequest = { compMenuExpanded = false }
            ) {
                DropdownMenuItem(
                    text = { Text("vs Previous Period") },
                    onClick = {
                        compMenuExpanded = false
                        onSelectComparisonBaseline(ComparisonBaseline.PREV_PERIOD)
                    }
                )
                DropdownMenuItem(
                    text = { Text("vs Same Period Last Year") },
                    onClick = {
                        compMenuExpanded = false
                        onSelectComparisonBaseline(ComparisonBaseline.LAST_YEAR)
                    }
                )
                DropdownMenuItem(
                    text = { Text("vs Custom Period...") },
                    onClick = {
                        compMenuExpanded = false
                        onRequestCustomCompRange()
                    }
                )
            }
        }
    }
}
