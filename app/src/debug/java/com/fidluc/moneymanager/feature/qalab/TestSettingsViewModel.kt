package com.fidluc.moneymanager.feature.qalab

import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.fidluc.moneymanager.core.achievements.AchievementEngine
import com.fidluc.moneymanager.core.automation.StartupCatchUpEngine
import com.fidluc.moneymanager.core.datastore.AppConfigDataStore
import com.fidluc.moneymanager.core.datastore.AppSettingsDataStore
import com.fidluc.moneymanager.core.utils.AppLogger
import com.fidluc.moneymanager.data.database.DatabaseStats
import com.fidluc.moneymanager.data.database.MoneyManagerDatabase
import com.fidluc.moneymanager.domain.privacy.NumberScaleSystem
import com.fidluc.moneymanager.domain.privacy.PrivacyScalerMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import java.util.concurrent.TimeUnit

@Immutable
data class QaGamificationUiState(
    val currentStreakDays: Int = 0,
    val longestStreakDays: Int = 0,
    val unlockedBadgesCount: Int = 0,
    val isOnboardingCompleted: Boolean = true,
    val privacyScalerMode: String = PrivacyScalerMode.NORMAL.name,
    val numberScaleSystem: String = NumberScaleSystem.INDIAN.name
)

@Immutable
data class QaControlsUiState(
    val isLoggingEnabled: Boolean = AppLogger.enableLogging,
    val isStrictModeEnabled: Boolean = QaStrictModeController.isEnabled(),
    val isBusy: Boolean = false
)

/**
 * Thin coordinator ViewModel for the debug-only Testing & QA Lab.
 * Delegates database/audit ops, perf profiling, and WorkManager controls to focused controllers.
 */
