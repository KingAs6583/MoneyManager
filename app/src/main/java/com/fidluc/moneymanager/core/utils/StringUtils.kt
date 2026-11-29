package com.fidluc.moneymanager.core.utils

import android.content.Context
import android.net.Uri
import android.util.Patterns
import androidx.annotation.StringRes
import androidx.core.net.toUri
import java.util.Locale

object StringUtils {

    /**
     * Trims whitespace and converts to lowercase using default locale.
     */
    fun sanitizeToLowerCase(input: String?): String {
        return input?.trim()?.lowercase(Locale.getDefault()) ?: ""
    }

    /**
     * Trims whitespace and converts to uppercase using default locale.
     */
    fun sanitizeToUpperCase(input: String?): String {
        return input?.trim()?.uppercase(Locale.getDefault()) ?: ""
    }

    /**
     * Capitalizes the first letter of the string.
     */
    fun capitalizeFirstLetter(input: String?): String {
        if (input.isNullOrBlank()) return ""
        val trimmed = input.trim()
        return trimmed.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.getDefault()) else it.toString() }
    }

    /**
     * Removes special characters, retaining alphanumeric characters and spaces.
     */
    fun removeSpecialCharacters(input: String?): String {
        if (input.isNullOrEmpty()) return ""
        return input.replace(Regex("[^A-Za-z0-9 ]"), "")
    }

    /**
     * Slugifies a string (e.g. "Hello World!" -> "hello-world").
     */
    fun slugify(input: String?): String {
        if (input.isNullOrBlank()) return ""
        return input.trim()
            .lowercase(Locale.getDefault())
            .replace(Regex("[^a-z0-9\\s-]"), "")
            .replace(Regex("\\s+"), "-")
    }

    /**
     * Validates if a string is a valid URL.
     */
    fun isValidUrl(url: String?): Boolean {
        return !url.isNullOrBlank() && Patterns.WEB_URL.matcher(url).matches()
    }

    /**
     * Validates if a string is a valid email address.
     */
    fun isValidEmail(email: String?): Boolean {
        return !email.isNullOrBlank() && Patterns.EMAIL_ADDRESS.matcher(email).matches()
    }

    /**
     * Safely parses a string into a Uri object.
     */
    fun parseUri(uriString: String?): Uri? {
        return try {
            if (!uriString.isNullOrBlank()) uriString.toUri() else null
        } catch (e: Exception) {
            AppLogger.e("StringUtils", "Error parsing URI: $uriString", e)
            null
        }
    }

    /**
     * Masks sensitive strings (e.g. account numbers, IDs) leaving only the last N characters visible.
     * Example: "123456789012" with visibleChars = 4 -> "********9012"
     */
    fun maskSensitiveString(input: String?, visibleChars: Int = 4, maskChar: Char = '*'): String {
        if (input.isNullOrBlank()) return ""
        val trimmed = input.trim()
        if (trimmed.length <= visibleChars) return trimmed
        
        val maskedPart = "".padStart(trimmed.length - visibleChars, maskChar)
        val visiblePart = trimmed.takeLast(visibleChars)
        return maskedPart + visiblePart
    }

    /**
     * Completely masks a string (e.g. passwords, secret keys, pins) by replacing every character.
     * Example: "1000" -> "****"
     */
    fun maskFully(input: String?, maskChar: Char = '*'): String {
        if (input.isNullOrBlank()) return ""
        return "".padStart(input.length, maskChar)
    }

    /**
     * Masks an email address for privacy (e.g., "johndoe@gmail.com" -> "jo*****@gmail.com").
     */
    fun maskEmail(email: String?): String {
        if (email.isNullOrBlank() || !isValidEmail(email)) return email ?: ""
        val parts = email.split("@")
        if (parts.size != 2) return email
        
        val name = parts[0]
        val domain = parts[1]
        val maskedName = if (name.length <= 2) {
            name.map { '*' }.joinToString("")
        } else {
            name.take(2) + "".padStart(name.length - 2, '*')
        }
        return "$maskedName@$domain"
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

    /**
     * Reads a formatted string resource with arguments safely using Context.
     */
    fun getFormattedString(context: Context, @StringRes resId: Int, vararg formatArgs: Any): String {
        return try {
            context.getString(resId, *formatArgs)
        } catch (e: Exception) {
            AppLogger.e("StringUtils", "Error reading formatted string resource ID: $resId", e)
            ""
        }
    }
}

/**
 * Trims leading/trailing whitespace, collapses internal multiple spaces,
 * and converts the string to Title Case while intelligently preserving all-caps
 * acronyms (e.g. "HDFC", "GST", "TDS", "SBI", "USD").
 *
 * Examples:
 * - "  hello   world  " -> "Hello World"
 * - "hdfc bank" -> "Hdfc Bank"
 * - "HDFC bank" -> "HDFC Bank" (preserves all-caps acronym)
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

        // 1. If word is all-caps acronym of 2+ chars (e.g. "HDFC", "GST", "TDS", "SBI", "USD"), preserve it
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
 * Fast Title Case display helper.
 */
fun String.toDisplayTitleCase(): String {
    if (isEmpty()) return this
    return toStandardizedName()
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
