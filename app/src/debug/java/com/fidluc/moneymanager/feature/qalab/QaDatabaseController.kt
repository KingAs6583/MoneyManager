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
import kotlinx.coroutines.launch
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
    private val statusMessage: MutableStateFlow<String?>,
    private val onStorageChanged: suspend () -> Unit
) {
    private val _stats = MutableStateFlow(DatabaseStats())
    val statsState: StateFlow<DatabaseStats> = _stats.asStateFlow()

    private val _auditResult = MutableStateFlow<QaAuditResult?>(null)
    val auditResultState: StateFlow<QaAuditResult?> = _auditResult.asStateFlow()

    private val _auditResultsList = MutableStateFlow<List<QaAuditResult>>(emptyList())
    val auditResultsListState: StateFlow<List<QaAuditResult>> = _auditResultsList.asStateFlow()

    fun refreshStats() {
        scope.launch {
            try {
                _stats.value = database.getDatabaseStats()
                onStorageChanged()
            } catch (e: Exception) {
                statusMessage.value = "Stats refresh failed: ${e.message}"
            }
        }
    }

    suspend fun refreshStatsNow() {
        _stats.value = database.getDatabaseStats()
    }

    fun seedFullDemoData() {
        if (isBusy.value) return
        scope.launch(Dispatchers.IO) {
            isBusy.value = true
            try {
                database.seedDemoData()
                achievementEngine.evaluateDailyStreak()
                achievementEngine.evaluateFinancialMilestones()
                _stats.value = database.getDatabaseStats()
                onStorageChanged()
                statusMessage.value =
                    "Demo ledger seeded successfully (all 21 Room entities covered)"
            } catch (e: Exception) {
                statusMessage.value = "Seeding failed: ${e.message}"
            } finally {
                isBusy.value = false
            }
        }
    }

    fun seedStressTestData(count: Int = 10_000) {
        if (isBusy.value) return
        scope.launch(Dispatchers.IO) {
            isBusy.value = true
            try {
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
                statusMessage.value =
                    "Seeded ${result.journalsInserted} txns (${result.legsInserted} legs, ${result.stagedInserted} staged) in ${result.elapsedMs}ms (+$deltaText)"
            } catch (e: Exception) {
                statusMessage.value = "Stress seeding error: ${e.message}"
            } finally {
                isBusy.value = false
            }
        }
    }

    fun seedRegressionFixtures() {
        if (isBusy.value) return
        scope.launch {
            isBusy.value = true
            try {
                val summary = QaRegressionFixtures.seedAllRegressionFixtures(database)
                _stats.value = database.getDatabaseStats()
                onStorageChanged()
                statusMessage.value = summary.message
            } catch (e: Exception) {
                statusMessage.value = "Fixture seed failed: ${e.message}"
            } finally {
                isBusy.value = false
            }
        }
    }

    fun clearRegressionFixtures() {
        if (isBusy.value) return
        scope.launch {
            isBusy.value = true
            try {
                val summary = QaRegressionFixtures.clearRegressionFixtures(database)
                _stats.value = database.getDatabaseStats()
                onStorageChanged()
                statusMessage.value = summary.message
            } catch (e: Exception) {
                statusMessage.value = "Fixture cleanup failed: ${e.message}"
            } finally {
                isBusy.value = false
            }
        }
    }

    fun resetToCleanDefaults() {
        if (isBusy.value) return
        scope.launch(Dispatchers.IO) {
            isBusy.value = true
            try {
                database.resetToProductionDefaults()
                _stats.value = database.getDatabaseStats()
                _auditResultsList.value = emptyList()
                _auditResult.value = null
                onStorageChanged()
                statusMessage.value =
                    "Database wiped & reset to clean production defaults (0 transactions)"
            } catch (e: Exception) {
                statusMessage.value = "Reset failed: ${e.message}"
            } finally {
                isBusy.value = false
            }
        }
    }

    fun optimizeDatabase() {
        if (isBusy.value) return
        scope.launch {
            isBusy.value = true
            try {
                val result = database.optimizeDatabase()
                onStorageChanged()
                statusMessage.value = if (result.isSuccess) {
                    "Database compacted (VACUUM + WAL Checkpoint)"
                } else {
                    "Optimization failed"
                }
            } catch (e: Exception) {
                statusMessage.value = "Optimization error: ${e.message}"
            } finally {
                isBusy.value = false
            }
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
        if (isBusy.value) return
        scope.launch {
            isBusy.value = true
            try {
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
                statusMessage.value = "Integrity suite finished: $passed/${results.size} passed"
            } catch (e: Exception) {
                statusMessage.value = "Audit suite error: ${e.message}"
            } finally {
                isBusy.value = false
            }
        }
    }

    private fun runAudit(block: suspend () -> QaAuditResult) {
        if (isBusy.value) return
        scope.launch {
            isBusy.value = true
            try {
                val result = block()
                _auditResult.value = result
                _auditResultsList.value = listOf(result)
                statusMessage.value = result.summary
            } catch (e: Exception) {
                statusMessage.value = "Audit error: ${e.message}"
            } finally {
                isBusy.value = false
            }
        }
    }
}
