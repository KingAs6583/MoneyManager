package com.fidluc.moneymanager.feature.settings

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.fidluc.moneymanager.core.achievements.AchievementEngine
import com.fidluc.moneymanager.core.achievements.AchievementEvent
import com.fidluc.moneymanager.core.data.portability.FiscalYearArchiveEngine
import com.fidluc.moneymanager.core.datastore.AppConfigDataStore
import com.fidluc.moneymanager.core.datastore.AppSettingsDataStore
import com.fidluc.moneymanager.core.preferences.AutoLockTimeout
import com.fidluc.moneymanager.core.preferences.FirstDayOfWeek
import com.fidluc.moneymanager.core.preferences.ThemeMode
import com.fidluc.moneymanager.core.security.BiometricAuthManager
import com.fidluc.moneymanager.core.security.BiometricStatus
import com.fidluc.moneymanager.core.utils.DateUtils
import com.fidluc.moneymanager.core.utils.FiscalYearStartMonth
import com.fidluc.moneymanager.core.utils.KeyedFlightGuard
import com.fidluc.moneymanager.core.utils.LocaleCurrencyHelper
import com.fidluc.moneymanager.core.utils.SingleFlightGuard
import com.fidluc.moneymanager.core.utils.launchKeyedMutation
import com.fidluc.moneymanager.core.utils.openOutputStreamTruncated
import com.fidluc.moneymanager.data.database.MoneyManagerDatabase
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.EnvelopeEntity
import com.fidluc.moneymanager.data.repository.AccountRepository
import com.fidluc.moneymanager.data.repository.EnvelopeRepository
import com.fidluc.moneymanager.domain.privacy.NumberScaleSystem
import com.fidluc.moneymanager.domain.privacy.PrivacyScalerMode
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@Immutable
data class DisplayPreferencesUiState(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val currencySymbol: String = LocaleCurrencyHelper.getDefaultCurrencySymbol(),
    val dateFormat: String = DateUtils.DISPLAY_DATE_FORMAT,
    val firstDayOfWeek: FirstDayOfWeek = FirstDayOfWeek.MONDAY,
    val fiscalYearStartMonth: String = "APRIL",
    val numberScaleSystem: NumberScaleSystem = NumberScaleSystem.INDIAN,
    val compactCardNumbers: Boolean = true,
    val wrapListItemText: Boolean = false
) {
    val fiscalYearStartMonthEnum: FiscalYearStartMonth
        get() = FiscalYearStartMonth.fromName(fiscalYearStartMonth)
}

@Immutable
data class SecurityPreferencesUiState(
    val isBiometricEnabled: Boolean = false,
    val autoLockTimeout: AutoLockTimeout = AutoLockTimeout.IMMEDIATELY,
    val isStealthModeEnabled: Boolean = true,
    val privacyMode: PrivacyScalerMode = PrivacyScalerMode.NORMAL
)

@Immutable
data class SystemPreferencesUiState(
    val isNotificationsEnabled: Boolean = true,
    val isCelebrationsEnabled: Boolean = true,
    val isAutoDriveBackupEnabled: Boolean = false
)

@Immutable
data class FyCloseProgressUiState(
    val isRunning: Boolean = false,
    val stepLabel: String = "",
    val progress: Float = 0f
)

@Immutable
data class ArchivedItemsUiState(
    val archivedAccounts: ImmutableList<AccountEntity> = persistentListOf(),
    val archivedEnvelopes: ImmutableList<EnvelopeEntity> = persistentListOf()
)

