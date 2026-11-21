package com.fidluc.moneymanager.feature.settings

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.fidluc.moneymanager.core.achievements.AchievementBadge
import com.fidluc.moneymanager.core.achievements.AchievementEngine
import com.fidluc.moneymanager.core.automation.StartupCatchUpEngine
import com.fidluc.moneymanager.core.datastore.AppConfigDataStore
import com.fidluc.moneymanager.core.datastore.AppSettingsDataStore
import com.fidluc.moneymanager.core.utils.AppLogger
import com.fidluc.moneymanager.data.database.DatabaseStats
import com.fidluc.moneymanager.data.database.MoneyManagerDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@Immutable
data class TestSettingsUiState(
    val stats: DatabaseStats = DatabaseStats(),
    val isLoggingEnabled: Boolean = AppLogger.enableLogging,
    val currentStreakDays: Int = 0,
    val longestStreakDays: Int = 0,
    val isOnboardingCompleted: Boolean = true,
    val unlockedBadgesCount: Int = 0,
    val isBusy: Boolean = false,
    val statusMessage: String? = null
)

class TestSettingsViewModel(
    private val database: MoneyManagerDatabase,
    private val appConfigDataStore: AppConfigDataStore,
    private val appSettingsDataStore: AppSettingsDataStore,
    private val achievementEngine: AchievementEngine,
    private val startupCatchUpEngine: StartupCatchUpEngine
) : ViewModel() {

    private val _stats = MutableStateFlow(DatabaseStats())
    private val _isLoggingEnabled = MutableStateFlow(AppLogger.enableLogging)
    private val _isBusy = MutableStateFlow(false)
    private val _statusMessage = MutableStateFlow<String?>(null)

    val uiState: StateFlow<TestSettingsUiState> = combine(
        _stats,
        _isLoggingEnabled,
        appConfigDataStore.currentStreakDaysFlow,
        appConfigDataStore.longestStreakDaysFlow,
        appConfigDataStore.isOnboardingCompletedFlow,
        appConfigDataStore.unlockedBadgesFlow,
        _isBusy,
        _statusMessage
    ) { flows: Array<Any?> ->
        @Suppress("UNCHECKED_CAST")
        TestSettingsUiState(
            stats = flows[0] as DatabaseStats,
            isLoggingEnabled = flows[1] as Boolean,
            currentStreakDays = flows[2] as Int,
            longestStreakDays = flows[3] as Int,
            isOnboardingCompleted = flows[4] as Boolean,
            unlockedBadgesCount = (flows[5] as Set<String>).size,
            isBusy = flows[6] as Boolean,
            statusMessage = flows[7] as String?
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = TestSettingsUiState()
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
        viewModelScope.launch(Dispatchers.IO) {
            _isBusy.value = true
            try {
                database.seedDemoData()
                achievementEngine.evaluateDailyStreak()
                achievementEngine.evaluateFinancialMilestones()
                _stats.value = database.getDatabaseStats()
                _statusMessage.value =
                    "Demo ledger seeded successfully (30 balanced entries, all 18 entities)"
            } catch (e: Exception) {
                _statusMessage.value = "Seeding failed: ${e.message}"
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun resetToCleanDefaults() {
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
                "Onboarding reset. Relaunch or click walkthrough to test"
            }
        }
    }

    fun runStartupCatchUp() {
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
        private val appSettingsDataStore: AppSettingsDataStore,
        private val achievementEngine: AchievementEngine,
        private val startupCatchUpEngine: StartupCatchUpEngine
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return TestSettingsViewModel(
                database,
                appConfigDataStore,
                appSettingsDataStore,
                achievementEngine,
                startupCatchUpEngine
            ) as T
        }
    }
}
