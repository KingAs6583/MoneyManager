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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.core.ui.components.AppScreenContainer
import com.fidluc.moneymanager.core.ui.components.EditorTopBar
import com.fidluc.moneymanager.core.ui.components.MoneyManagerModalBottomSheet
import com.fidluc.moneymanager.core.ui.components.MoneyManagerTextField
import com.fidluc.moneymanager.core.ui.help.HelpTopic
import com.fidluc.moneymanager.core.ui.help.InfoIconButton
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.core.utils.TradingChargesCalculator
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.AssetHoldingEntity
import com.fidluc.moneymanager.data.database.entity.InvestmentTradeEntity
import com.fidluc.moneymanager.data.database.model.AggregatedHolding
import com.fidluc.moneymanager.data.database.model.IntentTag
import com.fidluc.moneymanager.data.database.model.TradeType
import com.fidluc.moneymanager.feature.investments.components.RecordTradeChargesCard
import com.fidluc.moneymanager.feature.investments.components.RecordTradeSinkingFundSection
import com.fidluc.moneymanager.feature.investments.components.TradeEntryMode
import com.fidluc.moneymanager.feature.investments.components.TradeVoidConfirmationSheet
import com.fidluc.moneymanager.ui.theme.financialColors
import java.util.Locale

/**
 * Dedicated full-screen destination for executing and journaling stock, ETF, mutual fund,
 * and swing trades with institutional statutory charges computation (STT, stamp duty, GST).
 * Eliminates soft-keyboard jitter, prevents accidental dismissals, and avoids text-wrapping.
 */
private data class ParsedTradeInputs(
    val qty: Double,
    val entryPrice: Double,
    val exitPrice: Double
)

