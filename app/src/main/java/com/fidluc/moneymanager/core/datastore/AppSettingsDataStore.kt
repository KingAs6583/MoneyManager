package com.fidluc.moneymanager.core.datastore

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.fidluc.moneymanager.core.preferences.AutoLockTimeout
import com.fidluc.moneymanager.core.preferences.FirstDayOfWeek
import com.fidluc.moneymanager.core.preferences.ThemeMode
import com.fidluc.moneymanager.core.utils.FiscalYearStartMonth
import com.fidluc.moneymanager.core.utils.LocaleCurrencyHelper
import com.fidluc.moneymanager.domain.privacy.NumberScaleSystem
import com.fidluc.moneymanager.domain.privacy.PrivacyScalerMode
import com.fidluc.moneymanager.domain.tax.TaxPolicyConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

private val Context.settingsDataStore by preferencesDataStore(name = "settings_preferences")

class AppSettingsDataStore(context: Context) {
    private val dataStore = context.settingsDataStore
    private val syncPrefs = context.getSharedPreferences("settings_sync", Context.MODE_PRIVATE)
    private val securitySyncPrefs =
        context.getSharedPreferences("security_sync", Context.MODE_PRIVATE)
    private val biometricLockMutex = Mutex()

    fun getThemeModeSync(): ThemeMode {
        val saved = syncPrefs.getString("theme_mode", null)
        if (saved != null) return ThemeMode.fromName(saved)
        return if (syncPrefs.contains("dark_theme")) {
            if (syncPrefs.getBoolean("dark_theme", false)) ThemeMode.DARK else ThemeMode.LIGHT
        } else {
            ThemeMode.SYSTEM
        }
    }

    companion object {
        private val THEME_MODE_KEY = stringPreferencesKey("theme_mode")
        private val DARK_THEME_KEY = booleanPreferencesKey("dark_theme")
        private val NOTIFICATIONS_KEY = booleanPreferencesKey("notifications_enabled")
        private val BIOMETRIC_LOCK_KEY = booleanPreferencesKey("biometric_lock_enabled")
        private val AUTO_LOCK_TIMEOUT_KEY = longPreferencesKey("auto_lock_timeout_ms")
        private val FIRST_DAY_OF_WEEK_KEY = stringPreferencesKey("first_day_of_week")
        private val PRIVACY_MODE_KEY = stringPreferencesKey("privacy_scaler_mode")
        private val CURRENCY_SYMBOL_KEY = stringPreferencesKey("currency_symbol")
        private val CURRENCY_CODE_KEY = stringPreferencesKey("currency_code")
        private val DATE_FORMAT_KEY = stringPreferencesKey("date_format")
        private val FISCAL_YEAR_START_MONTH_KEY = stringPreferencesKey("fiscal_year_start_month")
        private val NUMBER_SCALE_SYSTEM_KEY = stringPreferencesKey("number_scale_system")
        private val COMPACT_CARD_NUMBERS_KEY = booleanPreferencesKey("compact_card_numbers")
        private val WRAP_LIST_ITEM_TEXT_KEY = booleanPreferencesKey("wrap_list_item_text")
        private val STEALTH_MODE_ENABLED_KEY = booleanPreferencesKey("stealth_mode_enabled")
        private val MILESTONE_CELEBRATIONS_ENABLED_KEY =
            booleanPreferencesKey("milestone_celebrations_enabled")
        private val AUTO_DRIVE_BACKUP_ENABLED_KEY =
            booleanPreferencesKey("auto_drive_backup_enabled")
        private val ACTIVE_TAX_TEMPLATE_ID_KEY = stringPreferencesKey("active_tax_template_id")
        private val TAXPAYER_TYPE_KEY = stringPreferencesKey("taxpayer_type")
        private val DRIVE_ACCOUNT_EMAIL_KEY = stringPreferencesKey("drive_account_email")

        // User-Space Workspace & Local Auto-Backup Keys
        private val USER_WORKSPACE_TREE_URI_KEY = stringPreferencesKey("user_workspace_tree_uri")
        private val USER_WORKSPACE_DISPLAY_PATH_KEY =
            stringPreferencesKey("user_workspace_display_path")
        private val LOCAL_AUTO_BACKUP_ENABLED_KEY =
            booleanPreferencesKey("local_auto_backup_enabled")
        private val TAX_REMINDERS_ENABLED_KEY =
            booleanPreferencesKey("tax_reminders_enabled")
        private val TAX_REMINDER_LEAD_DAYS_KEY =
            intPreferencesKey("tax_reminder_lead_days")
        private val LAST_NOTIFIED_TAX_MILESTONE_KEY =
            stringPreferencesKey("last_notified_tax_milestone_key")
        private val LAST_LOCAL_AUTO_BACKUP_TS_KEY =
            longPreferencesKey("last_local_auto_backup_ts")

        // Statement Import Defaults
        private val STATEMENT_LEDGER_TITLE_MODE_KEY =
            stringPreferencesKey("statement_ledger_title_mode")
        private val STATEMENT_INCLUDE_RAW_CLASSIFIED_KEY =
            booleanPreferencesKey("statement_include_raw_classified")
        private val STATEMENT_INCLUDE_RAW_UNCATEGORIZED_KEY =
            booleanPreferencesKey("statement_include_raw_uncategorized")
        private val JOURNAL_USE_PLAIN_LABELS_KEY =
            booleanPreferencesKey("journal_use_plain_labels")

        // Statutory Tax Policy Keys
        private val TAX_LTCG_EXEMPTION_LIMIT_KEY = doublePreferencesKey("tax_ltcg_exemption_limit")
        private val TAX_STCG_RATE_KEY = doublePreferencesKey("tax_stcg_rate")
        private val TAX_LTCG_RATE_KEY = doublePreferencesKey("tax_ltcg_rate")
        private val TAX_NEW_REGIME_STD_DEDUCTION_KEY =
            doublePreferencesKey("tax_new_regime_std_deduction")
        private val TAX_OLD_REGIME_STD_DEDUCTION_KEY =
            doublePreferencesKey("tax_old_regime_std_deduction")
        private val TAX_NEW_REGIME_87A_LIMIT_KEY = doublePreferencesKey("tax_new_regime_87a_limit")
        private val TAX_ADVANCE_TAX_THRESHOLD_KEY =
            doublePreferencesKey("tax_advance_tax_threshold")
        private val TAX_80C_CAP_KEY = doublePreferencesKey("tax_80c_cap")
        private val TAX_80D_CAP_KEY = doublePreferencesKey("tax_80d_cap")
        private val TAX_80CCD1B_CAP_KEY = doublePreferencesKey("tax_80ccd1b_cap")
        private val TAX_24B_CAP_KEY = doublePreferencesKey("tax_24b_cap")
        private val TAX_80TTA_CAP_KEY = doublePreferencesKey("tax_80tta_cap")
    }

