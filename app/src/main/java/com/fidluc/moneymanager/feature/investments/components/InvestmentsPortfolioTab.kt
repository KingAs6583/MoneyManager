package com.fidluc.moneymanager.feature.investments.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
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
import com.fidluc.moneymanager.core.ui.icons.ReceiptLong
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.core.utils.screenListContentPadding
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.AssetHoldingEntity
import com.fidluc.moneymanager.data.database.entity.InvestmentTradeEntity
import com.fidluc.moneymanager.data.database.model.AggregatedHolding
import com.fidluc.moneymanager.data.database.model.TradeStatus
import com.fidluc.moneymanager.feature.investments.PortfolioChip
import com.fidluc.moneymanager.feature.investments.PortfolioMetricsUiState
import com.fidluc.moneymanager.feature.investments.SecuritiesPortfolioTabUiState
import com.fidluc.moneymanager.ui.theme.financialColors
import com.fidluc.moneymanager.ui.theme.financialTypography
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun InvestmentsPortfolioTab(
    modifier: Modifier = Modifier,
    metrics: PortfolioMetricsUiState,
    selectedBrokerId: Long?,
    selectedChip: PortfolioChip,
    equityHoldings: List<AggregatedHolding>,
    mutualFunds: List<AggregatedHolding>,
    fixedIncomeHoldings: List<AggregatedHolding> = emptyList(),
    swingTrades: List<InvestmentTradeEntity>,
    orderBookTrades: List<InvestmentTradeEntity>,
    brokerAccounts: List<AccountEntity>,
    physicalAssets: List<AssetHoldingEntity> = emptyList(),
    onSelectBroker: (accountId: Long?) -> Unit,
    onSelectChip: (PortfolioChip) -> Unit,
    onRequestRecordTrade: ((assetType: String) -> Unit)? = null,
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
        notes: String,
        sinkingFundAssetId: Long?
    ) -> Unit,
    onCloseSwingTrade: (tradeId: Long, exitPrice: Double, brokerage: Double, stt: Double, otherCharges: Double) -> Unit,
    onNavigateToStockDetail: (symbol: String) -> Unit = {},
    onNavigateToTradingPnL: () -> Unit = {},
    onUpdateSecurityPriceForSymbol: (symbol: String, newPrice: Double) -> Unit = { _, _ -> },
    bankAccounts: List<AccountEntity> = emptyList(),
    onLiquidateFixedIncome: (positionId: Long, destinationBankAccountId: Long, finalSettlementAmount: Double) -> Unit = { _, _, _ -> }
) {
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors
    val accountNameMap = remember(brokerAccounts) { brokerAccounts.associate { it.id to it.name } }

    var showRecordTradeSheet by remember { mutableStateOf(false) }
    var recordTradeInitialAssetType by remember { mutableStateOf("EQUITY") }
    var selectedHoldingForPriceUpdate by remember { mutableStateOf<AggregatedHolding?>(null) }
    var selectedTradeForContractNote by remember { mutableStateOf<InvestmentTradeEntity?>(null) }
    var selectedSwingTradeForClose by remember { mutableStateOf<InvestmentTradeEntity?>(null) }
    var selectedHoldingForLiquidation by remember { mutableStateOf<AggregatedHolding?>(null) }
    var selectedHoldingForQuickBuy by remember { mutableStateOf<AggregatedHolding?>(null) }
    var swingSubFilter by remember { mutableStateOf<TradeStatus?>(null) }
    var brokerDropdownExpanded by remember { mutableStateOf(false) }

    val dateFormat = remember { SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()) }

    // Dynamic metrics tailored to the actively selected segment
    val (activeValue, activeInvested, activePnl) = remember(
        selectedChip,
        equityHoldings,
        mutualFunds,
        fixedIncomeHoldings,
        metrics
    ) {
        when (selectedChip) {
            PortfolioChip.HOLDINGS -> Triple(
                equityHoldings.sumOf { it.currentMarketValue },
                equityHoldings.sumOf { it.totalInvestedAmount },
                equityHoldings.sumOf { it.unrealizedPnl }
            )

            PortfolioChip.MUTUAL_FUNDS -> Triple(
                mutualFunds.sumOf { it.currentMarketValue },
                mutualFunds.sumOf { it.totalInvestedAmount },
                mutualFunds.sumOf { it.unrealizedPnl }
            )

            PortfolioChip.FIXED_INCOME -> Triple(
                fixedIncomeHoldings.sumOf { it.currentMarketValue },
                fixedIncomeHoldings.sumOf { it.totalInvestedAmount },
                fixedIncomeHoldings.sumOf { if (it.unrealizedPnl != 0.0) it.unrealizedPnl else it.accruedInterest }
            )

            PortfolioChip.TRADING -> Triple(
                metrics.tradingNetPnl,
                0.0,
                metrics.tradingNetPnl
            )

            PortfolioChip.ORDER_BOOK -> Triple(
                metrics.totalPortfolioValue,
                metrics.totalInvestedAmount,
                metrics.totalUnrealizedPnl
            )
        }
    }

    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = screenListContentPadding(hasFab = true),
        modifier = modifier.fillMaxSize()
    ) {
        // 0. Compact Demat Selector & Order Book Action Bar
        item(key = "demat_and_orders_bar") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Left: Compact Demat Dropdown Selector
                Box {
                    val selectedAccount = brokerAccounts.find { it.id == selectedBrokerId }
                    val dematLabel = selectedAccount?.name
                        ?: "All Demats (${equityHoldings.size + mutualFunds.size + fixedIncomeHoldings.size})"
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        border = BorderStroke(
                            1.dp,
                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                        ),
                        modifier = Modifier.clickable { brokerDropdownExpanded = true }
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = dematLabel,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Icon(
                                imageVector = Icons.Default.KeyboardArrowDown,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    DropdownMenu(
                        expanded = brokerDropdownExpanded,
                        onDismissRequest = { brokerDropdownExpanded = false }
                    ) {
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = "All Demats (${equityHoldings.size + mutualFunds.size + fixedIncomeHoldings.size})",
                                    fontWeight = if (selectedBrokerId == null) FontWeight.Bold else FontWeight.Normal
                                )
                            },
                            onClick = {
                                onSelectBroker(null)
                                brokerDropdownExpanded = false
                            }
                        )
                        brokerAccounts.forEach { broker ->
                            val isSelected = selectedBrokerId == broker.id
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = broker.name,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                    )
                                },
                                onClick = {
                                    onSelectBroker(broker.id)
                                    brokerDropdownExpanded = false
                                }
                            )
                        }
                    }
                }

                // Right: Dedicated Order Book & Contract Notes Pill
                val isOrderBookActive = selectedChip == PortfolioChip.ORDER_BOOK
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (isOrderBookActive) MaterialTheme.colorScheme.primary.copy(alpha = 0.15f) else MaterialTheme.colorScheme.surfaceVariant.copy(
                        alpha = 0.4f
                    ),
                    border = BorderStroke(
                        1.dp,
                        if (isOrderBookActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant.copy(
                            alpha = 0.4f
                        )
                    ),
                    modifier = Modifier.clickable {
                        if (isOrderBookActive) onSelectChip(PortfolioChip.HOLDINGS)
                        else onSelectChip(PortfolioChip.ORDER_BOOK)
                    }
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ReceiptLong,
                            contentDescription = "Order Book",
                            modifier = Modifier.size(14.dp),
                            tint = if (isOrderBookActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Orders (${orderBookTrades.size})",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (isOrderBookActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // 1. Balanced 4-Way Segmented Tabs (Placed ABOVE Hero Card for Clear Visual Hierarchy): [ Stocks & ETFs | Mutual Funds | Fixed Income | Swing ]
        item(key = "portfolio_segmented_bar") {
            val primaryTabs = remember {
                listOf(
                    PortfolioChip.HOLDINGS to "Stocks & ETFs",
                    PortfolioChip.MUTUAL_FUNDS to "Mutual Funds",
                    PortfolioChip.FIXED_INCOME to "Fixed Income",
                    PortfolioChip.TRADING to "Swing"
                )
            }
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    primaryTabs.forEach { (chip, title) ->
                        val isSelected = selectedChip == chip
                        val count = when (chip) {
                            PortfolioChip.HOLDINGS -> equityHoldings.size
                            PortfolioChip.MUTUAL_FUNDS -> mutualFunds.size
                            PortfolioChip.FIXED_INCOME -> fixedIncomeHoldings.size
                            PortfolioChip.TRADING -> swingTrades.size
                            else -> 0
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (isSelected) MaterialTheme.colorScheme.surface else Color.Transparent,
                            border = if (isSelected) BorderStroke(
                                1.dp,
                                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                            ) else null,
                            modifier = Modifier
                                .weight(1f)
                                .clickable { onSelectChip(chip) }
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                                modifier = Modifier.padding(vertical = 8.dp, horizontal = 2.dp)
                            ) {
                                Text(
                                    text = title,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontSize = 11.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isSelected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "($count)",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontSize = 10.sp,
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(
                                        alpha = 0.7f
                                    ),
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }

        // 2. Zerodha Kite-Style Dynamic Hero Summary Banner with Asset Allocation Bar
        item(key = "portfolio_hero_card") {
            val stockVal =
                remember(equityHoldings) { equityHoldings.sumOf { it.currentMarketValue } }
            val mfVal = remember(mutualFunds) { mutualFunds.sumOf { it.currentMarketValue } }
            val fiVal =
                remember(fixedIncomeHoldings) { fixedIncomeHoldings.sumOf { it.currentMarketValue } }
            PortfolioHeroCard(
                metrics = metrics,
                selectedChip = selectedChip,
                equityCount = equityHoldings.size,
                mutualFundCount = mutualFunds.size,
                fixedIncomeCount = fixedIncomeHoldings.size,
                formatter = formatter,
                onNavigateToTradingPnL = onNavigateToTradingPnL,
                activeValue = activeValue,
                activeInvested = activeInvested,
                activePnl = activePnl,
                stockValue = stockVal,
                mfValue = mfVal,
                fixedIncomeValue = fiVal
            )
        }

        // 3. Main Content Rendering
        when (selectedChip) {
            PortfolioChip.HOLDINGS -> {
                if (equityHoldings.isEmpty()) {
                    item(key = "empty_holdings") {
                        EmptyStateView(
                            title = "No Stocks / Holdings",
                            subtitle = "Log your share purchases to aggregate holdings across Zerodha, Groww, and other demats.",
                            buttonText = "+ Buy Stock / Holding",
                            onAction = {
                                onRequestRecordTrade?.invoke("EQUITY") ?: run {
                                    recordTradeInitialAssetType = "EQUITY"
                                    showRecordTradeSheet = true
                                }
                            }
                        )
                    }
                } else {
                    items(
                        items = equityHoldings,
                        key = { "holding_${it.symbol}" },
                        contentType = { "holding_card" }
                    ) { holding ->
                        AggregatedHoldingCard(
                            holding = holding,
                            onClick = { onNavigateToStockDetail(holding.symbol) },
                            onLiquidateClick = { selectedHoldingForLiquidation = it },
                            onUpdatePriceClick = { selectedHoldingForPriceUpdate = it },
                            onBuyMoreClick = { h ->
                                selectedHoldingForQuickBuy = h
                                recordTradeInitialAssetType = h.assetType
                                showRecordTradeSheet = true
                            }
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
                            onAction = {
                                onRequestRecordTrade?.invoke("MUTUAL_FUND") ?: run {
                                    recordTradeInitialAssetType = "MUTUAL_FUND"
                                    showRecordTradeSheet = true
                                }
                            }
                        )
                    }
                } else {
                    items(
                        items = mutualFunds,
                        key = { "mf_${it.symbol}" },
                        contentType = { "holding_card" }
                    ) { mf ->
                        AggregatedHoldingCard(
                            holding = mf,
                            onClick = { onNavigateToStockDetail(mf.symbol) },
                            onLiquidateClick = { selectedHoldingForLiquidation = it },
                            onUpdatePriceClick = { selectedHoldingForPriceUpdate = it },
                            onBuyMoreClick = { h ->
                                selectedHoldingForQuickBuy = h
                                recordTradeInitialAssetType = h.assetType
                                showRecordTradeSheet = true
                            }
                        )
                    }
                }
            }

            PortfolioChip.FIXED_INCOME -> {
                if (fixedIncomeHoldings.isEmpty()) {
                    item(key = "empty_fixed_income") {
                        EmptyStateView(
                            title = "No Fixed Income Positions",
                            subtitle = "Track Fixed Deposits, Government Bonds, Sovereign Gold Bonds (SGBs), and T-Bills.",
                            buttonText = "+ Add Fixed Income",
                            onAction = {
                                onRequestRecordTrade?.invoke("FIXED_DEPOSIT") ?: run {
                                    recordTradeInitialAssetType = "FIXED_DEPOSIT"
                                    showRecordTradeSheet = true
                                }
                            }
                        )
                    }
                } else {
                    items(
                        items = fixedIncomeHoldings,
                        key = { "fixed_income_${it.symbol}" },
                        contentType = { "holding_card" }
                    ) { holding ->
                        AggregatedHoldingCard(
                            holding = holding,
                            onClick = { onNavigateToStockDetail(holding.symbol) },
                            onLiquidateClick = { selectedHoldingForLiquidation = it },
                            onUpdatePriceClick = { selectedHoldingForPriceUpdate = it }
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
                        key = { "swing_${it.id}" },
                        contentType = { "swing_trade_card" }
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
                    item(key = "order_book_metrics") {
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
                                        text = "${orderBookTrades.size} Orders",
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
                                            text = (if (metrics.tradingNetPnl >= 0.0) "+" else "") + formatter.format(
                                                metrics.tradingNetPnl
                                            ),
                                            style = MaterialTheme.financialTypography.medium,
                                            fontWeight = FontWeight.Bold,
                                            color = if (metrics.tradingNetPnl >= 0.0) finColors.income else finColors.expense
                                        )
                                    }

                                    Column(horizontalAlignment = Alignment.End) {
                                        Text(
                                            text = "Taxes & Charges (STT+Brokerage)",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            text = "-${formatter.format(metrics.tradingChargesPaid)}",
                                            style = MaterialTheme.financialTypography.medium,
                                            fontWeight = FontWeight.Bold,
                                            color = finColors.expense
                                        )
                                    }
                                }
                            }
                        }
                    }

                    items(
                        items = orderBookTrades,
                        key = { "order_${it.id}" },
                        contentType = { "order_card" }
                    ) { trade ->
                        val bName = accountNameMap[trade.accountId] ?: "Demat #${trade.accountId}"
                        val orderQtyStr = if (trade.quantity % 1.0 == 0.0) trade.quantity.toLong()
                            .toString() else String.format(Locale.US, "%.2f", trade.quantity)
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
                                            color = if (trade.tradeType.name.startsWith("BUY")) MaterialTheme.colorScheme.primary.copy(
                                                alpha = 0.12f
                                            ) else finColors.expense.copy(alpha = 0.12f)
                                        ) {
                                            Text(
                                                text = trade.tradeType.name,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = if (trade.tradeType.name.startsWith("BUY")) MaterialTheme.colorScheme.primary else finColors.expense,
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
                                        text = "$orderQtyStr Qty @ ${formatter.format(trade.entryPrice)} • $bName",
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
                                    if (trade.tradeStatus == TradeStatus.CLOSED) {
                                        Text(
                                            text = (if (trade.netPnl >= 0.0) "+P&L: " else "P&L: ") + formatter.format(
                                                trade.netPnl
                                            ),
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = if (trade.netPnl >= 0.0) finColors.income else finColors.expense,
                                            maxLines = 1
                                        )
                                    } else {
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
    }

    // Modal BottomSheets
    if (showRecordTradeSheet) {
        RecordTradeSheet(
            brokerAccounts = brokerAccounts,
            physicalAssets = physicalAssets,
            existingHoldings = remember(
                equityHoldings,
                mutualFunds
            ) { equityHoldings + mutualFunds },
            initialBrokerId = selectedBrokerId,
            initialSymbol = selectedHoldingForQuickBuy?.symbol ?: "",
            initialCompanyName = selectedHoldingForQuickBuy?.name ?: "",
            initialAssetType = recordTradeInitialAssetType,
            initialPrice = selectedHoldingForQuickBuy?.currentPrice,
            onDismiss = {
                showRecordTradeSheet = false
                selectedHoldingForQuickBuy = null
            },
            onSaveTrade = { brokerId, symbol, companyName, assetType, mode, qty, price, exitPrice, brokerage, stt, stampDuty, exch, gst, dp, notes, sinking ->
                onRecordTrade(
                    brokerId,
                    symbol,
                    companyName,
                    assetType,
                    mode,
                    qty,
                    price,
                    exitPrice,
                    brokerage,
                    stt,
                    stampDuty,
                    exch,
                    gst,
                    dp,
                    notes,
                    sinking
                )
                selectedHoldingForQuickBuy = null
            }
        )
    }

    selectedTradeForContractNote?.let { trade ->
        val bName = accountNameMap[trade.accountId] ?: "Demat #${trade.accountId}"
        TradeContractNoteSheet(
            trade = trade,
            brokerName = bName,
            onDismiss = { selectedTradeForContractNote = null },
            onNavigateToTradingPnL = onNavigateToTradingPnL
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
            },
            onNavigateToTradingPnL = onNavigateToTradingPnL
        )
    }

    selectedHoldingForLiquidation?.let { holding ->
        LiquidateFixedIncomeDialog(
            holding = holding,
            bankAccounts = bankAccounts,
            onDismiss = { selectedHoldingForLiquidation = null },
            onConfirm = { posId, bankId, amount ->
                onLiquidateFixedIncome(posId, bankId, amount)
                selectedHoldingForLiquidation = null
            }
        )
    }

    selectedHoldingForPriceUpdate?.let { holding ->
        UpdateSecurityPriceDialog(
            holding = holding,
            currencySymbol = formatter.currencySymbol,
            onConfirm = { newPrice ->
                onUpdateSecurityPriceForSymbol(holding.symbol, newPrice)
            },
            onDismiss = { selectedHoldingForPriceUpdate = null }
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
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                modifier = Modifier.size(52.dp)
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                    Icon(
                        imageVector = Icons.Default.Star,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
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
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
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
        notes: String,
        sinkingFundAssetId: Long?
    ) -> Unit,
    onCloseSwingTrade: (tradeId: Long, exitPrice: Double, brokerage: Double, stt: Double, otherCharges: Double) -> Unit,
    modifier: Modifier = Modifier,
    physicalAssets: List<AssetHoldingEntity> = emptyList(),
    onNavigateToStockDetail: (symbol: String) -> Unit = {},
    onUpdateSecurityPriceForSymbol: (symbol: String, newPrice: Double) -> Unit = { _, _ -> }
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
        physicalAssets = physicalAssets,
        onSelectBroker = onSelectBroker,
        onSelectChip = onSelectChip,
        onRecordTrade = onRecordTrade,
        onCloseSwingTrade = onCloseSwingTrade,
        onNavigateToStockDetail = onNavigateToStockDetail,
        onNavigateToTradingPnL = {},
        modifier = modifier,
        onUpdateSecurityPriceForSymbol = onUpdateSecurityPriceForSymbol
    )
}
