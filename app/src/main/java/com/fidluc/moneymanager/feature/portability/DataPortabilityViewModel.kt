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
import com.fidluc.moneymanager.core.data.portability.DatabaseBackupEngine
import com.fidluc.moneymanager.core.data.portability.DatabaseMergePreview
import com.fidluc.moneymanager.core.data.portability.LocalAutoBackupScheduler
import com.fidluc.moneymanager.core.data.portability.LocalBackupItem
import com.fidluc.moneymanager.core.data.portability.UserFolderBackupHelper
import com.fidluc.moneymanager.core.data.portability.UserFolderBackupItem
import com.fidluc.moneymanager.core.data.portability.UserWorkspaceFolders
import com.fidluc.moneymanager.core.data.portability.WorkspaceSubfolder
import com.fidluc.moneymanager.core.datastore.AppConfigDataStore
import com.fidluc.moneymanager.core.datastore.AppSettingsDataStore
import com.fidluc.moneymanager.core.ui.util.LastExportedFile
import com.fidluc.moneymanager.core.ui.util.resolveExportDisplayName
import com.fidluc.moneymanager.core.utils.SingleFlightGuard
import com.fidluc.moneymanager.core.utils.openOutputStreamTruncated
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.repository.AccountRepository
import com.fidluc.moneymanager.data.repository.DataPortabilityRepository
import com.fidluc.moneymanager.data.repository.TransactionRepository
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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileInputStream
import java.util.Calendar

