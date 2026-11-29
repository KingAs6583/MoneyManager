package com.fidluc.moneymanager.core.data.portability

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.ByteArrayInputStream

class BankStatementParserTest {

    @Test
    fun detectAndParse_withBankMetadataPreambleAndSplitCols_skipsPreamble() {
        val csv = """
            Account Name: John Doe
            Account Number: 1234567890
            Statement Period: 01/11/2026 to 30/11/2026
            Txn Date,Narration,Withdrawal Amt,Deposit Amt,Closing Balance
            05/11/2026,SWIGGY ORDER,450.00,,10550.00
            06/11/2026,SALARY CREDIT,,50000.00,60550.00
        """.trimIndent()

        val (mapping, _) = BankStatementParser.detectHeaderMapping(
            ByteArrayInputStream(csv.toByteArray(Charsets.UTF_8))
        )
        assertEquals(3, mapping.headerRowIndex)
        assertEquals(StatementAmountMode.SPLIT_DEBIT_CREDIT, mapping.amountMode)

        val preview = BankStatementParser.parseStatementStream(
            inputStream = ByteArrayInputStream(csv.toByteArray(Charsets.UTF_8)),
            mapping = mapping,
            targetAccountId = 1L,
            existingFingerprints = emptySet()
        )
        assertEquals(2, preview.newRowsCount)
        assertEquals(450.0, preview.totalOutflow, 0.01)
        assertEquals(50000.0, preview.totalInflow, 0.01)
    }

    @Test
    fun detectAndParse_semicolonAndSingleSignedAmount_parsesDebitAndCredit() {
        val csv =
            "\uFEFFDate;Description;Amount\n2026-11-10;UBER RIDE;-280.50\n2026-11-11;REFUND;+120.00"
        val (mapping, _) = BankStatementParser.detectHeaderMapping(
            ByteArrayInputStream(csv.toByteArray(Charsets.UTF_8))
        )
        assertEquals(';', mapping.delimiter)
        assertEquals(StatementAmountMode.SINGLE_SIGNED_AMOUNT, mapping.amountMode)

        val preview = BankStatementParser.parseStatementStream(
            inputStream = ByteArrayInputStream(csv.toByteArray(Charsets.UTF_8)),
            mapping = mapping,
            targetAccountId = 1L,
            existingFingerprints = emptySet()
        )
        assertEquals(2, preview.newRowsCount)
        assertEquals(280.50, preview.totalOutflow, 0.01)
        assertEquals(120.00, preview.totalInflow, 0.01)
    }

    @Test
    fun detectAndParse_amountWithDrCrTypeColumn_parsesCorrectly() {
        val csv = """
            Date,Details,Amount,Dr/Cr
            12/11/2026,AMAZON PAY,"INR 1,499.00",DR
            13/11/2026,DIVIDEND CREDIT,INR 500.00,CR
        """.trimIndent()

        val (mapping, _) = BankStatementParser.detectHeaderMapping(
            ByteArrayInputStream(csv.toByteArray(Charsets.UTF_8))
        )
        assertEquals(StatementAmountMode.AMOUNT_WITH_TYPE_COLUMN, mapping.amountMode)

        val preview = BankStatementParser.parseStatementStream(
            inputStream = ByteArrayInputStream(csv.toByteArray(Charsets.UTF_8)),
            mapping = mapping,
            targetAccountId = 1L,
            existingFingerprints = emptySet()
        )
        assertEquals(2, preview.newRowsCount)
        assertEquals(1499.0, preview.totalOutflow, 0.01)
        assertEquals(500.0, preview.totalInflow, 0.01)
    }
}
