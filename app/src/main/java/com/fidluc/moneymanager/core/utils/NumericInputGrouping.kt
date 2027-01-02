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

    private val SCIENTIFIC_NOTATION_REGEX =
        Regex("""^[+-]?\d+(?:[.,]\d+)?[eE][+-]?\d+$""")

    /**
     * Returns `true` when `input[start until endExclusive]` strictly matches
     * European dot-grouping (`^\d{1,3}(?:\.\d{3})+$`) without regex or allocation.
     */
    private fun isEuropeanDotGrouped(input: String, start: Int, endExclusive: Int): Boolean {
        val len = endExclusive - start
        if (len < 5) return false // Minimum: "1.000"
        var groupDigits = 0
        var dotCount = 0
        for (i in start until endExclusive) {
            val c = input[i]
            when {
                c in '0'..'9' -> {
                    groupDigits++
                    if (groupDigits > 3) return false
                }

                c == '.' -> {
                    if (dotCount == 0) {
                        if (groupDigits !in 1..3) return false
                    } else {
                        if (groupDigits != 3) return false
                    }
                    dotCount++
                    groupDigits = 0
                }

                else -> return false
            }
        }
        return dotCount > 0 && groupDigits == 3
    }

    private fun hasOnlyDigitsOrWhitespaceAfter(input: String, separatorIndex: Int): Boolean {
        for (i in (separatorIndex + 1) until input.length) {
            val c = input[i]
            if (c !in '0'..'9' && !c.isWhitespace()) return false
        }
        return true
    }

    private fun isAllowedCurrencyAffixChar(c: Char): Boolean =
        c.isWhitespace() || c.category == CharCategory.CURRENCY_SYMBOL

    /**
     * Skips leading whitespace, currency symbols, and at most one sign (`+`/`-`).
     * Returns the index of the first ASCII digit, or `-1` if an unexpected character appears.
     */
    private fun findNumericStart(input: String, endExclusive: Int): Int {
        var i = 0
        var seenSign = false
        while (i < endExclusive) {
            val c = input[i]
            when {
                c in '0'..'9' -> return i
                c == '-' || c == '+' -> {
                    if (seenSign) return -1
                    seenSign = true
                    i++
                }

                isAllowedCurrencyAffixChar(c) -> i++
                else -> return -1
            }
        }
        return -1
    }

    /**
     * Returns the exclusive end index of the contiguous ASCII digit span starting at [start],
     * or `-1` if any disallowed trailing character appears (only whitespace, currency symbols,
     * and ISO currency code letters like `EUR`/`USD` are allowed after digits).
     */
    private fun findFractionEnd(input: String, start: Int): Int {
        var i = start
        val len = input.length
        while (i < len && input[i] in '0'..'9') {
            i++
        }
        val fracEnd = i
        while (i < len) {
            val c = input[i]
            if (!isAllowedCurrencyAffixChar(c) && c !in 'A'..'Z' && c !in 'a'..'z') return -1
            i++
        }
        return fracEnd
    }

    /**
     * Returns true when [input] is an in-progress European decimal comma entry
     * (optional sign + 1+ ASCII digits + single `,` + 0..2 ASCII digits), e.g. `"12,"` or `"12,5"`.
     * Zero regex allocations (safe on every keystroke).
     */
    fun isPendingDecimalComma(input: String): Boolean {
        if (input.isEmpty()) return false
        var i = 0
        if (input[0] == '-' || input[0] == '+') {
            i = 1
            if (i >= input.length) return false
        }
        var intDigits = 0
        while (i < input.length && input[i] in '0'..'9') {
            intDigits++
            i++
        }
        if (intDigits == 0 || i >= input.length || input[i] != ',') return false
        i++ // skip ','
        var fracDigits = 0
        while (i < input.length) {
            if (input[i] !in '0'..'9') return false
            fracDigits++
            if (fracDigits > 2) return false
            i++
        }
        return true
    }

    /**
     * Normalizes an active European decimal comma for calculator evaluation (e.g. `"12,5"` -> `"12.5"`,
     * `"12,"` -> `"12."`, `"1.234,50"` -> `"1234.50"`) without stripping valid US/Indian grouping
     * commas such as `"1,234"` or `"12,345"`.
     */
    fun normalizeDecimalCommaForCalculator(input: String): String {
        if (input.isEmpty() || !input.contains(',')) return input
        if (isPendingDecimalComma(input)) {
            return input.replace(',', '.')
        }
        val commaIdx = detectDecimalCommaIndex(
            input = input,
            maxDecimals = 8,
            allowIncomplete = true
        )
        if (commaIdx < 0) return input
        val sb = StringBuilder(input.length)
        val hasDotBeforeComma = input.indexOf('.') in 0 until commaIdx
        for (i in input.indices) {
            val ch = input[i]
            when {
                i == commaIdx -> sb.append('.')
                ch == '.' && hasDotBeforeComma && i < commaIdx -> Unit
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    /**
     * Sanitizes live text-field edits while preserving an active European decimal comma when
     * appending digits (preventing `"12,50"` + `"0"` from turning into `"12500"`).
     * Pasted or fresh grouped values such as `"1,234"` and `"12,345"` still follow
     * [sanitizeDecimalInput].
     */
    fun sanitizeLiveDecimalInput(
        previous: String,
        next: String,
        maxDecimals: Int = 2,
        allowNegative: Boolean = false,
        isReplacementPaste: Boolean = false
    ): String {
        if (maxDecimals <= 0 || isReplacementPaste) {
            return sanitizeDecimalInput(
                next,
                maxDecimals = maxDecimals,
                allowNegative = allowNegative
            )
        }
        if (isPendingDecimalComma(next)) {
            val commaIdx = next.indexOf(',')
            val fracDigits = next.length - commaIdx - 1
            return if (fracDigits <= maxDecimals) {
                next
            } else {
                next.substring(0, commaIdx + 1 + maxDecimals)
            }
        }
        // If user appended digits to an already-accepted pending decimal comma (e.g. "12,50" -> "12,500"),
        // keep the comma and clamp to maxDecimals instead of stripping the comma and scaling by 1000x.
        if (isPendingDecimalComma(previous) && next.startsWith(previous)) {
            val commaIdx = previous.indexOf(',')
            var allDigitsAfter = true
            for (i in previous.length until next.length) {
                if (next[i] !in '0'..'9') {
                    allDigitsAfter = false
                    break
                }
            }
            if (allDigitsAfter) {
                val endIdx = minOf(next.length, commaIdx + 1 + maxDecimals)
                return next.substring(0, endIdx)
            }
        }
        return sanitizeDecimalInput(next, maxDecimals = maxDecimals, allowNegative = allowNegative)
    }

    /**
     * Returns the index of the active European decimal comma in [input], or `-1` when
     * input should be treated as US/Indian format (dot decimal, comma grouping).
     *
     * Zero-regex and allocation-free so it can run on live text-entry hot paths.
     */
    internal fun detectDecimalCommaIndex(
        input: String,
        maxDecimals: Int = 2,
        allowIncomplete: Boolean = true
    ): Int {
        if (maxDecimals <= 0) return -1
        val len = input.length
        var lastDotIdx = -1
        var commaCount = 0
        var lastCommaIdx = -1
        var trailingDigitsAfterComma = 0
        for (i in 0 until len) {
            when (input[i]) {
                '.' -> lastDotIdx = i
                ',' -> {
                    commaCount++
                    lastCommaIdx = i
                    trailingDigitsAfterComma = 0
                }

                in '0'..'9' -> if (commaCount > 0) trailingDigitsAfterComma++
            }
        }
        if (commaCount == 0) return -1
        if (lastDotIdx >= 0) {
            if (lastCommaIdx <= lastDotIdx) return -1
            if (commaCount != 1) return -1
            // Validate European dot-grouping (e.g. "€1.234,50", "-€1.234,50", "1.234,50 EUR") before stripping dots.
            val intStart = findNumericStart(input, lastCommaIdx)
            if (intStart < 0 || !isEuropeanDotGrouped(input, intStart, lastCommaIdx)) return -1
            val fracEnd = findFractionEnd(input, lastCommaIdx + 1)
            if (fracEnd < 0) return -1
            val fracDigits = fracEnd - (lastCommaIdx + 1)
            if (allowIncomplete) {
                return lastCommaIdx
            }
            return if (fracDigits in 1..maxDecimals && fracDigits == trailingDigitsAfterComma) {
                lastCommaIdx
            } else {
                -1
            }
        }
        // Without dots, require at least 1 digit after the comma even when allowIncomplete is true
        // so typing "1,000" keystroke by keystroke does not convert "1," into "1." -> "1.00".
        if (commaCount != 1 ||
            trailingDigitsAfterComma !in 1..2 ||
            trailingDigitsAfterComma > maxDecimals
        ) {
            return -1
        }
        if (allowIncomplete) {
            return if (hasOnlyDigitsOrWhitespaceAfter(input, lastCommaIdx)) lastCommaIdx else -1
        }
        for (i in 0 until lastCommaIdx) {
            val c = input[i]
            if (c !in '0'..'9' && !(i == 0 && (c == '-' || c == '+'))) return -1
        }
        return if (lastCommaIdx > 0 &&
            !(lastCommaIdx == 1 && (input[0] == '-' || input[0] == '+')) &&
            lastCommaIdx + trailingDigitsAfterComma + 1 == len
        ) {
            lastCommaIdx
        } else {
            -1
        }
    }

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
            trimmed
        }
        val len = normalized.length

        // Identify the active decimal separator BEFORE truncating fractional digits.
        val europeanCommaIndex = detectDecimalCommaIndex(
            input = normalized,
            maxDecimals = maxDecimals,
            allowIncomplete = true
        )
        val ignoreAllDots = europeanCommaIndex >= 0 &&
                normalized.indexOf('.') in 0 until europeanCommaIndex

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
