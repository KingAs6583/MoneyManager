package com.fidluc.moneymanager.database.stresstest

import com.fidluc.moneymanager.data.database.stresstest.StressDataSeeder
import com.fidluc.moneymanager.database.BaseDatabaseTest
import com.fidluc.moneymanager.feature.qalab.QaIntegrityAuditor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.system.measureTimeMillis

/**
 * JVM/Robolectric Performance, Heap Memory Delta, and Thread-Dispatch Benchmark Suite
 * covering both realistic (`DatabaseSeeder` via `seedDemoData()`) and 10k-row (`StressDataSeeder`) datasets.
 */
class AppPerformanceStressTest : BaseDatabaseTest() {

    private fun usedHeapBytes(): Long {
        System.gc()
        Thread.sleep(50)
        val runtime = Runtime.getRuntime()
        return runtime.totalMemory() - runtime.freeMemory()
    }

    @Test
    fun benchmark_realisticDemoSeed_latencyAndHeapDelta() = runBlocking {
        val heapBefore = usedHeapBytes()

        var seedThreadName = ""
        val seedElapsedMs = measureTimeMillis {
            withContext(Dispatchers.IO) {
                seedThreadName = Thread.currentThread().name
                db.seedDemoData()
            }
        }

        val auditResult = withContext(Dispatchers.IO) {
            QaIntegrityAuditor.runLedgerParityAudit(db)
        }
        val heapAfter = usedHeapBytes()
        val heapDeltaKb = (heapAfter - heapBefore) / 1024L

        println("--------------------------------------------------")
        println(" BENCHMARK A: Realistic Demo Seed (DatabaseSeeder)")
        println(" Seed Elapsed: ${seedElapsedMs} ms on thread [$seedThreadName]")
        println(" Post-GC Heap Delta: ${heapDeltaKb} KB")
        println(" Parity Audit Passed: ${auditResult.passed}")
        println("--------------------------------------------------")

        assertFalse(
            "Seeding must execute off main thread",
            seedThreadName.equals("main", ignoreCase = true)
        )
        assertTrue("Realistic demo seed should complete under 5000 ms", seedElapsedMs < 5000)
        assertTrue("QA Ledger Parity Audit must pass after demo seed", auditResult.passed)
    }

    @Test
    fun benchmark_stress10kSeed_pagedLedgerAndAnalyticsLatencyAndHeap() = runBlocking {
        val sqliteDb = db.openHelper.writableDatabase
        withContext(Dispatchers.IO) {
            StressDataSeeder.seedStressData(sqliteDb, journalCount = 10_000)
        }

        val heapBefore = usedHeapBytes()

        var pagedRowsCount = 0
        val pagedElapsedMs = measureTimeMillis {
            withContext(Dispatchers.IO) {
                val ledgerDao = db.ledgerDao()
                for (page in 0 until 10) {
                    pagedRowsCount += ledgerDao.getNonVoidedTransactionsPagedSync(
                        startTime = 0L,
                        endTime = Long.MAX_VALUE,
                        limit = 100,
                        offset = page * 100
                    ).size
                }
            }
        }

        var categoryCount = 0
        val analyticsElapsedMs = measureTimeMillis {
            withContext(Dispatchers.IO) {
                categoryCount = db.ledgerAnalyticsDao()
                    .observeCategorySpendingBetween(0L, Long.MAX_VALUE)
                    .first()
                    .size
            }
        }

        val heapAfter = usedHeapBytes()
        val heapDeltaMb = (heapAfter - heapBefore) / (1024.0 * 1024.0)

        println("--------------------------------------------------")
        println(" BENCHMARK B: 10k Stress Query Latency & Heap")
        println(" Paged Ledger (10x100 rows = $pagedRowsCount): ${pagedElapsedMs} ms")
        println(" Category Spending Aggregation ($categoryCount cats): ${analyticsElapsedMs} ms")
        println(" Query Post-GC Heap Delta: ${"%.2f".format(heapDeltaMb)} MB")
        println("--------------------------------------------------")

        assertTrue("Expected 1,000 paged rows loaded", pagedRowsCount == 1000)
        assertTrue("10 pages of 100 rows should load under 1500 ms", pagedElapsedMs < 1500)
        assertTrue(
            "Category spending SQL aggregation under 10k rows should complete under 1000 ms",
            analyticsElapsedMs < 1000
        )
        assertTrue("Query heap delta should stay under 64 MB", heapDeltaMb < 64.0)

        val parityAudit = withContext(Dispatchers.IO) {
            QaIntegrityAuditor.runLedgerParityAudit(db)
        }
        assertTrue("QA Ledger Parity Audit must pass after 10k stress seed", parityAudit.passed)
    }

    @Test
    fun benchmark_offMainThreadDispatch_concurrentQueriesAndAudit() = runBlocking {
        withContext(Dispatchers.IO) {
            db.seedDemoData()
        }

        val threadNames = mutableListOf<String>()
        val elapsedMs = measureTimeMillis {
            val jobs = listOf(
                async(Dispatchers.IO) {
                    threadNames += Thread.currentThread().name
                    db.ledgerDao().getNonVoidedTransactionsPagedSync(0L, Long.MAX_VALUE, 50, 0).size
                },
                async(Dispatchers.Default) {
                    threadNames += Thread.currentThread().name
                    db.ledgerAnalyticsDao().observeCategorySpendingBetween(0L, Long.MAX_VALUE)
                        .first().size
                },
                async(Dispatchers.IO) {
                    threadNames += Thread.currentThread().name
                    QaIntegrityAuditor.runLedgerParityAudit(db).passed
                }
            )
            val results = jobs.awaitAll()
            assertTrue("Parity audit must pass under concurrent reads", results[2] == true)
        }

        println("--------------------------------------------------")
        println(" BENCHMARK C: Concurrent Off-Main-Thread Dispatch")
        println(" Total Elapsed: ${elapsedMs} ms")
        println(" Worker Threads: $threadNames")
        println("--------------------------------------------------")

        assertTrue(
            "All database tasks must run on background worker threads",
            threadNames.none { it.equals("main", ignoreCase = true) }
        )
    }
}
