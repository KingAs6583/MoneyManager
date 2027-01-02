package com.fidluc.moneymanager.feature.portability

import android.app.Activity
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
import androidx.compose.runtime.rememberCoroutineScope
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
import com.fidluc.moneymanager.core.ui.util.launchWithAutoLockSuppression
import com.fidluc.moneymanager.core.ui.util.shareExportedFile
import com.fidluc.moneymanager.core.ui.util.startChooserSafely
import com.fidluc.moneymanager.core.utils.DateUtils
import com.fidluc.moneymanager.feature.portability.components.BackupPasswordDialog
import com.fidluc.moneymanager.feature.portability.components.BackupPasswordPurpose
import com.fidluc.moneymanager.feature.portability.components.BackupRestoreTabContent
import com.fidluc.moneymanager.feature.portability.components.DbRestoreModeBottomSheet
import com.fidluc.moneymanager.feature.portability.components.DeleteLocalBackupDialog
import com.fidluc.moneymanager.feature.portability.components.PortabilityProgressDialog
import com.fidluc.moneymanager.feature.portability.components.RestoreConfirmationDialog
import kotlinx.coroutines.launch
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
    val coroutineScope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        viewModel.ensureLocalBackupsLoaded()
    }

    // Dialog & Interaction States for Quick Backup, DB Export/Restore
    var showPasswordPromptDialog by remember { mutableStateOf(false) }
    var passwordPromptPurpose by remember { mutableStateOf<BackupPasswordPurpose?>(null) }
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

    val showRestoreConfirmation: (title: String, message: String, onConfirm: () -> Unit) -> Unit =
        { title, message, onConfirm ->
            pendingRestoreTitle = title
            pendingRestoreMessage = message
            pendingRestoreAction = onConfirm
            showRestoreConfirmDialog = true
        }
    val confirmOverwriteMessage: (subject: String) -> String = { subject ->
        "Restoring $subject will overwrite your current active database tables. Money Manager will restart to load the restored data. Continue?"
    }

    LaunchedEffect(Unit) {
        viewModel.databaseActionEvent.collect { event ->
            val uri = event.uri
            val file = event.file
            if (event.isEncrypted) {
                if (showPasswordPromptDialog) {
                    coroutineScope.launch {
                        snackbarHostState.showSnackbar("Close the active password prompt before selecting another encrypted backup.")
                    }
                    return@collect
                }
                targetSafUri = uri
                targetLocalBackupFile = file
                passwordPromptPurpose = when {
                    uri != null && event.isMerge -> BackupPasswordPurpose.MERGE_URI
                    uri != null -> BackupPasswordPurpose.RESTORE_URI
                    event.isMerge -> BackupPasswordPurpose.MERGE_LOCAL
                    else -> BackupPasswordPurpose.RESTORE_LOCAL
                }
                showPasswordPromptDialog = true
            } else if (event.isMerge) {
                if (uri != null) viewModel.prepareMergeFromUri(uri, password = null)
                else file?.let { viewModel.prepareMergeFromLocalBackup(it, password = null) }
            } else {
                showRestoreConfirmation(
                    "Confirm Database Full Restore",
                    confirmOverwriteMessage("this database snapshot")
                ) {
                    if (uri != null) viewModel.restoreDatabaseFromUri(uri, password = null)
                    else file?.let { viewModel.restoreLocalBackup(it, password = null) }
                }
            }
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
    val isInspectingBackup by viewModel.isInspectingBackup.collectAsStateWithLifecycle()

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
                passwordPromptPurpose = BackupPasswordPurpose.EXPORT_DB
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
                onOpen = null,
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
                            passwordPromptPurpose = BackupPasswordPurpose.QUICK_BACKUP
                            showPasswordPromptDialog = true
                        } else {
                            viewModel.createQuickDatabaseBackup(password = null)
                        }
                    },
                    onExportDbClick = {
                        val timestamp = DateUtils.formatFileTimestamp()
                        val ext = if (backupSummaryState.isEncryptionEnabled) "enc" else "db"
                        val defaultName = "money_manager_db_$timestamp.$ext"
                        launchWithAutoLockSuppression(context) {
                            exportDbLauncher.launch(
                                CreateDocumentInFolderRequest(
                                    defaultName,
                                    backupsInitialUri
                                )
                            )
                        }
                    },
                    onExportFyDbClick = {
                        val timestamp = DateUtils.formatFileTimestamp()
                        val fyLabelClean = backupSummaryState.fiscalYearLabel.replace(" ", "_")
                        val ext = if (backupSummaryState.isEncryptionEnabled) "enc" else "db"
                        val defaultName = "${fyLabelClean}_snapshot_$timestamp.$ext"
                        launchWithAutoLockSuppression(context) {
                            exportDbLauncher.launch(
                                CreateDocumentInFolderRequest(
                                    defaultName,
                                    backupsInitialUri
                                )
                            )
                        }
                    },
                    onRestoreDbClick = {
                        if (isInspectingBackup) return@BackupRestoreTabContent
                        launchWithAutoLockSuppression(context) {
                            restoreDbLauncher.launch(backupsInitialUri)
                        }
                    },
                    onRestoreLocalClick = { backupItem ->
                        if (isInspectingBackup) return@BackupRestoreTabContent
                        pendingRestoreDbFile = backupItem.file
                        pendingRestoreDbUri = null
                        showDbRestoreModeSheet = true
                    },
                    onShareLocalClick = { backupItem ->
                        val intent = viewModel.createShareIntent(backupItem.file)
                        startChooserSafely(
                            context = context,
                            intent = intent,
                            title = "Share Database Backup",
                            suppressAutoLock = true
                        )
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
                                launchWithAutoLockSuppression(context) {
                                    googleAuthLauncher.launch(
                                        IntentSenderRequest.Builder(pendingIntent.intentSender)
                                            .build()
                                    )
                                }
                            }
                        )
                    },
                    onDisconnectGoogleDriveClick = {
                        viewModel.disconnectGoogleDrive()
                    },
                    onBackupToGoogleDriveClick = {
                        if (backupSummaryState.isEncryptionEnabled) {
                            passwordPromptPurpose = BackupPasswordPurpose.DRIVE_BACKUP
                            showPasswordPromptDialog = true
                        } else {
                            viewModel.backupToGoogleDrive(password = null)
                        }
                    },
                    onRestoreGoogleDriveClick = { driveItem ->
                        pendingDriveBackupItem = driveItem
                        if (driveItem.isEncrypted) {
                            passwordPromptPurpose = BackupPasswordPurpose.DRIVE_RESTORE
                            showPasswordPromptDialog = true
                        } else {
                            showRestoreConfirmation(
                                "Confirm Cloud Database Restore",
                                confirmOverwriteMessage("'${driveItem.name}' from Google Drive")
                            ) {
                                viewModel.restoreFromGoogleDrive(driveItem, password = null)
                                pendingDriveBackupItem = null
                            }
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
                        launchWithAutoLockSuppression(context) {
                            workspaceFolderLauncher.launch(backupsInitialUri)
                        }
                    },
                    onToggleLocalAutoBackup = { enabled ->
                        viewModel.setLocalAutoBackupEnabled(enabled)
                    },
                    onBackupToUserFolderNowClick = {
                        if (backupSummaryState.isEncryptionEnabled) {
                            passwordPromptPurpose = BackupPasswordPurpose.USER_FOLDER_BACKUP
                            showPasswordPromptDialog = true
                        } else {
                            viewModel.backupToUserFolderNow(password = null)
                        }
                    },
                    onRefreshUserFolderBackupsClick = {
                        viewModel.refreshUserFolderBackups()
                    },
                    onRestoreUserFolderBackupClick = { item ->
                        if (isInspectingBackup) return@BackupRestoreTabContent
                        pendingRestoreDbUri = item.uri
                        pendingRestoreDbFile = null
                        showDbRestoreModeSheet = true
                    }
                )
            }
        }
    }

    if (showDbRestoreModeSheet && !isInspectingBackup && (pendingRestoreDbUri != null || pendingRestoreDbFile != null)) {
        DbRestoreModeBottomSheet(
            onDismissRequest = { showDbRestoreModeSheet = false },
            onOptionSelected = { isMerge ->
                if (isInspectingBackup) return@DbRestoreModeBottomSheet
                showDbRestoreModeSheet = false
                viewModel.requestDatabaseAction(isMerge, pendingRestoreDbUri, pendingRestoreDbFile)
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
                    BackupPasswordPurpose.QUICK_BACKUP -> viewModel.createQuickDatabaseBackup(
                        password
                    )

                    BackupPasswordPurpose.USER_FOLDER_BACKUP -> viewModel.backupToUserFolderNow(
                        password
                    )

                    BackupPasswordPurpose.EXPORT_DB -> targetSafUri?.let {
                        viewModel.exportDatabaseToUri(
                            it,
                            password
                        )
                    }

                    BackupPasswordPurpose.DRIVE_BACKUP -> viewModel.backupToGoogleDrive(password)
                    BackupPasswordPurpose.RESTORE_URI -> targetSafUri?.let { uri ->
                        showRestoreConfirmation(
                            "Confirm Encrypted Database Restore",
                            confirmOverwriteMessage("this encrypted backup")
                        ) {
                            viewModel.restoreDatabaseFromUri(uri, password)
                        }
                    }

                    BackupPasswordPurpose.MERGE_URI -> targetSafUri?.let {
                        viewModel.prepareMergeFromUri(
                            it,
                            password
                        )
                    }

                    BackupPasswordPurpose.RESTORE_LOCAL -> targetLocalBackupFile?.let { file ->
                        showRestoreConfirmation(
                            "Confirm Encrypted Database Restore",
                            confirmOverwriteMessage("'${file.name}'")
                        ) {
                            viewModel.restoreLocalBackup(file, password)
                        }
                    }

                    BackupPasswordPurpose.MERGE_LOCAL -> targetLocalBackupFile?.let {
                        viewModel.prepareMergeFromLocalBackup(
                            it,
                            password
                        )
                    }

                    BackupPasswordPurpose.DRIVE_RESTORE -> pendingDriveBackupItem?.let { driveItem ->
                        showRestoreConfirmation(
                            "Confirm Cloud Database Restore",
                            confirmOverwriteMessage("'${driveItem.name}' from Google Drive")
                        ) {
                            viewModel.restoreFromGoogleDrive(driveItem, password)
                        }
                    }

                    null -> Unit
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
    val hasRenameCollisions = preview.accountRenameCollisions.isNotEmpty()
    val hasBlockedConflicts = hasBlockedAssets || hasRenameCollisions
    val hasChanges = !hasBlockedConflicts && (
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
                if (preview.accountRenameCollisions.isNotEmpty()) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Account rename collision(s): ${
                                preview.accountRenameCollisions.joinToString(
                                    ", "
                                )
                            }. Resolve duplicate names before merging.",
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
                        hasRenameCollisions -> "Blocked (Resolve Conflicts)"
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
