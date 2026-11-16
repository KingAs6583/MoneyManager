package com.fidluc.moneymanager.feature.portability

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fidluc.moneymanager.core.data.portability.DatabaseBackupEngine
import com.fidluc.moneymanager.core.ui.components.DrilldownTopBar
import com.fidluc.moneymanager.feature.portability.components.BackupPasswordDialog
import com.fidluc.moneymanager.feature.portability.components.BackupRestoreTabContent
import com.fidluc.moneymanager.feature.portability.components.DbRestoreModeBottomSheet
import com.fidluc.moneymanager.feature.portability.components.DeleteLocalBackupDialog
import com.fidluc.moneymanager.feature.portability.components.JsonRestoreModeBottomSheet
import com.fidluc.moneymanager.feature.portability.components.PortabilityProgressDialog
import com.fidluc.moneymanager.feature.portability.components.ReportsExportTabContent
import com.fidluc.moneymanager.feature.portability.components.RestoreConfirmationDialog
import com.fidluc.moneymanager.feature.portability.components.StatementImportWizardTabContent
import com.fidluc.moneymanager.ui.theme.financialColors
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Data Portability Hub Screen:
 * Orchestrates offline reports export, encrypted SQLite backups, and statement ingestion wizard.
 * Decomposed into modular components to avoid Compose nesting overhead.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DataPortabilityScreen(
    modifier: Modifier = Modifier,
    viewModel: DataPortabilityViewModel,
    onNavigateBack: () -> Unit
) {
    var selectedTab by rememberSaveable { mutableStateOf(PortabilityTab.REPORTS) }
    val isLoading by viewModel.isLoading.collectAsStateWithLifecycle()
    val userMessage by viewModel.userMessage.collectAsStateWithLifecycle()
    val backupState by viewModel.backupUiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val finColors = MaterialTheme.financialColors
    val snackbarHostState = remember { SnackbarHostState() }

    var pendingRestoreUri by remember { mutableStateOf<Uri?>(null) }
    var showRestoreModeSheet by remember { mutableStateOf(false) }
    var statementFileUri by remember { mutableStateOf<Uri?>(null) }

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

    val triggerDatabaseAction: (Boolean, Uri?, File?) -> Unit = { isMerge, uri, file ->
        val isEncrypted = if (uri != null) {
            try {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    DatabaseBackupEngine.isStreamEncrypted(stream)
                } ?: false
            } catch (_: Exception) {
                uri.path?.endsWith(".enc", ignoreCase = true) == true
            }
        } else if (file != null) {
            file.extension.equals("enc", ignoreCase = true) ||
                    DatabaseBackupEngine.isEncryptedArchive(file)
        } else false

        if (isEncrypted) {
            targetSafUri = uri
            targetLocalBackupFile = file
            passwordPromptPurpose = when {
                uri != null && isMerge -> "MERGE_URI"
                uri != null -> "RESTORE_URI"
                file != null && isMerge -> "MERGE_LOCAL"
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
                    if (uri != null) viewModel.mergeDatabaseFromUri(context, uri, password = null)
                    else if (file != null) viewModel.mergeLocalBackup(
                        context,
                        file,
                        password = null
                    )
                } else {
                    if (uri != null) viewModel.restoreDatabaseFromUri(context, uri, password = null)
                    else if (file != null) viewModel.restoreLocalBackup(
                        context,
                        file,
                        password = null
                    )
                }
            }
            showRestoreConfirmDialog = true
        }
    }

    LaunchedEffect(userMessage) {
        userMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearUserMessage()
        }
    }

    LaunchedEffect(selectedTab) {
        if (selectedTab == PortabilityTab.BACKUP) {
            viewModel.loadLocalBackups(context)
        }
    }

    // SAF Activity Result Launchers
    val exportReportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        uri?.let { viewModel.exportReportToUri(context, it) }
    }

    val exportBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        uri?.let { viewModel.exportBackupToUri(context, it) }
    }

    val restoreBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let {
            pendingRestoreUri = it
            showRestoreModeSheet = true
        }
    }

    val exportDbLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("*/*")
    ) { uri ->
        uri?.let {
            if (backupState.isEncryptionEnabled) {
                targetSafUri = it
                passwordPromptPurpose = "EXPORT_DB"
                showPasswordPromptDialog = true
            } else {
                viewModel.exportDatabaseToUri(context, it, password = null)
            }
        }
    }

    val restoreDbLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let { selectedUri ->
            pendingRestoreDbUri = selectedUri
            pendingRestoreDbFile = null
            showDbRestoreModeSheet = true
        }
    }

    val statementFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let {
            statementFileUri = it
            viewModel.onStatementFileSelected(context, it)
        }
    }

    Scaffold(
        topBar = {
            DrilldownTopBar(
                title = "Data Portability Hub",
                subtitle = "Offline reports, full backup & statement ingestion",
                onNavigateBack = onNavigateBack
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = MaterialTheme.colorScheme.background,
        modifier = modifier.fillMaxSize()
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // Segmented Tab Row
            SecondaryTabRow(
                selectedTabIndex = selectedTab.ordinal,
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = finColors.income
            ) {
                PortabilityTab.entries.forEach { tab ->
                    Tab(
                        selected = selectedTab == tab,
                        onClick = { selectedTab = tab },
                        text = {
                            Text(
                                text = tab.title,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (selectedTab == tab) FontWeight.Bold else FontWeight.Normal
                            )
                        }
                    )
                }
            }

            if (isLoading) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = finColors.income)
                }
            } else {
                when (selectedTab) {
                    PortabilityTab.REPORTS -> {
                        val reportsState by viewModel.reportsUiState.collectAsStateWithLifecycle()
                        ReportsExportTabContent(
                            uiState = reportsState,
                            onReportTypeChange = { viewModel.setReportType(it) },
                            onDatePresetChange = { viewModel.setDatePreset(it) },
                            computeDateRange = { viewModel.computeDateRange() },
                            onExportClick = {
                                val timestamp =
                                    SimpleDateFormat("yyyyMMdd_HHmm", Locale.getDefault()).format(
                                        Date()
                                    )
                                val defaultName =
                                    "${reportsState.selectedReportType.filenamePrefix}_$timestamp.csv"
                                exportReportLauncher.launch(defaultName)
                            }
                        )
                    }

                    PortabilityTab.BACKUP -> {
                        BackupRestoreTabContent(
                            uiState = backupState,
                            onQuickBackupClick = {
                                if (backupState.isEncryptionEnabled) {
                                    passwordPromptPurpose = "QUICK_BACKUP"
                                    showPasswordPromptDialog = true
                                } else {
                                    viewModel.createQuickDatabaseBackup(context, password = null)
                                }
                            },
                            onExportDbClick = {
                                val timestamp =
                                    SimpleDateFormat("yyyyMMdd_HHmm", Locale.getDefault()).format(
                                        Date()
                                    )
                                val ext = if (backupState.isEncryptionEnabled) "db.enc" else "db"
                                exportDbLauncher.launch("MoneyManager_Backup_$timestamp.$ext")
                            },
                            onExportFyDbClick = {
                                val fyClean =
                                    backupState.fiscalYearLabel.ifBlank { "FY" }.replace(" ", "_")
                                val ext = if (backupState.isEncryptionEnabled) "db.enc" else "db"
                                exportDbLauncher.launch("MoneyManager_${fyClean}_Archive.$ext")
                            },
                            onRestoreDbClick = {
                                restoreDbLauncher.launch(arrayOf("*/*"))
                            },
                            onRestoreLocalClick = { backupItem ->
                                pendingRestoreDbFile = backupItem.file
                                pendingRestoreDbUri = null
                                showDbRestoreModeSheet = true
                            },
                            onShareLocalClick = { backupItem ->
                                viewModel.shareBackup(context, backupItem.file)
                            },
                            onDeleteLocalClick = { backupItem ->
                                targetDeleteFileName = backupItem.fileName
                                showDeleteConfirmDialog = true
                            },
                            onRefreshBackupsClick = {
                                viewModel.loadLocalBackups(context)
                            },
                            onEncryptionToggle = {
                                viewModel.setEncryptionEnabled(it)
                            },
                            onExportLegacyJsonClick = {
                                val timestamp =
                                    SimpleDateFormat("yyyyMMdd_HHmm", Locale.getDefault()).format(
                                        Date()
                                    )
                                val defaultName = "money_manager_backup_$timestamp.json"
                                exportBackupLauncher.launch(defaultName)
                            },
                            onRestoreLegacyJsonClick = {
                                restoreBackupLauncher.launch(arrayOf("application/json", "*/*"))
                            }
                        )
                    }

                    PortabilityTab.IMPORT -> {
                        val importState by viewModel.importUiState.collectAsStateWithLifecycle()
                        StatementImportWizardTabContent(
                            uiState = importState,
                            onSelectFileClick = {
                                statementFileLauncher.launch(
                                    arrayOf(
                                        "text/comma-separated-values",
                                        "text/csv",
                                        "*/*"
                                    )
                                )
                            },
                            onTargetAccountChange = { viewModel.setSelectedTargetAccount(it) },
                            onFallbackCategoryChange = { viewModel.setSelectedFallbackCategory(it) },
                            onMappingChange = { viewModel.updateColumnMapping(it) },
                            onGeneratePreview = {
                                statementFileUri?.let {
                                    viewModel.generateImportPreview(context, it)
                                }
                            },
                            onCommitImport = { viewModel.commitImportedTransactions() },
                            onCancelWizard = { viewModel.setImportStep(1) }
                        )
                    }
                }
            }
        }
    }

    // Modal Bottom Sheets
    if (showRestoreModeSheet && pendingRestoreUri != null) {
        JsonRestoreModeBottomSheet(
            onDismissRequest = { showRestoreModeSheet = false },
            onModeSelected = { mode ->
                showRestoreModeSheet = false
                pendingRestoreUri?.let {
                    viewModel.restoreBackupFromUri(context, it, mode)
                }
            }
        )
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

    // Dialogs
    if (showRestoreConfirmDialog) {
        RestoreConfirmationDialog(
            title = pendingRestoreTitle,
            message = pendingRestoreMessage,
            onConfirm = {
                showRestoreConfirmDialog = false
                pendingRestoreAction?.invoke()
            },
            onDismiss = { showRestoreConfirmDialog = false }
        )
    }

    if (showPasswordPromptDialog) {
        BackupPasswordDialog(
            purpose = passwordPromptPurpose,
            onConfirm = { pass ->
                showPasswordPromptDialog = false
                when (passwordPromptPurpose) {
                    "QUICK_BACKUP" -> viewModel.createQuickDatabaseBackup(context, password = pass)
                    "EXPORT_DB" -> targetSafUri?.let {
                        viewModel.exportDatabaseToUri(
                            context,
                            it,
                            password = pass
                        )
                    }

                    "RESTORE_URI" -> targetSafUri?.let {
                        viewModel.restoreDatabaseFromUri(
                            context,
                            it,
                            password = pass
                        )
                    }

                    "RESTORE_LOCAL" -> targetLocalBackupFile?.let {
                        viewModel.restoreLocalBackup(
                            context,
                            it,
                            password = pass
                        )
                    }

                    "MERGE_URI" -> targetSafUri?.let {
                        viewModel.mergeDatabaseFromUri(
                            context,
                            it,
                            password = pass
                        )
                    }

                    "MERGE_LOCAL" -> targetLocalBackupFile?.let {
                        viewModel.mergeLocalBackup(
                            context,
                            it,
                            password = pass
                        )
                    }
                }
            },
            onDismiss = { showPasswordPromptDialog = false }
        )
    }

    if (showDeleteConfirmDialog) {
        DeleteLocalBackupDialog(
            fileName = targetDeleteFileName,
            onConfirm = {
                showDeleteConfirmDialog = false
                viewModel.deleteLocalBackup(context, targetDeleteFileName)
            },
            onDismiss = { showDeleteConfirmDialog = false }
        )
    }

    val progress = backupState.backupProgress
    if (progress.isProcessing || progress.isSuccess || progress.isError) {
        PortabilityProgressDialog(
            progress = progress,
            onDismiss = { viewModel.clearBackupProgress() }
        )
    }
}
