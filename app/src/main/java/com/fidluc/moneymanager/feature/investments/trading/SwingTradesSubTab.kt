package com.fidluc.moneymanager.feature.investments.trading.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.core.ui.help.HelpTopic
import com.fidluc.moneymanager.core.ui.help.InfoIconButton
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.data.database.entity.InvestmentTradeEntity
import com.fidluc.moneymanager.data.database.model.TradeStatus
import com.fidluc.moneymanager.feature.investments.portfolio.PortfolioEmptyStateCard
import com.fidluc.moneymanager.feature.investments.portfolio.PortfolioSearchEmptyMessage
import com.fidluc.moneymanager.ui.theme.financialColors
import kotlin.math.round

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
    if (swingTrades.isNotEmpty()) {
        item(key = "swing_summary_strip", contentType = "swing_summary_strip") {
            SwingSummaryStrip(swingTrades = swingTrades)
        }
    }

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

    val filteredSwings = if (swingSubFilter == null) {
        swingTrades
    } else {
        swingTrades.filter { it.tradeStatus == swingSubFilter }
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

private data class SwingSummaryMetrics(
    val openCapital: Double,
    val realizedPnl: Double,
    val winRatePct: Int,
    val closedCount: Int
)

@Composable
private fun SwingSummaryStrip(swingTrades: List<InvestmentTradeEntity>) {
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors

    val summary = remember(swingTrades) {
        var openCap = 0.0
        var realized = 0.0
        var wins = 0
        var closed = 0
        for (i in swingTrades.indices) {
            val t = swingTrades[i]
            if (t.tradeStatus == TradeStatus.OPEN) {
                openCap += t.quantity * t.entryPrice
            } else if (t.tradeStatus == TradeStatus.CLOSED) {
                closed++
                realized += t.netPnl
                if (t.netPnl > 0.0) wins++
            }
        }
        val winPct = if (closed > 0) round((wins.toDouble() / closed) * 100.0).toInt() else 0
        SwingSummaryMetrics(
            openCapital = openCap,
            realizedPnl = realized,
            winRatePct = winPct,
            closedCount = closed
        )
    }

    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Open Capital",
                    style = MaterialTheme.typography.labelSmall,
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
                Text(
                    text = formatter.formatOverview(summary.openCapital),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "Realized P&L",
                    style = MaterialTheme.typography.labelSmall,
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
                val pnlColor = when {
                    summary.realizedPnl > 0.0 -> finColors.income
                    summary.realizedPnl < 0.0 -> finColors.expense
                    else -> MaterialTheme.colorScheme.onSurface
                }
                val prefix = if (summary.realizedPnl > 0.0) "+" else ""
                Text(
                    text = prefix + formatter.formatOverview(summary.realizedPnl),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = pnlColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = "Win Rate",
                    style = MaterialTheme.typography.labelSmall,
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
                Text(
                    text = if (summary.closedCount > 0) "${summary.winRatePct}%" else "--",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1
                )
            }
            InfoIconButton(
                topic = HelpTopic.SWING_TRADE_GUIDE,
                compact = true
            )
        }
    }
}
