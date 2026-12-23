package com.fidluc.moneymanager.feature.investments.trading.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.core.ui.privacy.FinancialPrivacyFormatter
import com.fidluc.moneymanager.core.utils.DateUtils
import com.fidluc.moneymanager.data.database.entity.InvestmentTradeEntity
import com.fidluc.moneymanager.data.database.model.TradeStatus
import com.fidluc.moneymanager.feature.investments.PortfolioMetricsUiState
import com.fidluc.moneymanager.feature.investments.portfolio.PortfolioEmptyStateCard
import com.fidluc.moneymanager.feature.investments.portfolio.PortfolioSearchEmptyMessage
import com.fidluc.moneymanager.ui.theme.financialColors
import com.fidluc.moneymanager.ui.theme.financialTypography
import java.util.Locale

internal enum class OrderBookWindow(val label: String) {
    TODAY("Today"),
    DAYS_7("7D"),
    DAYS_30("30D"),
    ALL("All")
}

internal fun LazyListScope.orderBookSubTabItems(
    orderBookTrades: List<InvestmentTradeEntity>,
    filteredOrderBookTrades: List<InvestmentTradeEntity>,
    orderWindow: OrderBookWindow,
    searchQuery: String,
    metrics: PortfolioMetricsUiState,
    accountNameMap: Map<Long, String>,
    formatter: FinancialPrivacyFormatter,
    onWindowChange: (OrderBookWindow) -> Unit,
    onSelectContractNote: (InvestmentTradeEntity) -> Unit,
    onNavigateToTradingPnL: () -> Unit,
    onRequestRecordTrade: ((assetType: String, symbol: String, companyName: String, price: Double?) -> Unit)?
) {
    if (orderBookTrades.isEmpty()) {
        item(key = "empty_order_book") {
            if (searchQuery.isNotBlank()) {
                PortfolioSearchEmptyMessage(query = searchQuery, noun = "orders")
            } else {
                PortfolioEmptyStateCard(
                    title = "No Executed Trades",
                    subtitle = "Trade orders and contract notes will be listed here with itemized tax breakdowns.",
                    buttonText = "+ Record Trade",
                    onAction = { onRequestRecordTrade?.invoke("EQUITY", "", "", null) }
                )
            }
        }
        return
    }

    item(key = "order_book_metrics") {
        val finColors = MaterialTheme.financialColors
        Card(
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
            ),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "ORDER BOOK & TRADING P&L",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        letterSpacing = 1.sp
                    )
                    Text(
                        text = if (orderWindow == OrderBookWindow.ALL) {
                            "${orderBookTrades.size} Orders"
                        } else {
                            "${filteredOrderBookTrades.size} of ${orderBookTrades.size} Orders"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            text = "Realized Net P&L",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = (if (metrics.tradingNetPnl >= 0.0) "+" else "") +
                                    formatter.formatOverview(metrics.tradingNetPnl),
                            style = MaterialTheme.financialTypography.medium,
                            fontWeight = FontWeight.Bold,
                            color = if (metrics.tradingNetPnl >= 0.0) finColors.income else finColors.expense
                        )
                    }

                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = "Taxes & Charges",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "-${formatter.formatOverview(metrics.tradingChargesPaid)}",
                            style = MaterialTheme.financialTypography.medium,
                            fontWeight = FontWeight.Bold,
                            color = finColors.expense
                        )
                    }
                }
            }
        }
    }

    item(key = "order_book_window_chips") {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OrderBookWindow.entries.forEach { window ->
                FilterChip(
                    selected = orderWindow == window,
                    onClick = { onWindowChange(window) },
                    label = {
                        Text(
                            text = if (window == OrderBookWindow.ALL) "All (${orderBookTrades.size})" else window.label,
                            fontSize = 11.sp
                        )
                    }
                )
            }
        }
    }

    if (filteredOrderBookTrades.isEmpty()) {
        item(key = "empty_filtered_orders") {
            Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "No orders in ${orderWindow.label}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    TextButton(onClick = { onWindowChange(OrderBookWindow.ALL) }) {
                        Text("Show All")
                    }
                }
            }
        }
    } else {
        items(
            items = filteredOrderBookTrades,
            key = { "order_${it.id}" },
            contentType = { "order_card" }
        ) { trade ->
            val finColors = MaterialTheme.financialColors
            val bName = accountNameMap[trade.accountId] ?: "Demat #${trade.accountId}"
            val orderQtyStr = if (trade.quantity % 1.0 == 0.0) {
                trade.quantity.toLong().toString()
            } else {
                String.format(Locale.US, "%.2f", trade.quantity)
            }
            Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(
                    1.dp,
                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelectContractNote(trade) }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = trade.symbol,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Surface(
                                shape = RoundedCornerShape(4.dp),
                                color = if (trade.tradeType.name.startsWith("BUY")) {
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                                } else {
                                    finColors.expense.copy(alpha = 0.12f)
                                }
                            ) {
                                Text(
                                    text = trade.tradeType.name,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (trade.tradeType.name.startsWith("BUY")) MaterialTheme.colorScheme.primary else finColors.expense,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                                    maxLines = 1
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "$orderQtyStr Qty @ ${formatter.formatExact(trade.entryPrice)} • $bName",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = formatter.formatExact(trade.quantity * trade.entryPrice),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (trade.tradeStatus == TradeStatus.CLOSED) {
                            Text(
                                text = (if (trade.netPnl >= 0.0) "+P&L: " else "P&L: ") +
                                        formatter.formatExact(trade.netPnl),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (trade.netPnl >= 0.0) finColors.income else finColors.expense,
                                maxLines = 1
                            )
                        } else {
                            Text(
                                text = DateUtils.formatDateTime(
                                    trade.exitTimestamp ?: trade.tradeTimestamp
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }

    item(key = "order_book_full_history_cta") {
        OutlinedButton(
            onClick = onNavigateToTradingPnL,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("View Full Order & P&L History", fontWeight = FontWeight.SemiBold)
        }
    }
}
