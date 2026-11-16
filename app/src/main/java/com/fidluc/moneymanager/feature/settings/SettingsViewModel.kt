package com.fidluc.moneymanager.feature.settings

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.fidluc.moneymanager.core.datastore.AppSettingsDataStore
import com.fidluc.moneymanager.core.preferences.AutoLockTimeout
import com.fidluc.moneymanager.core.preferences.FirstDayOfWeek
import com.fidluc.moneymanager.core.preferences.ThemeMode
import com.fidluc.moneymanager.core.security.BiometricAuthManager
import com.fidluc.moneymanager.core.security.BiometricStatus
import com.fidluc.moneymanager.core.ui.privacy.NumberScaleSystem
import com.fidluc.moneymanager.core.ui.privacy.PrivacyScalerMode
import com.fidluc.moneymanager.core.utils.FiscalYearStartMonth
import com.fidluc.moneymanager.data.database.MoneyManagerDatabase
import com.fidluc.moneymanager.data.repository.AccountRepository
import com.fidluc.moneymanager.data.repository.TransactionRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Sliced UI State for General Preferences (DataStore settings)
 */
@Immutable
data class SettingsPreferencesUiState(
    val isBiometricEnabled: Boolean = false,
    val autoLockTimeout: AutoLockTimeout = AutoLockTimeout.IMMEDIATELY,
    val privacyMode: PrivacyScalerMode = PrivacyScalerMode.NORMAL,
    val isDarkTheme: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val firstDayOfWeek: FirstDayOfWeek = FirstDayOfWeek.MONDAY,
    val isNotificationsEnabled: Boolean = true,
    val currencySymbol: String = "₹",
    val dateFormat: String = "EEE, dd MMMM yyyy",
    val fiscalYearStartMonth: String = "APRIL",
    val numberScaleSystem: NumberScaleSystem = NumberScaleSystem.INDIAN,
    val compactCardNumbers: Boolean = true,
    val wrapListItemText: Boolean = false,
    val isStealthModeEnabled: Boolean = true,
    val isCelebrationsEnabled: Boolean = true,
    val isOptimizingDatabase: Boolean = false
) {
    val fiscalYearStartMonthEnum: FiscalYearStartMonth
        get() = FiscalYearStartMonth.fromName(fiscalYearStartMonth)
}

