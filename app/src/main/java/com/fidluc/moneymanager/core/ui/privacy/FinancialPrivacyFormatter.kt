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
    val locale: Locale = Locale.getDefault(),
    val currencySymbol: String = "₹"
) {
    private val decimalFormat: DecimalFormat by lazy {
        val symbols = DecimalFormatSymbols(locale)
        DecimalFormat("#,##,##0.00", symbols)
    }

    /**
     * Formats an amount based on the active [PrivacyScalerMode] and [currencySymbol].
     */
    fun format(amount: Double, currencySymbol: String = this.currencySymbol): String {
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

    /**
     * Formats an amount with compact notation (e.g., ₹1.50L, ₹2.40Cr, ₹15.0k)
     * adhering to Indian numbering conventions and active [PrivacyScalerMode].
     */
    fun formatCompact(amount: Double, currencySymbol: String = this.currencySymbol): String {
        if (mode == PrivacyScalerMode.MASKED) {
            return "$currencySymbol ••••••"
        }
        val effectiveAmount = when (mode) {
            PrivacyScalerMode.NORMAL -> amount
            PrivacyScalerMode.SCALE_10X -> amount / 10.0
            PrivacyScalerMode.SCALE_100X -> amount / 100.0
            PrivacyScalerMode.MASKED -> amount
        }
        val absVal = abs(effectiveAmount)
        val prefix = if (effectiveAmount < 0) "-$currencySymbol" else currencySymbol

        return when {
            absVal >= 10_000_000.0 -> String.format(
                locale,
                "%s%.2fCr",
                prefix,
                absVal / 10_000_000.0
            )

            absVal >= 100_000.0 -> String.format(locale, "%s%.2fL", prefix, absVal / 100_000.0)
            absVal >= 1_000.0 -> String.format(locale, "%s%.1fk", prefix, absVal / 1_000.0)
            else -> format(amount, currencySymbol)
        }
    }
}

/**
 * Global CompositionLocal holding the active [FinancialPrivacyFormatter].
 */
val LocalFinancialPrivacyFormatter = staticCompositionLocalOf {
    FinancialPrivacyFormatter()
}

/**
 * Global CompositionLocal holding the active Date Format pattern string (e.g. "EEE, dd MMM yyyy").
 */
val LocalDateFormat = staticCompositionLocalOf {
    "EEE, dd MMM yyyy"
}

/**
 * Global CompositionLocal holding the active base Currency Symbol (e.g. "₹", "$").
 */
val LocalCurrencySymbol = staticCompositionLocalOf {
    "₹"
}
