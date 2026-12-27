package com.fidluc.moneymanager.feature.qalab

import androidx.work.workDataOf
import com.fidluc.moneymanager.data.database.DatabaseSeeder
import com.fidluc.moneymanager.data.database.DefaultDataSeeder
import com.fidluc.moneymanager.data.database.stresstest.StressDataSeeder
import com.fidluc.moneymanager.data.repository.AccountRepository
import com.fidluc.moneymanager.data.repository.AssetRepository
import com.fidluc.moneymanager.data.repository.DebtLoanRepository
import com.fidluc.moneymanager.data.repository.InvestmentRepository
import com.fidluc.moneymanager.data.repository.TransactionRepository
import com.fidluc.moneymanager.database.BaseDatabaseTest
import com.fidluc.moneymanager.feature.qalab.workers.QaWorkerTestContract
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QaLabNewToolsTest : BaseDatabaseTest() {

    @Test
    fun stressDataSeeder_isIdempotentAcrossRepeatedRuns() = runBlocking {
        val sqliteDb = db.openHelper.writableDatabase
        DefaultDataSeeder.injectProductionDefaults(sqliteDb)
        DatabaseSeeder.seedDatabase(sqliteDb)

        val first = StressDataSeeder.seedStressData(sqliteDb, journalCount = 25, stagedRowCount = 5)
        val second =
            StressDataSeeder.seedStressData(sqliteDb, journalCount = 25, stagedRowCount = 5)

        assertEquals(25, first.journalsInserted)
        assertEquals(50, first.legsInserted)
        assertEquals(5, first.stagedInserted)
        assertEquals(25, second.journalsInserted)
        assertEquals(50, second.legsInserted)
        assertEquals(5, second.stagedInserted)

        val parity = QaIntegrityAuditor.runLedgerParityAudit(db)
        assertTrue(parity.summary, parity.passed)
    }

    @Test
    fun regressionFixtures_seedAndExactCleanupPreserveUserRows() = runBlocking {
        val sqliteDb = db.openHelper.writableDatabase
        DefaultDataSeeder.injectProductionDefaults(sqliteDb)
        DatabaseSeeder.seedDatabase(sqliteDb)

        sqliteDb.execSQL(
            "INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, created_at, updated_at) VALUES (500001, 1700000000000, 'QA note from real user', 'USER-KEEP-1', 'MANUAL', 0, 1700000000000, 1700000000000)"
        )

        val seeded = QaRegressionFixtures.seedAllRegressionFixtures(db)
        assertEquals(5, seeded.seededItems)

        val parityAfterSeed = QaIntegrityAuditor.runLedgerParityAudit(db)
        assertTrue(parityAfterSeed.summary, parityAfterSeed.passed)

        val cleaned = QaRegressionFixtures.clearRegressionFixtures(db)
        assertTrue(cleaned.seededItems > 0)

        val userRowExists = sqliteDb.query(
            "SELECT COUNT(*) FROM journal_entries WHERE reference_no = 'USER-KEEP-1'"
        ).use { c -> c.moveToFirst() && c.getInt(0) == 1 }
        assertTrue("Real user row containing 'QA' must survive cleanup", userRowExists)

        val remainingFixtures = sqliteDb.query(
            "SELECT COUNT(*) FROM journal_entries WHERE reference_no LIKE 'QA-REG-%'"
        ).use { c -> if (c.moveToFirst()) c.getInt(0) else 0 }
        assertEquals(0, remainingFixtures)
    }

    @Test
    fun capitalCleanup_removesOldQaCapJournalsBeyondRecent500Rows() = runBlocking {
        val sqliteDb = db.openHelper.writableDatabase
        DefaultDataSeeder.injectProductionDefaults(sqliteDb)
        DatabaseSeeder.seedDatabase(sqliteDb)

        val accountRepo = AccountRepository(accountDao)
        val assetRepo = AssetRepository(assetDao, ledgerDao, accountDao, debtLoanDao)
        val debtRepo = DebtLoanRepository(debtLoanDao, accountDao, ledgerDao)
        val invRepo = InvestmentRepository(investmentDao, investmentTradeDao, ledgerDao, accountDao)
        val txRepo = TransactionRepository(ledgerDao, accountDao, investmentTradeDao, investmentDao)

        QaCapitalSeedHelper.seedSampleCapitalData(accountRepo, assetRepo, debtRepo, invRepo)
        // Push the seeded QA-CAP: journals well beyond observeRecentTransactions(limit = 500)
        StressDataSeeder.seedStressData(sqliteDb, journalCount = 550, stagedRowCount = 0)

        QaCapitalSeedHelper.clearQaCapitalData(accountRepo, txRepo, assetRepo, db)

        val remainingQaCap = sqliteDb.query(
            "SELECT COUNT(*) FROM journal_entries WHERE reference_no LIKE 'QA-CAP-%' OR description LIKE '%QA-CAP:%'"
        ).use { c -> if (c.moveToFirst()) c.getInt(0) else 0 }
        assertEquals(0, remainingQaCap)

        val remainingQaAssets = sqliteDb.query(
            "SELECT COUNT(*) FROM asset_holdings WHERE asset_name LIKE 'QA-CAP:%'"
        ).use { c -> if (c.moveToFirst()) c.getInt(0) else 0 }
        assertEquals(0, remainingQaAssets)

        val remainingQaLoans = sqliteDb.query(
            "SELECT COUNT(*) FROM debt_loans WHERE counterparty_name LIKE 'QA-CAP:%'"
        ).use { c -> if (c.moveToFirst()) c.getInt(0) else 0 }
        assertEquals(0, remainingQaLoans)

        val remainingQaPositions = sqliteDb.query(
            "SELECT COUNT(*) FROM investment_positions WHERE name LIKE 'QA-CAP:%'"
        ).use { c -> if (c.moveToFirst()) c.getInt(0) else 0 }
        assertEquals(0, remainingQaPositions)
    }

    @Test
    fun performanceProfiler_ignoresSmallOuterTableLoopsAndExecutesHotQueries() = runBlocking {
        assertTrue(QaPerformanceProfiler.detectFullTableScan(listOf("SCAN journal_entries")))
        assertFalse(
            QaPerformanceProfiler.detectFullTableScan(
                listOf("SCAN ledger_entries USING INDEX index_ledger_account")
            )
        )
        assertFalse(
            QaPerformanceProfiler.detectFullTableScan(
                listOf(
                    "SCAN TABLE accounts AS a",
                    "SEARCH TABLE ledger_entries AS l USING COVERING INDEX index_ledger_account_journal (account_id=?)"
                )
            )
        )
        assertTrue(
            QaPerformanceProfiler.detectFullTableScan(
                listOf(
                    "SCAN TABLE accounts_extra AS a",
                    "SEARCH TABLE ledger_entries AS l USING COVERING INDEX index_ledger_account_journal (account_id=?)"
                )
            )
        )
        assertEquals(PerfBudgetStatus.GOOD, QaPerformanceProfiler.classifyBudget(4.2))
        assertEquals(PerfBudgetStatus.WARN, QaPerformanceProfiler.classifyBudget(25.0))
        assertEquals(PerfBudgetStatus.SLOW, QaPerformanceProfiler.classifyBudget(80.0))

        val sqliteDb = db.openHelper.writableDatabase
        DefaultDataSeeder.injectProductionDefaults(sqliteDb)
        DatabaseSeeder.seedDatabase(sqliteDb)

        val results = QaPerformanceProfiler.runBenchmarksAndPlans(db)
        assertEquals(7, results.size)
        assertTrue(
            "Expected all benchmark queries to execute cleanly: $results",
            results.all { it.elapsedMs >= 0.0 && it.planSteps.isNotEmpty() }
        )
    }

    @Test
    fun workerTestContract_buildsResultDataWithStatusAndDuration() {
        val start = System.nanoTime() - 10_000_000L
        val data = QaWorkerTestContract.buildResultData("FORCE_SAVED: test.db", start)
        assertEquals(
            "FORCE_SAVED: test.db",
            data.getString(QaWorkerTestContract.KEY_STATUS_MESSAGE)
        )
        assertTrue(data.getLong(QaWorkerTestContract.KEY_DURATION_MS, -1L) >= 0L)
        assertTrue(
            QaWorkerTestContract.isSimulateFailureRequested(
                workDataOf(QaWorkerTestContract.KEY_SIMULATE_FAILURE to true)
            )
        )
    }
}
