package com.fidluc.moneymanager.feature.analytics

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class StatsDateHelperDstTest {

    @Test
    fun computePeriodBoundary_springForwardMarch_countsAll31Days() {
        val original = TimeZone.getDefault()
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("America/New_York"))
            val midMarch = Calendar.getInstance().apply {
                clear()
                set(2026, Calendar.MARCH, 20, 12, 0, 0)
            }.timeInMillis

            val boundary = StatsDateHelper.computePeriodBoundary(
                preset = SplitPeriodPreset.MONTH,
                offset = 0,
                comparisonBaseline = ComparisonBaseline.PREV_PERIOD,
                nowMillis = midMarch
            )

            assertEquals(31, boundary.daysCount)
            assertEquals(20, boundary.elapsedDays)
        } finally {
            TimeZone.setDefault(original)
        }
    }

    @Test
    fun computePeriodBoundary_customAcrossFallBack_usesCalendarDays() {
        val original = TimeZone.getDefault()
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("America/New_York"))
            val start = Calendar.getInstance().apply {
                clear()
                set(2026, Calendar.NOVEMBER, 1, 0, 0, 0)
            }.timeInMillis
            val end = Calendar.getInstance().apply {
                clear()
                set(2026, Calendar.NOVEMBER, 7, 23, 59, 59)
            }.timeInMillis

            val boundary = StatsDateHelper.computePeriodBoundary(
                preset = SplitPeriodPreset.CUSTOM,
                offset = 0,
                comparisonBaseline = ComparisonBaseline.PREV_PERIOD,
                customStart = start,
                customEnd = end,
                nowMillis = end + 86_400_000L
            )

            assertEquals(7, boundary.daysCount)
            val prevStartCal =
                Calendar.getInstance().apply { timeInMillis = boundary.prevStartTime }
            assertEquals(2026, prevStartCal.get(Calendar.YEAR))
            assertEquals(Calendar.OCTOBER, prevStartCal.get(Calendar.MONTH))
            assertEquals(25, prevStartCal.get(Calendar.DAY_OF_MONTH))
        } finally {
            TimeZone.setDefault(original)
        }
    }

    @Test
    fun computePeriodBoundary_lastYearOnLeapDay_returnsNormalizedMidnightBounds() {
        val original = TimeZone.getDefault()
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("America/New_York"))
            val leapStart = Calendar.getInstance().apply {
                clear()
                set(2024, Calendar.FEBRUARY, 29, 0, 0, 0)
            }.timeInMillis
            val leapEnd = Calendar.getInstance().apply {
                clear()
                set(2024, Calendar.FEBRUARY, 29, 23, 59, 59)
            }.timeInMillis

            val boundary = StatsDateHelper.computePeriodBoundary(
                preset = SplitPeriodPreset.CUSTOM,
                offset = 0,
                comparisonBaseline = ComparisonBaseline.LAST_YEAR,
                customStart = leapStart,
                customEnd = leapEnd,
                nowMillis = leapEnd + 86_400_000L
            )

            val prevStart = Calendar.getInstance().apply { timeInMillis = boundary.prevStartTime }
            val prevEnd = Calendar.getInstance().apply { timeInMillis = boundary.prevEndTime }
            assertEquals(2023, prevStart.get(Calendar.YEAR))
            assertEquals(0, prevStart.get(Calendar.HOUR_OF_DAY))
            assertEquals(0, prevStart.get(Calendar.MINUTE))
            assertEquals(23, prevEnd.get(Calendar.HOUR_OF_DAY))
            assertEquals(59, prevEnd.get(Calendar.MINUTE))
            assertEquals(999, prevEnd.get(Calendar.MILLISECOND))
        } finally {
            TimeZone.setDefault(original)
        }
    }

    @Test
    fun formatCompareLabel_sameYearOmitsYear_crossYearIncludesYear() {
        val jan2026 = Calendar.getInstance().apply {
            clear()
            set(2026, Calendar.JANUARY, 1, 12, 0, 0)
        }.timeInMillis
        val feb2026 = Calendar.getInstance().apply {
            clear()
            set(2026, Calendar.FEBRUARY, 1, 12, 0, 0)
        }.timeInMillis
        val dec2025 = Calendar.getInstance().apply {
            clear()
            set(2025, Calendar.DECEMBER, 1, 12, 0, 0)
        }.timeInMillis

        val sameYear = StatsDateHelper.formatCompareLabel(jan2026, feb2026, jan2026, feb2026)
        assertEquals("1 Jan-1 Feb", sameYear)

        val crossYear = StatsDateHelper.formatCompareLabel(jan2026, feb2026, dec2025, dec2025)
        assertEquals("1 Jan '26-1 Feb '26", crossYear)
    }
}
