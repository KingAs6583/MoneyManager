package com.fidluc.moneymanager.core.utils

import java.text.DecimalFormat
import kotlin.math.pow
import kotlin.math.round

/**
 * Standardized financial mathematics, precision rounding, and GST calculation utilities.
 * Enforces zero-drift rounding and financial percentage arithmetic.
 */
object FinancialMathUtils {

    private val currencyFormatThreadLocal = ThreadLocal.withInitial {
        DecimalFormat("#,##0.00")
    }
    private val cryptoOrUnitFormatThreadLocal = ThreadLocal.withInitial {
        DecimalFormat("#,##0.0000")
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
     * Formats a financial amount with grouping separators and 2 decimal places.
     * Uses a thread-local DecimalFormat to eliminate lock contention on hot calculation paths.
     */
    fun formatCurrency(amount: Double): String {
        val rounded = roundTo(amount, 2)
        val formatter = currencyFormatThreadLocal.get() ?: DecimalFormat("#,##0.00")
        return formatter.format(rounded)
    }

    /**
     * Formats unit asset quantity (e.g. gold grams, stock lots, crypto units) up to 4 decimal places.
     * Uses a thread-local DecimalFormat to eliminate lock contention on hot calculation paths.
     */
    fun formatUnits(units: Double): String {
        val rounded = roundTo(units, 4)
        val formatter = cryptoOrUnitFormatThreadLocal.get() ?: DecimalFormat("#,##0.0000")
        return formatter.format(rounded)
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

    /**
     * Evaluates financial arithmetic expressions supporting +, -, ×, ÷, and financial % additions.
     * Examples:
     * - "1000 + 18%" -> 1180.0
     * - "1000 - 10%" -> 900.0
     * - "500 + 45 * 2" -> 590.0
     */
    fun evaluateExpression(expression: String): Double? {
        val sanitized = expression
            .replace("×", "*")
            .replace("÷", "/")
            .replace(",", "")
            .replace(" ", "")
            .trim()
        if (sanitized.isEmpty()) return null

        return try {
            val parser = FinancialExpressionParser(sanitized)
            val result = parser.parseExpression()
            if (parser.hasNext() || result.isInfinite() || result.isNaN()) null else roundTo(result, 2)
        } catch (_: Exception) {
            null
        }
    }

    private class FinancialExpressionParser(private val input: String) {
        private var pos = 0
        private var lastWasPercent = false

        fun hasNext(): Boolean = pos < input.length
        private fun peek(): Char? = if (hasNext()) input[pos] else null
        private fun next(): Char = input[pos++]

        fun parseExpression(): Double {
            var value = parseTerm()
            while (hasNext()) {
                when (peek()) {
                    '+' -> {
                        next()
                        lastWasPercent = false
                        val term = parseTerm()
                        value = if (lastWasPercent) {
                            value + (value * term)
                        } else {
                            value + term
                        }
                    }
                    '-' -> {
                        next()
                        lastWasPercent = false
                        val term = parseTerm()
                        value = if (lastWasPercent) {
                            value - (value * term)
                        } else {
                            value - term
                        }
                    }
                    else -> return value
                }
            }
            return value
        }

        private fun parseTerm(): Double {
            var value = parseFactor()
            while (hasNext()) {
                when (peek()) {
                    '*' -> {
                        next()
                        lastWasPercent = false
                        value *= parseFactor()
                    }
                    '/' -> {
                        next()
                        lastWasPercent = false
                        val divisor = parseFactor()
                        if (divisor == 0.0) throw ArithmeticException("Divide by zero")
                        value /= divisor
                    }
                    else -> return value
                }
            }
            return value
        }

        private fun parseFactor(): Double {
            if (!hasNext()) throw IllegalArgumentException("Unexpected end")
            if (peek() == '+') { next(); return parseFactor() }
            if (peek() == '-') { next(); return -parseFactor() }
            if (peek() == '(') {
                next()
                val value = parseExpression()
                if (peek() == ')') next()
                return value
            }

            val start = pos
            while (hasNext() && (peek()!!.isDigit() || peek() == '.')) {
                next()
            }
            if (start == pos) throw IllegalArgumentException("Expected number")
            var num = input.substring(start, pos).toDouble()

            // Check if followed by %
            if (hasNext() && peek() == '%') {
                next()
                lastWasPercent = true
                num /= 100.0
            } else {
                lastWasPercent = false
            }

            return num
        }
    }
}
