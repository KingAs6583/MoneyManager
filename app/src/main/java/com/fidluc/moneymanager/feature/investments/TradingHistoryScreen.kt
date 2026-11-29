package com.fidluc.moneymanager.feature.investments

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DividerDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fidluc.moneymanager.core.ui.components.AppScreenContainer
import com.fidluc.moneymanager.core.ui.components.DrilldownTopBar
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.core.utils.DateUtils
import com.fidluc.moneymanager.core.utils.screenListContentPadding
import com.fidluc.moneymanager.data.database.entity.InvestmentTradeEntity
import com.fidluc.moneymanager.data.database.model.IntentTag
import com.fidluc.moneymanager.data.database.model.TradeStatus
import com.fidluc.moneymanager.data.database.model.TradeType
import com.fidluc.moneymanager.feature.investments.components.TradeContractNoteSheet
import com.fidluc.moneymanager.ui.theme.financialColors
import com.fidluc.moneymanager.ui.theme.financialTypography
import java.util.Calendar
import java.util.Locale

enum class TradingTimeframe(val label: String) {
    ALL_TIME("All Time"),
    THIS_MONTH("This Month"),
    LAST_3_MONTHS("Last 3 Months"),
    THIS_FY("This FY")
}

private enum class TradeFilterMode {
    ALL,
    CLOSED_ONLY,
    OPEN_SWINGS
}

