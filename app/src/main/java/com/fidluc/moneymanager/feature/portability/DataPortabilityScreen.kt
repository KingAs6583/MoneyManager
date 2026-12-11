package com.fidluc.moneymanager.feature.portability

import android.app.Activity
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fidluc.moneymanager.core.cloud.model.DriveBackupMetadata
import com.fidluc.moneymanager.core.data.portability.CreateDocumentInFolderRequest
import com.fidluc.moneymanager.core.data.portability.CreateDocumentWithInitialUriContract
import com.fidluc.moneymanager.core.data.portability.DatabaseBackupEngine
import com.fidluc.moneymanager.core.data.portability.OpenDocumentWithInitialUriContract
import com.fidluc.moneymanager.core.data.portability.OpenFolderWithHintContract
import com.fidluc.moneymanager.core.security.securityManager
import com.fidluc.moneymanager.core.ui.components.AppScreenContainer
import com.fidluc.moneymanager.core.ui.components.DrilldownTopBar
import com.fidluc.moneymanager.core.ui.help.HelpTopic
import com.fidluc.moneymanager.core.ui.help.InfoIconButton
import com.fidluc.moneymanager.feature.portability.components.BackupPasswordDialog
import com.fidluc.moneymanager.feature.portability.components.BackupRestoreTabContent
import com.fidluc.moneymanager.feature.portability.components.DbRestoreModeBottomSheet
import com.fidluc.moneymanager.feature.portability.components.DeleteLocalBackupDialog
import com.fidluc.moneymanager.feature.portability.components.PortabilityProgressDialog
import com.fidluc.moneymanager.feature.portability.components.RestoreConfirmationDialog
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Dedicated Data Portability & Disaster Recovery Screen.
 * Anti-God Object: strictly manages AES-256 encrypted SQLite backups, Google Drive cloud sync, and SAF export/restore.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DataPortabilityScreen(
    modifier: Modifier = Modifier,
    viewModel: DataPortabilityViewModel,
    onNavigateBack: () -> Unit
) {
    val isLoading by viewModel.isLoading.collectAsStateWithLifecycle()
    val userMessage by viewModel.userMessage.collectAsStateWithLifecycle()
    val backupState by viewModel.backupUiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    // Dialog & Interaction States for Quick Backup, DB Export/Restore
    var showPasswordPromptDialog by remember { mutableStateOf(false) }
    var passwordPromptPurpose by remember { mutableStateOf<String?>(null) }
    var targetLocalBackupFile by remember { mutableStateOf<File?>(null) }
    var targetSafUri by remember { mutableStateOf<Uri?>(null) }

    var pendingRestoreDbUri by remember { mutableStateOf<Uri?>(null) }
    var pendingRestoreDbFile by remember { mutableStateOf<File?>(null) }
    var showDbRestoreModeSheet by remember { mutableStateOf(false) }

    var showRestoreConfirmDialog by remember { mutableStateOf(false) }
    var pendingRestoreAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    var pendingRestoreTitle by remember { mutableStateOf("") }
    var pendingRestoreMessage by remember { mutableStateOf("") }

    var showDeleteConfirmDialog by remember { mutableStateOf(false) }
    var targetDeleteFileName by remember { mutableStateOf("") }
    var pendingDriveBackupItem by remember { mutableStateOf<DriveBackupMetadata?>(null) }

    val triggerDatabaseAction: (Boolean, Uri?, File?) -> Unit = { isMerge, uri, file ->
        val isEncrypted = if (uri != null) {
            try {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    DatabaseBackupEngine.isStreamEncrypted(stream)
                } ?: false
            } catch (_: Exception) {
                uri.path?.endsWith(".enc", ignoreCase = true) == true
            }
        } else {
            file != null && (file.extension.equals("enc", ignoreCase = true) ||
                    DatabaseBackupEngine.isEncryptedArchive(file))
        }

        if (isEncrypted) {
            targetSafUri = uri
            targetLocalBackupFile = file
            passwordPromptPurpose = when {
                uri != null && isMerge -> "MERGE_URI"
                uri != null -> "RESTORE_URI"
                isMerge -> "MERGE_LOCAL"
                else -> "RESTORE_LOCAL"
            }
            showPasswordPromptDialog = true
        } else {
            pendingRestoreTitle =
                if (isMerge) "Confirm Database Smart Merge" else "Confirm Database Full Restore"
            pendingRestoreMessage = if (isMerge) {
                "Smart merge will compare accounts and append new transactions without overwriting existing data. Duplicates are automatically skipped. No app restart required. Do you want to proceed?"
            } else {
                "Restoring this database snapshot will overwrite your current active database tables. Money Manager will automatically restart to load the restored data. Are you sure you want to proceed?"
            }
            pendingRestoreAction = {
                if (isMerge) {
                    if (uri != null) viewModel.mergeDatabaseFromUri(uri, password = null)
                    else file?.let { viewModel.mergeLocalBackup(it, password = null) }
                } else {
                    if (uri != null) viewModel.restoreDatabaseFromUri(uri, password = null)
                    else file?.let { viewModel.restoreLocalBackup(it, password = null) }
                }
            }
            showRestoreConfirmDialog = true
        }
    }

    LaunchedEffect(Unit) {
        viewModel.restartRequiredEvent.collect {
            snackbarHostState.showSnackbar("Database restored. Restarting app...")
            val launchIntent = context.packageManager.getLaunchIntentForPackage(context.packageName)
            if (launchIntent != null) {
                context.startActivity(Intent.makeRestartActivityTask(launchIntent.component))
                Runtime.getRuntime().exit(0)
            }
        }
    }

    LaunchedEffect(userMessage) {
        userMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearUserMessage()
        }
    }

    LaunchedEffect(Unit) {
        viewModel.loadLocalBackups()
        viewModel.refreshUserFolderBackups()
    }

    val backupsInitialUri by viewModel.backupsFolderInitialUri.collectAsStateWithLifecycle()

    val workspaceFolderLauncher = rememberLauncherForActivityResult(
        contract = OpenFolderWithHintContract()
    ) { uri ->
        uri?.let { viewModel.onUserWorkspaceFolderSelected(it) }
    }

    val exportDbLauncher = rememberLauncherForActivityResult(
        contract = CreateDocumentWithInitialUriContract("*/*")
    ) { uri ->
        uri?.let {
            if (backupState.isEncryptionEnabled) {
                targetSafUri = it
                passwordPromptPurpose = "EXPORT_DB"
                showPasswordPromptDialog = true
            } else {
                viewModel.exportDatabaseToUri(it, password = null)
            }
        }
    }

    val restoreDbLauncher = rememberLauncherForActivityResult(
        contract = OpenDocumentWithInitialUriContract(
            arrayOf("*/*", "application/octet-stream", "application/x-sqlite3")
        )
    ) { uri ->
        uri?.let {
            pendingRestoreDbUri = it
            pendingRestoreDbFile = null
            showDbRestoreModeSheet = true
        }
    }

    val googleAuthLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            viewModel.handleGoogleDriveAuthorizationResult(result.data)
        }
    }

    AppScreenContainer(
        modifier = modifier.fillMaxSize(),
        isStandalone = true,
        topBar = {
            DrilldownTopBar(
                title = "Data Portability & Backup",
                onNavigateBack = onNavigateBack,
                actions = {
                    InfoIconButton(
                        topic = HelpTopic.ZERO_KNOWLEDGE_BACKUP,
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
            )
        },
        snackbarHostState = snackbarHostState
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            BackupRestoreTabContent(
                uiState = backupState,
                lastSyncedTimestamp = backupState.lastDriveSyncTimestamp,
                onQuickBackupClick = {
                    if (backupState.isEncryptionEnabled) {
                        passwordPromptPurpose = "QUICK_BACKUP"
                        showPasswordPromptDialog = true
                    } else {
                        viewModel.createQuickDatabaseBackup(password = null)
                    }
                },
                onExportDbClick = {
                    val timestamp =
                        SimpleDateFormat("yyyyMMdd_HHmm", Locale.getDefault()).format(Date())
                    val ext = if (backupState.isEncryptionEnabled) "enc" else "db"
                    val defaultName = "money_manager_db_$timestamp.$ext"
                    context.securityManager.suppressNextAutoLock()
                    exportDbLauncher.launch(
                        CreateDocumentInFolderRequest(
                            defaultName,
                            backupsInitialUri
                        )
                    )
                },
                onExportFyDbClick = {
                    val timestamp =
                        SimpleDateFormat("yyyyMMdd_HHmm", Locale.getDefault()).format(Date())
                    val fyLabelClean = backupState.fiscalYearLabel.replace(" ", "_")
                    val ext = if (backupState.isEncryptionEnabled) "enc" else "db"
                    val defaultName = "${fyLabelClean}_snapshot_$timestamp.$ext"
                    context.securityManager.suppressNextAutoLock()
                    exportDbLauncher.launch(
                        CreateDocumentInFolderRequest(
                            defaultName,
                            backupsInitialUri
                        )
                    )
                },
                onRestoreDbClick = {
                    context.securityManager.suppressNextAutoLock()
                    restoreDbLauncher.launch(backupsInitialUri)
                },
                onRestoreLocalClick = { backupItem ->
                    pendingRestoreDbFile = backupItem.file
                    pendingRestoreDbUri = null
                    showDbRestoreModeSheet = true
                },
                onShareLocalClick = { backupItem ->
                    val intent = viewModel.createShareIntent(backupItem.file)
                    context.securityManager.suppressNextAutoLock()
                    context.startActivity(Intent.createChooser(intent, "Share Database Backup"))
                },
                onDeleteLocalClick = { backupItem ->
                    targetDeleteFileName = backupItem.fileName
                    showDeleteConfirmDialog = true
                },
                onRefreshBackupsClick = {
                    viewModel.loadLocalBackups()
                },
                onEncryptionToggle = {
                    viewModel.setEncryptionEnabled(it)
                },
                onConnectGoogleDriveClick = {
                    viewModel.startGoogleDriveAuthorization(
                        onResolutionRequired = { pendingIntent ->
                            context.securityManager.suppressNextAutoLock()
                            googleAuthLauncher.launch(
                                IntentSenderRequest.Builder(pendingIntent.intentSender).build()
                            )
                        }
                    )
                },
                onDisconnectGoogleDriveClick = {
                    viewModel.disconnectGoogleDrive()
                },
                onBackupToGoogleDriveClick = {
                    if (backupState.isEncryptionEnabled) {
                        passwordPromptPurpose = "DRIVE_BACKUP"
                        showPasswordPromptDialog = true
                    } else {
                        viewModel.backupToGoogleDrive(password = null)
                    }
                },
                onRestoreGoogleDriveClick = { driveItem ->
                    pendingDriveBackupItem = driveItem
                    if (driveItem.isEncrypted) {
                        passwordPromptPurpose = "DRIVE_RESTORE"
                        showPasswordPromptDialog = true
                    } else {
                        pendingRestoreTitle = "Confirm Cloud Database Restore"
                        pendingRestoreMessage =
                            "Restoring '${driveItem.name}' from Google Drive will overwrite your current active database tables. Money Manager will restart to load the restored data. Continue?"
                        pendingRestoreAction = {
                            viewModel.restoreFromGoogleDrive(driveItem, password = null)
                            pendingDriveBackupItem = null
                        }
                        showRestoreConfirmDialog = true
                    }
                },
                onDeleteGoogleDriveClick = { driveItem ->
                    pendingDriveBackupItem = driveItem
                    pendingRestoreTitle = "Delete Cloud Backup"
                    pendingRestoreMessage =
                        "Permanently delete '${driveItem.name}' from Google Drive? This cannot be undone."
                    pendingRestoreAction = {
                        viewModel.deleteFromGoogleDrive(driveItem)
                        pendingDriveBackupItem = null
                    }
                    showRestoreConfirmDialog = true
                },
                onRefreshGoogleDriveClick = {
                    viewModel.refreshGoogleDriveBackups()
                },
                onAutoDriveBackupToggle = { enabled ->
                    viewModel.setAutoDriveBackupEnabled(enabled)
                },
                onChooseWorkspaceFolderClick = {
                    context.securityManager.suppressNextAutoLock()
                    workspaceFolderLauncher.launch(backupsInitialUri)
                },
                onToggleLocalAutoBackup = { enabled ->
                    viewModel.setLocalAutoBackupEnabled(enabled)
                },
                onBackupToUserFolderNowClick = {
                    if (backupState.isEncryptionEnabled) {
                        passwordPromptPurpose = "USER_FOLDER_BACKUP"
                        showPasswordPromptDialog = true
                    } else {
                        viewModel.backupToUserFolderNow(password = null)
                    }
                },
                onRefreshUserFolderBackupsClick = {
                    viewModel.refreshUserFolderBackups()
                },
                onRestoreUserFolderBackupClick = { item ->
                    pendingRestoreDbUri = item.uri
                    pendingRestoreDbFile = null
                    showDbRestoreModeSheet = true
                }
            )
        }
    }

    if (showDbRestoreModeSheet && (pendingRestoreDbUri != null || pendingRestoreDbFile != null)) {
        DbRestoreModeBottomSheet(
            onDismissRequest = { showDbRestoreModeSheet = false },
            onOptionSelected = { isMerge ->
                showDbRestoreModeSheet = false
                triggerDatabaseAction(isMerge, pendingRestoreDbUri, pendingRestoreDbFile)
            }
        )
    }

    if (showRestoreConfirmDialog) {
        RestoreConfirmationDialog(
            title = pendingRestoreTitle,
            message = pendingRestoreMessage,
            onConfirm = {
                showRestoreConfirmDialog = false
                pendingRestoreAction?.invoke()
            },
            onDismiss = {
                showRestoreConfirmDialog = false
                pendingRestoreAction = null
            }
        )
    }

    if (showDeleteConfirmDialog) {
        DeleteLocalBackupDialog(
            fileName = targetDeleteFileName,
            onConfirm = {
                showDeleteConfirmDialog = false
                viewModel.deleteLocalBackup(targetDeleteFileName)
            },
            onDismiss = { showDeleteConfirmDialog = false }
        )
    }

    if (showPasswordPromptDialog) {
        BackupPasswordDialog(
            purpose = passwordPromptPurpose,
            onDismiss = {
                showPasswordPromptDialog = false
                passwordPromptPurpose = null
                targetSafUri = null
                targetLocalBackupFile = null
                pendingDriveBackupItem = null
            },
            onConfirm = { password ->
                showPasswordPromptDialog = false
                when (passwordPromptPurpose) {
                    "QUICK_BACKUP" -> viewModel.createQuickDatabaseBackup(password)
                    "USER_FOLDER_BACKUP" -> viewModel.backupToUserFolderNow(password)
                    "EXPORT_DB" -> targetSafUri?.let {
                        viewModel.exportDatabaseToUri(
                            it,
                            password
                        )
                    }

                    "DRIVE_BACKUP" -> viewModel.backupToGoogleDrive(password)
                    "RESTORE_URI" -> targetSafUri?.let { uri ->
                        pendingRestoreTitle = "Confirm Encrypted Database Restore"
                        pendingRestoreMessage =
                            "Restoring this encrypted backup will overwrite your current active database tables. Money Manager will restart to load the restored data. Continue?"
                        pendingRestoreAction = {
                            viewModel.restoreDatabaseFromUri(uri, password)
                        }
                        showRestoreConfirmDialog = true
                    }

                    "MERGE_URI" -> targetSafUri?.let {
                        viewModel.mergeDatabaseFromUri(
                            it,
                            password
                        )
                    }

                    "RESTORE_LOCAL" -> targetLocalBackupFile?.let { file ->
                        pendingRestoreTitle = "Confirm Encrypted Database Restore"
                        pendingRestoreMessage =
                            "Restoring '${file.name}' will overwrite your current active database tables. Money Manager will restart to load the restored data. Continue?"
                        pendingRestoreAction = {
                            viewModel.restoreLocalBackup(file, password)
                        }
                        showRestoreConfirmDialog = true
                    }

                    "MERGE_LOCAL" -> targetLocalBackupFile?.let {
                        viewModel.mergeLocalBackup(
                            it,
                            password
                        )
                    }

                    "DRIVE_RESTORE" -> pendingDriveBackupItem?.let { driveItem ->
                        pendingRestoreTitle = "Confirm Cloud Database Restore"
                        pendingRestoreMessage =
                            "Restoring '${driveItem.name}' from Google Drive will overwrite your current active database tables. Money Manager will restart to load the restored data. Continue?"
                        pendingRestoreAction = {
                            viewModel.restoreFromGoogleDrive(driveItem, password)
                        }
                        showRestoreConfirmDialog = true
                    }
                }
                passwordPromptPurpose = null
                targetSafUri = null
                targetLocalBackupFile = null
                pendingDriveBackupItem = null
            }
        )
    }

    if (backupState.backupProgress.isProcessing || backupState.backupProgress.isSuccess || backupState.backupProgress.isError) {
        PortabilityProgressDialog(
            progress = backupState.backupProgress,
            onDismiss = { viewModel.clearBackupProgress() }
        )
    }

    if (isLoading) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
        }
    }
}
