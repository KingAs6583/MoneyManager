package com.fidluc.moneymanager.feature.portability

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fidluc.moneymanager.core.cloud.model.DriveBackupMetadata
import com.fidluc.moneymanager.core.data.portability.BackupVersionRelation
import com.fidluc.moneymanager.core.data.portability.CreateDocumentInFolderRequest
import com.fidluc.moneymanager.core.data.portability.CreateDocumentWithInitialUriContract
import com.fidluc.moneymanager.core.data.portability.DatabaseBackupEngine
import com.fidluc.moneymanager.core.data.portability.DatabaseMergePreview
import com.fidluc.moneymanager.core.data.portability.OpenDocumentWithInitialUriContract
import com.fidluc.moneymanager.core.data.portability.OpenFolderWithHintContract
import com.fidluc.moneymanager.core.security.securityManager
import com.fidluc.moneymanager.core.ui.components.AppScreenContainer
import com.fidluc.moneymanager.core.ui.components.DrilldownTopBar
import com.fidluc.moneymanager.core.ui.components.LastExportedFileBanner
import com.fidluc.moneymanager.core.ui.components.MoneyManagerAlertDialog
import com.fidluc.moneymanager.core.ui.help.HelpTopic
import com.fidluc.moneymanager.core.ui.help.InfoIconButton
import com.fidluc.moneymanager.core.ui.privacy.LocalDateFormat
import com.fidluc.moneymanager.core.ui.util.shareExportedFile
import com.fidluc.moneymanager.core.utils.DateUtils
import com.fidluc.moneymanager.feature.portability.components.BackupPasswordDialog
import com.fidluc.moneymanager.feature.portability.components.BackupRestoreTabContent
import com.fidluc.moneymanager.feature.portability.components.DbRestoreModeBottomSheet
import com.fidluc.moneymanager.feature.portability.components.DeleteLocalBackupDialog
import com.fidluc.moneymanager.feature.portability.components.PortabilityProgressDialog
import com.fidluc.moneymanager.feature.portability.components.RestoreConfirmationDialog
import java.io.File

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
    val backupSummaryState by viewModel.backupSummaryState.collectAsStateWithLifecycle()
    val backupProgress by viewModel.backupProgressState.collectAsStateWithLifecycle()
    val pendingMergePreview by viewModel.pendingMergePreview.collectAsStateWithLifecycle()
    val lastExportedFile by viewModel.lastExportedFile.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(Unit) {
        viewModel.ensureLocalBackupsLoaded()
    }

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
        } else if (isMerge) {
            if (uri != null) viewModel.prepareMergeFromUri(uri, password = null)
            else file?.let { viewModel.prepareMergeFromLocalBackup(it, password = null) }
        } else {
            pendingRestoreTitle = "Confirm Database Full Restore"
            pendingRestoreMessage =
                "Restoring this database snapshot will overwrite your current active database tables. Money Manager will automatically restart to load the restored data. Are you sure you want to proceed?"
            pendingRestoreAction = {
                if (uri != null) viewModel.restoreDatabaseFromUri(uri, password = null)
                else file?.let { viewModel.restoreLocalBackup(it, password = null) }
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

    LaunchedEffect(Unit) {
        viewModel.userMessage.collect { msg ->
            snackbarHostState.showSnackbar(msg)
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
        context.securityManager.clearAutoLockSuppression()
        uri?.let { viewModel.onUserWorkspaceFolderSelected(it) }
    }

    val exportDbLauncher = rememberLauncherForActivityResult(
        contract = CreateDocumentWithInitialUriContract("*/*")
    ) { uri ->
        context.securityManager.clearAutoLockSuppression()
        uri?.let {
            if (backupSummaryState.isEncryptionEnabled) {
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
        context.securityManager.clearAutoLockSuppression()
        uri?.let {
            pendingRestoreDbUri = it
            pendingRestoreDbFile = null
            showDbRestoreModeSheet = true
        }
    }

    val googleAuthLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        context.securityManager.clearAutoLockSuppression()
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
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            LastExportedFileBanner(
                exportedFile = lastExportedFile,
                onOpen = {},
                onShare = { file ->
                    shareExportedFile(context, file.uri, file.mimeType, "Share ${file.fileName}")
                },
                onDismiss = viewModel::clearLastExportedFile,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
            )

            Box(modifier = Modifier.weight(1f)) {
                BackupRestoreTabContent(
                    summaryState = backupSummaryState,
                    driveStateFlow = viewModel.driveBackupState,
                    userFolderStateFlow = viewModel.userFolderBackupState,
                    onQuickBackupClick = {
                        if (backupSummaryState.isEncryptionEnabled) {
                            passwordPromptPurpose = "QUICK_BACKUP"
                            showPasswordPromptDialog = true
                        } else {
                            viewModel.createQuickDatabaseBackup(password = null)
                        }
                    },
                    onExportDbClick = {
                        val timestamp =
                            DateUtils.formatDate(System.currentTimeMillis(), "yyyyMMdd_HHmm")
                        val ext = if (backupSummaryState.isEncryptionEnabled) "enc" else "db"
                        val defaultName = "money_manager_db_$timestamp.$ext"
                        context.securityManager.suppressNextAutoLock()
                        try {
                            exportDbLauncher.launch(
                                CreateDocumentInFolderRequest(
                                    defaultName,
                                    backupsInitialUri
                                )
                            )
                        } catch (_: ActivityNotFoundException) {
                            context.securityManager.clearAutoLockSuppression()
                        }
                    },
                    onExportFyDbClick = {
                        val timestamp =
                            DateUtils.formatDate(System.currentTimeMillis(), "yyyyMMdd_HHmm")
                        val fyLabelClean = backupSummaryState.fiscalYearLabel.replace(" ", "_")
                        val ext = if (backupSummaryState.isEncryptionEnabled) "enc" else "db"
                        val defaultName = "${fyLabelClean}_snapshot_$timestamp.$ext"
                        context.securityManager.suppressNextAutoLock()
                        try {
                            exportDbLauncher.launch(
                                CreateDocumentInFolderRequest(
                                    defaultName,
                                    backupsInitialUri
                                )
                            )
                        } catch (_: ActivityNotFoundException) {
                            context.securityManager.clearAutoLockSuppression()
                        }
                    },
                    onRestoreDbClick = {
                        context.securityManager.suppressNextAutoLock()
                        try {
                            restoreDbLauncher.launch(backupsInitialUri)
                        } catch (_: ActivityNotFoundException) {
                            context.securityManager.clearAutoLockSuppression()
                        }
                    },
                    onRestoreLocalClick = { backupItem ->
                        pendingRestoreDbFile = backupItem.file
                        pendingRestoreDbUri = null
                        showDbRestoreModeSheet = true
                    },
                    onShareLocalClick = { backupItem ->
                        val intent = viewModel.createShareIntent(backupItem.file)
                        context.securityManager.suppressNextAutoLock()
                        try {
                            context.startActivity(
                                Intent.createChooser(
                                    intent,
                                    "Share Database Backup"
                                )
                            )
                        } catch (_: ActivityNotFoundException) {
                            context.securityManager.clearAutoLockSuppression()
                        }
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
                                try {
                                    googleAuthLauncher.launch(
                                        IntentSenderRequest.Builder(pendingIntent.intentSender)
                                            .build()
                                    )
                                } catch (_: ActivityNotFoundException) {
                                    context.securityManager.clearAutoLockSuppression()
                                }
                            }
                        )
                    },
                    onDisconnectGoogleDriveClick = {
                        viewModel.disconnectGoogleDrive()
                    },
                    onBackupToGoogleDriveClick = {
                        if (backupSummaryState.isEncryptionEnabled) {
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
                        try {
                            workspaceFolderLauncher.launch(backupsInitialUri)
                        } catch (_: ActivityNotFoundException) {
                            context.securityManager.clearAutoLockSuppression()
                        }
                    },
                    onToggleLocalAutoBackup = { enabled ->
                        viewModel.setLocalAutoBackupEnabled(enabled)
                    },
                    onBackupToUserFolderNowClick = {
                        if (backupSummaryState.isEncryptionEnabled) {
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
                        viewModel.prepareMergeFromUri(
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
                        viewModel.prepareMergeFromLocalBackup(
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

    pendingMergePreview?.let { preview ->
        MergeComparePreviewDialog(
            preview = preview,
            onConfirmMerge = { viewModel.confirmPendingMerge() },
            onDismiss = { viewModel.cancelPendingMerge() }
        )
    }

    if (backupProgress.isProcessing || backupProgress.isSuccess || backupProgress.isError) {
        PortabilityProgressDialog(
            progress = backupProgress,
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

@Composable
private fun MergeComparePreviewDialog(
    preview: DatabaseMergePreview,
    onConfirmMerge: () -> Unit,
    onDismiss: () -> Unit
) {
    val dateFormatPattern = LocalDateFormat.current
    val dateLabel = remember(preview.backupExportedAt, dateFormatPattern) {
        DateUtils.formatDateWithTime(preview.backupExportedAt, dateFormatPattern, "HH:mm")
    }
    val relationBanner: Pair<String, Boolean>? = when (preview.versionRelation) {
        BackupVersionRelation.SAME_SNAPSHOT ->
            "Same snapshot version (v${preview.backupExportVersion}). Everything appears up to date." to false

        BackupVersionRelation.OLDER_BACKUP ->
            "Older backup (v${preview.backupExportVersion} vs live v${preview.liveExportVersion}). Newer live edits will NOT be overwritten." to true

        BackupVersionRelation.DIFFERENT_DEVICE ->
            "Backup from another device (v${preview.backupExportVersion}). Accounts match by name & type." to false

        BackupVersionRelation.LEGACY_UNVERSIONED ->
            "Legacy unversioned backup. Only missing items and newer timestamps will merge." to false

        BackupVersionRelation.NEWER_BACKUP -> null
    }
    val hasBlockedAssets = preview.blockingLinkedAssetCount > 0
    val hasChanges = !hasBlockedAssets && (
            preview.newAccountsCount > 0 ||
                    preview.updatedAccountsCount > 0 ||
                    preview.newTransactionsCount > 0 ||
                    preview.updatedTransactionsCount > 0
            )

    MoneyManagerAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Compare & Merge Preview") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Backup v${preview.backupExportVersion} • Live v${preview.liveExportVersion}\nExported: $dateLabel",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                relationBanner?.let { (msg, isWarning) ->
                    Surface(
                        color = if (isWarning) MaterialTheme.colorScheme.errorContainer
                        else MaterialTheme.colorScheme.secondaryContainer,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isWarning) MaterialTheme.colorScheme.onErrorContainer
                            else MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
                if (hasBlockedAssets) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "${preview.blockingLinkedAssetCount} modified linked-asset journal(s) cannot be merged safely. Use Full Restore instead.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
                HorizontalDivider()
                PreviewCountRow("New accounts", preview.newAccountsCount)
                PreviewCountRow("Updated / renamed accounts", preview.updatedAccountsCount)
                PreviewCountRow("New transactions", preview.newTransactionsCount)
                PreviewCountRow("Updated transactions", preview.updatedTransactionsCount)
                PreviewCountRow("Duplicates skipped", preview.duplicateTransactionsCount)
            }
        },
        confirmButton = {
            Button(onClick = onConfirmMerge, enabled = hasChanges) {
                Text(
                    when {
                        hasBlockedAssets -> "Blocked (Use Restore)"
                        hasChanges -> "Merge Changes"
                        else -> "Nothing to Merge"
                    }
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
private fun PreviewCountRow(label: String, count: Int) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(text = label, style = MaterialTheme.typography.bodyMedium)
        Text(
            text = count.toString(),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold
        )
    }
}
