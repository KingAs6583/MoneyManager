package com.fidluc.moneymanager.database.stresstest

import com.fidluc.moneymanager.core.data.portability.BankStatementParser
import com.fidluc.moneymanager.core.data.portability.CsvReportGenerator
import com.fidluc.moneymanager.data.database.stresstest.StressDataSeeder
import com.fidluc.moneymanager.database.BaseDatabaseTest
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.nio.charset.StandardCharsets
import java.util.Locale
import kotlin.system.measureTimeMillis

/**
 * JVM stress benchmarks for offline CSV export & bank statement parsing / SHA-256 deduplication.
 * Gated under package `stresstest` so it only runs with `-PincludeStressTests=true`.
 */
class PortabilityStressBenchmarkTest : BaseDatabaseTest() {

    @Test
    fun benchmark_csvLedgerExport_tenThousandRows() = runBlocking {
        val sqliteDb = db.openHelper.writableDatabase
        StressDataSeeder.seedStressData(sqliteDb, journalCount = 10_000, stagedRowCount = 0)

        val accountsMap = db.accountDao().getAllAccounts().associate { it.id to it.name }
        val transactions = db.ledgerDao().getNonVoidedTransactionsPagedSync(
            startTime = 0L,
            endTime = Long.MAX_VALUE,
            limit = 10_000,
            offset = 0
        )

        var csvLength = 0
        val elapsedMs = measureTimeMillis {
            val csv = CsvReportGenerator.generateLedgerLogCsv(
                transactions = transactions,
                accountsMap = accountsMap,
                currencySymbol = "₹"
            )
            csvLength = csv.length
        }

        println("--------------------------------------------------")
        println(" BENCHMARK P1: CSV Ledger Export (${transactions.size} rows)")
        println(" Export Elapsed: ${elapsedMs} ms | Size: ${csvLength / 1024} KB")
        println("--------------------------------------------------")

        assertTrue("Expected exported CSV content", csvLength > 100_000)
        assertTrue("10k CSV export should complete under 3000 ms", elapsedMs < 3000)
    }

    @Test
    fun benchmark_bankStatementParse_fourThousandFiveHundredRows() {
        val rowCount = 4_500
        val csvBuilder = StringBuilder(rowCount * 72 + 128)
        csvBuilder.appendLine("Date,Description,Debit,Credit,Balance")
        for (i in 1..rowCount) {
            val day = ((i - 1) % 28) + 1
            val month = (((i - 1) / 28) % 12) + 1
            val amount = String.format(Locale.US, "%.2f", 10.0 + (i % 500) * 1.37)
            csvBuilder.append(String.format(Locale.US, "%02d/%02d/2026,", day, month))
            csvBuilder.append("UPI/MERCHANT-$i/REF$i,")
            if (i % 5 == 0) {
                csvBuilder.append("0.00,").append(amount).append(",150000.00\n")
            } else {
                csvBuilder.append(amount).append(",0.00,149500.00\n")
            }
        }
        val bytes = csvBuilder.toString().toByteArray(StandardCharsets.UTF_8)

        val (mapping, _) = BankStatementParser.detectHeaderMapping(ByteArrayInputStream(bytes))
        var parsedCount = 0
        val elapsedMs = measureTimeMillis {
            val preview = BankStatementParser.parseStatementStream(
                inputStream = ByteArrayInputStream(bytes),
                mapping = mapping,
                targetAccountId = 10L,
                existingFingerprints = emptySet()
            )
            parsedCount = preview.validRows.size
        }

        println("--------------------------------------------------")
        println(" BENCHMARK P2: Bank Statement CSV Parse + SHA-256 ($parsedCount rows)")
        println(" Parse Elapsed: ${elapsedMs} ms")
        println("--------------------------------------------------")

        assertTrue("Expected all $rowCount rows parsed (got $parsedCount)", parsedCount == rowCount)
        assertTrue("4.5k statement parse should complete under 3000 ms", elapsedMs < 3000)
    }
}
