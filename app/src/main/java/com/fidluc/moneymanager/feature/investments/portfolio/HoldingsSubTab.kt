package com.fidluc.moneymanager.feature.investments.portfolio

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.data.database.model.AggregatedHolding
import com.fidluc.moneymanager.feature.investments.HoldingFilter
import com.fidluc.moneymanager.feature.investments.HoldingSort

internal fun LazyListScope.holdingsSubTabItems(
    holdings: List<AggregatedHolding>,
    hasAnyHoldings: Boolean = holdings.isNotEmpty(),
    isMutualFund: Boolean,
    searchQuery: String,
    selectedFilter: HoldingFilter,
    selectedSort: HoldingSort,
    onFilterChange: (HoldingFilter) -> Unit,
    onCycleSort: () -> Unit,
    onNavigateToStockDetail: (String, String?) -> Unit,
    onSelectLiquidate: (AggregatedHolding) -> Unit,
    onSelectUpdatePrice: (AggregatedHolding) -> Unit,
    onRequestRecordTrade: ((assetType: String, symbol: String, companyName: String, price: Double?) -> Unit)?
) {
    if (!hasAnyHoldings) {
        item(key = if (isMutualFund) "empty_mf" else "empty_holdings") {
            if (searchQuery.isNotBlank()) {
                PortfolioSearchEmptyMessage(
                    query = searchQuery,
                    noun = if (isMutualFund) "mutual funds" else "holdings"
                )
            } else if (isMutualFund) {
                PortfolioEmptyStateCard(
                    title = "No Mutual Fund Holdings",
                    subtitle = "Track your mutual fund folios, SIP units, and current NAV returns.",
                    buttonText = "+ Add Mutual Fund",
                    onAction = { onRequestRecordTrade?.invoke("MUTUAL_FUND", "", "", null) }
                )
            } else {
                PortfolioEmptyStateCard(
                    title = "No Stocks / Holdings",
                    subtitle = "Log your share purchases to aggregate holdings across your demat accounts.",
                    buttonText = "Buy Stock / Holding",
                    onAction = { onRequestRecordTrade?.invoke("EQUITY", "", "", null) }
                )
            }
        }
        return
    }

    item(key = if (isMutualFund) "mf_filter_row" else "holdings_filter_row") {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            HoldingFilter.entries.forEach { filter ->
                FilterChip(
                    selected = selectedFilter == filter,
                    onClick = { onFilterChange(filter) },
                    label = {
                        Text(
                            text = filter.label,
                            fontSize = 12.sp,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                )
            }
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onCycleSort)
            ) {
                Text(
                    text = "Sort: ${selectedSort.label}",
                    style = MaterialTheme.typography.labelSmall,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                )
            }
        }
    }

    if (holdings.isEmpty()) {
        item(key = "filtered_holdings_empty") {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 24.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "No ${selectedFilter.label.lowercase()} in this view.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 13.sp
                )
            }
        }
    } else {
        val keyPrefix = if (isMutualFund) "mf_" else "holding_"
        items(
            items = holdings,
            key = { "$keyPrefix${it.assetType}_${it.symbol}" },
            contentType = { "holding_card" }
        ) { holding ->
            AggregatedHoldingCard(
                holding = holding,
                onClick = { onNavigateToStockDetail(holding.symbol, holding.assetType) },
                onLiquidateClick = { onSelectLiquidate(it) },
                onUpdatePriceClick = { onSelectUpdatePrice(it) },
                onBuyMoreClick = { h ->
                    onRequestRecordTrade?.invoke(h.assetType, h.symbol, h.name, h.currentPrice)
                }
            )
        }
    }
}

internal fun filterAndSortHoldings(
    holdings: List<AggregatedHolding>,
    selectedFilter: HoldingFilter,
    selectedSort: HoldingSort
): List<AggregatedHolding> {
    val filtered = holdings.filter { h ->
        when (selectedFilter) {
            HoldingFilter.ALL -> true
            HoldingFilter.GAINERS -> h.unrealizedPnl > 0.005
            HoldingFilter.LOSERS -> h.unrealizedPnl < -0.005
        }
    }
    return when (selectedSort) {
        HoldingSort.VALUE_DESC -> filtered.sortedByDescending { it.currentMarketValue }
        HoldingSort.PNL_DESC -> filtered.sortedByDescending { it.unrealizedPnl }
        HoldingSort.PNL_PCT_DESC -> filtered.sortedByDescending { it.returnPercentage }
        HoldingSort.NAME_ASC -> filtered.sortedBy { it.symbol }
    }
}
