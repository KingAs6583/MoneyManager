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
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fidluc.moneymanager.core.ui.icons.AccountBalanceWallet
import com.fidluc.moneymanager.core.ui.icons.ReceiptLong
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.core.utils.screenListContentPadding
import com.fidluc.moneymanager.data.database.entity.InvestmentTradeEntity
import com.fidluc.moneymanager.data.database.model.AggregatedHolding
import com.fidluc.moneymanager.data.database.model.TradeStatus
import com.fidluc.moneymanager.feature.investments.HoldingFilter
import com.fidluc.moneymanager.feature.investments.HoldingSort
import com.fidluc.moneymanager.feature.investments.InvestmentsViewModel
import com.fidluc.moneymanager.feature.investments.PortfolioChip
import com.fidluc.moneymanager.ui.theme.financialColors
import java.util.Calendar

@Composable
fun InvestmentsPortfolioTab(
    viewModel: InvestmentsViewModel,
    searchQuery: String,
    modifier: Modifier = Modifier,
    onRequestRecordTrade: ((assetType: String, symbol: String, companyName: String, price: Double?) -> Unit)? = null,
    onNavigateToCloseSwingTrade: (tradeId: Long) -> Unit = {},
    onNavigateToStockDetail: (symbol: String) -> Unit = {},
    onNavigateToTradingPnL: () -> Unit = {},
    onNavigateToAccountDetail: (accountId: Long) -> Unit = {},
    onNavigateToEditTrade: ((tradeId: Long) -> Unit)? = null
) {
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors

    val metrics by viewModel.portfolioMetricsState.collectAsStateWithLifecycle()
    val selectedBrokerId by viewModel.selectedBrokerId.collectAsStateWithLifecycle()
    val selectedChip by viewModel.selectedPortfolioChip.collectAsStateWithLifecycle()
    val brokerAccounts by viewModel.brokerAccountsState.collectAsStateWithLifecycle()
    val brokerBalances by viewModel.brokerBalancesState.collectAsStateWithLifecycle()
    val accountNameMap = remember(brokerAccounts) { brokerAccounts.associate { it.id to it.name } }

    // Collect holdings streams when on any holdings/fixed-income chip so PortfolioHeroCard's
    // proportional allocation bar remains accurate; Trading, Order Book, and Bank Accounts remain lazy.
    val isHoldingsGroup = selectedChip == PortfolioChip.HOLDINGS ||
            selectedChip == PortfolioChip.MUTUAL_FUNDS ||
            selectedChip == PortfolioChip.FIXED_INCOME
    val equityHoldings = if (isHoldingsGroup) {
        viewModel.equityHoldingsState.collectAsStateWithLifecycle().value
    } else emptyList()
    val mutualFunds = if (isHoldingsGroup) {
        viewModel.mutualFundsState.collectAsStateWithLifecycle().value
    } else emptyList()
    val fixedIncomeHoldings = if (isHoldingsGroup) {
        viewModel.fixedIncomeHoldingsState.collectAsStateWithLifecycle().value
    } else emptyList()
    val swingTrades = if (selectedChip == PortfolioChip.TRADING) {
        viewModel.swingTradesState.collectAsStateWithLifecycle().value
    } else emptyList()
    val orderBookTrades = if (selectedChip == PortfolioChip.ORDER_BOOK) {
        viewModel.orderBookState.collectAsStateWithLifecycle().value
    } else emptyList()

    var selectedHoldingForPriceUpdate by remember { mutableStateOf<AggregatedHolding?>(null) }
    var selectedTradeForContractNote by remember { mutableStateOf<InvestmentTradeEntity?>(null) }
    var selectedHoldingForLiquidation by remember { mutableStateOf<AggregatedHolding?>(null) }
    var holdingFilter by remember { mutableStateOf(HoldingFilter.ALL) }
    var holdingSort by remember { mutableStateOf(HoldingSort.VALUE_DESC) }
    var swingSubFilter by remember { mutableStateOf<TradeStatus?>(null) }
    var orderWindow by remember { mutableStateOf(OrderBookWindow.DAYS_30) }
    var brokerDropdownExpanded by remember { mutableStateOf(false) }

    val filteredOrderBookTrades = remember(orderBookTrades, orderWindow) {
        if (orderWindow == OrderBookWindow.ALL || orderBookTrades.isEmpty()) {
            orderBookTrades
        } else {
            val cutoffMillis = when (orderWindow) {
                OrderBookWindow.TODAY -> Calendar.getInstance().apply {
                    set(Calendar.HOUR_OF_DAY, 0)
                    set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }.timeInMillis

                OrderBookWindow.DAYS_7 -> System.currentTimeMillis() - 7L * 24 * 60 * 60 * 1000
                OrderBookWindow.DAYS_30 -> System.currentTimeMillis() - 30L * 24 * 60 * 60 * 1000
                OrderBookWindow.ALL -> 0L
            }
            orderBookTrades.filter { (it.exitTimestamp ?: it.tradeTimestamp) >= cutoffMillis }
        }
    }

    val activeSummary by remember(
        selectedChip,
        equityHoldings,
        mutualFunds,
        fixedIncomeHoldings,
        metrics
    ) {
        derivedStateOf {
            when (selectedChip) {
                PortfolioChip.HOLDINGS -> sumHoldingsSinglePass(
                    equityHoldings,
                    useAccruedFallback = false
                )

                PortfolioChip.MUTUAL_FUNDS -> sumHoldingsSinglePass(
                    mutualFunds,
                    useAccruedFallback = false
                )

                PortfolioChip.FIXED_INCOME -> sumHoldingsSinglePass(
                    fixedIncomeHoldings,
                    useAccruedFallback = true
                )

                PortfolioChip.TRADING -> PortfolioSummaryTotals(
                    metrics.tradingNetPnl,
                    0.0,
                    metrics.tradingNetPnl
                )

                PortfolioChip.ORDER_BOOK -> PortfolioSummaryTotals(
                    metrics.totalPortfolioValue,
                    metrics.totalInvestedAmount,
                    metrics.totalUnrealizedPnl
                )
            }
        }
    }
    val stockVal by remember(equityHoldings) {
        derivedStateOf { equityHoldings.sumOf { it.currentMarketValue } }
    }
    val mfVal by remember(mutualFunds) {
        derivedStateOf { mutualFunds.sumOf { it.currentMarketValue } }
    }
    val fiVal by remember(fixedIncomeHoldings) {
        derivedStateOf { fixedIncomeHoldings.sumOf { it.currentMarketValue } }
    }
    val sortedEquityHoldings by remember(equityHoldings, holdingFilter, holdingSort) {
        derivedStateOf { filterAndSortHoldings(equityHoldings, holdingFilter, holdingSort) }
    }
    val sortedMutualFunds by remember(mutualFunds, holdingFilter, holdingSort) {
        derivedStateOf { filterAndSortHoldings(mutualFunds, holdingFilter, holdingSort) }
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
                Box {
                    val selectedAccount = brokerAccounts.find { it.id == selectedBrokerId }
                    val dematLabel = selectedAccount?.name ?: "All Demats (${brokerAccounts.size})"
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

                    if (brokerDropdownExpanded) {
                        DropdownMenu(
                            expanded = brokerDropdownExpanded,
                            onDismissRequest = { brokerDropdownExpanded = false }
                        ) {
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = "All Demats (${brokerAccounts.size})",
                                        fontWeight = if (selectedBrokerId == null) FontWeight.Bold else FontWeight.Normal
                                    )
                                },
                                onClick = {
                                    viewModel.selectBrokerFilter(null)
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
                                        viewModel.selectBrokerFilter(broker.id)
                                        brokerDropdownExpanded = false
                                    }
                                )
                            }
                        }
                    }
                }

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
                        if (isOrderBookActive) viewModel.selectPortfolioChip(PortfolioChip.HOLDINGS)
                        else viewModel.selectPortfolioChip(PortfolioChip.ORDER_BOOK)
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
                            text = "Orders",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (isOrderBookActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // Demat Cash Balance Strip when a specific broker is selected
        if (selectedBrokerId != null) {
            item(key = "demat_cash_strip") {
                val brokerName = accountNameMap[selectedBrokerId] ?: "Demat"
                val cashBalance = brokerBalances[selectedBrokerId] ?: 0.0
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = finColors.walletBlue.copy(alpha = 0.08f),
                    border = BorderStroke(1.dp, finColors.walletBlue.copy(alpha = 0.25f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onNavigateToAccountDetail(selectedBrokerId!!) }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = AccountBalanceWallet,
                                contentDescription = null,
                                tint = finColors.walletBlue,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "$brokerName Available Cash",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Text(
                            text = formatter.formatOverview(cashBalance),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = finColors.walletBlue
                        )
                    }
                }
            }
        }

        // 1. 4-Way Segmented Tabs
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
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                            border = if (isSelected) BorderStroke(
                                1.dp,
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
                            ) else null,
                            modifier = Modifier
                                .weight(1f)
                                .clickable { viewModel.selectPortfolioChip(chip) }
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(vertical = 8.dp, horizontal = 2.dp)
                            ) {
                                Text(
                                    text = title,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontSize = 11.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }

        // 2. Hero Card
        if (selectedChip != PortfolioChip.ORDER_BOOK) {
            item(key = "portfolio_hero_card") {
                PortfolioHeroCard(
                    metrics = metrics,
                    selectedChip = selectedChip,
                    equityCount = equityHoldings.size,
                    mutualFundCount = mutualFunds.size,
                    fixedIncomeCount = fixedIncomeHoldings.size,
                    onNavigateToTradingPnL = onNavigateToTradingPnL,
                    activeValue = activeSummary.value,
                    activeInvested = activeSummary.invested,
                    activePnl = activeSummary.pnl,
                    stockValue = stockVal,
                    mfValue = mfVal,
                    fixedIncomeValue = fiVal
                )
            }
        }

        // 3. Active Sub-Tab Content
        when (selectedChip) {
            PortfolioChip.HOLDINGS -> holdingsSubTabItems(
                holdings = sortedEquityHoldings,
                isMutualFund = false,
                searchQuery = searchQuery,
                selectedFilter = holdingFilter,
                selectedSort = holdingSort,
                onFilterChange = { holdingFilter = it },
                onCycleSort = {
                    val entries = HoldingSort.entries
                    holdingSort = entries[(holdingSort.ordinal + 1) % entries.size]
                },
                onNavigateToStockDetail = onNavigateToStockDetail,
                onSelectLiquidate = { selectedHoldingForLiquidation = it },
                onSelectUpdatePrice = { selectedHoldingForPriceUpdate = it },
                onRequestRecordTrade = onRequestRecordTrade
            )

            PortfolioChip.MUTUAL_FUNDS -> holdingsSubTabItems(
                holdings = sortedMutualFunds,
                isMutualFund = true,
                searchQuery = searchQuery,
                selectedFilter = holdingFilter,
                selectedSort = holdingSort,
                onFilterChange = { holdingFilter = it },
                onCycleSort = {
                    val entries = HoldingSort.entries
                    holdingSort = entries[(holdingSort.ordinal + 1) % entries.size]
                },
                onNavigateToStockDetail = onNavigateToStockDetail,
                onSelectLiquidate = { selectedHoldingForLiquidation = it },
                onSelectUpdatePrice = { selectedHoldingForPriceUpdate = it },
                onRequestRecordTrade = onRequestRecordTrade
            )

            PortfolioChip.FIXED_INCOME -> fixedIncomeSubTabItems(
                fixedIncomeHoldings = fixedIncomeHoldings,
                searchQuery = searchQuery,
                onNavigateToStockDetail = onNavigateToStockDetail,
                onSelectLiquidate = { selectedHoldingForLiquidation = it },
                onSelectUpdatePrice = { selectedHoldingForPriceUpdate = it },
                onRequestRecordTrade = onRequestRecordTrade
            )

            PortfolioChip.TRADING -> swingTradesSubTabItems(
                swingTrades = swingTrades,
                openSwingTradesCount = metrics.openSwingTradesCount,
                searchQuery = searchQuery,
                swingSubFilter = swingSubFilter,
                accountNameMap = accountNameMap,
                onFilterChange = { swingSubFilter = it },
                onSelectContractNote = { selectedTradeForContractNote = it },
                onNavigateToCloseSwingTrade = onNavigateToCloseSwingTrade,
                onRequestRecordTrade = onRequestRecordTrade
            )

            PortfolioChip.ORDER_BOOK -> orderBookSubTabItems(
                orderBookTrades = orderBookTrades,
                filteredOrderBookTrades = filteredOrderBookTrades,
                orderWindow = orderWindow,
                searchQuery = searchQuery,
                metrics = metrics,
                accountNameMap = accountNameMap,
                formatter = formatter,
                onWindowChange = { orderWindow = it },
                onSelectContractNote = { selectedTradeForContractNote = it },
                onNavigateToTradingPnL = onNavigateToTradingPnL,
                onRequestRecordTrade = onRequestRecordTrade
            )
        }
    }

    selectedTradeForContractNote?.let { trade ->
        val bName = accountNameMap[trade.accountId] ?: "Demat #${trade.accountId}"
        TradeContractNoteSheet(
            trade = trade,
            brokerName = bName,
            onDismiss = { selectedTradeForContractNote = null },
            onNavigateToTradingPnL = onNavigateToTradingPnL,
            onEditTrade = onNavigateToEditTrade?.let { editNav ->
                { selected -> editNav(selected.id) }
            }
        )
    }

    selectedHoldingForLiquidation?.let { holding ->
        // Lazily collect bankAccounts only when liquidation sheet is actually opened
        val bankAccounts by viewModel.bankAccountsState.collectAsStateWithLifecycle()
        LiquidateFixedIncomeDialog(
            holding = holding,
            bankAccounts = bankAccounts,
            onDismiss = { selectedHoldingForLiquidation = null },
            onConfirm = { posId, bankId, amount ->
                viewModel.liquidateFixedIncomePosition(posId, bankId, amount)
                selectedHoldingForLiquidation = null
            }
        )
    }

    selectedHoldingForPriceUpdate?.let { holding ->
        UpdateSecurityPriceDialog(
            holding = holding,
            currencySymbol = formatter.currencySymbol,
            onConfirm = { newPrice ->
                viewModel.updateSecurityPriceForSymbol(holding.symbol, newPrice)
            },
            onDismiss = { selectedHoldingForPriceUpdate = null }
        )
    }
}

@Composable
internal fun PortfolioSearchEmptyMessage(
    query: String,
    noun: String
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 36.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = "No $noun matching \"$query\"",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 13.sp
        )
    }
}

@Composable
internal fun PortfolioEmptyStateCard(
    title: String,
    subtitle: String,
    buttonText: String,
    onAction: () -> Unit
) {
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

private data class PortfolioSummaryTotals(
    val value: Double,
    val invested: Double,
    val pnl: Double
)

private fun sumHoldingsSinglePass(
    holdings: List<AggregatedHolding>,
    useAccruedFallback: Boolean
): PortfolioSummaryTotals {
    var totalVal = 0.0
    var totalInvested = 0.0
    var totalPnl = 0.0
    for (h in holdings) {
        totalVal += h.currentMarketValue
        totalInvested += h.totalInvestedAmount
        totalPnl += if (useAccruedFallback && h.unrealizedPnl == 0.0) h.accruedInterest else h.unrealizedPnl
    }
    return PortfolioSummaryTotals(totalVal, totalInvested, totalPnl)
}
