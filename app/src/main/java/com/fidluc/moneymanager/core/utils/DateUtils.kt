package com.fidluc.moneymanager.core.utils

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

object DateUtils {

    const val DISPLAY_DATE_FORMAT = "EEE, dd MMM yyyy"
    const val DISPLAY_DATE_TIME_FORMAT = "dd MMM yyyy, HH:mm"
    const val MONTH_YEAR_FORMAT = "MMMM yyyy"

    private val formatters = object : ThreadLocal<MutableMap<String, SimpleDateFormat>>() {
        override fun initialValue(): MutableMap<String, SimpleDateFormat> = mutableMapOf()
    }

    private val reusableDate = object : ThreadLocal<Date>() {
        override fun initialValue(): Date = Date()
    }

    /**
     * Returns a thread-local cached [SimpleDateFormat] for [pattern] and [locale],
     * automatically synced with [TimeZone.getDefault()] to prevent stale timezone formatting.
     */
    fun getFormatter(pattern: String, locale: Locale = Locale.getDefault()): SimpleDateFormat {
        val map = formatters.get() ?: mutableMapOf()
        val cacheKey = "$pattern|${locale.toLanguageTag()}"
        val formatter = map.getOrPut(cacheKey) {
            SimpleDateFormat(pattern, locale)
        }
        val currentTimeZone = TimeZone.getDefault()
        if (formatter.timeZone != currentTimeZone) {
            formatter.timeZone = currentTimeZone
        }
        return formatter
    }