private fun getTimeframeStartMillis(timeframe: TradingTimeframe): Long {
    if (timeframe == TradingTimeframe.ALL_TIME) return Long.MIN_VALUE
    val cal = Calendar.getInstance()
    return when (timeframe) {
        TradingTimeframe.ALL_TIME -> Long.MIN_VALUE
        TradingTimeframe.THIS_MONTH -> {
            cal.set(Calendar.DAY_OF_MONTH, 1)
            cal.set(Calendar.HOUR_OF_DAY, 0)
            cal.set(Calendar.MINUTE, 0)
            cal.set(Calendar.SECOND, 0)
            cal.set(Calendar.MILLISECOND, 0)
            cal.timeInMillis
        }

        TradingTimeframe.LAST_3_MONTHS -> {
            cal.add(Calendar.MONTH, -3)
            cal.set(Calendar.HOUR_OF_DAY, 0)
            cal.set(Calendar.MINUTE, 0)
            cal.set(Calendar.SECOND, 0)
            cal.set(Calendar.MILLISECOND, 0)
            cal.timeInMillis
        }

        TradingTimeframe.THIS_FY -> {
            val currentYear = cal.get(Calendar.YEAR)
            val currentMonth = cal.get(Calendar.MONTH)
            val startYear = if (currentMonth >= Calendar.APRIL) currentYear else currentYear - 1
            cal.set(startYear, Calendar.APRIL, 1, 0, 0, 0)
            cal.set(Calendar.MILLISECOND, 0)
            cal.timeInMillis
        }
    }
}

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
    onNavigateToCloseSwingTrade: (tradeId: Long) -> Unit = {}
) {
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors

    val orderBookTrades by viewModel.orderBookState.collectAsStateWithLifecycle()
    val swingTrades by viewModel.swingTradesState.collectAsStateWithLifecycle()
    val auxiliaryState by viewModel.auxiliaryUiState.collectAsStateWithLifecycle()

    var selectedTimeframe by remember { mutableStateOf(TradingTimeframe.ALL_TIME) }
    var selectedFilter by remember { mutableStateOf(TradeFilterMode.ALL) }
    var selectedBrokerId by remember { mutableStateOf<Long?>(null) }
    var selectedTradeForContractNote by remember { mutableStateOf<InvestmentTradeEntity?>(null) }

    // Combine order book and swing trades into a unified sorted trade journal
    val allTrades = remember(orderBookTrades, swingTrades) {
        val tradeMap = mutableMapOf<Long, InvestmentTradeEntity>()
        orderBookTrades.forEach { tradeMap[it.id] = it }
        swingTrades.forEach { tradeMap[it.id] = it }
        tradeMap.values.sortedByDescending { it.exitTimestamp ?: it.tradeTimestamp }
    }

    // Trades filtered by Timeframe & Broker (analytics slice) computed on background dispatcher
    val timeframeTrades by produceState(
        initialValue = emptyList(),
        allTrades,
        selectedTimeframe,
        selectedBrokerId
    ) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            val startMillis = getTimeframeStartMillis(selectedTimeframe)
            allTrades.filter { trade ->
                val tradeTime = trade.exitTimestamp ?: trade.tradeTimestamp
                val inTimeframe = tradeTime >= startMillis
                val inBroker = selectedBrokerId == null || trade.accountId == selectedBrokerId
                inTimeframe && inBroker
            }
        }
    }

    // Single-pass institutional analytics calculation offloaded to Dispatchers.Default
    val analytics by produceState(initialValue = TradingAnalyticsData(), timeframeTrades) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            calculateTradingAnalytics(timeframeTrades)
        }
    }

    val netRealizedPnl = analytics.netRealizedPnl
    val grossRealizedPnl = analytics.grossRealizedPnl
    val totalChargesPaid = analytics.totalChargesPaid
    val chargesDragPct = analytics.chargesDragPct
    val winRatePct = analytics.winRatePct
    val profitFactor = analytics.profitFactor
    val avgWin = analytics.avgWin
    val avgLoss = analytics.avgLoss
    val payoffRatio = analytics.payoffRatio
    val bestTrade = analytics.bestTrade
    val worstTrade = analytics.worstTrade
    val avgHoldingDays = analytics.avgHoldingDays

    // Trades matching the active status sub-filter for the list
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
                title = "Trading Journal & P&L",
                onNavigateBack = onNavigateBack,
                showPrivacyToggle = true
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
            // 1. Timeframe Selection Carousel
            item(key = "timeframe_carousel") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TradingTimeframe.entries.forEach { tf ->
                        val isSelected = tf == selectedTimeframe
                        FilterChip(
                            selected = isSelected,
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

            // 2. Realized Net In-Pocket P&L Hero Card
            item(key = "trading_pnl_hero") {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Text(
                            text = "REALIZED IN-POCKET NET P&L • ${selectedTimeframe.label.uppercase()}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            letterSpacing = 0.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(6.dp))

                        val isProf = netRealizedPnl >= 0.0
                        Text(
                            text = (if (isProf) "+" else "") + formatter.format(netRealizedPnl),
                            style = MaterialTheme.typography.headlineMedium.copy(fontSize = 28.sp),
                            fontWeight = FontWeight.Bold,
                            color = if (isProf) finColors.income else finColors.expense,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "Net profit credited after all STT, exchange fees & brokerages",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )

                        Spacer(modifier = Modifier.height(14.dp))
                        HorizontalDivider(color = DividerDefaults.color.copy(alpha = 0.4f))
                        Spacer(modifier = Modifier.height(12.dp))

                        // 3-Column Zero-Wrap Financial Breakdown
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1.1f)) {
                                Text(
                                    text = "Gross Realized",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontSize = 10.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                val isGrossProf = grossRealizedPnl >= 0.0
                                Text(
                                    text = (if (isGrossProf) "+" else "") + formatter.formatOverview(
                                        grossRealizedPnl
                                    ),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isGrossProf) finColors.income else finColors.expense,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Total Charges",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontSize = 10.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "-${formatter.formatOverview(totalChargesPaid)}",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = finColors.expense,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Column(
                                modifier = Modifier.weight(0.9f),
                                horizontalAlignment = Alignment.End
                            ) {
                                Text(
                                    text = "Charges Drag",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontSize = 10.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                val dragStr = if (chargesDragPct > 0.0) String.format(
                                    Locale.US,
                                    "%.1f%%",
                                    chargesDragPct
                                ) else "0.0%"
                                Text(
                                    text = dragStr,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (chargesDragPct > 20.0) finColors.expense else if (chargesDragPct > 10.0) finColors.gold else MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            // 3. Trading Edge & Consistency Card (Institutional Metrics Suite)
            item(key = "trading_edge_card") {
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "TRADING EDGE & DISCIPLINE",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            letterSpacing = 0.5.sp
                        )
                        Spacer(modifier = Modifier.height(12.dp))

                        // Row 1: Profit Factor & Payoff Ratio
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Profit Factor",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                val pfStr =
                                    if (profitFactor.isInfinite()) "100% Win" else String.format(
                                    Locale.US,
                                    "%.2fx",
                                    profitFactor
                                )
                                Text(
                                    text = pfStr,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = if (profitFactor >= 1.5) finColors.income else if (profitFactor >= 1.0) finColors.gold else finColors.coral,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "Gross Wins / Losses",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontSize = 10.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Column(
                                modifier = Modifier.weight(1f),
                                horizontalAlignment = Alignment.End
                            ) {
                                Text(
                                    text = "Payoff Ratio",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                val payoffStr =
                                    if (payoffRatio.isInfinite()) "∞" else String.format(
                                        Locale.US,
                                        "%.2f:1",
                                        payoffRatio
                                    )
                                Text(
                                    text = payoffStr,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = if (payoffRatio >= 1.5) finColors.income else MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "Avg Win / Avg Loss",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontSize = 10.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))
                        HorizontalDivider(color = DividerDefaults.color.copy(alpha = 0.25f))
                        Spacer(modifier = Modifier.height(10.dp))

                        // Row 2: Win Rate & Avg Holding Days
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Win Rate",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                val winRateStr = if (analytics.closedTradesCount > 0) String.format(
                                    Locale.US,
                                    "%.1f%%",
                                    winRatePct
                                ) else "N/A"
                                Text(
                                    text = winRateStr,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = if (winRatePct >= 50.0) finColors.income else finColors.coral,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${analytics.winningCount}W / ${analytics.losingCount}L",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontSize = 10.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Column(
                                modifier = Modifier.weight(1f),
                                horizontalAlignment = Alignment.End
                            ) {
                                Text(
                                    text = "Avg Holding Duration",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                val holdingStr = if (avgHoldingDays > 0.0) String.format(
                                    Locale.US,
                                    "%.1f Days",
                                    avgHoldingDays
                                ) else if (analytics.closedTradesCount > 0) "Intraday" else "N/A"
                                Text(
                                    text = holdingStr,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${analytics.closedTradesCount} Closed Trades",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontSize = 10.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        // Best & Worst Outliers Strip
                        if (bestTrade != null && bestTrade.netPnl > 0.0 || worstTrade != null && worstTrade.netPnl < 0.0) {
                            Spacer(modifier = Modifier.height(10.dp))
                            HorizontalDivider(color = DividerDefaults.color.copy(alpha = 0.25f))
                            Spacer(modifier = Modifier.height(8.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (bestTrade != null && bestTrade.netPnl > 0.0) {
                                    Text(
                                        text = "Best: ${bestTrade.symbol} (+${
                                            formatter.formatOverview(
                                                bestTrade.netPnl
                                            )
                                        })",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = finColors.income,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                } else {
                                    Spacer(modifier = Modifier.width(1.dp))
                                }

                                if (worstTrade != null && worstTrade.netPnl < 0.0) {
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "Worst: ${worstTrade.symbol} (${
                                            formatter.formatOverview(
                                                worstTrade.netPnl
                                            )
                                        })",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = finColors.expense,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 4. Broker Demat Filter Carousel (if multiple exist)
            if (auxiliaryState.brokerageAccounts.size > 1) {
                item(key = "broker_chips") {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        item {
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
                        items(auxiliaryState.brokerageAccounts, key = { it.id }) { acc ->
                            FilterChip(
                                selected = selectedBrokerId == acc.id,
                                onClick = { selectedBrokerId = acc.id },
                                label = {
                                    Text(
                                        text = acc.name,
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

            // 5. Status Filter Chips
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

            // 6. Trade Journal Execution Cards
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
                                text = "No trades match the selected timeframe and filters",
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
                    val isBuy = trade.tradeType == TradeType.BUY
                    val isSell = trade.tradeType == TradeType.SELL
                    val isSwing =
                        trade.tradeType == TradeType.SWING || trade.intentTag == IntentTag.TRADING
                    val isClosed = trade.tradeStatus == TradeStatus.CLOSED
                    val isProfTrade = trade.netPnl >= 0.0

                    Card(
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(
                            1.dp,
                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { selectedTradeForContractNote = trade }
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            // Top Row: Symbol + Status Badge
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f, fill = false)
                                ) {
                                    Text(
                                        text = trade.symbol,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Surface(
                                        shape = RoundedCornerShape(4.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant
                                    ) {
                                        Text(
                                            text = bName,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(
                                                horizontal = 6.dp,
                                                vertical = 2.dp
                                            ),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.width(8.dp))

                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = when {
                                        !isClosed -> finColors.gold.copy(alpha = 0.15f)
                                        isBuy -> MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                                        isProfTrade -> finColors.income.copy(alpha = 0.12f)
                                        else -> finColors.expense.copy(alpha = 0.12f)
                                    }
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(
                                            horizontal = 8.dp,
                                            vertical = 4.dp
                                        )
                                    ) {
                                        Icon(
                                            imageVector = when {
                                                !isClosed -> Icons.Default.Star
                                                isBuy -> Icons.Default.Add
                                                isProfTrade -> Icons.Default.Check
                                                else -> Icons.Default.Close
                                            },
                                            contentDescription = null,
                                            tint = when {
                                                !isClosed -> finColors.gold
                                                isBuy -> MaterialTheme.colorScheme.primary
                                                isProfTrade -> finColors.income
                                                else -> finColors.expense
                                            },
                                            modifier = Modifier.size(13.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = when {
                                                !isClosed -> "OPEN SWING"
                                                isBuy -> "BUY"
                                                isProfTrade -> "+WIN"
                                                else -> "LOSS"
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            color = when {
                                                !isClosed -> finColors.gold
                                                isBuy -> MaterialTheme.colorScheme.primary
                                                isProfTrade -> finColors.income
                                                else -> finColors.expense
                                            }
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(8.dp))

                            // Details Row
                            val qtyStr = if (trade.quantity % 1.0 == 0.0) trade.quantity.toLong()
                                .toString() else "%.2f".format(trade.quantity)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f, fill = false)) {
                                    val actionPrefix = when {
                                        isBuy -> "Bought @"
                                        isSell -> "Sold @"
                                        else -> "Entry @"
                                    }
                                    val actionPrice =
                                        if (isSell && trade.exitPrice > 0.0) trade.exitPrice else trade.entryPrice
                                    Text(
                                        text = "$qtyStr Shares • $actionPrefix ${
                                            formatter.format(
                                                actionPrice
                                            )
                                        }",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (isClosed && isSwing && trade.exitPrice > 0.0) {
                                        Text(
                                            text = "Exited @ ${formatter.format(trade.exitPrice)}",
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    } else if (isSell && trade.entryPrice > 0.0) {
                                        Text(
                                            text = "Avg Cost: ${formatter.format(trade.entryPrice)}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.width(10.dp))

                                if (isBuy) {
                                    Column(horizontalAlignment = Alignment.End) {
                                        val totalOutflow =
                                            trade.quantity * trade.entryPrice + trade.totalCharges
                                        Text(
                                            text = formatter.format(totalOutflow),
                                            style = MaterialTheme.financialTypography.medium,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            textAlign = TextAlign.End,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "Total Outflow",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            textAlign = TextAlign.End,
                                            maxLines = 1
                                        )
                                    }
                                } else if (isClosed) {
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text(
                                            text = (if (isProfTrade) "+" else "") + formatter.format(
                                                trade.netPnl
                                            ),
                                            style = MaterialTheme.financialTypography.medium,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isProfTrade) finColors.income else finColors.expense,
                                            textAlign = TextAlign.End,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (trade.totalCharges > 0.0) {
                                            Text(
                                                text = "Charges: -${formatter.format(trade.totalCharges)}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = finColors.expense.copy(alpha = 0.8f),
                                                textAlign = TextAlign.End,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                } else {
                                    OutlinedButton(
                                        onClick = { onNavigateToCloseSwingTrade(trade.id) },
                                        shape = RoundedCornerShape(8.dp),
                                        contentPadding = androidx.compose.foundation.layout.PaddingValues(
                                            horizontal = 10.dp,
                                            vertical = 4.dp
                                        ),
                                        modifier = Modifier.height(32.dp)
                                    ) {
                                        Text(
                                            text = "Exit Trade",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(4.dp))
                            val holdingDurationStr =
                                if (isClosed && trade.exitTimestamp != null && trade.exitTimestamp > trade.tradeTimestamp) {
                                    val days = maxOf(
                                        1L,
                                        (trade.exitTimestamp - trade.tradeTimestamp) / (1000 * 60 * 60 * 24)
                                    )
                                    " • Held ${days}d"
                                } else ""
                            Text(
                                text = "${DateUtils.formatDateTime(trade.exitTimestamp ?: trade.tradeTimestamp)}$holdingDurationStr",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        // Modal Contract Note Sheet for full charges audit
        selectedTradeForContractNote?.let { trade ->
            val bName = brokerNameMap[trade.accountId] ?: "Demat #${trade.accountId}"
            TradeContractNoteSheet(
                trade = trade,
                brokerName = bName,
                onDismiss = { selectedTradeForContractNote = null }
            )
        }
    }
}

private data class TradingAnalyticsData(
    val netRealizedPnl: Double = 0.0,
    val grossRealizedPnl: Double = 0.0,
    val totalChargesPaid: Double = 0.0,
    val chargesDragPct: Double = 0.0,
    val winRatePct: Double = 0.0,
    val profitFactor: Double = 0.0,
    val avgWin: Double = 0.0,
    val avgLoss: Double = 0.0,
    val payoffRatio: Double = 0.0,
    val bestTrade: InvestmentTradeEntity? = null,
    val worstTrade: InvestmentTradeEntity? = null,
    val avgHoldingDays: Double = 0.0,
    val closedTradesCount: Int = 0,
    val openSwingTradesCount: Int = 0,
    val winningCount: Int = 0,
    val losingCount: Int = 0
)

private fun calculateTradingAnalytics(trades: List<InvestmentTradeEntity>): TradingAnalyticsData {
    var netRealizedPnl = 0.0
    var grossRealizedPnl = 0.0
    var totalChargesPaid = 0.0
    var totalGains = 0.0
    var totalLosses = 0.0
    var winningCount = 0
    var losingCount = 0
    var closedCount = 0
    var openCount = 0
    var holdingDaysSum = 0L
    var holdingDaysCount = 0
    var bestTrade: InvestmentTradeEntity? = null
    var worstTrade: InvestmentTradeEntity? = null

    for (trade in trades) {
        val isRealizedTrade = trade.tradeStatus == TradeStatus.CLOSED &&
                (trade.intentTag == IntentTag.TRADING || trade.tradeType == TradeType.SELL)
        if (isRealizedTrade) {
            totalChargesPaid += trade.totalCharges
            closedCount++
            netRealizedPnl += trade.netPnl
            grossRealizedPnl += trade.grossPnl
            if (trade.netPnl > 0.0) {
                winningCount++
                totalGains += trade.netPnl
            } else if (trade.netPnl < 0.0) {
                losingCount++
                totalLosses += kotlin.math.abs(trade.netPnl)
            }
            if (bestTrade == null || trade.netPnl > bestTrade.netPnl) {
                bestTrade = trade
            }
            if (worstTrade == null || trade.netPnl < worstTrade.netPnl) {
                worstTrade = trade
            }
            if (trade.exitTimestamp != null && trade.exitTimestamp > trade.tradeTimestamp) {
                val durationDays =
                    maxOf(1L, (trade.exitTimestamp - trade.tradeTimestamp) / (1000L * 60 * 60 * 24))
                holdingDaysSum += durationDays
                holdingDaysCount++
            }
        } else if (trade.tradeStatus == TradeStatus.OPEN) {
            openCount++
        }
    }

    val chargesDragPct =
        if (grossRealizedPnl > 0.0) (totalChargesPaid / grossRealizedPnl) * 100.0 else 0.0
    val totalClosed = winningCount + losingCount
    val winRatePct = if (totalClosed > 0) (winningCount.toDouble() / totalClosed) * 100.0 else 0.0
    val profitFactor =
        if (totalLosses > 0.0) totalGains / totalLosses else if (totalGains > 0.0) Double.POSITIVE_INFINITY else 0.0
    val avgWin = if (winningCount > 0) totalGains / winningCount else 0.0
    val avgLoss = if (losingCount > 0) totalLosses / losingCount else 0.0
    val payoffRatio =
        if (avgLoss > 0.0) avgWin / avgLoss else if (avgWin > 0.0) Double.POSITIVE_INFINITY else 0.0
    val avgHoldingDays =
        if (holdingDaysCount > 0) holdingDaysSum.toDouble() / holdingDaysCount else 0.0

    return TradingAnalyticsData(
        netRealizedPnl = netRealizedPnl,
        grossRealizedPnl = grossRealizedPnl,
        totalChargesPaid = totalChargesPaid,
        chargesDragPct = chargesDragPct,
        winRatePct = winRatePct,
        profitFactor = profitFactor,
        avgWin = avgWin,
        avgLoss = avgLoss,
        payoffRatio = payoffRatio,
        bestTrade = bestTrade,
        worstTrade = worstTrade,
        avgHoldingDays = avgHoldingDays,
        closedTradesCount = closedCount,
        openSwingTradesCount = openCount,
        winningCount = winningCount,
        losingCount = losingCount
    )
}
