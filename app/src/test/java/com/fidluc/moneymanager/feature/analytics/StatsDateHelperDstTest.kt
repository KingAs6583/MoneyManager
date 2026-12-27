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
}
