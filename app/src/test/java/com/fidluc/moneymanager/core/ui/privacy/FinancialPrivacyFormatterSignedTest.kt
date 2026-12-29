package com.fidluc.moneymanager.core.ui.privacy

import com.fidluc.moneymanager.domain.privacy.NumberScaleSystem
import com.fidluc.moneymanager.domain.privacy.PrivacyScalerMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import java.util.Locale

class FinancialPrivacyFormatterSignedTest {

    private fun formatter(
        mode: PrivacyScalerMode,
        compact: Boolean = false
    ) = FinancialPrivacyFormatter(
        mode = mode,
        locale = Locale.US,
        currencySymbol = "$",
        numberScaleSystem = NumberScaleSystem.INTERNATIONAL,
        useCompactOnCards = compact
    )

    @Test
    fun formatSigned_handlesNormalScaledMaskedAndZero() {
        val normal = formatter(PrivacyScalerMode.NORMAL)
        assertEquals("+$125.50", normal.formatSigned(125.5))
        assertEquals("-$125.50", normal.formatSigned(-125.5))
        assertEquals("$0.00", normal.formatSigned(0.0))
        assertEquals("$0.00", normal.formatSigned(-0.0))
        assertEquals("$0.00", normal.formatSigned(Double.NaN))
        assertEquals("$0.00", normal.formatSigned(Double.POSITIVE_INFINITY))

        val scale10x = formatter(PrivacyScalerMode.SCALE_10X)
        assertEquals("+$12.55", scale10x.formatSigned(125.5))
        assertEquals("-$12.55", scale10x.formatSigned(-125.5))
        assertEquals("$0.00", scale10x.formatSigned(0.02))

        val scale100x = formatter(PrivacyScalerMode.SCALE_100X)
        assertEquals("+$1.26", scale100x.formatSigned(126.0))
        assertEquals("$0.00", scale100x.formatSigned(-0.2))

        val masked = formatter(PrivacyScalerMode.MASKED)
        assertEquals("$ ••••••", masked.formatSigned(125.5))
        assertEquals("$ ••••••", masked.formatSigned(-125.5))
        assertFalse(masked.formatSigned(-125.5).startsWith("-"))
        assertFalse(masked.formatSigned(125.5).startsWith("+"))
    }

    @Test
    fun formatNegative_andOverview_handleCompactAndMasked() {
        val normal = formatter(PrivacyScalerMode.NORMAL, compact = true)
        assertEquals("-$125.50", normal.formatNegative(125.5))
        assertEquals("-$125.50", normal.formatNegative(-125.5))
        assertEquals("$0.00", normal.formatNegative(0.0))
        assertEquals("$0.00", normal.formatNegative(-0.001))

        assertEquals("+$2.5k", normal.formatSignedOverview(2500.0))
        assertEquals("-$2.5k", normal.formatSignedOverview(-2500.0))
        assertEquals("-$2.5k", normal.formatNegativeOverview(2500.0))
        assertEquals("$0.00", normal.formatNegativeOverview(0.0))

        val masked = formatter(PrivacyScalerMode.MASKED, compact = true)
        assertEquals("$ ••••••", masked.formatNegative(2500.0))
        assertEquals("$ ••••••", masked.formatNegativeOverview(2500.0))
        assertEquals("$ ••••••", masked.formatSignedOverview(2500.0))
    }
}
