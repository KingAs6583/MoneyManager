package com.fidluc.moneymanager.core

import com.fidluc.moneymanager.core.ui.components.MathExpressionEvaluator
import com.fidluc.moneymanager.core.utils.FinancialMathUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.util.Locale

/**
 * Unit tests for FinancialMathUtils:
 * - Rounding math
 * - Currency formatting
 * - GST computation (Inclusive and Exclusive)
 * - Financial percentage additions and operator precedence
 */
class FinancialMathUtilsTest {

    @Test
    fun testRoundingMath() {
        assertEquals(10.55, FinancialMathUtils.roundTo(10.546, 2), 0.0001)
        assertEquals(10.54, FinancialMathUtils.roundTo(10.544, 2), 0.0001)
        assertEquals(10.5, FinancialMathUtils.roundTo(10.5, 2), 0.0001)
    }

    @Test
    fun testGstExclusiveAddition() {
        val result = FinancialMathUtils.calculateGstAddition(1000.0, 18.0)
        assertEquals(1000.0, result.baseAmount, 0.001)
        assertEquals(18.0, result.gstPercent, 0.001)
        assertEquals(180.0, result.gstAmount, 0.001)
        assertEquals(1180.0, result.totalAmount, 0.001)
    }

    @Test
    fun testGstInclusiveExtraction() {
        val result = FinancialMathUtils.extractInclusiveGst(1180.0, 18.0)
        assertEquals(1000.0, result.baseAmount, 0.001)
        assertEquals(180.0, result.gstAmount, 0.001)
        assertEquals(1180.0, result.totalAmount, 0.001)
    }

    @Test
    fun testExpressionEvaluation_basicMath() {
        val eval1 = MathExpressionEvaluator.evaluate("120 + 45 * 2")
        assertNotNull(eval1)
        assertEquals(210.0, eval1!!, 0.001)

        val eval2 = MathExpressionEvaluator.evaluate("100 - 40 / 2")
        assertNotNull(eval2)
        assertEquals(80.0, eval2!!, 0.001)

        val eval3 = MathExpressionEvaluator.evaluate("(100 - 40) / 2")
        assertNotNull(eval3)
        assertEquals(30.0, eval3!!, 0.001)
    }

    @Test
    fun testExpressionEvaluation_financialPercentage() {
        // 1000 + 18% should equal 1180.0
        val eval1 = MathExpressionEvaluator.evaluate("1000 + 18%")
        assertNotNull(eval1)
        assertEquals(1180.0, eval1!!, 0.001)

        // 500 - 10% should equal 450.0
        val eval2 = MathExpressionEvaluator.evaluate("500 - 10%")
        assertNotNull(eval2)
        assertEquals(450.0, eval2!!, 0.001)
    }

    @Test
    fun testExpressionEvaluation_invalidExpressions() {
        assertNull(MathExpressionEvaluator.evaluate(""))
        assertNull(MathExpressionEvaluator.evaluate("abc"))
        assertNull(MathExpressionEvaluator.evaluate("100 / 0"))
    }

    @Test
    fun formatEditableAmount_handlesWholeDecimalsRoundingAndNonFinite() {
        assertEquals("1000", FinancialMathUtils.formatEditableAmount(1000.0))
        assertEquals("1234.50", FinancialMathUtils.formatEditableAmount(1234.5))
        assertEquals("100", FinancialMathUtils.formatEditableAmount(99.999))
        assertEquals("0", FinancialMathUtils.formatEditableAmount(-0.0))
        assertEquals("0", FinancialMathUtils.formatEditableAmount(Double.NaN))
        assertEquals("0", FinancialMathUtils.formatEditableAmount(Double.POSITIVE_INFINITY))
    }

    @Test
    fun parseDecimalInput_handlesGroupingEuropeanAndInvalidInputs() {
        assertEquals(1500.0, FinancialMathUtils.parseDecimalInput("1,500")!!, 0.001)
        assertEquals(100000.5, FinancialMathUtils.parseDecimalInput("1,00,000.50")!!, 0.001)
        assertEquals(125000.0, FinancialMathUtils.parseDecimalInput("1,25,000.00")!!, 0.001)
        assertEquals(300.5, FinancialMathUtils.parseDecimalInput("300,50")!!, 0.001)
        assertEquals(1234.5, FinancialMathUtils.parseDecimalInput("1.234,50")!!, 0.001)
        assertEquals(1234.5, FinancialMathUtils.parseDecimalInput("+1.234,50")!!, 0.001)
        assertEquals(12.5, FinancialMathUtils.parseDecimalInput(" 12,5 ")!!, 0.001)
        assertNull(FinancialMathUtils.parseDecimalInput("1.2,3,4"))
        assertNull(FinancialMathUtils.parseDecimalInput("1.2.3,4"))
        assertNull(FinancialMathUtils.parseDecimalInput("12.50,"))
        assertNull(FinancialMathUtils.parseDecimalInput("1.234,567"))
        assertNull(FinancialMathUtils.parseDecimalInput(""))
        assertNull(FinancialMathUtils.parseDecimalInput("NaN"))
        assertNull(FinancialMathUtils.parseDecimalInput("Infinity"))
        assertNull(FinancialMathUtils.parseDecimalInput("-Infinity"))
        // Explicit localized separators (e.g. German format)
        assertEquals(
            "1.234,50",
            FinancialMathUtils.formatCurrency(1234.5, groupingSep = '.', decimalSep = ',')
        )
        assertNull(FinancialMathUtils.parseDecimalInput("abc"))
    }

