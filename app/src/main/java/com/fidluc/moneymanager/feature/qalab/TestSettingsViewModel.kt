package com.fidluc.moneymanager.feature.qalab

import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.fidluc.moneymanager.BuildConfig
import com.fidluc.moneymanager.core.achievements.AchievementEngine
import com.fidluc.moneymanager.core.automation.StartupCatchUpEngine
import com.fidluc.moneymanager.core.cloud.worker.GoogleDriveAutoBackupScheduler
import com.fidluc.moneymanager.core.cloud.worker.GoogleDriveAutoBackupWorker
import com.fidluc.moneymanager.core.data.portability.LocalAutoBackupScheduler
import com.fidluc.moneymanager.core.data.portability.LocalAutoBackupWorker
import com.fidluc.moneymanager.core.datastore.AppConfigDataStore
import com.fidluc.moneymanager.core.utils.AppLogger
import com.fidluc.moneymanager.data.database.DatabaseStats
import com.fidluc.moneymanager.data.database.MoneyManagerDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit

@Immutable
data class QaGamificationUiState(
    val currentStreakDays: Int = 0,
    val longestStreakDays: Int = 0,
    val unlockedBadgesCount: Int = 0,
    val isOnboardingCompleted: Boolean = true
)

@Immutable
data class QaControlsUiState(
    val isLoggingEnabled: Boolean = AppLogger.enableLogging,
    val isBusy: Boolean = false
)

@Immutable
data class WorkerStatusUi(
    val stateLabel: String = "NOT SCHEDULED",
    val runAttemptCount: Int = 0,
    val isScheduledOrRunning: Boolean = false
)

