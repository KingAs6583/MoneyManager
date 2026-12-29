package com.fidluc.moneymanager.feature.investments.trading

import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fidluc.moneymanager.core.ui.components.AppScreenContainer
import com.fidluc.moneymanager.core.ui.components.DrilldownTopBar
import com.fidluc.moneymanager.core.ui.help.HelpTopic
import com.fidluc.moneymanager.core.ui.help.InfoIconButton
import com.fidluc.moneymanager.core.utils.LocalFiscalYearContext
import com.fidluc.moneymanager.core.utils.screenListContentPadding
import com.fidluc.moneymanager.data.database.model.IntentTag
import com.fidluc.moneymanager.data.database.model.TradeStatus
import com.fidluc.moneymanager.data.database.model.TradeType
import com.fidluc.moneymanager.feature.investments.InvestmentsViewModel
import com.fidluc.moneymanager.feature.investments.trading.components.TradeFilterMode
import com.fidluc.moneymanager.feature.investments.trading.components.TradeIntentFilter
import com.fidluc.moneymanager.feature.investments.trading.components.TradingAnalyticsData
import com.fidluc.moneymanager.feature.investments.trading.components.TradingEdgeCard
import com.fidluc.moneymanager.feature.investments.trading.components.TradingHeroCard
import com.fidluc.moneymanager.feature.investments.trading.components.TradingHistoryTradeCard
import com.fidluc.moneymanager.feature.investments.trading.components.TradingTimeframe
import com.fidluc.moneymanager.feature.investments.trading.components.calculateTradingAnalytics
import com.fidluc.moneymanager.feature.investments.trading.components.getTimeframeStartMillis
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Dedicated Full-Screen Destination for Stock Trading Journal & Comprehensive Realized P&L Suite.
 * Provides live timeframe slicing, Gross vs Net P&L analysis, statutory charges drag %,
 * institutional trade analytics (Profit Factor, Payoff Ratio, Win Rate, Holding Duration),
 * and itemized contract note auditing.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TradingHistoryScreen(
    modifier: Modifier = Modifier,
    viewModel: InvestmentsViewModel,
    onNavigateBack: () -> Unit,
    onNavigateToCloseSwingTrade: (tradeId: Long) -> Unit = {},
    onNavigateToContractNote: (tradeId: Long) -> Unit = {}
) {
    val orderBookTrades by viewModel.orderBookState.collectAsStateWithLifecycle()
    val auxiliaryState by viewModel.auxiliaryUiState.collectAsStateWithLifecycle()

    val fiscalYearContext = LocalFiscalYearContext.current
    var selectedTimeframe by remember { mutableStateOf(TradingTimeframe.ALL_TIME) }
    var selectedIntentFilter by remember { mutableStateOf(TradeIntentFilter.ALL) }
    var selectedFilter by remember { mutableStateOf(TradeFilterMode.ALL) }
    var selectedBrokerId by remember { mutableStateOf<Long?>(null) }

    val allTrades = remember(orderBookTrades) {
        orderBookTrades.sortedByDescending { it.exitTimestamp ?: it.tradeTimestamp }
    }

    val timeframeTrades by produceState(
        initialValue = emptyList(),
        allTrades,
        selectedTimeframe,
        selectedIntentFilter,
        selectedBrokerId,
        fiscalYearContext
    ) {
        value = withContext(Dispatchers.Default) {
            val startMillis = getTimeframeStartMillis(selectedTimeframe, fiscalYearContext)
            allTrades.filter { trade ->
                val tradeTime = trade.exitTimestamp ?: trade.tradeTimestamp
                val matchesIntent = when (selectedIntentFilter) {
                    TradeIntentFilter.ALL -> true
                    TradeIntentFilter.SWING_TRADING -> trade.intentTag == IntentTag.TRADING
                    TradeIntentFilter.LONG_TERM_SELLS -> trade.intentTag == IntentTag.LONG_TERM && trade.tradeType == TradeType.SELL
                }
                tradeTime >= startMillis &&
                        matchesIntent &&
                        (selectedBrokerId == null || trade.accountId == selectedBrokerId)
            }
        }
    }

    val analytics by produceState(initialValue = TradingAnalyticsData(), timeframeTrades) {
        value = withContext(Dispatchers.Default) {
            calculateTradingAnalytics(timeframeTrades)
        }
    }

    val displayedTrades = remember(timeframeTrades, selectedFilter) {
        if (selectedFilter == TradeFilterMode.ALL) {
            timeframeTrades
        } else {
            timeframeTrades.filter { trade ->
                when (selectedFilter) {
                    TradeFilterMode.ALL -> true
                    TradeFilterMode.CLOSED_ONLY -> trade.tradeStatus == TradeStatus.CLOSED &&
                            (trade.intentTag == IntentTag.TRADING || trade.tradeType == TradeType.SELL)

                    TradeFilterMode.OPEN_SWINGS -> trade.tradeStatus == TradeStatus.OPEN
                }
            }
        }
    }

    val brokerNameMap = remember(auxiliaryState.brokerageAccounts) {
        auxiliaryState.brokerageAccounts.associate { it.id to it.name }
    }

    AppScreenContainer(
        isStandalone = true,
        topBar = {
            DrilldownTopBar(
                title = "Trading History & P&L",
                onNavigateBack = onNavigateBack,
                showPrivacyToggle = true,
                actions = {
                    InfoIconButton(
                        topic = HelpTopic.REALIZED_PNL_HISTORY,
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
            )
        },
        modifier = modifier.fillMaxSize()
    ) { innerPadding ->
        LazyColumn(
            contentPadding = screenListContentPadding(
                top = innerPadding.calculateTopPadding() + 8.dp,
                extraBottom = innerPadding.calculateBottomPadding()
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            item(key = "timeframe_carousel") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TradingTimeframe.entries.forEach { tf ->
                        FilterChip(
                            selected = tf == selectedTimeframe,
                            onClick = { selectedTimeframe = tf },
                            label = { Text(tf.label, fontSize = 12.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        )
                    }
                }
            }

            item(key = "trading_pnl_hero") {
                TradingHeroCard(timeframeLabel = selectedTimeframe.label, analytics = analytics)
            }

            item(key = "trading_edge_card") {
                TradingEdgeCard(analytics = analytics)
            }

            if (auxiliaryState.brokerageAccounts.size > 1) {
                item(key = "broker_chips") {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        item(key = "broker_all") {
                            FilterChip(
                                selected = selectedBrokerId == null,
                                onClick = { selectedBrokerId = null },
                                label = {
                                    Text(
                                        text = "All Demats",
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            )
                        }
                        items(
                            items = auxiliaryState.brokerageAccounts,
                            key = { "broker_${it.id}" }
                        ) { broker ->
                            FilterChip(
                                selected = selectedBrokerId == broker.id,
                                onClick = {
                                    selectedBrokerId =
                                        if (selectedBrokerId == broker.id) null else broker.id
                                },
                                label = {
                                    Text(
                                        text = broker.name,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            )
                        }
                    }
                }
            }

            item(key = "intent_filter_chips") {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                ) {
                    TradeIntentFilter.entries.forEach { intentFilter ->
                        FilterChip(
                            selected = selectedIntentFilter == intentFilter,
                            onClick = { selectedIntentFilter = intentFilter },
                            label = { Text(intentFilter.label, maxLines = 1) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        )
                    }
                }
            }

            item(key = "status_filter_chips") {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                ) {
                    FilterChip(
                        selected = selectedFilter == TradeFilterMode.ALL,
                        onClick = { selectedFilter = TradeFilterMode.ALL },
                        label = { Text("All (${timeframeTrades.size})", maxLines = 1) }
                    )
                    FilterChip(
                        selected = selectedFilter == TradeFilterMode.CLOSED_ONLY,
                        onClick = { selectedFilter = TradeFilterMode.CLOSED_ONLY },
                        label = {
                            Text(
                                "Closed P&L (${analytics.closedTradesCount})",
                                maxLines = 1
                            )
                        }
                    )
                    FilterChip(
                        selected = selectedFilter == TradeFilterMode.OPEN_SWINGS,
                        onClick = { selectedFilter = TradeFilterMode.OPEN_SWINGS },
                        label = {
                            Text(
                                "Open Swings (${analytics.openSwingTradesCount})",
                                maxLines = 1
                            )
                        }
                    )
                }
            }

            if (displayedTrades.isEmpty()) {
                item(key = "empty_trading_list") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 40.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                imageVector = Icons.Default.Info,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                                modifier = Modifier.size(36.dp)
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = if (allTrades.isEmpty()) {
                                    "No trades recorded yet."
                                } else {
                                    "No trades match the selected timeframe and filters"
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            } else {
                items(
                    items = displayedTrades,
                    key = { "trade_${it.id}" },
                    contentType = { "trade_history_card" }
                ) { trade ->
                    val bName = brokerNameMap[trade.accountId] ?: "Demat"
                    TradingHistoryTradeCard(
                        trade = trade,
                        brokerName = bName,
                        onCardClick = { onNavigateToContractNote(trade.id) },
                        onExitTradeClick = { onNavigateToCloseSwingTrade(trade.id) }
                    )
                }
            }
        }
    }
}
