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