class SettingsViewModel(
    private val appSettingsDataStore: AppSettingsDataStore,
    private val database: MoneyManagerDatabase,
    private val biometricAuthManager: BiometricAuthManager? = null,
    private val achievementEngine: AchievementEngine? = null,
    private val accountRepository: AccountRepository? = null,
    private val envelopeRepository: EnvelopeRepository? = null,
    private val appConfigDataStore: AppConfigDataStore? = null
) : ViewModel() {

    private val activeDbOperation = SingleFlightGuard()
    private val activeRestoreAccountGuard = KeyedFlightGuard<Long>()
    private val activeRestoreEnvelopeGuard = KeyedFlightGuard<Long>()
    private val activeDeleteEnvelopeGuard = KeyedFlightGuard<Long>()

    private val _isOptimizingDatabase = MutableStateFlow(false)
    val isOptimizingDatabase: StateFlow<Boolean> = _isOptimizingDatabase.asStateFlow()

    private val _isDbMaintenanceBusy = MutableStateFlow(false)
    val isDbMaintenanceBusy: StateFlow<Boolean> = _isDbMaintenanceBusy.asStateFlow()

    private val _fyCloseProgress = MutableStateFlow(FyCloseProgressUiState())
    val fyCloseProgress: StateFlow<FyCloseProgressUiState> = _fyCloseProgress.asStateFlow()

    private val _userMessage = Channel<String>(Channel.BUFFERED)
    val userMessage: Flow<String> = _userMessage.receiveAsFlow()

    private data class DisplayRegionalTuple(
        val themeMode: ThemeMode,
        val currencySymbol: String,
        val dateFormat: String,
        val firstDayOfWeek: FirstDayOfWeek
    )

    private data class DisplayScaleTuple(
        val fiscalYearStartMonth: String,
        val numberScaleSystem: NumberScaleSystem,
        val compactCardNumbers: Boolean,
        val wrapListItemText: Boolean
    )

    // Typed sliced StateFlows (zero Array<Any> combine boxing, scoped recomposition)
    val displayPrefsState: StateFlow<DisplayPreferencesUiState> = combine(
        combine(
            appSettingsDataStore.themeModeFlow,
            appSettingsDataStore.currencySymbolFlow,
            appSettingsDataStore.dateFormatFlow,
            appSettingsDataStore.firstDayOfWeekFlow,
            ::DisplayRegionalTuple
        ),
        combine(
            appSettingsDataStore.fiscalYearStartMonthFlow,
            appSettingsDataStore.numberScaleSystemFlow,
            appSettingsDataStore.compactCardNumbersFlow,
            appSettingsDataStore.wrapListItemTextFlow,
            ::DisplayScaleTuple
        )
    ) { regional, scale ->
        DisplayPreferencesUiState(
            themeMode = regional.themeMode,
            currencySymbol = regional.currencySymbol,
            dateFormat = regional.dateFormat,
            firstDayOfWeek = regional.firstDayOfWeek,
            fiscalYearStartMonth = scale.fiscalYearStartMonth,
            numberScaleSystem = scale.numberScaleSystem,
            compactCardNumbers = scale.compactCardNumbers,
            wrapListItemText = scale.wrapListItemText
        )
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = DisplayPreferencesUiState()
    )

    val securityPrefsState: StateFlow<SecurityPreferencesUiState> = combine(
        appSettingsDataStore.biometricLockFlow,
        appSettingsDataStore.autoLockTimeoutFlow,
        appSettingsDataStore.stealthModeEnabledFlow,
        appSettingsDataStore.privacyModeFlow
    ) { biometric, timeout, stealth, privacy ->
        SecurityPreferencesUiState(
            isBiometricEnabled = biometric,
            autoLockTimeout = timeout,
            isStealthModeEnabled = stealth,
            privacyMode = privacy
        )
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = SecurityPreferencesUiState()
    )

    val systemPrefsState: StateFlow<SystemPreferencesUiState> = combine(
        appSettingsDataStore.notificationsFlow,
        appSettingsDataStore.milestoneCelebrationsEnabledFlow,
        appSettingsDataStore.autoDriveBackupEnabledFlow
    ) { notifications, celebrations, autoDrive ->
        SystemPreferencesUiState(
            isNotificationsEnabled = notifications,
            isCelebrationsEnabled = celebrations,
            isAutoDriveBackupEnabled = autoDrive
        )
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = SystemPreferencesUiState()
    )

    // Lazy on-demand StateFlow (only active while ArchivedItemsSheet is open)
    val archivedItemsState: StateFlow<ArchivedItemsUiState> = combine(
        accountRepository?.observeArchivedAccounts() ?: flowOf(emptyList()),
        envelopeRepository?.observeArchivedEnvelopes() ?: flowOf(emptyList())
    ) { accounts, envelopes ->
        ArchivedItemsUiState(
            archivedAccounts = accounts.toImmutableList(),
            archivedEnvelopes = envelopes.toImmutableList()
        )
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = ArchivedItemsUiState()
    )

    fun toggleBiometricLock(enabled: Boolean) {
        viewModelScope.launch {
            if (enabled && biometricAuthManager != null) {
                val status = biometricAuthManager.checkBiometricAvailability()
                if (status == BiometricStatus.NONE_ENROLLED) {
                    _userMessage.trySend("Please set up a screen lock (PIN/Pattern/Fingerprint) in Android Settings first.")
                    return@launch
                } else if (status == BiometricStatus.NO_HARDWARE || status == BiometricStatus.UNSUPPORTED) {
                    _userMessage.trySend("Biometric or device lock hardware is not available on this device.")
                    return@launch
                }
            }
            appSettingsDataStore.setBiometricLockEnabled(enabled)
            _userMessage.trySend(if (enabled) "Biometric app lock enabled" else "Biometric app lock disabled")
            achievementEngine?.emitEvent(AchievementEvent.BiometricChanged(enabled))
        }
    }

    fun setAutoLockTimeout(timeout: AutoLockTimeout) {
        viewModelScope.launch {
            appSettingsDataStore.setAutoLockTimeout(timeout)
            _userMessage.trySend("Inactivity lock timeout set to ${timeout.title}")
        }
    }

    fun setPrivacyMode(mode: PrivacyScalerMode) {
        viewModelScope.launch {
            appSettingsDataStore.setPrivacyMode(mode)
            _userMessage.trySend("Default privacy scaler set to ${mode.name}")
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch {
            appSettingsDataStore.setThemeMode(mode)
            _userMessage.trySend("Theme mode set to ${mode.title}")
        }
    }

    fun setFirstDayOfWeek(firstDay: FirstDayOfWeek) {
        viewModelScope.launch {
            appSettingsDataStore.setFirstDayOfWeek(firstDay)
            _userMessage.trySend("First day of week set to ${firstDay.title}")
        }
    }

    fun setCurrencySymbol(symbol: String) {
        viewModelScope.launch {
            appSettingsDataStore.setCurrencySymbol(symbol)
            _userMessage.trySend("Currency symbol set to $symbol")
        }
    }

    fun setDateFormat(format: String) {
        viewModelScope.launch {
            appSettingsDataStore.setDateFormat(format)
            _userMessage.trySend("Date format set to $format")
        }
    }

    fun setFiscalYearStartMonth(month: FiscalYearStartMonth) {
        viewModelScope.launch {
            appSettingsDataStore.setFiscalYearStartMonth(month)
            _userMessage.trySend("Fiscal year start set to ${month.displayName}")
        }
    }

    fun setNumberScaleSystem(system: NumberScaleSystem) {
        viewModelScope.launch {
            appSettingsDataStore.setNumberScaleSystem(system)
            _userMessage.trySend("Number format set to ${system.displayName}")
        }
    }

    fun toggleCompactCardNumbers(enabled: Boolean) {
        viewModelScope.launch {
            appSettingsDataStore.setCompactCardNumbers(enabled)
            _userMessage.trySend(
                if (enabled) "Compact figures enabled on overview cards" else "Exact figures enabled on overview cards"
            )
        }
    }

    fun toggleWrapListItemText(enabled: Boolean) {
        viewModelScope.launch {
            appSettingsDataStore.setWrapListItemText(enabled)
            _userMessage.trySend(
                if (enabled) "Multi-line description wrapping enabled" else "Single-line description ellipsis enabled"
            )
        }
    }

    fun toggleStealthMode(enabled: Boolean) {
        viewModelScope.launch {
            appSettingsDataStore.setStealthModeEnabled(enabled)
            _userMessage.trySend(
                if (enabled) "Stealth scaling activated (accounts obfuscated)" else "Stealth scaling deactivated (full values shown)"
            )
        }
    }

    fun toggleNotifications(enabled: Boolean) {
        viewModelScope.launch {
            appSettingsDataStore.setNotificationsEnabled(enabled)
            _userMessage.trySend(
                if (enabled) "Notifications and reminders enabled" else "Notifications and reminders disabled"
            )
        }
    }

    fun toggleMilestoneCelebrations(enabled: Boolean) {
        viewModelScope.launch {
            appSettingsDataStore.setMilestoneCelebrationsEnabled(enabled)
            _userMessage.trySend(
                if (enabled) "Milestone celebration popups enabled" else "Milestone celebrations silenced"
            )
        }
    }

    fun optimizeDatabase() {
        if (!activeDbOperation.tryAcquire()) return
        _isDbMaintenanceBusy.value = true
        _isOptimizingDatabase.value = true
        viewModelScope.launch {
            try {
                val result = database.optimizeDatabase()
                if (result.isSuccess) {
                    _userMessage.trySend("Database successfully optimized and defragmented.")
                } else {
                    _userMessage.trySend(
                        "Optimization failed: ${result.exceptionOrNull()?.message ?: "Unknown error"}"
                    )
                }
            } finally {
                _isOptimizingDatabase.value = false
                _isDbMaintenanceBusy.value = false
                activeDbOperation.release()
            }
        }
    }

    fun restoreAccount(account: AccountEntity) {
        launchKeyedMutation(
            guard = activeRestoreAccountGuard,
            key = account.id,
            userMessage = _userMessage,
            errorMessage = "Failed to restore account"
        ) {
            accountRepository?.restoreAccount(account)
            "Restored account \"${account.name}\""
        }
    }

    fun restoreEnvelope(envelope: EnvelopeEntity) {
        launchKeyedMutation(
            guard = activeRestoreEnvelopeGuard,
            key = envelope.id,
            userMessage = _userMessage,
            errorMessage = "Failed to restore envelope"
        ) {
            envelopeRepository?.restoreEnvelope(envelope)
            "Restored envelope \"${envelope.name}\""
        }
    }

    fun deleteArchivedEnvelope(envelope: EnvelopeEntity) {
        launchKeyedMutation(
            guard = activeDeleteEnvelopeGuard,
            key = envelope.id,
            userMessage = _userMessage,
            errorMessage = "Failed to delete envelope"
        ) {
            val deleted = envelopeRepository?.deleteArchivedEnvelope(envelope.id) == true
            if (deleted) {
                "Permanently deleted envelope \"${envelope.name}\""
            } else {
                "Only archived envelopes can be permanently deleted."
            }
        }
    }

    fun resetAllDataToDefaults() {
        if (!activeDbOperation.tryAcquire()) return
        _isDbMaintenanceBusy.value = true
        viewModelScope.launch {
            try {
                database.resetToProductionDefaults()
                appConfigDataStore?.resetMilestones()
                appConfigDataStore?.setLastCatchUpTimestamp(0L)
                _userMessage.trySend("All data cleared and reset to clean defaults.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _userMessage.trySend(e.message ?: "Failed to reset data")
            } finally {
                _isDbMaintenanceBusy.value = false
                activeDbOperation.release()
            }
        }
    }

    fun closeFiscalYearAndArchive(
        context: Context,
        fiscalYearLabel: String,
        fyStartMillis: Long,
        fyEndMillis: Long,
        exportUri: Uri,
        pruneAfterExport: Boolean,
        password: String? = null
    ) {
        if (!activeDbOperation.tryAcquire()) return
        _isDbMaintenanceBusy.value = true
        val appContext = context.applicationContext
        viewModelScope.launch(Dispatchers.IO) {
            _fyCloseProgress.value = FyCloseProgressUiState(
                isRunning = true,
                stepLabel = "Preparing $fiscalYearLabel archive...",
                progress = 0.05f
            )
            var rollbackBackupName: String? = null
            var pruningCommitted = false
            try {
                val outStream = appContext.contentResolver.openOutputStreamTruncated(exportUri)
                    ?: throw IllegalStateException("Unable to open destination file for archive export.")
                val result = try {
                    FiscalYearArchiveEngine.closeFiscalYearAndArchive(
                        context = appContext,
                        database = database,
                        fiscalYearLabel = fiscalYearLabel,
                        fyStartMillis = fyStartMillis,
                        fyEndMillis = fyEndMillis,
                        exportOutputStream = outStream,
                        password = password,
                        pruneAfterExport = pruneAfterExport,
                        onProgress = { step, progress ->
                            _fyCloseProgress.value = FyCloseProgressUiState(
                                isRunning = true,
                                stepLabel = step,
                                progress = progress
                            )
                        },
                        onRollbackBackupCreated = { rollbackBackupName = it },
                        onPruneCommitted = { pruningCommitted = true }
                    )
                } finally {
                    // Safety close if engine threw before reaching its Step 3 flush/close.
                    runCatching { outStream.close() }
                }
                _userMessage.trySend(
                    "Archived ${result.fiscalYear}: ${result.snapshotsSaved} snapshots saved, ${result.prunedJournalCount} entries pruned."
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val backupSuffix = rollbackBackupName?.let { " Local rollback backup: $it." } ?: ""
                val msg = if (pruningCommitted) {
                    "Archive and pruning committed; finalization reported an error: ${e.message ?: "Unknown error"}.$backupSuffix"
                } else {
                    "${e.message ?: "Fiscal Year archive failed."} No data was pruned.$backupSuffix"
                }
                _userMessage.trySend(msg)
            } finally {
                _fyCloseProgress.value = FyCloseProgressUiState()
                _isDbMaintenanceBusy.value = false
                activeDbOperation.release()
            }
        }
    }

    fun resetTransactionsKeepingAccounts(context: Context) {
        if (!activeDbOperation.tryAcquire()) return
        _isDbMaintenanceBusy.value = true
        viewModelScope.launch {
            _fyCloseProgress.value = FyCloseProgressUiState(
                isRunning = true,
                stepLabel = "Saving local rollback backup (up to 5 retained)...",
                progress = 0.25f
            )
            try {
                val backup = FiscalYearArchiveEngine.resetTransactionsKeepingAccounts(
                    context = context.applicationContext,
                    database = database
                )
                _userMessage.trySend(
                    "Transactions cleared & balances reset to 0. Safety backup saved: ${backup.fileName}"
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _userMessage.trySend(e.message ?: "Reset aborted: failed to create safety backup.")
            } finally {
                _fyCloseProgress.value = FyCloseProgressUiState()
                _isDbMaintenanceBusy.value = false
                activeDbOperation.release()
            }
        }
    }

    companion object {
        fun Factory(
            appSettingsDataStore: AppSettingsDataStore,
            database: MoneyManagerDatabase,
            biometricAuthManager: BiometricAuthManager? = null,
            achievementEngine: AchievementEngine? = null,
            accountRepository: AccountRepository? = null,
            envelopeRepository: EnvelopeRepository? = null,
            appConfigDataStore: AppConfigDataStore? = null
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                SettingsViewModel(
                    appSettingsDataStore = appSettingsDataStore,
                    database = database,
                    biometricAuthManager = biometricAuthManager,
                    achievementEngine = achievementEngine,
                    accountRepository = accountRepository,
                    envelopeRepository = envelopeRepository,
                    appConfigDataStore = appConfigDataStore
                )
            }
        }
    }
}
