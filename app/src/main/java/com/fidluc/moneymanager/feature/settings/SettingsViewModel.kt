package com.fidluc.moneymanager.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.fidluc.moneymanager.core.datastore.AppSettingsDataStore
import com.fidluc.moneymanager.core.security.BiometricAuthManager
import com.fidluc.moneymanager.core.security.BiometricStatus
import com.fidluc.moneymanager.core.ui.privacy.PrivacyScalerMode
import com.fidluc.moneymanager.data.repository.AccountRepository
import com.fidluc.moneymanager.data.repository.TransactionRepository
import com.fidluc.moneymanager.database.MoneyManagerDatabase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SettingsUiState(
    val isBiometricEnabled: Boolean = false,
    val privacyMode: PrivacyScalerMode = PrivacyScalerMode.NORMAL,
    val isDarkTheme: Boolean = false,
    val isNotificationsEnabled: Boolean = true,
    val currencySymbol: String = "₹",
    val timeFormat: String = "12h",
    val dateFormat: String = "EEE, dd MMMM yyyy",
    val fiscalYearStartMonth: String = "APRIL",
    val activeAccountCount: Int = 0,
    val transactionCount: Int = 0,
    val showResetConfirmDialog: Boolean = false,
    val userMessage: String? = null
)

class SettingsViewModel(
    private val appSettingsDataStore: AppSettingsDataStore,
    private val accountRepository: AccountRepository,
    private val transactionRepository: TransactionRepository,
    private val database: MoneyManagerDatabase,
    private val biometricAuthManager: BiometricAuthManager? = null
) : ViewModel() {

    private val _showResetDialog = MutableStateFlow(false)
    private val _userMessage = MutableStateFlow<String?>(null)
    val userMessage: StateFlow<String?> = _userMessage.asStateFlow()

    private val preferencesFlow = combine(
        appSettingsDataStore.biometricLockFlow,
        appSettingsDataStore.privacyModeFlow,
        appSettingsDataStore.darkThemeFlow,
        appSettingsDataStore.notificationsFlow,
        appSettingsDataStore.currencySymbolFlow,
        appSettingsDataStore.timeFormatFlow,
        appSettingsDataStore.dateFormatFlow,
        appSettingsDataStore.fiscalYearStartMonthFlow
    ) { flows: Array<Any> ->
        PreferencesBundle(
            biometricEnabled = flows[0] as Boolean,
            privacyMode = flows[1] as PrivacyScalerMode,
            darkTheme = flows[2] as Boolean,
            notificationsEnabled = flows[3] as Boolean,
            currencySymbol = flows[4] as String,
            timeFormat = flows[5] as String,
            dateFormat = flows[6] as String,
            fiscalYearStartMonth = flows[7] as String
        )
    }

    private val statsFlow = combine(
        accountRepository.observeActiveAccountCount(),
        transactionRepository.observeTransactionCount(),
        _showResetDialog,
        _userMessage
    ) { accounts, txs, showDialog, msg ->
        StatsBundle(accounts, txs, showDialog, msg)
    }

    val uiState: StateFlow<SettingsUiState> = combine(
        preferencesFlow,
        statsFlow
    ) { prefs, stats ->
        SettingsUiState(
            isBiometricEnabled = prefs.biometricEnabled,
            privacyMode = prefs.privacyMode,
            isDarkTheme = prefs.darkTheme,
            isNotificationsEnabled = prefs.notificationsEnabled,
            currencySymbol = prefs.currencySymbol,
            timeFormat = prefs.timeFormat,
            dateFormat = prefs.dateFormat,
            fiscalYearStartMonth = prefs.fiscalYearStartMonth,
            activeAccountCount = stats.accountCount,
            transactionCount = stats.transactionCount,
            showResetConfirmDialog = stats.showResetDialog,
            userMessage = stats.userMessage
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = SettingsUiState()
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

    fun setCurrencySymbol(symbol: String) {
        viewModelScope.launch {
            appSettingsDataStore.setCurrencySymbol(symbol)
        }
    }

    fun setTimeFormat(format: String) {
        viewModelScope.launch {
            appSettingsDataStore.setTimeFormat(format)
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

    private data class PreferencesBundle(
        val biometricEnabled: Boolean,
        val privacyMode: PrivacyScalerMode,
        val darkTheme: Boolean,
        val notificationsEnabled: Boolean,
        val currencySymbol: String,
        val timeFormat: String,
        val dateFormat: String,
        val fiscalYearStartMonth: String
    )

    private data class StatsBundle(
        val accountCount: Int,
        val transactionCount: Int,
        val showResetDialog: Boolean,
        val userMessage: String?
    )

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
