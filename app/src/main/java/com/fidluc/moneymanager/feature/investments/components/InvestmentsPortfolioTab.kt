package com.fidluc.moneymanager.feature.investments.components

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DividerDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.InvestmentTradeEntity
import com.fidluc.moneymanager.data.database.model.TradeStatus
import com.fidluc.moneymanager.data.database.model.AggregatedHolding
import com.fidluc.moneymanager.feature.investments.PortfolioMetricsUiState
import com.fidluc.moneymanager.feature.investments.PortfolioChip
import com.fidluc.moneymanager.feature.investments.SecuritiesPortfolioTabUiState
import com.fidluc.moneymanager.ui.theme.financialColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun InvestmentsPortfolioTab(
    metrics: PortfolioMetricsUiState,
    selectedBrokerId: Long?,
    selectedChip: PortfolioChip,
    equityHoldings: List<AggregatedHolding>,
    mutualFunds: List<AggregatedHolding>,
    swingTrades: List<InvestmentTradeEntity>,
    orderBookTrades: List<InvestmentTradeEntity>,
    brokerAccounts: List<AccountEntity>,
    onSelectBroker: (accountId: Long?) -> Unit,
    onSelectChip: (PortfolioChip) -> Unit,
    onRecordTrade: (
        brokerId: Long,
        symbol: String,
        companyName: String,
        assetType: String,
        mode: TradeEntryMode,
        quantity: Double,
        price: Double,
        exitPrice: Double,
        brokerage: Double,
        stt: Double,
        stampDuty: Double,
        exchangeCharges: Double,
        gst: Double,
        dpCharges: Double,
        notes: String
    ) -> Unit,
    onCloseSwingTrade: (tradeId: Long, exitPrice: Double, brokerage: Double, stt: Double, otherCharges: Double) -> Unit,
    modifier: Modifier = Modifier
) {
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors
    val accountNameMap = remember(brokerAccounts) { brokerAccounts.associate { it.id to it.name } }

    var showRecordTradeSheet by remember { mutableStateOf(false) }
    var selectedTradeForContractNote by remember { mutableStateOf<InvestmentTradeEntity?>(null) }
    var selectedSwingTradeForClose by remember { mutableStateOf<InvestmentTradeEntity?>(null) }
    var swingSubFilter by remember { mutableStateOf<TradeStatus?>(null) }

    val dateFormat = remember { SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()) }

    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
        modifier = modifier.fillMaxSize()
    ) {
        // 1. Zerodha Kite-Style Hero Summary Banner
        item(key = "portfolio_hero_card") {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(
                    1.dp,
                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    if (selectedChip != PortfolioChip.TRADING) {
                        // Wealth & Holdings Hero
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "PORTFOLIO VALUE",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontSize = 10.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    letterSpacing = 0.8.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = if (metrics.totalPortfolioValue >= 10_000_000.0) formatter.formatCompact(
                                        metrics.totalPortfolioValue
                                    ) else formatter.format(metrics.totalPortfolioValue),
                                    fontSize = 14.sp,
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
                                    text = "INVESTED",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontSize = 10.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    letterSpacing = 0.8.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = if (metrics.totalInvestedAmount >= 10_000_000.0) formatter.formatCompact(
                                        metrics.totalInvestedAmount
                                    ) else formatter.format(metrics.totalInvestedAmount),
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Column(
                                modifier = Modifier.weight(1.1f),
                                horizontalAlignment = Alignment.End
                            ) {
                                Text(
                                    text = "OVERALL P&L",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontSize = 10.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    letterSpacing = 0.8.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                val isProf = metrics.totalUnrealizedPnl >= 0.0
                                val returnPct = if (metrics.totalInvestedAmount > 0.0) {
                                    (metrics.totalUnrealizedPnl / metrics.totalInvestedAmount) * 100.0
                                } else 0.0
                                val pnlText =
                                    (if (isProf) "+" else "") + (if (kotlin.math.abs(metrics.totalUnrealizedPnl) >= 10_000_000.0) formatter.formatCompact(
                                        metrics.totalUnrealizedPnl
                                    ) else formatter.format(metrics.totalUnrealizedPnl))
                                Text(
                                    text = pnlText,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isProf) finColors.income else finColors.expense,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Surface(
                                    shape = RoundedCornerShape(4.dp),
                                    color = (if (isProf) finColors.income else finColors.expense).copy(
                                        alpha = 0.12f
                                    ),
                                    modifier = Modifier.padding(top = 2.dp)
                                ) {
                                    Text(
                                        text = "${if (isProf) "+" else ""}${
                                            String.format(
                                                Locale.US,
                                                "%.1f",
                                                returnPct
                                            )
                                        }%",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isProf) finColors.income else finColors.expense,
                                        modifier = Modifier.padding(
                                            horizontal = 4.dp,
                                            vertical = 1.dp
                                        ),
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    } else {
                        // Swing Trading Performance Hero
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "REALIZED NET P&L",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontSize = 10.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    letterSpacing = 0.8.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                val isProf = metrics.tradingNetPnl >= 0.0
                                Text(
                                    text = (if (isProf) "+" else "") + (if (kotlin.math.abs(metrics.tradingNetPnl) >= 10_000_000.0) formatter.formatCompact(
                                        metrics.tradingNetPnl
                                    ) else formatter.format(metrics.tradingNetPnl)),
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isProf) finColors.income else finColors.expense,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = "CHARGES PAID",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontSize = 10.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    letterSpacing = 0.8.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "-${
                                        if (kotlin.math.abs(metrics.tradingChargesPaid) >= 10_000_000.0) formatter.formatCompact(
                                            metrics.tradingChargesPaid
                                        ) else formatter.format(metrics.tradingChargesPaid)
                                    }",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = finColors.expense,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Column(
                                modifier = Modifier.weight(1.1f),
                                horizontalAlignment = Alignment.End
                            ) {
                                Text(
                                    text = "WIN RATE",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontSize = 10.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    letterSpacing = 0.8.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                val totalCompleted =
                                    metrics.winningTradesCount + metrics.losingTradesCount
                                val winRate =
                                    if (totalCompleted > 0) (metrics.winningTradesCount * 100 / totalCompleted) else 0
                                Text(
                                    text = "$winRate%",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${metrics.winningTradesCount}W / ${metrics.losingTradesCount}L",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontSize = 10.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    HorizontalDivider(color = DividerDefaults.color.copy(alpha = 0.4f))
                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (selectedChip == PortfolioChip.TRADING) {
                                "Open Positions: ${metrics.openSwingTradesCount} Active"
                            } else {
                                "Scrips: ${equityHoldings.size} Equities | ${mutualFunds.size} MFs"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Text(
                            text = "+ Record Trade",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.clickable { showRecordTradeSheet = true }
                        )
                    }
                }
            }
        }

        // 2. Segmented Sub-Chips Row
        item(key = "portfolio_chips_row") {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                item {
                    FilterChip(
                        selected = selectedChip == PortfolioChip.HOLDINGS,
                        onClick = { onSelectChip(PortfolioChip.HOLDINGS) },
                        label = { Text("Holdings (${equityHoldings.size})") }
                    )
                }
                item {
                    FilterChip(
                        selected = selectedChip == PortfolioChip.MUTUAL_FUNDS,
                        onClick = { onSelectChip(PortfolioChip.MUTUAL_FUNDS) },
                        label = { Text("Mutual Funds (${mutualFunds.size})") }
                    )
                }
                item {
                    FilterChip(
                        selected = selectedChip == PortfolioChip.TRADING,
                        onClick = { onSelectChip(PortfolioChip.TRADING) },
                        label = { Text("Trading / Swing") }
                    )
                }
                item {
                    FilterChip(
                        selected = selectedChip == PortfolioChip.ORDER_BOOK,
                        onClick = { onSelectChip(PortfolioChip.ORDER_BOOK) },
                        label = { Text("Order Book (${orderBookTrades.size})") }
                    )
                }
            }
        }

        // 3. Main Content Rendering
        when (selectedChip) {
            PortfolioChip.HOLDINGS -> {
                if (equityHoldings.isEmpty()) {
                    item(key = "empty_holdings") {
                        EmptyStateView(
                            title = "No Equity Holdings",
                            subtitle = "Log your stock buys to aggregate holdings across Zerodha, Groww, and other demats.",
                            buttonText = "+ Buy Stock / Holding",
                            onAction = { showRecordTradeSheet = true }
                        )
                    }
                } else {
                    items(
                        items = equityHoldings,
                        key = { "holding_${it.symbol}" }
                    ) { holding ->
                        AggregatedHoldingCard(
                            holding = holding,
                            onSelectBroker = { brokerId -> onSelectBroker(brokerId) }
                        )
                    }
                }
            }

            PortfolioChip.MUTUAL_FUNDS -> {
                if (mutualFunds.isEmpty()) {
                    item(key = "empty_mf") {
                        EmptyStateView(
                            title = "No Mutual Fund Holdings",
                            subtitle = "Track your mutual fund folios, SIP units, and current NAV returns intact.",
                            buttonText = "+ Add Mutual Fund",
                            onAction = { showRecordTradeSheet = true }
                        )
                    }
                } else {
                    items(
                        items = mutualFunds,
                        key = { "mf_${it.symbol}" }
                    ) { mf ->
                        AggregatedHoldingCard(
                            holding = mf,
                            onSelectBroker = { brokerId -> onSelectBroker(brokerId) }
                        )
                    }
                }
            }

            PortfolioChip.TRADING -> {
                // Sub-filter row for Swing trades: All, Open, Closed
                item(key = "swing_filter_row") {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        FilterChip(
                            selected = swingSubFilter == null,
                            onClick = { swingSubFilter = null },
                            label = { Text("All Trades", fontSize = 11.sp) }
                        )
                        FilterChip(
                            selected = swingSubFilter == TradeStatus.OPEN,
                            onClick = { swingSubFilter = TradeStatus.OPEN },
                            label = {
                                Text(
                                    "Open (${metrics.openSwingTradesCount})",
                                    fontSize = 11.sp
                                )
                            }
                        )
                        FilterChip(
                            selected = swingSubFilter == TradeStatus.CLOSED,
                            onClick = { swingSubFilter = TradeStatus.CLOSED },
                            label = { Text("Closed", fontSize = 11.sp) }
                        )
                    }
                }

                val filteredSwings = swingTrades.filter {
                    swingSubFilter == null || it.tradeStatus == swingSubFilter
                }

                if (filteredSwings.isEmpty()) {
                    item(key = "empty_swing") {
                        EmptyStateView(
                            title = "No Swing Trades Recorded",
                            subtitle = "Calculate isolated swing trade P&L without Zerodha mixing up your long-term cost basis.",
                            buttonText = "+ New Swing Trade",
                            onAction = { showRecordTradeSheet = true }
                        )
                    }
                } else {
                    items(
                        items = filteredSwings,
                        key = { "swing_${it.id}" }
                    ) { trade ->
                        val bName = accountNameMap[trade.accountId] ?: "Demat #${trade.accountId}"
                        SwingTradeCard(
                            trade = trade,
                            brokerName = bName,
                            onClickTrade = { selectedTradeForContractNote = trade },
                            onCloseTrade = { selectedSwingTradeForClose = trade }
                        )
                    }
                }
            }

            PortfolioChip.ORDER_BOOK -> {
                if (orderBookTrades.isEmpty()) {
                    item(key = "empty_order_book") {
                        EmptyStateView(
                            title = "No Executed Trades",
                            subtitle = "Trade orders and contract notes will be listed here with itemized tax breakdowns.",
                            buttonText = "+ Record Trade",
                            onAction = { showRecordTradeSheet = true }
                        )
                    }
                } else {
                    items(
                        items = orderBookTrades,
                        key = { "order_${it.id}" }
                    ) { trade ->
                        val bName = accountNameMap[trade.accountId] ?: "Demat #${trade.accountId}"
                        Card(
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(
                                1.dp,
                                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { selectedTradeForContractNote = trade }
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
                                            color = if (trade.tradeType.name.startsWith("BUY")) finColors.income.copy(
                                                alpha = 0.12f
                                            ) else finColors.expense.copy(alpha = 0.12f)
                                        ) {
                                            Text(
                                                text = trade.tradeType.name,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = if (trade.tradeType.name.startsWith("BUY")) finColors.income else finColors.expense,
                                                modifier = Modifier.padding(
                                                    horizontal = 5.dp,
                                                    vertical = 2.dp
                                                ),
                                                maxLines = 1
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = "${trade.quantity} Qty @ ${formatter.format(trade.entryPrice)} • $bName",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                Spacer(modifier = Modifier.width(8.dp))

                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = formatter.format(trade.quantity * trade.entryPrice),
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = dateFormat.format(Date(trade.tradeTimestamp)),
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
        }
    }

    // Modal BottomSheets
    if (showRecordTradeSheet) {
        RecordTradeSheet(
            brokerAccounts = brokerAccounts,
            initialBrokerId = selectedBrokerId,
            onDismiss = { showRecordTradeSheet = false },
            onSaveTrade = onRecordTrade
        )
    }

    selectedTradeForContractNote?.let { trade ->
        val bName = accountNameMap[trade.accountId] ?: "Demat #${trade.accountId}"
        TradeContractNoteSheet(
            trade = trade,
            brokerName = bName,
            onDismiss = { selectedTradeForContractNote = null }
        )
    }

    selectedSwingTradeForClose?.let { trade ->
        val bName = accountNameMap[trade.accountId] ?: "Demat #${trade.accountId}"
        CloseSwingTradeDialog(
            trade = trade,
            brokerName = bName,
            onDismiss = { selectedSwingTradeForClose = null },
            onConfirmClose = { exitPrice, brokerage, stt, other ->
                onCloseSwingTrade(trade.id, exitPrice, brokerage, stt, other)
                selectedSwingTradeForClose = null
            }
        )
    }
}

@Composable
private fun EmptyStateView(
    title: String,
    subtitle: String,
    buttonText: String,
    onAction: () -> Unit
) {
    val finColors = MaterialTheme.financialColors
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier
                .padding(24.dp)
                .fillMaxWidth()
        ) {
            Surface(
                shape = CircleShape,
                color = finColors.income.copy(alpha = 0.12f),
                modifier = Modifier.size(52.dp)
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                    Icon(
                        imageVector = Icons.Default.Star,
                        contentDescription = null,
                        tint = finColors.income,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(14.dp))
            Button(
                onClick = onAction,
                colors = ButtonDefaults.buttonColors(containerColor = finColors.income),
                shape = RoundedCornerShape(10.dp)
            ) {
                Icon(
                    Icons.Default.Add,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = Color.White
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    buttonText,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            }
        }
    }
}

/**
 * Backward-compatible overload allowing consumers with SecuritiesPortfolioTabUiState to render without breakage.
 */
@Composable
fun InvestmentsPortfolioTab(
    state: SecuritiesPortfolioTabUiState,
    brokerAccounts: List<AccountEntity>,
    onSelectBroker: (accountId: Long?) -> Unit,
    onSelectChip: (PortfolioChip) -> Unit,
    onRecordTrade: (
        brokerId: Long,
        symbol: String,
        companyName: String,
        assetType: String,
        mode: TradeEntryMode,
        quantity: Double,
        price: Double,
        exitPrice: Double,
        brokerage: Double,
        stt: Double,
        stampDuty: Double,
        exchangeCharges: Double,
        gst: Double,
        dpCharges: Double,
        notes: String
    ) -> Unit,
    onCloseSwingTrade: (tradeId: Long, exitPrice: Double, brokerage: Double, stt: Double, otherCharges: Double) -> Unit,
    modifier: Modifier = Modifier
) {
    val metrics = PortfolioMetricsUiState(
        totalPortfolioValue = state.totalPortfolioValue,
        totalInvestedAmount = state.totalInvestedAmount,
        totalUnrealizedPnl = state.totalUnrealizedPnl,
        tradingNetPnl = state.tradingNetPnl,
        tradingChargesPaid = state.tradingChargesPaid,
        winningTradesCount = state.winningTradesCount,
        losingTradesCount = state.losingTradesCount,
        openSwingTradesCount = state.openSwingTradesCount,
        isLoading = state.isLoading
    )
    InvestmentsPortfolioTab(
        metrics = metrics,
        selectedBrokerId = state.selectedBrokerId,
        selectedChip = state.selectedChip,
        equityHoldings = state.aggregatedHoldings,
        mutualFunds = state.mutualFundHoldings,
        swingTrades = state.swingTrades,
        orderBookTrades = state.orderBookTrades,
        brokerAccounts = brokerAccounts,
        onSelectBroker = onSelectBroker,
        onSelectChip = onSelectChip,
        onRecordTrade = onRecordTrade,
        onCloseSwingTrade = onCloseSwingTrade,
        modifier = modifier
    )
}
