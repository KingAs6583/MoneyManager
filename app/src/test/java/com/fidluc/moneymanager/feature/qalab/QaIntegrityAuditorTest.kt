package com.fidluc.moneymanager.feature.qalab

import com.fidluc.moneymanager.data.database.DatabaseSeeder
import com.fidluc.moneymanager.data.database.DefaultDataSeeder
import com.fidluc.moneymanager.database.BaseDatabaseTest
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QaIntegrityAuditorTest : BaseDatabaseTest() {

    @Test
    fun runUpdatedAtAudit_passesAfterSeeders_andDetectsZeroUpdatedAt() = runBlocking {
        val sqliteDb = db.openHelper.writableDatabase
        DefaultDataSeeder.injectProductionDefaults(sqliteDb)
        DatabaseSeeder.seedDatabase(sqliteDb)

        val passResult = QaIntegrityAuditor.runUpdatedAtAudit(db)
        assertTrue(passResult.summary, passResult.passed)

        sqliteDb.execSQL("UPDATE accounts SET updated_at = 0 WHERE id = 7")
        val failResult = QaIntegrityAuditor.runUpdatedAtAudit(db)
        assertFalse(failResult.passed)
        assertTrue(failResult.summary.contains("accounts(1)"))
    }

    @Test
    fun runSandboxAndCategoryAudit_passesOnCleanSeed_andDetectsOrphanStaged() = runBlocking {
        val sqliteDb = db.openHelper.writableDatabase
        DefaultDataSeeder.injectProductionDefaults(sqliteDb)
        DatabaseSeeder.seedDatabase(sqliteDb)

        val passResult = QaIntegrityAuditor.runSandboxAndCategoryAudit(db)
        assertTrue(passResult.summary, passResult.passed)

        sqliteDb.execSQL(
            "INSERT INTO staged_transactions (id, batch_id, target_account_id, timestamp, description, debit_amount, credit_amount, balance, fingerprint, duplicate_status, is_selected_for_move, status, created_at, updated_at) VALUES (99999, 99999, 10, 1000, 'Orphan', 100.0, 0.0, 0.0, 'fp_orphan', 'NONE', 1, 'PENDING', 1000, 1000)"
        )
        val failResult = QaIntegrityAuditor.runSandboxAndCategoryAudit(db)
        assertFalse(failResult.passed)
        assertTrue(failResult.summary.contains("1 orphan-batch"))
    }

    @Test
    fun runUpdatedAtAudit_failsLoudlyOnMissingTable() = runBlocking {
        val result = QaIntegrityAuditor.runUpdatedAtAudit(
            database = db,
            tables = listOf("nonexistent_qa_table")
        )
        assertFalse(result.passed)
        assertTrue(result.summary.contains("ERROR:"))
    }

    @Test
    fun runAllAudits_passesOnCleanSeededDb() = runBlocking {
        val sqliteDb = db.openHelper.writableDatabase
        DefaultDataSeeder.injectProductionDefaults(sqliteDb)
        DatabaseSeeder.seedDatabase(sqliteDb)

        val results = QaIntegrityAuditor.runAllAudits(db)
        assertTrue("Expected 6 audits, got ${results.size}", results.size == 6)
        assertTrue(
            "Expected all 6 audits to pass: ${results.filter { !it.passed }}",
            results.all { it.passed }
        )
    }

    @Test
    fun runEnvelopePoolAudit_excludesReversalJournalsMatchingEnvelopeDao() = runBlocking {
        val sqliteDb = db.openHelper.writableDatabase
        DefaultDataSeeder.injectProductionDefaults(sqliteDb)
        DatabaseSeeder.seedDatabase(sqliteDb)

        // Insert a reversal journal crediting a liquid CASH account (id=7) so it would cause a
        // false deficit if reversal_of_id IS NULL were missing.
        sqliteDb.execSQL(
            "INSERT INTO journal_entries (id, timestamp, description, reference_no, source_type, is_voided, reversal_of_id, created_at, updated_at) VALUES (88881, 1000, 'Reversal', 'REV-1', 'MANUAL', 0, 1, 1000, 1000)"
        )
        sqliteDb.execSQL(
            "INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (88881, 7, 'CREDIT', 9999999.0)"
        )
        sqliteDb.execSQL(
            "INSERT INTO ledger_entries (journal_id, account_id, entry_type, amount) VALUES (88881, 4, 'DEBIT', 9999999.0)"
        )

        val result = QaIntegrityAuditor.runEnvelopePoolAudit(db)
        assertTrue("Expected reversal journal excluded: ${result.summary}", result.passed)
    }

    @Test
    fun runBadDebtAndFyArchiveAudit_detectsOrphanOrInvalidFiscalSnapshot() = runBlocking {
        val sqliteDb = db.openHelper.writableDatabase
        DefaultDataSeeder.injectProductionDefaults(sqliteDb)
        DatabaseSeeder.seedDatabase(sqliteDb)

        val clean = QaIntegrityAuditor.runBadDebtAndFyArchiveAudit(db)
        assertTrue(clean.summary, clean.passed)

        sqliteDb.execSQL(
            "INSERT INTO account_fiscal_snapshots (account_id, fiscal_year, fy_start_timestamp, fy_end_timestamp, opening_balance, total_debit, total_credit, closing_balance, is_closed, last_recalculated_at) VALUES (7, 'FY 2025-26', 2000, 1000, 0.0, 0.0, 0.0, 0.0, 1, 1000)"
        )
        val fail = QaIntegrityAuditor.runBadDebtAndFyArchiveAudit(db)
        assertFalse(fail.passed)
        assertTrue(fail.summary.contains("1 invalid FY snapshot"))
    }
}
