package com.fidluc.moneymanager.feature.qalab

import android.content.Context
import com.fidluc.moneymanager.core.achievements.AchievementEngine
import com.fidluc.moneymanager.data.database.DatabaseStats
import com.fidluc.moneymanager.data.database.MoneyManagerDatabase
import com.fidluc.moneymanager.data.database.stresstest.StressDataSeeder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File

/**
 * Focused controller for QA database metrics, integrity audits, seeding, fixtures, and maintenance.
 */
internal class QaDatabaseController(
    private val database: MoneyManagerDatabase,
    private val achievementEngine: AchievementEngine,
    private val appContext: Context?,
    private val scope: CoroutineScope,
    private val isBusy: MutableStateFlow<Boolean>,
    private val emitStatus: (String) -> Unit,
    private val onStorageChanged: suspend () -> Unit
) {
    private val _stats = MutableStateFlow(DatabaseStats())
    val statsState: StateFlow<DatabaseStats> = _stats.asStateFlow()

    private val _auditResult = MutableStateFlow<QaAuditResult?>(null)
    val auditResultState: StateFlow<QaAuditResult?> = _auditResult.asStateFlow()

    private val _auditResultsList = MutableStateFlow<List<QaAuditResult>>(emptyList())
    val auditResultsListState: StateFlow<List<QaAuditResult>> = _auditResultsList.asStateFlow()

    fun refreshStats() {
        runQaAction(scope, emitStatus, "Stats refresh failed") {
            _stats.value = database.getDatabaseStats()
            onStorageChanged()
        }
    }

    suspend fun refreshStatsNow() {
        _stats.value = database.getDatabaseStats()
    }

    fun seedFullDemoData() {
        runQaBusyAction(scope, isBusy, emitStatus, "Seeding failed", Dispatchers.IO) {
            database.seedDemoData()
            achievementEngine.syncMilestonesSilently()
            _stats.value = database.getDatabaseStats()
            onStorageChanged()
            emitStatus("Demo ledger seeded successfully (all 21 Room entities covered)")
        }
    }

    fun seedStressTestData(count: Int = 10_000) {
        runQaBusyAction(scope, isBusy, emitStatus, "Stress seeding error", Dispatchers.IO) {
            val dbFile = appContext?.getDatabasePath(MoneyManagerDatabase.DATABASE_NAME)
            val walFile = dbFile?.let { File("${it.path}-wal") }
            val sizeBefore = (dbFile?.length() ?: 0L) + (walFile?.length() ?: 0L)

            val result = MoneyManagerDatabase.withMaintenanceMutex {
                val db = database.openHelper.writableDatabase
                val r = StressDataSeeder.seedStressData(db, journalCount = count)
                database.invalidationTracker.refreshVersionsAsync()
                r
            }

            val sizeAfter = (dbFile?.length() ?: 0L) + (walFile?.length() ?: 0L)
            val deltaText =
                QaPerformanceProfiler.formatBytes((sizeAfter - sizeBefore).coerceAtLeast(0L))
            _stats.value = database.getDatabaseStats()
            onStorageChanged()
            emitStatus(
                "Seeded ${result.journalsInserted} txns (${result.legsInserted} legs, ${result.stagedInserted} staged) in ${result.elapsedMs}ms (+$deltaText)"
            )
        }
    }

    fun seedRegressionFixtures() {
        runQaBusyAction(scope, isBusy, emitStatus, "Fixture seed failed") {
            val summary = QaRegressionFixtures.seedAllRegressionFixtures(database)
            _stats.value = database.getDatabaseStats()
            onStorageChanged()
            emitStatus(summary.message)
        }
    }

    fun clearRegressionFixtures() {
        runQaBusyAction(scope, isBusy, emitStatus, "Fixture cleanup failed") {
            val summary = QaRegressionFixtures.clearRegressionFixtures(database)
            _stats.value = database.getDatabaseStats()
            onStorageChanged()
            emitStatus(summary.message)
        }
    }

    fun resetToCleanDefaults() {
        runQaBusyAction(scope, isBusy, emitStatus, "Reset failed", Dispatchers.IO) {
            database.resetToProductionDefaults()
            _stats.value = database.getDatabaseStats()
            _auditResultsList.value = emptyList()
            _auditResult.value = null
            onStorageChanged()
            emitStatus("Database wiped & reset to clean production defaults (0 transactions)")
        }
    }

    fun optimizeDatabase() {
        runQaBusyAction(scope, isBusy, emitStatus, "Optimization error") {
            val result = database.optimizeDatabase()
            onStorageChanged()
            emitStatus(
                if (result.isSuccess) {
                    "Database compacted (VACUUM + WAL Checkpoint)"
                } else {
                    "Optimization failed: ${result.exceptionOrNull()?.message ?: "Unknown error"}"
                }
            )
        }
    }

    fun runLedgerParityAudit() = runAudit { QaIntegrityAuditor.runLedgerParityAudit(database) }
    fun runEnvelopePoolAudit() = runAudit { QaIntegrityAuditor.runEnvelopePoolAudit(database) }
    fun runUpdatedAtAudit() = runAudit { QaIntegrityAuditor.runUpdatedAtAudit(database) }
    fun runSandboxAndCategoryAudit() =
        runAudit { QaIntegrityAuditor.runSandboxAndCategoryAudit(database) }

    fun runPragmaHealthAudit() = runAudit { QaIntegrityAuditor.runPragmaHealthAudit(database) }
    fun runBadDebtAndFyArchiveAudit() =
        runAudit { QaIntegrityAuditor.runBadDebtAndFyArchiveAudit(database) }

    fun runAllAudits() {
        runQaBusyAction(scope, isBusy, emitStatus, "Audit suite error") {
            val results = QaIntegrityAuditor.runAllAudits(database)
            _auditResultsList.value = results
            val passed = results.count { it.passed }
            _auditResult.value = QaAuditResult(
                title = "Full Integrity Suite ($passed/${results.size} passed)",
                passed = passed == results.size,
                summary = if (passed == results.size) {
                    "PASS: All ${results.size} audits passed."
                } else {
                    "FAIL: ${results.size - passed} audit(s) reported issues. See cards below."
                },
                durationMs = results.sumOf { it.durationMs }
            )
            emitStatus("Integrity suite finished: $passed/${results.size} passed")
        }
    }

    private fun runAudit(block: suspend () -> QaAuditResult) {
        runQaBusyAction(scope, isBusy, emitStatus, "Audit error") {
            val result = block()
            _auditResult.value = result
            _auditResultsList.value = listOf(result)
            emitStatus(result.summary)
        }
    }
}
