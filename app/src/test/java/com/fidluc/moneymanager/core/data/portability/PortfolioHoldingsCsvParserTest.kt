package com.fidluc.moneymanager.core.data.portability

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PortfolioHoldingsCsvParserTest {

    @Test
    fun detectHeaderRowIndex_returnsZeroWhenFirstRowIsHeader() {
        val rows = listOf(
            listOf("Symbol", "Qty", "Avg Cost", "LTP"),
            listOf("INFY", "10", "1400", "1500")
        )
        assertEquals(0, PortfolioHoldingsCsvParser.detectHeaderRowIndex(rows))
    }

    @Test
    fun detectHeaderRowIndex_skipsMetadataInfoRows() {
        val rows = listOf(
            listOf("Broker Holdings Report"),
            listOf("Client ID", "AB1234"),
            listOf("Report Date", "2026-12-31"),
            listOf("Disclaimer: Indicative values only"),
            listOf("Instrument", "Quantity", "Avg. Price", "Current Price"),
            listOf("TCS", "5", "3500", "3900")
        )
        assertEquals(4, PortfolioHoldingsCsvParser.detectHeaderRowIndex(rows))
    }

    @Test
    fun detectHeaderRowIndex_fallsBackToZeroWhenNoKeywordsMatch() {
        val rows = listOf(
            listOf("Foo", "Bar", "Baz"),
            listOf("1", "2", "3")
        )
        assertEquals(0, PortfolioHoldingsCsvParser.detectHeaderRowIndex(rows))
    }

    @Test
    fun detectBestSheetIndex_picksHoldingsSheetOverSummary() {
        val samples = listOf(
            SheetSample(
                sheetIndex = 0,
                sheetName = "Summary",
                sampleRows = listOf(
                    listOf("Account Statement"),
                    listOf("Client ID", "AB1234"),
                    listOf("Total Value", "100000")
                )
            ),
            SheetSample(
                sheetIndex = 1,
                sheetName = "Equity Holdings",
                sampleRows = listOf(
                    listOf("Report Date", "2026-12-31"),
                    listOf("Symbol", "Qty", "Avg Price", "LTP"),
                    listOf("HDFCBANK", "20", "1600", "1750")
                )
            )
        )
        assertEquals(1, PortfolioHoldingsCsvParser.detectBestSheetIndex(samples))
    }

    @Test
    fun parseRows_skipsRowsAboveHeaderRowIndex() {
        val table = listOf(
            listOf("Broker Name", "Example Broking"),
            listOf("Client", "Test User"),
            listOf("Symbol", "Qty", "Avg Price", "LTP"),
            listOf("INFY-EQ", "10", "1400", "1550"),
            listOf("TCS.NS", "4", "3400", "3800")
        )
        val mapping = PortfolioHoldingsCsvParser
            .autoDetectMapping(table[2])
            .copy(headerRowIndex = 2)

        val result = PortfolioHoldingsCsvParser.parseRows(table, mapping)
        assertEquals(2, result.rows.size)
        assertEquals("INFY", result.rows[0].symbol)
        assertEquals("TCS", result.rows[1].symbol)
        assertEquals(0, result.skippedCount)
    }

    @Test
    fun parseRows_returnsEmptyWhenNoRowsAfterHeader() {
        val table = listOf(
            listOf("Metadata"),
            listOf("Symbol", "Qty", "Avg Price", "LTP")
        )
        val mapping = PortfolioHoldingsCsvParser
            .autoDetectMapping(table[1])
            .copy(headerRowIndex = 1)

        val result = PortfolioHoldingsCsvParser.parseRows(table, mapping)
        assertTrue(result.rows.isEmpty())
    }
}
