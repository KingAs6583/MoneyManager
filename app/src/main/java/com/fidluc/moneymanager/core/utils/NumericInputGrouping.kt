package com.fidluc.moneymanager.core.utils

import com.fidluc.moneymanager.domain.privacy.NumberScaleSystem
import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.math.floor

/**
 * Thread-safe, lock-free, GC-friendly numeric input sanitizer and grouping formatter.
 *
 * Uses stack-confined pre-sized [StringBuilder] instances (never shared [StringBuffer],
 * never [java.text.DecimalFormat], and zero regex allocations on hot paths).
 */
object NumericInputGrouping {

    /**
     * Sanitizes a user-typed or pasted numeric string into clean ungrouped ASCII digits
     * with an optional leading `-` and optional single decimal point.
     *
     * Handles:
     * - Currency symbols, whitespace, underscores, and grouping commas (stripped).
     * - Pasted single European decimal comma (e.g. `"300,50"` -> `"300.50"`) when
     *   [maxDecimals] > 0 and no `.` is present.
     * - Enforcing at most one decimal point and at most [maxDecimals] fractional digits.
     */
    private val SCIENTIFIC_NOTATION_REGEX =
        Regex("""^[+-]?\d+(?:[.,]\d+)?[eE][+-]?\d+$""")

    fun sanitizeDecimalInput(
        raw: String,
        maxDecimals: Int = 2,
        allowNegative: Boolean = false
    ): String {
        if (raw.isEmpty()) return ""
        val trimmed = raw.trim()
        val normalized = if (SCIENTIFIC_NOTATION_REGEX.matches(trimmed)) {
            val candidate = trimmed.replace(',', '.')
            runCatching {
                val bd = BigDecimal(candidate)
                if (bd.scale() < -100 || bd.scale() > 100) return ""
                bd.toPlainString()
            }.getOrElse { return "" }
        } else {
            raw
        }
        val len = normalized.length

        // Identify the active decimal separator BEFORE truncating fractional digits.
        var lastDotIdx = -1
        var commaCount = 0
        var lastCommaIdx = -1
        var trailingDigitsAfterComma = 0
        for (i in 0 until len) {
            val ch = normalized[i]
            when {
                ch == '.' -> lastDotIdx = i
                ch == ',' -> {
                    commaCount++
                    lastCommaIdx = i
                    trailingDigitsAfterComma = 0
                }

                ch in '0'..'9' -> if (commaCount > 0) trailingDigitsAfterComma++
            }
        }

        var europeanCommaIndex = -1
        var ignoreAllDots = false
        if (maxDecimals > 0 && commaCount > 0) {
            if (lastDotIdx >= 0 && lastCommaIdx > lastDotIdx) {
                // European grouped decimal (e.g. "1.234,56" or "1.234,")
                var validTail = true
                for (i in (lastCommaIdx + 1) until len) {
                    val c = normalized[i]
                    if (c !in '0'..'9' && !c.isWhitespace()) {
                        validTail = false
                        break
                    }
                }
                if (validTail) {
                    europeanCommaIndex = lastCommaIdx
                    ignoreAllDots = true
                }
            } else if (lastDotIdx < 0 && commaCount == 1 &&
                trailingDigitsAfterComma in 0..2 && trailingDigitsAfterComma <= maxDecimals
            ) {
                // Single decimal comma including incomplete live entry (e.g. "12,", "12,5", "300,50")
                var validTail = true
                for (i in (lastCommaIdx + 1) until len) {
                    val c = normalized[i]
                    if (c !in '0'..'9' && !c.isWhitespace()) {
                        validTail = false
                        break
                    }
                }
                if (validTail) {
                    europeanCommaIndex = lastCommaIdx
                }
            }
        }

        val sb = StringBuilder(len)
        var hasDot = false
        var hasMinus = false
        var decimalsSeen = 0

        for (i in 0 until len) {
            val ch = normalized[i]
            when {
                ch == '-' && allowNegative && !hasMinus && sb.isEmpty() -> {
                    hasMinus = true
                    sb.append('-')
                }

                ch in '0'..'9' -> {
                    if (hasDot) {
                        if (decimalsSeen < maxDecimals) {
                            sb.append(ch)
                            decimalsSeen++
                        }
                    } else {
                        sb.append(ch)
                    }
                }

                (ch == '.' && !ignoreAllDots) || i == europeanCommaIndex -> {
                    if (!hasDot) {
                        hasDot = true
                        if (maxDecimals > 0) sb.append('.')
                    }
                }
            }
        }
        return sb.toString()
    }

