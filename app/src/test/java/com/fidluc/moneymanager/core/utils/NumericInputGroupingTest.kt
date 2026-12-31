package com.fidluc.moneymanager.core.utils

import androidx.compose.ui.text.AnnotatedString
import com.fidluc.moneymanager.core.ui.components.CurrencyGroupingVisualTransformation
import com.fidluc.moneymanager.domain.privacy.NumberScaleSystem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NumericInputGroupingTest {

    @Test
    fun sanitizeDecimalInput_stripsCommasCurrencyAndEnforcesMaxDecimals() {
        assertEquals(
            "100000.50",
            NumericInputGrouping.sanitizeDecimalInput("₹ 1,00,000.50", maxDecimals = 2)
        )
        assertEquals("1500", NumericInputGrouping.sanitizeDecimalInput("1,500", maxDecimals = 2))
        assertEquals("300.50", NumericInputGrouping.sanitizeDecimalInput("300,50", maxDecimals = 2))
        assertEquals(
            "1234.56",
            NumericInputGrouping.sanitizeDecimalInput("1.234,56", maxDecimals = 2)
        )
        assertEquals("12", NumericInputGrouping.sanitizeDecimalInput("12,", maxDecimals = 2))
        assertEquals(
            "20000000",
            NumericInputGrouping.sanitizeDecimalInput("2.0E7", maxDecimals = 2)
        )
        assertEquals(
            "0.001",
            NumericInputGrouping.sanitizeDecimalInput("1e-3", maxDecimals = 3)
        )
        assertEquals(
            "45,035,996,273,704.97",
            NumericInputGrouping.formatGroupedAmount(
                45035996273704.97,
                NumberScaleSystem.INTERNATIONAL,
                2
            )
        )
        assertEquals("12.5", NumericInputGrouping.sanitizeDecimalInput(" 12,5 ", maxDecimals = 2))
        assertEquals(
            "123.45",
            NumericInputGrouping.sanitizeDecimalInput("123.4567", maxDecimals = 2)
        )
        assertEquals(
            "123.4567",
            NumericInputGrouping.sanitizeDecimalInput("123.4567", maxDecimals = 4)
        )
        assertEquals("1234", NumericInputGrouping.sanitizeDecimalInput("1,234.56", maxDecimals = 0))
        assertEquals("12.34", NumericInputGrouping.sanitizeDecimalInput("12.3.4", maxDecimals = 2))
        assertEquals("", NumericInputGrouping.sanitizeDecimalInput("abc"))
        assertEquals(
            "500",
            NumericInputGrouping.sanitizeDecimalInput("-500", allowNegative = false)
        )
        assertEquals(
            "-500",
            NumericInputGrouping.sanitizeDecimalInput("-500", allowNegative = true)
        )
        assertEquals(
            "-1000.25",
            NumericInputGrouping.sanitizeDecimalInput("-1,000.25", allowNegative = true)
        )
    }

    @Test
    fun formatGroupedNumberString_indianAndInternationalPreservesTrailingDotAndZeros() {
        assertEquals(
            "100",
            NumericInputGrouping.formatGroupedNumberString("100", NumberScaleSystem.INDIAN)
        )
        assertEquals(
            "1,000",
            NumericInputGrouping.formatGroupedNumberString("1000", NumberScaleSystem.INDIAN)
        )
        assertEquals(
            "10,000",
            NumericInputGrouping.formatGroupedNumberString("10000", NumberScaleSystem.INDIAN)
        )
        assertEquals(
            "1,00,000",
            NumericInputGrouping.formatGroupedNumberString("100000", NumberScaleSystem.INDIAN)
        )
        assertEquals(
            "12,34,56,789.50",
            NumericInputGrouping.formatGroupedNumberString("123456789.50", NumberScaleSystem.INDIAN)
        )
        assertEquals(
            "10,000.",
            NumericInputGrouping.formatGroupedNumberString("10000.", NumberScaleSystem.INDIAN)
        )
        assertEquals(
            "-1,00,000.5",
            NumericInputGrouping.formatGroupedNumberString("-100000.5", NumberScaleSystem.INDIAN)
        )

        assertEquals(
            "100,000",
            NumericInputGrouping.formatGroupedNumberString(
                "100000",
                NumberScaleSystem.INTERNATIONAL
            )
        )
        assertEquals(
            "123,456,789.50",
            NumericInputGrouping.formatGroupedNumberString(
                "123456789.50",
                NumberScaleSystem.INTERNATIONAL
            )
        )
        assertEquals(
            "10,000.",
            NumericInputGrouping.formatGroupedNumberString(
                "10000.",
                NumberScaleSystem.INTERNATIONAL
            )
        )
        assertEquals(
            "-1,234,567.89",
            NumericInputGrouping.formatGroupedNumberString(
                "-1234567.89",
                NumberScaleSystem.INTERNATIONAL
            )
        )
    }

    @Test
    fun formatGroupedAmount_matchesScaleAndHandlesNonFinite() {
        assertEquals(
            "1,00,000.50",
            NumericInputGrouping.formatGroupedAmount(100000.5, NumberScaleSystem.INDIAN, 2)
        )
        assertEquals(
            "100,000.50",
            NumericInputGrouping.formatGroupedAmount(100000.5, NumberScaleSystem.INTERNATIONAL, 2)
        )
        assertEquals(
            "-1,25,000.00",
            NumericInputGrouping.formatGroupedAmount(-125000.0, NumberScaleSystem.INDIAN, 2)
        )
        assertEquals(
            "0.00",
            NumericInputGrouping.formatGroupedAmount(Double.NaN, NumberScaleSystem.INDIAN, 2)
        )
        assertEquals(
            "0.00",
            NumericInputGrouping.formatGroupedAmount(
                Double.POSITIVE_INFINITY,
                NumberScaleSystem.INTERNATIONAL,
                2
            )
        )
        assertEquals(
            "0.00",
            NumericInputGrouping.formatGroupedAmount(-0.001, NumberScaleSystem.INTERNATIONAL, 2)
        )
        assertEquals(
            "1,23,456.7890",
            NumericInputGrouping.formatGroupedAmount(123456.789, NumberScaleSystem.INDIAN, 4)
        )
    }

    @Test
    fun formatGroupedExpression_formatsEachNumericToken() {
        assertEquals(
            "1,00,000+5,000*2",
            NumericInputGrouping.formatGroupedExpression("100000+5000*2", NumberScaleSystem.INDIAN)
        )
        assertEquals(
            "100,000.50-25,000",
            NumericInputGrouping.formatGroupedExpression(
                "100000.50-25000",
                NumberScaleSystem.INTERNATIONAL
            )
        )
        assertEquals(
            "(50,000+10,000)*18%",
            NumericInputGrouping.formatGroupedExpression(
                "(50000+10000)*18%",
                NumberScaleSystem.INTERNATIONAL
            )
        )
        assertEquals(
            "12+",
            NumericInputGrouping.formatGroupedExpression("12+", NumberScaleSystem.INDIAN)
        )
        assertEquals("", NumericInputGrouping.formatGroupedExpression("", NumberScaleSystem.INDIAN))
    }

    @Test
    fun visualTransformation_offsetMappingIsMonotonicBoundedAndRoundTrips() {
        val samples = listOf(
            "", "0", "9", "99", "999",
            "1000", "10000", "100000", "1000000", "1234567890",
            "10000.", "10000.5", "100000.50", "1234567.8901",
            "-1000", "-100000.50"
        )
        for (scale in NumberScaleSystem.entries) {
            val vt = CurrencyGroupingVisualTransformation(scaleSystem = scale)
            for (raw in samples) {
                val transformed = vt.filter(AnnotatedString(raw))
                val tText = transformed.text.text
                val map = transformed.offsetMapping

                var prevTrans = -1
                for (o in 0..raw.length) {
                    val t = map.originalToTransformed(o)
                    assertTrue(
                        "o=$o out of bounds ($t vs ${tText.length}) for '$raw'/$scale",
                        t in 0..tText.length
                    )
                    assertTrue("non-monotonic o->t at $o for '$raw'/$scale", t >= prevTrans)
                    val roundTrip = map.transformedToOriginal(t)
                    assertEquals("roundTrip failed for '$raw'/$scale at o=$o (t=$t)", o, roundTrip)
                    prevTrans = t
                }

                var prevOrig = -1
                for (t in 0..tText.length) {
                    val o = map.transformedToOriginal(t)
                    assertTrue(
                        "t=$t out of bounds ($o vs ${raw.length}) for '$raw'/$scale",
                        o in 0..raw.length
                    )
                    assertTrue("non-monotonic t->o at $t for '$raw'/$scale", o >= prevOrig)
                    prevOrig = o
                }
            }
        }
    }

    @Test
    fun formatGroupedAmount_handlesLongOverflowBoundariesWithoutSaturation() {
        val saturated = "922,337,203,685,477.5807"
        val res922 =
            NumericInputGrouping.formatGroupedAmount(9.22e14, NumberScaleSystem.INTERNATIONAL, 4)
        assertEquals("922,000,000,000,000.0000", res922)
        assertTrue(res922 != saturated)

        assertEquals(
            "92,20,00,00,00,00,000.0000",
            NumericInputGrouping.formatGroupedAmount(9.22e14, NumberScaleSystem.INDIAN, 4)
        )
        assertEquals(
            "1,000,000,000,000,000,000.0000",
            NumericInputGrouping.formatGroupedAmount(1e18, NumberScaleSystem.INTERNATIONAL, 4)
        )
        assertEquals(
            "-10,00,00,00,00,00,00,00,000.0000",
            NumericInputGrouping.formatGroupedAmount(-1e18, NumberScaleSystem.INDIAN, 4)
        )
        assertEquals(
            "100,000,000,000,000,000.00",
            NumericInputGrouping.formatGroupedAmount(1e17, NumberScaleSystem.INTERNATIONAL, 2)
        )
        assertEquals(
            "100,000,000,000,000,000",
            NumericInputGrouping.formatGroupedAmount(1e17, NumberScaleSystem.INTERNATIONAL, 0)
        )
        // Near-boundary fast path vs fallback consistency
        assertEquals(
            "899,000,000,000,000.0000",
            NumericInputGrouping.formatGroupedAmount(8.99e14, NumberScaleSystem.INTERNATIONAL, 4)
        )
        assertEquals(
            "900,000,000,000,000.0000",
            NumericInputGrouping.formatGroupedAmount(9.0e14, NumberScaleSystem.INTERNATIONAL, 4)
        )
    }

    @Test
    fun formatGroupedExpression_handlesUnicodeOperatorsAndLeadingMinus() {
        assertEquals(
            "10,000×2,500÷100",
            NumericInputGrouping.formatGroupedExpression(
                "10000×2500÷100",
                NumberScaleSystem.INTERNATIONAL
            )
        )
        assertEquals(
            "1,00,000×25,000÷1,000",
            NumericInputGrouping.formatGroupedExpression(
                "100000×25000÷1000",
                NumberScaleSystem.INDIAN
            )
        )
        assertEquals(
            "-1,00,000+5,000",
            NumericInputGrouping.formatGroupedExpression("-100000+5000", NumberScaleSystem.INDIAN)
        )
        assertEquals(
            "-100,000+5,000",
            NumericInputGrouping.formatGroupedExpression(
                "-100000+5000",
                NumberScaleSystem.INTERNATIONAL
            )
        )
    }

    @Test
    fun visualTransformation_preGroupedInputReturnsIdentityWithoutDoubleGrouping() {
        val preGrouped = listOf("1,234", "1,00,000.50", "-10,000.25")
        for (scale in NumberScaleSystem.entries) {
            val vt = CurrencyGroupingVisualTransformation(scaleSystem = scale)
            for (raw in preGrouped) {
                val transformed = vt.filter(AnnotatedString(raw))
                assertEquals(
                    "Should preserve pre-grouped '$raw'/$scale",
                    raw,
                    transformed.text.text
                )
                for (i in 0..raw.length) {
                    assertEquals(i, transformed.offsetMapping.originalToTransformed(i))
                    assertEquals(i, transformed.offsetMapping.transformedToOriginal(i))
                }
            }
        }
    }

    @Test
    fun sanitizeDecimalInput_europeanDotGroupingAndKeystrokeTyping() {
        // Keystroke-by-keystroke typing of "1,000" must not turn "1," into "1." -> "1.00"
        assertEquals("1", NumericInputGrouping.sanitizeDecimalInput("1", maxDecimals = 2))
        assertEquals("1", NumericInputGrouping.sanitizeDecimalInput("1,", maxDecimals = 2))
        assertEquals("1.0", NumericInputGrouping.sanitizeDecimalInput("1,0", maxDecimals = 2))
        assertEquals("1000", NumericInputGrouping.sanitizeDecimalInput("1,000", maxDecimals = 2))
        // European dot-grouping with truncation to maxDecimals
        assertEquals(
            "1234.56",
            NumericInputGrouping.sanitizeDecimalInput("1.234,567", maxDecimals = 2)
        )
        assertEquals(
            "1234.50",
            NumericInputGrouping.sanitizeDecimalInput("+1.234,50", maxDecimals = 2)
        )
        assertEquals(
            "1234.50",
            NumericInputGrouping.sanitizeDecimalInput(" 1.234,50", maxDecimals = 2)
        )
        assertEquals(
            "1234.50",
            NumericInputGrouping.sanitizeDecimalInput(" +1.234,50 ", maxDecimals = 2)
        )
        // Invalid European grouping with non-3-digit groups must not be stripped as European dots
        assertEquals("1.23", NumericInputGrouping.sanitizeDecimalInput("1.2.3,4", maxDecimals = 2))
    }

    @Test
    fun sanitizeDecimalInput_europeanCurrencyAffixesAndPendingComma() {
        assertEquals(
            "1234.50",
            NumericInputGrouping.sanitizeDecimalInput("€1.234,50", maxDecimals = 2)
        )
        assertEquals(
            "-1234.50",
            NumericInputGrouping.sanitizeDecimalInput(
                "-€1.234,50",
                maxDecimals = 2,
                allowNegative = true
            )
        )
        assertEquals(
            "1234.50",
            NumericInputGrouping.sanitizeDecimalInput("1.234,50 EUR", maxDecimals = 2)
        )
        assertEquals(
            "1.23",
            NumericInputGrouping.sanitizeDecimalInput("1.23,50", maxDecimals = 2)
        )

        assertTrue(NumericInputGrouping.isPendingDecimalComma("12,"))
        assertTrue(NumericInputGrouping.isPendingDecimalComma("12,5"))
        assertTrue(NumericInputGrouping.isPendingDecimalComma("12,50"))
        assertTrue(NumericInputGrouping.isPendingDecimalComma("-0,5"))
        org.junit.Assert.assertFalse(NumericInputGrouping.isPendingDecimalComma("1,000"))
        org.junit.Assert.assertFalse(NumericInputGrouping.isPendingDecimalComma("12,345"))
        org.junit.Assert.assertFalse(NumericInputGrouping.isPendingDecimalComma("12.5"))
    }

    @Test
    fun normalizeDecimalCommaForCalculator_preservesGroupingAndConvertsDecimalComma() {
        assertEquals("12.5", NumericInputGrouping.normalizeDecimalCommaForCalculator("12,5"))
        assertEquals("12.50", NumericInputGrouping.normalizeDecimalCommaForCalculator("12,50"))
        assertEquals("12.", NumericInputGrouping.normalizeDecimalCommaForCalculator("12,"))
        assertEquals("1234.50", NumericInputGrouping.normalizeDecimalCommaForCalculator("1.234,50"))
        assertEquals("1,234", NumericInputGrouping.normalizeDecimalCommaForCalculator("1,234"))
        assertEquals("12,345", NumericInputGrouping.normalizeDecimalCommaForCalculator("12,345"))
        assertEquals("12.5", NumericInputGrouping.normalizeDecimalCommaForCalculator("12.5"))
        assertEquals("", NumericInputGrouping.normalizeDecimalCommaForCalculator(""))
    }

    @Test
    fun sanitizeLiveDecimalInput_preservesActiveDecimalCommaWhenAppending() {
        assertEquals(
            "12,5",
            NumericInputGrouping.sanitizeLiveDecimalInput("12,", "12,5", maxDecimals = 2)
        )
        assertEquals(
            "12,50",
            NumericInputGrouping.sanitizeLiveDecimalInput("12,5", "12,50", maxDecimals = 2)
        )
        assertEquals(
            "12,50",
            NumericInputGrouping.sanitizeLiveDecimalInput("12,50", "12,500", maxDecimals = 2)
        )
        assertEquals(
            "1234",
            NumericInputGrouping.sanitizeLiveDecimalInput("", "1,234", maxDecimals = 2)
        )
        assertEquals(
            "12345",
            NumericInputGrouping.sanitizeLiveDecimalInput("", "12,345", maxDecimals = 2)
        )
        assertEquals(
            "12,5",
            NumericInputGrouping.sanitizeLiveDecimalInput("12,", "12,50", maxDecimals = 1)
        )
    }
}
