package com.fidluc.moneymanager.feature.investments.trading

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TradeQuantityMathTest {

    @Test
    fun computeTotalFromInputs_handlesGroupedCommasAndRejectsInvalid() {
        assertEquals("35005.00", TradeQuantityMath.computeTotalFromInputs("10", "3,500.50"))
        assertEquals("100000.00", TradeQuantityMath.computeTotalFromInputs("1,000", "100"))
        assertNull(TradeQuantityMath.computeTotalFromInputs("0", "100"))
        assertNull(TradeQuantityMath.computeTotalFromInputs("-5", "100"))
        assertNull(TradeQuantityMath.computeTotalFromInputs("abc", "100"))
        assertNull(TradeQuantityMath.computeTotalFromInputs("10", "NaN"))
    }

    @Test
    fun computeQtyFromTotalAndPrice_trimsTrailingZeroesAndHandlesWholeNumbers() {
        assertEquals("10", TradeQuantityMath.computeQtyFromTotalAndPrice("1,000", "100"))
        assertEquals("2.5", TradeQuantityMath.computeQtyFromTotalAndPrice("250", "100"))
        assertEquals("0.3333", TradeQuantityMath.computeQtyFromTotalAndPrice("100", "300"))
        assertEquals("4", TradeQuantityMath.computeQtyFromTotalAndPrice("10,000", 2500.0))
        assertNull(TradeQuantityMath.computeQtyFromTotalAndPrice("1000", "0"))
        assertNull(TradeQuantityMath.computeQtyFromTotalAndPrice("1000", Double.POSITIVE_INFINITY))
    }

    @Test
    fun computePriceFromTotalAndQty_formatsTwoDecimalsAndRejectsNonFinite() {
        assertEquals("3500.00", TradeQuantityMath.computePriceFromTotalAndQty("35,000", "10"))
        assertNull(TradeQuantityMath.computePriceFromTotalAndQty("1000", "0"))
        assertNull(TradeQuantityMath.computePriceFromTotalAndQty("Infinity", "10"))
    }

    @Test
    fun formatters_guardNonPositiveAndNonFiniteValues() {
        assertEquals("", TradeQuantityMath.formatTotal(Double.NaN, 100.0))
        assertEquals("", TradeQuantityMath.formatPrice(0.0))
        assertEquals("", TradeQuantityMath.formatQuantity(-2.0))
        assertEquals("15", TradeQuantityMath.formatQuantity(15.0))
        assertEquals("1.25", TradeQuantityMath.formatQuantity(1.2500))
    }
}
