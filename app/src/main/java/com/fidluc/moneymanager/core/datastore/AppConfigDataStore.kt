package com.fidluc.moneymanager.core.datastore

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.configDataStore by preferencesDataStore(name = "app_config_preferences")

class AppConfigDataStore(context: Context) {
    private val dataStore = context.configDataStore
    private val syncPrefs = context.getSharedPreferences("app_config_sync", Context.MODE_PRIVATE)

    val isOnboardingCompletedSync: Boolean
        get() = syncPrefs.getBoolean("onboarding_completed", false)

    companion object {
        private val LAST_SEEN_VERSION_KEY = intPreferencesKey("last_seen_version")
        private val PRIVACY_POLICY_VERSION_KEY = intPreferencesKey("privacy_policy_version")
        private val ONBOARDING_COMPLETED_KEY = booleanPreferencesKey("onboarding_completed")
        private val LAST_CATCH_UP_TIMESTAMP_KEY = longPreferencesKey("last_catch_up_timestamp")

        // Milestones & Streaks
        private val LAST_STREAK_DATE_KEY = stringPreferencesKey("last_streak_date")
        private val LAST_STREAK_TIMESTAMP_KEY = longPreferencesKey("last_streak_timestamp")
        private val CURRENT_STREAK_DAYS_KEY = intPreferencesKey("current_streak_days")
        private val LONGEST_STREAK_DAYS_KEY = intPreferencesKey("longest_streak_days")
        private val UNLOCKED_BADGES_KEY = stringSetPreferencesKey("unlocked_achievement_badges")
        private val CELEBRATED_BADGES_KEY = stringSetPreferencesKey("celebrated_achievement_badges")
    }

    val lastSeenVersionFlow: Flow<Int> = dataStore.data.map { prefs ->
        prefs[LAST_SEEN_VERSION_KEY] ?: 0
    }

    val privacyPolicyVersionFlow: Flow<Int> = dataStore.data.map { prefs ->
        prefs[PRIVACY_POLICY_VERSION_KEY] ?: 0
    }

    val isOnboardingCompletedFlow: Flow<Boolean> = dataStore.data.map { prefs ->
        prefs[ONBOARDING_COMPLETED_KEY] ?: false
    }

    val lastCatchUpTimestampFlow: Flow<Long> = dataStore.data.map { prefs ->
        prefs[LAST_CATCH_UP_TIMESTAMP_KEY] ?: 0L
    }

    val lastStreakDateFlow: Flow<String?> = dataStore.data.map { prefs ->
        prefs[LAST_STREAK_DATE_KEY]
    }

    val lastStreakTimestampFlow: Flow<Long> = dataStore.data.map { prefs ->
        prefs[LAST_STREAK_TIMESTAMP_KEY] ?: 0L
    }

    val currentStreakDaysFlow: Flow<Int> = dataStore.data.map { prefs ->
        prefs[CURRENT_STREAK_DAYS_KEY] ?: 0
    }

    val longestStreakDaysFlow: Flow<Int> = dataStore.data.map { prefs ->
        prefs[LONGEST_STREAK_DAYS_KEY] ?: 0
    }

    val unlockedBadgesFlow: Flow<Set<String>> = dataStore.data.map { prefs ->
        prefs[UNLOCKED_BADGES_KEY] ?: emptySet()
    }

    val celebratedBadgesFlow: Flow<Set<String>> = dataStore.data.map { prefs ->
        prefs[CELEBRATED_BADGES_KEY] ?: emptySet()
    }

    suspend fun setLastSeenVersion(version: Int) {
        dataStore.edit { prefs ->
            prefs[LAST_SEEN_VERSION_KEY] = version
        }
    }

    suspend fun setPrivacyPolicyVersion(version: Int) {
        dataStore.edit { prefs ->
            prefs[PRIVACY_POLICY_VERSION_KEY] = version
        }
    }

    suspend fun setOnboardingCompleted(completed: Boolean = true) {
        syncPrefs.edit().putBoolean("onboarding_completed", completed).apply()
        dataStore.edit { prefs ->
            prefs[ONBOARDING_COMPLETED_KEY] = completed
        }
    }

    suspend fun setLastCatchUpTimestamp(timestamp: Long) {
        dataStore.edit { prefs ->
            prefs[LAST_CATCH_UP_TIMESTAMP_KEY] = timestamp
        }
    }

    suspend fun updateStreak(
        currentStreak: Int,
        longestStreak: Int,
        date: String,
        timestamp: Long
    ) {
        dataStore.edit { prefs ->
            prefs[CURRENT_STREAK_DAYS_KEY] = currentStreak
            prefs[LONGEST_STREAK_DAYS_KEY] = longestStreak
            prefs[LAST_STREAK_DATE_KEY] = date
            prefs[LAST_STREAK_TIMESTAMP_KEY] = timestamp
        }
    }

    suspend fun unlockBadge(badgeKey: String) {
        dataStore.edit { prefs ->
            val current = prefs[UNLOCKED_BADGES_KEY] ?: emptySet()
            prefs[UNLOCKED_BADGES_KEY] = current + badgeKey
        }
    }

    suspend fun markBadgeCelebrated(badgeKey: String) {
        dataStore.edit { prefs ->
            val current = prefs[CELEBRATED_BADGES_KEY] ?: emptySet()
            prefs[CELEBRATED_BADGES_KEY] = current + badgeKey
        }
    }

    suspend fun setUnlockedBadges(badges: Set<String>) {
        dataStore.edit { prefs ->
            prefs[UNLOCKED_BADGES_KEY] = badges
        }
    }

    suspend fun setCelebratedBadges(badges: Set<String>) {
        dataStore.edit { prefs ->
            prefs[CELEBRATED_BADGES_KEY] = badges
        }
    }

    suspend fun resetMilestones() {
        dataStore.edit { prefs ->
            prefs.remove(UNLOCKED_BADGES_KEY)
            prefs.remove(CELEBRATED_BADGES_KEY)
            prefs[CURRENT_STREAK_DAYS_KEY] = 0
            prefs[LONGEST_STREAK_DAYS_KEY] = 0
            prefs.remove(LAST_STREAK_DATE_KEY)
            prefs.remove(LAST_STREAK_TIMESTAMP_KEY)
        }
    }

    suspend fun clear() {
        syncPrefs.edit().clear().apply()
        dataStore.edit { prefs ->
            prefs.clear()
        }
    }
}
