package com.fidluc.moneymanager.core

import com.fidluc.moneymanager.core.ui.components.MathExpressionEvaluator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MathExpressionEvaluatorTest {

    @Test
    fun testBasicArithmetic() {
        assertEquals(150.0, MathExpressionEvaluator.evaluate("100 + 50")!!, 0.001)
        assertEquals(50.0, MathExpressionEvaluator.evaluate("100 - 50")!!, 0.001)
        assertEquals(5000.0, MathExpressionEvaluator.evaluate("100 × 50")!!, 0.001)
        assertEquals(2.0, MathExpressionEvaluator.evaluate("100 ÷ 50")!!, 0.001)
        assertEquals(200.0, MathExpressionEvaluator.evaluate("100 + 50 × 2")!!, 0.001)
    }

    @Test
    fun testFinancialPercentages() {
        // Financial addition: 1000 + 18% = 1180
        assertEquals(1180.0, MathExpressionEvaluator.evaluate("1000 + 18%")!!, 0.001)

        // Financial subtraction: 500 - 10% = 450
        assertEquals(450.0, MathExpressionEvaluator.evaluate("500 - 10%")!!, 0.001)

        // Financial multiplication: 1000 * 18% = 180
        assertEquals(180.0, MathExpressionEvaluator.evaluate("1000 × 18%")!!, 0.001)

        // Financial division: 1000 / 50% = 2000
        assertEquals(2000.0, MathExpressionEvaluator.evaluate("1000 ÷ 50%")!!, 0.001)

        // Standalone percentage: 18% = 0.18
        assertEquals(0.18, MathExpressionEvaluator.evaluate("18%")!!, 0.001)

        // Chained financial percentages: 100 + 10% = 110, then 110 + 5% = 115.5
        assertEquals(115.5, MathExpressionEvaluator.evaluate("100 + 10% + 5%")!!, 0.001)
    }

    @Test
    fun testBracketsAndCalculationStack() {
        assertEquals(300.0, MathExpressionEvaluator.evaluate("(100 + 50) × 2")!!, 0.001)
        assertEquals(165.0, MathExpressionEvaluator.evaluate("(100 + 50) + 10%")!!, 0.001)
        assertEquals(120.0, MathExpressionEvaluator.evaluate("(100 + 50) - 20%")!!, 0.001)
        assertEquals(90.0, MathExpressionEvaluator.evaluate("((10 + 20) × 2) + 50%")!!, 0.001)
    }

    @Test
    fun testBracketValidationAndDepth() {
        // Unclosed brackets
        assertEquals(1, MathExpressionEvaluator.getUnclosedBracketCount("(100 + 50"))
        assertEquals(2, MathExpressionEvaluator.getUnclosedBracketCount("((100 + 50"))
        assertNull(MathExpressionEvaluator.evaluate("(100 + 50"))
        assertFalse(MathExpressionEvaluator.isValidSyntax("(100 + 50"))

        // Closed brackets
        assertEquals(0, MathExpressionEvaluator.getUnclosedBracketCount("(100 + 50)"))
        assertEquals(150.0, MathExpressionEvaluator.evaluate("(100 + 50)")!!, 0.001)
        assertTrue(MathExpressionEvaluator.isValidSyntax("(100 + 50)"))

        // Mismatched / Negative depth
        assertEquals(-1, MathExpressionEvaluator.getUnclosedBracketCount("100 + 50)"))
        assertNull(MathExpressionEvaluator.evaluate("100 + 50)"))
        assertFalse(MathExpressionEvaluator.isValidSyntax("100 + 50)"))
    }

    @Test
    fun testNegativeNumbersAndDecimals() {
        assertEquals(-50.0, MathExpressionEvaluator.evaluate("50 - 100")!!, 0.001)
        assertEquals(-150.0, MathExpressionEvaluator.evaluate("-100 - 50")!!, 0.001)
        assertEquals(12.34, MathExpressionEvaluator.evaluate("10.14 + 2.20")!!, 0.001)
    }

    @Test
    fun testDivideByZero() {
        assertNull(MathExpressionEvaluator.evaluate("100 ÷ 0"))
        assertNull(MathExpressionEvaluator.evaluate("100 / 0"))
        assertNull(MathExpressionEvaluator.evaluate("100 ÷ 0.0"))
    }

    @Test
    fun testOverflowAndMalformedExpressions() {
        assertNull(MathExpressionEvaluator.evaluate("1e307 + 1e307"))
        assertNull(MathExpressionEvaluator.evaluate("9999999999999999"))
        assertNull(MathExpressionEvaluator.evaluate("50%%"))
        assertNull(MathExpressionEvaluator.evaluate("100(2)"))
        assertNull(MathExpressionEvaluator.evaluate("100+"))
        assertNull(MathExpressionEvaluator.evaluate("100..5"))
    }

    @Test
    fun testFormatResultAndDivideByZeroDetection() {
        assertEquals("42", MathExpressionEvaluator.formatResult(42.0))
        assertEquals("12.35", MathExpressionEvaluator.formatResult(12.345))
        assertEquals(
            "9000000000000000.00",
            MathExpressionEvaluator.formatResult(MathExpressionEvaluator.MAX_SAFE_DISPLAY_VALUE)
        )

        assertTrue(MathExpressionEvaluator.isLikelyDivideByZero("10÷0"))
        assertTrue(MathExpressionEvaluator.isLikelyDivideByZero("10 / 0.0"))
        assertTrue(MathExpressionEvaluator.isLikelyDivideByZero("10/0+5"))
        assertFalse(MathExpressionEvaluator.isLikelyDivideByZero("10/0.5 + * 2"))
        assertFalse(MathExpressionEvaluator.isLikelyDivideByZero("10/05"))
    }
}
