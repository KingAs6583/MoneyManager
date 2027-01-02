package com.fidluc.moneymanager.feature.reports

import com.fidluc.moneymanager.core.data.portability.DatePreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class FinancialReportsDateRoundTripTest {

    @Test
    fun localMillisToUtcMidnight_preservesLocalCalendarDateAcrossTimeZones() {
        val original = TimeZone.getDefault()
        try {
            listOf("UTC", "Asia/Kolkata", "America/New_York").forEach { tzId ->
                TimeZone.setDefault(TimeZone.getTimeZone(tzId))
                val localStart = Calendar.getInstance().apply {
                    clear()
                    set(2026, Calendar.MARCH, 15, 0, 0, 0)
                    set(Calendar.MILLISECOND, 0)
                }.timeInMillis
                val localEnd = Calendar.getInstance().apply {
                    clear()
                    set(2026, Calendar.MARCH, 31, 23, 59, 59)
                    set(Calendar.MILLISECOND, 999)
                }.timeInMillis

                val startUtc = FinancialReportsViewModel.localMillisToUtcMidnight(localStart)
                val endUtc = FinancialReportsViewModel.localMillisToUtcMidnight(localEnd)

                val utcStartCal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
                    timeInMillis = startUtc
                }
                val utcEndCal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
                    timeInMillis = endUtc
                }

                assertEquals("$tzId start year", 2026, utcStartCal.get(Calendar.YEAR))
                assertEquals("$tzId start month", Calendar.MARCH, utcStartCal.get(Calendar.MONTH))
                assertEquals("$tzId start day", 15, utcStartCal.get(Calendar.DAY_OF_MONTH))
                assertEquals("$tzId start hour", 0, utcStartCal.get(Calendar.HOUR_OF_DAY))

                assertEquals("$tzId end year", 2026, utcEndCal.get(Calendar.YEAR))
                assertEquals("$tzId end month", Calendar.MARCH, utcEndCal.get(Calendar.MONTH))
                assertEquals("$tzId end day", 31, utcEndCal.get(Calendar.DAY_OF_MONTH))
                assertEquals("$tzId end hour", 0, utcEndCal.get(Calendar.HOUR_OF_DAY))
            }
        } finally {
            TimeZone.setDefault(original)
        }
    }

    @Test
    fun localMillisToUtcMidnight_leapDayPreserved() {
        val original = TimeZone.getDefault()
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
            val leapDay = Calendar.getInstance().apply {
                clear()
                set(2028, Calendar.FEBRUARY, 29, 12, 0, 0)
            }.timeInMillis
            val utcCal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
                timeInMillis = FinancialReportsViewModel.localMillisToUtcMidnight(leapDay)
            }
            assertEquals(2028, utcCal.get(Calendar.YEAR))
            assertEquals(Calendar.FEBRUARY, utcCal.get(Calendar.MONTH))
            assertEquals(29, utcCal.get(Calendar.DAY_OF_MONTH))
        } finally {
            TimeZone.setDefault(original)
        }
    }

    @Test
    fun calculateDateRange_janToMar_aprilFyUsesPreviousCalendarYearStart() {
        val feb2026 = Calendar.getInstance().apply {
            clear()
            set(2026, Calendar.FEBRUARY, 15, 10, 0, 0)
        }.timeInMillis
        val (start, end) = FinancialReportsViewModel.calculateDateRange(
            preset = DatePreset.CURRENT_FY,
            customStart = 0L,
            customEnd = 0L,
            fiscalYearStartMonth = "APRIL",
            nowMillis = feb2026
        )
        val calStart = Calendar.getInstance().apply { timeInMillis = start }
        val calEnd = Calendar.getInstance().apply { timeInMillis = end }
        assertEquals(2025, calStart.get(Calendar.YEAR))
        assertEquals(Calendar.APRIL, calStart.get(Calendar.MONTH))
        assertEquals(2026, calEnd.get(Calendar.YEAR))
        assertEquals(Calendar.MARCH, calEnd.get(Calendar.MONTH))
    }

    @Test
    fun calculateDateRange_julyAndOctoberFiscalYears() {
        val aug2026 = Calendar.getInstance().apply {
            clear()
            set(2026, Calendar.AUGUST, 10, 10, 0, 0)
        }.timeInMillis
        val (julStart, julEnd) = FinancialReportsViewModel.calculateDateRange(
            preset = DatePreset.CURRENT_FY,
            customStart = 0L,
            customEnd = 0L,
            fiscalYearStartMonth = "JULY",
            nowMillis = aug2026
        )
        val julStartCal = Calendar.getInstance().apply { timeInMillis = julStart }
        val julEndCal = Calendar.getInstance().apply { timeInMillis = julEnd }
        assertEquals(2026, julStartCal.get(Calendar.YEAR))
        assertEquals(Calendar.JULY, julStartCal.get(Calendar.MONTH))
        assertEquals(2027, julEndCal.get(Calendar.YEAR))
        assertEquals(Calendar.JUNE, julEndCal.get(Calendar.MONTH))

        val (octStart, octEnd) = FinancialReportsViewModel.calculateDateRange(
            preset = DatePreset.CURRENT_FY,
            customStart = 0L,
            customEnd = 0L,
            fiscalYearStartMonth = "OCTOBER",
            nowMillis = aug2026
        )
        val octStartCal = Calendar.getInstance().apply { timeInMillis = octStart }
        val octEndCal = Calendar.getInstance().apply { timeInMillis = octEnd }
        assertEquals(2025, octStartCal.get(Calendar.YEAR))
        assertEquals(Calendar.OCTOBER, octStartCal.get(Calendar.MONTH))
        assertEquals(2026, octEndCal.get(Calendar.YEAR))
        assertEquals(Calendar.SEPTEMBER, octEndCal.get(Calendar.MONTH))
        assertTrue(octEnd > octStart)
    }
}
