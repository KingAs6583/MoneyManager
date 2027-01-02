package com.fidluc.moneymanager.feature.investments.brokers

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fidluc.moneymanager.core.ui.components.AppScreenContainer
import com.fidluc.moneymanager.core.ui.components.DrilldownTopBar
import com.fidluc.moneymanager.core.ui.components.StandardTransactionCard
import com.fidluc.moneymanager.core.ui.components.TopBarOverflowMenu
import com.fidluc.moneymanager.core.ui.components.TopBarOverflowMenuItem
import com.fidluc.moneymanager.core.ui.help.HelpTopic
import com.fidluc.moneymanager.core.ui.help.InfoIconButton
import com.fidluc.moneymanager.core.ui.icons.SwapHoriz
import com.fidluc.moneymanager.core.ui.privacy.LocalDateFormat
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.core.utils.DateUtils
import com.fidluc.moneymanager.core.utils.screenListContentPadding
import com.fidluc.moneymanager.feature.investments.portfolio.AggregatedHoldingCard
import com.fidluc.moneymanager.ui.theme.financialColors
import kotlinx.coroutines.launch
import java.util.Locale

private enum class BrokerTradeWindow(val label: String) {
    TODAY("Today"),
    DAYS_7("7D"),
    DAYS_30("30D"),
    ALL("All")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrokerDetailScreen(
    modifier: Modifier = Modifier,
    viewModel: BrokerDetailViewModel,
    onNavigateBack: () -> Unit,
    onNavigateToRecordTrade: (brokerId: Long) -> Unit,
    onNavigateToStockDetail: (symbol: String, assetType: String?) -> Unit,
    onNavigateToTransactionDetail: (journalId: Long) -> Unit,
    onNavigateToEditBroker: (brokerId: Long) -> Unit,
    onNavigateToContractNote: (tradeId: Long) -> Unit = {},
    onNavigateToExitSimulator: (brokerId: Long) -> Unit = {}
) {
    val summaryState by viewModel.summaryUiState.collectAsStateWithLifecycle()
    val holdings by viewModel.holdingsUiState.collectAsStateWithLifecycle()
    val trades by viewModel.tradesUiState.collectAsStateWithLifecycle()
    val ledger by viewModel.ledgerUiState.collectAsStateWithLifecycle()
    val hasMoreLedger by viewModel.hasMoreLedger.collectAsStateWithLifecycle()
    val bankAccounts by viewModel.bankAccountsUiState.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors
    val coroutineScope = rememberCoroutineScope()

    var showTransferSheet by remember { mutableStateOf(false) }
    var showOverflowMenu by remember { mutableStateOf(false) }

    val tabs = listOf(
        "Holdings (${holdings.size})",
        "Trades (${trades.size})",
        "Cash Ledger (${ledger.size})"
    )
    val pagerState = rememberPagerState(pageCount = { tabs.size })

    LaunchedEffect(Unit) {
        viewModel.userMessage.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    AppScreenContainer(
        topBar = {
            DrilldownTopBar(
                title = summaryState.account?.name ?: "Broker Details",
                subtitle = "Brokerage & Demat Account",
                onNavigateBack = onNavigateBack,
                showPrivacyToggle = true,
                actions = {
                    InfoIconButton(
                        topic = HelpTopic.BROKER_ACCOUNT_GUIDE,
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                    Box {
                        IconButton(onClick = { showOverflowMenu = true }) {
                            Icon(
                                imageVector = Icons.Default.MoreVert,
                                contentDescription = "More Options",
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        TopBarOverflowMenu(
                            expanded = showOverflowMenu,
                            onDismissRequest = { showOverflowMenu = false }
                        ) {
                            TopBarOverflowMenuItem(
                                text = "Edit Broker Account",
                                icon = Icons.Default.Edit,
                                onClick = {
                                    showOverflowMenu = false
                                    onNavigateToEditBroker(viewModel.brokerId)
                                }
                            )
                            TopBarOverflowMenuItem(
                                text = "Record Trade",
                                icon = Icons.Default.Add,
                                onClick = {
                                    showOverflowMenu = false
                                    onNavigateToRecordTrade(viewModel.brokerId)
                                }
                            )
                            TopBarOverflowMenuItem(
                                text = "Transfer Funds",
                                icon = Icons.Filled.SwapHoriz,
                                onClick = {
                                    showOverflowMenu = false
                                    showTransferSheet = true
                                }
                            )
                            TopBarOverflowMenuItem(
                                text = "Simulate Exit (In-Hand)",
                                icon = Icons.Filled.SwapHoriz,
                                onClick = {
                                    showOverflowMenu = false
                                    onNavigateToExitSimulator(viewModel.brokerId)
                                }
                            )
                        }
                    }
                }
            )
        },
        snackbarHostState = snackbarHostState,
        isStandalone = true,
        modifier = modifier.fillMaxSize()
    ) { innerPadding ->
        if (summaryState.isLoading) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                // Broker Wealth Summary Hero Card
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = "TOTAL BROKER ASSETS",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    letterSpacing = 1.sp
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = formatter.format(summaryState.totalWealth),
                                    style = MaterialTheme.typography.headlineMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }

                            // Unrealized P&L Pill
                            val isPnlPositive = summaryState.unrealizedPnl >= 0.0
                            val pnlColor =
                                if (isPnlPositive) finColors.income else finColors.expense
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = pnlColor.copy(alpha = 0.12f)
                            ) {
                                Column(
                                    modifier = Modifier.padding(
                                        horizontal = 10.dp,
                                        vertical = 6.dp
                                    ),
                                    horizontalAlignment = Alignment.End
                                ) {
                                    Text(
                                        text = (if (isPnlPositive) "+" else "") + formatter.format(
                                            summaryState.unrealizedPnl
                                        ),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = pnlColor
                                    )
                                    Text(
                                        text = String.format(
                                            Locale.US,
                                            "%.2f%%",
                                            summaryState.returnPercentage
                                        ),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = pnlColor
                                    )
                                }
                            }
                        }

                        // Sub-metrics: Invested Basis vs Securities Value vs Uninvested Cash
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                modifier = Modifier.weight(1f)
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text(
                                        text = "Invested",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = formatter.formatOverview(summaryState.investedAmount),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1
                                    )
                                }
                            }

                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                modifier = Modifier.weight(1f)
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text(
                                        text = "Securities",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = formatter.formatOverview(summaryState.portfolioValue),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1
                                    )
                                }
                            }

                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                modifier = Modifier.weight(1f)
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text(
                                        text = "Trading Cash",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = formatter.formatOverview(summaryState.cashBalance),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = finColors.walletBlue,
                                        maxLines = 1
                                    )
                                }
                            }
                        }

                        // Action Buttons: Transfer Cash & Record Trade
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = { showTransferSheet = true },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                ),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(38.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.SwapHoriz,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Transfer",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            Button(
                                onClick = { onNavigateToRecordTrade(viewModel.brokerId) },
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(38.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Add,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Trade",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                // Sliced Secondary Tab Row
                SecondaryTabRow(
                    selectedTabIndex = pagerState.currentPage,
                    containerColor = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    tabs.forEachIndexed { index, title ->
                        Tab(
                            selected = pagerState.currentPage == index,
                            onClick = {
                                coroutineScope.launch { pagerState.animateScrollToPage(index) }
                            },
                            text = {
                                Text(
                                    text = title,
                                    fontSize = 12.sp,
                                    fontWeight = if (pagerState.currentPage == index) FontWeight.Bold else FontWeight.Normal,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        )
                    }
                }

                // Horizontal Pager for the Sliced Tabs
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) { page ->
                    when (page) {
                        0 -> {
                            // Tab 0: Demat Holdings
                            if (holdings.isEmpty()) {
                                EmptyTabPlaceholder(
                                    title = "No holdings found for this broker",
                                    description = "Record a buy trade or add an opening security position to populate your portfolio.",
                                    actionLabel = "Record Trade",
                                    onActionClick = { onNavigateToRecordTrade(viewModel.brokerId) }
                                )
                            } else {
                                LazyColumn(
                                    modifier = Modifier.fillMaxSize(),
                                    contentPadding = screenListContentPadding(hasFab = false),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    items(
                                        items = holdings,
                                        key = { "holding_${it.symbol}_${it.assetType}" },
                                        contentType = { "holding_card" }
                                    ) { holding ->
                                        AggregatedHoldingCard(
                                            holding = holding,
                                            onClick = {
                                                onNavigateToStockDetail(
                                                    holding.symbol,
                                                    holding.assetType
                                                )
                                            },
                                            onBuyMoreClick = { onNavigateToRecordTrade(viewModel.brokerId) }
                                        )
                                    }
                                }
                            }
                        }

                        1 -> {
                            // Tab 1: Orders & Trades
                            if (trades.isEmpty()) {
                                EmptyTabPlaceholder(
                                    title = "No trades executed via this broker",
                                    description = "Trades executed with this broker account will appear here along with brokerage and STT charges.",
                                    actionLabel = "Record Trade",
                                    onActionClick = { onNavigateToRecordTrade(viewModel.brokerId) }
                                )
                            } else {
                                var tradeWindow by rememberSaveable {
                                    mutableStateOf(
                                        BrokerTradeWindow.DAYS_30
                                    )
                                }
                                val filteredTrades = remember(trades, tradeWindow) {
                                    if (tradeWindow == BrokerTradeWindow.ALL) {
                                        trades
                                    } else {
                                        val cutoff = when (tradeWindow) {
                                            BrokerTradeWindow.TODAY -> DateUtils.startOfTodayMillis()

                                            BrokerTradeWindow.DAYS_7 -> System.currentTimeMillis() - 7L * 24 * 60 * 60 * 1000
                                            BrokerTradeWindow.DAYS_30 -> System.currentTimeMillis() - 30L * 24 * 60 * 60 * 1000
                                            BrokerTradeWindow.ALL -> 0L
                                        }
                                        trades.filter {
                                            (it.exitTimestamp ?: it.tradeTimestamp) >= cutoff
                                        }
                                    }
                                }
                                val dateFormatPattern = LocalDateFormat.current
                                LazyColumn(
                                    modifier = Modifier.fillMaxSize(),
                                    contentPadding = screenListContentPadding(hasFab = false),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    item(key = "broker_trade_window_chips") {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .horizontalScroll(rememberScrollState()),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            BrokerTradeWindow.entries.forEach { window ->
                                                FilterChip(
                                                    selected = tradeWindow == window,
                                                    onClick = { tradeWindow = window },
                                                    label = {
                                                        Text(
                                                            text = if (window == BrokerTradeWindow.ALL) "All (${trades.size})" else window.label,
                                                            fontSize = 11.sp,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }
                                                )
                                            }
                                        }
                                    }
                                    if (filteredTrades.isEmpty()) {
                                        item(key = "empty_filtered_broker_trades") {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 4.dp, vertical = 8.dp),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = "No trades in ${tradeWindow.label}",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                                TextButton(onClick = {
                                                    tradeWindow = BrokerTradeWindow.ALL
                                                }) {
                                                    Text("Show All")
                                                }
                                            }
                                        }
                                    }
                                    items(
                                        items = filteredTrades,
                                        key = { "trade_${it.id}" },
                                        contentType = { "trade_card" }
                                    ) { trade ->
                                        BrokerTradeItemCard(
                                            trade = trade,
                                            dateFormatPattern = dateFormatPattern,
                                            onClick = { onNavigateToContractNote(trade.id) }
                                        )
                                    }
                                }
                            }
                        }

                        2 -> {
                            // Tab 2: Cash Ledger Transactions
                            if (ledger.isEmpty()) {
                                EmptyTabPlaceholder(
                                    title = "No cash transactions recorded",
                                    description = "Deposits, withdrawals, fees, dividends, and settlement entries will be listed here.",
                                    actionLabel = "Deposit Funds",
                                    onActionClick = { showTransferSheet = true }
                                )
                            } else {
                                val accountEntity = summaryState.account
                                val accountMap = remember(accountEntity) {
                                    if (accountEntity != null) mapOf(accountEntity.id to accountEntity) else emptyMap()
                                }
                                LazyColumn(
                                    modifier = Modifier.fillMaxSize(),
                                    contentPadding = screenListContentPadding(hasFab = false),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    items(
                                        items = ledger,
                                        key = { "ledger_${it.journal.id}" },
                                        contentType = { "ledger_card" }
                                    ) { journalWithLegs ->
                                        StandardTransactionCard(
                                            transaction = journalWithLegs,
                                            accountMap = accountMap,
                                            viewingAccountId = viewModel.brokerId,
                                            onCardClick = {
                                                onNavigateToTransactionDetail(
                                                    journalWithLegs.journal.id
                                                )
                                            }
                                        )
                                    }
                                    if (hasMoreLedger) {
                                        item(key = "load_more_broker_ledger") {
                                            OutlinedButton(
                                                onClick = { viewModel.loadMoreLedger() },
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(vertical = 8.dp)
                                            ) {
                                                Text("Load More Transactions")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Modal Sheet 1: Transfer Funds (Deposit / Withdrawal)
    if (showTransferSheet) {
        BrokerCashTransferSheet(
            brokerName = summaryState.account?.name ?: "Broker",
            bankAccounts = bankAccounts,
            onDismiss = { showTransferSheet = false },
            onConfirm = { targetBankId, amount, isDeposit, notes ->
                if (viewModel.transferFunds(targetBankId, amount, isDeposit, notes)) {
                    showTransferSheet = false
                }
            }
        )
    }
}

