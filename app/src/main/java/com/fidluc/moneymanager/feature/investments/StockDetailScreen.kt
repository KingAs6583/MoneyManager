package com.fidluc.moneymanager.feature.investments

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fidluc.moneymanager.core.ui.components.AppScreenContainer
import com.fidluc.moneymanager.core.ui.components.DrilldownTopBar
import com.fidluc.moneymanager.core.ui.components.TopBarOverflowMenu
import com.fidluc.moneymanager.core.ui.components.TopBarOverflowMenuItem
import com.fidluc.moneymanager.core.ui.icons.ListAlt
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.data.database.entity.InvestmentTradeEntity
import com.fidluc.moneymanager.data.database.model.CorporateActionType
import com.fidluc.moneymanager.data.database.model.TradeType
import com.fidluc.moneymanager.feature.investments.components.RecordCorporateActionSheet
import com.fidluc.moneymanager.feature.investments.components.RecordTradeSheet
import com.fidluc.moneymanager.feature.investments.components.TradeContractNoteSheet
import com.fidluc.moneymanager.feature.investments.components.TradeEntryMode
import com.fidluc.moneymanager.ui.theme.financialColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StockDetailScreen(
    modifier: Modifier = Modifier,
    viewModel: StockDetailViewModel,
    onNavigateBack: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val userMessage by viewModel.userMessage.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors

    var isEditingLtp by remember { mutableStateOf(false) }
    var ltpInputText by remember { mutableStateOf("") }
    var showRecordTradeSheet by remember { mutableStateOf(false) }
    var showCorporateActionSheet by remember { mutableStateOf(false) }
    var selectedTradeForContractNote by remember { mutableStateOf<InvestmentTradeEntity?>(null) }

    LaunchedEffect(userMessage) {
        userMessage?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearMessage()
        }
    }

    val holding = uiState.holding
    val isPositive = (holding?.unrealizedPnl ?: 0.0) >= 0.0
    val returnPctStr = String.format(Locale.US, "%+.2f%%", holding?.returnPercentage ?: 0.0)
    val qtyStr = if (holding != null) {
        if (holding.totalQuantity % 1.0 == 0.0) holding.totalQuantity.toLong().toString()
        else String.format(Locale.US, "%.2f", holding.totalQuantity)
    } else "0"

    val dateFormat = remember { SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()) }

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
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            if (holding != null) {
                                Spacer(modifier = Modifier.width(8.dp))
                                Surface(
                                    shape = RoundedCornerShape(4.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant
                                ) {
                                    Text(
                                        text = holding.assetType,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                                    showRecordTradeSheet = true
                                }
                            )
                            TopBarOverflowMenuItem(
                                text = "Corporate Action",
                                icon = Icons.AutoMirrored.Filled.ListAlt,
                                onClick = {
                                    showOverflowMenu = false
                                    showCorporateActionSheet = true
                                }
                            )
                            TopBarOverflowMenuItem(
                                text = "Update Current Price",
                                icon = Icons.Default.Edit,
                                onClick = {
                                    showOverflowMenu = false
                                    isEditingLtp = true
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
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(horizontal = 16.dp)
            ) {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    contentPadding = PaddingValues(top = 10.dp, bottom = 80.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) {
                    // 1. Performance Overview Card
                    item(key = "stock_hero_card") {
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
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Column(modifier = Modifier.weight(1f, fill = false)) {
                                        Text(
                                            text = "CURRENT VALUE",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontSize = 10.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            letterSpacing = 0.5.sp
                                        )
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = formatter.formatOverview(
                                                holding?.currentMarketValue ?: 0.0
                                            ),
                                            style = MaterialTheme.typography.headlineSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = "Invested: ${formatter.formatOverview(holding?.totalInvestedAmount ?: 0.0)} • $qtyStr Qty",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }

                                    Spacer(modifier = Modifier.width(12.dp))

                                    Column(horizontalAlignment = Alignment.End) {
                                        Text(
                                            text = "TOTAL P&L",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontSize = 10.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            letterSpacing = 0.5.sp
                                        )
                                        Spacer(modifier = Modifier.height(2.dp))
                                        val pnl = holding?.unrealizedPnl ?: 0.0
                                        Text(
                                            text = (if (isPositive) "+" else "") + formatter.formatOverview(
                                                pnl
                                            ),
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isPositive) finColors.income else finColors.expense
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Surface(
                                            shape = RoundedCornerShape(4.dp),
                                            color = (if (isPositive) finColors.income else finColors.expense).copy(
                                                alpha = 0.12f
                                            )
                                        ) {
                                            Text(
                                                text = returnPctStr,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = if (isPositive) finColors.income else finColors.expense,
                                                modifier = Modifier.padding(
                                                    horizontal = 6.dp,
                                                    vertical = 2.dp
                                                )
                                            )
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(12.dp))
                                HorizontalDivider(
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(
                                        alpha = 0.35f
                                    )
                                )
                                Spacer(modifier = Modifier.height(10.dp))

                                // In-Place LTP (Market Price) Updater
                                if (!isEditingLtp) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(
                                                text = "LTP: ",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Text(
                                                text = formatter.format(
                                                    holding?.currentPrice ?: 0.0
                                                ),
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = "(Avg: ${formatter.format(holding?.weightedAveragePrice ?: 0.0)})",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }

                                        OutlinedButton(
                                            onClick = {
                                                ltpInputText =
                                                    (holding?.currentPrice ?: 0.0).toString()
                                                isEditingLtp = true
                                            },
                                            shape = RoundedCornerShape(8.dp),
                                            contentPadding = PaddingValues(
                                                horizontal = 10.dp,
                                                vertical = 4.dp
                                            ),
                                            modifier = Modifier.height(32.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Edit,
                                                contentDescription = null,
                                                modifier = Modifier.size(13.dp)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(
                                                "Edit LTP",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                } else {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        OutlinedTextField(
                                            value = ltpInputText,
                                            onValueChange = { ltpInputText = it },
                                            label = {
                                                Text(
                                                    "Market Price (${formatter.currencySymbol})",
                                                    fontSize = 11.sp
                                                )
                                            },
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                            singleLine = true,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Button(
                                            onClick = {
                                                val parsed = ltpInputText.toDoubleOrNull()
                                                if (parsed != null && parsed >= 0.0) {
                                                    viewModel.updateLtp(parsed)
                                                }
                                                isEditingLtp = false
                                            },
                                            shape = RoundedCornerShape(8.dp),
                                            modifier = Modifier.height(52.dp)
                                        ) {
                                            Icon(
                                                Icons.Default.Check,
                                                contentDescription = "Save",
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                        IconButton(onClick = { isEditingLtp = false }) {
                                            Icon(Icons.Default.Close, contentDescription = "Cancel")
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // 2. Multi-Broker Allocation Section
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
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "No active broker positions for this symbol.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(14.dp)
                                )
                            }
                        }
                    } else {
                        items(
                            items = badges,
                            key = { "broker_${it.accountId}" },
                            contentType = { "broker_badge" }
                        ) { badge ->
                            val bQtyStr =
                                if (badge.quantity % 1.0 == 0.0) badge.quantity.toLong().toString()
                                else String.format(Locale.US, "%.2f", badge.quantity)

                            val lotInvested = badge.quantity * badge.averageBuyPrice
                            val lotMarketVal = badge.quantity * (holding?.currentPrice ?: 0.0)
                            val lotPnl = lotMarketVal - lotInvested
                            val lotPnlPositive = lotPnl >= 0.0
                            val lotReturnPct =
                                if (lotInvested > 0.0) (lotPnl / lotInvested) * 100.0 else 0.0

                            Card(
                                shape = RoundedCornerShape(12.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                border = BorderStroke(
                                    1.dp,
                                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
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
                                            text = badge.brokerName,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = (if (lotPnlPositive) "+" else "") + formatter.formatOverview(
                                                lotPnl
                                            ) +
                                                    String.format(
                                                        Locale.US,
                                                        " (%+.1f%%)",
                                                        lotReturnPct
                                                    ),
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.Bold,
                                            color = if (lotPnlPositive) finColors.income else finColors.expense,
                                            maxLines = 1
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "$bQtyStr Qty • Avg ${formatter.format(badge.averageBuyPrice)}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            text = "Val: ${formatter.formatOverview(lotMarketVal)}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // 3. Dividends & Corporate Actions Section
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
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "No dividends, stock splits, or bonus issues recorded for this symbol.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(14.dp)
                                )
                            }
                        }
                    } else {
                        items(
                            items = uiState.corporateActions,
                            key = { "corp_action_${it.id}" },
                            contentType = { "corp_action_card" }
                        ) { action ->
                            val isDividend = action.actionType == CorporateActionType.DIVIDEND
                            val badgeColor = when (action.actionType) {
                                CorporateActionType.DIVIDEND -> finColors.income
                                CorporateActionType.STOCK_SPLIT -> MaterialTheme.colorScheme.primary
                                CorporateActionType.BONUS_SHARES -> MaterialTheme.colorScheme.tertiary
                                CorporateActionType.RIGHTS_ISSUE -> MaterialTheme.colorScheme.secondary
                            }

                            Card(
                                shape = RoundedCornerShape(12.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                border = BorderStroke(
                                    1.dp,
                                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                                ),
                                modifier = Modifier.fillMaxWidth()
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
                                            Surface(
                                                shape = RoundedCornerShape(4.dp),
                                                color = badgeColor.copy(alpha = 0.12f)
                                            ) {
                                                Text(
                                                    text = action.actionType.name.replace("_", " "),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontSize = 9.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = badgeColor,
                                                    modifier = Modifier.padding(
                                                        horizontal = 5.dp,
                                                        vertical = 2.dp
                                                    )
                                                )
                                            }
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = when (action.actionType) {
                                                    CorporateActionType.DIVIDEND -> "Payout: +${
                                                        formatter.format(
                                                            action.cashAmount
                                                        )
                                                    }"

                                                    CorporateActionType.STOCK_SPLIT -> "Split ${action.ratioNumerator.toInt()}:${action.ratioDenominator.toInt()}"
                                                    CorporateActionType.BONUS_SHARES -> "Bonus ${action.ratioNumerator.toInt()}:${action.ratioDenominator.toInt()} (+${if (action.quantityDelta % 1.0 == 0.0) action.quantityDelta.toLong() else action.quantityDelta} shares)"
                                                    CorporateActionType.RIGHTS_ISSUE -> "Rights Issue"
                                                },
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = "${dateFormat.format(Date(action.timestamp))}${if (action.notes.isNotBlank()) " • ${action.notes}" else ""}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    if (isDividend && action.cashAmount > 0.0) {
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = "+${formatter.formatOverview(action.cashAmount)}",
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = finColors.income,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // 4. Trade & Execution History Section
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
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "No execution orders logged yet for this symbol (e.g. pre-existing opening balance holding).",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(14.dp)
                                )
                            }
                        }
                    } else {
                        items(
                            items = uiState.trades,
                            key = { "trade_${it.id}" },
                            contentType = { "trade_card" }
                        ) { trade ->
                            val bName = uiState.accountNameMap[trade.accountId]
                                ?: "Demat #${trade.accountId}"
                            val isBuy = trade.tradeType.name.startsWith("BUY")
                            val orderQtyStr =
                                if (trade.quantity % 1.0 == 0.0) trade.quantity.toLong().toString()
                                else String.format(Locale.US, "%.2f", trade.quantity)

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
                                            Surface(
                                                shape = RoundedCornerShape(4.dp),
                                                color = (if (isBuy) MaterialTheme.colorScheme.primary else finColors.expense).copy(
                                                    alpha = 0.12f
                                                )
                                            ) {
                                                Text(
                                                    text = trade.tradeType.name,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontSize = 9.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = if (isBuy) MaterialTheme.colorScheme.primary else finColors.expense,
                                                    modifier = Modifier.padding(
                                                        horizontal = 5.dp,
                                                        vertical = 2.dp
                                                    )
                                                )
                                            }
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = "$orderQtyStr Qty @ ${formatter.format(trade.entryPrice)}",
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = "$bName • ${dateFormat.format(Date(trade.tradeTimestamp))}",
                                            style = MaterialTheme.typography.labelSmall,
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
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1
                                        )
                                        if (trade.totalCharges > 0.0) {
                                            Text(
                                                text = "Fees: -${formatter.format(trade.totalCharges)}",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontSize = 10.sp,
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

                // Sticky Bottom Action Bar
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                    ),
                    shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = { showCorporateActionSheet = true },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                        ) {
                            Icon(
                                Icons.Default.Add,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Action / Dividend",
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp
                            )
                        }

                        Button(
                            onClick = { showRecordTradeSheet = true },
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1.2f)
                                .height(48.dp)
                        ) {
                            Icon(
                                Icons.Default.Add,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                                tint = Color.White
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Buy / Sell Trade",
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                color = Color.White
                            )
                        }
                    }
                }
            }
        }
    }

    // Modal Contract Note Sheet
    selectedTradeForContractNote?.let { trade ->
        val bName = uiState.accountNameMap[trade.accountId] ?: "Demat #${trade.accountId}"
        TradeContractNoteSheet(
            trade = trade,
            brokerName = bName,
            onDismiss = { selectedTradeForContractNote = null }
        )
    }

    // Modal Record Trade Sheet pre-filled
    if (showRecordTradeSheet) {
        RecordTradeSheet(
            brokerAccounts = uiState.brokerAccounts,
            initialBrokerId = holding?.brokerBadges?.firstOrNull()?.accountId,
            initialSymbol = holding?.symbol ?: viewModel.symbol,
            initialCompanyName = holding?.name ?: "",
            initialAssetType = holding?.assetType ?: "EQUITY",
            onDismiss = { showRecordTradeSheet = false },
            onSaveTrade = { brokerId, sym, company, type, mode, qty, price, _, fee, stt, stamp, exch, gst, dp, notes, _ ->
                val tradeType =
                    if (mode == TradeEntryMode.SELL_HOLDING) TradeType.SELL else TradeType.BUY
                viewModel.recordTrade(
                    brokerId = brokerId,
                    companyName = company,
                    assetType = type,
                    tradeType = tradeType,
                    quantity = qty,
                    price = price,
                    brokerageFee = fee,
                    stt = stt,
                    stampDuty = stamp,
                    exchangeCharges = exch,
                    gst = gst,
                    dpCharges = dp,
                    notes = notes
                )
                showRecordTradeSheet = false
            }
        )
    }

    // Modal Record Corporate Action / Dividend Sheet
    if (showCorporateActionSheet) {
        RecordCorporateActionSheet(
            symbol = holding?.symbol ?: viewModel.symbol,
            brokerAccounts = uiState.brokerAccounts,
            bankAccounts = uiState.bankAccounts,
            currentQuantity = holding?.totalQuantity ?: 0.0,
            onDismiss = { showCorporateActionSheet = false },
            onRecordDividend = { brokerId, bankId, gross, tax, notes ->
                viewModel.recordDividend(
                    brokerAccountId = brokerId,
                    destinationBankAccountId = bankId,
                    grossAmount = gross,
                    taxWithheld = tax,
                    notes = notes
                )
            },
            onRecordSplit = { brokerId, num, den, notes ->
                viewModel.recordStockSplit(
                    brokerAccountId = brokerId,
                    ratioNumerator = num,
                    ratioDenominator = den,
                    notes = notes
                )
            },
            onRecordBonus = { brokerId, num, den, notes ->
                viewModel.recordBonusShares(
                    brokerAccountId = brokerId,
                    bonusRatioNumerator = num,
                    bonusRatioDenominator = den,
                    notes = notes
                )
            }
        )
    }
}
