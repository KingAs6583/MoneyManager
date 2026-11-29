package com.fidluc.moneymanager.feature.settings

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.fidluc.moneymanager.core.achievements.AchievementBadge
import com.fidluc.moneymanager.core.achievements.AchievementEngine
import com.fidluc.moneymanager.core.automation.StartupCatchUpEngine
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

class TestSettingsViewModel(
    private val database: MoneyManagerDatabase,
    private val appConfigDataStore: AppConfigDataStore,
    private val achievementEngine: AchievementEngine,
    private val startupCatchUpEngine: StartupCatchUpEngine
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

    init {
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
                    _statusMessage.value =
                        "Database checkpointed, optimized & vacuumed successfully"
                } else {
                    _statusMessage.value =
                        "Optimization error: ${result.exceptionOrNull()?.message}"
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
        if (_isBusy.value) return
        viewModelScope.launch {
            _isBusy.value = true
            try {
                val result = QaIntegrityAuditor.runEnvelopePoolAudit(database)
                _auditResult.value = result
                _statusMessage.value = result.summary
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun simulateMonthElapsedAndCatchUp() {
        if (_isBusy.value) return
        viewModelScope.launch {
            _isBusy.value = true
            try {
                val simulatedPast = System.currentTimeMillis() - TimeUnit.DAYS.toMillis(31)
                appConfigDataStore.setLastCatchUpTimestamp(simulatedPast)
                startupCatchUpEngine.catchUpIfNecessary()
                achievementEngine.evaluateDailyStreak()
                achievementEngine.evaluateFinancialMilestones()
                _stats.value = database.getDatabaseStats()
                _statusMessage.value = "Simulated 31 days elapsed & executed catch-up engine"
            } catch (e: Exception) {
                _statusMessage.value = "Catch-up simulation error: ${e.message}"
            } finally {
                _isBusy.value = false
            }
        }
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

    fun triggerBadgeCelebration(badge: AchievementBadge) {
        viewModelScope.launch {
            achievementEngine.simulateTestCelebration(badge)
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

    class Factory(
        private val database: MoneyManagerDatabase,
        private val appConfigDataStore: AppConfigDataStore,
        private val achievementEngine: AchievementEngine,
        private val startupCatchUpEngine: StartupCatchUpEngine
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return TestSettingsViewModel(
                database = database,
                appConfigDataStore = appConfigDataStore,
                achievementEngine = achievementEngine,
                startupCatchUpEngine = startupCatchUpEngine
            ) as T
        }
    }
}
