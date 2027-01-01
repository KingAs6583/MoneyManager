package com.fidluc.moneymanager.feature.investments.trading

import androidx.activity.compose.BackHandler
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
import androidx.compose.material3.rememberDatePickerState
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.core.ui.components.AppScreenContainer
import com.fidluc.moneymanager.core.ui.components.ConfirmationDialog
import com.fidluc.moneymanager.core.ui.components.EditorTopBar
import com.fidluc.moneymanager.core.ui.components.InlineDisclaimerStrip
import com.fidluc.moneymanager.core.ui.components.MoneyManagerDatePickerDialog
import com.fidluc.moneymanager.core.ui.components.MoneyManagerTextField
import com.fidluc.moneymanager.core.ui.components.SearchableBottomSheetSelector
import com.fidluc.moneymanager.core.ui.help.HelpTopic
import com.fidluc.moneymanager.core.ui.help.InfoIconButton
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.core.utils.DateUtils
import com.fidluc.moneymanager.core.utils.FinancialMathUtils
import com.fidluc.moneymanager.core.utils.formatFixed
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

/**
 * Dedicated full-screen destination for executing and journaling stock, ETF, mutual fund,
 * and swing trades with institutional statutory charges computation (STT, stamp duty, GST).
 * Eliminates soft-keyboard jitter, prevents accidental dismissals, and avoids text-wrapping.
 */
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
    entryTimestamp: Long = editingTrade?.tradeTimestamp ?: System.currentTimeMillis(),
    exitTimestamp: Long = System.currentTimeMillis(),
    onEntryDateChange: ((Long) -> Unit)? = null,
    onExitDateChange: ((Long) -> Unit)? = null,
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
    var showEntryDatePicker by remember { mutableStateOf(false) }
    var showExitDatePicker by remember { mutableStateOf(false) }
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

    val prefillHolding = if (!isNewScripMode) selectedHolding else null
    var symbol by remember(initialSymbol) {
        mutableStateOf(prefillHolding?.symbol ?: initialSymbol)
    }
    var companyName by remember(initialCompanyName) {
        mutableStateOf(prefillHolding?.name ?: initialCompanyName)
    }
    var assetType by remember(initialAssetType) {
        mutableStateOf(prefillHolding?.assetType ?: initialAssetType)
    }
    var priceText by remember(initialPrice) {
        mutableStateOf(
            when {
                initialPrice != null && initialPrice > 0.0 -> TradeQuantityMath.formatPrice(
                    initialPrice
                )

                prefillHolding != null && prefillHolding.currentPrice > 0.0 ->
                    TradeQuantityMath.formatPrice(prefillHolding.currentPrice)

                else -> ""
            }
        )
    }
    var quantityText by remember { mutableStateOf("") }
    var amountText by remember { mutableStateOf("") }
    var exitPriceText by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }

    val parsedInputs = remember(quantityText, priceText, exitPriceText) {
        parseTradeInputs(quantityText, priceText, exitPriceText)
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
        mutableStateOf(editingTrade != null)
    }
    LaunchedEffect(existingHoldings, initialSymbol, editingTrade?.id) {
        if (editingTrade == null && !hasInitializedFromHoldings) {
            if (existingHoldings.isNotEmpty()) {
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
                        priceText = formatFixed(matched.currentPrice, 2)
                    }
                }
            } else {
                // Allow a brief window for initial Room holdings emission before locking baseline on empty portfolio.
                kotlinx.coroutines.delay(50L)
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
        val formattedQty = TradeQuantityMath.formatQuantity(trade.quantity)
        val formattedPrice = TradeQuantityMath.formatPrice(trade.entryPrice)
        mode = resolvedMode
        isNewScripMode = true
        selectedBrokerId = trade.accountId
        selectedSinkingFundAssetId = trade.sinkingFundAssetId
        symbol = trade.symbol
        companyName = trade.companyName
        assetType = trade.assetType
        quantityText = formattedQty
        priceText = formattedPrice
        amountText = TradeQuantityMath.formatTotal(trade.quantity, trade.entryPrice)
        notes = trade.notes
        customBrokerageText = formatFixed(trade.brokerageFee, 2)
        customSttText = formatFixed(trade.stt, 2)
        customStampDutyText = formatFixed(trade.stampDuty, 2)
        customExchangeText = formatFixed(trade.exchangeTurnoverFee, 2)
        customGstText = formatFixed(trade.gst, 2)
        customDpChargesText = formatFixed(trade.dpCharges, 2)
        prefilledEditChargeSignature =
            "${resolvedMode.name}|${FinancialMathUtils.parseDecimalInput(formattedQty) ?: 0.0}|${
                FinancialMathUtils.parseDecimalInput(
                    formattedPrice
                ) ?: 0.0
            }|0.0"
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
        val breakdown = calculateTradeChargesBreakdown(mode, qty, entryPrice, exitPrice)
        customBrokerageText = formatFixed(breakdown.brokerageFee, 2)
        customSttText = formatFixed(breakdown.stt, 2)
        customStampDutyText = formatFixed(breakdown.stampDuty, 2)
        customExchangeText = formatFixed(breakdown.exchangeTurnoverFee + breakdown.sebiFee, 2)
        customGstText = formatFixed(breakdown.gst, 2)
        customDpChargesText = formatFixed(breakdown.dpCharges, 2)
    }

    val parsedCharges = remember(
        customBrokerageText,
        customSttText,
        customStampDutyText,
        customExchangeText,
        customGstText,
        customDpChargesText
    ) {
        parseTradeCharges(
            brokerageText = customBrokerageText,
            sttText = customSttText,
            stampDutyText = customStampDutyText,
            exchangeText = customExchangeText,
            gstText = customGstText,
            dpChargesText = customDpChargesText
        )
    }
    val finalBrokerage = parsedCharges.brokerage
    val finalStt = parsedCharges.stt
    val finalStampDuty = parsedCharges.stampDuty
    val finalExchange = parsedCharges.exchange
    val finalGst = parsedCharges.gst
    val finalDpCharges = parsedCharges.dpCharges
    val finalTotalCharges = parsedCharges.total

    var initialTradeBaseline by remember(editingTrade?.id, initialSymbol, initialPrice) {
        mutableStateOf<TradeFormBaseline?>(null)
    }
    LaunchedEffect(
        editingTrade?.id,
        hasInitializedFromHoldings,
        prefilledEditChargeSignature
    ) {
        if (initialTradeBaseline != null) return@LaunchedEffect
        val ready = if (editingTrade != null) {
            prefilledEditChargeSignature != null
        } else {
            hasInitializedFromHoldings
        }
        if (ready) {
            initialTradeBaseline = TradeFormBaseline(
                mode = mode,
                symbol = symbol,
                companyName = companyName,
                assetType = assetType,
                selectedSinkingFundAssetId = selectedSinkingFundAssetId,
                quantityText = quantityText,
                priceText = priceText,
                exitPriceText = exitPriceText,
                notes = notes,
                brokerId = selectedBrokerId,
                entryTs = entryTimestamp,
                exitTs = exitTimestamp,
                brokerage = customBrokerageText,
                stt = customSttText,
                stampDuty = customStampDutyText,
                exchange = customExchangeText,
                gst = customGstText,
                dpCharges = customDpChargesText
            )
        }
    }

    var showDiscardConfirmDialog by remember { mutableStateOf(false) }
    val baseline = initialTradeBaseline
    val isFormDirty = baseline != null && (
            mode != baseline.mode ||
                    symbol != baseline.symbol ||
                    companyName != baseline.companyName ||
                    assetType != baseline.assetType ||
                    selectedSinkingFundAssetId != baseline.selectedSinkingFundAssetId ||
                    quantityText != baseline.quantityText ||
                    priceText != baseline.priceText ||
                    exitPriceText != baseline.exitPriceText ||
                    notes != baseline.notes ||
                    selectedBrokerId != baseline.brokerId ||
                    DateUtils.localMillisToUtcPickerMillis(entryTimestamp) !=
                    DateUtils.localMillisToUtcPickerMillis(baseline.entryTs) ||
                    DateUtils.localMillisToUtcPickerMillis(exitTimestamp) !=
                    DateUtils.localMillisToUtcPickerMillis(baseline.exitTs) ||
                    customBrokerageText != baseline.brokerage ||
                    customSttText != baseline.stt ||
                    customStampDutyText != baseline.stampDuty ||
                    customExchangeText != baseline.exchange ||
                    customGstText != baseline.gst ||
                    customDpChargesText != baseline.dpCharges
            )
    val handleDismiss: () -> Unit = {
        if (isFormDirty) showDiscardConfirmDialog = true else onNavigateBack()
    }
    BackHandler { handleDismiss() }

    if (showDiscardConfirmDialog) {
        ConfirmationDialog(
            title = "Discard Trade",
            message = "You have unsaved trade details. Discard and go back?",
            confirmButtonText = "Discard",
            isDestructive = true,
            onConfirm = {
                showDiscardConfirmDialog = false
                onNavigateBack()
            },
            onDismiss = { showDiscardConfirmDialog = false }
        )
    }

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
                onDismiss = handleDismiss,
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
                                        priceText = formatFixed(h.currentPrice, 2)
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

            // 6–7. Quantity, Execution Price, Total Amount & Swing Exit Price
            RecordTradeQuantityAndAmountFields(
                mode = mode,
                currencySymbol = formatter.currencySymbol,
                quantityText = quantityText,
                onQuantityChange = { quantityText = it },
                priceText = priceText,
                onPriceChange = { priceText = it },
                amountText = amountText,
                onAmountChange = { amountText = it },
                exitPriceText = exitPriceText,
                onExitPriceChange = { exitPriceText = it }
            )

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
            val chargesValid = parsedCharges.allValid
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

            if (onEntryDateChange != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { showEntryDatePicker = true },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = if (mode == TradeEntryMode.COMPLETED_SWING) {
                                "Entry: ${DateUtils.formatDate(entryTimestamp)}"
                            } else {
                                "Date: ${DateUtils.formatDate(entryTimestamp)}"
                            },
                            fontSize = 12.sp
                        )
                    }
                    if (mode == TradeEntryMode.COMPLETED_SWING && onExitDateChange != null) {
                        OutlinedButton(
                            onClick = { showExitDatePicker = true },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = "Exit: ${DateUtils.formatDate(exitTimestamp)}",
                                fontSize = 12.sp
                            )
                        }
                    }
                }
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
                    priceText = TradeQuantityMath.formatPrice(h.currentPrice)
                }
                TradeQuantityMath.computeQtyFromTotalAndPrice(amountText, h.currentPrice)
                    ?.let { quantityText = it }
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

    if (showEntryDatePicker && onEntryDateChange != null) {
        val entryPickerState = rememberDatePickerState(
            initialSelectedDateMillis = DateUtils.localMillisToUtcPickerMillis(entryTimestamp)
        )
        MoneyManagerDatePickerDialog(
            state = entryPickerState,
            onDismissRequest = { showEntryDatePicker = false },
            onConfirm = { millis ->
                millis?.let { onEntryDateChange(DateUtils.utcPickerMillisToLocalStartOfDay(it)) }
                showEntryDatePicker = false
            }
        )
    }

    if (showExitDatePicker && onExitDateChange != null) {
        val exitPickerState = rememberDatePickerState(
            initialSelectedDateMillis = DateUtils.localMillisToUtcPickerMillis(exitTimestamp)
        )
        MoneyManagerDatePickerDialog(
            state = exitPickerState,
            onDismissRequest = { showExitDatePicker = false },
            onConfirm = { millis ->
                millis?.let { onExitDateChange(DateUtils.utcPickerMillisToLocalStartOfDay(it)) }
                showExitDatePicker = false
            }
        )
    }
}

private data class TradeFormBaseline(
    val mode: TradeEntryMode,
    val symbol: String,
    val companyName: String,
    val assetType: String,
    val selectedSinkingFundAssetId: Long?,
    val quantityText: String,
    val priceText: String,
    val exitPriceText: String,
    val notes: String,
    val brokerId: Long?,
    val entryTs: Long,
    val exitTs: Long,
    val brokerage: String,
    val stt: String,
    val stampDuty: String,
    val exchange: String,
    val gst: String,
    val dpCharges: String
)