private data class ParsedTradeCharges(
    val brokerage: Double,
    val stt: Double,
    val stampDuty: Double,
    val exchange: Double,
    val gst: Double,
    val dpCharges: Double,
    val total: Double
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecordTradeScreen(
    modifier: Modifier = Modifier,
    onNavigateBack: () -> Unit,
    brokerAccounts: List<AccountEntity>,
    brokerBalances: Map<Long, Double> = emptyMap(),
    physicalAssets: List<AssetHoldingEntity> = emptyList(),
    existingHoldings: List<AggregatedHolding> = emptyList(),
    initialBrokerId: Long? = null,
    initialSymbol: String = "",
    initialCompanyName: String = "",
    initialAssetType: String = "EQUITY",
    initialPrice: Double? = null,
    initialSinkingFundAssetId: Long? = null,
    editingTrade: InvestmentTradeEntity? = null,
    onVoidTrade: ((Long) -> Unit)? = null,
    onSaveTrade: (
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
    ) -> Unit
) {
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors

    var mode by remember { mutableStateOf(TradeEntryMode.BUY_HOLDING) }
    var isNewScripMode by remember(initialSymbol, existingHoldings) {
        mutableStateOf(existingHoldings.isEmpty() || (initialSymbol.isNotBlank() && existingHoldings.none {
            it.symbol.equals(initialSymbol, ignoreCase = true)
        }))
    }
    var showHoldingPickerSheet by remember { mutableStateOf(false) }
    var selectedHolding by remember(initialSymbol, existingHoldings) {
        mutableStateOf(existingHoldings.find { it.symbol.equals(initialSymbol, ignoreCase = true) }
            ?: existingHoldings.firstOrNull())
    }

    var selectedSinkingFundAssetId by remember { mutableStateOf(initialSinkingFundAssetId) }
    var selectedBrokerId by remember {
        mutableLongStateOf(
            initialBrokerId ?: brokerAccounts.firstOrNull()?.id ?: 0L
        )
    }
    var brokerDropdownExpanded by remember { mutableStateOf(false) }

    var symbol by remember(initialSymbol, selectedHolding, isNewScripMode) {
        mutableStateOf(if (!isNewScripMode && selectedHolding != null) selectedHolding!!.symbol else initialSymbol)
    }
    var companyName by remember(initialCompanyName, selectedHolding, isNewScripMode) {
        mutableStateOf(if (!isNewScripMode && selectedHolding != null) selectedHolding!!.name else initialCompanyName)
    }
    var assetType by remember(initialAssetType, selectedHolding, isNewScripMode) {
        mutableStateOf(if (!isNewScripMode && selectedHolding != null) selectedHolding!!.assetType else initialAssetType)
    }
    var priceText by remember(initialPrice, selectedHolding, isNewScripMode) {
        mutableStateOf(
            when {
                initialPrice != null && initialPrice > 0.0 -> String.format(
                    Locale.US,
                    "%.2f",
                    initialPrice
                )

                !isNewScripMode && selectedHolding != null && selectedHolding!!.currentPrice > 0.0 -> String.format(
                    Locale.US,
                    "%.2f",
                    selectedHolding!!.currentPrice
                )

                else -> ""
            }
        )
    }
    var quantityText by remember { mutableStateOf("") }
    var amountText by remember { mutableStateOf("") }
    var exitPriceText by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }

    val parsedInputs = remember(quantityText, priceText, exitPriceText) {
        ParsedTradeInputs(
            qty = quantityText.toDoubleOrNull() ?: 0.0,
            entryPrice = priceText.toDoubleOrNull() ?: 0.0,
            exitPrice = exitPriceText.toDoubleOrNull() ?: 0.0
        )
    }
    val qty = parsedInputs.qty
    val entryPrice = parsedInputs.entryPrice
    val exitPrice = parsedInputs.exitPrice

    // Auto-calculated charges state
    var showChargesBreakdown by remember { mutableStateOf(false) }
    var customBrokerageText by remember { mutableStateOf("") }
    var customSttText by remember { mutableStateOf("") }
    var customStampDutyText by remember { mutableStateOf("") }
    var customExchangeText by remember { mutableStateOf("") }
    var customGstText by remember { mutableStateOf("") }
    var customDpChargesText by remember { mutableStateOf("") }
    var showVoidConfirmSheet by remember { mutableStateOf(false) }
    var preserveInitialEditCharges by remember(editingTrade?.id) {
        mutableStateOf(editingTrade != null)
    }

    LaunchedEffect(editingTrade?.id) {
        val trade = editingTrade ?: return@LaunchedEffect
        mode = when {
            trade.intentTag == IntentTag.TRADING -> TradeEntryMode.OPEN_SWING
            trade.tradeType == TradeType.SELL -> TradeEntryMode.SELL_HOLDING
            else -> TradeEntryMode.BUY_HOLDING
        }
        isNewScripMode = true
        selectedBrokerId = trade.accountId
        selectedSinkingFundAssetId = trade.sinkingFundAssetId
        symbol = trade.symbol
        companyName = trade.companyName
        assetType = trade.assetType
        quantityText = if (trade.quantity % 1.0 == 0.0) {
            trade.quantity.toLong().toString()
        } else {
            trade.quantity.toString()
        }
        priceText = String.format(Locale.US, "%.2f", trade.entryPrice)
        amountText = String.format(Locale.US, "%.2f", trade.quantity * trade.entryPrice)
        notes = trade.notes
        customBrokerageText = String.format(Locale.US, "%.2f", trade.brokerageFee)
        customSttText = String.format(Locale.US, "%.2f", trade.stt)
        customStampDutyText = String.format(Locale.US, "%.2f", trade.stampDuty)
        customExchangeText = String.format(Locale.US, "%.2f", trade.exchangeTurnoverFee)
        customGstText = String.format(Locale.US, "%.2f", trade.gst)
        customDpChargesText = String.format(Locale.US, "%.2f", trade.dpCharges)
    }

    // Live auto calculator for fees
    LaunchedEffect(mode, qty, entryPrice, exitPrice) {
        if (preserveInitialEditCharges) {
            preserveInitialEditCharges = false
            return@LaunchedEffect
        }
        val breakdown = when (mode) {
            TradeEntryMode.BUY_HOLDING -> TradingChargesCalculator.calculateLegCharges(
                qty,
                entryPrice,
                TradeType.BUY,
                IntentTag.LONG_TERM
            )

            TradeEntryMode.SELL_HOLDING -> TradingChargesCalculator.calculateLegCharges(
                qty,
                entryPrice,
                TradeType.SELL,
                IntentTag.LONG_TERM
            )

            TradeEntryMode.OPEN_SWING -> TradingChargesCalculator.calculateLegCharges(
                qty,
                entryPrice,
                TradeType.BUY,
                IntentTag.TRADING
            )

            TradeEntryMode.COMPLETED_SWING -> {
                val roundTrip =
                    TradingChargesCalculator.calculateSwingRoundTrip(qty, entryPrice, exitPrice)
                roundTrip.entryCharges.copy(
                    brokerageFee = roundTrip.entryCharges.brokerageFee + roundTrip.exitCharges.brokerageFee,
                    stt = roundTrip.entryCharges.stt + roundTrip.exitCharges.stt,
                    exchangeTurnoverFee = roundTrip.entryCharges.exchangeTurnoverFee + roundTrip.exitCharges.exchangeTurnoverFee,
                    gst = roundTrip.entryCharges.gst + roundTrip.exitCharges.gst,
                    totalCharges = roundTrip.totalCharges
                )
            }
        }
        customBrokerageText = String.format(Locale.US, "%.2f", breakdown.brokerageFee)
        customSttText = String.format(Locale.US, "%.2f", breakdown.stt)
        customStampDutyText = String.format(Locale.US, "%.2f", breakdown.stampDuty)
        customExchangeText =
            String.format(Locale.US, "%.2f", breakdown.exchangeTurnoverFee + breakdown.sebiFee)
        customGstText = String.format(Locale.US, "%.2f", breakdown.gst)
        customDpChargesText = String.format(Locale.US, "%.2f", breakdown.dpCharges)
    }

    val parsedCharges = remember(
        customBrokerageText,
        customSttText,
        customStampDutyText,
        customExchangeText,
        customGstText,
        customDpChargesText
    ) {
        val brok = customBrokerageText.toDoubleOrNull() ?: 0.0
        val stt = customSttText.toDoubleOrNull() ?: 0.0
        val stamp = customStampDutyText.toDoubleOrNull() ?: 0.0
        val exch = customExchangeText.toDoubleOrNull() ?: 0.0
        val gst = customGstText.toDoubleOrNull() ?: 0.0
        val dp = customDpChargesText.toDoubleOrNull() ?: 0.0
        ParsedTradeCharges(
            brokerage = brok,
            stt = stt,
            stampDuty = stamp,
            exchange = exch,
            gst = gst,
            dpCharges = dp,
            total = brok + stt + stamp + exch + gst + dp
        )
    }
    val finalBrokerage = parsedCharges.brokerage
    val finalStt = parsedCharges.stt
    val finalStampDuty = parsedCharges.stampDuty
    val finalExchange = parsedCharges.exchange
    val finalGst = parsedCharges.gst
    val finalDpCharges = parsedCharges.dpCharges
    val finalTotalCharges = parsedCharges.total

    AppScreenContainer(
        topBar = {
            EditorTopBar(
                title = if (editingTrade != null) {
                    "Edit Trade"
                } else {
                    when (mode) {
                        TradeEntryMode.BUY_HOLDING -> "Record Buy Trade"
                        TradeEntryMode.SELL_HOLDING -> "Record Sell Execution"
                        TradeEntryMode.OPEN_SWING -> "Open Swing Position"
                        TradeEntryMode.COMPLETED_SWING -> "Journal Closed Swing"
                    }
                },
                onDismiss = onNavigateBack,
                actions = {
                    InfoIconButton(
                        topic = HelpTopic.TRADING_AND_FRICTIONAL_COSTS,
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
            )
        },
        isStandalone = true,
        modifier = modifier.fillMaxSize()
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 1. Trade Mode Selector Chips
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Trade Execution Mode",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = mode == TradeEntryMode.BUY_HOLDING,
                        onClick = { mode = TradeEntryMode.BUY_HOLDING },
                        label = { Text("Buy Holding", fontSize = 11.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = finColors.income.copy(alpha = 0.15f),
                            selectedLabelColor = finColors.income
                        )
                    )
                    FilterChip(
                        selected = mode == TradeEntryMode.SELL_HOLDING,
                        onClick = { mode = TradeEntryMode.SELL_HOLDING },
                        label = { Text("Sell Holding", fontSize = 11.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = finColors.expense.copy(alpha = 0.15f),
                            selectedLabelColor = finColors.expense
                        )
                    )
                    FilterChip(
                        selected = mode == TradeEntryMode.OPEN_SWING,
                        onClick = { mode = TradeEntryMode.OPEN_SWING },
                        label = { Text("Open Swing", fontSize = 11.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    )
                    FilterChip(
                        selected = mode == TradeEntryMode.COMPLETED_SWING,
                        onClick = { mode = TradeEntryMode.COMPLETED_SWING },
                        label = { Text("Past Swing", fontSize = 11.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    )
                }
            }

            // 2. Asset Class Selector Chips
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Asset Class",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val supportedTypes = remember {
                        listOf(
                            "EQUITY" to "Equity",
                            "MUTUAL_FUND" to "Mutual Fund",
                            "ETF" to "ETF",
                            "CRYPTO" to "Crypto"
                        )
                    }
                    supportedTypes.forEach { (typeKey, typeLabel) ->
                        FilterChip(
                            selected = assetType == typeKey,
                            onClick = { assetType = typeKey },
                            label = { Text(typeLabel, fontSize = 11.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        )
                    }
                }
            }

            // 3. Existing Holding vs New Scrip Selection
            if (existingHoldings.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Portfolio Target",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = !isNewScripMode,
                            onClick = {
                                isNewScripMode = false
                                selectedHolding?.let { h ->
                                    symbol = h.symbol
                                    companyName = h.name
                                    assetType = h.assetType
                                    if (h.currentPrice > 0.0) {
                                        priceText = String.format(Locale.US, "%.2f", h.currentPrice)
                                    }
                                }
                            },
                            label = {
                                Text(
                                    "Existing Holding (${existingHoldings.size})",
                                    fontSize = 11.sp
                                )
                            }
                        )
                        FilterChip(
                            selected = isNewScripMode,
                            onClick = { isNewScripMode = true },
                            label = { Text("New Scrip / Ticker", fontSize = 11.sp) }
                        )
                    }
                }

                if (!isNewScripMode) {
                    val holdingLabel = selectedHolding?.let { "${it.symbol} - ${it.name}" }
                        ?: "Select an Existing Holding"
                    Box(modifier = Modifier.fillMaxWidth()) {
                        OutlinedTextField(
                            value = holdingLabel,
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Holding to Top-Up / Transact") },
                            trailingIcon = {
                                Icon(
                                    imageVector = Icons.Default.KeyboardArrowDown,
                                    contentDescription = "Select Holding"
                                )
                            },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        )
                        Box(
                            modifier = Modifier
                                .matchParentSize()
                                .clickable { showHoldingPickerSheet = true }
                        )
                    }
                }
            }

            // 4. Broker / Demat Cash Account Picker
            val selectedAccount = brokerAccounts.find { it.id == selectedBrokerId }
            val selectedBrokerBalance = brokerBalances[selectedBrokerId] ?: 0.0
            ExposedDropdownMenuBox(
                expanded = brokerDropdownExpanded,
                onExpandedChange = { brokerDropdownExpanded = it }
            ) {
                OutlinedTextField(
                    value = selectedAccount?.let {
                        "${it.name} (${
                            formatter.format(
                                selectedBrokerBalance
                            )
                        })"
                    }
                        ?: "Select Demat Account",
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("Demat Cash Wallet") },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = brokerDropdownExpanded) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .menuAnchor(
                            type = ExposedDropdownMenuAnchorType.PrimaryNotEditable,
                            enabled = true
                        ),
                    shape = RoundedCornerShape(12.dp)
                )
                ExposedDropdownMenu(
                    expanded = brokerDropdownExpanded,
                    onDismissRequest = { brokerDropdownExpanded = false }
                ) {
                    brokerAccounts.forEach { acc ->
                        val bal = brokerBalances[acc.id] ?: 0.0
                        DropdownMenuItem(
                            text = { Text("${acc.name} (${formatter.format(bal)})") },
                            onClick = {
                                selectedBrokerId = acc.id
                                brokerDropdownExpanded = false
                            }
                        )
                    }
                }
            }
            val requiredBuyOutflow =
                if (mode == TradeEntryMode.BUY_HOLDING || mode == TradeEntryMode.OPEN_SWING) {
                    (qty * entryPrice) + finalTotalCharges
                } else {
                    0.0
                }
            if (selectedBrokerId > 0L && requiredBuyOutflow > 0.0 && selectedBrokerBalance + 0.001 < requiredBuyOutflow) {
                Text(
                    text = "Warning: Wallet balance (${formatter.format(selectedBrokerBalance)}) is lower than ${
                        formatter.format(
                            requiredBuyOutflow
                        )
                    }. Transfer funds from Bank first so this wallet doesn't go negative.",
                    style = MaterialTheme.typography.bodySmall,
                    color = finColors.gold
                )
            }

            // 5. Symbol & Company Name (Shown only in New Scrip mode or if holding is not picked)
            if (isNewScripMode || selectedHolding == null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    MoneyManagerTextField(
                        value = symbol,
                        onValueChange = { symbol = it.uppercase() },
                        label = "Symbol / Ticker",
                        placeholder = "e.g. TATAMOTORS",
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    MoneyManagerTextField(
                        value = companyName,
                        onValueChange = { companyName = it },
                        label = "Company Name",
                        placeholder = "e.g. Tata Motors Ltd",
                        singleLine = true,
                        modifier = Modifier.weight(1.3f)
                    )
                }
            }

            // 6. Quantity & Execution Price (Side-by-side)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                MoneyManagerTextField(
                    value = quantityText,
                    onValueChange = { newQty ->
                        quantityText = newQty
                        val q = newQty.toDoubleOrNull() ?: 0.0
                        val p = priceText.toDoubleOrNull() ?: 0.0
                        if (p > 0.0 && q > 0.0) {
                            amountText = String.format(Locale.US, "%.2f", q * p)
                        }
                    },
                    label = "Quantity",
                    placeholder = "e.g. 50",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                MoneyManagerTextField(
                    value = priceText,
                    onValueChange = { newP ->
                        priceText = newP
                        val p = newP.toDoubleOrNull() ?: 0.0
                        val q = quantityText.toDoubleOrNull() ?: 0.0
                        if (p > 0.0 && q > 0.0) {
                            amountText = String.format(Locale.US, "%.2f", q * p)
                        }
                    },
                    label = if (mode == TradeEntryMode.SELL_HOLDING) "Sell Price per Share" else "Price per Share",
                    placeholder = "e.g. 950.00",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1.2f)
                )
            }

            // 7. Total Amount (Bidirectional sync)
            MoneyManagerTextField(
                value = amountText,
                onValueChange = { newAmt ->
                    amountText = newAmt
                    val amt = newAmt.toDoubleOrNull() ?: 0.0
                    val p = priceText.toDoubleOrNull() ?: 0.0
                    val q = quantityText.toDoubleOrNull() ?: 0.0
                    if (p > 0.0 && amt > 0.0) {
                        val calculatedQty = amt / p
                        quantityText =
                            if (calculatedQty % 1.0 == 0.0) calculatedQty.toLong().toString()
                            else String.format(Locale.US, "%.4f", calculatedQty).trimEnd('0')
                                .trimEnd('.')
                    } else if (q > 0.0 && amt > 0.0) {
                        priceText = String.format(Locale.US, "%.2f", amt / q)
                    }
                },
                label = "Total Amount (${formatter.currencySymbol})",
                placeholder = "e.g. 10000",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            if (mode == TradeEntryMode.COMPLETED_SWING) {
                MoneyManagerTextField(
                    value = exitPriceText,
                    onValueChange = { exitPriceText = it },
                    label = "Exit / Selling Price per Share",
                    placeholder = "e.g. 1020.00",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            // 8. Auto-Calculated Taxes & Fees Card (Expandable)
            RecordTradeChargesCard(
                finalTotalCharges = finalTotalCharges,
                showChargesBreakdown = showChargesBreakdown,
                onToggleBreakdown = { showChargesBreakdown = !showChargesBreakdown },
                customBrokerageText = customBrokerageText,
                onBrokerageChange = { customBrokerageText = it },
                customSttText = customSttText,
                onSttChange = { customSttText = it },
                customStampDutyText = customStampDutyText,
                onStampDutyChange = { customStampDutyText = it },
                customExchangeText = customExchangeText,
                onExchangeChange = { customExchangeText = it },
                customGstText = customGstText,
                onGstChange = { customGstText = it },
                customDpChargesText = customDpChargesText,
                onDpChargesChange = { customDpChargesText = it }
            )

            // 9. Sinking Fund Earmarking Section
            if (physicalAssets.isNotEmpty() && (mode == TradeEntryMode.BUY_HOLDING || mode == TradeEntryMode.OPEN_SWING)) {
                RecordTradeSinkingFundSection(
                    physicalAssets = physicalAssets,
                    selectedSinkingFundAssetId = selectedSinkingFundAssetId,
                    onSelectAssetId = { selectedSinkingFundAssetId = it }
                )
            }

            // 10. Notes
            MoneyManagerTextField(
                value = notes,
                onValueChange = { notes = it },
                label = "Notes & Trade Rationale (Optional)",
                placeholder = "e.g. Breakout setup, quarterly SIP allocation, target price",
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(8.dp))

            // 11. Submit Button
            val isFormValid = symbol.isNotBlank() && qty > 0.0 && entryPrice > 0.0 &&
                    selectedBrokerId > 0L &&
                    (mode != TradeEntryMode.COMPLETED_SWING || exitPrice > 0.0)

            Button(
                onClick = {
                    if (isFormValid) {
                        onSaveTrade(
                            selectedBrokerId,
                            symbol.trim(),
                            companyName.trim().ifBlank { symbol.trim() },
                            assetType,
                            mode,
                            qty,
                            entryPrice,
                            exitPrice,
                            finalBrokerage,
                            finalStt,
                            finalStampDuty,
                            finalExchange,
                            finalGst,
                            finalDpCharges,
                            notes.trim(),
                            selectedSinkingFundAssetId
                        )
                    }
                },
                enabled = isFormValid,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
            ) {
                Text(
                    text = if (editingTrade != null) {
                        "Save Trade Changes"
                    } else {
                        when (mode) {
                            TradeEntryMode.BUY_HOLDING -> "Record Buy Execution"
                            TradeEntryMode.SELL_HOLDING -> "Record Sell Execution"
                            TradeEntryMode.OPEN_SWING -> "Open Swing Trade"
                            TradeEntryMode.COMPLETED_SWING -> "Log Closed Swing"
                        }
                    },
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                )
            }

            if (editingTrade != null && onVoidTrade != null) {
                OutlinedButton(
                    onClick = { showVoidConfirmSheet = true },
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    Text(
                        text = "Void Trade",
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    )
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }

    if (showHoldingPickerSheet) {
        HoldingPickerBottomSheet(
            holdings = existingHoldings,
            selectedSymbol = selectedHolding?.symbol,
            onSelect = { h ->
                selectedHolding = h
                symbol = h.symbol
                companyName = h.name
                assetType = h.assetType
                if (h.currentPrice > 0.0) {
                    priceText = String.format(Locale.US, "%.2f", h.currentPrice)
                }
                val amt = amountText.toDoubleOrNull() ?: 0.0
                if (amt > 0.0 && h.currentPrice > 0.0) {
                    val calculatedQty = amt / h.currentPrice
                    quantityText =
                        if (calculatedQty % 1.0 == 0.0) calculatedQty.toLong().toString()
                        else String.format(Locale.US, "%.4f", calculatedQty)
                            .trimEnd('0').trimEnd('.')
                }
                showHoldingPickerSheet = false
            },
            onDismiss = { showHoldingPickerSheet = false }
        )
    }

    if (showVoidConfirmSheet && editingTrade != null && onVoidTrade != null) {
        TradeVoidConfirmationSheet(
            symbol = editingTrade.symbol,
            onConfirmVoid = {
                showVoidConfirmSheet = false
                onVoidTrade(editingTrade.id)
            },
            onDismiss = { showVoidConfirmSheet = false }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HoldingPickerBottomSheet(
    holdings: List<AggregatedHolding>,
    selectedSymbol: String?,
    onSelect: (AggregatedHolding) -> Unit,
    onDismiss: () -> Unit
) {
    val formatter = LocalFinancialPrivacyFormatter.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var searchQuery by remember { mutableStateOf("") }

    val filtered = remember(holdings, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) holdings
        else holdings.filter {
            it.symbol.lowercase().contains(q) || it.name.lowercase().contains(q)
        }
    }

    MoneyManagerModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .padding(bottom = 20.dp)
        ) {
            Text(
                text = "Select Holding",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search symbol or name...") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Default.Close, contentDescription = "Clear search")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(12.dp))
            if (filtered.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "No matching holdings found.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp)
                ) {
                    items(filtered, key = { it.symbol }) { h ->
                        val isSelected = h.symbol.equals(selectedSymbol, ignoreCase = true)
                        Surface(
                            onClick = { onSelect(h) },
                            shape = RoundedCornerShape(12.dp),
                            color = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(
                                alpha = 0.45f
                            )
                            else MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(
                                1.dp,
                                if (isSelected) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                            ) {
                                Text(
                                    text = "${h.symbol} - ${h.name}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "Qty: ${
                                        if (h.totalQuantity % 1.0 == 0.0) h.totalQuantity.toLong()
                                            .toString()
                                        else String.format(Locale.US, "%.2f", h.totalQuantity)
                                    } • LTP: ${formatter.format(h.currentPrice)} • Avg: ${
                                        formatter.format(h.weightedAveragePrice)
                                    }",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
