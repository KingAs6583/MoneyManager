package com.fidluc.moneymanager.core.utils

import android.content.Context
import android.net.Uri
import android.util.Patterns
import androidx.annotation.StringRes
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
            if (!uriString.isNullOrBlank()) Uri.parse(uriString) else null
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
 * Trims the string and converts it to Title Case (First letter capitalized, rest lowercase).
 * Example: "  hello WORLD " -> "Hello World"
 */
fun String.toStandardizedName(): String {
    val trimmed = this.trim()
    if (trimmed.isEmpty()) return ""
    return trimmed.split("\\s+".toRegex()).joinToString(" ") { word ->
        word.lowercase().replaceFirstChar { it.uppercase() }
    }
}
