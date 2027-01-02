package com.fidluc.moneymanager.core.utils

import com.fidluc.moneymanager.domain.privacy.NumberScaleSystem
import java.text.DecimalFormatSymbols
import java.util.Locale
import kotlin.math.pow
import kotlin.math.round

/**
 * Standardized financial mathematics, precision rounding, and GST calculation utilities.
 * Enforces zero-drift rounding and financial percentage arithmetic.
 */
object FinancialMathUtils {

    private data class LocaleSeparators(
        val locale: Locale,
        val groupingSep: Char,
        val decimalSep: Char
    )

    @Volatile
    private var cachedSeparators: LocaleSeparators? = null

    private fun currentLocaleSeparators(): LocaleSeparators {
        val locale = Locale.getDefault(Locale.Category.FORMAT)
        val cached = cachedSeparators
        if (cached != null && cached.locale == locale) {
            return cached
        }
        val symbols = DecimalFormatSymbols.getInstance(locale)
        val resolved = LocaleSeparators(
            locale = locale,
            groupingSep = symbols.groupingSeparator,
            decimalSep = symbols.decimalSeparator
        )
        cachedSeparators = resolved
        return resolved
    }

    /**
     * Standard round-half-up utility to prevent IEEE 754 floating-point precision drifts.
     */
    fun roundTo(value: Double, decimals: Int = 2): Double {
        if (value.isNaN() || value.isInfinite()) return 0.0
        val factor = 10.0.pow(decimals)
        return round(value * factor) / factor
    }

    /**
     * Round fiat currency amount to standard 2 decimal places.
     */
    fun roundFiat(value: Double): Double = roundTo(value, 2)

    /**
     * Validates that [value] is finite and strictly greater than 0.0.
     */
    fun requireFinitePositive(value: Double, label: String) {
        require(value.isFinite() && value > 0.0) {
            "$label must be a finite positive number"
        }
    }

    /**
     * Validates that [value] is finite and greater than or equal to 0.0.
     */
    fun requireFiniteNonNegative(value: Double, label: String) {
        require(value.isFinite() && value >= 0.0) {
            "$label must be finite and non-negative"
        }
    }

    /**
     * Parses a user-entered numeric string handling grouping commas (e.g. "1,500", "1,00,000.50")
     * and single European decimal commas (e.g. "300,50").
     * Returns null for blank, malformed, or non-finite inputs (NaN / Infinity).
     */
    fun parseDecimalInput(input: String): Double? {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return null
        val hasComma = ',' in trimmed
        val hasDot = '.' in trimmed
        val decimalCommaIdx = NumericInputGrouping.detectDecimalCommaIndex(
            input = trimmed,
            maxDecimals = 2,
            allowIncomplete = false
        )
        val cleaned = when {
            decimalCommaIdx >= 0 -> {
                val stripped = buildString(trimmed.length) {
                    var seenSign = false
                    var seenDigit = false
                    for (c in trimmed) {
                        when {
                            c in '0'..'9' -> {
                                seenDigit = true
                                append(c)
                            }

                            (c == '-' || c == '+') && !seenSign && !seenDigit -> {
                                seenSign = true
                                append(c)
                            }

                            c == ',' -> append('.')
                            c == '.' && !hasDot -> Unit
                            // Dots in European dot-grouped values are thousands separators.
                            c == '.' -> Unit
                            // Ignore leading/trailing currency symbols, whitespace, and ISO codes
                            // already validated by detectDecimalCommaIndex.
                            else -> Unit
                        }
                    }
                }
                stripped
            }

            hasComma && hasDot -> {
                val lastComma = trimmed.lastIndexOf(',')
                val lastDot = trimmed.lastIndexOf('.')
                if (lastComma > lastDot) return null
                // US / Indian layout: e.g. "1,234.50" or "1,00,000.50"
                if (trimmed.indexOf('.') != lastDot) return null
                trimmed.replace(",", "")
            }
            else -> trimmed.replace(",", "")
        }
        return cleaned.toDoubleOrNull()?.takeIf { it.isFinite() }
    }

