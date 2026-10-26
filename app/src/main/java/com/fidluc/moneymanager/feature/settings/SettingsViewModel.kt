package com.fidluc.moneymanager.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.fidluc.moneymanager.core.datastore.AppSettingsDataStore
import com.fidluc.moneymanager.core.security.BiometricAuthManager
import com.fidluc.moneymanager.core.security.BiometricStatus
import com.fidluc.moneymanager.core.ui.privacy.PrivacyScalerMode
import com.fidluc.moneymanager.data.repository.AccountRepository
import com.fidluc.moneymanager.data.repository.EnvelopeRepository
import com.fidluc.moneymanager.data.repository.TransactionRepository
import com.fidluc.moneymanager.data.database.MoneyManagerDatabase
import com.fidluc.moneymanager.data.database.entity.EnvelopeEntity
import androidx.compose.runtime.Immutable
import com.fidluc.moneymanager.data.database.entity.EnvelopeRuleEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Sliced UI State for General Preferences (DataStore settings)
 */
@Immutable
data class SettingsPreferencesUiState(
    val isBiometricEnabled: Boolean = false,
    val privacyMode: PrivacyScalerMode = PrivacyScalerMode.NORMAL,
    val isDarkTheme: Boolean = false,
    val isNotificationsEnabled: Boolean = true,
    val currencySymbol: String = "₹",
    val dateFormat: String = "EEE, dd MMMM yyyy",
    val fiscalYearStartMonth: String = "APRIL"
)

/**
 * Sliced UI State for Database Stats & Envelope Rules (Room entities)
 */
@Immutable
data class SettingsDatabaseStatsUiState(
    val activeAccountCount: Int = 0,
    val transactionCount: Int = 0,
    val envelopeRules: List<EnvelopeRuleEntity> = emptyList(),
    val envelopes: List<EnvelopeEntity> = emptyList()
)


class SettingsViewModel(
    private val appSettingsDataStore: AppSettingsDataStore,
    private val accountRepository: AccountRepository,
    private val transactionRepository: TransactionRepository,
    private val database: MoneyManagerDatabase,
    private val envelopeRepository: EnvelopeRepository? = null,
    private val biometricAuthManager: BiometricAuthManager? = null
) : ViewModel() {

    private val _showResetDialog = MutableStateFlow(false)
    val showResetConfirmDialog: StateFlow<Boolean> = _showResetDialog.asStateFlow()

    private val _userMessage = MutableStateFlow<String?>(null)
    val userMessage: StateFlow<String?> = _userMessage.asStateFlow()

    val preferencesUiState: StateFlow<SettingsPreferencesUiState> = combine(
        appSettingsDataStore.biometricLockFlow,
        appSettingsDataStore.privacyModeFlow,
        appSettingsDataStore.darkThemeFlow,
        appSettingsDataStore.notificationsFlow,
        appSettingsDataStore.currencySymbolFlow,
        appSettingsDataStore.dateFormatFlow,
        appSettingsDataStore.fiscalYearStartMonthFlow
    ) { flows: Array<Any> ->
        SettingsPreferencesUiState(
            isBiometricEnabled = flows[0] as Boolean,
            privacyMode = flows[1] as PrivacyScalerMode,
            isDarkTheme = flows[2] as Boolean,
            isNotificationsEnabled = flows[3] as Boolean,
            currencySymbol = flows[4] as String,
            dateFormat = flows[5] as String,
            fiscalYearStartMonth = flows[6] as String
        )
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = SettingsPreferencesUiState()
    )

    private val activeRulesFlow: Flow<List<EnvelopeRuleEntity>> =
        envelopeRepository?.observeActiveRules() ?: flowOf(emptyList())
    private val activeEnvelopesFlow: Flow<List<EnvelopeEntity>> =
        envelopeRepository?.observeActiveEnvelopes() ?: flowOf(emptyList())

    val databaseStatsUiState: StateFlow<SettingsDatabaseStatsUiState> = combine(
        accountRepository.observeActiveAccountCount(),
        transactionRepository.observeTransactionCount(),
        activeRulesFlow,
        activeEnvelopesFlow
    ) { flows: Array<Any?> ->
        @Suppress("UNCHECKED_CAST")
        SettingsDatabaseStatsUiState(
            activeAccountCount = flows[0] as Int,
            transactionCount = flows[1] as Int,
            envelopeRules = flows[2] as List<EnvelopeRuleEntity>,
            envelopes = flows[3] as List<EnvelopeEntity>
        )
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = SettingsDatabaseStatsUiState()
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

    fun saveEnvelopeRule(rule: EnvelopeRuleEntity) {
        viewModelScope.launch {
            try {
                envelopeRepository?.saveRule(rule)
                _userMessage.value = "Envelope allocation rule saved."
            } catch (e: Exception) {
                _userMessage.value = e.message ?: "Failed to save rule"
            }
        }
    }

    fun deleteEnvelopeRule(rule: EnvelopeRuleEntity) {
        viewModelScope.launch {
            try {
                envelopeRepository?.deleteRule(rule)
                _userMessage.value = "Envelope allocation rule deleted."
            } catch (e: Exception) {
                _userMessage.value = e.message ?: "Failed to delete rule"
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
        private val envelopeRepository: EnvelopeRepository? = null,
        private val biometricAuthManager: BiometricAuthManager? = null
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return SettingsViewModel(
                appSettingsDataStore,
                accountRepository,
                transactionRepository,
                database,
                envelopeRepository,
                biometricAuthManager
            ) as T
        }
    }
}
