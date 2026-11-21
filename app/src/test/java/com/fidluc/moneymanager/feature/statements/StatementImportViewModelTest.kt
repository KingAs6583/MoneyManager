package com.fidluc.moneymanager.feature.statements

import com.fidluc.moneymanager.core.data.portability.BankStatementParser
import com.fidluc.moneymanager.core.data.portability.StatementColumnMapping
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream

class StatementImportViewModelTest {

    @Test
    fun sanitizeDescription_stripsOrQuotesFormulaTriggers() {
        assertEquals("'=SUM(A1:A10)", BankStatementParser.sanitizeDescription("=SUM(A1:A10)"))
        assertEquals("'+12345", BankStatementParser.sanitizeDescription("+12345"))
        assertEquals("'-500", BankStatementParser.sanitizeDescription("-500"))
        assertEquals("'@evilcmd", BankStatementParser.sanitizeDescription("@evilcmd"))
        assertEquals("Amazon Purchase", BankStatementParser.sanitizeDescription("Amazon Purchase"))
        assertEquals("Imported Transaction", BankStatementParser.sanitizeDescription(""))
    }

    @Test
    fun parseCsvLine_handlesCommasAndQuotesAccurately() {
        val line = "12/04/2026,\"Salary Credit, TechCorp\",0.0,150000.0,250000.0"
        val tokens = BankStatementParser.parseCsvLine(line)

        assertEquals(5, tokens.size)
        assertEquals("12/04/2026", tokens[0])
        assertEquals("Salary Credit, TechCorp", tokens[1])
        assertEquals("0.0", tokens[2])
        assertEquals("150000.0", tokens[3])
        assertEquals("250000.0", tokens[4])
    }

    @Test
    fun computeFingerprint_isDeterministicAndUnique() {
        val fp1 = BankStatementParser.computeFingerprint(
            accountId = 101L,
            timestamp = 1700000000000L,
            amount = 500.0,
            description = "Coffee Shop"
        )
        val fp2 = BankStatementParser.computeFingerprint(
            accountId = 101L,
            timestamp = 1700000000000L,
            amount = 500.0,
            description = "Coffee Shop"
        )
        val fp3 = BankStatementParser.computeFingerprint(
            accountId = 102L,
            timestamp = 1700000000000L,
            amount = 500.0,
            description = "Coffee Shop"
        )

        assertEquals(fp1, fp2)
        assertNotEquals(fp1, fp3)
    }

    @Test
    fun statementColumnMapping_defaultsAreReasonable() {
        val mapping = StatementColumnMapping()
        assertEquals(0, mapping.dateIndex)
        assertEquals(1, mapping.descIndex)
        assertEquals(2, mapping.debitIndex)
        assertEquals(3, mapping.creditIndex)
        assertEquals("dd/MM/yyyy", mapping.dateFormat)
    }

    @Test
    fun parseStatementStream_parsesRowsAndDetectsDuplicates() {
        val csv = """
            Date,Description,Debit,Credit,Balance
            15/05/2026,Client Payment,0.0,5000.0,15000.0
            16/05/2026,Office Supplies,250.0,0.0,14750.0
        """.trimIndent()

        val mapping = StatementColumnMapping(
            dateIndex = 0,
            descIndex = 1,
            debitIndex = 2,
            creditIndex = 3,
            balanceIndex = 4,
            dateFormat = "dd/MM/yyyy"
        )

        val initialPreview = ByteArrayInputStream(csv.toByteArray()).use { stream ->
            BankStatementParser.parseStatementStream(
                inputStream = stream,
                mapping = mapping,
                targetAccountId = 1L,
                existingFingerprints = emptySet()
            )
        }

        assertEquals(2, initialPreview.totalRows)
        assertEquals(2, initialPreview.validRows.size)
        assertEquals(2, initialPreview.newRowsCount)
        assertEquals(0, initialPreview.duplicateCount)
        assertEquals(5000.0, initialPreview.totalInflow, 0.01)
        assertEquals(250.0, initialPreview.totalOutflow, 0.01)

        val knownFingerprint = initialPreview.validRows[0].fingerprint

        val secondPreview = ByteArrayInputStream(csv.toByteArray()).use { stream ->
            BankStatementParser.parseStatementStream(
                inputStream = stream,
                mapping = mapping,
                targetAccountId = 1L,
                existingFingerprints = setOf(knownFingerprint)
            )
        }

        assertEquals(1, secondPreview.duplicateCount)
        assertEquals(1, secondPreview.newRowsCount)
        assertTrue(secondPreview.validRows[0].isDuplicate)
        assertTrue(!secondPreview.validRows[1].isDuplicate)
    }
}