    /**
     * Appends the digit slice `src[start until end]` into [out] with grouping separators
     * according to [scaleSystem], without allocating any intermediate substring.
     */
    fun appendGroupedIntegerDigits(
        src: String,
        start: Int,
        end: Int,
        scaleSystem: NumberScaleSystem,
        out: StringBuilder,
        groupingSep: Char = ','
    ) {
        val intLen = end - start
        if (intLen <= 3) {
            out.append(src, start, end)
            return
        }
        if (scaleSystem == NumberScaleSystem.INDIAN) {
            val firstGroupLen = if ((intLen - 3) % 2 == 0) 2 else 1
            var idx = start
            out.append(src, idx, idx + firstGroupLen)
            idx += firstGroupLen
            val lastThreeStart = end - 3
            while (idx < lastThreeStart) {
                out.append(groupingSep)
                out.append(src, idx, idx + 2)
                idx += 2
            }
            out.append(groupingSep)
            out.append(src, idx, end)
        } else {
            val firstGroupLen = ((intLen - 1) % 3) + 1
            var idx = start
            out.append(src, idx, idx + firstGroupLen)
            idx += firstGroupLen
            while (idx < end) {
                out.append(groupingSep)
                out.append(src, idx, idx + 3)
                idx += 3
            }
        }
    }

    /**
     * Counts how many grouping separators are inserted for an integer part of length [intLen].
     */
    fun countSeparatorsForIntLength(intLen: Int, scaleSystem: NumberScaleSystem): Int {
        if (intLen <= 3) return 0
        return if (scaleSystem == NumberScaleSystem.INDIAN) {
            (intLen - 3 + 1) / 2
        } else {
            (intLen - 1) / 3
        }
    }

    /**
     * Returns true if a grouping separator belongs immediately before 0-based digit index
     * [digitIndex] (where `0 < digitIndex < intLen`) within an integer part of length [intLen].
     */
    fun hasSeparatorBeforeDigit(
        digitIndex: Int,
        intLen: Int,
        scaleSystem: NumberScaleSystem
    ): Boolean {
        if (intLen <= 3 || digitIndex <= 0 || digitIndex >= intLen) return false
        val remaining = intLen - digitIndex
        return if (scaleSystem == NumberScaleSystem.INDIAN) {
            remaining == 3 || (remaining > 3 && (remaining - 3) % 2 == 0)
        } else {
            remaining % 3 == 0
        }
    }

    /**
     * Formats a raw numeric string (e.g. `"100000.50"`, `"10000."`, `"-50000"`) with live
     * grouping separators while preserving trailing decimal points and trailing zeros.
     *
     * Returns [raw] untouched (zero allocation) when no separator is needed.
     */
    fun formatGroupedNumberString(
        raw: String,
        scaleSystem: NumberScaleSystem,
        groupingSep: Char = ',',
        decimalSep: Char = '.'
    ): String {
        if (raw.isEmpty()) return raw
        val negOffset = if (raw[0] == '-') 1 else 0
        val dotIndex = raw.indexOf(decimalSep, negOffset)
        val intEnd = if (dotIndex >= 0) dotIndex else raw.length
        val intLen = intEnd - negOffset
        if (intLen <= 3) return raw

        val extraSeps = countSeparatorsForIntLength(intLen, scaleSystem)
        val sb = StringBuilder(raw.length + extraSeps)
        if (negOffset == 1) sb.append('-')
        appendGroupedIntegerDigits(raw, negOffset, intEnd, scaleSystem, sb, groupingSep)
        if (dotIndex >= 0) {
            sb.append(raw, dotIndex, raw.length)
        }
        return sb.toString()
    }

