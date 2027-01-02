package com.fidluc.moneymanager.feature.reports

import com.fidluc.moneymanager.core.data.portability.CsvReportGenerator
import com.fidluc.moneymanager.core.data.portability.DatePreset
import com.fidluc.moneymanager.domain.tax.CapitalGainsSummary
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

    @Test
    fun calculateDateRange_lastFy_aprilStart_spansPreviousFiscalYear() {
        val nov2026 = Calendar.getInstance().apply {
            clear()
            set(2026, Calendar.NOVEMBER, 29, 10, 0, 0)
        }.timeInMillis

        val (start, end) = FinancialReportsViewModel.calculateDateRange(
            preset = DatePreset.LAST_FY,
            customStart = 0L,
            customEnd = 0L,
            fiscalYearStartMonth = "APRIL",
            nowMillis = nov2026
        )

        val calStart = Calendar.getInstance().apply { timeInMillis = start }
        val calEnd = Calendar.getInstance().apply { timeInMillis = end }
        assertEquals(2025, calStart.get(Calendar.YEAR))
        assertEquals(Calendar.APRIL, calStart.get(Calendar.MONTH))
        assertEquals(2026, calEnd.get(Calendar.YEAR))
        assertEquals(Calendar.MARCH, calEnd.get(Calendar.MONTH))
    }

    @Test
    fun calculateDateRange_last3Months_spansThreeCalendarMonths() {
        val nov2026 = Calendar.getInstance().apply {
            clear()
            set(2026, Calendar.NOVEMBER, 29, 10, 0, 0)
        }.timeInMillis

        val (start, end) = FinancialReportsViewModel.calculateDateRange(
            preset = DatePreset.LAST_3_MONTHS,
            customStart = 0L,
            customEnd = 0L,
            fiscalYearStartMonth = "APRIL",
            nowMillis = nov2026
        )

        val calStart = Calendar.getInstance().apply { timeInMillis = start }
        val calEnd = Calendar.getInstance().apply { timeInMillis = end }
        assertEquals(Calendar.SEPTEMBER, calStart.get(Calendar.MONTH))
        assertEquals(1, calStart.get(Calendar.DAY_OF_MONTH))
        assertEquals(Calendar.NOVEMBER, calEnd.get(Calendar.MONTH))
        assertEquals(30, calEnd.get(Calendar.DAY_OF_MONTH))
    }

    @Test
    fun escapeCsv_neutralizesFormulaInjectionAndEscapesQuotes() {
        assertEquals("'=CMD()", CsvReportGenerator.escapeCsv("=CMD()"))
        assertEquals("'+123", CsvReportGenerator.escapeCsv("+123"))
        assertEquals("'-123", CsvReportGenerator.escapeCsv("-123"))
        assertEquals("'@SUM(A1)", CsvReportGenerator.escapeCsv("@SUM(A1)"))
        assertEquals("'\n=SUM(A1)", CsvReportGenerator.escapeCsv("\n=SUM(A1)"))
        assertEquals("'  =SUM(A1)", CsvReportGenerator.escapeCsv("  =SUM(A1)"))
        assertEquals("Hello \"\"World\"\"", CsvReportGenerator.escapeCsv("Hello \"World\""))
    }

    @Test
    fun generatePnlCsv_quotesCurrencyAndEmitsUnquotedNumericTotals() {
        val csv = CsvReportGenerator.generatePnlCsv(
            startTime = 0L,
            endTime = 86_400_000L,
            currencySymbol = "US, \"$",
            incomeCategories = listOf("Salary" to 1000.0),
            expenseCategories = emptyList()
        )
        assertTrue(csv.contains("Base Currency,\"US, \"\"$\""))
        assertTrue(csv.contains("TOTAL REVENUES / INCOMES,,1000.00"))
        assertTrue(csv.contains("TOTAL EXPENSES & OUTFLOWS,,0.00"))
    }

    @Test
    fun generateLedgerLogCsv_omitsLegacyAlwaysFalseVoidedColumn() {
        val csv = CsvReportGenerator.generateLedgerLogCsv(
            transactions = emptyList(),
            accountsMap = emptyMap(),
            currencySymbol = "USD"
        )
        val header = csv.lineSequence().first()
        assertTrue(header.endsWith(",Notes"))
        assertTrue(!header.contains("Voided"))
    }

    @Test
    fun generateTaxCapitalGainsCsv_usesDynamicLabels() {
        val csv = CsvReportGenerator.generateTaxCapitalGainsCsv(
            startTime = 0L,
            endTime = 86_400_000L,
            currencySymbol = "$",
            summary = CapitalGainsSummary(
                equityStcg = 1000.0,
                equityLtcg = 2000.0,
                tradingBusinessGains = 0.0,
                otherStcg = 0.0,
                otherLtcg = 0.0,
                stcgTax = 300.0,
                ltcgTax = 300.0,
                totalRealizedGains = 3000.0,
                totalCapitalGainsTax = 600.0
            ),
            advanceTaxPaid = 100.0,
            tdsWithheld = 50.0,
            stcgLabel = "Equity STCG (30.0% flat)",
            ltcgLabel = "Equity LTCG (15.0% flat)"
        )
        assertTrue(csv.contains("Equity STCG (30.0% flat)"))
        assertTrue(csv.contains("Equity LTCG (15.0% flat)"))
    }

    @Test
    fun isReportTypeAllowed_gatesTaxCapitalGainsToDebugBuilds() {
        assertTrue(
            FinancialReportsViewModel.isReportTypeAllowed(
                type = com.fidluc.moneymanager.core.data.portability.ReportType.TAX_CAPITAL_GAINS,
                isDebugBuild = true
            )
        )
        org.junit.Assert.assertFalse(
            FinancialReportsViewModel.isReportTypeAllowed(
                type = com.fidluc.moneymanager.core.data.portability.ReportType.TAX_CAPITAL_GAINS,
                isDebugBuild = false
            )
        )
        assertTrue(
            FinancialReportsViewModel.isReportTypeAllowed(
                type = com.fidluc.moneymanager.core.data.portability.ReportType.PNL,
                isDebugBuild = false
            )
        )
    }
}
