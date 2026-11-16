package com.fidluc.moneymanager.core.utils

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import java.util.Calendar

/**
 * Standard Fiscal Year Start Month options.
 */
enum class FiscalYearStartMonth(
    val calendarMonth: Int,
    val displayName: String,
    val regionSummary: String
) {
    APRIL(Calendar.APRIL, "April 1st", "India, UK, Japan, Canada"),
    JANUARY(Calendar.JANUARY, "January 1st", "Calendar Year, USA (Personal), Global"),
    JULY(Calendar.JULY, "July 1st", "Australia, New Zealand, Egypt"),
    OCTOBER(Calendar.OCTOBER, "October 1st", "US Federal, Thailand");

    companion object {
        fun fromName(name: String?): FiscalYearStartMonth {
            if (name.isNullOrBlank()) return APRIL
            return entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: APRIL
        }
    }
}

/**
 * High-performance, immutable Fiscal Year calculation context.
 */
@Immutable
data class FiscalYearContext(
    val startMonth: FiscalYearStartMonth = LocaleCurrencyHelper.getDefaultFiscalYearStartMonth(),
) {
    /**
     * Resolves the Fiscal Year label for a given epoch millis.
     * Examples:
     * - April Start: October 2026 -> "FY 2026-27"; February 2026 -> "FY 2025-26"
     * - January Start: October 2026 -> "FY 2026"
     */
    fun getFiscalYearLabel(timestamp: Long = System.currentTimeMillis()): String {
        val cal = Calendar.getInstance().apply { timeInMillis = timestamp }
        val year = cal.get(Calendar.YEAR)
        val month = cal.get(Calendar.MONTH) // 0-based

        return if (startMonth == FiscalYearStartMonth.JANUARY) {
            "FY $year"
        } else {
            val fyStartYear = if (month >= startMonth.calendarMonth) year else year - 1
            val nextYearShort = (fyStartYear + 1) % 100
            val nextYearStr = if (nextYearShort < 10) "0$nextYearShort" else "$nextYearShort"
            "FY $fyStartYear-$nextYearStr"
        }
    }

    /**
     * Resolves the start and end epoch milliseconds for the Fiscal Year containing the given timestamp.
     */
    fun getFiscalYearRange(timestamp: Long = System.currentTimeMillis()): Pair<Long, Long> {
        val cal = Calendar.getInstance().apply { timeInMillis = timestamp }
        val year = cal.get(Calendar.YEAR)
        val month = cal.get(Calendar.MONTH)

        val fyStartYear = if (startMonth == FiscalYearStartMonth.JANUARY) {
            year
        } else {
            if (month >= startMonth.calendarMonth) year else year - 1
        }

        val startCal = Calendar.getInstance().apply {
            clear()
            set(fyStartYear, startMonth.calendarMonth, 1, 0, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }

        val endCal = Calendar.getInstance().apply {
            clear()
            if (startMonth == FiscalYearStartMonth.JANUARY) {
                set(fyStartYear, Calendar.DECEMBER, 31, 23, 59, 59)
                set(Calendar.MILLISECOND, 999)
            } else {
                val nextYear = fyStartYear + 1
                val endMonth = (startMonth.calendarMonth + 11) % 12
                val maxDay = Calendar.getInstance().apply {
                    clear()
                    set(nextYear, endMonth, 1)
                }.getActualMaximum(Calendar.DAY_OF_MONTH)
                set(nextYear, endMonth, maxDay, 23, 59, 59)
                set(Calendar.MILLISECOND, 999)
            }
        }

        return Pair(startCal.timeInMillis, endCal.timeInMillis)
    }

    /**
     * Calculates the fiscal quarter (1, 2, 3, or 4) for a given timestamp.
     */
    fun getQuarter(timestamp: Long = System.currentTimeMillis()): Int {
        val cal = Calendar.getInstance().apply { timeInMillis = timestamp }
        val month = cal.get(Calendar.MONTH)
        val offset = (month - startMonth.calendarMonth + 12) % 12
        return (offset / 3) + 1
    }

    /**
     * Returns a human-readable date range span (e.g. "01 Apr 2026 — 31 Mar 2027").
     */
    fun getFiscalYearPeriodDescription(timestamp: Long = System.currentTimeMillis()): String {
        val (start, end) = getFiscalYearRange(timestamp)
        return "${DateUtils.formatDate(start, "dd MMM yyyy")} — ${
            DateUtils.formatDate(
                end,
                "dd MMM yyyy"
            )
        }"
    }
}

/**
 * Global CompositionLocal holding the active [FiscalYearContext].
 */
val LocalFiscalYearContext = staticCompositionLocalOf {
    FiscalYearContext()
}
