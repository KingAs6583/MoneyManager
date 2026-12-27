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
}
