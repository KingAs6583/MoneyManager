package com.fidluc.moneymanager.feature.investments.brokers

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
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
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fidluc.moneymanager.core.ui.components.AppScreenContainer
import com.fidluc.moneymanager.core.ui.components.DrilldownTopBar
import com.fidluc.moneymanager.core.ui.components.MoneyManagerDatePickerDialog
import com.fidluc.moneymanager.core.ui.components.PeriodSummaryHeader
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
import com.fidluc.moneymanager.feature.accounts.AccountDetailViewMode
import com.fidluc.moneymanager.feature.investments.portfolio.AggregatedHoldingCard
import com.fidluc.moneymanager.ui.theme.financialColors
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.roundToInt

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
    val periodState by viewModel.periodUiState.collectAsStateWithLifecycle()
    val tabCounts by viewModel.tabCountsState.collectAsStateWithLifecycle()
    val bankAccounts by viewModel.bankAccountsUiState.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    val formatter = LocalFinancialPrivacyFormatter.current
    val dateFormatPattern = LocalDateFormat.current
    val finColors = MaterialTheme.financialColors
    val coroutineScope = rememberCoroutineScope()

    var showTransferSheet by remember { mutableStateOf(false) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var showDatePickerDialog by remember { mutableStateOf(false) }

    LaunchedEffect(dateFormatPattern) {
        viewModel.setDateFormatPattern(dateFormatPattern)
    }

    val tabs = remember(tabCounts) {
        listOf(
            "Holdings (${tabCounts.holdingCount})",
            "Trades (${tabCounts.tradeCount})",
            "Cash Ledger (${tabCounts.ledgerCount})"
        )
    }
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
            var heroHeightPx by remember { mutableIntStateOf(0) }
            var heroOffsetPx by remember { mutableFloatStateOf(0f) }
            LaunchedEffect(pagerState.currentPage) {
                heroOffsetPx = 0f
            }
            val heroNestedScrollConnection = remember {
                object : NestedScrollConnection {
                    override fun onPreScroll(
                        available: Offset,
                        source: NestedScrollSource
                    ): Offset {
                        val delta = available.y
                        if (delta < 0f && heroHeightPx > 0 && heroOffsetPx > -heroHeightPx) {
                            val newOffset =
                                (heroOffsetPx + delta).coerceIn(-heroHeightPx.toFloat(), 0f)
                            val consumed = newOffset - heroOffsetPx
                            heroOffsetPx = newOffset
                            return Offset(0f, consumed)
                        }
                        return Offset.Zero
                    }

                    override fun onPostScroll(
                        consumed: Offset,
                        available: Offset,
                        source: NestedScrollSource
                    ): Offset {
                        val delta = available.y
                        if (delta > 0f && heroHeightPx > 0 && heroOffsetPx < 0f) {
                            val newOffset =
                                (heroOffsetPx + delta).coerceIn(-heroHeightPx.toFloat(), 0f)
                            val consumedY = newOffset - heroOffsetPx
                            heroOffsetPx = newOffset
                            return Offset(0f, consumedY)
                        }
                        return Offset.Zero
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .nestedScroll(heroNestedScrollConnection)
            ) {
                // Collapsing Broker Wealth Summary Hero Card
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clipToBounds()
                        .layout { measurable, constraints ->
                            val placeable = measurable.measure(constraints)
                            val currentOffset =
                                heroOffsetPx.coerceIn(-placeable.height.toFloat(), 0f)
                            val visibleHeight = (placeable.height + currentOffset.roundToInt())
                                .coerceIn(0, placeable.height)
                            layout(placeable.width, visibleHeight) {
                                placeable.placeRelative(0, 0)
                            }
                        }
                ) {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(
                            1.dp,
                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .onSizeChanged { size ->
                                if (heroHeightPx != size.height) {
                                    heroHeightPx = size.height
                                    heroOffsetPx = heroOffsetPx.coerceIn(-size.height.toFloat(), 0f)
                                }
                            }
                            .graphicsLayer { translationY = heroOffsetPx }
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
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = formatter.formatOverview(summaryState.investedAmount),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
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
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = formatter.formatOverview(summaryState.portfolioValue),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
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
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = formatter.formatOverview(summaryState.cashBalance),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = finColors.walletBlue,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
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
                }

                Spacer(modifier = Modifier.height(6.dp))

                // Shared Period Pagination driving both Trades & Cash Ledger tabs
                PeriodSummaryHeader(
                    dateLabel = periodState.selectedDateLabel,
                    showSteppers = periodState.viewMode != AccountDetailViewMode.ALL_TIME,
                    onPreviousClick = { viewModel.onPreviousPeriod() },
                    onNextClick = { viewModel.onNextPeriod() },
                    onDateClick = {
                        if (periodState.viewMode != AccountDetailViewMode.ALL_TIME) {
                            showDatePickerDialog = true
                        }
                    },
                    actionsSlot = {
                        FilterChip(
                            selected = periodState.viewMode == AccountDetailViewMode.DAY,
                            onClick = { viewModel.setViewMode(AccountDetailViewMode.DAY) },
                            label = {
                                Text(
                                    text = "Day",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            modifier = Modifier.heightIn(min = 32.dp)
                        )
                        FilterChip(
                            selected = periodState.viewMode == AccountDetailViewMode.MONTH,
                            onClick = { viewModel.setViewMode(AccountDetailViewMode.MONTH) },
                            label = {
                                Text(
                                    text = "Month",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            modifier = Modifier.heightIn(min = 32.dp)
                        )
                        FilterChip(
                            selected = periodState.viewMode == AccountDetailViewMode.ALL_TIME,
                            onClick = { viewModel.setViewMode(AccountDetailViewMode.ALL_TIME) },
                            label = {
                                Text(
                                    text = "All Time",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            modifier = Modifier.heightIn(min = 32.dp)
                        )
                    }
                )

                // Transparent Secondary Tab Row matching LoanDetailScreen
                SecondaryTabRow(
                    selectedTabIndex = pagerState.currentPage,
                    containerColor = Color.Transparent,
                    contentColor = MaterialTheme.colorScheme.primary,
                    divider = {},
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
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = if (pagerState.currentPage == index) FontWeight.Bold else FontWeight.Normal,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    color = if (pagerState.currentPage == index) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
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
                            val holdings by viewModel.holdingsUiState.collectAsStateWithLifecycle()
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
                            // Tab 1: Orders & Trades (scoped to shared PeriodSummaryHeader)
                            val trades by viewModel.tradesUiState.collectAsStateWithLifecycle()
                            if (trades.isEmpty()) {
                                val isAllTime =
                                    periodState.viewMode == AccountDetailViewMode.ALL_TIME
                                EmptyTabPlaceholder(
                                    title = if (isAllTime) {
                                        "No trades executed via this broker"
                                    } else {
                                        "No trades in ${periodState.selectedDateLabel}"
                                    },
                                    description = if (isAllTime) {
                                        "Trades executed with this broker account will appear here along with brokerage and STT charges."
                                    } else {
                                        "Switch period or view all time to inspect earlier trades."
                                    },
                                    actionLabel = if (isAllTime) "Record Trade" else "Show All Time",
                                    onActionClick = {
                                        if (isAllTime) {
                                            onNavigateToRecordTrade(viewModel.brokerId)
                                        } else {
                                            viewModel.setViewMode(AccountDetailViewMode.ALL_TIME)
                                        }
                                    }
                                )
                            } else {
                                LazyColumn(
                                    modifier = Modifier.fillMaxSize(),
                                    contentPadding = screenListContentPadding(hasFab = false),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    items(
                                        items = trades,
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
                            // Tab 2: Cash Ledger Transactions (scoped to shared PeriodSummaryHeader)
                            val ledger by viewModel.ledgerUiState.collectAsStateWithLifecycle()
                            val hasMoreLedger by viewModel.hasMoreLedger.collectAsStateWithLifecycle()
                            if (ledger.isEmpty()) {
                                val isAllTime =
                                    periodState.viewMode == AccountDetailViewMode.ALL_TIME
                                EmptyTabPlaceholder(
                                    title = if (isAllTime) {
                                        "No cash transactions recorded"
                                    } else {
                                        "No cash entries in ${periodState.selectedDateLabel}"
                                    },
                                    description = if (isAllTime) {
                                        "Deposits, withdrawals, fees, dividends, and settlement entries will be listed here."
                                    } else {
                                        "Switch period or view all time to inspect earlier cash ledger activity."
                                    },
                                    actionLabel = if (isAllTime) "Deposit Funds" else "Show All Time",
                                    onActionClick = {
                                        if (isAllTime) {
                                            showTransferSheet = true
                                        } else {
                                            viewModel.setViewMode(AccountDetailViewMode.ALL_TIME)
                                        }
                                    }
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

    // Modal Sheet 2: Date Picker Dialog for shared period header
    if (showDatePickerDialog) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = DateUtils.localMillisToUtcPickerMillis(
                periodState.selectedDateMillis
            )
        )
        MoneyManagerDatePickerDialog(
            state = datePickerState,
            onDismissRequest = { showDatePickerDialog = false },
            onConfirm = { selectedMillis ->
                selectedMillis?.let {
                    viewModel.onSelectDate(DateUtils.utcPickerMillisToLocalStartOfDay(it))
                }
                showDatePickerDialog = false
            }
        )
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

