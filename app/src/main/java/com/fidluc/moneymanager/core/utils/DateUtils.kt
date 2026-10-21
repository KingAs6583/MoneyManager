package com.fidluc.moneymanager.core.utils

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object DateUtils {

    const val DISPLAY_DATE_FORMAT = "EEE, dd MMM yyyy"
    const val DISPLAY_DATE_TIME_FORMAT = "dd MMM yyyy, HH:mm"
    const val SHORT_DATE_FORMAT = "dd MMM"
    const val MONTH_YEAR_FORMAT = "MMMM yyyy"
    private const val DEFAULT_DATE_FORMAT = "yyyy-MM-dd"

    /**
     * Formats a given epoch millis timestamp into a readable date string without time by default.
     */
    fun formatDate(timestampMillis: Long, pattern: String = DISPLAY_DATE_FORMAT): String {
        return try {
            val formatter = SimpleDateFormat(pattern, Locale.getDefault())
            formatter.format(Date(timestampMillis))
        } catch (e: Exception) {
            AppLogger.e("DateUtils", "Error formatting date", e)
            ""
        }
    }

    /**
     * Formats timestamp into standard display date (e.g. "24 Oct 2026").
     */
    fun formatDisplayDate(timestampMillis: Long): String {
        return formatDate(timestampMillis, DISPLAY_DATE_FORMAT)
    }

    /**
     * Formats timestamp into display date with time if explicitly required.
     */
    fun formatDateTime(timestampMillis: Long): String {
        return formatDate(timestampMillis, DISPLAY_DATE_TIME_FORMAT)
    }

    /**
     * Formats timestamp into short date (e.g. "24 Oct").
     */
    fun formatShortDate(timestampMillis: Long): String {
        return formatDate(timestampMillis, SHORT_DATE_FORMAT)
    }

    /**
     * Formats timestamp into Month Year (e.g. "October 2026").
     */
    fun formatMonthYear(timestampMillis: Long): String {
        return formatDate(timestampMillis, MONTH_YEAR_FORMAT)
    }

    /**
     * Parses a date string into epoch milliseconds (Long) using the given pattern.
     */
    fun parseDate(dateStr: String, pattern: String = DEFAULT_DATE_FORMAT): Long {
        return try {
            val formatter = SimpleDateFormat(pattern, Locale.getDefault())
            val date = formatter.parse(dateStr)
            date?.time ?: 0L
        } catch (e: Exception) {
            AppLogger.e("DateUtils", "Error parsing date string: $dateStr", e)
            0L
        }
    }

    /**
     * Returns current epoch milliseconds.
     */
    fun getCurrentTimestamp(): Long = System.currentTimeMillis()
}