    @Test
    fun requireFinitePositive_acceptsPositiveAndRejectsZeroNegativeOrNonFinite() {
        FinancialMathUtils.requireFinitePositive(0.01, "Quantity")
        val invalid =
            listOf(0.0, -0.0, -5.0, Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY)
        for (value in invalid) {
            try {
                FinancialMathUtils.requireFinitePositive(value, "Quantity")
                fail("Expected IllegalArgumentException for $value")
            } catch (e: IllegalArgumentException) {
                assertTrue(e.message?.contains("Quantity") == true)
                assertTrue(e.message?.contains("finite positive") == true)
            }
        }
    }

    @Test
    fun requireFiniteNonNegative_acceptsZeroAndPositiveAndRejectsNegativeOrNonFinite() {
        FinancialMathUtils.requireFiniteNonNegative(0.0, "Brokerage fee")
        FinancialMathUtils.requireFiniteNonNegative(20.0, "Brokerage fee")
        val invalid = listOf(-0.01, Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY)
        for (value in invalid) {
            try {
                FinancialMathUtils.requireFiniteNonNegative(value, "Brokerage fee")
                fail("Expected IllegalArgumentException for $value")
            } catch (e: IllegalArgumentException) {
                assertTrue(e.message?.contains("Brokerage fee") == true)
                assertTrue(e.message?.contains("finite and non-negative") == true)
            }
        }
    }

    @Test
    fun parseBoundedDecimal_enforcesBoundsAndFiniteChecks() {
        assertEquals(
            0.0,
            FinancialMathUtils.parseBoundedDecimal("0", min = 0.0, max = 100.0)!!,
            0.0001
        )
        assertEquals(
            100.0,
            FinancialMathUtils.parseBoundedDecimal("100", min = 0.0, max = 100.0)!!,
            0.0001
        )
        assertEquals(
            1250.5,
            FinancialMathUtils.parseBoundedDecimal("1,250.50", min = 0.0)!!,
            0.0001
        )
        assertNull(FinancialMathUtils.parseBoundedDecimal("", min = 0.0, max = 100.0))
        assertNull(FinancialMathUtils.parseBoundedDecimal("-0.01", min = 0.0, max = 100.0))
        assertNull(FinancialMathUtils.parseBoundedDecimal("100.01", min = 0.0, max = 100.0))
        assertNull(FinancialMathUtils.parseBoundedDecimal("NaN", min = 0.0, max = 100.0))
        assertNull(FinancialMathUtils.parseBoundedDecimal("Infinity", min = 0.0, max = 100.0))
    }

    @Test
    fun formatCurrency_updatesWhenFormatLocaleChanges() {
        val original = Locale.getDefault(Locale.Category.FORMAT)
        try {
            Locale.setDefault(Locale.Category.FORMAT, Locale.US)
            assertEquals("1,234.56", FinancialMathUtils.formatCurrency(1234.56))

            Locale.setDefault(Locale.Category.FORMAT, Locale.GERMANY)
            assertEquals("1.234,56", FinancialMathUtils.formatCurrency(1234.56))
        } finally {
            Locale.setDefault(Locale.Category.FORMAT, original)
        }
    }

    @Test
    fun formatEditableRate_preservesSmallCryptoPrecisionAt8Decimals() {
        assertEquals("0.00005", FinancialMathUtils.formatEditableRate(0.00005, 8))
    }

    @Test
    fun parseDecimalInput_europeanCurrencyAffixes_parsesCorrectly() {
        assertEquals(1234.5, FinancialMathUtils.parseDecimalInput("€1.234,50")!!, 0.0001)
        assertEquals(-1234.5, FinancialMathUtils.parseDecimalInput("-€1.234,50")!!, 0.0001)
        assertEquals(1234.5, FinancialMathUtils.parseDecimalInput("1.234,50 EUR")!!, 0.0001)
    }
}
