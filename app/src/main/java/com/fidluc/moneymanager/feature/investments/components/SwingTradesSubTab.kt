package com.fidluc.moneymanager.feature.investments.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.data.database.entity.InvestmentTradeEntity
import com.fidluc.moneymanager.data.database.model.TradeStatus

internal fun LazyListScope.swingTradesSubTabItems(
    swingTrades: List<InvestmentTradeEntity>,
    openSwingTradesCount: Int,
    searchQuery: String,
    swingSubFilter: TradeStatus?,
    accountNameMap: Map<Long, String>,
    onFilterChange: (TradeStatus?) -> Unit,
    onSelectContractNote: (InvestmentTradeEntity) -> Unit,
    onNavigateToCloseSwingTrade: (Long) -> Unit,
    onRequestRecordTrade: ((assetType: String, symbol: String, companyName: String, price: Double?) -> Unit)?
) {
    item(key = "swing_filter_row") {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            FilterChip(
                selected = swingSubFilter == null,
                onClick = { onFilterChange(null) },
                label = { Text("All Trades", fontSize = 11.sp) }
            )
            FilterChip(
                selected = swingSubFilter == TradeStatus.OPEN,
                onClick = { onFilterChange(TradeStatus.OPEN) },
                label = { Text("Open ($openSwingTradesCount)", fontSize = 11.sp) }
            )
            FilterChip(
                selected = swingSubFilter == TradeStatus.CLOSED,
                onClick = { onFilterChange(TradeStatus.CLOSED) },
                label = { Text("Closed", fontSize = 11.sp) }
            )
        }
    }

    val filteredSwings = swingTrades.filter {
        swingSubFilter == null || it.tradeStatus == swingSubFilter
    }

    if (filteredSwings.isEmpty()) {
        item(key = "empty_swing") {
            if (searchQuery.isNotBlank()) {
                PortfolioSearchEmptyMessage(query = searchQuery, noun = "swing trades")
            } else {
                PortfolioEmptyStateCard(
                    title = "No Swing Trades Recorded",
                    subtitle = "Calculate isolated swing trade P&L without mixing up your long-term cost basis.",
                    buttonText = "+ New Swing Trade",
                    onAction = { onRequestRecordTrade?.invoke("EQUITY", "", "", null) }
                )
            }
        }
    } else {
        items(
            items = filteredSwings,
            key = { "swing_${it.id}" },
            contentType = { "swing_trade_card" }
        ) { trade ->
            val bName = accountNameMap[trade.accountId] ?: "Demat #${trade.accountId}"
            SwingTradeCard(
                trade = trade,
                brokerName = bName,
                onClickTrade = { onSelectContractNote(trade) },
                onCloseTrade = { onNavigateToCloseSwingTrade(trade.id) }
            )
        }
    }
}
