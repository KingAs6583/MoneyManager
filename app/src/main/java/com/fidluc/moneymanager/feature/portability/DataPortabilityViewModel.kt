package com.fidluc.moneymanager.feature.portability

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fidluc.moneymanager.core.cloud.GoogleDriveBackupManager
import com.fidluc.moneymanager.core.cloud.GoogleDriveSyncCoordinator
import com.fidluc.moneymanager.core.cloud.model.DriveBackupMetadata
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
    private val dataPortabilityRepository: DataPortabilityRepository,
    accountRepository: AccountRepository,
    transactionRepository: TransactionRepository,
    private val appSettingsDataStore: AppSettingsDataStore,
    googleDriveBackupManager: GoogleDriveBackupManager? = null
) : ViewModel() {

    private val driveSyncCoordinator = GoogleDriveSyncCoordinator(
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
        val backups: List<DriveBackupMetadata> = emptyList()
    )

    private val driveStateFlow: StateFlow<DriveStateTuple> = if (googleDriveBackupManager != null) {
        combine(
            googleDriveBackupManager.isAccountConnected,
            googleDriveBackupManager.connectedAccountEmail,
            googleDriveBackupManager.isBusy,
            googleDriveBackupManager.cloudBackups
        ) { isConnected, email, isBusy, backups ->
            DriveStateTuple(
                isConnected = isConnected,
                accountEmail = email,
                isBusy = isBusy,
                backups = backups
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
            isAutoDriveBackupEnabled = tuple.autoBackupEnabled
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

    fun loadLocalBackups(context: Context) {
        viewModelScope.launch(Dispatchers.IO) {
            val backups = dataPortabilityRepository.listLocalBackups(context)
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

    fun createQuickDatabaseBackup(context: Context, password: String? = null) {
        runDatabaseOperation(
            initialStep = "Initializing quick backup...",
            onError = { "Quick backup failed: $it" }
        ) { progressCallback ->
            val item = dataPortabilityRepository.createQuickDatabaseBackup(
                context,
                password,
                progressCallback
            )
            loadLocalBackups(context)
            val sizeKb = "${item.sizeBytes / 1024} KB"
            "Quick backup saved: ${item.fileName} ($sizeKb)"
        }
    }

    fun exportDatabaseToUri(context: Context, uri: Uri, password: String? = null) {
        runDatabaseOperation(
            initialStep = "Writing database export...",
            onError = { "Database export failed: $it" }
        ) { progressCallback ->
            context.contentResolver.openOutputStream(uri)?.use { out ->
                dataPortabilityRepository.exportDatabaseToStream(
                    context,
                    out,
                    password,
                    progressCallback
                )
            }
            loadLocalBackups(context)
            "Database export saved successfully."
        }
    }

    fun restoreDatabaseFromUri(context: Context, uri: Uri, password: String? = null) {
        runDatabaseOperation(
            initialStep = "Preparing full database restore...",
            onError = { "Database restore failed: $it" }
        ) { progressCallback ->
            val result = context.contentResolver.openInputStream(uri)?.use { stream ->
                dataPortabilityRepository.restoreDatabaseFromStream(
                    context,
                    stream,
                    password,
                    progressCallback
                )
            }
            result?.message ?: "Database successfully restored."
        }
    }

    fun restoreLocalBackup(context: Context, file: File, password: String? = null) {
        runDatabaseOperation(
            initialStep = "Preparing local restore...",
            onError = { "Local restore failed: $it" }
        ) { progressCallback ->
            val result = FileInputStream(file).use { stream ->
                dataPortabilityRepository.restoreDatabaseFromStream(
                    context,
                    stream,
                    password,
                    progressCallback
                )
            }
            result.message.ifBlank { "Database successfully restored from ${file.name}." }
        }
    }

    fun mergeDatabaseFromUri(context: Context, uri: Uri, password: String? = null) {
        runDatabaseOperation(
            initialStep = "Preparing merge...",
            onError = { "Merge failed: $it" }
        ) { progressCallback ->
            val result = context.contentResolver.openInputStream(uri)?.use { stream ->
                dataPortabilityRepository.mergeDatabaseFromStream(
                    context,
                    stream,
                    password,
                    progressCallback
                )
            }
            result?.message ?: "Merge complete."
        }
    }

    fun mergeLocalBackup(context: Context, file: File, password: String? = null) {
        runDatabaseOperation(
            initialStep = "Preparing local merge...",
            onError = { "Local merge failed: $it" }
        ) { progressCallback ->
            val result = FileInputStream(file).use { stream ->
                dataPortabilityRepository.mergeDatabaseFromStream(
                    context,
                    stream,
                    password,
                    progressCallback
                )
            }
            result.message.ifBlank { "Local merge complete." }
        }
    }

    fun deleteLocalBackup(context: Context, fileName: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val deleted = dataPortabilityRepository.deleteLocalBackup(context, fileName)
            if (deleted) {
                loadLocalBackups(context)
                _userMessage.value = "Backup $fileName deleted."
            } else {
                _userMessage.value = "Failed to delete backup $fileName."
            }
        }
    }

    fun shareBackup(context: Context, file: File) {
        val intent = dataPortabilityRepository.createShareIntent(context, file)
        context.startActivity(Intent.createChooser(intent, "Share Database Backup"))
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
            onSuccess = { _userMessage.value = "Google Drive successfully connected." },
            onError = { _userMessage.value = it }
        )
    }

    fun connectGoogleDrive(email: String = "user@gmail.com") {
        driveSyncCoordinator.connectAccount(email)
    }

    fun disconnectGoogleDrive() {
        driveSyncCoordinator.disconnectAccount()
    }

    fun refreshGoogleDriveBackups() {
        driveSyncCoordinator.refreshCloudBackups(viewModelScope)
    }

    fun setAutoDriveBackupEnabled(context: Context, enabled: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            appSettingsDataStore.setAutoDriveBackupEnabled(enabled)
            if (enabled) {
                backupToGoogleDrive(context, password = null)
            }
        }
    }

    fun backupToGoogleDrive(context: Context, password: String? = null) {
        driveSyncCoordinator.backupToCloud(
            context = context,
            scope = viewModelScope,
            password = password,
            onProgressUpdate = { _backupProgress.value = it },
            onSuccess = { _userMessage.value = it },
            onError = { _userMessage.value = it }
        )
    }

    fun restoreFromGoogleDrive(
        context: Context,
        item: DriveBackupMetadata,
        password: String? = null
    ) {
        driveSyncCoordinator.restoreFromCloud(
            context = context,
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
