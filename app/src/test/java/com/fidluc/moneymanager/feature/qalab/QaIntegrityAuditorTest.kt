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
}
