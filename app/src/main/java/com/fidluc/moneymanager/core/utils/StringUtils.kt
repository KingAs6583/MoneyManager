package com.fidluc.moneymanager.core.utils

import android.content.Context
import android.util.Patterns
import androidx.annotation.StringRes
import java.util.Locale

object StringUtils {

    /**
     * Validates if a string is a valid email address.
     */
    fun isValidEmail(email: String?): Boolean {
        return !email.isNullOrBlank() && Patterns.EMAIL_ADDRESS.matcher(email).matches()
    }

    /**
     * Reads a string resource safely using Context.
     */
    fun getString(context: Context, @StringRes resId: Int): String {
        return try {
            context.getString(resId)
        } catch (e: Exception) {
            AppLogger.e("StringUtils", "Error reading string resource ID: $resId", e)
            ""
        }
    }
}

/**
 * Trims leading/trailing whitespace, collapses internal multiple spaces,
 * and converts the string to Title Case while intelligently preserving all-caps
 * acronyms (e.g. "BANK", "GST", "TDS", "USD").
 *
 * Examples:
 * - "  hello   world  " -> "Hello World"
 * - "bank account" -> "Bank Account"
 * - "BANK account" -> "BANK Account" (preserves all-caps acronym)
 * - "iphone 15" -> "Iphone 15"
 * - "iPhone 15" -> "Iphone 15"
 */
private val WHITESPACE_REGEX = Regex("\\s+")
private val FTS_STRIP_REGEX = Regex("[*\"'^]")
private val FTS_SPACE_REGEX = Regex("[():;\\-/,\\\\]")

fun String.toStandardizedName(): String {
    val trimmed = this.trim()
    if (trimmed.isEmpty()) return ""

    val words = trimmed.split(WHITESPACE_REGEX)
    val sb = StringBuilder(trimmed.length)

    for (word in words) {
        if (word.isEmpty()) continue
        if (sb.isNotEmpty()) sb.append(' ')

        // 1. If word is all-caps acronym of 2+ chars (e.g. "BANK", "GST", "TDS", "USD"), preserve it
        if (word.length > 1 && word.all { it.isUpperCase() || !it.isLetter() }) {
            sb.append(word)
        } else {
            sb.append(
                word.lowercase(Locale.getDefault()).replaceFirstChar {
                    if (it.isLowerCase()) it.titlecase(Locale.getDefault()) else it.toString()
                }
            )
        }
    }
    return sb.toString()
}

/**
 * Trims leading/trailing whitespace, collapses internal multiple spaces,
 * and capitalizes the first letter of the first word (Sentence Case).
 * Preserves the casing of all subsequent words and acronyms.
 *
 * Examples:
 * - "dinner with alex at dmart" -> "Dinner with alex at dmart"
 * - "bought gold with 3% GST" -> "Bought gold with 3% GST"
 * - "  monthly salary credit  " -> "Monthly salary credit"
 */
fun String.toSentenceCase(): String {
    val trimmed = this.trim()
    if (trimmed.isEmpty()) return ""

    val collapsed = if (trimmed.contains("  ")) {
        trimmed.replace(WHITESPACE_REGEX, " ")
    } else {
        trimmed
    }

    return collapsed.replaceFirstChar {
        if (it.isLowerCase()) it.titlecase(Locale.getDefault()) else it.toString()
    }
}

/**
 * Fast zero-allocation UI display helper for Sentence Case.
 * If the string already starts with an uppercase character, returns `this` immediately
 * without allocating a new String object.
 */
fun String.toDisplaySentenceCase(): String {
    if (isEmpty() || !this[0].isLowerCase()) return this
    return replaceFirstChar { it.titlecase(Locale.getDefault()) }
}

/**
 * Sanitizes and formats a search query for SQLite FTS4 / FTS5 queries.
 * - Strips dangerous FTS control characters (*, ", ', (, ), :, -, ^).
 * - Splits into whitespace-delimited tokens.
 * - Formats each word with a trailing prefix wildcard (*): "coff sh" -> "coff* sh*".
 * - Returns "" if the query contains no valid alphanumeric search terms.
 */
fun String.toFtsQuery(): String {
    val sanitized = this
        .replace(FTS_STRIP_REGEX, "")
        .replace(FTS_SPACE_REGEX, " ")
        .trim()
    if (sanitized.isEmpty()) return ""

    val words = sanitized.split(WHITESPACE_REGEX).filter { it.isNotBlank() }
    if (words.isEmpty()) return ""

    return words.joinToString(" ") { "$it*" }
}

/**
 * Fast, Locale.US-compatible fixed-decimal formatter that avoids String.format overhead.
 * Supports 0, 1, or 2 decimal places (falls back safely for non-finite or very large values).
 */
fun formatFixed(value: Double, decimals: Int = 2): String {
    if (!value.isFinite() || kotlin.math.abs(value) >= 1e15) {
        return String.format(Locale.US, "%.${decimals}f", value)
    }
    val factor = when (decimals) {
        0 -> 1L
        1 -> 10L
        2 -> 100L
        else -> return String.format(Locale.US, "%.${decimals}f", value)
    }
    val scaled = kotlin.math.floor(kotlin.math.abs(value) * factor + 0.5 + 1e-9).toLong()
    val isNegative = value < 0.0 && scaled > 0L
    if (decimals == 0) {
        return if (isNegative) "-$scaled" else scaled.toString()
    }
    val whole = scaled / factor
    val frac = scaled % factor
    return buildString(16) {
        if (isNegative) append('-')
        append(whole)
        append('.')
        if (decimals == 2 && frac < 10L) append('0')
        append(frac)
    }
}

/**
 * Signed Locale.US-compatible fixed-decimal formatter matching String.format("%+.Nf", value).
 */
fun formatFixedSigned(value: Double, decimals: Int = 2): String {
    if (!value.isFinite() || kotlin.math.abs(value) >= 1e15) {
        return String.format(Locale.US, "%+.${decimals}f", value)
    }
    val formatted = formatFixed(value, decimals)
    if (formatted.startsWith('-')) return formatted
    val hasNegativeSign = value < 0.0 ||
            java.lang.Double.doubleToRawLongBits(value) == java.lang.Double.doubleToRawLongBits(-0.0)
    return if (hasNegativeSign) "-$formatted" else "+$formatted"
}
