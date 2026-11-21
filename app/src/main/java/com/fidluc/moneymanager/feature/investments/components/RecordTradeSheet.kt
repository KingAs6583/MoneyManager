package com.fidluc.moneymanager.feature.investments.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.core.ui.components.MoneyManagerModalBottomSheet
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.core.utils.TradingChargesCalculator
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.AssetHoldingEntity
import com.fidluc.moneymanager.data.database.model.AggregatedHolding
import com.fidluc.moneymanager.data.database.model.IntentTag
import com.fidluc.moneymanager.data.database.model.TradeType
import com.fidluc.moneymanager.ui.theme.financialColors
import java.util.Locale

enum class TradeEntryMode {
    BUY_HOLDING,
    SELL_HOLDING,
    OPEN_SWING,
    COMPLETED_SWING
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecordTradeSheet(
    modifier: Modifier = Modifier,
    brokerAccounts: List<AccountEntity>,
    physicalAssets: List<AssetHoldingEntity> = emptyList(),
    existingHoldings: List<AggregatedHolding> = emptyList(),
    initialBrokerId: Long? = null,
    initialSymbol: String = "",
    initialCompanyName: String = "",
    initialAssetType: String = "EQUITY",
    initialPrice: Double? = null,
    initialSinkingFundAssetId: Long? = null,
    onDismiss: () -> Unit,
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
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var mode by remember { mutableStateOf(TradeEntryMode.BUY_HOLDING) }
    var isNewScripMode by remember(initialSymbol, existingHoldings) {
        mutableStateOf(existingHoldings.isEmpty() || (initialSymbol.isNotBlank() && existingHoldings.none {
            it.symbol.equals(
                initialSymbol,
                ignoreCase = true
            )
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

    // Auto-calculated charges
    var showChargesBreakdown by remember { mutableStateOf(false) }
    var customBrokerageText by remember { mutableStateOf("") }
    var customSttText by remember { mutableStateOf("") }
    var customStampDutyText by remember { mutableStateOf("") }
    var customExchangeText by remember { mutableStateOf("") }
    var customGstText by remember { mutableStateOf("") }
    var customDpChargesText by remember { mutableStateOf("") }

    // Live auto calculator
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

    MoneyManagerModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 6.dp)
                .imePadding()
                .verticalScroll(rememberScrollState())
        ) {
            Text(
                text = "Record Trade / Position",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(12.dp))

            // Mode Selector Chips (Horizontally Scrollable to prevent clipping)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = mode == TradeEntryMode.BUY_HOLDING,
                    onClick = { mode = TradeEntryMode.BUY_HOLDING },
                    label = { Text("Buy Holding", fontSize = 11.sp) }
                )
                FilterChip(
                    selected = mode == TradeEntryMode.SELL_HOLDING,
                    onClick = { mode = TradeEntryMode.SELL_HOLDING },
                    label = { Text("Sell Holding", fontSize = 11.sp) }
                )
                FilterChip(
                    selected = mode == TradeEntryMode.OPEN_SWING,
                    onClick = { mode = TradeEntryMode.OPEN_SWING },
                    label = { Text("Open Swing", fontSize = 11.sp) }
                )
                FilterChip(
                    selected = mode == TradeEntryMode.COMPLETED_SWING,
                    onClick = { mode = TradeEntryMode.COMPLETED_SWING },
                    label = { Text("Past Swing", fontSize = 11.sp) }
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Asset Class Selector Chips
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

            Spacer(modifier = Modifier.height(14.dp))

            if (existingHoldings.isNotEmpty()) {
                // Toggle: Existing Holding vs New Scrip
                Row(
                    modifier = Modifier.fillMaxWidth(),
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
                        },
                        modifier = Modifier.weight(1f)
                    )
                    FilterChip(
                        selected = isNewScripMode,
                        onClick = { isNewScripMode = true },
                        label = { Text("New Scrip", fontSize = 11.sp) },
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                if (!isNewScripMode) {
                    // Dropdown to pick existing holding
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
                            label = { Text("Holding to Top-Up / Buy More") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = holdingsDropdownExpanded) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .menuAnchor(
                                    type = ExposedDropdownMenuAnchorType.PrimaryNotEditable,
                                    enabled = true
                                ),
                            shape = RoundedCornerShape(10.dp)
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
                    Spacer(modifier = Modifier.height(12.dp))
                }
            }

            // Broker Account Picker
            val selectedAccount = brokerAccounts.find { it.id == selectedBrokerId }
            ExposedDropdownMenuBox(
                expanded = brokerDropdownExpanded,
                onExpandedChange = { brokerDropdownExpanded = it }
            ) {
                OutlinedTextField(
                    value = selectedAccount?.name ?: "Select Demat Account",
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
                    shape = RoundedCornerShape(10.dp)
                )
                ExposedDropdownMenu(
                    expanded = brokerDropdownExpanded,
                    onDismissRequest = { brokerDropdownExpanded = false }
                ) {
                    brokerAccounts.forEach { acc ->
                        DropdownMenuItem(
                            text = { Text(acc.name) },
                            onClick = {
                                selectedBrokerId = acc.id
                                brokerDropdownExpanded = false
                            }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Symbol & Name (Shown only in New Scrip mode or if holding is not picked)
            if (isNewScripMode || selectedHolding == null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = symbol,
                        onValueChange = { symbol = it.uppercase() },
                        label = { Text("Symbol / Ticker") },
                        placeholder = { Text("e.g. TATAMOTORS") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp)
                    )
                    OutlinedTextField(
                        value = companyName,
                        onValueChange = { companyName = it },
                        label = { Text("Company Name") },
                        placeholder = { Text("e.g. Tata Motors Ltd") },
                        singleLine = true,
                        modifier = Modifier.weight(1.3f),
                        shape = RoundedCornerShape(10.dp)
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
            }

            // Quantity & Total Amount (Bidirectional)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = quantityText,
                    onValueChange = { newQty ->
                        quantityText = newQty
                        val q = newQty.toDoubleOrNull() ?: 0.0
                        val p = priceText.toDoubleOrNull() ?: 0.0
                        if (p > 0.0 && q > 0.0) {
                            amountText = String.format(Locale.US, "%.2f", q * p)
                        }
                    },
                    label = { Text("Quantity") },
                    placeholder = { Text("e.g. 50") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp)
                )
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { newAmt ->
                        amountText = newAmt
                        val amt = newAmt.toDoubleOrNull() ?: 0.0
                        val p = priceText.toDoubleOrNull() ?: 0.0
                        if (p > 0.0 && amt > 0.0) {
                            val calculatedQty = amt / p
                            quantityText =
                                if (calculatedQty % 1.0 == 0.0) calculatedQty.toLong().toString()
                                else String.format(Locale.US, "%.4f", calculatedQty).trimEnd('0')
                                    .trimEnd('.')
                        }
                    },
                    label = { Text("Total Amount") },
                    placeholder = { Text("e.g. 10000") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1.2f),
                    shape = RoundedCornerShape(10.dp)
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Entry Price
            OutlinedTextField(
                value = priceText,
                onValueChange = { newP ->
                    priceText = newP
                    val p = newP.toDoubleOrNull() ?: 0.0
                    val q = quantityText.toDoubleOrNull() ?: 0.0
                    if (p > 0.0 && q > 0.0) {
                        amountText = String.format(Locale.US, "%.2f", q * p)
                    }
                },
                label = { Text(if (mode == TradeEntryMode.SELL_HOLDING) "Sell Price" else "Price per Share") },
                placeholder = { Text("e.g. 950.00") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp)
            )

            if (mode == TradeEntryMode.COMPLETED_SWING) {
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(
                    value = exitPriceText,
                    onValueChange = { exitPriceText = it },
                    label = { Text("Exit / Selling Price per Share") },
                    placeholder = { Text("e.g. 1020.00") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp)
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Charges Summary Card (Expandable)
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
                                text = "Zerodha Standard: STT, Stamp Duty, GST",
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
                        Column(modifier = Modifier.padding(top = 12.dp)) {
                            HorizontalDivider(color = DividerDefaults.color.copy(alpha = 0.5f))
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedTextField(
                                    value = customBrokerageText,
                                    onValueChange = { customBrokerageText = it },
                                    label = { Text("Brokerage Fee", fontSize = 11.sp) },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    singleLine = true,
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(8.dp)
                                )
                                OutlinedTextField(
                                    value = customSttText,
                                    onValueChange = { customSttText = it },
                                    label = { Text("STT Charges", fontSize = 11.sp) },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    singleLine = true,
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(8.dp)
                                )
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedTextField(
                                    value = customStampDutyText,
                                    onValueChange = { customStampDutyText = it },
                                    label = { Text("Stamp Duty", fontSize = 11.sp) },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    singleLine = true,
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(8.dp)
                                )
                                OutlinedTextField(
                                    value = customExchangeText,
                                    onValueChange = { customExchangeText = it },
                                    label = { Text("Exch + SEBI Fee", fontSize = 11.sp) },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    singleLine = true,
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(8.dp)
                                )
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedTextField(
                                    value = customGstText,
                                    onValueChange = { customGstText = it },
                                    label = { Text("GST (18% on fees)", fontSize = 11.sp) },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    singleLine = true,
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(8.dp)
                                )
                                OutlinedTextField(
                                    value = customDpChargesText,
                                    onValueChange = { customDpChargesText = it },
                                    label = { Text("DP Charges", fontSize = 11.sp) },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    singleLine = true,
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(8.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Sinking Fund Earmarking Section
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
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Link this investment to fund replacement of a capitalized asset",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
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
                                label = { Text("None (General)", fontSize = 11.sp) }
                            )
                            physicalAssets.forEach { asset ->
                                FilterChip(
                                    selected = selectedSinkingFundAssetId == asset.id,
                                    onClick = { selectedSinkingFundAssetId = asset.id },
                                    label = {
                                        Text(
                                            "${asset.assetName} (Sinking Fund)",
                                            fontSize = 11.sp
                                        )
                                    }
                                )
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
            }

            if (physicalAssets.isNotEmpty() && mode == TradeEntryMode.SELL_HOLDING) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = "Selling Sinking Fund Reserve Shares? (Optional)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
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
                                label = { Text("General Holding", fontSize = 11.sp) }
                            )
                            physicalAssets.forEach { asset ->
                                FilterChip(
                                    selected = selectedSinkingFundAssetId == asset.id,
                                    onClick = { selectedSinkingFundAssetId = asset.id },
                                    label = { Text(asset.assetName, fontSize = 11.sp) }
                                )
                            }
                        }
                        if (selectedSinkingFundAssetId != null) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Notice: This holding is earmarked for asset replacement. Selling will reduce sinking fund reserve coverage.",
                                style = MaterialTheme.typography.bodySmall,
                                color = finColors.expense,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
            }

            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                label = { Text("Notes / Strategy (Optional)") },
                placeholder = { Text("e.g. 50-day EMA breakout") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp)
            )

            Spacer(modifier = Modifier.height(18.dp))

            Button(
                onClick = {
                    if (selectedBrokerId > 0L && symbol.isNotBlank() && qty > 0.0 && entryPrice > 0.0) {
                        onSaveTrade(
                            selectedBrokerId,
                            symbol.trim().uppercase(),
                            companyName.trim(),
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
                        onDismiss()
                    }
                },
                enabled = selectedBrokerId > 0L && symbol.isNotBlank() && qty > 0.0 && entryPrice > 0.0,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
            ) {
                Text(
                    text = when (mode) {
                        TradeEntryMode.BUY_HOLDING -> "Execute Buy"
                        TradeEntryMode.SELL_HOLDING -> "Execute Sell"
                        TradeEntryMode.OPEN_SWING -> "Log Open Swing"
                        TradeEntryMode.COMPLETED_SWING -> "Save Swing Trade"
                    },
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}
