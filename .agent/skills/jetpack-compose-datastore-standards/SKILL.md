---
name: jetpack-compose-datastore-standards
description: Provides mandatory architectural guidelines for Jetpack DataStore in Money Manager, including bounded context split preferences (AppSettingsDataStore vs AppConfigDataStore), type-safe preference keys, biometric/privacy settings, and handling app-startup dialogs at the root level.
---

# Jetpack DataStore Architecture & Domain Preferences Standards

This skill defines the architectural standards for persistent key-value configuration using Jetpack
DataStore in Money Manager.

---

## 1. Domain-Driven Bounded Context Preferences Split

Never combine all user and system configurations into a single monolithic file. Preferences are
split into two distinct, bounded contexts:

### A. `AppSettingsDataStore` (User-Configurable Preferences)

Stores user-controlled settings affecting UI rendering, security, and financial presentation:

- **`baseCurrency`:** The home reporting currency (e.g., `"INR"`, `"USD"`).
- **`privacyScalerMode`:** Active privacy masking (`NORMAL`, `SCALE_10X`, `SCALE_100X`, `MASKED`).
- **`biometricLockEnabled`:** Whether biometric verification is required.
- **`biometricTimeoutMillis`:** Inactivity duration before app lock engages (`0` for immediate,
  `60000` for 1 minute, etc.).
- **`darkThemeMode`:** Theme preferences (System, Light, Dark).

### B. `AppConfigDataStore` (System & Lifecycle States)

Stores operational state that the user does not directly toggle:

- **`lastSeenAppVersion`:** For triggering "What's New" release notes.
- **`lastBackupTimestamp`:** For displaying backup recency warnings.
- **`isOnboardingCompleted`:** Initial wallet and currency setup status.

```kotlin
class AppSettingsDataStore(context: Context) {
    private val dataStore = context.settingsDataStore

    companion object {
        val BASE_CURRENCY_KEY = stringPreferencesKey("base_currency")
        val PRIVACY_SCALER_MODE_KEY = stringPreferencesKey("privacy_scaler_mode")
        val BIOMETRIC_LOCK_ENABLED_KEY = booleanPreferencesKey("biometric_lock_enabled")
        val BIOMETRIC_TIMEOUT_KEY = longPreferencesKey("biometric_timeout_millis")
    }

    val privacyScalerModeFlow: Flow<PrivacyScalerMode> = dataStore.data.map { prefs ->
        val raw = prefs[PRIVACY_SCALER_MODE_KEY] ?: PrivacyScalerMode.NORMAL.name
        runCatching { PrivacyScalerMode.valueOf(raw) }.getOrDefault(PrivacyScalerMode.NORMAL)
    }

    suspend fun setPrivacyScalerMode(mode: PrivacyScalerMode) {
        dataStore.edit { it[PRIVACY_SCALER_MODE_KEY] = mode.name }
    }
}
```

---

## 2. Root-Level Startup & Lifecycle Coordination

- **Startup Prompts:** App-level dialogs (such as changelogs, initial account setup, or backup
  overdue warnings) are observed and launched at the **Root / `App.kt` level**, never within nested
  feature screens.
- **Hot Updates:** Because preferences are exposed as `Flow<T>`, changing a preference (such as
  toggling the privacy scaler) instantly updates UI components observing
  `LocalFinancialPrivacyFormatter`.
