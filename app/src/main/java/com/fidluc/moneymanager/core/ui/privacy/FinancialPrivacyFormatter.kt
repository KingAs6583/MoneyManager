package com.fidluc.moneymanager.core.ui.privacy

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale
import kotlin.math.abs

/**
 * Privacy scaler modes for viewing financial balances in public environments.
 */
enum class PrivacyScalerMode {
    /** Full, exact financial values (e.g., ₹1,24,500.00). */
    NORMAL,
    /** Values scaled down 10x for subtle privacy (e.g., ₹12,450.00). */
    SCALE_10X,
    /** Values scaled down 100x (e.g., ₹1,245.00). */
    SCALE_100X,
    /** Fully masked bullets concealing numerical data (e.g., ₹ ••••••). */
    MASKED
}

/**
 * High-performance, immutable privacy formatter for all financial currency amounts in Compose.
 */
@Immutable
data class FinancialPrivacyFormatter(
    val mode: PrivacyScalerMode = PrivacyScalerMode.NORMAL,
    val locale: Locale = Locale.getDefault()
) {
    private val decimalFormat: DecimalFormat by lazy {
        val symbols = DecimalFormatSymbols(locale)
        DecimalFormat("#,##,##0.00", symbols)
    }

    /**
     * Formats an amount based on the active [PrivacyScalerMode].
     */
    fun format(amount: Double, currencySymbol: String = "₹"): String {
        return when (mode) {
            PrivacyScalerMode.NORMAL -> {
                val formatted = decimalFormat.format(abs(amount))
                if (amount < 0) "-$currencySymbol$formatted" else "$currencySymbol$formatted"
            }
            PrivacyScalerMode.SCALE_10X -> {
                val scaled = amount / 10.0
                val formatted = decimalFormat.format(abs(scaled))
                if (scaled < 0) "-$currencySymbol$formatted" else "$currencySymbol$formatted"
            }
            PrivacyScalerMode.SCALE_100X -> {
                val scaled = amount / 100.0
                val formatted = decimalFormat.format(abs(scaled))
                if (scaled < 0) "-$currencySymbol$formatted" else "$currencySymbol$formatted"
            }
            PrivacyScalerMode.MASKED -> {
                "$currencySymbol ••••••"
            }
        }
    }
}

/**
 * Global CompositionLocal holding the active [FinancialPrivacyFormatter].
 */
val LocalFinancialPrivacyFormatter = staticCompositionLocalOf {
    FinancialPrivacyFormatter()
}
