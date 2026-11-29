package com.fidluc.moneymanager.feature.investments

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Button
import androidx.compose.material3.DividerDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import com.fidluc.moneymanager.core.ui.components.MoneyManagerTextField
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.core.utils.TradingChargesCalculator
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.AssetHoldingEntity
import com.fidluc.moneymanager.data.database.model.AggregatedHolding
import com.fidluc.moneymanager.data.database.model.IntentTag
import com.fidluc.moneymanager.data.database.model.TradeType
import com.fidluc.moneymanager.feature.investments.components.TradeEntryMode
import com.fidluc.moneymanager.ui.theme.financialColors
import java.util.Locale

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
    var holdingsDropdownExpanded by remember { mutableStateOf(false) }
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

    val qty = quantityText.toDoubleOrNull() ?: 0.0
    val entryPrice = priceText.toDoubleOrNull() ?: 0.0
    val exitPrice = exitPriceText.toDoubleOrNull() ?: 0.0

    // Auto-calculated charges state
    var showChargesBreakdown by remember { mutableStateOf(false) }
    var customBrokerageText by remember { mutableStateOf("") }
    var customSttText by remember { mutableStateOf("") }
    var customStampDutyText by remember { mutableStateOf("") }
    var customExchangeText by remember { mutableStateOf("") }
    var customGstText by remember { mutableStateOf("") }
    var customDpChargesText by remember { mutableStateOf("") }

    // Live auto calculator for fees
    LaunchedEffect(mode, qty, entryPrice, exitPrice) {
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

    val finalBrokerage = customBrokerageText.toDoubleOrNull() ?: 0.0
    val finalStt = customSttText.toDoubleOrNull() ?: 0.0
    val finalStampDuty = customStampDutyText.toDoubleOrNull() ?: 0.0
    val finalExchange = customExchangeText.toDoubleOrNull() ?: 0.0
    val finalGst = customGstText.toDoubleOrNull() ?: 0.0
    val finalDpCharges = customDpChargesText.toDoubleOrNull() ?: 0.0
    val finalTotalCharges =
        finalBrokerage + finalStt + finalStampDuty + finalExchange + finalGst + finalDpCharges

    AppScreenContainer(
        topBar = {
            EditorTopBar(
                title = when (mode) {
                    TradeEntryMode.BUY_HOLDING -> "Record Buy Trade"
                    TradeEntryMode.SELL_HOLDING -> "Record Sell Execution"
                    TradeEntryMode.OPEN_SWING -> "Open Swing Position"
                    TradeEntryMode.COMPLETED_SWING -> "Journal Closed Swing"
                },
                onDismiss = onNavigateBack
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
                    ExposedDropdownMenuBox(
                        expanded = holdingsDropdownExpanded,
                        onExpandedChange = { holdingsDropdownExpanded = it }
                    ) {
                        val holdingLabel = selectedHolding?.let { "${it.symbol} - ${it.name}" }
                            ?: "Select an Existing Holding"
                        OutlinedTextField(
                            value = holdingLabel,
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Holding to Top-Up / Transact") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = holdingsDropdownExpanded) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .menuAnchor(
                                    type = ExposedDropdownMenuAnchorType.PrimaryNotEditable,
                                    enabled = true
                                ),
                            shape = RoundedCornerShape(12.dp)
                        )
                        ExposedDropdownMenu(
                            expanded = holdingsDropdownExpanded,
                            onDismissRequest = { holdingsDropdownExpanded = false }
                        ) {
                            existingHoldings.forEach { h ->
                                DropdownMenuItem(
                                    text = {
                                        Column {
                                            Text(
                                                text = "${h.symbol} - ${h.name}",
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = "LTP: ${formatter.format(h.currentPrice)} • Avg: ${
                                                    formatter.format(
                                                        h.weightedAveragePrice
                                                    )
                                                }",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    },
                                    onClick = {
                                        selectedHolding = h
                                        symbol = h.symbol
                                        companyName = h.name
                                        assetType = h.assetType
                                        if (h.currentPrice > 0.0) {
                                            priceText =
                                                String.format(Locale.US, "%.2f", h.currentPrice)
                                        }
                                        val amt = amountText.toDoubleOrNull() ?: 0.0
                                        if (amt > 0.0 && h.currentPrice > 0.0) {
                                            val calculatedQty = amt / h.currentPrice
                                            quantityText =
                                                if (calculatedQty % 1.0 == 0.0) calculatedQty.toLong()
                                                    .toString()
                                                else String.format(Locale.US, "%.4f", calculatedQty)
                                                    .trimEnd('0').trimEnd('.')
                                        }
                                        holdingsDropdownExpanded = false
                                    }
                                )
                            }
                        }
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
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showChargesBreakdown = !showChargesBreakdown }
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f, fill = false)) {
                            Text(
                                text = "Auto-Calculated Taxes & Fees",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Standard friction: STT, Stamp Duty, GST",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = formatter.format(finalTotalCharges),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = finColors.expense,
                                maxLines = 1
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Icon(
                                imageVector = if (showChargesBreakdown) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    AnimatedVisibility(visible = showChargesBreakdown) {
                        Column(
                            modifier = Modifier.padding(top = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            HorizontalDivider(color = DividerDefaults.color.copy(alpha = 0.5f))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                MoneyManagerTextField(
                                    value = customBrokerageText,
                                    onValueChange = { customBrokerageText = it },
                                    label = "Brokerage",
                                    placeholder = "0.00",
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                MoneyManagerTextField(
                                    value = customSttText,
                                    onValueChange = { customSttText = it },
                                    label = "STT",
                                    placeholder = "0.00",
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                MoneyManagerTextField(
                                    value = customStampDutyText,
                                    onValueChange = { customStampDutyText = it },
                                    label = "Stamp Duty",
                                    placeholder = "0.00",
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                MoneyManagerTextField(
                                    value = customExchangeText,
                                    onValueChange = { customExchangeText = it },
                                    label = "Exchange + SEBI",
                                    placeholder = "0.00",
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                MoneyManagerTextField(
                                    value = customGstText,
                                    onValueChange = { customGstText = it },
                                    label = "GST (18%)",
                                    placeholder = "0.00",
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                MoneyManagerTextField(
                                    value = customDpChargesText,
                                    onValueChange = { customDpChargesText = it },
                                    label = "DP Charges",
                                    placeholder = "0.00",
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }

            // 9. Sinking Fund Earmarking Section
            if (physicalAssets.isNotEmpty() && (mode == TradeEntryMode.BUY_HOLDING || mode == TradeEntryMode.OPEN_SWING)) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = "Earmark for Sinking Fund Replacement (Optional)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Link this investment to fund replacement of a capitalized asset",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = selectedSinkingFundAssetId == null,
                                onClick = { selectedSinkingFundAssetId = null },
                                label = {
                                    Text(
                                        text = "None (General)",
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            )
                            physicalAssets.forEach { asset ->
                                FilterChip(
                                    selected = selectedSinkingFundAssetId == asset.id,
                                    onClick = { selectedSinkingFundAssetId = asset.id },
                                    label = {
                                        Text(
                                            text = "${asset.assetName} (Sinking Fund)",
                                            fontSize = 11.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                )
                            }
                        }
                    }
                }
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
                    text = when (mode) {
                        TradeEntryMode.BUY_HOLDING -> "Record Buy Execution"
                        TradeEntryMode.SELL_HOLDING -> "Record Sell Execution"
                        TradeEntryMode.OPEN_SWING -> "Open Swing Trade"
                        TradeEntryMode.COMPLETED_SWING -> "Log Closed Swing"
                    },
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                )
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}
