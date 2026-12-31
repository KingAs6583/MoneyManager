package com.fidluc.moneymanager.feature.investments.portfolio

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fidluc.moneymanager.core.ui.components.AppScreenContainer
import com.fidluc.moneymanager.core.ui.components.ConfirmationDialog
import com.fidluc.moneymanager.core.ui.components.DrilldownTopBar
import com.fidluc.moneymanager.core.ui.components.TopBarOverflowMenu
import com.fidluc.moneymanager.core.ui.components.TopBarOverflowMenuItem
import com.fidluc.moneymanager.core.ui.help.HelpTopic
import com.fidluc.moneymanager.core.ui.help.InfoIconButton
import com.fidluc.moneymanager.core.ui.icons.ListAlt
import com.fidluc.moneymanager.core.ui.icons.Timeline
import com.fidluc.moneymanager.core.ui.privacy.LocalDateFormat
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.core.utils.formatFixedSigned
import com.fidluc.moneymanager.feature.investments.components.BrokerBadgeCard
import com.fidluc.moneymanager.feature.investments.components.CorporateActionCard
import com.fidluc.moneymanager.feature.investments.components.StockHeroCard
import com.fidluc.moneymanager.feature.investments.components.StockTradeHistoryCard
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StockDetailScreen(
    modifier: Modifier = Modifier,
    viewModel: StockDetailViewModel,
    onNavigateBack: () -> Unit,
    onNavigateToRecordTrade: ((symbol: String, name: String, price: Double, assetType: String?) -> Unit)? = null,
    onNavigateToCorporateAction: ((symbol: String, assetType: String?) -> Unit)? = null,
    onNavigateToContractNote: ((tradeId: Long) -> Unit)? = null
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    var showUpdateLtpSheet by remember { mutableStateOf(false) }
    var showEditHoldingSheet by remember { mutableStateOf(false) }
    var showConvertToSwingDialog by remember { mutableStateOf(false) }
    var ltpInputText by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        viewModel.convertedToSwingEvent.collect { onNavigateBack() }
    }

    LaunchedEffect(Unit) {
        viewModel.userMessage.collect {
            snackbarHostState.showSnackbar(it)
        }
    }

    val formatter = LocalFinancialPrivacyFormatter.current
    val holding = uiState.holding
    val unrealizedPnl = holding?.unrealizedPnl ?: 0.0
    val isPositive = unrealizedPnl > 0.005
    val rawReturnPct = holding?.returnPercentage ?: 0.0
    val returnPctStr = if (abs(rawReturnPct) <= 0.005) {
        "0.00%"
    } else {
        "${formatFixedSigned(rawReturnPct, 2)}%"
    }
    val qtyStr = if (holding != null) formatter.formatQuantity(holding.totalQuantity) else "0"
    val dateFormatPattern = LocalDateFormat.current

    AppScreenContainer(
        topBar = {
            DrilldownTopBar(
                titleContent = {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = holding?.symbol ?: viewModel.symbol,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (holding != null) {
                                Spacer(modifier = Modifier.width(8.dp))
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant
                                ) {
                                    Text(
                                        text = formatAssetTypeLabel(holding.assetType),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        softWrap = false,
                                        modifier = Modifier.padding(
                                            horizontal = 6.dp,
                                            vertical = 2.dp
                                        )
                                    )
                                }
                            }
                        }
                        if (holding != null && holding.name.isNotBlank() && !holding.name.equals(
                                holding.symbol,
                                ignoreCase = true
                            )
                        ) {
                            Text(
                                text = holding.name,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                },
                onNavigateBack = onNavigateBack,
                showPrivacyToggle = true,
                actions = {
                    InfoIconButton(
                        topic = HelpTopic.SECURITY_DETAIL_GUIDE,
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                    var showOverflowMenu by remember { mutableStateOf(false) }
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
                                text = "Record Trade",
                                icon = Icons.Default.Add,
                                onClick = {
                                    showOverflowMenu = false
                                    onNavigateToRecordTrade?.invoke(
                                        holding?.symbol ?: viewModel.symbol,
                                        holding?.name ?: "",
                                        holding?.currentPrice ?: 0.0,
                                        holding?.assetType
                                    )
                                }
                            )
                            TopBarOverflowMenuItem(
                                text = "Corporate Action",
                                icon = Icons.AutoMirrored.Filled.ListAlt,
                                onClick = {
                                    showOverflowMenu = false
                                    onNavigateToCorporateAction?.invoke(
                                        holding?.symbol ?: viewModel.symbol,
                                        holding?.assetType
                                    )
                                }
                            )
                            TopBarOverflowMenuItem(
                                text = "Edit Holding",
                                icon = Icons.Default.Edit,
                                onClick = {
                                    showOverflowMenu = false
                                    showEditHoldingSheet = true
                                }
                            )
                            TopBarOverflowMenuItem(
                                text = "Update Current Price",
                                icon = Icons.Default.Edit,
                                onClick = {
                                    showOverflowMenu = false
                                    val curr = holding?.currentPrice ?: 0.0
                                    ltpInputText = if (curr > 0.0) curr.toString() else ""
                                    showUpdateLtpSheet = true
                                }
                            )
                            if (holding != null &&
                                holding.totalQuantity > 0.0 &&
                                holding.assetType in setOf("EQUITY", "ETF", "CRYPTO")
                            ) {
                                TopBarOverflowMenuItem(
                                    text = "Convert to Swing Trade",
                                    icon = Icons.Default.Timeline,
                                    onClick = {
                                        showOverflowMenu = false
                                        showConvertToSwingDialog = true
                                    }
                                )
                            }
                        }
                    }
                }
            )
        },
        bottomBar = {
            if (!uiState.isLoading) {
                StockDetailBottomBar(
                    onCorpActionClick = {
                        onNavigateToCorporateAction?.invoke(
                            holding?.symbol ?: viewModel.symbol,
                            holding?.assetType
                        )
                    },
                    onRecordTradeClick = {
                        onNavigateToRecordTrade?.invoke(
                            holding?.symbol ?: viewModel.symbol,
                            holding?.name ?: "",
                            holding?.currentPrice ?: 0.0,
                            holding?.assetType
                        )
                    }
                )
            }
        },
        snackbarHostState = snackbarHostState,
        isStandalone = true,
        modifier = modifier.fillMaxSize()
    ) { innerPadding ->
        if (uiState.isLoading) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator()
            }
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(14.dp),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 10.dp,
                    bottom = 24.dp
                ),
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                item(key = "stock_hero_card") {
                    StockHeroCard(
                        holding = holding,
                        isPositive = isPositive,
                        returnPctStr = returnPctStr,
                        qtyStr = qtyStr,
                        realizedPnl = uiState.realizedPnl,
                        totalDividends = uiState.totalDividends,
                        totalReturn = uiState.totalReturn,
                        dateFormatPattern = dateFormatPattern,
                        onEditLtpClick = {
                            val curr = holding?.currentPrice ?: 0.0
                            ltpInputText = if (curr > 0.0) curr.toString() else ""
                            showUpdateLtpSheet = true
                        }
                    )
                }

                item(key = "section_brokers") {
                    Text(
                        text = "BROKER HOLDINGS (${holding?.brokerBadges?.size ?: 0})",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        letterSpacing = 0.8.sp
                    )
                }

                val badges = holding?.brokerBadges.orEmpty()
                if (badges.isEmpty()) {
                    item(key = "empty_broker_badges") {
                        EmptySectionCard("No active broker positions for this symbol.")
                    }
                } else {
                    items(
                        items = badges,
                        key = { "broker_badge_${it.accountId}" },
                        contentType = { "broker_badge_card" }
                    ) { badge ->
                        BrokerBadgeCard(
                            badge = badge,
                            currentPrice = holding?.currentPrice ?: 0.0
                        )
                    }
                }

                item(key = "section_corp_actions") {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "DIVIDENDS & CORPORATE ACTIONS (${uiState.corporateActions.size})",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        letterSpacing = 0.8.sp
                    )
                }

                if (uiState.corporateActions.isEmpty()) {
                    item(key = "empty_corp_actions") {
                        EmptySectionCard("No dividends, stock splits, or bonus issues recorded for this symbol.")
                    }
                } else {
                    items(
                        items = uiState.corporateActions,
                        key = { "corp_action_${it.id}" },
                        contentType = { "corp_action_card" }
                    ) { action ->
                        CorporateActionCard(
                            action = action,
                            dateFormatPattern = dateFormatPattern
                        )
                    }
                }

                item(key = "section_history") {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "ORDER & TRADE HISTORY (${uiState.trades.size})",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        letterSpacing = 0.8.sp
                    )
                }

                if (uiState.trades.isEmpty()) {
                    item(key = "empty_stock_trades") {
                        EmptySectionCard("No execution orders logged yet for this symbol (e.g. pre-existing opening balance holding).")
                    }
                } else {
                    items(
                        items = uiState.trades,
                        key = { "stock_trade_${it.id}" },
                        contentType = { "stock_trade_card" }
                    ) { trade ->
                        val bName = uiState.accountNameMap[trade.accountId]
                            ?: "Demat #${trade.accountId}"
                        StockTradeHistoryCard(
                            trade = trade,
                            brokerName = bName,
                            dateFormatPattern = dateFormatPattern,
                            onClick = { onNavigateToContractNote?.invoke(trade.id) }
                        )
                    }
                }
            }
        }
    }

    if (showUpdateLtpSheet) {
        UpdateLtpBottomSheet(
            symbol = holding?.symbol ?: viewModel.symbol,
            ltpInputText = ltpInputText,
            onLtpInputChange = { ltpInputText = it },
            onDismiss = { showUpdateLtpSheet = false },
            onSave = { viewModel.updateLtp(it) }
        )
    }

    if (showEditHoldingSheet && holding != null) {
        EditHoldingBottomSheet(
            holding = holding,
            hasLinkedTrades = uiState.hasLinkedTrades,
            onDismiss = { showEditHoldingSheet = false },
            onSave = { sym, name, type, curr, avg ->
                viewModel.updateHoldingDetails(sym, name, type, curr, avg)
            }
        )
    }

    if (showConvertToSwingDialog) {
        ConfirmationDialog(
            title = "Convert to Swing Trade?",
            message = "This moves ${holding?.symbol ?: viewModel.symbol} from Long-Term Holdings into Open Swing Trades without affecting brokerage cash or creating a new transaction.",
            confirmButtonText = "Convert to Swing",
            onConfirm = {
                if (viewModel.convertToSwingTrade()) {
                    showConvertToSwingDialog = false
                }
            },
            onDismiss = { showConvertToSwingDialog = false }
        )
    }
}

@Composable
private fun EmptySectionCard(text: String) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(14.dp)
        )
    }
}

private fun formatAssetTypeLabel(assetType: String): String = when (assetType.uppercase()) {
    "MUTUAL_FUND" -> "MF"
    "FIXED_DEPOSIT" -> "FD"
    "RECURRING_DEPOSIT" -> "RD"
    "EQUITY" -> "Equity"
    "ETF" -> "ETF"
    "BOND" -> "Bond"
    "SGB" -> "SGB"
    "CRYPTO" -> "Crypto"
    else -> assetType.replace("_", " ")
        .lowercase()
        .replaceFirstChar { it.uppercase() }
}

@Composable
private fun StockDetailBottomBar(
    onCorpActionClick: () -> Unit,
    onRecordTradeClick: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = onCorpActionClick,
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 10.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    "Action / Div",
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    maxLines = 1,
                    softWrap = false
                )
            }

            Button(
                onClick = onRecordTradeClick,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 10.dp),
                modifier = Modifier
                    .weight(1.2f)
                    .heightIn(min = 48.dp)
            ) {
                Icon(
                    Icons.Default.Add,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    "Buy / Sell Trade",
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}
