package com.fidluc.moneymanager.feature.reports

import org.junit.Assert.assertEquals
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
}
