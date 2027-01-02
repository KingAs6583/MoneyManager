package com.fidluc.moneymanager.core

import com.fidluc.moneymanager.core.utils.TradingChargesCalculator
import com.fidluc.moneymanager.data.database.model.IntentTag
import com.fidluc.moneymanager.data.database.model.TradeType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TradingChargesCalculatorTest {

    @Test
    fun testDeliveryBuyCharges() {
        // Buy 100 shares @ 1000 = 1,00,000 turnover
        val charges = TradingChargesCalculator.calculateLegCharges(
            quantity = 100.0,
            price = 1000.0,
            tradeType = TradeType.BUY,
            intentTag = IntentTag.LONG_TERM
        )

        assertEquals(100000.0, charges.turnover, 0.01)
        assertEquals(0.0, charges.brokerageFee, 0.01) // Zerodha free delivery
        assertEquals(100.0, charges.stt, 0.01) // 0.1% of 100,000
        assertEquals(15.0, charges.stampDuty, 0.01) // 0.015% of 100,000
        assertEquals(2.97, charges.exchangeTurnoverFee, 0.01) // 0.00297%
        assertTrue(charges.totalCharges > 118.0)
    }

    @Test
    fun testDeliverySellCharges() {
        // Sell 100 shares @ 1200 = 1,20,000 turnover
        val charges = TradingChargesCalculator.calculateLegCharges(
            quantity = 100.0,
            price = 1200.0,
            tradeType = TradeType.SELL,
            intentTag = IntentTag.LONG_TERM
        )

        assertEquals(120000.0, charges.turnover, 0.01)
        assertEquals(0.0, charges.brokerageFee, 0.01)
        assertEquals(120.0, charges.stt, 0.01) // 0.1% of 120,000
        assertEquals(0.0, charges.stampDuty, 0.01) // No stamp duty on sell
        assertEquals(15.93, charges.dpCharges, 0.01) // DP charge on delivery sell
    }

    @Test
    fun testSwingRoundTripCalculation() {
        // Buy 25 shares @ 2800 = 70,000. Sell @ 2920 = 73,000.
        // Gross Gain = 25 * 120 = 3,000
        val roundTrip = TradingChargesCalculator.calculateSwingRoundTrip(
            quantity = 25.0,
            entryPrice = 2800.0,
            exitPrice = 2920.0
        )

        assertEquals(3000.0, roundTrip.grossPnl, 0.01)
        assertTrue(roundTrip.totalCharges > 50.0 && roundTrip.totalCharges < 120.0)
        assertEquals(3000.0 - roundTrip.totalCharges, roundTrip.netPnl, 0.01)
        assertTrue(roundTrip.returnPercentage > 3.5 && roundTrip.returnPercentage < 4.5)
    }

    @Test
    fun testNonFiniteInputsReturnZeroCharges() {
        val leg = TradingChargesCalculator.calculateLegCharges(Double.NaN, 100.0, TradeType.BUY)
        assertEquals(0.0, leg.totalCharges, 0.0)

        val roundTrip =
            TradingChargesCalculator.calculateSwingRoundTrip(10.0, Double.POSITIVE_INFINITY, 100.0)
        assertEquals(0.0, roundTrip.totalCharges, 0.0)
        assertEquals(0.0, roundTrip.grossPnl, 0.0)
    }
}
