package com.fidluc.moneymanager.core.utils

import com.fidluc.moneymanager.data.database.model.IntentTag
import com.fidluc.moneymanager.data.database.model.TradeType

/**
 * Standardized regulatory & brokerage charges calculator (standard flat-fee brokerage model).
 * Enforces exact penny rounding for STT, Stamp Duty, Exchange Charges, SEBI fees, and GST.
 */
object TradingChargesCalculator {

    data class ChargesBreakdown(
        val turnover: Double,
        val brokerageFee: Double,
        val stt: Double,
        val stampDuty: Double,
        val exchangeTurnoverFee: Double,
        val sebiFee: Double,
        val gst: Double,
        val dpCharges: Double,
        val totalCharges: Double
    )

    data class SwingPnlResult(
        val quantity: Double,
        val entryPrice: Double,
        val exitPrice: Double,
        val grossPnl: Double,
        val entryCharges: ChargesBreakdown,
        val exitCharges: ChargesBreakdown,
        val totalCharges: Double,
        val netPnl: Double,
        val returnPercentage: Double
    )

    /**
     * Calculates itemized regulatory and brokerage charges for an equity execution leg.
     */
    fun calculateLegCharges(
        quantity: Double,
        price: Double,
        tradeType: TradeType,
        intentTag: IntentTag = IntentTag.LONG_TERM,
        isCustomBrokerageZero: Boolean = (intentTag == IntentTag.LONG_TERM)
    ): ChargesBreakdown {
        if (!quantity.isFinite() || !price.isFinite() || quantity <= 0.0 || price <= 0.0) {
            return ChargesBreakdown(0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0)
        }

        val turnover = FinancialMathUtils.roundTo(quantity * price, 2)
        val isBuy = tradeType == TradeType.BUY
        val isTrading = intentTag == IntentTag.TRADING

        // 1. Brokerage
        val brokerage = if (isCustomBrokerageZero && !isTrading) {
            0.0 // Free delivery (standard flat-fee model)
        } else {
            // Flat ₹20 or 0.03%, whichever is lower
            FinancialMathUtils.roundTo(minOf(20.0, turnover * 0.0003), 2)
        }

        // 2. STT (Securities Transaction Tax)
        val stt = when {
            !isTrading -> FinancialMathUtils.roundTo(
                turnover * 0.001,
                2
            ) // 0.1% on delivery Buy & Sell
            !isBuy -> FinancialMathUtils.roundTo(
                turnover * 0.00025,
                2
            ) // 0.025% on intraday/trading Sell only
            else -> 0.0 // No STT on intraday/trading Buy
        }

        // 3. Stamp Duty (Buy orders only)
        val stampDuty = if (isBuy) {
            if (!isTrading) {
                FinancialMathUtils.roundTo(turnover * 0.00015, 2) // 0.015% Delivery Buy
            } else {
                FinancialMathUtils.roundTo(turnover * 0.00003, 2) // 0.003% Trading Buy
            }
        } else 0.0

        // 4. Exchange Turnover Charges (NSE: 0.00297%)
        val exchangeTurnoverFee = FinancialMathUtils.roundTo(turnover * 0.0000297, 2)

        // 5. SEBI Turnover Fee (₹10 / Crore = 0.0001%)
        val sebiFee = FinancialMathUtils.roundTo(turnover * 0.000001, 2)

        // 6. GST (18% on Brokerage + Exchange + SEBI fees)
        val gstTaxableAmount = brokerage + exchangeTurnoverFee + sebiFee
        val gst = FinancialMathUtils.roundTo(gstTaxableAmount * 0.18, 2)

        // 7. DP Charges (₹13.50 + 18% GST = ₹15.93 on delivery sales only)
        val dpCharges = if (!isTrading && !isBuy) 15.93 else 0.0

        val totalCharges = FinancialMathUtils.roundTo(
            brokerage + stt + stampDuty + exchangeTurnoverFee + sebiFee + gst + dpCharges,
            2
        )

        return ChargesBreakdown(
            turnover = turnover,
            brokerageFee = brokerage,
            stt = stt,
            stampDuty = stampDuty,
            exchangeTurnoverFee = exchangeTurnoverFee,
            sebiFee = sebiFee,
            gst = gst,
            dpCharges = dpCharges,
            totalCharges = totalCharges
        )
    }

    /**
     * Calculates complete round-trip P&L for a swing trade, deducting both entry and exit statutory fees.
     */
    fun calculateSwingRoundTrip(
        quantity: Double,
        entryPrice: Double,
        exitPrice: Double
    ): SwingPnlResult {
        if (!quantity.isFinite() || !entryPrice.isFinite() || !exitPrice.isFinite() ||
            quantity <= 0.0 || entryPrice <= 0.0 || exitPrice <= 0.0
        ) {
            val zeroCharges = ChargesBreakdown(0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0)
            return SwingPnlResult(0.0, 0.0, 0.0, 0.0, zeroCharges, zeroCharges, 0.0, 0.0, 0.0)
        }
        val entryCharges =
            calculateLegCharges(quantity, entryPrice, TradeType.BUY, IntentTag.TRADING)
        val exitCharges =
            calculateLegCharges(quantity, exitPrice, TradeType.SELL, IntentTag.TRADING)
        val totalCharges =
            FinancialMathUtils.roundTo(entryCharges.totalCharges + exitCharges.totalCharges, 2)

        val grossPnl = FinancialMathUtils.roundTo((exitPrice - entryPrice) * quantity, 2)
        val netPnl = FinancialMathUtils.roundTo(grossPnl - totalCharges, 2)
        val totalOutlay = (quantity * entryPrice) + entryCharges.totalCharges
        val returnPercentage = if (totalOutlay > 0.0) {
            FinancialMathUtils.roundTo((netPnl / totalOutlay) * 100.0, 2)
        } else 0.0

        return SwingPnlResult(
            quantity = quantity,
            entryPrice = entryPrice,
            exitPrice = exitPrice,
            grossPnl = grossPnl,
            entryCharges = entryCharges,
            exitCharges = exitCharges,
            totalCharges = totalCharges,
            netPnl = netPnl,
            returnPercentage = returnPercentage
        )
    }
}