    val themeModeFlow: Flow<ThemeMode> = dataStore.data.map { prefs ->
        val modeName = prefs[THEME_MODE_KEY]
        if (modeName != null) {
            ThemeMode.fromName(modeName)
        } else {
            val legacyDark = prefs[DARK_THEME_KEY]
            if (legacyDark != null) {
                if (legacyDark) ThemeMode.DARK else ThemeMode.LIGHT
            } else {
                ThemeMode.SYSTEM
            }
        }
    }.distinctUntilChanged()

    val autoLockTimeoutFlow: Flow<AutoLockTimeout> = dataStore.data.map { prefs ->
        AutoLockTimeout.fromMillis(prefs[AUTO_LOCK_TIMEOUT_KEY])
    }.distinctUntilChanged()

    val firstDayOfWeekFlow: Flow<FirstDayOfWeek> = dataStore.data.map { prefs ->
        FirstDayOfWeek.fromName(prefs[FIRST_DAY_OF_WEEK_KEY])
    }.distinctUntilChanged()

    val notificationsFlow: Flow<Boolean> = dataStore.data.map { prefs ->
        prefs[NOTIFICATIONS_KEY] ?: true
    }.distinctUntilChanged()

    val biometricLockFlow: Flow<Boolean> = dataStore.data.map { prefs ->
        prefs[BIOMETRIC_LOCK_KEY] ?: false
    }.distinctUntilChanged()

    val privacyModeFlow: Flow<PrivacyScalerMode> = dataStore.data.map { prefs ->
        val name = prefs[PRIVACY_MODE_KEY] ?: PrivacyScalerMode.NORMAL.name
        runCatching { PrivacyScalerMode.valueOf(name) }
            .getOrDefault(PrivacyScalerMode.NORMAL)
    }.distinctUntilChanged()

