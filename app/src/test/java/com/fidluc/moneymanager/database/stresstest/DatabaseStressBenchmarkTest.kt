package com.fidluc.moneymanager.database.stresstest

import com.fidluc.moneymanager.data.database.stresstest.StressDataSeeder
import com.fidluc.moneymanager.database.BaseDatabaseTest
import com.fidluc.moneymanager.feature.qalab.QaIntegrityAuditor
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.system.measureTimeMillis

/**
 * Performance & Stress Benchmark Test Suite for [com.fidluc.moneymanager.data.database.MoneyManagerDatabase].
 * Isolated in package [com.fidluc.moneymanager.database.stresstest].
 * Validates Room query latency, FTS search speed, and double-entry balance integrity under 10,000+ transactions.
 */
class DatabaseStressBenchmarkTest : BaseDatabaseTest() {

    @Test
    fun benchmark_seedsTenThousandTransactionsHighSpeed() = runBlocking {
        val sqliteDb = db.openHelper.writableDatabase

        val elapsedMs = measureTimeMillis {
            StressDataSeeder.seedStressData(sqliteDb, journalCount = 10_000)
        }

        println("--------------------------------------------------")
        println(" BENCHMARK 1: 10,000 Transactions Seeding Performance")
        println(" Time Elapsed: ${elapsedMs} ms")
        println(" Insertion Speed: ${((10_000.0 / elapsedMs) * 1000).toInt()} tx/sec")
        println("--------------------------------------------------")

        val journalCursor = sqliteDb.query("SELECT COUNT(*) FROM journal_entries")
        journalCursor.moveToFirst()
        val journalCount = journalCursor.getInt(0)
        journalCursor.close()
        assertTrue("Expected at least 10,000 journal entries seeded", journalCount >= 10000)

        val ledgerCursor = sqliteDb.query("SELECT COUNT(*) FROM ledger_entries")
        ledgerCursor.moveToFirst()
        val ledgerCount = ledgerCursor.getInt(0)
        ledgerCursor.close()
        assertTrue("Expected at least 20,000 ledger legs seeded", ledgerCount >= 20000)

        val stagedCursor = sqliteDb.query("SELECT COUNT(*) FROM staged_transactions")
        stagedCursor.moveToFirst()
        val stagedCount = stagedCursor.getInt(0)
        stagedCursor.close()
        assertTrue("Expected at least 500 staged sandbox rows seeded", stagedCount >= 500)

        assertTrue("10,000 transaction batch seed should complete under 5000 ms", elapsedMs < 5000)
    }

    @Test
    fun benchmark_fullTextSearchUnderTenThousandRows() = runBlocking {
        val sqliteDb = db.openHelper.writableDatabase
        StressDataSeeder.seedStressData(sqliteDb, journalCount = 10_000)

        val ftsElapsedMs = measureTimeMillis {
            val cursor = sqliteDb.query(
                "SELECT rowid, description FROM transactions_fts WHERE transactions_fts MATCH 'Starbucks* OR Coffee*'"
            )
            var count = 0
            while (cursor.moveToNext()) {
                count++
            }
            cursor.close()
            assertTrue("Expected multiple matching rows in FTS search", count > 0)
        }

        println("--------------------------------------------------")
        println(" BENCHMARK 2: FTS4 Full-Text Search Latency")
        println(" Query Time: ${ftsElapsedMs} ms")
        println("--------------------------------------------------")

        assertTrue(
            "FTS search across 10,000 transactions should respond under 100 ms",
            ftsElapsedMs < 100
        )
    }

    @Test
    fun benchmark_doubleEntryBalanceQueryUnderTwentyThousandLegs() = runBlocking {
        val sqliteDb = db.openHelper.writableDatabase
        StressDataSeeder.seedStressData(sqliteDb, journalCount = 10_000)

        val balanceElapsedMs = measureTimeMillis {
            val cursor = sqliteDb.query(
                """
                SELECT journal_id,
                       ROUND(SUM(CASE WHEN entry_type = 'DEBIT' THEN amount ELSE 0 END), 2) AS debits,
                       ROUND(SUM(CASE WHEN entry_type = 'CREDIT' THEN amount ELSE 0 END), 2) AS credits
                FROM ledger_entries
                GROUP BY journal_id
                HAVING ABS(debits - credits) > 0.001
                """.trimIndent()
            )
            val unbalancedCount = cursor.count
            cursor.close()
            assertEquals(
                "Double-entry balance invariant violated under stress test",
                0,
                unbalancedCount
            )
        }

        println("--------------------------------------------------")
        println(" BENCHMARK 3: Double-Entry Balance Audit (20,000 legs)")
        println(" Calculation Time: ${balanceElapsedMs} ms")
        println("--------------------------------------------------")

        assertTrue(
            "Double-entry balance calculation should complete under 500 ms",
            balanceElapsedMs < 500
        )
    }

    @Test
    fun benchmark_qaIntegrityAuditorUnderStressData() = runBlocking {
        val sqliteDb = db.openHelper.writableDatabase
        StressDataSeeder.seedStressData(sqliteDb, journalCount = 10_000)

        val auditElapsedMs = measureTimeMillis {
            val result = QaIntegrityAuditor.runLedgerParityAudit(db)
            assertTrue("QA Ledger Parity Audit should pass under 10k transactions", result.passed)
        }

        val incomeCreditCursor = sqliteDb.query(
            "SELECT COUNT(*) FROM ledger_entries l JOIN accounts a ON l.account_id = a.id WHERE a.type = 'INCOME' AND l.entry_type = 'CREDIT'"
        )
        incomeCreditCursor.moveToFirst()
        val incomeCreditCount = incomeCreditCursor.getInt(0)
        incomeCreditCursor.close()
        assertTrue("Income stress transactions must be credited", incomeCreditCount > 0)

        println("--------------------------------------------------")
        println(" BENCHMARK 4: QA Integrity Auditor (10,000 journals)")
        println(" Audit Time: ${auditElapsedMs} ms")
        println("--------------------------------------------------")

        assertTrue("QA Integrity Audit should complete under 1000 ms", auditElapsedMs < 1000)
    }
}