class SettingsViewModel(
    private val appSettingsDataStore: AppSettingsDataStore,
    private val accountRepository: AccountRepository,
    private val transactionRepository: TransactionRepository,
    private val database: MoneyManagerDatabase,
    private val biometricAuthManager: BiometricAuthManager? = null
) : ViewModel() {

    private val _showResetDialog = MutableStateFlow(false)
    val showResetConfirmDialog: StateFlow<Boolean> = _showResetDialog.asStateFlow()

    private val _isOptimizingDatabase = MutableStateFlow(false)
    val isOptimizingDatabase: StateFlow<Boolean> = _isOptimizingDatabase.asStateFlow()

    private val _userMessage = MutableStateFlow<String?>(null)
    val userMessage: StateFlow<String?> = _userMessage.asStateFlow()

    val preferencesUiState: StateFlow<SettingsPreferencesUiState> = combine(
        appSettingsDataStore.biometricLockFlow,
        appSettingsDataStore.autoLockTimeoutFlow,
        appSettingsDataStore.privacyModeFlow,
        appSettingsDataStore.darkThemeFlow,
        appSettingsDataStore.themeModeFlow,
        appSettingsDataStore.firstDayOfWeekFlow,
        appSettingsDataStore.notificationsFlow,
        appSettingsDataStore.currencySymbolFlow,
        appSettingsDataStore.dateFormatFlow,
        appSettingsDataStore.fiscalYearStartMonthFlow,
        appSettingsDataStore.numberScaleSystemFlow,
        appSettingsDataStore.compactCardNumbersFlow,
        appSettingsDataStore.wrapListItemTextFlow,
        appSettingsDataStore.stealthModeEnabledFlow,
        appSettingsDataStore.milestoneCelebrationsEnabledFlow,
        _isOptimizingDatabase
    ) { flows: Array<Any> ->
        SettingsPreferencesUiState(
            isBiometricEnabled = flows[0] as Boolean,
            autoLockTimeout = flows[1] as AutoLockTimeout,
            privacyMode = flows[2] as PrivacyScalerMode,
            isDarkTheme = flows[3] as Boolean,
            themeMode = flows[4] as ThemeMode,
            firstDayOfWeek = flows[5] as FirstDayOfWeek,
            isNotificationsEnabled = flows[6] as Boolean,
            currencySymbol = flows[7] as String,
            dateFormat = flows[8] as String,
            fiscalYearStartMonth = flows[9] as String,
            numberScaleSystem = flows[10] as NumberScaleSystem,
            compactCardNumbers = flows[11] as Boolean,
            wrapListItemText = flows[12] as Boolean,
            isStealthModeEnabled = flows[13] as Boolean,
            isCelebrationsEnabled = flows[14] as Boolean,
            isOptimizingDatabase = flows[15] as Boolean
        )
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = SettingsPreferencesUiState()
    )


    fun toggleBiometricLock(enabled: Boolean) {
        viewModelScope.launch {
            if (enabled && biometricAuthManager != null) {
                val status = biometricAuthManager.checkBiometricAvailability()
                if (status == BiometricStatus.NONE_ENROLLED) {
                    _userMessage.value = "Please set up a screen lock (PIN/Pattern/Fingerprint) in Android Settings first."
                    return@launch
                } else if (status == BiometricStatus.NO_HARDWARE || status == BiometricStatus.UNSUPPORTED) {
                    _userMessage.value = "Biometric or device lock hardware is not available on this device."
                    return@launch
                }
            }
            appSettingsDataStore.setBiometricLockEnabled(enabled)
            _userMessage.value = if (enabled) "Biometric app lock enabled" else "Biometric app lock disabled"
        }
    }

    fun setAutoLockTimeout(timeout: AutoLockTimeout) {
        viewModelScope.launch {
            appSettingsDataStore.setAutoLockTimeout(timeout)
            _userMessage.value = "Inactivity lock timeout set to ${timeout.title}"
        }
    }

    fun setPrivacyMode(mode: PrivacyScalerMode) {
        viewModelScope.launch {
            appSettingsDataStore.setPrivacyMode(mode)
            _userMessage.value = "Default privacy scaler set to ${mode.name}"
        }
    }

    fun toggleDarkTheme(enabled: Boolean) {
        viewModelScope.launch {
            appSettingsDataStore.setDarkTheme(enabled)
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch {
            appSettingsDataStore.setThemeMode(mode)
            _userMessage.value = "Theme mode set to ${mode.title}"
        }
    }

    fun setFirstDayOfWeek(firstDay: FirstDayOfWeek) {
        viewModelScope.launch {
            appSettingsDataStore.setFirstDayOfWeek(firstDay)
            _userMessage.value = "First day of week set to ${firstDay.title}"
        }
    }

    fun setCurrencySymbol(symbol: String) {
        viewModelScope.launch {
            appSettingsDataStore.setCurrencySymbol(symbol)
        }
    }

    fun setDateFormat(format: String) {
        viewModelScope.launch {
            appSettingsDataStore.setDateFormat(format)
        }
    }

    fun setFiscalYearStartMonth(month: String) {
        viewModelScope.launch {
            appSettingsDataStore.setFiscalYearStartMonth(month)
        }
    }

    fun setFiscalYearStartMonth(month: FiscalYearStartMonth) {
        viewModelScope.launch {
            appSettingsDataStore.setFiscalYearStartMonth(month)
            _userMessage.value = "Fiscal year start set to ${month.displayName}"
        }
    }

    fun setNumberScaleSystem(system: NumberScaleSystem) {
        viewModelScope.launch {
            appSettingsDataStore.setNumberScaleSystem(system)
            _userMessage.value = "Number format set to ${system.displayName}"
        }
    }

    fun toggleCompactCardNumbers(enabled: Boolean) {
        viewModelScope.launch {
            appSettingsDataStore.setCompactCardNumbers(enabled)
            _userMessage.value =
                if (enabled) "Compact figures enabled on overview cards" else "Exact figures enabled on overview cards"
        }
    }

    fun toggleWrapListItemText(enabled: Boolean) {
        viewModelScope.launch {
            appSettingsDataStore.setWrapListItemText(enabled)
            _userMessage.value =
                if (enabled) "Multi-line description wrapping enabled" else "Single-line description ellipsis enabled"
        }
    }

    fun toggleStealthMode(enabled: Boolean) {
        viewModelScope.launch {
            appSettingsDataStore.setStealthModeEnabled(enabled)
            _userMessage.value =
                if (enabled) "Stealth scaling activated (accounts obfuscated)" else "Stealth scaling deactivated (full values shown)"
        }
    }

    fun toggleMilestoneCelebrations(enabled: Boolean) {
        viewModelScope.launch {
            appSettingsDataStore.setMilestoneCelebrationsEnabled(enabled)
            _userMessage.value =
                if (enabled) "Milestone celebration popups enabled" else "Milestone celebrations silenced"
        }
    }

    fun optimizeDatabase() {
        viewModelScope.launch {
            _isOptimizingDatabase.value = true
            val result = database.optimizeDatabase()
            _isOptimizingDatabase.value = false
            if (result.isSuccess) {
                _userMessage.value = "Database successfully optimized and defragmented."
            } else {
                _userMessage.value =
                    "Optimization failed: ${result.exceptionOrNull()?.message ?: "Unknown error"}"
            }
        }
    }

    fun setShowResetConfirmDialog(show: Boolean) {
        _showResetDialog.value = show
    }

    fun resetDatabase() {
        viewModelScope.launch {
            database.resetDatabase()
            _showResetDialog.value = false
            _userMessage.value = "Database successfully reset to initial clean state"
        }
    }

    fun clearUserMessage() {
        _userMessage.value = null
    }


    class Factory(
        private val appSettingsDataStore: AppSettingsDataStore,
        private val accountRepository: AccountRepository,
        private val transactionRepository: TransactionRepository,
        private val database: MoneyManagerDatabase,
        private val biometricAuthManager: BiometricAuthManager? = null
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return SettingsViewModel(
                appSettingsDataStore,
                accountRepository,
                transactionRepository,
                database,
                biometricAuthManager
            ) as T
        }
    }
}
