package com.fidluc.moneymanager.core.data.portability

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StatementFileSourcePdfTest {

    @Test
    fun processPdfTable_mergedMetadataAndTransactionTable_recoversHeaderAndLeadingRows() {
        val header = listOf("Date", "Particulars", "Withdrawal", "Deposit", "Balance")
        val intRow =
            listOf("05-01-2024", "Int.Pd:01-10-2023 to 31-12-2023", "", "2400.00", "354025.76")
        val rows = listOf(
            listOf("Account Holder", "Example User"),
            listOf("Branch", "Main Branch"),
            listOf("IFSC", "XXXX0001234"),
            listOf("Period", "01-01-2024 to 31-12-2024"),
            listOf("", ""),
            listOf("Statement Summary", ""),
            header,
            intRow
        )
        val emitted = mutableListOf<List<String>>()

        val headerSeen = StatementFileSource.processPdfTable(
            headers = listOf("Customer Details", "Value"),
            forEachTableRow = { emit -> rows.forEach(emit) },
            emittedHeader = false,
            onRow = { emitted.add(it) }
        )

        assertTrue(headerSeen)
        assertEquals(listOf(header, intRow), emitted)
    }

    @Test
    fun processPdfTable_pureSummaryTableWithoutEmbeddedHeader_emitsNothing() {
        val rows = listOf(
            listOf("Opening Balance", "351625.76"),
            listOf("Closing Balance", "354025.76")
        )
        val emitted = mutableListOf<List<String>>()

        val headerSeen = StatementFileSource.processPdfTable(
            headers = listOf("Summary Item", "Value"),
            forEachTableRow = { emit -> rows.forEach(emit) },
            emittedHeader = false,
            onRow = { emitted.add(it) }
        )

        assertFalse(headerSeen)
        assertTrue(emitted.isEmpty())
    }

    @Test
    fun processPdfTable_blankHeadersWithEmbeddedHeaderBeyondRow3_recoversHeaderAndRows() {
        val header = listOf("Txn Date", "Narration", "Debit", "Credit")
        val txRow = listOf("05-01-2024", "Int.Pd", "", "2506.00")
        val rows = listOf(
            listOf("Info 1"),
            listOf("Info 2"),
            listOf("Info 3"),
            listOf("Info 4"),
            listOf("Info 5"),
            header,
            txRow
        )
        val emitted = mutableListOf<List<String>>()

        val headerSeen = StatementFileSource.processPdfTable(
            headers = listOf("", "", "", ""),
            forEachTableRow = { emit -> rows.forEach(emit) },
            emittedHeader = false,
            onRow = { emitted.add(it) }
        )

        assertTrue(headerSeen)
        assertEquals(listOf(header, txRow), emitted)
    }

    @Test
    fun processPdfTable_blankHeaderContinuationAfterHeaderEmitted_emitsAllNonBlankRows() {
        val txRow1 = listOf("11-01-2024", "UPI Payment", "25.00", "")
        val txRow2 = listOf("12-01-2024", "UPI Payment", "120.00", "")
        val rows = listOf(
            listOf("", "", "", ""),
            txRow1,
            txRow2
        )
        val emitted = mutableListOf<List<String>>()

        val headerSeen = StatementFileSource.processPdfTable(
            headers = emptyList(),
            forEachTableRow = { emit -> rows.forEach(emit) },
            emittedHeader = true,
            onRow = { emitted.add(it) }
        )

        assertTrue(headerSeen)
        assertEquals(listOf(txRow1, txRow2), emitted)
    }

    @Test
    fun processPdfTable_nonMatchingSummaryTableAfterHeaderEmitted_emitsNothing() {
        val rows = listOf(
            listOf("Total Debits", "12345.67"),
            listOf("Total Credits", "23456.78")
        )
        val emitted = mutableListOf<List<String>>()

        val headerSeen = StatementFileSource.processPdfTable(
            headers = listOf("Account Summary", "Total"),
            forEachTableRow = { emit -> rows.forEach(emit) },
            emittedHeader = true,
            onRow = { emitted.add(it) }
        )

        assertTrue(headerSeen)
        assertTrue(emitted.isEmpty())
    }

    @Test
    fun processPdfTable_respectsShouldStopLimit() {
        val header = listOf("Date", "Description", "Amount")
        val rows = listOf(
            listOf("01-01-2024", "Row 1", "10.00"),
            listOf("02-01-2024", "Row 2", "20.00"),
            listOf("03-01-2024", "Row 3", "30.00")
        )
        val emitted = mutableListOf<List<String>>()
        val maxRows = 2

        val headerSeen = StatementFileSource.processPdfTable(
            headers = header,
            forEachTableRow = { emit -> rows.forEach(emit) },
            emittedHeader = false,
            onRow = { if (emitted.size < maxRows) emitted.add(it) },
            shouldStop = { emitted.size >= maxRows }
        )

        assertTrue(headerSeen)
        assertEquals(listOf(header, rows[0]), emitted)
    }
}