    /**
     * Formats a finite [Double] amount with grouping separators and fixed decimal places
     * using fixed-point `Long` math and a stack-confined [StringBuilder].
     *
     * Zero `DecimalFormat`, zero boxing, 100% thread-safe.
     */
    fun formatGroupedAmount(
        amount: Double,
        scaleSystem: NumberScaleSystem = NumberScaleSystem.INTERNATIONAL,
        decimals: Int = 2,
        groupingSep: Char = ',',
        decimalSep: Char = '.'
    ): String {
        val safeDecimals = decimals.coerceIn(0, 4)
        if (!amount.isFinite()) {
            return if (safeDecimals == 0) "0" else buildString(safeDecimals + 2) {
                append('0')
                append(decimalSep)
                repeat(safeDecimals) { append('0') }
            }
        }

        val isNegative = amount < 0.0
        val absVal = if (isNegative) -amount else amount
        val factor = when (safeDecimals) {
            0 -> 1L
            1 -> 10L
            2 -> 100L
            3 -> 1_000L
            else -> 10_000L
        }
        val scaledDouble = absVal * factor + 0.5 + 1e-9
        val wholeStr: String
        val fracStr: String
        val nonZeroNeg: Boolean
        if (scaledDouble < 4.0e15) {
            val scaled = floor(scaledDouble).toLong()
            val whole = scaled / factor
            val frac = scaled % factor
            wholeStr = whole.toString()
            fracStr = if (safeDecimals > 0) frac.toString() else ""
            nonZeroNeg = isNegative && scaled != 0L
        } else {
            val bd = BigDecimal.valueOf(absVal).setScale(safeDecimals, RoundingMode.HALF_UP)
            val plain = bd.toPlainString()
            val dotIdx = plain.indexOf('.')
            if (dotIdx >= 0) {
                wholeStr = plain.substring(0, dotIdx)
                fracStr = plain.substring(dotIdx + 1)
            } else {
                wholeStr = plain
                fracStr = ""
            }
            nonZeroNeg = isNegative && bd.signum() != 0
        }

        val extraSeps = countSeparatorsForIntLength(wholeStr.length, scaleSystem)
        val capacity = (if (nonZeroNeg) 1 else 0) + wholeStr.length + extraSeps +
                if (safeDecimals > 0) 1 + safeDecimals else 0
        val sb = StringBuilder(capacity)
        if (nonZeroNeg) sb.append('-')
        appendGroupedIntegerDigits(wholeStr, 0, wholeStr.length, scaleSystem, sb, groupingSep)

        if (safeDecimals > 0) {
            sb.append(decimalSep)
            val leadingZeros = safeDecimals - fracStr.length
            repeat(leadingZeros) { sb.append('0') }
            sb.append(fracStr)
        }
        return sb.toString()
    }

    /**
     * Groups every numeric literal inside an arithmetic expression string
     * (e.g. `"100000+5000*2"` -> `"1,00,000+5,000*2"` in [NumberScaleSystem.INDIAN]).
     */
    fun formatGroupedExpression(
        expression: String,
        scaleSystem: NumberScaleSystem,
        groupingSep: Char = ','
    ): String {
        if (expression.length <= 3) return expression
        val len = expression.length
        val sb = StringBuilder(len + len / 3)
        var i = 0
        while (i < len) {
            val ch = expression[i]
            if (ch in '0'..'9') {
                val intStart = i
                while (i < len && expression[i] in '0'..'9') i++
                val intEnd = i
                appendGroupedIntegerDigits(
                    expression,
                    intStart,
                    intEnd,
                    scaleSystem,
                    sb,
                    groupingSep
                )
                if (i < len && expression[i] == '.') {
                    sb.append('.')
                    i++
                    while (i < len && expression[i] in '0'..'9') {
                        sb.append(expression[i])
                        i++
                    }
                }
            } else {
                sb.append(ch)
                i++
            }
        }
        return sb.toString()
    }
}
