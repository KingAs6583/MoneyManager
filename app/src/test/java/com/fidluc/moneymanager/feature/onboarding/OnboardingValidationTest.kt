package com.fidluc.moneymanager.feature.onboarding

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OnboardingValidationTest {

    @Test
    fun parseOptionalOpeningBalance_blankOrWhitespace_returnsZero() {
        assertEquals(0.0, parseOptionalOpeningBalance("")!!, 0.0)
        assertEquals(0.0, parseOptionalOpeningBalance("   ")!!, 0.0)
        assertEquals(0.0, parseOptionalOpeningBalance("\t\n")!!, 0.0)
    }

    @Test
    fun parseOptionalOpeningBalance_validNumbers_returnsParsedValue() {
        assertEquals(0.0, parseOptionalOpeningBalance("0")!!, 0.0)
        assertEquals(0.0, parseOptionalOpeningBalance("0.00")!!, 0.0)
        assertEquals(0.0, parseOptionalOpeningBalance("-0.0")!!, 0.0)
        assertEquals(0.0.toBits(), parseOptionalOpeningBalance("-0.0")!!.toBits())
        assertEquals(0.5, parseOptionalOpeningBalance(".5")!!, 0.0)
        assertEquals(50.0, parseOptionalOpeningBalance("50.")!!, 0.0)
        assertEquals(500.0, parseOptionalOpeningBalance("00500")!!, 0.0)
        assertEquals(50_000.0, parseOptionalOpeningBalance("50000")!!, 0.0)
        assertEquals(5_000.50, parseOptionalOpeningBalance("5000.50")!!, 0.0)
        assertEquals(5_000.0, parseOptionalOpeningBalance("+5000")!!, 0.0)
        assertEquals(999_999_999.99, parseOptionalOpeningBalance("999999999.99")!!, 0.01)
    }

    @Test
    fun parseOptionalOpeningBalance_commasUnderscoresAndSpaces_returnsParsedValue() {
        assertEquals(50_000.0, parseOptionalOpeningBalance("50,000")!!, 0.0)
        assertEquals(123_456.75, parseOptionalOpeningBalance("1,23,456.75")!!, 0.0)
        assertEquals(25_000.0, parseOptionalOpeningBalance(" 25,000 ")!!, 0.0)
        assertEquals(10_000.0, parseOptionalOpeningBalance("10_000")!!, 0.0)
    }

    @Test
    fun parseOptionalOpeningBalance_negativeValues_returnsNull() {
        assertNull(parseOptionalOpeningBalance("-1"))
        assertNull(parseOptionalOpeningBalance("-0.01"))
        assertNull(parseOptionalOpeningBalance("-50,000"))
    }

    @Test
    fun parseOptionalOpeningBalance_nonFiniteOrGarbage_returnsNull() {
        assertNull(parseOptionalOpeningBalance("NaN"))
        assertNull(parseOptionalOpeningBalance("Infinity"))
        assertNull(parseOptionalOpeningBalance("-Infinity"))
        assertNull(parseOptionalOpeningBalance("abc"))
        assertNull(parseOptionalOpeningBalance("12.3.4"))
        assertNull(parseOptionalOpeningBalance("₹5000"))
        assertNull(parseOptionalOpeningBalance("$5000"))
    }
}
