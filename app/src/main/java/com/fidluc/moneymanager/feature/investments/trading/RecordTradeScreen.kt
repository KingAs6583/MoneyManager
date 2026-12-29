package com.fidluc.moneymanager.feature.investments.trading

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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.core.ui.components.AppScreenContainer
import com.fidluc.moneymanager.core.ui.components.EditorTopBar
import com.fidluc.moneymanager.core.ui.components.InlineDisclaimerStrip
import com.fidluc.moneymanager.core.ui.components.MoneyManagerTextField
import com.fidluc.moneymanager.core.ui.components.SearchableBottomSheetSelector
import com.fidluc.moneymanager.core.ui.components.rememberCurrencyVisualTransformation
import com.fidluc.moneymanager.core.ui.help.HelpTopic
import com.fidluc.moneymanager.core.ui.help.InfoIconButton
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.core.utils.FinancialMathUtils
import com.fidluc.moneymanager.core.utils.NumericInputGrouping
import com.fidluc.moneymanager.core.utils.TradingChargesCalculator
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.AssetHoldingEntity
import com.fidluc.moneymanager.data.database.entity.InvestmentTradeEntity
import com.fidluc.moneymanager.data.database.model.AggregatedHolding
import com.fidluc.moneymanager.data.database.model.IntentTag
import com.fidluc.moneymanager.data.database.model.TradeType
import com.fidluc.moneymanager.feature.investments.portfolio.HoldingPickerBottomSheet
import com.fidluc.moneymanager.feature.investments.trading.components.RecordTradeChargesCard
import com.fidluc.moneymanager.feature.investments.trading.components.RecordTradeSinkingFundSection
import com.fidluc.moneymanager.feature.investments.trading.components.TradeEntryMode
import com.fidluc.moneymanager.feature.investments.trading.components.TradeVoidConfirmationSheet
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
    editOriginalBrokerOutflow: Double? = null,
    snackbarHostState: SnackbarHostState? = null,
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
    var isNewScripMode by remember(initialSymbol) {
        mutableStateOf(existingHoldings.isEmpty() || (initialSymbol.isNotBlank() && existingHoldings.none {
            it.symbol.equals(initialSymbol, ignoreCase = true)
        }))
    }
    var showHoldingPickerSheet by remember { mutableStateOf(false) }
    var selectedHolding by remember(initialSymbol) {
        mutableStateOf(existingHoldings.find { it.symbol.equals(initialSymbol, ignoreCase = true) }
            ?: existingHoldings.firstOrNull())
    }

    var selectedSinkingFundAssetId by remember { mutableStateOf(initialSinkingFundAssetId) }
    var selectedBrokerId by remember {
        mutableLongStateOf(initialBrokerId ?: 0L)
    }
    LaunchedEffect(initialBrokerId) {
        if (initialBrokerId != null && initialBrokerId > 0L) {
            selectedBrokerId = initialBrokerId
        }
    }

    var symbol by remember(initialSymbol) {
        mutableStateOf(if (!isNewScripMode && selectedHolding != null) selectedHolding!!.symbol else initialSymbol)
    }
    var companyName by remember(initialCompanyName) {
        mutableStateOf(if (!isNewScripMode && selectedHolding != null) selectedHolding!!.name else initialCompanyName)
    }
    var assetType by remember(initialAssetType) {
        mutableStateOf(if (!isNewScripMode && selectedHolding != null) selectedHolding!!.assetType else initialAssetType)
    }
    var priceText by remember(initialPrice) {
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
    var hasInitializedFromHoldings by remember(initialSymbol, editingTrade?.id) {
        mutableStateOf(editingTrade != null || existingHoldings.isNotEmpty())
    }
    LaunchedEffect(existingHoldings, initialSymbol, editingTrade?.id) {
        if (editingTrade == null && !hasInitializedFromHoldings && existingHoldings.isNotEmpty()) {
            val matched = if (initialSymbol.isNotBlank()) {
                existingHoldings.find { it.symbol.equals(initialSymbol, ignoreCase = true) }
            } else {
                existingHoldings.firstOrNull()
            }
            if (matched != null &&
                (initialSymbol.isBlank() || symbol.equals(matched.symbol, ignoreCase = true))
            ) {
                selectedHolding = matched
                isNewScripMode = false
                symbol = matched.symbol
                companyName = matched.name
                assetType = matched.assetType
                if (priceText.isBlank() && matched.currentPrice > 0.0) {
                    priceText = String.format(Locale.US, "%.2f", matched.currentPrice)
                }
            }
            hasInitializedFromHoldings = true
        }
    }

    var preserveInitialEditCharges by remember(editingTrade?.id) {
        mutableStateOf(editingTrade != null)
    }
    var prefilledEditChargeSignature by remember(editingTrade?.id) {
        mutableStateOf<String?>(null)
    }

    LaunchedEffect(editingTrade?.id) {
        val trade = editingTrade ?: return@LaunchedEffect
        val resolvedMode = when {
            trade.intentTag == IntentTag.TRADING -> TradeEntryMode.OPEN_SWING
            trade.tradeType == TradeType.SELL -> TradeEntryMode.SELL_HOLDING
            else -> TradeEntryMode.BUY_HOLDING
        }
        val formattedQty = if (trade.quantity % 1.0 == 0.0) {
            trade.quantity.toLong().toString()
        } else {
            trade.quantity.toString()
        }
        val formattedPrice = String.format(Locale.US, "%.2f", trade.entryPrice)
        mode = resolvedMode
        isNewScripMode = true
        selectedBrokerId = trade.accountId
        selectedSinkingFundAssetId = trade.sinkingFundAssetId
        symbol = trade.symbol
        companyName = trade.companyName
        assetType = trade.assetType
        quantityText = formattedQty
        priceText = formattedPrice
        amountText = String.format(Locale.US, "%.2f", trade.quantity * trade.entryPrice)
        notes = trade.notes
        customBrokerageText = String.format(Locale.US, "%.2f", trade.brokerageFee)
        customSttText = String.format(Locale.US, "%.2f", trade.stt)
        customStampDutyText = String.format(Locale.US, "%.2f", trade.stampDuty)
        customExchangeText = String.format(Locale.US, "%.2f", trade.exchangeTurnoverFee)
        customGstText = String.format(Locale.US, "%.2f", trade.gst)
        customDpChargesText = String.format(Locale.US, "%.2f", trade.dpCharges)
        prefilledEditChargeSignature =
            "${resolvedMode.name}|${formattedQty.toDoubleOrNull() ?: 0.0}|${formattedPrice.toDoubleOrNull() ?: 0.0}|0.0"
    }

    // Live auto calculator for fees (wait until user edits inputs when editing an existing trade)
    LaunchedEffect(mode, qty, entryPrice, exitPrice, prefilledEditChargeSignature) {
        if (preserveInitialEditCharges) {
            val currentSig = "${mode.name}|$qty|$entryPrice|$exitPrice"
            if (prefilledEditChargeSignature == null || currentSig == prefilledEditChargeSignature) {
                return@LaunchedEffect
            }
            preserveInitialEditCharges = false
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
        val parseFee: (String) -> Double = { raw ->
            if (raw.isBlank()) 0.0 else raw.trim().toDoubleOrNull() ?: Double.NaN
        }
        val brok = parseFee(customBrokerageText)
        val stt = parseFee(customSttText)
        val stamp = parseFee(customStampDutyText)
        val exch = parseFee(customExchangeText)
        val gst = parseFee(customGstText)
        val dp = parseFee(customDpChargesText)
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
        snackbarHostState = snackbarHostState,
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
            InlineDisclaimerStrip(
                text = "Manual prices & self-logged holdings only — not investment advice."
            )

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
                            selectedContainerColor = finColors.incomeContainer,
                            selectedLabelColor = finColors.onIncomeContainer
                        )
                    )
                    FilterChip(
                        selected = mode == TradeEntryMode.SELL_HOLDING,
                        onClick = { mode = TradeEntryMode.SELL_HOLDING },
                        label = { Text("Sell Holding", fontSize = 11.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = finColors.expenseContainer,
                            selectedLabelColor = finColors.onExpenseContainer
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
                    if (editingTrade == null) {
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
                            "ETF" to "ETF"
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
                            onClick = {
                                if (!isNewScripMode) {
                                    isNewScripMode = true
                                    symbol = ""
                                    companyName = ""
                                    assetType = "EQUITY"
                                    priceText = ""
                                    quantityText = ""
                                    amountText = ""
                                    exitPriceText = ""
                                    notes = ""
                                    customBrokerageText = ""
                                    customSttText = ""
                                    customStampDutyText = ""
                                    customExchangeText = ""
                                    customGstText = ""
                                    customDpChargesText = ""
                                }
                            },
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
            SearchableBottomSheetSelector(
                label = "Demat Cash Wallet",
                items = brokerAccounts,
                selectedItem = selectedAccount,
                onSelect = { selectedBrokerId = it.id },
                itemLabel = { it.name },
                itemSecondaryLabel = { acc -> formatter.format(brokerBalances[acc.id] ?: 0.0) },
                itemKey = { it.id },
                searchPlaceholder = "Search demat account...",
                placeholder = "Select Demat Account"
            )
            val safeCharges = if (finalTotalCharges.isFinite()) finalTotalCharges else 0.0
            val editOriginalOutflow = if (editingTrade != null &&
                editingTrade.accountId == selectedBrokerId
            ) {
                editOriginalBrokerOutflow ?: 0.0
            } else {
                0.0
            }
            val effectiveBrokerBalance = selectedBrokerBalance + editOriginalOutflow
            val requiredBuyOutflow =
                if (mode == TradeEntryMode.BUY_HOLDING || mode == TradeEntryMode.OPEN_SWING) {
                    (qty * entryPrice) + safeCharges
                } else {
                    0.0
                }
            if (selectedBrokerId > 0L && requiredBuyOutflow > 0.0 && effectiveBrokerBalance + 0.001 < requiredBuyOutflow) {
                val shortfall = (requiredBuyOutflow - effectiveBrokerBalance).coerceAtLeast(0.0)
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = finColors.gold.copy(alpha = 0.14f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Insufficient broker balance (short by ${formatter.format(shortfall)}). Available: ${
                            formatter.format(effectiveBrokerBalance)
                        }, Needed: ${formatter.format(requiredBuyOutflow)}. Transfer funds from Bank first to avoid a negative wallet.",
                        style = MaterialTheme.typography.bodySmall,
                        color = finColors.gold,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                    )
                }
            } else if (selectedBrokerId > 0L && requiredBuyOutflow <= 0.0 && effectiveBrokerBalance <= 0.001) {
                Text(
                    text = "Broker cash balance is ${formatter.format(effectiveBrokerBalance)}. Add funds before placing a buy trade.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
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
                val currencyVisualTransformation = rememberCurrencyVisualTransformation()
                MoneyManagerTextField(
                    value = quantityText,
                    onValueChange = { newQty ->
                        val clean =
                            NumericInputGrouping.sanitizeDecimalInput(newQty, maxDecimals = 4)
                        quantityText = clean
                        val q = FinancialMathUtils.parseDecimalInput(clean) ?: 0.0
                        val p = FinancialMathUtils.parseDecimalInput(priceText) ?: 0.0
                        if (p > 0.0 && q > 0.0) {
                            amountText = String.format(Locale.US, "%.2f", q * p)
                        }
                    },
                    label = "Quantity",
                    placeholder = "e.g. 50",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    visualTransformation = currencyVisualTransformation,
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                MoneyManagerTextField(
                    value = priceText,
                    onValueChange = { newP ->
                        val clean = NumericInputGrouping.sanitizeDecimalInput(newP, maxDecimals = 4)
                        priceText = clean
                        val p = FinancialMathUtils.parseDecimalInput(clean) ?: 0.0
                        val q = FinancialMathUtils.parseDecimalInput(quantityText) ?: 0.0
                        if (p > 0.0 && q > 0.0) {
                            amountText = String.format(Locale.US, "%.2f", q * p)
                        }
                    },
                    label = if (mode == TradeEntryMode.SELL_HOLDING) "Sell Price per Share" else "Price per Share",
                    placeholder = "e.g. 950.00",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    visualTransformation = currencyVisualTransformation,
                    singleLine = true,
                    modifier = Modifier.weight(1.2f)
                )
            }

            // 7. Total Amount (Bidirectional sync)
            MoneyManagerTextField(
                value = amountText,
                onValueChange = { newAmt ->
                    val clean = NumericInputGrouping.sanitizeDecimalInput(newAmt, maxDecimals = 2)
                    amountText = clean
                    val amt = FinancialMathUtils.parseDecimalInput(clean) ?: 0.0
                    val p = FinancialMathUtils.parseDecimalInput(priceText) ?: 0.0
                    val q = FinancialMathUtils.parseDecimalInput(quantityText) ?: 0.0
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
                placeholder = "e.g. 10,000",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                visualTransformation = rememberCurrencyVisualTransformation(),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            if (mode == TradeEntryMode.COMPLETED_SWING) {
                MoneyManagerTextField(
                    value = exitPriceText,
                    onValueChange = {
                        exitPriceText =
                            NumericInputGrouping.sanitizeDecimalInput(it, maxDecimals = 4)
                    },
                    label = "Exit / Selling Price per Share",
                    placeholder = "e.g. 1,020.00",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    visualTransformation = rememberCurrencyVisualTransformation(),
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
            val chargesValid = finalBrokerage.isFinite() && finalBrokerage >= 0.0 &&
                    finalStt.isFinite() && finalStt >= 0.0 &&
                    finalStampDuty.isFinite() && finalStampDuty >= 0.0 &&
                    finalExchange.isFinite() && finalExchange >= 0.0 &&
                    finalGst.isFinite() && finalGst >= 0.0 &&
                    finalDpCharges.isFinite() && finalDpCharges >= 0.0
            val isFormValid = symbol.isNotBlank() &&
                    qty.isFinite() && qty > 0.0 &&
                    entryPrice.isFinite() && entryPrice > 0.0 &&
                    selectedBrokerId > 0L &&
                    chargesValid &&
                    (mode != TradeEntryMode.COMPLETED_SWING || (exitPrice.isFinite() && exitPrice > 0.0))

            if (!chargesValid) {
                Text(
                    text = "Please enter valid non-negative numbers in the charges breakdown.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
            if (brokerAccounts.isEmpty()) {
                Text(
                    text = "No demat / brokerage cash wallet found. Create one first.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            } else if (selectedBrokerId <= 0L) {
                Text(
                    text = "Select a Demat Cash Wallet to enable saving this trade.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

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