    val currencySymbolFlow: Flow<String> = dataStore.data.map { prefs ->
        prefs[CURRENCY_SYMBOL_KEY] ?: LocaleCurrencyHelper.getDefaultCurrencySymbol()
    }.distinctUntilChanged()

    val currencyCodeFlow: Flow<String> = dataStore.data.map { prefs ->
        val savedCode = prefs[CURRENCY_CODE_KEY]
        if (!savedCode.isNullOrBlank()) {
            savedCode
        } else {
            val savedSymbol = prefs[CURRENCY_SYMBOL_KEY]
            if (savedSymbol == null) {
                LocaleCurrencyHelper.getDefaultCurrencyCode()
            } else if (savedSymbol.trim() == "¥") {
                val defaultCode = LocaleCurrencyHelper.getDefaultCurrencyCode()
                if (defaultCode == "CNY" || defaultCode == "JPY") defaultCode else "JPY"
            } else {
                LocaleCurrencyHelper.getCurrencyCodeForSymbol(savedSymbol)
            }
        }
    }.distinctUntilChanged()

    val dateFormatFlow: Flow<String> = dataStore.data.map { prefs ->
        prefs[DATE_FORMAT_KEY] ?: "EEE, dd MMM yyyy"
    }.distinctUntilChanged()

    val fiscalYearStartMonthFlow: Flow<String> = dataStore.data.map { prefs ->
        prefs[FISCAL_YEAR_START_MONTH_KEY]
            ?: LocaleCurrencyHelper.getDefaultFiscalYearStartMonth().name
    }.distinctUntilChanged()

    val fiscalYearStartMonthEnumFlow: Flow<FiscalYearStartMonth> = dataStore.data.map { prefs ->
        val saved = prefs[FISCAL_YEAR_START_MONTH_KEY]
        if (saved.isNullOrBlank()) {
            LocaleCurrencyHelper.getDefaultFiscalYearStartMonth()
        } else {
            FiscalYearStartMonth.fromName(saved)
        }
    }.distinctUntilChanged()

    val numberScaleSystemFlow: Flow<NumberScaleSystem> = dataStore.data.map { prefs ->
        val saved = prefs[NUMBER_SCALE_SYSTEM_KEY]
        if (saved.isNullOrBlank()) {
            LocaleCurrencyHelper.getDefaultNumberScaleSystem()
        } else {
            NumberScaleSystem.fromName(saved)
        }
    }.distinctUntilChanged()

    val compactCardNumbersFlow: Flow<Boolean> = dataStore.data.map { prefs ->
        prefs[COMPACT_CARD_NUMBERS_KEY] ?: true
    }.distinctUntilChanged()

    val wrapListItemTextFlow: Flow<Boolean> = dataStore.data.map { prefs ->
        prefs[WRAP_LIST_ITEM_TEXT_KEY] ?: false
    }.distinctUntilChanged()

    val stealthModeEnabledFlow: Flow<Boolean> = dataStore.data.map { prefs ->
        prefs[STEALTH_MODE_ENABLED_KEY] ?: true
    }.distinctUntilChanged()

    val milestoneCelebrationsEnabledFlow: Flow<Boolean> = dataStore.data.map { prefs ->
        prefs[MILESTONE_CELEBRATIONS_ENABLED_KEY] ?: true
    }.distinctUntilChanged()

    suspend fun setThemeMode(mode: ThemeMode) {
        syncPrefs.edit()
            .putString("theme_mode", mode.name)
            .putBoolean("dark_theme", mode == ThemeMode.DARK)
            .apply()
        dataStore.edit { prefs ->
            prefs[THEME_MODE_KEY] = mode.name
            prefs[DARK_THEME_KEY] = mode == ThemeMode.DARK
        }
    }

    suspend fun setAutoLockTimeout(timeout: AutoLockTimeout) {
        securitySyncPrefs.edit().putLong("auto_lock_timeout_ms", timeout.millis).apply()
        dataStore.edit { prefs ->
            prefs[AUTO_LOCK_TIMEOUT_KEY] = timeout.millis
        }
    }

    suspend fun setFirstDayOfWeek(firstDay: FirstDayOfWeek) {
        dataStore.edit { prefs ->
            prefs[FIRST_DAY_OF_WEEK_KEY] = firstDay.name
        }
    }

