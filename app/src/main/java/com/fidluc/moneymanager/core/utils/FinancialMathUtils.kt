package com.fidluc.moneymanager.core.utils

import java.text.DecimalFormat
import kotlin.math.pow
import kotlin.math.round

/**
 * Standardized financial mathematics, precision rounding, and GST calculation utilities.
 * Enforces zero-drift rounding and financial percentage arithmetic.
 */
object FinancialMathUtils {

    private val currencyFormatThreadLocal = object : ThreadLocal<DecimalFormat>() {
        override fun initialValue(): DecimalFormat = DecimalFormat("#,##0.00")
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
     * Formats a financial amount with grouping separators and 2 decimal places.
     * Uses a thread-local DecimalFormat to eliminate lock contention on hot calculation paths.
     */
    fun formatCurrency(amount: Double): String {
        val rounded = roundTo(amount, 2)
        val formatter = currencyFormatThreadLocal.get() ?: DecimalFormat("#,##0.00")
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

}
