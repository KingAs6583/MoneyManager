package com.fidluc.moneymanager.core.ui.privacy

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import com.fidluc.moneymanager.core.utils.LocaleCurrencyHelper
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
 * Number scaling system for compact financial amounts.
 */
enum class NumberScaleSystem(val displayName: String, val example: String) {
    /** Indian numbering system: Thousands (k), Lakhs (L), Crores (Cr). */
    INDIAN("Indian (Lakhs / Crores)", "10k, 1.50L, 2.40Cr"),

    /** International numbering system: Thousands (k), Millions (M), Billions (B). */
    INTERNATIONAL("International (Millions / Billions)", "10k, 1.50M, 2.40B");

    companion object {
        fun fromName(name: String?): NumberScaleSystem {
            if (name.isNullOrBlank()) return INDIAN
            return entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: INDIAN
        }
    }
}

/**
 * High-performance, immutable privacy formatter for all financial currency amounts in Compose.
 */
@Immutable
data class FinancialPrivacyFormatter(
    val mode: PrivacyScalerMode = PrivacyScalerMode.NORMAL,
    val locale: Locale = Locale.getDefault(),
    val currencySymbol: String = "¤",
    val numberScaleSystem: NumberScaleSystem = LocaleCurrencyHelper.getDefaultNumberScaleSystem(),
    val useCompactOnCards: Boolean = true,
    val wrapListItemText: Boolean = false,
    val isStealthModeEnabled: Boolean = true
) {
    val isPrivacyActive: Boolean get() = mode != PrivacyScalerMode.NORMAL
    val titleMaxLines: Int get() = if (wrapListItemText) 3 else 1
    val subtitleMaxLines: Int get() = if (wrapListItemText) 2 else 1

    private val symbols: DecimalFormatSymbols = DecimalFormatSymbols.getInstance(locale)
    private val decimalSeparator: Char = symbols.decimalSeparator
    private val zeroDigit: Char = symbols.zeroDigit
    private val zeroOffset: Int = zeroDigit - '0'

    private fun resolveDecimalFormat(): DecimalFormat {
        val cache = decimalFormatCache.get() ?: mutableMapOf<String, DecimalFormat>().also {
            decimalFormatCache.set(it)
        }
        val key = "${locale.toLanguageTag()}|${numberScaleSystem.name}"
        return cache.getOrPut(key) {
            val symbols = DecimalFormatSymbols(locale)
            if (numberScaleSystem == NumberScaleSystem.INDIAN) {
                DecimalFormat("#,##,##0.00", symbols)
            } else {
                DecimalFormat("#,##0.00", symbols)
            }
        }
    }

    private val decimalFormat: DecimalFormat
        get() = resolveDecimalFormat()

    companion object {
        private val decimalFormatCache = object : ThreadLocal<MutableMap<String, DecimalFormat>>() {
            override fun initialValue(): MutableMap<String, DecimalFormat> = mutableMapOf()
        }
    }

    /**
     * Formats an amount with exact decimal precision based on the active [PrivacyScalerMode] and [currencySymbol].
     * Example: ₹1,50,000.00 or $150,000.00
     */
    fun formatExact(amount: Double, currencySymbol: String = this.currencySymbol): String =
        format(amount, currencySymbol)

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
     * Formats an amount for dashboard and summary overview cards.
     * Uses compact notation (e.g. ₹1.50L, $1.50M) if [useCompactOnCards] is true, otherwise uses exact format.
     */
    fun formatOverview(amount: Double, currencySymbol: String = this.currencySymbol): String {
        return if (useCompactOnCards) {
            formatCompact(amount, currencySymbol)
        } else {
            format(amount, currencySymbol)
        }
    }

    /**
     * Formats an amount with compact notation based on [numberScaleSystem] and active [PrivacyScalerMode].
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

        return when (numberScaleSystem) {
            NumberScaleSystem.INDIAN -> {
                when {
                    absVal >= 10_000_000.0 -> formatCompactScaled(
                        prefix,
                        absVal / 10_000_000.0,
                        2,
                        "Cr"
                    )

                    absVal >= 100_000.0 -> formatCompactScaled(
                        prefix,
                        absVal / 100_000.0,
                        2,
                        "L"
                    )

                    absVal >= 1_000.0 -> formatCompactScaled(
                        prefix,
                        absVal / 1_000.0,
                        1,
                        "k"
                    )

                    else -> format(amount, currencySymbol)
                }
            }

            NumberScaleSystem.INTERNATIONAL -> {
                when {
                    absVal >= 1_000_000_000.0 -> formatCompactScaled(
                        prefix,
                        absVal / 1_000_000_000.0,
                        2,
                        "B"
                    )

                    absVal >= 1_000_000.0 -> formatCompactScaled(
                        prefix,
                        absVal / 1_000_000.0,
                        2,
                        "M"
                    )

                    absVal >= 1_000.0 -> formatCompactScaled(
                        prefix,
                        absVal / 1_000.0,
                        1,
                        "k"
                    )

                    else -> format(amount, currencySymbol)
                }
            }
        }
    }

    private fun formatCompactScaled(
        prefix: String,
        value: Double,
        decimals: Int,
        suffix: String
    ): String {
        val factor = if (decimals == 2) 100L else 10L
        val scaled = kotlin.math.floor(value * factor + 0.5 + 1e-9).toLong()
        val whole = scaled / factor
        val frac = scaled % factor
        fun StringBuilder.appendLocalizedDigits(number: Long) {
            val raw = number.toString()
            if (zeroOffset == 0) {
                append(raw)
            } else {
                for (i in raw.indices) {
                    append((raw[i] + zeroOffset))
                }
            }
        }
        return buildString(prefix.length + 12 + suffix.length) {
            append(prefix)
            appendLocalizedDigits(whole)
            append(decimalSeparator)
            if (decimals == 2 && frac < 10L) {
                append(zeroDigit)
            }
            appendLocalizedDigits(frac)
            append(suffix)
        }
    }
}

/**
 * Global dynamic CompositionLocal holding the active [FinancialPrivacyFormatter].
 * Uses dynamic compositionLocalOf so only leaf composables reading the formatter
 * recompose when privacy mode toggles (preventing full-tree invalidation).
 */
val LocalFinancialPrivacyFormatter = compositionLocalOf {
    FinancialPrivacyFormatter()
}

/**
 * Semantic alias for [LocalFinancialPrivacyFormatter] to provide universal number formatting access.
 */
val LocalFinancialFormatter = LocalFinancialPrivacyFormatter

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
    LocaleCurrencyHelper.getDefaultCurrencySymbol()
}