    suspend fun setDarkTheme(enabled: Boolean) {
        val mode = if (enabled) ThemeMode.DARK else ThemeMode.LIGHT
        setThemeMode(mode)
    }

    suspend fun setNotificationsEnabled(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[NOTIFICATIONS_KEY] = enabled
        }
    }

    suspend fun setBiometricLockEnabled(enabled: Boolean) {
        biometricLockMutex.withLock {
            val previous = withContext(Dispatchers.IO) {
                val prev = securitySyncPrefs.getBoolean("biometric_enabled", false)
                securitySyncPrefs.edit().putBoolean("biometric_enabled", enabled).commit()
                prev
            }
            try {
                dataStore.edit { prefs ->
                    prefs[BIOMETRIC_LOCK_KEY] = enabled
                }
            } catch (e: Exception) {
                withContext(NonCancellable + Dispatchers.IO) {
                    if (securitySyncPrefs.getBoolean("biometric_enabled", enabled) == enabled) {
                        securitySyncPrefs.edit().putBoolean("biometric_enabled", previous).commit()
                    }
                }
                throw e
            }
        }
    }

    suspend fun setPrivacyMode(mode: PrivacyScalerMode) {
        dataStore.edit { prefs ->
            prefs[PRIVACY_MODE_KEY] = mode.name
        }
    }

    suspend fun setCurrencySymbol(symbol: String, currencyCode: String? = null) {
        val resolvedCode = currencyCode?.takeIf { it.isNotBlank() }
            ?: LocaleCurrencyHelper.getCurrencyCodeForSymbol(symbol)
        dataStore.edit { prefs ->
            prefs[CURRENCY_SYMBOL_KEY] = symbol
            prefs[CURRENCY_CODE_KEY] = resolvedCode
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

    suspend fun setFiscalYearStartMonth(month: FiscalYearStartMonth) {
        dataStore.edit { prefs ->
            prefs[FISCAL_YEAR_START_MONTH_KEY] = month.name
        }
    }

    suspend fun setNumberScaleSystem(system: NumberScaleSystem) {
        dataStore.edit { prefs ->
            prefs[NUMBER_SCALE_SYSTEM_KEY] = system.name
        }
    }

    suspend fun setCompactCardNumbers(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[COMPACT_CARD_NUMBERS_KEY] = enabled
        }
    }

    suspend fun setWrapListItemText(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[WRAP_LIST_ITEM_TEXT_KEY] = enabled
        }
    }

    suspend fun setStealthModeEnabled(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[STEALTH_MODE_ENABLED_KEY] = enabled
        }
    }

    suspend fun setMilestoneCelebrationsEnabled(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[MILESTONE_CELEBRATIONS_ENABLED_KEY] = enabled
        }
    }

    val taxPolicyConfigFlow: Flow<TaxPolicyConfig> = dataStore.data.map { prefs ->
        TaxPolicyConfig(
            ltcgExemptionLimit = prefs[TAX_LTCG_EXEMPTION_LIMIT_KEY] ?: 125_000.0,
            stcgRate = prefs[TAX_STCG_RATE_KEY] ?: 0.20,
            ltcgRate = prefs[TAX_LTCG_RATE_KEY] ?: 0.125,
            newRegimeStandardDeduction = prefs[TAX_NEW_REGIME_STD_DEDUCTION_KEY] ?: 75_000.0,
            oldRegimeStandardDeduction = prefs[TAX_OLD_REGIME_STD_DEDUCTION_KEY] ?: 50_000.0,
            newRegimeRebate87AIncomeLimit = prefs[TAX_NEW_REGIME_87A_LIMIT_KEY] ?: 700_000.0,
            advanceTaxThreshold = prefs[TAX_ADVANCE_TAX_THRESHOLD_KEY] ?: 10_000.0,
            cap80C = prefs[TAX_80C_CAP_KEY] ?: 150_000.0,
            cap80D = prefs[TAX_80D_CAP_KEY] ?: 75_000.0,
            cap80CCD1B = prefs[TAX_80CCD1B_CAP_KEY] ?: 50_000.0,
            cap24b = prefs[TAX_24B_CAP_KEY] ?: 200_000.0,
            cap80TTA = prefs[TAX_80TTA_CAP_KEY] ?: 10_000.0
        )
    }

    suspend fun setTaxPolicyConfig(config: TaxPolicyConfig) {
        dataStore.edit { prefs ->
            prefs[TAX_LTCG_EXEMPTION_LIMIT_KEY] = config.ltcgExemptionLimit
            prefs[TAX_STCG_RATE_KEY] = config.stcgRate
            prefs[TAX_LTCG_RATE_KEY] = config.ltcgRate
            prefs[TAX_NEW_REGIME_STD_DEDUCTION_KEY] = config.newRegimeStandardDeduction
            prefs[TAX_OLD_REGIME_STD_DEDUCTION_KEY] = config.oldRegimeStandardDeduction
            prefs[TAX_NEW_REGIME_87A_LIMIT_KEY] = config.newRegimeRebate87AIncomeLimit
            prefs[TAX_ADVANCE_TAX_THRESHOLD_KEY] = config.advanceTaxThreshold
            prefs[TAX_80C_CAP_KEY] = config.cap80C
            prefs[TAX_80D_CAP_KEY] = config.cap80D
            prefs[TAX_80CCD1B_CAP_KEY] = config.cap80CCD1B
            prefs[TAX_24B_CAP_KEY] = config.cap24b
            prefs[TAX_80TTA_CAP_KEY] = config.cap80TTA
        }
    }

    suspend fun resetTaxPolicyConfigToDefaults() {
        dataStore.edit { prefs ->
            prefs.remove(TAX_LTCG_EXEMPTION_LIMIT_KEY)
            prefs.remove(TAX_STCG_RATE_KEY)
            prefs.remove(TAX_LTCG_RATE_KEY)
            prefs.remove(TAX_NEW_REGIME_STD_DEDUCTION_KEY)
            prefs.remove(TAX_OLD_REGIME_STD_DEDUCTION_KEY)
            prefs.remove(TAX_NEW_REGIME_87A_LIMIT_KEY)
            prefs.remove(TAX_ADVANCE_TAX_THRESHOLD_KEY)
            prefs.remove(TAX_80C_CAP_KEY)
            prefs.remove(TAX_80D_CAP_KEY)
            prefs.remove(TAX_80CCD1B_CAP_KEY)
            prefs.remove(TAX_24B_CAP_KEY)
            prefs.remove(TAX_80TTA_CAP_KEY)
        }
    }

    val autoDriveBackupEnabledFlow: Flow<Boolean> = dataStore.data.map { prefs ->
        prefs[AUTO_DRIVE_BACKUP_ENABLED_KEY] ?: false
    }

    suspend fun setAutoDriveBackupEnabled(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[AUTO_DRIVE_BACKUP_ENABLED_KEY] = enabled
        }
    }

    suspend fun setDriveAccountEmail(email: String?) {
        dataStore.edit { prefs ->
            if (email != null) prefs[DRIVE_ACCOUNT_EMAIL_KEY] = email
            else prefs.remove(DRIVE_ACCOUNT_EMAIL_KEY)
        }
    }

    val activeTaxTemplateIdFlow: Flow<String?> = dataStore.data.map { prefs ->
        prefs[ACTIVE_TAX_TEMPLATE_ID_KEY]
    }

    val taxpayerTypeFlow: Flow<String?> = dataStore.data.map { prefs ->
        prefs[TAXPAYER_TYPE_KEY]
    }

    suspend fun setTaxpayerType(type: String) {
        dataStore.edit { prefs ->
            prefs[TAXPAYER_TYPE_KEY] = type
        }
    }

    suspend fun setActiveTaxTemplateId(id: String?) {
        dataStore.edit { prefs ->
            if (id != null) {
                prefs[ACTIVE_TAX_TEMPLATE_ID_KEY] = id
            } else {
                prefs.remove(ACTIVE_TAX_TEMPLATE_ID_KEY)
            }
        }
    }

    val userWorkspaceTreeUriFlow: Flow<String?> = dataStore.data.map { prefs ->
        prefs[USER_WORKSPACE_TREE_URI_KEY]
    }

    val userWorkspaceDisplayPathFlow: Flow<String?> = dataStore.data.map { prefs ->
        prefs[USER_WORKSPACE_DISPLAY_PATH_KEY]
    }

    val localAutoBackupEnabledFlow: Flow<Boolean> = dataStore.data.map { prefs ->
        prefs[LOCAL_AUTO_BACKUP_ENABLED_KEY] ?: false
    }

    val lastLocalAutoBackupTsFlow: Flow<Long> = dataStore.data.map { prefs ->
        prefs[LAST_LOCAL_AUTO_BACKUP_TS_KEY] ?: 0L
    }

    val taxRemindersEnabledFlow: Flow<Boolean> = dataStore.data.map { prefs ->
        prefs[TAX_REMINDERS_ENABLED_KEY] ?: false
    }

    val taxReminderLeadDaysFlow: Flow<Int> = dataStore.data.map { prefs ->
        prefs[TAX_REMINDER_LEAD_DAYS_KEY] ?: 7
    }

    val lastNotifiedTaxMilestoneKeyFlow: Flow<String?> = dataStore.data.map { prefs ->
        prefs[LAST_NOTIFIED_TAX_MILESTONE_KEY]
    }

    suspend fun setUserWorkspaceFolder(treeUri: String?, displayPath: String?) {
        dataStore.edit { prefs ->
            if (treeUri != null) prefs[USER_WORKSPACE_TREE_URI_KEY] = treeUri
            else prefs.remove(USER_WORKSPACE_TREE_URI_KEY)
            if (displayPath != null) prefs[USER_WORKSPACE_DISPLAY_PATH_KEY] = displayPath
            else prefs.remove(USER_WORKSPACE_DISPLAY_PATH_KEY)
        }
    }

    suspend fun setLocalAutoBackupEnabled(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[LOCAL_AUTO_BACKUP_ENABLED_KEY] = enabled
        }
    }

    suspend fun setLastLocalAutoBackupTs(timestamp: Long) {
        dataStore.edit { prefs ->
            prefs[LAST_LOCAL_AUTO_BACKUP_TS_KEY] = timestamp
        }
    }

    suspend fun setTaxRemindersEnabled(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[TAX_REMINDERS_ENABLED_KEY] = enabled
        }
    }

    suspend fun setTaxReminderLeadDays(days: Int) {
        dataStore.edit { prefs ->
            prefs[TAX_REMINDER_LEAD_DAYS_KEY] = days
        }
    }

    suspend fun setLastNotifiedTaxMilestoneKey(key: String) {
        dataStore.edit { prefs ->
            prefs[LAST_NOTIFIED_TAX_MILESTONE_KEY] = key
        }
    }

    val statementLedgerTitleModeFlow: Flow<String> = dataStore.data.map { prefs ->
        prefs[STATEMENT_LEDGER_TITLE_MODE_KEY] ?: "MERCHANT_AND_CATEGORY"
    }

    val statementIncludeRawClassifiedFlow: Flow<Boolean> = dataStore.data.map { prefs ->
        prefs[STATEMENT_INCLUDE_RAW_CLASSIFIED_KEY] ?: true
    }

    val statementIncludeRawUncategorizedFlow: Flow<Boolean> = dataStore.data.map { prefs ->
        prefs[STATEMENT_INCLUDE_RAW_UNCATEGORIZED_KEY] ?: true
    }

    suspend fun setStatementLedgerTitleMode(modeName: String) {
        dataStore.edit { prefs ->
            prefs[STATEMENT_LEDGER_TITLE_MODE_KEY] = modeName
        }
    }

    suspend fun setStatementIncludeRawClassified(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[STATEMENT_INCLUDE_RAW_CLASSIFIED_KEY] = enabled
        }
    }

    suspend fun setStatementIncludeRawUncategorized(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[STATEMENT_INCLUDE_RAW_UNCATEGORIZED_KEY] = enabled
        }
    }

    val journalUsePlainLabelsFlow: Flow<Boolean> = dataStore.data
        .map { prefs -> prefs[JOURNAL_USE_PLAIN_LABELS_KEY] ?: true }
        .distinctUntilChanged()

    suspend fun setJournalUsePlainLabels(usePlainLabels: Boolean) {
        dataStore.edit { prefs ->
            prefs[JOURNAL_USE_PLAIN_LABELS_KEY] = usePlainLabels
        }
    }

    suspend fun clear() {
        syncPrefs.edit().clear().apply()
        securitySyncPrefs.edit().clear().apply()
        dataStore.edit { prefs ->
            prefs.clear()
        }
    }
}
