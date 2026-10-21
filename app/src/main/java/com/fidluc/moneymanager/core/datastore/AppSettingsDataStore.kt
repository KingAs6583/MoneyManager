package com.fidluc.moneymanager.core.datastore

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.fidluc.moneymanager.core.ui.privacy.PrivacyScalerMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore by preferencesDataStore(name = "settings_preferences")

class AppSettingsDataStore(context: Context) {
    private val dataStore = context.settingsDataStore

    companion object {
        private val DARK_THEME_KEY = booleanPreferencesKey("dark_theme")
        private val NOTIFICATIONS_KEY = booleanPreferencesKey("notifications_enabled")
        private val BIOMETRIC_LOCK_KEY = booleanPreferencesKey("biometric_lock_enabled")
        private val PRIVACY_MODE_KEY = stringPreferencesKey("privacy_scaler_mode")
        private val CURRENCY_SYMBOL_KEY = stringPreferencesKey("currency_symbol")
        private val TIME_FORMAT_KEY = stringPreferencesKey("time_format")
        private val DATE_FORMAT_KEY = stringPreferencesKey("date_format")
        private val FISCAL_YEAR_START_MONTH_KEY = stringPreferencesKey("fiscal_year_start_month")
    }

    val darkThemeFlow: Flow<Boolean> = dataStore.data.map { prefs ->
        prefs[DARK_THEME_KEY] ?: false
    }

    val notificationsFlow: Flow<Boolean> = dataStore.data.map { prefs ->
        prefs[NOTIFICATIONS_KEY] ?: true
    }

    val biometricLockFlow: Flow<Boolean> = dataStore.data.map { prefs ->
        prefs[BIOMETRIC_LOCK_KEY] ?: false
    }

    val privacyModeFlow: Flow<PrivacyScalerMode> = dataStore.data.map { prefs ->
        val name = prefs[PRIVACY_MODE_KEY] ?: PrivacyScalerMode.NORMAL.name
        runCatching { PrivacyScalerMode.valueOf(name) }
            .getOrDefault(PrivacyScalerMode.NORMAL)
    }

    val currencySymbolFlow: Flow<String> = dataStore.data.map { prefs ->
        prefs[CURRENCY_SYMBOL_KEY] ?: "₹"
    }

    val timeFormatFlow: Flow<String> = dataStore.data.map { prefs ->
        prefs[TIME_FORMAT_KEY] ?: "12h"
    }

    val dateFormatFlow: Flow<String> = dataStore.data.map { prefs ->
        prefs[DATE_FORMAT_KEY] ?: "EEE, dd MMM yyyy"
    }

    val fiscalYearStartMonthFlow: Flow<String> = dataStore.data.map { prefs ->
        prefs[FISCAL_YEAR_START_MONTH_KEY] ?: "APRIL"
    }

    suspend fun setDarkTheme(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[DARK_THEME_KEY] = enabled
        }
    }

    suspend fun setNotificationsEnabled(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[NOTIFICATIONS_KEY] = enabled
        }
    }

    suspend fun setBiometricLockEnabled(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[BIOMETRIC_LOCK_KEY] = enabled
        }
    }

    suspend fun setPrivacyMode(mode: PrivacyScalerMode) {
        dataStore.edit { prefs ->
            prefs[PRIVACY_MODE_KEY] = mode.name
        }
    }

    suspend fun setCurrencySymbol(symbol: String) {
        dataStore.edit { prefs ->
            prefs[CURRENCY_SYMBOL_KEY] = symbol
        }
    }

    suspend fun setTimeFormat(format: String) {
        dataStore.edit { prefs ->
            prefs[TIME_FORMAT_KEY] = format
        }
    }

    suspend fun setDateFormat(format: String) {
        dataStore.edit { prefs ->
            prefs[DATE_FORMAT_KEY] = format
        }
    }

    suspend fun setFiscalYearStartMonth(month: String) {
        dataStore.edit { prefs ->
            prefs[FISCAL_YEAR_START_MONTH_KEY] = month
        }
    }
}
