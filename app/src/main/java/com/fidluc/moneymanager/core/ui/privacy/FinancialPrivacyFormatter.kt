package com.fidluc.moneymanager.core.ui.privacy

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import com.fidluc.moneymanager.core.utils.LocaleCurrencyHelper
import com.fidluc.moneymanager.domain.privacy.NumberScaleSystem
import com.fidluc.moneymanager.domain.privacy.PrivacyScalerMode
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale
import kotlin.math.abs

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
    private val groupingSeparator: Char = symbols.groupingSeparator
    private val decimalSeparator: Char = symbols.decimalSeparator
    private val zeroDigit: Char = symbols.zeroDigit
    private val zeroOffset: Int = zeroDigit - '0'

    private fun resolveDecimalFormat(patternSuffix: String = ""): DecimalFormat {
        val cache = decimalFormatCache.get() ?: mutableMapOf<String, DecimalFormat>().also {
            decimalFormatCache.set(it)
        }
        val key = "${locale.toLanguageTag()}|${numberScaleSystem.name}$patternSuffix"
        return cache.getOrPut(key) {
            val symbols = DecimalFormatSymbols(locale)
            val pattern = when (patternSuffix) {
                "|int" -> "#,##0"
                "|qty" -> "#,##0.##"
                "|qty_plain" -> "0.##"
                "|amt_plain" -> "0.00"
                else -> "#,##0.00"
            }
            DecimalFormat(pattern, symbols)
        }
    }

    private val decimalFormat: DecimalFormat
        get() = resolveDecimalFormat()

    /**
     * Inserts Indian-system grouping separators (3 digits from the right, then groups of 2)
     * into an ungrouped numeric string that may have a leading minus sign and decimal fraction.
     */
    private fun applyIndianGrouping(raw: String): String {
        val negOffset = if (raw.isNotEmpty() && raw[0] == '-') 1 else 0
        val dotIndex = raw.indexOf(decimalSeparator, negOffset)
        val intEnd = if (dotIndex >= 0) dotIndex else raw.length
        val intLen = intEnd - negOffset
        if (intLen <= 3) return raw

        val extraSeps = (intLen - 3 + 1) / 2
        val sb = StringBuilder(raw.length + extraSeps)
        if (negOffset == 1) sb.append('-')

        val firstGroupLen = if ((intLen - 3) % 2 == 0) 2 else 1
        var idx = negOffset
        sb.append(raw, idx, idx + firstGroupLen)
        idx += firstGroupLen
        while (idx < intEnd - 3) {
            sb.append(groupingSeparator)
            sb.append(raw, idx, idx + 2)
            idx += 2
        }
        sb.append(groupingSeparator)
        sb.append(raw, idx, raw.length)
        return sb.toString()
    }

    /**
     * Formats a whole-number count with grouping separators according to [numberScaleSystem] and [locale].
     * Example: 10,000 (INTERNATIONAL) or 1,00,000 (INDIAN).
     * Does not apply currency symbols or privacy scaling/masking.
     */
    fun formatCount(count: Long): String {
        if (numberScaleSystem == NumberScaleSystem.INDIAN) {
            val raw = if (zeroOffset == 0) {
                count.toString()
            } else {
                buildString {
                    for (c in count.toString()) {
                        append(if (c in '0'..'9') (c + zeroOffset) else c)
                    }
                }
            }
            return applyIndianGrouping(raw)
        }
        return resolveDecimalFormat("|int").format(count)
    }

    /**
     * Formats an integer count with grouping separators according to [numberScaleSystem] and [locale].
     */
    fun formatCount(count: Int): String = formatCount(count.toLong())

    /**
     * Formats a quantity (shares, units, weight, etc.) with grouping separators and up to 2 optional
     * fractional digits according to [numberScaleSystem] and [locale].
     * Example: 10000.0 -> "10,000", 10000.25 -> "10,000.25".
     * Does not apply currency symbols or privacy scaling/masking.
     */
    fun formatQuantity(quantity: Double): String {
        if (!quantity.isFinite()) return "0"
        val normalized = if (quantity == 0.0) 0.0 else quantity
        if (numberScaleSystem == NumberScaleSystem.INDIAN) {
            return applyIndianGrouping(resolveDecimalFormat("|qty_plain").format(normalized))
        }
        return resolveDecimalFormat("|qty").format(normalized)
    }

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

    private fun formatCurrencyMagnitude(absAmount: Double): String {
        return if (numberScaleSystem == NumberScaleSystem.INDIAN) {
            applyIndianGrouping(resolveDecimalFormat("|amt_plain").format(absAmount))
        } else {
            decimalFormat.format(absAmount)
        }
    }

    private fun formatScaled(
        value: Double,
        divisor: Double,
        currencySymbol: String
    ): String {
        val scaled = value / divisor
        val normalized = if (!scaled.isFinite() || abs(scaled) < 0.005) 0.0 else scaled
        val formatted = formatCurrencyMagnitude(abs(normalized))
        return if (normalized < 0.0) "-$currencySymbol$formatted" else "$currencySymbol$formatted"
    }

    /**
     * Formats an amount based on the active [PrivacyScalerMode] and [currencySymbol].
     */
    fun format(amount: Double, currencySymbol: String = this.currencySymbol): String {
        if (mode == PrivacyScalerMode.MASKED) {
            return "$currencySymbol ••••••"
        }
        val safeAmount = if (!amount.isFinite() || amount == 0.0) 0.0 else amount
        return when (mode) {
            PrivacyScalerMode.NORMAL -> formatScaled(safeAmount, 1.0, currencySymbol)
            PrivacyScalerMode.SCALE_10X -> formatScaled(safeAmount, 10.0, currencySymbol)
            PrivacyScalerMode.SCALE_100X -> formatScaled(safeAmount, 100.0, currencySymbol)
            PrivacyScalerMode.MASKED -> "$currencySymbol ••••••"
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
        val safeAmount = if (!amount.isFinite() || amount == 0.0) 0.0 else amount
        val effectiveAmount = when (mode) {
            PrivacyScalerMode.NORMAL -> safeAmount
            PrivacyScalerMode.SCALE_10X -> safeAmount / 10.0
            PrivacyScalerMode.SCALE_100X -> safeAmount / 100.0
            PrivacyScalerMode.MASKED -> safeAmount
        }
        val normalized = if (effectiveAmount == 0.0) 0.0 else effectiveAmount
        val absVal = abs(normalized)
        val prefix = if (normalized < 0) "-$currencySymbol" else currencySymbol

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

    private fun scaledOrZero(amount: Double): Double {
        if (!amount.isFinite()) return 0.0
        val scaled = when (mode) {
            PrivacyScalerMode.NORMAL -> amount
            PrivacyScalerMode.SCALE_10X -> amount / 10.0
            PrivacyScalerMode.SCALE_100X -> amount / 100.0
            PrivacyScalerMode.MASKED -> amount
        }
        return if (!scaled.isFinite() || abs(scaled) < 0.005) 0.0 else scaled
    }

    /**
     * Formats a signed amount (`+` for positive, `-` for negative, unsigned for zero)
     * without prepending a sign in [PrivacyScalerMode.MASKED] mode.
     */
    fun formatSigned(amount: Double, currencySymbol: String = this.currencySymbol): String {
        if (mode == PrivacyScalerMode.MASKED) return "$currencySymbol ••••••"
        val scaled = scaledOrZero(amount)
        return when {
            scaled > 0.0 -> "+${format(amount, currencySymbol)}"
            scaled < 0.0 -> format(amount, currencySymbol)
            else -> format(0.0, currencySymbol)
        }
    }

    /**
     * Formats a signed overview amount (compact when [useCompactOnCards] is true)
     * without prepending a sign in [PrivacyScalerMode.MASKED] mode.
     */
    fun formatSignedOverview(amount: Double, currencySymbol: String = this.currencySymbol): String {
        if (mode == PrivacyScalerMode.MASKED) return "$currencySymbol ••••••"
        val scaled = scaledOrZero(amount)
        return when {
            scaled > 0.0 -> "+${formatOverview(amount, currencySymbol)}"
            scaled < 0.0 -> formatOverview(amount, currencySymbol)
            else -> formatOverview(0.0, currencySymbol)
        }
    }

    /**
     * Formats a magnitude as an outflow/expense with a leading `-`, avoiding `-0.00`
     * and omitting the sign in [PrivacyScalerMode.MASKED] mode.
     */
    fun formatNegative(amount: Double, currencySymbol: String = this.currencySymbol): String {
        if (mode == PrivacyScalerMode.MASKED) return "$currencySymbol ••••••"
        val mag = abs(amount)
        return if (scaledOrZero(mag) == 0.0) {
            format(0.0, currencySymbol)
        } else {
            "-${format(mag, currencySymbol)}"
        }
    }

    /**
     * Formats a magnitude as a compact/overview outflow with a leading `-`, avoiding `-0.00`
     * and omitting the sign in [PrivacyScalerMode.MASKED] mode.
     */
    fun formatNegativeOverview(
        amount: Double,
        currencySymbol: String = this.currencySymbol
    ): String {
        if (mode == PrivacyScalerMode.MASKED) return "$currencySymbol ••••••"
        val mag = abs(amount)
        return if (scaledOrZero(mag) == 0.0) {
            formatOverview(0.0, currencySymbol)
        } else {
            "-${formatOverview(mag, currencySymbol)}"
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
