package com.fidluc.moneymanager.core.ui.privacy

import com.fidluc.moneymanager.domain.privacy.NumberScaleSystem
import com.fidluc.moneymanager.domain.privacy.PrivacyScalerMode
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Locale

class FinancialPrivacyFormatterTest {

    @Test
    fun formatCount_internationalGrouping() {
        val formatter = FinancialPrivacyFormatter(
            mode = PrivacyScalerMode.MASKED,
            locale = Locale.US,
            numberScaleSystem = NumberScaleSystem.INTERNATIONAL
        )

        assertEquals("0", formatter.formatCount(0))
        assertEquals("999", formatter.formatCount(999))
        assertEquals("10,000", formatter.formatCount(10_000))
        assertEquals("1,234,567", formatter.formatCount(1_234_567L))
        assertEquals("-10,000", formatter.formatCount(-10_000L))
    }

    @Test
    fun formatCount_indianGrouping() {
        val formatter = FinancialPrivacyFormatter(
            mode = PrivacyScalerMode.SCALE_10X,
            locale = Locale.US,
            numberScaleSystem = NumberScaleSystem.INDIAN
        )

        assertEquals("10,000", formatter.formatCount(10_000))
        assertEquals("1,00,000", formatter.formatCount(100_000))
        assertEquals("12,34,56,789", formatter.formatCount(123_456_789L))
    }

    @Test
    fun formatQuantity_internationalGroupingAndOptionalDecimals() {
        val formatter = FinancialPrivacyFormatter(
            mode = PrivacyScalerMode.NORMAL,
            locale = Locale.US,
            numberScaleSystem = NumberScaleSystem.INTERNATIONAL
        )

        assertEquals("0", formatter.formatQuantity(0.0))
        assertEquals("0", formatter.formatQuantity(-0.0))
        assertEquals("10,000", formatter.formatQuantity(10_000.0))
        assertEquals("10,000.5", formatter.formatQuantity(10_000.5))
        assertEquals("10,000.25", formatter.formatQuantity(10_000.25))
        assertEquals("0", formatter.formatQuantity(Double.NaN))
        assertEquals("0", formatter.formatQuantity(Double.POSITIVE_INFINITY))
    }

    @Test
    fun formatQuantity_indianGroupingIgnoresPrivacyMasking() {
        val formatter = FinancialPrivacyFormatter(
            mode = PrivacyScalerMode.MASKED,
            locale = Locale.US,
            numberScaleSystem = NumberScaleSystem.INDIAN
        )

        assertEquals("1,00,000", formatter.formatQuantity(100_000.0))
        assertEquals("1,00,000.75", formatter.formatQuantity(100_000.75))
    }

    @Test
    fun format_indianGroupingOnNonIndianLocale() {
        val normalFormatter = FinancialPrivacyFormatter(
            mode = PrivacyScalerMode.NORMAL,
            locale = Locale.US,
            currencySymbol = "₹",
            numberScaleSystem = NumberScaleSystem.INDIAN
        )
        assertEquals("₹1,00,000.00", normalFormatter.format(100_000.0))
        assertEquals("-₹12,34,567.89", normalFormatter.format(-1_234_567.89))

        val scaledFormatter = normalFormatter.copy(mode = PrivacyScalerMode.SCALE_10X)
        assertEquals("₹1,00,000.00", scaledFormatter.format(1_000_000.0))
    }

    @Test
    fun formatAndCompact_guardNonFiniteAndNegativeZero() {
        val formatter = FinancialPrivacyFormatter(
            mode = PrivacyScalerMode.NORMAL,
            locale = Locale.US,
            currencySymbol = "₹",
            numberScaleSystem = NumberScaleSystem.INDIAN
        )

        assertEquals("₹0.00", formatter.format(Double.NaN))
        assertEquals("₹0.00", formatter.format(Double.POSITIVE_INFINITY))
        assertEquals("₹0.00", formatter.format(Double.NEGATIVE_INFINITY))
        assertEquals("₹0.00", formatter.format(-0.0))

        assertEquals("₹0.00", formatter.formatCompact(Double.NaN))
        assertEquals("₹0.00", formatter.formatCompact(Double.POSITIVE_INFINITY))
        assertEquals("₹0.00", formatter.formatCompact(-0.0))

        assertEquals("₹999.99", formatter.formatCompact(999.99))
        assertEquals("₹1.0k", formatter.formatCompact(1_000.0))
        assertEquals("₹1.00L", formatter.formatCompact(100_000.0))
        assertEquals("₹1.00Cr", formatter.formatCompact(10_000_000.0))

        val masked = formatter.copy(mode = PrivacyScalerMode.MASKED)
        assertEquals("₹ ••••••", masked.format(Double.NaN))
        assertEquals("₹ ••••••", masked.format(-500.0))
        assertEquals("₹ ••••••", masked.formatCompact(Double.POSITIVE_INFINITY))
        assertEquals("₹ ••••••", masked.formatCompact(-500.0))

        // Tiny negatives rounding to 0.00 must never emit "-₹0.00"
        assertEquals("₹0.00", formatter.format(-0.001))
        assertEquals("₹0.00", formatter.formatCompact(-0.001))
        val scaled10 = formatter.copy(mode = PrivacyScalerMode.SCALE_10X)
        assertEquals("₹0.00", scaled10.format(-0.04))

        val scaled100 = formatter.copy(mode = PrivacyScalerMode.SCALE_100X)
        assertEquals("₹0.00", scaled100.format(-0.4))
        assertEquals("-₹10.00", scaled100.format(-1_000.0))

        // formatOverview respects useCompactOnCards = false
        val exactOverview = formatter.copy(useCompactOnCards = false)
        assertEquals("₹1,00,000.00", exactOverview.formatOverview(100_000.0))
        assertEquals("₹1.00L", formatter.formatOverview(100_000.0))

        assertEquals("₹999.99", formatter.formatCompact(999.99))
        assertEquals("₹1,000.00", formatter.formatCompact(999.999))
    }
}
