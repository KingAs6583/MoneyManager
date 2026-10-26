package com.fidluc.moneymanager.core.datastore

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.configDataStore by preferencesDataStore(name = "app_config_preferences")

class AppConfigDataStore(context: Context) {
    private val dataStore = context.configDataStore

    companion object {
        private val LAST_SEEN_VERSION_KEY = intPreferencesKey("last_seen_version")
        private val PRIVACY_POLICY_VERSION_KEY = intPreferencesKey("privacy_policy_version")
        private val ONBOARDING_COMPLETED_KEY = booleanPreferencesKey("onboarding_completed")
        private val LAST_CATCH_UP_TIMESTAMP_KEY = longPreferencesKey("last_catch_up_timestamp")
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
        dataStore.edit { prefs ->
            prefs[ONBOARDING_COMPLETED_KEY] = completed
        }
    }

    suspend fun setLastCatchUpTimestamp(timestamp: Long) {
        dataStore.edit { prefs ->
            prefs[LAST_CATCH_UP_TIMESTAMP_KEY] = timestamp
        }
    }
}
