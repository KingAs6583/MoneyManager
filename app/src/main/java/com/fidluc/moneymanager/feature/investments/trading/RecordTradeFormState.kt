package com.fidluc.moneymanager.feature.investments.trading

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.fidluc.moneymanager.core.ui.components.MoneyManagerTextField
import com.fidluc.moneymanager.core.ui.components.rememberCurrencyVisualTransformation
import com.fidluc.moneymanager.core.utils.FinancialMathUtils
import com.fidluc.moneymanager.core.utils.NumericInputGrouping
import com.fidluc.moneymanager.core.utils.TradingChargesCalculator
import com.fidluc.moneymanager.data.database.model.IntentTag
import com.fidluc.moneymanager.data.database.model.TradeType
import com.fidluc.moneymanager.feature.investments.trading.components.TradeEntryMode

internal data class ParsedTradeInputs(
    val qty: Double,
    val entryPrice: Double,
    val exitPrice: Double
)

internal data class ParsedTradeCharges(
    val brokerage: Double,
    val stt: Double,
    val stampDuty: Double,
    val exchange: Double,
    val gst: Double,
    val dpCharges: Double,
    val total: Double
) {
    val allValid: Boolean
        get() = brokerage.isFinite() && brokerage >= 0.0 &&
                stt.isFinite() && stt >= 0.0 &&
                stampDuty.isFinite() && stampDuty >= 0.0 &&
                exchange.isFinite() && exchange >= 0.0 &&
                gst.isFinite() && gst >= 0.0 &&
                dpCharges.isFinite() && dpCharges >= 0.0
}

internal fun parseTradeInputs(
    quantityText: String,
    priceText: String,
    exitPriceText: String
): ParsedTradeInputs = ParsedTradeInputs(
    qty = FinancialMathUtils.parseDecimalInput(quantityText) ?: 0.0,
    entryPrice = FinancialMathUtils.parseDecimalInput(priceText) ?: 0.0,
    exitPrice = FinancialMathUtils.parseDecimalInput(exitPriceText) ?: 0.0
)

internal fun parseOptionalFee(raw: String): Double =
    if (raw.isBlank()) 0.0 else FinancialMathUtils.parseDecimalInput(raw) ?: Double.NaN

internal fun parseTradeCharges(
    brokerageText: String,
    sttText: String,
    stampDutyText: String,
    exchangeText: String,
    gstText: String,
    dpChargesText: String
): ParsedTradeCharges {
    val brok = parseOptionalFee(brokerageText)
    val stt = parseOptionalFee(sttText)
    val stamp = parseOptionalFee(stampDutyText)
    val exch = parseOptionalFee(exchangeText)
    val gst = parseOptionalFee(gstText)
    val dp = parseOptionalFee(dpChargesText)
    return ParsedTradeCharges(
        brokerage = brok,
        stt = stt,
        stampDuty = stamp,
        exchange = exch,
        gst = gst,
        dpCharges = dp,
        total = brok + stt + stamp + exch + gst + dp
    )
}

internal fun calculateTradeChargesBreakdown(
    mode: TradeEntryMode,
    qty: Double,
    entryPrice: Double,
    exitPrice: Double
): TradingChargesCalculator.ChargesBreakdown = when (mode) {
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
        val roundTrip = TradingChargesCalculator.calculateSwingRoundTrip(qty, entryPrice, exitPrice)
        roundTrip.entryCharges.copy(
            brokerageFee = roundTrip.entryCharges.brokerageFee + roundTrip.exitCharges.brokerageFee,
            stt = roundTrip.entryCharges.stt + roundTrip.exitCharges.stt,
            exchangeTurnoverFee = roundTrip.entryCharges.exchangeTurnoverFee + roundTrip.exitCharges.exchangeTurnoverFee,
            sebiFee = roundTrip.entryCharges.sebiFee + roundTrip.exitCharges.sebiFee,
            gst = roundTrip.entryCharges.gst + roundTrip.exitCharges.gst,
            totalCharges = roundTrip.totalCharges
        )
    }
}

@Composable
internal fun RecordTradeQuantityAndAmountFields(
    mode: TradeEntryMode,
    currencySymbol: String,
    quantityText: String,
    onQuantityChange: (String) -> Unit,
    priceText: String,
    onPriceChange: (String) -> Unit,
    amountText: String,
    onAmountChange: (String) -> Unit,
    exitPriceText: String,
    onExitPriceChange: (String) -> Unit
) {
    val currencyVisualTransformation = rememberCurrencyVisualTransformation()

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        MoneyManagerTextField(
            value = quantityText,
            onValueChange = { newQty ->
                val clean = NumericInputGrouping.sanitizeDecimalInput(newQty, maxDecimals = 4)
                onQuantityChange(clean)
                TradeQuantityMath.computeTotalFromInputs(clean, priceText)?.let(onAmountChange)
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
                onPriceChange(clean)
                TradeQuantityMath.computeTotalFromInputs(quantityText, clean)?.let(onAmountChange)
            },
            label = if (mode == TradeEntryMode.SELL_HOLDING) "Sell Price per Share" else "Price per Share",
            placeholder = "e.g. 950.00",
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            visualTransformation = currencyVisualTransformation,
            singleLine = true,
            modifier = Modifier.weight(1.2f)
        )
    }

    MoneyManagerTextField(
        value = amountText,
        onValueChange = { newAmt ->
            val clean = NumericInputGrouping.sanitizeDecimalInput(newAmt, maxDecimals = 2)
            onAmountChange(clean)
            val newQty = TradeQuantityMath.computeQtyFromTotalAndPrice(clean, priceText)
            if (newQty != null) {
                onQuantityChange(newQty)
            } else {
                TradeQuantityMath.computePriceFromTotalAndQty(clean, quantityText)
                    ?.let(onPriceChange)
            }
        },
        label = "Total Amount ($currencySymbol)",
        placeholder = "e.g. 10,000",
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        visualTransformation = currencyVisualTransformation,
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )

    if (mode == TradeEntryMode.COMPLETED_SWING) {
        MoneyManagerTextField(
            value = exitPriceText,
            onValueChange = {
                onExitPriceChange(NumericInputGrouping.sanitizeDecimalInput(it, maxDecimals = 4))
            },
            label = "Exit / Selling Price per Share",
            placeholder = "e.g. 1,020.00",
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            visualTransformation = currencyVisualTransformation,
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
    }
}