data class DatabaseActionInspectionResult(
    val isMerge: Boolean,
    val uri: Uri?,
    val file: File?,
    val isEncrypted: Boolean
)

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
    googleDriveBackupManager: GoogleDriveBackupManager? = null,
    private val appConfigDataStore: AppConfigDataStore? = null
) : AndroidViewModel(application) {

    private val appContext: Context get() = getApplication<Application>().applicationContext

    private val driveSyncCoordinator = GoogleDriveSyncCoordinator(
        context = appContext,
        googleDriveBackupManager = googleDriveBackupManager,
        dataPortabilityRepository = dataPortabilityRepository
    )

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _userMessage = Channel<String>(Channel.BUFFERED)
    val userMessage: Flow<String> = _userMessage.receiveAsFlow()

    private val _lastExportedFile = MutableStateFlow<LastExportedFile?>(null)
    val lastExportedFile: StateFlow<LastExportedFile?> = _lastExportedFile.asStateFlow()

    fun clearLastExportedFile() {
        _lastExportedFile.value = null
    }

    private data class BackupDataTuple(
        val accounts: List<AccountEntity>,
        val txCount: Int,
        val fyMonth: String,
        val autoBackupEnabled: Boolean
    )

    private val _localBackups = MutableStateFlow<List<LocalBackupItem>>(emptyList())
    private val _userFolderBackups = MutableStateFlow<List<UserFolderBackupItem>>(emptyList())
    private val _backupProgress = MutableStateFlow(BackupProgressUiState())
    private val _isEncryptionEnabled = MutableStateFlow(false)
    private val _pendingMergePreview = MutableStateFlow<DatabaseMergePreview?>(null)
    val pendingMergePreview: StateFlow<DatabaseMergePreview?> = _pendingMergePreview.asStateFlow()

    val backupsFolderInitialUri: StateFlow<Uri?> = appSettingsDataStore.userWorkspaceTreeUriFlow
        .map { raw ->
            UserWorkspaceFolders.resolveSubfolderUri(
                context = appContext,
                treeUri = raw?.let(Uri::parse),
                subfolder = WorkspaceSubfolder.BACKUPS
            )
        }
        .flowOn(Dispatchers.IO)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = null
        )

    private data class UserFolderStateTuple(
        val displayPath: String? = null,
        val autoEnabled: Boolean = false,
        val lastAutoTs: Long = 0L,
        val backups: List<UserFolderBackupItem> = emptyList()
    )

    val userFolderBackupState: StateFlow<UserFolderBackupUiState> = combine(
        appSettingsDataStore.userWorkspaceDisplayPathFlow,
        appSettingsDataStore.localAutoBackupEnabledFlow,
        appSettingsDataStore.lastLocalAutoBackupTsFlow,
        _userFolderBackups
    ) { path, enabled, lastTs, backups ->
        UserFolderBackupUiState(
            userWorkspaceDisplayPath = path,
            isLocalAutoBackupEnabled = enabled,
            lastLocalAutoBackupTimestamp = lastTs,
            userFolderBackups = backups.toImmutableList()
        )
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = UserFolderBackupUiState()
    )

    val driveBackupState: StateFlow<DriveBackupUiState> = if (googleDriveBackupManager != null) {
        combine(
            googleDriveBackupManager.isAccountConnected,
            googleDriveBackupManager.connectedAccountEmail,
            googleDriveBackupManager.isBusy,
            googleDriveBackupManager.cloudBackups,
            googleDriveBackupManager.lastSyncedTimestamp,
        ) { isConnected, email, isBusy, backups, lastSyncTs ->
            DriveBackupUiState(
                isDriveConnected = isConnected,
                driveAccountEmail = email,
                isDriveBusy = isBusy,
                driveBackups = backups.toImmutableList(),
                lastDriveSyncTimestamp = lastSyncTs
            )
        }.combine(appSettingsDataStore.autoDriveBackupEnabledFlow) { drive, autoEnabled ->
            drive.copy(isAutoDriveBackupEnabled = autoEnabled)
        }.flowOn(Dispatchers.Default).stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = DriveBackupUiState()
        )
    } else {
        appSettingsDataStore.autoDriveBackupEnabledFlow
            .map { DriveBackupUiState(isAutoDriveBackupEnabled = it) }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = DriveBackupUiState()
            )
    }

    val backupProgressState: StateFlow<BackupProgressUiState> = _backupProgress.asStateFlow()

    val backupSummaryState: StateFlow<BackupSummaryUiState> = combine(
        accountRepository.observeAllActiveAccounts(),
        transactionRepository.observeTransactionCount(),
        appSettingsDataStore.fiscalYearStartMonthFlow,
        _localBackups,
        _isEncryptionEnabled
    ) { accounts, txCount, fyMonth, backups, isEnc ->
        val categoryAccounts =
            accounts.count { it.type == AccountType.EXPENSE || it.type == AccountType.INCOME }
        val financialAccounts = accounts.size - categoryAccounts
        val latestBackupTs = backups.maxOfOrNull { it.timestamp }

        val cal = Calendar.getInstance()
        val currentYear = cal.get(Calendar.YEAR)
        val currentMonth = cal.get(Calendar.MONTH)
        val isAprilFy = fyMonth.equals("APRIL", ignoreCase = true)
        val fyLabel = if (isAprilFy) {
            val fyStartYear = if (currentMonth >= Calendar.APRIL) currentYear else currentYear - 1
            val nextYearShort = (fyStartYear + 1) % 100
            "FY ${fyStartYear}-${nextYearShort.toString().padStart(2, '0')}"
        } else {
            "FY $currentYear"
        }

        BackupSummaryUiState(
            activeAccountCount = if (financialAccounts > 0) financialAccounts else accounts.size,
            categoryCount = categoryAccounts,
            transactionCount = txCount,
            lastBackupTimestamp = latestBackupTs,
            localBackups = backups.toImmutableList(),
            isEncryptionEnabled = isEnc,
            fiscalYearLabel = fyLabel
        )
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = BackupSummaryUiState()
    )

    fun setEncryptionEnabled(enabled: Boolean) {
        _isEncryptionEnabled.value = enabled
    }

    private var hasLoadedLocalBackups = false

    init {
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

    fun ensureLocalBackupsLoaded() {
        if (hasLoadedLocalBackups) return
        hasLoadedLocalBackups = true
        loadLocalBackups()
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
                _userMessage.trySend(successMsg)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val errorMsg = e.localizedMessage ?: "Operation failed"
                _backupProgress.value = BackupProgressUiState(
                    isProcessing = false,
                    isError = true,
                    errorMessage = errorMsg
                )
                _userMessage.trySend(onError(errorMsg))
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
            appContext.contentResolver.openOutputStreamTruncated(uri)?.use { out ->
                dataPortabilityRepository.exportDatabaseToStream(
                    appContext,
                    out,
                    password,
                    progressCallback
                )
            }
            val fileName = resolveExportDisplayName(
                context = appContext,
                uri = uri,
                fallback = if (password != null) "money_manager_backup.enc" else "money_manager_backup.db"
            )
            _lastExportedFile.value = LastExportedFile(
                fileName = fileName,
                uri = uri,
                mimeType = "application/octet-stream",
                canOpenDirectly = false
            )
            loadLocalBackups()
            "Database export saved successfully."
        }
    }

    private val _restartRequiredEvent = Channel<Unit>(Channel.BUFFERED)
    val restartRequiredEvent = _restartRequiredEvent.receiveAsFlow()

    private val inspectActionGuard = SingleFlightGuard()

    private val _isInspectingBackup = MutableStateFlow(false)
    val isInspectingBackup: StateFlow<Boolean> = _isInspectingBackup.asStateFlow()

    private val _databaseActionEvent = Channel<DatabaseActionInspectionResult>(Channel.BUFFERED)
    val databaseActionEvent = _databaseActionEvent.receiveAsFlow()

    fun requestDatabaseAction(isMerge: Boolean, uri: Uri?, file: File?) {
        if (!inspectActionGuard.tryAcquire()) {
            _userMessage.trySend("Already inspecting a backup file. Please wait.")
            return
        }
        _isInspectingBackup.value = true
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val isEncrypted = if (uri != null) {
                    try {
                        appContext.contentResolver.openInputStream(uri)?.use { stream ->
                            DatabaseBackupEngine.isStreamEncrypted(stream)
                        } ?: false
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        uri.path?.endsWith(".enc", ignoreCase = true) == true
                    }
                } else {
                    file != null && (file.extension.equals("enc", ignoreCase = true) ||
                            DatabaseBackupEngine.isEncryptedArchive(file))
                }
                _databaseActionEvent.trySend(
                    DatabaseActionInspectionResult(
                        isMerge = isMerge,
                        uri = uri,
                        file = file,
                        isEncrypted = isEncrypted
                    )
                )
            } finally {
                inspectActionGuard.release()
                _isInspectingBackup.value = false
            }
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
            if (result != null) {
                appConfigDataStore?.setOnboardingCompleted(true)
                _restartRequiredEvent.trySend(Unit)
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
            appConfigDataStore?.setOnboardingCompleted(true)
            _restartRequiredEvent.trySend(Unit)
            result.message.ifBlank { "Database successfully restored from ${file.name}." }
        }
    }

    fun prepareMergeFromUri(uri: Uri, password: String? = null) {
        viewModelScope.launch(Dispatchers.IO) {
            _backupProgress.value = BackupProgressUiState(
                isProcessing = true,
                currentStep = "Inspecting backup snapshot...",
                progress = 0.05f
            )
            try {
                val preview = appContext.contentResolver.openInputStream(uri)?.use { stream ->
                    dataPortabilityRepository.prepareMergePreview(
                        context = appContext,
                        inputStream = stream,
                        password = password,
                        onProgress = { step, pct ->
                            _backupProgress.value = BackupProgressUiState(
                                isProcessing = true,
                                currentStep = step,
                                progress = pct
                            )
                        }
                    )
                } ?: throw IllegalStateException("Unable to open selected backup file.")
                _backupProgress.value = BackupProgressUiState()
                _pendingMergePreview.value = preview
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _backupProgress.value = BackupProgressUiState(
                    isProcessing = false,
                    isError = true,
                    errorMessage = "Compare failed: ${e.message ?: "Unknown error"}"
                )
            }
        }
    }

    fun prepareMergeFromLocalBackup(file: File, password: String? = null) {
        viewModelScope.launch(Dispatchers.IO) {
            _backupProgress.value = BackupProgressUiState(
                isProcessing = true,
                currentStep = "Inspecting local backup...",
                progress = 0.05f
            )
            try {
                val preview = FileInputStream(file).use { stream ->
                    dataPortabilityRepository.prepareMergePreview(
                        context = appContext,
                        inputStream = stream,
                        password = password,
                        onProgress = { step, pct ->
                            _backupProgress.value = BackupProgressUiState(
                                isProcessing = true,
                                currentStep = step,
                                progress = pct
                            )
                        }
                    )
                }
                _backupProgress.value = BackupProgressUiState()
                _pendingMergePreview.value = preview
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _backupProgress.value = BackupProgressUiState(
                    isProcessing = false,
                    isError = true,
                    errorMessage = "Compare failed: ${e.message ?: "Unknown error"}"
                )
            }
        }
    }

    fun confirmPendingMerge() {
        val preview = _pendingMergePreview.value ?: return
        _pendingMergePreview.value = null
        runDatabaseOperation(
            initialStep = "Applying verified merge...",
            onError = { "Merge failed: $it" }
        ) { progressCallback ->
            val result = dataPortabilityRepository.commitPreparedMerge(
                preview = preview,
                onProgress = progressCallback
            )
            result.message.ifBlank { "Merge complete." }
        }
    }

    fun cancelPendingMerge() {
        val preview = _pendingMergePreview.value ?: return
        _pendingMergePreview.value = null
        viewModelScope.launch(Dispatchers.IO) {
            dataPortabilityRepository.cancelPreparedMerge(preview)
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
                _userMessage.trySend("Backup $fileName deleted.")
            } else {
                _userMessage.trySend("Failed to delete backup $fileName.")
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
            onError = { _userMessage.trySend(it) }
        )
    }

    fun handleGoogleDriveAuthorizationResult(intent: Intent?) {
        driveSyncCoordinator.handleAuthorizationResult(
            scope = viewModelScope,
            intent = intent,
            onSuccess = {
                _userMessage.trySend(
                    "Google Drive connected. Tap 'Backup Now to Drive' to save your snapshot."
                )
            },
            onError = { _userMessage.trySend(it) }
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
            onSuccess = { _userMessage.trySend(it) },
            onError = { _userMessage.trySend(it) }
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
            onSuccess = { msg ->
                viewModelScope.launch {
                    appConfigDataStore?.setOnboardingCompleted(true)
                    _userMessage.trySend(msg)
                    _restartRequiredEvent.trySend(Unit)
                }
            },
            onError = { _userMessage.trySend(it) }
        )
    }

    fun deleteFromGoogleDrive(item: DriveBackupMetadata) {
        driveSyncCoordinator.deleteFromCloud(
            scope = viewModelScope,
            item = item,
            onSuccess = { _userMessage.trySend(it) },
            onError = { _userMessage.trySend(it) }
        )
    }

    fun onUserWorkspaceFolderSelected(treeUri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            UserWorkspaceFolders.persistTreePermission(appContext, treeUri)
            val isSubfolderOnly = UserWorkspaceFolders.isSubfolderSelection(appContext, treeUri)
            val created = UserWorkspaceFolders.ensureWorkspaceSubfolders(appContext, treeUri)
            val displayPath = UserWorkspaceFolders.extractDisplayPath(treeUri)
            appSettingsDataStore.setUserWorkspaceFolder(treeUri.toString(), displayPath)
            _userFolderBackups.value =
                UserFolderBackupHelper.listDetectedBackups(appContext, treeUri)
            _userMessage.trySend(
                when {
                    !created -> "Selected folder is not writable. Please choose another folder."
                    isSubfolderOnly -> "Saved $displayPath for this subfolder only. Select the parent MoneyManager folder to create Backups, Reports, and Statements together."
                    else -> "Workspace ready at $displayPath (Backups, Reports, Statements)"
                }
            )
        }
    }

    fun refreshUserFolderBackups() {
        viewModelScope.launch(Dispatchers.IO) {
            val rawUri = appSettingsDataStore.userWorkspaceTreeUriFlow.first()
            val treeUri = rawUri?.let(Uri::parse)
            if (treeUri != null) {
                _userFolderBackups.value =
                    UserFolderBackupHelper.listDetectedBackups(appContext, treeUri)
            }
        }
    }

    fun setLocalAutoBackupEnabled(enabled: Boolean) {
        viewModelScope.launch {
            appSettingsDataStore.setLocalAutoBackupEnabled(enabled)
            if (enabled) LocalAutoBackupScheduler.schedule(appContext)
            else LocalAutoBackupScheduler.cancel(appContext)
        }
    }

    fun backupToUserFolderNow(password: String? = null) {
        viewModelScope.launch(Dispatchers.IO) {
            val rawUri = appSettingsDataStore.userWorkspaceTreeUriFlow.first()
            val treeUri = rawUri?.let(Uri::parse)
            if (treeUri == null) {
                _userMessage.trySend("Please choose a workspace folder first.")
                return@launch
            }
            _isLoading.value = true
            try {
                val snapshot =
                    dataPortabilityRepository.createQuickDatabaseBackup(appContext, password)
                val fileName =
                    UserFolderBackupHelper.buildAutoBackupFileName(!password.isNullOrEmpty())
                val writeResult = UserFolderBackupHelper.writeBackupToUserFolder(
                    context = appContext,
                    treeUri = treeUri,
                    sourceFile = snapshot.file,
                    fileName = fileName
                )
                if (writeResult.isSuccess) {
                    appSettingsDataStore.setLastLocalAutoBackupTs(System.currentTimeMillis())
                    _userFolderBackups.value =
                        UserFolderBackupHelper.listDetectedBackups(appContext, treeUri)
                    _userMessage.trySend("Saved backup to $fileName")
                } else {
                    _userMessage.trySend(
                        "Folder backup failed: ${writeResult.exceptionOrNull()?.message}"
                    )
                }
            } finally {
                _isLoading.value = false
            }
        }
    }
}