    /**
     * Formats a given epoch millis timestamp into a readable date string without time by default.
     * Uses a thread-local cached SimpleDateFormat and thread-local reusable Date instance
     * to eliminate allocation and GC nursery overhead during high-frequency scrolling.
     */
    fun formatDate(
        timestampMillis: Long,
        pattern: String = DISPLAY_DATE_FORMAT,
        locale: Locale = Locale.getDefault()
    ): String {
        return try {
            val formatter = getFormatter(pattern, locale)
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
     * Formats timestamp using the user's configured date pattern while keeping time appended.
     */
    fun formatDateWithTime(
        timestampMillis: Long,
        datePattern: String = DISPLAY_DATE_FORMAT,
        timePattern: String = "HH:mm",
        locale: Locale = Locale.getDefault()
    ): String {
        return formatDate(timestampMillis, "$datePattern, $timePattern", locale)
    }

    /**
     * Parses a date string into a [Date] using a thread-local cached [SimpleDateFormat]
     * keyed by pattern and locale tag. Returns null if parsing fails.
     */
    fun parseDate(
        dateText: String,
        pattern: String,
        locale: Locale = Locale.getDefault()
    ): Date? {
        return try {
            getFormatter(pattern, locale).parse(dateText)
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Calculates human-readable relative date badge for transactions without heavy allocations.
     */
    fun formatRelativeDate(timestamp: Long): String {
        val now = System.currentTimeMillis()
        val diff = (now - timestamp).coerceAtLeast(0L)
        val seconds = diff / 1000
        val minutes = seconds / 60
        val hours = minutes / 60
        return when (val days = hours / 24) {
            0L -> "Today"
            1L -> "Yesterday"
            in 2L..6L -> "${days}d ago"
            in 7L..29L -> "${days / 7}w ago"
            in 30L..364L -> "${days / 30}mo ago"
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

    /**
     * Converts a UTC-midnight timestamp returned by Material3 DatePicker
     * to local timezone start-of-day (00:00:00.000).
     */
    fun utcPickerMillisToLocalStartOfDay(utcMillis: Long): Long {
        val utc = java.util.Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            timeInMillis = utcMillis
        }
        return java.util.Calendar.getInstance().apply {
            clear()
            set(
                utc.get(java.util.Calendar.YEAR),
                utc.get(java.util.Calendar.MONTH),
                utc.get(java.util.Calendar.DAY_OF_MONTH),
                0, 0, 0
            )
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    /**
     * Converts a UTC-midnight timestamp returned by Material3 DatePicker
     * to local timezone end-of-day (23:59:59.999).
     */
    fun utcPickerMillisToLocalEndOfDay(utcMillis: Long): Long {
        val utc = java.util.Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            timeInMillis = utcMillis
        }
        return java.util.Calendar.getInstance().apply {
            clear()
            set(
                utc.get(java.util.Calendar.YEAR),
                utc.get(java.util.Calendar.MONTH),
                utc.get(java.util.Calendar.DAY_OF_MONTH),
                23, 59, 59
            )
            set(java.util.Calendar.MILLISECOND, 999)
        }.timeInMillis
    }

    /**
     * Converts a local timestamp to UTC-midnight epoch millis for Material3 DatePicker
     * so the picker highlights the exact local calendar day in any timezone.
     */
    fun localMillisToUtcPickerMillis(localMillis: Long): Long {
        val local = java.util.Calendar.getInstance().apply {
            timeInMillis = localMillis
        }
        return java.util.Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(
                local.get(java.util.Calendar.YEAR),
                local.get(java.util.Calendar.MONTH),
                local.get(java.util.Calendar.DAY_OF_MONTH),
                0, 0, 0
            )
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    /**
     * Returns local midnight (00:00:00.000) for the current calendar day.
     */
    fun startOfTodayMillis(): Long {
        return java.util.Calendar.getInstance().apply {
            set(java.util.Calendar.HOUR_OF_DAY, 0)
            set(java.util.Calendar.MINUTE, 0)
            set(java.util.Calendar.SECOND, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    /**
     * Returns inclusive start-of-day (00:00:00.000) and end-of-day (23:59:59.999) epoch millis
     * for the calendar day represented by [calendar] without mutating [calendar].
     */
    fun dayRangeBoundsMillis(calendar: java.util.Calendar): Pair<Long, Long> {
        val cal = calendar.clone() as java.util.Calendar
        cal.set(java.util.Calendar.HOUR_OF_DAY, 0)
        cal.set(java.util.Calendar.MINUTE, 0)
        cal.set(java.util.Calendar.SECOND, 0)
        cal.set(java.util.Calendar.MILLISECOND, 0)
        val start = cal.timeInMillis
        cal.set(java.util.Calendar.HOUR_OF_DAY, 23)
        cal.set(java.util.Calendar.MINUTE, 59)
        cal.set(java.util.Calendar.SECOND, 59)
        cal.set(java.util.Calendar.MILLISECOND, 999)
        return start to cal.timeInMillis
    }

    /**
     * Returns inclusive start-of-month (day 1, 00:00:00.000) and end-of-month (last day, 23:59:59.999)
     * epoch millis for the month represented by [calendar] without mutating [calendar].
     */
    fun monthRangeBoundsMillis(calendar: java.util.Calendar): Pair<Long, Long> {
        val cal = calendar.clone() as java.util.Calendar
        cal.set(java.util.Calendar.DAY_OF_MONTH, 1)
        cal.set(java.util.Calendar.HOUR_OF_DAY, 0)
        cal.set(java.util.Calendar.MINUTE, 0)
        cal.set(java.util.Calendar.SECOND, 0)
        cal.set(java.util.Calendar.MILLISECOND, 0)
        val start = cal.timeInMillis
        cal.set(
            java.util.Calendar.DAY_OF_MONTH,
            cal.getActualMaximum(java.util.Calendar.DAY_OF_MONTH)
        )
        cal.set(java.util.Calendar.HOUR_OF_DAY, 23)
        cal.set(java.util.Calendar.MINUTE, 59)
        cal.set(java.util.Calendar.SECOND, 59)
        cal.set(java.util.Calendar.MILLISECOND, 999)
        return start to cal.timeInMillis
    }

    data class DueDateStatus(
        val label: String,
        val isOverdue: Boolean,
        val daysDiff: Int
    )

    /**
     * Computes a structured due-date status relative to local calendar-day midnight
     * (avoiding off-by-one truncation errors), falling back to [pattern] beyond 7 days.
     */
    fun formatDueDateStatus(
        timestamp: Long?,
        pattern: String = "dd MMM yyyy",
        nowMillis: Long = System.currentTimeMillis()
    ): DueDateStatus {
        if (timestamp == null || timestamp == 0L) {
            return DueDateStatus(label = "No Due Date", isOverdue = false, daysDiff = Int.MAX_VALUE)
        }
        val todayCal = java.util.Calendar.getInstance().apply {
            timeInMillis = nowMillis
            set(java.util.Calendar.HOUR_OF_DAY, 0)
            set(java.util.Calendar.MINUTE, 0)
            set(java.util.Calendar.SECOND, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        val targetCal = java.util.Calendar.getInstance().apply {
            timeInMillis = timestamp
            set(java.util.Calendar.HOUR_OF_DAY, 0)
            set(java.util.Calendar.MINUTE, 0)
            set(java.util.Calendar.SECOND, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        val diffDays = Math.round(
            (targetCal.timeInMillis - todayCal.timeInMillis) / 86_400_000.0
        ).toInt()
        val label = when {
            diffDays < 0 -> "Overdue by ${-diffDays}d"
            diffDays == 0 -> "Due Today"
            diffDays == 1 -> "Due Tomorrow"
            diffDays <= 7 -> "Due in ${diffDays}d"
            else -> "Due ${formatDate(timestamp, pattern)}"
        }
        return DueDateStatus(
            label = label,
            isOverdue = diffDays < 0,
            daysDiff = diffDays
        )
    }

    /**
     * Formats a due date timestamp relative to local calendar-day midnight (avoiding off-by-one
     * truncation errors), falling back to the user's configured [pattern] beyond 7 days.
     */
    fun formatDueDate(
        timestamp: Long?,
        pattern: String = "dd MMM yyyy",
        nowMillis: Long = System.currentTimeMillis()
    ): String = formatDueDateStatus(timestamp, pattern, nowMillis).label

    /**
     * Formats an epoch timestamp for safe ASCII filenames using [Locale.US].
     * Defaults to `"yyyyMMdd_HHmm"`, or `"yyyyMMdd_HHmmss"` when [includeSeconds] is true.
     */
    fun formatFileTimestamp(
        timestampMillis: Long = System.currentTimeMillis(),
        includeSeconds: Boolean = false
    ): String {
        val pattern = if (includeSeconds) "yyyyMMdd_HHmmss" else "yyyyMMdd_HHmm"
        return formatDate(timestampMillis, pattern, Locale.US)
    }
}