class TestSettingsViewModel(
    private val database: MoneyManagerDatabase,
    private val appConfigDataStore: AppConfigDataStore,
    private val achievementEngine: AchievementEngine,
    private val startupCatchUpEngine: StartupCatchUpEngine,
    appContext: Context? = null,
    appSettingsDataStore: AppSettingsDataStore? = null
) : ViewModel() {

    private val _isLoggingEnabled = MutableStateFlow(AppLogger.enableLogging)
    private val _isBusy = MutableStateFlow(false)
    private val _statusMessage = Channel<String>(Channel.BUFFERED)
    val statusMessage: Flow<String> = _statusMessage.receiveAsFlow()

    private fun emitStatus(message: String) {
        _statusMessage.trySend(message)
    }

    private val perfController = QaPerfController(
        database = database,
        appContext = appContext,
        scope = viewModelScope,
        isBusy = _isBusy,
        emitStatus = ::emitStatus
    )

    private val databaseController = QaDatabaseController(
        database = database,
        achievementEngine = achievementEngine,
        appContext = appContext,
        scope = viewModelScope,
        isBusy = _isBusy,
        emitStatus = ::emitStatus,
        onStorageChanged = { perfController.refreshStorageMemoryNow(triggerGc = false) }
    )

    private val workersController = QaWorkersController(
        appContext = appContext,
        scope = viewModelScope,
        emitStatus = ::emitStatus
    )

    val statsState: StateFlow<DatabaseStats> = databaseController.statsState
    val auditResultsListState: StateFlow<List<QaAuditResult>> =
        databaseController.auditResultsListState
    val queryBenchmarksState: StateFlow<List<QueryBenchmarkResult>> =
        perfController.queryBenchmarksState
    val storageMemorySnapshotState: StateFlow<StorageMemorySnapshot> =
        perfController.storageMemorySnapshotState
    val localWorkerStatus: StateFlow<WorkerStatusUi> = workersController.localWorkerStatus
    val driveWorkerStatus: StateFlow<WorkerStatusUi> = workersController.driveWorkerStatus
    val taxWorkerStatus: StateFlow<WorkerStatusUi> = workersController.taxWorkerStatus
    val workerRunLogState: StateFlow<List<WorkerRunLogEntry>> = workersController.workerRunLogState
    val hasNotificationPermissionState: StateFlow<Boolean> =
        workersController.hasNotificationPermissionState

    val gamificationState: StateFlow<QaGamificationUiState> = combine(
        appConfigDataStore.currentStreakDaysFlow,
        appConfigDataStore.longestStreakDaysFlow,
        appConfigDataStore.unlockedBadgesFlow,
        appConfigDataStore.isOnboardingCompletedFlow,
        appSettingsDataStore?.privacyModeFlow ?: MutableStateFlow(PrivacyScalerMode.NORMAL),
        appSettingsDataStore?.numberScaleSystemFlow ?: MutableStateFlow(NumberScaleSystem.INDIAN)
    ) { arr ->
        @Suppress("UNCHECKED_CAST")
        QaGamificationUiState(
            currentStreakDays = arr[0] as Int,
            longestStreakDays = arr[1] as Int,
            unlockedBadgesCount = (arr[2] as Set<String>).size,
            isOnboardingCompleted = arr[3] as Boolean,
            privacyScalerMode = (arr[4] as PrivacyScalerMode).name,
            numberScaleSystem = (arr[5] as NumberScaleSystem).name
        )
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = QaGamificationUiState()
    )

    val qaControlsState: StateFlow<QaControlsUiState> = combine(
        _isLoggingEnabled,
        perfController.isStrictModeEnabledState,
        _isBusy
    ) { logging, strict, busy ->
        QaControlsUiState(
            isLoggingEnabled = logging,
            isStrictModeEnabled = strict,
            isBusy = busy
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = QaControlsUiState()
    )

    init {
        refreshStats()
    }

    // --- Database, Audits, Seeding & Fixtures ---
    fun refreshStats() = databaseController.refreshStats()
    fun seedFullDemoData() = databaseController.seedFullDemoData()
    fun seedStressTestData(count: Int = 10_000) = databaseController.seedStressTestData(count)
    fun seedRegressionFixtures() = databaseController.seedRegressionFixtures()
    fun clearRegressionFixtures() = databaseController.clearRegressionFixtures()
    fun resetToCleanDefaults() = databaseController.resetToCleanDefaults()
    fun optimizeDatabase() = databaseController.optimizeDatabase()
    fun runLedgerParityAudit() = databaseController.runLedgerParityAudit()
    fun runEnvelopePoolAudit() = databaseController.runEnvelopePoolAudit()
    fun runUpdatedAtAudit() = databaseController.runUpdatedAtAudit()
    fun runSandboxAndCategoryAudit() = databaseController.runSandboxAndCategoryAudit()
    fun runPragmaHealthAudit() = databaseController.runPragmaHealthAudit()
    fun runBadDebtAndFyArchiveAudit() = databaseController.runBadDebtAndFyArchiveAudit()
    fun runAllAudits() = databaseController.runAllAudits()

    // --- Performance, Storage & StrictMode ---
    fun refreshStorageMemorySnapshot(triggerGc: Boolean = false) =
        perfController.refreshStorageMemorySnapshot(triggerGc)

    fun runQueryBenchmarks() = perfController.runQueryBenchmarks()
    fun toggleStrictMode(enabled: Boolean) = perfController.toggleStrictMode(enabled)

    // --- WorkManager & Notifications ---
    fun runWorker(
        target: QaWorkerTarget,
        forceTest: Boolean,
        bypassConstraints: Boolean,
        simulateFailure: Boolean
    ) = workersController.runWorker(target, forceTest, bypassConstraints, simulateFailure)

    fun cancelWorkerTest(target: QaWorkerTarget) = workersController.cancelWorkerTest(target)
    fun cancelWorkerPeriodic(target: QaWorkerTarget) =
        workersController.cancelWorkerPeriodic(target)

    fun clearWorkerLog() = workersController.clearWorkerLog()
    fun refreshNotificationPermission() = workersController.refreshNotificationPermission()
    fun sendTestNotification() = workersController.sendTestNotification()

    // --- Diagnostics, Gamification, Onboarding & Time-Travel ---
    fun toggleLogging(enabled: Boolean) {
        AppLogger.enableLogging = enabled
        _isLoggingEnabled.value = enabled
        emitStatus(if (enabled) "App logging enabled" else "App logging silenced")
    }

    fun setStreakDays(days: Int) {
        runQaAction(viewModelScope, ::emitStatus, "Set streak failed") {
            achievementEngine.forceSetStreak(days)
            emitStatus("Streak set to $days days")
        }
    }

    fun unlockAllBadges() {
        runQaAction(viewModelScope, ::emitStatus, "Unlock badges failed") {
            achievementEngine.unlockAllBadges()
            emitStatus("All achievement badges unlocked")
        }
    }

    fun resetAllMilestones() {
        runQaAction(viewModelScope, ::emitStatus, "Reset milestones failed") {
            achievementEngine.resetAllMilestones()
            emitStatus("All milestones and badges reset to zero")
        }
    }

    fun setOnboardingCompleted(completed: Boolean) {
        runQaAction(viewModelScope, ::emitStatus, "Set onboarding failed") {
            appConfigDataStore.setOnboardingCompleted(completed)
            emitStatus(
                if (completed) {
                    "Onboarding marked as completed"
                } else {
                    "Onboarding reset. Relaunch to test"
                }
            )
        }
    }

    fun simulateTimeJump(days: Int, runCatchUp: Boolean = true) {
        require(days in 1..3650) { "Time jump must be between 1 and 3650 days" }
        runQaBusyAction(
            viewModelScope,
            _isBusy,
            ::emitStatus,
            "Time-travel error",
            Dispatchers.IO
        ) {
            val shiftMs = TimeUnit.DAYS.toMillis(days.toLong())
            appConfigDataStore.setLastCatchUpTimestamp(System.currentTimeMillis() - shiftMs)
            val recurringShifted =
                database.recurringTransactionDao().shiftActiveDueDatesBack(shiftMs)
            val deprecShifted = database.assetDao().shiftPendingDepreciationDatesBack(shiftMs)
            val envelopeMovementsShifted = if (runCatchUp) {
                database.envelopeDao().shiftAllMovementTimestampsBack(shiftMs)
            } else 0
            val goalDatesShifted = if (runCatchUp) {
                database.envelopeDao().shiftActiveGoalTargetDatesBack(shiftMs)
            } else 0
            if (runCatchUp) {
                startupCatchUpEngine.catchUpIfNecessary()
                achievementEngine.evaluateDailyStreak()
                achievementEngine.evaluateFinancialMilestones()
            }
            databaseController.refreshStatsNow()
            val suffix = if (runCatchUp) " & Catch-Up executed" else " (pending items ready)"
            emitStatus(
                "Jumped ${days}d: $recurringShifted recurring, $deprecShifted deprec, $envelopeMovementsShifted env tx, $goalDatesShifted goals shifted$suffix"
            )
        }
    }

    fun runStartupCatchUp() {
        runQaBusyAction(viewModelScope, _isBusy, ::emitStatus, "Catch-up error") {
            startupCatchUpEngine.catchUpIfNecessary()
            achievementEngine.evaluateDailyStreak()
            achievementEngine.evaluateFinancialMilestones()
            databaseController.refreshStatsNow()
            emitStatus("Startup catch-up engine executed successfully")
        }
    }

    companion object {
        fun Factory(
            database: MoneyManagerDatabase,
            appConfigDataStore: AppConfigDataStore,
            achievementEngine: AchievementEngine,
            startupCatchUpEngine: StartupCatchUpEngine,
            appContext: Context? = null,
            appSettingsDataStore: AppSettingsDataStore? = null
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                TestSettingsViewModel(
                    database = database,
                    appConfigDataStore = appConfigDataStore,
                    achievementEngine = achievementEngine,
                    startupCatchUpEngine = startupCatchUpEngine,
                    appContext = appContext,
                    appSettingsDataStore = appSettingsDataStore
                )
            }
        }
    }
}
