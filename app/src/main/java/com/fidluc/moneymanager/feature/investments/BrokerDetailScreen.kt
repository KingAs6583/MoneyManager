package com.fidluc.moneymanager.feature.investments

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fidluc.moneymanager.core.ui.components.AppScreenContainer
import com.fidluc.moneymanager.core.ui.components.DrilldownTopBar
import com.fidluc.moneymanager.core.ui.components.FinanceCard
import com.fidluc.moneymanager.core.ui.components.MoneyManagerModalBottomSheet
import com.fidluc.moneymanager.core.ui.components.StandardTransactionCard
import com.fidluc.moneymanager.core.ui.components.TopBarOverflowMenu
import com.fidluc.moneymanager.core.ui.components.TopBarOverflowMenuItem
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.core.utils.screenListContentPadding
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.InvestmentTradeEntity
import com.fidluc.moneymanager.data.database.model.TradeStatus
import com.fidluc.moneymanager.feature.investments.components.AggregatedHoldingCard
import com.fidluc.moneymanager.feature.investments.components.TradeContractNoteSheet
import com.fidluc.moneymanager.ui.theme.financialColors
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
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
    viewModel: BrokerDetailViewModel,
    onNavigateBack: () -> Unit,
    onNavigateToRecordTrade: (brokerId: Long) -> Unit,
    onNavigateToStockDetail: (symbol: String) -> Unit,
    onNavigateToTransactionDetail: (journalId: Long) -> Unit,
    onNavigateToEditBroker: (brokerId: Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val summaryState by viewModel.summaryUiState.collectAsStateWithLifecycle()
    val holdings by viewModel.holdingsUiState.collectAsStateWithLifecycle()
    val trades by viewModel.tradesUiState.collectAsStateWithLifecycle()
    val ledger by viewModel.ledgerUiState.collectAsStateWithLifecycle()
    val bankAccounts by viewModel.bankAccountsUiState.collectAsStateWithLifecycle()
    val userMessage by viewModel.userMessage.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors
    val coroutineScope = rememberCoroutineScope()

    var showTransferSheet by remember { mutableStateOf(false) }
    var selectedTradeForContractNote by remember { mutableStateOf<InvestmentTradeEntity?>(null) }
    var showOverflowMenu by remember { mutableStateOf(false) }

    val tabs = listOf(
        "Holdings (${holdings.size})",
        "Trades (${trades.size})",
        "Cash Ledger (${ledger.size})"
    )
    val pagerState = rememberPagerState(pageCount = { tabs.size })

    LaunchedEffect(userMessage) {
        userMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearUserMessage()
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
                                icon = Icons.Default.DateRange,
                                onClick = {
                                    showOverflowMenu = false
                                    showTransferSheet = true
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
                                    imageVector = Icons.Default.DateRange,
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
                                        key = { "holding_${it.symbol}" },
                                        contentType = { "holding_card" }
                                    ) { holding ->
                                        AggregatedHoldingCard(
                                            holding = holding,
                                            onClick = { onNavigateToStockDetail(holding.symbol) },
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
                                var tradeWindow by remember { mutableStateOf(BrokerTradeWindow.DAYS_30) }
                                val filteredTrades = remember(trades, tradeWindow) {
                                    if (tradeWindow == BrokerTradeWindow.ALL) {
                                        trades
                                    } else {
                                        val cutoff = when (tradeWindow) {
                                            BrokerTradeWindow.TODAY -> Calendar.getInstance()
                                                .apply {
                                                    set(Calendar.HOUR_OF_DAY, 0)
                                                    set(Calendar.MINUTE, 0)
                                                    set(Calendar.SECOND, 0)
                                                    set(Calendar.MILLISECOND, 0)
                                                }.timeInMillis

                                            BrokerTradeWindow.DAYS_7 -> System.currentTimeMillis() - 7L * 24 * 60 * 60 * 1000
                                            BrokerTradeWindow.DAYS_30 -> System.currentTimeMillis() - 30L * 24 * 60 * 60 * 1000
                                            BrokerTradeWindow.ALL -> 0L
                                        }
                                        trades.filter {
                                            (it.exitTimestamp ?: it.tradeTimestamp) >= cutoff
                                        }
                                    }
                                }
                                val dateFormat = remember {
                                    SimpleDateFormat(
                                        "dd MMM yyyy",
                                        Locale.getDefault()
                                    )
                                }
                                LazyColumn(
                                    modifier = Modifier.fillMaxSize(),
                                    contentPadding = screenListContentPadding(hasFab = false),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    item(key = "broker_trade_window_chips") {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            BrokerTradeWindow.entries.forEach { window ->
                                                FilterChip(
                                                    selected = tradeWindow == window,
                                                    onClick = { tradeWindow = window },
                                                    label = {
                                                        Text(
                                                            text = if (window == BrokerTradeWindow.ALL) "All (${trades.size})" else window.label,
                                                            fontSize = 11.sp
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
                                            dateFormat = dateFormat,
                                            onClick = { selectedTradeForContractNote = trade }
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
                viewModel.transferFunds(targetBankId, amount, isDeposit, notes)
                showTransferSheet = false
            }
        )
    }

    // Modal Sheet 2: Trade Contract Note
    selectedTradeForContractNote?.let { trade ->
        TradeContractNoteSheet(
            trade = trade,
            brokerName = summaryState.account?.name ?: "Broker",
            onDismiss = { selectedTradeForContractNote = null }
        )
    }
}

@Composable
private fun EmptyTabPlaceholder(
    title: String,
    description: String,
    actionLabel: String,
    onActionClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(4.dp))
            Button(
                onClick = onActionClick,
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
            ) {
                Text(text = actionLabel, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                Spacer(modifier = Modifier.width(6.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = null,
                    modifier = Modifier.size(14.dp)
                )
            }
        }
    }
}

@Composable
private fun BrokerTradeItemCard(
    trade: InvestmentTradeEntity,
    dateFormat: SimpleDateFormat,
    onClick: () -> Unit
) {
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors
    val isBuy = trade.tradeType.name.startsWith("BUY")
    val badgeColor = if (isBuy) MaterialTheme.colorScheme.primary else finColors.expense

    FinanceCard(
        onClick = onClick,
        contentPadding = 12.dp
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = trade.symbol,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = badgeColor.copy(alpha = 0.12f)
                    ) {
                        Text(
                            text = trade.tradeType.name,
                            style = MaterialTheme.typography.labelSmall,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = badgeColor,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(2.dp))
                val qtyStr = if (trade.quantity % 1.0 == 0.0) trade.quantity.toLong()
                    .toString() else String.format(Locale.US, "%.2f", trade.quantity)
                Text(
                    text = "$qtyStr Qty @ ${formatter.format(trade.entryPrice)} • ${
                        dateFormat.format(
                            Date(trade.tradeTimestamp)
                        )
                    }",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = formatter.format(trade.quantity * trade.entryPrice),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                if (trade.tradeStatus == TradeStatus.CLOSED) {
                    val isPnlPositive = trade.netPnl >= 0.0
                    Text(
                        text = (if (isPnlPositive) "+P&L: " else "P&L: ") + formatter.format(trade.netPnl),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (isPnlPositive) finColors.income else finColors.expense
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BrokerCashTransferSheet(
    brokerName: String,
    bankAccounts: List<AccountEntity>,
    onDismiss: () -> Unit,
    onConfirm: (targetBankId: Long, amount: Double, isDeposit: Boolean, notes: String) -> Unit
) {
    var isDeposit by remember { mutableStateOf(true) }
    var selectedBankAccountId by remember {
        mutableLongStateOf(
            bankAccounts.firstOrNull()?.id ?: 0L
        )
    }
    var amountText by remember { mutableStateOf("") }
    var notesText by remember { mutableStateOf("") }
    var accountMenuExpanded by remember { mutableStateOf(false) }

    MoneyManagerModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "Transfer Trading Funds",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )

            // Transfer Mode: Deposit to Broker vs Withdraw to Bank
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                FilterChip(
                    selected = isDeposit,
                    onClick = { isDeposit = true },
                    label = {
                        Text(
                            text = "Deposit to $brokerName",
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                        )
                    },
                    modifier = Modifier.weight(1f)
                )
                FilterChip(
                    selected = !isDeposit,
                    onClick = { isDeposit = false },
                    label = {
                        Text(
                            text = "Withdraw to Bank",
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                        )
                    },
                    modifier = Modifier.weight(1f)
                )
            }

            // Bank Account Selector
            ExposedDropdownMenuBox(
                expanded = accountMenuExpanded,
                onExpandedChange = { accountMenuExpanded = it }
            ) {
                val selectedBank = bankAccounts.firstOrNull { it.id == selectedBankAccountId }
                OutlinedTextField(
                    value = selectedBank?.name ?: "Select Bank Account",
                    onValueChange = {},
                    readOnly = true,
                    label = { Text(if (isDeposit) "Source Bank Account" else "Destination Bank Account") },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = accountMenuExpanded) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .menuAnchor(
                            type = ExposedDropdownMenuAnchorType.PrimaryNotEditable,
                            enabled = true
                        )
                )
                ExposedDropdownMenu(
                    expanded = accountMenuExpanded,
                    onDismissRequest = { accountMenuExpanded = false }
                ) {
                    bankAccounts.forEach { acc ->
                        DropdownMenuItem(
                            text = { Text("${acc.name} (${acc.currency})") },
                            onClick = {
                                selectedBankAccountId = acc.id
                                accountMenuExpanded = false
                            }
                        )
                    }
                }
            }

            // Amount Input
            OutlinedTextField(
                value = amountText,
                onValueChange = { amountText = it },
                label = { Text("Transfer Amount") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            // Notes Input
            OutlinedTextField(
                value = notesText,
                onValueChange = { notesText = it },
                label = { Text("Memo / Reference (Optional)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Button(
                onClick = {
                    val amount = amountText.toDoubleOrNull() ?: 0.0
                    if (amount > 0.0 && selectedBankAccountId > 0L) {
                        onConfirm(selectedBankAccountId, amount, isDeposit, notesText)
                    }
                },
                enabled = (amountText.toDoubleOrNull() ?: 0.0) > 0.0 && selectedBankAccountId > 0L,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                Text(
                    text = if (isDeposit) "Confirm Deposit" else "Confirm Withdrawal",
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}