class TestSettingsViewModel(
    private val database: MoneyManagerDatabase,
    private val appConfigDataStore: AppConfigDataStore,
    private val achievementEngine: AchievementEngine,
    private val startupCatchUpEngine: StartupCatchUpEngine,
    private val appContext: Context? = null
) : ViewModel() {

    private val _stats = MutableStateFlow(DatabaseStats())
    val statsState: StateFlow<DatabaseStats> = _stats.asStateFlow()

    private val _isLoggingEnabled = MutableStateFlow(AppLogger.enableLogging)
    private val _isBusy = MutableStateFlow(false)

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _auditResult = MutableStateFlow<QaAuditResult?>(null)
    val auditResultState: StateFlow<QaAuditResult?> = _auditResult.asStateFlow()

    val gamificationState: StateFlow<QaGamificationUiState> = combine(
        appConfigDataStore.currentStreakDaysFlow,
        appConfigDataStore.longestStreakDaysFlow,
        appConfigDataStore.unlockedBadgesFlow,
        appConfigDataStore.isOnboardingCompletedFlow
    ) { streak, longest, badges, onboarding ->
        QaGamificationUiState(
            currentStreakDays = streak,
            longestStreakDays = longest,
            unlockedBadgesCount = badges.size,
            isOnboardingCompleted = onboarding
        )
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = QaGamificationUiState()
    )

    val qaControlsState: StateFlow<QaControlsUiState> = combine(
        _isLoggingEnabled,
        _isBusy
    ) { logging, busy ->
        QaControlsUiState(isLoggingEnabled = logging, isBusy = busy)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = QaControlsUiState()
    )

    val localWorkerStatus: StateFlow<WorkerStatusUi> =
        observeWorker(LocalAutoBackupWorker.WORK_NAME)
    val driveWorkerStatus: StateFlow<WorkerStatusUi> =
        observeWorker(GoogleDriveAutoBackupWorker.WORK_NAME)

    private fun observeWorker(workName: String): StateFlow<WorkerStatusUi> {
        val ctx = appContext ?: return MutableStateFlow(WorkerStatusUi()).asStateFlow()
        return WorkManager.getInstance(ctx)
            .getWorkInfosForUniqueWorkFlow(workName)
            .map { infos -> mapWorkInfos(infos) }
            .flowOn(Dispatchers.Default)
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = WorkerStatusUi()
            )
    }

    private fun mapWorkInfos(infos: List<WorkInfo>): WorkerStatusUi {
        val info = infos.firstOrNull() ?: return WorkerStatusUi()
        val active = info.state == WorkInfo.State.ENQUEUED || info.state == WorkInfo.State.RUNNING
        return WorkerStatusUi(
            stateLabel = info.state.name,
            runAttemptCount = info.runAttemptCount,
            isScheduledOrRunning = active
        )
    }

    init {
        if (!BuildConfig.DEBUG) {
            throw SecurityException("QA Lab is disabled in release builds")
        }
        refreshStats()
    }

    fun refreshStats() {
        viewModelScope.launch {
            _stats.value = database.getDatabaseStats()
        }
    }

    fun seedFullDemoData() {
        if (_isBusy.value) return
        viewModelScope.launch(Dispatchers.IO) {
            _isBusy.value = true
            try {
                database.seedDemoData()
                achievementEngine.evaluateDailyStreak()
                achievementEngine.evaluateFinancialMilestones()
                _stats.value = database.getDatabaseStats()
                _statusMessage.value =
                    "Demo ledger seeded successfully (30 balanced entries, 19 entities)"
            } catch (e: Exception) {
                _statusMessage.value = "Seeding failed: ${e.message}"
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun seedStressTestData(count: Int = 10_000) {
        if (_isBusy.value) return
        viewModelScope.launch(Dispatchers.IO) {
            _isBusy.value = true
            try {
                com.fidluc.moneymanager.data.database.MoneyManagerDatabase.withMaintenanceMutex {
                    val db = database.openHelper.writableDatabase
                    com.fidluc.moneymanager.data.database.stresstest.StressDataSeeder.seedStressData(
                        db,
                        journalCount = count
                    )
                    database.invalidationTracker.refreshVersionsAsync()
                }
                _stats.value = database.getDatabaseStats()
                _statusMessage.value =
                    "Stress test dataset seeded ($count transactions, 2x ledger legs)"
            } catch (e: Exception) {
                _statusMessage.value = "Stress seeding error: ${e.message}"
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun resetToCleanDefaults() {
        if (_isBusy.value) return
        viewModelScope.launch(Dispatchers.IO) {
            _isBusy.value = true
            try {
                database.resetToProductionDefaults()
                _stats.value = database.getDatabaseStats()
                _statusMessage.value =
                    "Database wiped & reset to clean production defaults (0 transactions)"
            } catch (e: Exception) {
                _statusMessage.value = "Reset failed: ${e.message}"
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun optimizeDatabase() {
        if (_isBusy.value) return
        viewModelScope.launch {
            _isBusy.value = true
            try {
                val result = database.optimizeDatabase()
                if (result.isSuccess) {
                    _statusMessage.value = "Database compacted (VACUUM + WAL Checkpoint)"
                } else {
                    _statusMessage.value = "Optimization failed"
                }
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun runLedgerParityAudit() {
        if (_isBusy.value) return
        viewModelScope.launch {
            _isBusy.value = true
            try {
                val result = QaIntegrityAuditor.runLedgerParityAudit(database)
                _auditResult.value = result
                _statusMessage.value = result.summary
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun runEnvelopePoolAudit() {
        runAudit { QaIntegrityAuditor.runEnvelopePoolAudit(database) }
    }

    fun runUpdatedAtAudit() {
        runAudit { QaIntegrityAuditor.runUpdatedAtAudit(database) }
    }

    fun runSandboxAndCategoryAudit() {
        runAudit { QaIntegrityAuditor.runSandboxAndCategoryAudit(database) }
    }

    private fun runAudit(block: suspend () -> QaAuditResult) {
        if (_isBusy.value) return
        viewModelScope.launch {
            _isBusy.value = true
            try {
                val result = block()
                _auditResult.value = result
                _statusMessage.value = result.summary
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun simulateTimeJump(days: Int, runCatchUp: Boolean = true) {
        require(days in 1..3650) { "Time jump must be between 1 and 3650 days" }
        if (_isBusy.value) return
        viewModelScope.launch(Dispatchers.IO) {
            _isBusy.value = true
            try {
                val shiftMs = TimeUnit.DAYS.toMillis(days.toLong())
                val simulatedPast = System.currentTimeMillis() - shiftMs
                appConfigDataStore.setLastCatchUpTimestamp(simulatedPast)
                val recurringShifted =
                    database.recurringTransactionDao().shiftActiveDueDatesBack(shiftMs)
                val deprecShifted = database.assetDao().shiftPendingDepreciationDatesBack(shiftMs)
                if (runCatchUp) {
                    startupCatchUpEngine.catchUpIfNecessary()
                    achievementEngine.evaluateDailyStreak()
                    achievementEngine.evaluateFinancialMilestones()
                }
                _stats.value = database.getDatabaseStats()
                val suffix = if (runCatchUp) " & Catch-Up executed" else " (pending items ready)"
                _statusMessage.value =
                    "Jumped ${days}d: $recurringShifted recurring, $deprecShifted deprec shifted$suffix"
            } catch (e: Exception) {
                _statusMessage.value = "Time-travel error: ${e.message}"
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun runLocalBackupWorkerNow() {
        val ctx = appContext ?: return
        WorkManager.getInstance(ctx).enqueueUniqueWork(
            "qa_test_local_backup",
            ExistingWorkPolicy.REPLACE,
            OneTimeWorkRequestBuilder<LocalAutoBackupWorker>().build()
        )
        _statusMessage.value = "Enqueued one-time LocalAutoBackupWorker test run"
    }

    fun cancelLocalBackupWorker() {
        val ctx = appContext ?: return
        LocalAutoBackupScheduler.cancel(ctx)
        _statusMessage.value = "Cancelled scheduled LocalAutoBackupWorker"
    }

    fun runDriveBackupWorkerNow() {
        val ctx = appContext ?: return
        WorkManager.getInstance(ctx).enqueueUniqueWork(
            "qa_test_drive_backup",
            ExistingWorkPolicy.REPLACE,
            OneTimeWorkRequestBuilder<GoogleDriveAutoBackupWorker>().build()
        )
        _statusMessage.value = "Enqueued one-time GoogleDriveAutoBackupWorker test run"
    }

    fun cancelDriveBackupWorker() {
        val ctx = appContext ?: return
        GoogleDriveAutoBackupScheduler.cancel(ctx)
        _statusMessage.value = "Cancelled scheduled GoogleDriveAutoBackupWorker"
    }

    fun toggleLogging(enabled: Boolean) {
        AppLogger.enableLogging = enabled
        _isLoggingEnabled.value = enabled
        _statusMessage.value = if (enabled) "App logging enabled" else "App logging silenced"
    }

    fun setStreakDays(days: Int) {
        viewModelScope.launch {
            achievementEngine.forceSetStreak(days)
            _statusMessage.value = "Streak set to $days days"
        }
    }

    fun unlockAllBadges() {
        viewModelScope.launch {
            achievementEngine.unlockAllBadges()
            _statusMessage.value = "All achievement badges unlocked"
        }
    }

    fun resetAllMilestones() {
        viewModelScope.launch {
            achievementEngine.resetAllMilestones()
            _statusMessage.value = "All milestones and badges reset to zero"
        }
    }

    fun setOnboardingCompleted(completed: Boolean) {
        viewModelScope.launch {
            appConfigDataStore.setOnboardingCompleted(completed)
            _statusMessage.value = if (completed) {
                "Onboarding marked as completed"
            } else {
                "Onboarding reset. Relaunch to test"
            }
        }
    }

    fun runStartupCatchUp() {
        if (_isBusy.value) return
        viewModelScope.launch {
            _isBusy.value = true
            try {
                startupCatchUpEngine.catchUpIfNecessary()
                achievementEngine.evaluateDailyStreak()
                achievementEngine.evaluateFinancialMilestones()
                _stats.value = database.getDatabaseStats()
                _statusMessage.value = "Startup catch-up engine executed successfully"
            } catch (e: Exception) {
                _statusMessage.value = "Catch-up error: ${e.message}"
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    companion object {
        fun Factory(
            database: MoneyManagerDatabase,
            appConfigDataStore: AppConfigDataStore,
            achievementEngine: AchievementEngine,
            startupCatchUpEngine: StartupCatchUpEngine,
            appContext: Context? = null
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                TestSettingsViewModel(
                    database = database,
                    appConfigDataStore = appConfigDataStore,
                    achievementEngine = achievementEngine,
                    startupCatchUpEngine = startupCatchUpEngine,
                    appContext = appContext
                )
            }
        }
    }
}
