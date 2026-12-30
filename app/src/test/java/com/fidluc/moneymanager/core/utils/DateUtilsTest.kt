package com.fidluc.moneymanager.core.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.Locale

class DateUtilsTest {

    @Test
    fun dayRangeBoundsMillis_coversFullLocalDayWithoutMutatingInput() {
        val cal = Calendar.getInstance().apply {
            set(2026, Calendar.MAY, 15, 14, 37, 22)
            set(Calendar.MILLISECOND, 555)
        }
        val originalMillis = cal.timeInMillis

        val (start, end) = DateUtils.dayRangeBoundsMillis(cal)

        assertEquals(originalMillis, cal.timeInMillis)
        val startCal = Calendar.getInstance().apply { timeInMillis = start }
        val endCal = Calendar.getInstance().apply { timeInMillis = end }
        assertEquals(2026, startCal.get(Calendar.YEAR))
        assertEquals(Calendar.MAY, startCal.get(Calendar.MONTH))
        assertEquals(15, startCal.get(Calendar.DAY_OF_MONTH))
        assertEquals(0, startCal.get(Calendar.HOUR_OF_DAY))
        assertEquals(0, startCal.get(Calendar.MINUTE))
        assertEquals(0, startCal.get(Calendar.SECOND))
        assertEquals(0, startCal.get(Calendar.MILLISECOND))

        assertEquals(2026, endCal.get(Calendar.YEAR))
        assertEquals(Calendar.MAY, endCal.get(Calendar.MONTH))
        assertEquals(15, endCal.get(Calendar.DAY_OF_MONTH))
        assertEquals(23, endCal.get(Calendar.HOUR_OF_DAY))
        assertEquals(59, endCal.get(Calendar.MINUTE))
        assertEquals(59, endCal.get(Calendar.SECOND))
        assertEquals(999, endCal.get(Calendar.MILLISECOND))
    }

    @Test
    fun monthRangeBoundsMillis_handlesLeapAndNonLeapFebruary() {
        val nonLeap = Calendar.getInstance().apply {
            set(2026, Calendar.FEBRUARY, 10, 12, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val (nlStart, nlEnd) = DateUtils.monthRangeBoundsMillis(nonLeap)
        val nlStartCal = Calendar.getInstance().apply { timeInMillis = nlStart }
        val nlEndCal = Calendar.getInstance().apply { timeInMillis = nlEnd }
        assertEquals(1, nlStartCal.get(Calendar.DAY_OF_MONTH))
        assertEquals(28, nlEndCal.get(Calendar.DAY_OF_MONTH))
        assertEquals(23, nlEndCal.get(Calendar.HOUR_OF_DAY))
        assertEquals(59, nlEndCal.get(Calendar.MINUTE))
        assertEquals(59, nlEndCal.get(Calendar.SECOND))
        assertEquals(999, nlEndCal.get(Calendar.MILLISECOND))

        val leap = Calendar.getInstance().apply {
            set(2024, Calendar.FEBRUARY, 10, 12, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val (_, lEnd) = DateUtils.monthRangeBoundsMillis(leap)
        val lEndCal = Calendar.getInstance().apply { timeInMillis = lEnd }
        assertEquals(29, lEndCal.get(Calendar.DAY_OF_MONTH))
    }

    @Test
    fun monthRangeBoundsMillis_handlesDecemberBoundaryWithoutMutatingInput() {
        val dec = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 20, 8, 15, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val original = dec.timeInMillis
        val (start, end) = DateUtils.monthRangeBoundsMillis(dec)
        assertEquals(original, dec.timeInMillis)
        val startCal = Calendar.getInstance().apply { timeInMillis = start }
        val endCal = Calendar.getInstance().apply { timeInMillis = end }
        assertEquals(Calendar.DECEMBER, startCal.get(Calendar.MONTH))
        assertEquals(1, startCal.get(Calendar.DAY_OF_MONTH))
        assertEquals(Calendar.DECEMBER, endCal.get(Calendar.MONTH))
        assertEquals(31, endCal.get(Calendar.DAY_OF_MONTH))
        assertTrue(end > start)
    }

    @Test
    fun formatDateWithTime_honorsCustomDatePattern() {
        val cal = Calendar.getInstance().apply {
            set(2026, Calendar.OCTOBER, 5, 14, 30, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val formatted = DateUtils.formatDateWithTime(
            timestampMillis = cal.timeInMillis,
            datePattern = "yyyy-MM-dd",
            timePattern = "hh:mm a",
            locale = Locale.US
        )
        assertEquals("2026-10-05, 02:30 PM", formatted)
    }

    @Test
    fun formatDueDateStatus_coversOverdueTodayTomorrowWithinWeekBeyondAndNull() {
        val baseCal = Calendar.getInstance().apply {
            set(2026, Calendar.MAY, 15, 14, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val now = baseCal.timeInMillis

        fun shiftDays(days: Int): Long = Calendar.getInstance().apply {
            timeInMillis = now
            add(Calendar.DAY_OF_YEAR, days)
        }.timeInMillis

        val nullStatus = DateUtils.formatDueDateStatus(null, "dd MMM yyyy", now)
        assertEquals("No Due Date", nullStatus.label)
        assertFalse(nullStatus.isOverdue)

        val overdue = DateUtils.formatDueDateStatus(shiftDays(-3), "dd MMM yyyy", now)
        assertEquals("Overdue by 3d", overdue.label)
        assertTrue(overdue.isOverdue)
        assertEquals(-3, overdue.daysDiff)

        val today = DateUtils.formatDueDateStatus(shiftDays(0), "dd MMM yyyy", now)
        assertEquals("Due Today", today.label)
        assertFalse(today.isOverdue)
        assertEquals(0, today.daysDiff)

        val tomorrow = DateUtils.formatDueDateStatus(shiftDays(1), "dd MMM yyyy", now)
        assertEquals("Due Tomorrow", tomorrow.label)
        assertFalse(tomorrow.isOverdue)
        assertEquals(1, tomorrow.daysDiff)

        val inFiveDays = DateUtils.formatDueDateStatus(shiftDays(5), "dd MMM yyyy", now)
        assertEquals("Due in 5d", inFiveDays.label)
        assertFalse(inFiveDays.isOverdue)
        assertEquals(5, inFiveDays.daysDiff)

        val beyond = DateUtils.formatDueDateStatus(shiftDays(10), "yyyy-MM-dd", now)
        assertEquals("Due 2026-05-25", beyond.label)
        assertFalse(beyond.isOverdue)
        assertEquals(10, beyond.daysDiff)
    }

    @Test
    fun formatFileTimestamp_usesAsciiDigitsUnderNonLatinLocales() {
        val sampleCal = Calendar.getInstance().apply {
            set(2026, Calendar.MAY, 15, 9, 4, 7)
            set(Calendar.MILLISECOND, 0)
        }
        val sampleMillis = sampleCal.timeInMillis
        val originalLocale = Locale.getDefault()
        try {
            val locales = listOf(
                Locale.forLanguageTag("ar-EG"),
                Locale.forLanguageTag("th-TH-u-ca-buddhist")
            )
            for (locale in locales) {
                Locale.setDefault(locale)
                val shortStamp = DateUtils.formatFileTimestamp(sampleMillis)
                val longStamp = DateUtils.formatFileTimestamp(sampleMillis, includeSeconds = true)
                assertEquals("20260515_0904", shortStamp)
                assertEquals("20260515_090407", longStamp)
            }
        } finally {
            Locale.setDefault(originalLocale)
        }
    }
}
