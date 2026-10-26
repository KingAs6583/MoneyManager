package com.fidluc.moneymanager.feature.investments.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.core.utils.TradingChargesCalculator
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.model.IntentTag
import com.fidluc.moneymanager.data.database.model.TradeType
import com.fidluc.moneymanager.ui.theme.financialColors

enum class TradeEntryMode {
    BUY_HOLDING,
    SELL_HOLDING,
    OPEN_SWING,
    COMPLETED_SWING
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecordTradeSheet(
    brokerAccounts: List<AccountEntity>,
    initialBrokerId: Long? = null,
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
        notes: String
    ) -> Unit
) {
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var mode by remember { mutableStateOf(TradeEntryMode.BUY_HOLDING) }
    var selectedBrokerId by remember {
        mutableStateOf(
            initialBrokerId ?: brokerAccounts.firstOrNull()?.id ?: 0L
        )
    }
    var brokerDropdownExpanded by remember { mutableStateOf(false) }

    var symbol by remember { mutableStateOf("") }
    var companyName by remember { mutableStateOf("") }
    var assetType by remember { mutableStateOf("EQUITY") }
    var quantityText by remember { mutableStateOf("") }
    var priceText by remember { mutableStateOf("") }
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
        customBrokerageText = "${breakdown.brokerageFee}"
        customSttText = "${breakdown.stt}"
        customStampDutyText = "${breakdown.stampDuty}"
        customExchangeText = "${breakdown.exchangeTurnoverFee + breakdown.sebiFee}"
        customGstText = "${breakdown.gst}"
        customDpChargesText = "${breakdown.dpCharges}"
    }

    val finalBrokerage = customBrokerageText.toDoubleOrNull() ?: 0.0
    val finalStt = customSttText.toDoubleOrNull() ?: 0.0
    val finalStampDuty = customStampDutyText.toDoubleOrNull() ?: 0.0
    val finalExchange = customExchangeText.toDoubleOrNull() ?: 0.0
    val finalGst = customGstText.toDoubleOrNull() ?: 0.0
    val finalDpCharges = customDpChargesText.toDoubleOrNull() ?: 0.0
    val finalTotalCharges =
        finalBrokerage + finalStt + finalStampDuty + finalExchange + finalGst + finalDpCharges

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 6.dp)
                .verticalScroll(rememberScrollState())
        ) {
            Text(
                text = "Record Trade / Position",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(12.dp))

            // Mode Selector Chips
            Row(
                modifier = Modifier.fillMaxWidth(),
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

            Spacer(modifier = Modifier.height(14.dp))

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

            // Symbol & Name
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

            // Quantity & Entry Price
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = quantityText,
                    onValueChange = { quantityText = it },
                    label = { Text("Quantity") },
                    placeholder = { Text("e.g. 50") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp)
                )
                OutlinedTextField(
                    value = priceText,
                    onValueChange = { priceText = it },
                    label = { Text(if (mode == TradeEntryMode.SELL_HOLDING) "Sell Price" else "Entry / Buy Price") },
                    placeholder = { Text("e.g. 950.00") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp)
                )
            }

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
                        Column {
                            Text(
                                text = "Auto-Calculated Taxes & Fees",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Zerodha Standard: STT, Stamp Duty, GST",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = formatter.format(finalTotalCharges),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = finColors.expense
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
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = customBrokerageText,
                                    onValueChange = { customBrokerageText = it },
                                    label = { Text("Brokerage", fontSize = 10.sp) },
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(8.dp)
                                )
                                OutlinedTextField(
                                    value = customSttText,
                                    onValueChange = { customSttText = it },
                                    label = { Text("STT", fontSize = 10.sp) },
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(8.dp)
                                )
                                OutlinedTextField(
                                    value = customStampDutyText,
                                    onValueChange = { customStampDutyText = it },
                                    label = { Text("Stamp", fontSize = 10.sp) },
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(8.dp)
                                )
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = customExchangeText,
                                    onValueChange = { customExchangeText = it },
                                    label = { Text("Exch+SEBI", fontSize = 10.sp) },
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(8.dp)
                                )
                                OutlinedTextField(
                                    value = customGstText,
                                    onValueChange = { customGstText = it },
                                    label = { Text("GST 18%", fontSize = 10.sp) },
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(8.dp)
                                )
                                OutlinedTextField(
                                    value = customDpChargesText,
                                    onValueChange = { customDpChargesText = it },
                                    label = { Text("DP Charge", fontSize = 10.sp) },
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(8.dp)
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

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
                            notes.trim()
                        )
                        onDismiss()
                    }
                },
                enabled = selectedBrokerId > 0L && symbol.isNotBlank() && qty > 0.0 && entryPrice > 0.0,
                colors = ButtonDefaults.buttonColors(containerColor = finColors.income),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
            ) {
                Text(
                    text = when (mode) {
                        TradeEntryMode.BUY_HOLDING -> "Execute Buy Holding"
                        TradeEntryMode.SELL_HOLDING -> "Execute Sell Holding"
                        TradeEntryMode.OPEN_SWING -> "Log Open Swing Trade"
                        TradeEntryMode.COMPLETED_SWING -> "Save Completed Swing Trade"
                    },
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}
