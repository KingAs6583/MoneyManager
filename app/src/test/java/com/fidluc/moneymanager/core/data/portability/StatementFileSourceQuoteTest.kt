package com.fidluc.moneymanager.core.data.portability

import org.junit.Assert.assertEquals
import org.junit.Test

class StatementFileSourceQuoteTest {

    @Test
    fun parseCsvLine_midFieldQuote_doesNotEnterQuotedState() {
        val line = "2026-12-01,AT&T \"Mobile\" Plan,1250.00,0.00"
        val fields = StatementFileSource.parseCsvLine(line, ',')
        assertEquals(listOf("2026-12-01", "AT&T \"Mobile\" Plan", "1250.00", "0.00"), fields)
    }

    @Test
    fun parseCsvLine_midFieldUnclosedQuote_doesNotMergeFollowingColumns() {
        val line = "2026-12-01,Coffee 12\" Mug,450.00,0.00"
        val fields = StatementFileSource.parseCsvLine(line, ',')
        assertEquals(listOf("2026-12-01", "Coffee 12\" Mug", "450.00", "0.00"), fields)
    }

    @Test
    fun parseCsvLine_rfc4180QuotedFieldWithEscapedQuotes_parsesCleanly() {
        val line = "2026-12-01,\"ACME, \"\"North\"\" Ltd\",500.00,0.00"
        val fields = StatementFileSource.parseCsvLine(line, ',')
        assertEquals(listOf("2026-12-01", "ACME, \"North\" Ltd", "500.00", "0.00"), fields)
    }

    @Test
    fun detectDelimiter_prefersSemicolonWhenMoreColumns() {
        val samples = listOf(
            "Date;Description;Debit;Credit",
            "01/12/2026;Groceries;100.00;0.00",
            "02/12/2026;Salary;0.00;50000.00"
        )
        assertEquals(';', StatementFileSource.detectDelimiter(samples))
    }

    @Test
    fun inspectFile_firstLineQuotedSemicolonMultiline_keepsRecordIntact() {
        val csv = "Date,\"Description;\nline2\",Debit,Credit\n01/12/2026,Groceries,100.00,0.00\n"
        val bytes = csv.toByteArray(Charsets.UTF_8)

        val inspection = StatementFileSource.inspectFile(
            openStream = { java.io.ByteArrayInputStream(bytes) }
        )
        val sheet = inspection.sheetSamples.first()
        assertEquals(',', inspection.delimiter)
        assertEquals(2, sheet.sampleRows.size)
        assertEquals(4, sheet.sampleRows[0].size)
        assertEquals("Description;\nline2", sheet.sampleRows[0][1])

        val streamed = mutableListOf<List<String>>()
        StatementFileSource.forEachRow(
            openStream = { java.io.ByteArrayInputStream(bytes) },
            delimiterHint = ','
        ) { streamed.add(it) }
        assertEquals(2, streamed.size)
        assertEquals(4, streamed[0].size)
        assertEquals("Description;\nline2", streamed[0][1])
        assertEquals("Groceries", streamed[1][1])
    }
}
