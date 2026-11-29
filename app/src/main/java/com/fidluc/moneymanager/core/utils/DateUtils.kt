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

    private val formatters = ThreadLocal.withInitial {
        mutableMapOf<String, SimpleDateFormat>()
    }

    private val reusableDate = ThreadLocal.withInitial {
        Date()
    }

    /**
     * Formats a given epoch millis timestamp into a readable date string without time by default.
     * Uses a thread-local cached SimpleDateFormat and thread-local reusable Date instance
     * to eliminate allocation and GC nursery overhead during high-frequency scrolling.
     */
    fun formatDate(timestampMillis: Long, pattern: String = DISPLAY_DATE_FORMAT): String {
        return try {
            val map = formatters.get() ?: mutableMapOf()
            val formatter = map.getOrPut(pattern) {
                SimpleDateFormat(pattern, Locale.getDefault())
            }
            val date = reusableDate.get() ?: Date()
            date.time = timestampMillis
            formatter.format(date)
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
            val map = formatters.get() ?: mutableMapOf()
            val formatter = map.getOrPut(pattern) {
                SimpleDateFormat(pattern, Locale.getDefault())
            }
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

    /**
     * Calculates human-readable relative date badge for transactions without heavy allocations.
     */
    fun formatRelativeDate(timestamp: Long): String {
        val now = System.currentTimeMillis()
        val diff = (now - timestamp).coerceAtLeast(0L)
        val seconds = diff / 1000
        val minutes = seconds / 60
        val hours = minutes / 60
        val days = hours / 24

        return when {
            days == 0L -> "Today"
            days == 1L -> "Yesterday"
            days in 2L..6L -> "${days}d ago"
            days in 7L..29L -> "${days / 7}w ago"
            days in 30L..364L -> "${days / 30}mo ago"
            else -> "${days / 365}y ago"
        }
    }

    /**
     * Calculates the number of days until a specific day of the month (e.g. credit card payment due day),
     * safely handling month boundary rollovers.
     * Returns -1 if targetDay is invalid.
     */
    fun daysUntilDayOfMonth(
        targetDay: Int,
        nowCal: java.util.Calendar = java.util.Calendar.getInstance()
    ): Int {
        if (targetDay <= 0) return -1
        val today = nowCal.get(java.util.Calendar.DAY_OF_MONTH)
        val maxThisMonth = nowCal.getActualMaximum(java.util.Calendar.DAY_OF_MONTH)
        val clampedTarget = targetDay.coerceAtMost(maxThisMonth)
        return if (clampedTarget >= today) {
            clampedTarget - today
        } else {
            val daysRemainingThisMonth = maxThisMonth - today
            daysRemainingThisMonth + targetDay
        }
    }
}