    /**
     * Parses [raw] via [parseDecimalInput] and returns the finite value only if it falls within
     * `[min, max]` (inclusive). Returns `null` for blank, non-numeric, non-finite, or out-of-range input.
     */
    fun parseBoundedDecimal(
        raw: String,
        min: Double = 0.0,
        max: Double? = null
    ): Double? {
        val value = parseDecimalInput(raw) ?: return null
        if (!value.isFinite() || value < min || (max != null && value > max)) return null
        return value
    }

    /**
     * Formats a numeric value for editable text inputs without grouping separators or locale commas.
     * Returns an integer string for whole values and up to 2 decimals otherwise.
     */
    fun formatEditableAmount(value: Double): String {
        val rounded = roundFiat(value)
        return if (rounded % 1.0 == 0.0) {
            rounded.toLong().toString()
        } else {
            formatFixed(rounded, 2)
        }
    }

    /**
     * Formats a numeric rate for editable text inputs without grouping separators or trailing zeros.
     */
    fun formatEditableRate(value: Double, decimals: Int = 4): String =
        roundTo(value, decimals).toBigDecimal().stripTrailingZeros().toPlainString()

    /**
     * Formats an editable monetary amount: omits decimals for exact whole numbers and
     * preserves fixed trailing decimals (e.g. "10.50") otherwise.
     */
    fun formatEditableAmount(value: Double, decimals: Int = 2): String =
        if (value % 1.0 == 0.0) {
            value.toLong().toString()
        } else {
            formatFixed(value, decimals)
        }

    /**
     * Formats a financial amount with grouping separators and 2 decimal places using
     * [NumericInputGrouping]'s lock-free, stack-scoped `StringBuilder` engine.
     */
    fun formatCurrency(
        amount: Double,
        scaleSystem: NumberScaleSystem = NumberScaleSystem.INTERNATIONAL,
        groupingSep: Char? = null,
        decimalSep: Char? = null
    ): String {
        val rounded = roundTo(amount, 2)
        val sep = if (groupingSep == null || decimalSep == null) currentLocaleSeparators() else null
        return NumericInputGrouping.formatGroupedAmount(
            amount = rounded,
            scaleSystem = scaleSystem,
            decimals = 2,
            groupingSep = groupingSep ?: sep!!.groupingSep,
            decimalSep = decimalSep ?: sep!!.decimalSep
        )
    }

    /**
     * Result of GST computation.
     */
    data class GstBreakdown(
        val baseAmount: Double,
        val gstPercent: Double,
        val gstAmount: Double,
        val totalAmount: Double
    )

    /**
     * Calculates tax addition on top of a base amount (Exclusive GST).
     * Example: 1000 base + 18% GST -> GST = 180, Total = 1180
     */
    fun calculateGstAddition(baseAmount: Double, gstPercent: Double): GstBreakdown {
        val gstAmount = roundTo(baseAmount * (gstPercent / 100.0), 2)
        val total = roundTo(baseAmount + gstAmount, 2)
        return GstBreakdown(
            baseAmount = roundTo(baseAmount, 2),
            gstPercent = gstPercent,
            gstAmount = gstAmount,
            totalAmount = total
        )
    }

    /**
     * Extracts base amount and GST from a tax-inclusive total (Inclusive GST).
     * Example: 1180 total with 18% GST -> Base = 1000, GST = 180
     */
    fun extractInclusiveGst(totalAmount: Double, gstPercent: Double): GstBreakdown {
        val base = roundTo(totalAmount / (1.0 + (gstPercent / 100.0)), 2)
        val gstAmount = roundTo(totalAmount - base, 2)
        return GstBreakdown(
            baseAmount = base,
            gstPercent = gstPercent,
            gstAmount = gstAmount,
            totalAmount = roundTo(totalAmount, 2)
        )
    }

}
