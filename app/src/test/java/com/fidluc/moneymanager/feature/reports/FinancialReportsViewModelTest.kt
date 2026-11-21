package com.fidluc.moneymanager.feature.reports

import com.fidluc.moneymanager.core.data.portability.DatePreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class FinancialReportsViewModelTest {

    @Test
    fun calculateDateRange_currentFy_aprilStart_spansFullYear() {
        val (start, end) = FinancialReportsViewModel.calculateDateRange(
            preset = DatePreset.CURRENT_FY,
            customStart = 0L,
            customEnd = 0L,
            fiscalYearStartMonth = "APRIL"
        )

        val calStart = Calendar.getInstance().apply { timeInMillis = start }
        val calEnd = Calendar.getInstance().apply { timeInMillis = end }

        assertEquals(Calendar.APRIL, calStart.get(Calendar.MONTH))
        assertEquals(1, calStart.get(Calendar.DAY_OF_MONTH))

        assertEquals(Calendar.MARCH, calEnd.get(Calendar.MONTH))
        assertEquals(31, calEnd.get(Calendar.DAY_OF_MONTH))
        assertTrue("End timestamp must be strictly greater than start timestamp", end > start)
    }

    @Test
    fun calculateDateRange_currentFy_januaryStart_spansCalendarYear() {
        val (start, end) = FinancialReportsViewModel.calculateDateRange(
            preset = DatePreset.CURRENT_FY,
            customStart = 0L,
            customEnd = 0L,
            fiscalYearStartMonth = "JANUARY"
        )

        val calStart = Calendar.getInstance().apply { timeInMillis = start }
        val calEnd = Calendar.getInstance().apply { timeInMillis = end }

        assertEquals(Calendar.JANUARY, calStart.get(Calendar.MONTH))
        assertEquals(1, calStart.get(Calendar.DAY_OF_MONTH))

        assertEquals(Calendar.DECEMBER, calEnd.get(Calendar.MONTH))
        assertEquals(31, calEnd.get(Calendar.DAY_OF_MONTH))
        assertTrue(end > start)
    }

    @Test
    fun calculateDateRange_currentCy_spansCalendarYear() {
        val (start, end) = FinancialReportsViewModel.calculateDateRange(
            preset = DatePreset.CURRENT_CY,
            customStart = 0L,
            customEnd = 0L,
            fiscalYearStartMonth = "APRIL"
        )

        val calStart = Calendar.getInstance().apply { timeInMillis = start }
        val calEnd = Calendar.getInstance().apply { timeInMillis = end }

        assertEquals(Calendar.JANUARY, calStart.get(Calendar.MONTH))
        assertEquals(1, calStart.get(Calendar.DAY_OF_MONTH))

        assertEquals(Calendar.DECEMBER, calEnd.get(Calendar.MONTH))
        assertEquals(31, calEnd.get(Calendar.DAY_OF_MONTH))
    }

    @Test
    fun calculateDateRange_thisMonth_spansCurrentMonth() {
        val (start, end) = FinancialReportsViewModel.calculateDateRange(
            preset = DatePreset.THIS_MONTH,
            customStart = 0L,
            customEnd = 0L,
            fiscalYearStartMonth = "APRIL"
        )

        val calNow = Calendar.getInstance()
        val calStart = Calendar.getInstance().apply { timeInMillis = start }
        val calEnd = Calendar.getInstance().apply { timeInMillis = end }

        assertEquals(calNow.get(Calendar.MONTH), calStart.get(Calendar.MONTH))
        assertEquals(1, calStart.get(Calendar.DAY_OF_MONTH))
        assertEquals(calNow.get(Calendar.MONTH), calEnd.get(Calendar.MONTH))
        assertEquals(
            calNow.getActualMaximum(Calendar.DAY_OF_MONTH),
            calEnd.get(Calendar.DAY_OF_MONTH)
        )
    }

    @Test
    fun calculateDateRange_customPreset_returnsExactBounds() {
        val customStart = 1700000000000L
        val customEnd = 1710000000000L

        val (start, end) = FinancialReportsViewModel.calculateDateRange(
            preset = DatePreset.CUSTOM,
            customStart = customStart,
            customEnd = customEnd,
            fiscalYearStartMonth = "APRIL"
        )

        assertEquals(customStart, start)
        assertEquals(customEnd, end)
    }
}
