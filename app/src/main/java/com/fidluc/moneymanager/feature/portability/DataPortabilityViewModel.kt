package com.fidluc.moneymanager.feature.portability

import android.app.Application
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.fidluc.moneymanager.core.cloud.GoogleDriveBackupManager
import com.fidluc.moneymanager.core.cloud.GoogleDriveSyncCoordinator
import com.fidluc.moneymanager.core.cloud.model.DriveBackupMetadata
import com.fidluc.moneymanager.core.cloud.worker.GoogleDriveAutoBackupScheduler
import com.fidluc.moneymanager.core.data.portability.BackupProgressUiState
import com.fidluc.moneymanager.core.data.portability.LocalBackupItem
import com.fidluc.moneymanager.core.datastore.AppSettingsDataStore
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.repository.AccountRepository
import com.fidluc.moneymanager.data.repository.DataPortabilityRepository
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
import java.io.File
import java.io.FileInputStream
import java.util.Calendar
import java.util.Locale

/**
 * Dedicated ViewModel for Data Portability, Encrypted Backups & Cloud Sync.
 * Anti-God Object: strictly manages local SQLite backups, SAF export/restore, and delegates cloud sync to coordinator.
 */
class DataPortabilityViewModel(
    application: Application,
    private val dataPortabilityRepository: DataPortabilityRepository,
    accountRepository: AccountRepository,
    transactionRepository: TransactionRepository,
    private val appSettingsDataStore: AppSettingsDataStore,
    googleDriveBackupManager: GoogleDriveBackupManager? = null
) : AndroidViewModel(application) {

    private val appContext: Context get() = getApplication<Application>().applicationContext

    private val driveSyncCoordinator = GoogleDriveSyncCoordinator(
        context = appContext,
        googleDriveBackupManager = googleDriveBackupManager,
        dataPortabilityRepository = dataPortabilityRepository
    )

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _userMessage = MutableStateFlow<String?>(null)
    val userMessage: StateFlow<String?> = _userMessage.asStateFlow()

    private data class BackupDataTuple(
        val accounts: List<AccountEntity>,
        val txCount: Int,
        val fyMonth: String,
        val autoBackupEnabled: Boolean
    )

    private val _localBackups = MutableStateFlow<List<LocalBackupItem>>(emptyList())
    private val _backupProgress = MutableStateFlow(BackupProgressUiState())
    private val _isEncryptionEnabled = MutableStateFlow(false)

    private data class DriveStateTuple(
        val isConnected: Boolean = false,
        val accountEmail: String? = null,
        val isBusy: Boolean = false,
        val backups: List<DriveBackupMetadata> = emptyList(),
        val lastSyncTs: Long? = null
    )

    private val driveStateFlow: StateFlow<DriveStateTuple> = if (googleDriveBackupManager != null) {
        combine(
            googleDriveBackupManager.isAccountConnected,
            googleDriveBackupManager.connectedAccountEmail,
            googleDriveBackupManager.isBusy,
            googleDriveBackupManager.cloudBackups,
            googleDriveBackupManager.lastSyncedTimestamp
        ) { isConnected, email, isBusy, backups, lastSyncTs ->
            DriveStateTuple(
                isConnected = isConnected,
                accountEmail = email,
                isBusy = isBusy,
                backups = backups,
                lastSyncTs = lastSyncTs
            )
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = DriveStateTuple()
        )
    } else {
        MutableStateFlow(DriveStateTuple())
    }

    private val backupBaseFlow = combine(
        accountRepository.observeAllActiveAccounts(),
        transactionRepository.observeTransactionCount(),
        appSettingsDataStore.fiscalYearStartMonthFlow,
        appSettingsDataStore.autoDriveBackupEnabledFlow
    ) { accounts: List<AccountEntity>, txCount: Int, fyMonth: String, autoBackupEnabled: Boolean ->
        BackupDataTuple(
            accounts = accounts,
            txCount = txCount,
            fyMonth = fyMonth,
            autoBackupEnabled = autoBackupEnabled
        )
    }

    val backupUiState: StateFlow<PortabilityBackupUiState> = combine(
        backupBaseFlow,
        _localBackups,
        _backupProgress,
        _isEncryptionEnabled,
        driveStateFlow
    ) { tuple, backups, progress, isEnc, driveState ->
        val accounts = tuple.accounts
        val categoryAccounts =
            accounts.count { it.type == AccountType.EXPENSE || it.type == AccountType.INCOME }
        val financialAccounts = accounts.size - categoryAccounts
        val latestBackupTs = backups.maxOfOrNull { it.timestamp }

        val cal = Calendar.getInstance()
        val currentYear = cal.get(Calendar.YEAR)
        val currentMonth = cal.get(Calendar.MONTH)
        val isAprilFy = tuple.fyMonth.equals("APRIL", ignoreCase = true)
        val fyLabel = if (isAprilFy) {
            val fyStartYear = if (currentMonth >= Calendar.APRIL) currentYear else currentYear - 1
            val nextYearShort = (fyStartYear + 1) % 100
            "FY ${fyStartYear}-${String.format(Locale.getDefault(), "%02d", nextYearShort)}"
        } else {
            "FY $currentYear"
        }

        PortabilityBackupUiState(
            activeAccountCount = if (financialAccounts > 0) financialAccounts else accounts.size,
            categoryCount = categoryAccounts,
            transactionCount = tuple.txCount,
            lastBackupTimestamp = latestBackupTs,
            localBackups = backups,
            backupProgress = progress,
            isEncryptionEnabled = isEnc,
            fiscalYearLabel = fyLabel,
            isDriveConnected = driveState.isConnected,
            driveAccountEmail = driveState.accountEmail,
            isDriveBusy = driveState.isBusy,
            driveBackups = driveState.backups,
            isAutoDriveBackupEnabled = tuple.autoBackupEnabled,
            lastDriveSyncTimestamp = driveState.lastSyncTs
        )
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = PortabilityBackupUiState()
    )

    fun clearUserMessage() {
        _userMessage.value = null
    }

    fun setEncryptionEnabled(enabled: Boolean) {
        _isEncryptionEnabled.value = enabled
    }

    init {
        loadLocalBackups()
        if (googleDriveBackupManager != null) {
            viewModelScope.launch(Dispatchers.IO) {
                googleDriveBackupManager.connectedAccountEmail.collect { email ->
                    if (!email.isNullOrBlank() && email != "Google Account") {
                        appSettingsDataStore.setDriveAccountEmail(email)
                    }
                }
            }
        }
    }

    fun loadLocalBackups() {
        viewModelScope.launch(Dispatchers.IO) {
            val backups = dataPortabilityRepository.listLocalBackups(appContext)
            _localBackups.value = backups
        }
    }

    fun clearBackupProgress() {
        _backupProgress.value = BackupProgressUiState()
    }

    private fun runDatabaseOperation(
        initialStep: String,
        onError: (String) -> String,
        block: suspend ((step: String, pct: Float) -> Unit) -> String
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            _backupProgress.value = BackupProgressUiState(
                isProcessing = true,
                currentStep = initialStep,
                progress = 0.05f
            )
            try {
                val successMsg = block { step, pct ->
                    _backupProgress.value = BackupProgressUiState(
                        isProcessing = true,
                        currentStep = step,
                        progress = pct
                    )
                }
                _backupProgress.value = BackupProgressUiState(
                    isProcessing = false,
                    isSuccess = true,
                    successMessage = successMsg,
                    currentStep = successMsg,
                    progress = 1.0f
                )
                _userMessage.value = successMsg
            } catch (e: Exception) {
                val errorMsg = e.localizedMessage ?: "Operation failed"
                _backupProgress.value = BackupProgressUiState(
                    isProcessing = false,
                    isError = true,
                    errorMessage = errorMsg
                )
                _userMessage.value = onError(errorMsg)
            }
        }
    }

    fun createQuickDatabaseBackup(password: String? = null) {
        runDatabaseOperation(
            initialStep = "Initializing quick backup...",
            onError = { "Quick backup failed: $it" }
        ) { progressCallback ->
            val item = dataPortabilityRepository.createQuickDatabaseBackup(
                appContext,
                password,
                progressCallback
            )
            loadLocalBackups()
            val sizeKb = "${item.sizeBytes / 1024} KB"
            "Quick backup saved: ${item.fileName} ($sizeKb)"
        }
    }

    fun exportDatabaseToUri(uri: Uri, password: String? = null) {
        runDatabaseOperation(
            initialStep = "Writing database export...",
            onError = { "Database export failed: $it" }
        ) { progressCallback ->
            appContext.contentResolver.openOutputStream(uri)?.use { out ->
                dataPortabilityRepository.exportDatabaseToStream(
                    appContext,
                    out,
                    password,
                    progressCallback
                )
            }
            loadLocalBackups()
            "Database export saved successfully."
        }
    }

    fun restoreDatabaseFromUri(uri: Uri, password: String? = null) {
        runDatabaseOperation(
            initialStep = "Preparing full database restore...",
            onError = { "Database restore failed: $it" }
        ) { progressCallback ->
            val result = appContext.contentResolver.openInputStream(uri)?.use { stream ->
                dataPortabilityRepository.restoreDatabaseFromStream(
                    appContext,
                    stream,
                    password,
                    progressCallback
                )
            }
            result?.message ?: "Database successfully restored."
        }
    }

    fun restoreLocalBackup(file: File, password: String? = null) {
        runDatabaseOperation(
            initialStep = "Preparing local restore...",
            onError = { "Local restore failed: $it" }
        ) { progressCallback ->
            val result = FileInputStream(file).use { stream ->
                dataPortabilityRepository.restoreDatabaseFromStream(
                    appContext,
                    stream,
                    password,
                    progressCallback
                )
            }
            result.message.ifBlank { "Database successfully restored from ${file.name}." }
        }
    }

    fun mergeDatabaseFromUri(uri: Uri, password: String? = null) {
        runDatabaseOperation(
            initialStep = "Preparing merge...",
            onError = { "Merge failed: $it" }
        ) { progressCallback ->
            val result = appContext.contentResolver.openInputStream(uri)?.use { stream ->
                dataPortabilityRepository.mergeDatabaseFromStream(
                    appContext,
                    stream,
                    password,
                    progressCallback
                )
            }
            result?.message ?: "Merge complete."
        }
    }

    fun mergeLocalBackup(file: File, password: String? = null) {
        runDatabaseOperation(
            initialStep = "Preparing local merge...",
            onError = { "Local merge failed: $it" }
        ) { progressCallback ->
            val result = FileInputStream(file).use { stream ->
                dataPortabilityRepository.mergeDatabaseFromStream(
                    appContext,
                    stream,
                    password,
                    progressCallback
                )
            }
            result.message.ifBlank { "Local merge complete." }
        }
    }

    fun deleteLocalBackup(fileName: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val deleted = dataPortabilityRepository.deleteLocalBackup(appContext, fileName)
            if (deleted) {
                loadLocalBackups()
                _userMessage.value = "Backup $fileName deleted."
            } else {
                _userMessage.value = "Failed to delete backup $fileName."
            }
        }
    }

    fun createShareIntent(file: File): Intent {
        return dataPortabilityRepository.createShareIntent(appContext, file)
    }

    // --- Google Drive Cloud Backup Operations (Delegated to Coordinator) ---

    fun startGoogleDriveAuthorization(
        onResolutionRequired: (PendingIntent) -> Unit,
        onDirectlyAuthorized: () -> Unit = {}
    ) {
        driveSyncCoordinator.startAuthorization(
            scope = viewModelScope,
            onResolutionRequired = onResolutionRequired,
            onDirectlyAuthorized = onDirectlyAuthorized,
            onError = { _userMessage.value = it }
        )
    }

    fun handleGoogleDriveAuthorizationResult(intent: Intent?) {
        driveSyncCoordinator.handleAuthorizationResult(
            scope = viewModelScope,
            intent = intent,
            onSuccess = {
                _userMessage.value =
                    "Google Drive connected. Tap 'Backup Now to Drive' to save your snapshot."
            },
            onError = { _userMessage.value = it }
        )
    }

    fun connectGoogleDrive(email: String = "user@gmail.com") {
        driveSyncCoordinator.connectAccount(email)
    }

    fun disconnectGoogleDrive() {
        driveSyncCoordinator.disconnectAccount()
        viewModelScope.launch(Dispatchers.IO) {
            appSettingsDataStore.setDriveAccountEmail(null)
        }
    }

    fun refreshGoogleDriveBackups() {
        driveSyncCoordinator.refreshCloudBackups(viewModelScope)
    }

    fun setAutoDriveBackupEnabled(enabled: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            appSettingsDataStore.setAutoDriveBackupEnabled(enabled)
            if (enabled) {
                GoogleDriveAutoBackupScheduler.schedule(appContext)
            } else {
                GoogleDriveAutoBackupScheduler.cancel(appContext)
            }
        }
    }

    fun backupToGoogleDrive(password: String? = null) {
        driveSyncCoordinator.backupToCloud(
            scope = viewModelScope,
            password = password,
            onProgressUpdate = { _backupProgress.value = it },
            onSuccess = { _userMessage.value = it },
            onError = { _userMessage.value = it }
        )
    }

    fun restoreFromGoogleDrive(
        item: DriveBackupMetadata,
        password: String? = null
    ) {
        driveSyncCoordinator.restoreFromCloud(
            scope = viewModelScope,
            item = item,
            password = password,
            onProgressUpdate = { _backupProgress.value = it },
            onSuccess = { _userMessage.value = it },
            onError = { _userMessage.value = it }
        )
    }

    fun deleteFromGoogleDrive(item: DriveBackupMetadata) {
        driveSyncCoordinator.deleteFromCloud(
            scope = viewModelScope,
            item = item,
            onSuccess = { _userMessage.value = it },
            onError = { _userMessage.value = it }
        )
    }
}
