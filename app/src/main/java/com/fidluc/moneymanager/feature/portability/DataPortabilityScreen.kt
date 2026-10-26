package com.fidluc.moneymanager.feature.portability

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fidluc.moneymanager.core.data.portability.DatePreset
import com.fidluc.moneymanager.core.data.portability.ReportType
import com.fidluc.moneymanager.core.data.portability.RestoreMode
import com.fidluc.moneymanager.core.data.portability.StatementColumnMapping
import com.fidluc.moneymanager.core.ui.icons.Backup
import com.fidluc.moneymanager.core.ui.icons.FileDownload
import com.fidluc.moneymanager.core.ui.icons.FileUpload
import com.fidluc.moneymanager.core.ui.icons.ReceiptLong
import com.fidluc.moneymanager.core.ui.icons.Restore
import com.fidluc.moneymanager.core.ui.icons.Storage
import com.fidluc.moneymanager.ui.theme.financialColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DataPortabilityScreen(
    viewModel: DataPortabilityViewModel,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val activeTab by viewModel.activeTab.collectAsStateWithLifecycle()
    val isLoading by viewModel.isLoading.collectAsStateWithLifecycle()
    val userMessage by viewModel.userMessage.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val finColors = MaterialTheme.financialColors
    val snackbarHostState = remember { SnackbarHostState() }

    var pendingRestoreUri by remember { mutableStateOf<Uri?>(null) }
    var showRestoreModeSheet by remember { mutableStateOf(false) }
    var statementFileUri by remember { mutableStateOf<Uri?>(null) }

    LaunchedEffect(userMessage) {
        userMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearUserMessage()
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
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "Data Portability Hub",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Offline reports, full backup & statement ingestion",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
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
                selectedTabIndex = activeTab.ordinal,
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = finColors.income
            ) {
                PortabilityTab.entries.forEach { tab ->
                    Tab(
                        selected = activeTab == tab,
                        onClick = { viewModel.setActiveTab(tab) },
                        text = {
                            Text(
                                text = tab.title,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (activeTab == tab) FontWeight.Bold else FontWeight.Normal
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
                when (activeTab) {
                    PortabilityTab.REPORTS -> {
                        val reportsState by viewModel.reportsUiState.collectAsStateWithLifecycle()
                        ReportsExportTab(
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
                        val backupState by viewModel.backupUiState.collectAsStateWithLifecycle()
                        BackupRestoreTab(
                            uiState = backupState,
                            onExportBackupClick = {
                                val timestamp =
                                    SimpleDateFormat("yyyyMMdd_HHmm", Locale.getDefault()).format(
                                        Date()
                                    )
                                val defaultName = "money_manager_backup_$timestamp.json"
                                exportBackupLauncher.launch(defaultName)
                            },
                            onRestoreBackupClick = {
                                restoreBackupLauncher.launch(arrayOf("application/json", "*/*"))
                            }
                        )
                    }

                    PortabilityTab.IMPORT -> {
                        val importState by viewModel.importUiState.collectAsStateWithLifecycle()
                        StatementIngestionTab(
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
                                    viewModel.generateImportPreview(
                                        context,
                                        it
                                    )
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

    // Restore Mode Selection Bottom Sheet
    if (showRestoreModeSheet && pendingRestoreUri != null) {
        ModalBottomSheet(
            onDismissRequest = { showRestoreModeSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Text(
                    text = "Select Database Restore Mode",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )

                // Mode 1: Full Restore
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            showRestoreModeSheet = false
                            pendingRestoreUri?.let {
                                viewModel.restoreBackupFromUri(
                                    context,
                                    it,
                                    RestoreMode.FULL_RESTORE
                                )
                            }
                        },
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, finColors.rose.copy(alpha = 0.4f))
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Warning, contentDescription = null, tint = finColors.rose, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(text = "Full Restore (Replace Database)", fontWeight = FontWeight.Bold, color = finColors.rose)
                        }
                        Text(
                            text = "Replaces existing database with backup snapshot. An automatic rollback safety copy is created before wiping.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Mode 2: Merge / Append
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            showRestoreModeSheet = false
                            pendingRestoreUri?.let {
                                viewModel.restoreBackupFromUri(
                                    context,
                                    it,
                                    RestoreMode.MERGE_APPEND
                                )
                            }
                        },
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, finColors.income.copy(alpha = 0.4f))
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Check, contentDescription = null, tint = finColors.income, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(text = "Merge & Append Records", fontWeight = FontWeight.Bold, color = finColors.income)
                        }
                        Text(
                            text = "Preserves current database records and appends missing transactions. Existing identical entries are automatically skipped.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

// -------------------------------------------------------------
// TAB 1: REPORTS EXPORT
// -------------------------------------------------------------
@Composable
private fun ReportsExportTab(
    uiState: PortabilityReportsUiState,
    onReportTypeChange: (ReportType) -> Unit,
    onDatePresetChange: (DatePreset) -> Unit,
    computeDateRange: () -> Pair<Long, Long>,
    onExportClick: () -> Unit
) {
    val finColors = MaterialTheme.financialColors
    val (startTs, endTs) = computeDateRange()
    val sdf = remember { SimpleDateFormat("dd MMM yyyy", Locale.getDefault()) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Section: Report Type
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Select Financial Report Type",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )

                ReportType.entries.forEach { type ->
                    val isSelected = uiState.selectedReportType == type
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (isSelected) finColors.income.copy(alpha = 0.12f) else Color.Transparent)
                            .border(
                                width = 1.dp,
                                color = if (isSelected) finColors.income else MaterialTheme.colorScheme.outline.copy(
                                    alpha = 0.2f
                                ),
                                shape = RoundedCornerShape(10.dp)
                            )
                            .clickable { onReportTypeChange(type) }
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ReceiptLong,
                            contentDescription = null,
                            tint = if (isSelected) finColors.income else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = type.displayName,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                                color = if (isSelected) finColors.income else MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = when (type) {
                                    ReportType.PNL -> "Operating Revenues vs Outflows & Net Surplus"
                                    ReportType.BALANCE_SHEET -> "Real Assets vs Liabilities & Real Net Worth"
                                    ReportType.LEDGER_LOG -> "Audit Trail with Debit/Credit legs & Notes"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        // Section: Date Preset Selector
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Time-Scoping Range",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "FY: ${uiState.fiscalYearStartMonth}",
                        style = MaterialTheme.typography.labelSmall,
                        color = finColors.walletBlue,
                        fontWeight = FontWeight.Bold
                    )
                }

                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(DatePreset.entries, key = { it.name }) { preset ->
                        val isSelected = uiState.selectedDatePreset == preset
                        FilterChip(
                            selected = isSelected,
                            onClick = { onDatePresetChange(preset) },
                            label = { Text(preset.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = finColors.income.copy(alpha = 0.2f),
                                selectedLabelColor = finColors.income
                            )
                        )
                    }
                }

                // Selected period preview tag
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                            RoundedCornerShape(8.dp)
                        )
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = "Period: ${sdf.format(Date(startTs))} → ${sdf.format(Date(endTs))}",
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        // Primary Action: Export CSV
        Button(
            onClick = onExportClick,
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp),
            colors = ButtonDefaults.buttonColors(containerColor = finColors.income),
            shape = RoundedCornerShape(12.dp)
        ) {
            Icon(Icons.Filled.FileDownload, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "Export ${uiState.selectedReportType.displayName} (CSV)",
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp
            )
        }
    }
}

// -------------------------------------------------------------
// TAB 2: BACKUP & RESTORE
// -------------------------------------------------------------
@Composable
private fun BackupRestoreTab(
    uiState: PortabilityBackupUiState,
    onExportBackupClick: () -> Unit,
    onRestoreBackupClick: () -> Unit
) {
    val finColors = MaterialTheme.financialColors

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Status Card
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Storage, contentDescription = null, tint = finColors.walletBlue, modifier = Modifier.size(22.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(text = "Database Snapshot Overview", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(text = "Active Accounts", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(text = "${uiState.activeAccountCount}", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(text = "Transactions Logged", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(text = "${uiState.transactionCount}", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(text = "Engine", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(text = "Double-Entry", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = finColors.transfer)
                    }
                }
            }
        }

        // Export Backup Card
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Backup, contentDescription = null, tint = finColors.income, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(text = "Export System Backup (.json)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
                Text(
                    text = "Creates a loss-free snapshot of all 16 Room tables including custom envelopes, goals, asset maintenance, gold purity, and transaction bookmarks.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Button(
                    onClick = onExportBackupClick,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = finColors.income),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(Icons.Filled.FileDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(text = "Export Full Backup File", fontWeight = FontWeight.Bold)
                }
            }
        }

        // Restore Backup Card
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Restore, contentDescription = null, tint = finColors.walletBlue, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(text = "Restore from Backup File", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
                Text(
                    text = "Select a previously exported .json backup file. You can choose Full Restore (with auto-rollback snapshot) or Merge/Append.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedButton(
                    onClick = onRestoreBackupClick,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = finColors.walletBlue),
                    border = BorderStroke(1.dp, finColors.walletBlue.copy(alpha = 0.5f)),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(Icons.Filled.FileUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(text = "Select Backup File to Restore", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

// -------------------------------------------------------------
// TAB 3: STATEMENT INGESTION WIZARD
// -------------------------------------------------------------
@OptIn(ExperimentalMaterial3Api::class)
@Suppress("DEPRECATION")
@Composable
private fun StatementIngestionTab(
    uiState: PortabilityImportUiState,
    onSelectFileClick: () -> Unit,
    onTargetAccountChange: (Long) -> Unit,
    onFallbackCategoryChange: (Long) -> Unit,
    onMappingChange: (StatementColumnMapping) -> Unit,
    onGeneratePreview: () -> Unit,
    onCommitImport: () -> Unit,
    onCancelWizard: () -> Unit
) {
    val finColors = MaterialTheme.financialColors

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Step Progress Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            listOf("1. Select Statement", "2. Map Columns", "3. Preview & Commit").forEachIndexed { index, label ->
                val stepNumber = index + 1
                val isCurrent = uiState.importStep == stepNumber
                val isDone = uiState.importStep > stepNumber

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(
                                when {
                                    isDone -> finColors.income
                                    isCurrent -> finColors.walletBlue
                                    else -> MaterialTheme.colorScheme.surfaceVariant
                                }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isDone) {
                            Icon(Icons.Default.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                        } else {
                            Text(
                                text = "$stepNumber",
                                color = if (isCurrent) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp
                            )
                        }
                    }
                    Text(text = label, style = MaterialTheme.typography.labelSmall, fontSize = 10.sp)
                }
            }
        }

        when (uiState.importStep) {
            1 -> {
                // Step 1: Target Account & File Picker
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Text(text = "Target Account for Ingestion", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            text = "Select the Bank, Cash, or Credit Card account that corresponds to the statement file.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        // Target Account selector
                        var expanded by remember { mutableStateOf(false) }
                        val selectedAccount = uiState.activeAccounts.firstOrNull { it.id == uiState.selectedTargetAccountId }

                        ExposedDropdownMenuBox(
                            expanded = expanded,
                            onExpandedChange = { expanded = !expanded }
                        ) {
                            OutlinedTextField(
                                value = selectedAccount?.let { "${it.name} (${it.subType})" } ?: "Select Target Account",
                                onValueChange = {},
                                readOnly = true,
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                                modifier = Modifier
                                    .menuAnchor(
                                        type = ExposedDropdownMenuAnchorType.PrimaryNotEditable,
                                        enabled = true
                                    )
                                    .fillMaxWidth()
                            )
                            ExposedDropdownMenu(
                                expanded = expanded,
                                onDismissRequest = { expanded = false }
                            ) {
                                uiState.activeAccounts.forEach { acc ->
                                    DropdownMenuItem(
                                        text = { Text("${acc.name} (${acc.subType})") },
                                        onClick = {
                                            onTargetAccountChange(acc.id)
                                            expanded = false
                                        }
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        Button(
                            onClick = onSelectFileClick,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = finColors.walletBlue),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Filled.FileUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(text = "Pick Bank CSV Statement File", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            2 -> {
                // Step 2: Confirm Column Mapping & Default Category
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Text(text = "Confirm Header Mapping & Defaults", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)

                        // Default Category Selector
                        Text(text = "Default Fallback Expense Category", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                        var catExpanded by remember { mutableStateOf(false) }
                        val selectedCategory = uiState.expenseCategories.firstOrNull { it.id == uiState.selectedFallbackCategoryId }

                        ExposedDropdownMenuBox(
                            expanded = catExpanded,
                            onExpandedChange = { catExpanded = !catExpanded }
                        ) {
                            OutlinedTextField(
                                value = selectedCategory?.name ?: "Select Category",
                                onValueChange = {},
                                readOnly = true,
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = catExpanded) },
                                modifier = Modifier
                                    .menuAnchor(
                                        type = ExposedDropdownMenuAnchorType.PrimaryNotEditable,
                                        enabled = true
                                    )
                                    .fillMaxWidth()
                            )
                            ExposedDropdownMenu(
                                expanded = catExpanded,
                                onDismissRequest = { catExpanded = false }
                            ) {
                                uiState.expenseCategories.forEach { cat ->
                                    DropdownMenuItem(
                                        text = { Text(cat.name) },
                                        onClick = {
                                            onFallbackCategoryChange(cat.id)
                                            catExpanded = false
                                        }
                                    )
                                }
                            }
                        }

                        // Column Indexes detected
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                                    RoundedCornerShape(8.dp)
                                )
                                .padding(12.dp)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = "Auto-Detected Column Indexes:",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(text = "Date Column: #${uiState.columnMapping.dateIndex}", style = MaterialTheme.typography.bodySmall)
                                Text(text = "Description Column: #${uiState.columnMapping.descIndex}", style = MaterialTheme.typography.bodySmall)
                                Text(text = "Debit/Withdrawal Column: #${uiState.columnMapping.debitIndex}", style = MaterialTheme.typography.bodySmall)
                                Text(text = "Credit/Deposit Column: #${uiState.columnMapping.creditIndex}", style = MaterialTheme.typography.bodySmall)
                                Text(text = "Date Format: ${uiState.columnMapping.dateFormat}", style = MaterialTheme.typography.bodySmall, color = finColors.income, fontWeight = FontWeight.Bold)
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = onCancelWizard,
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Cancel")
                            }
                            Button(
                                onClick = onGeneratePreview,
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.buttonColors(containerColor = finColors.income)
                            ) {
                                Text("Dry-Run Preview")
                            }
                        }
                    }
                }
            }

            3 -> {
                // Step 3: Dry-Run Preview Summary & Commit
                val preview = uiState.importPreview
                if (preview != null) {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            Text(text = "Statement Ingestion Preview", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)

                            // Metrics summary
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column {
                                    Text(text = "New Transactions", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(text = "${preview.newRowsCount}", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = finColors.income)
                                }
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(text = "Net Inflow", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(text = "+${uiState.currencySymbol}${String.format(Locale.US, "%.0f", preview.totalInflow)}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = finColors.income)
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(text = "Net Outflow", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(text = "-${uiState.currencySymbol}${String.format(Locale.US, "%.0f", preview.totalOutflow)}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = finColors.rose)
                                }
                            }

                            if (preview.duplicateCount > 0) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(
                                            finColors.gold.copy(alpha = 0.15f),
                                            RoundedCornerShape(8.dp)
                                        )
                                        .padding(10.dp)
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Default.Info, contentDescription = null, tint = finColors.gold, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "${preview.duplicateCount} duplicates detected and will be safely skipped.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = finColors.gold,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }

                            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))

                            // Sample rows preview
                            Text(text = "Sample Rows (First 5):", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                            preview.validRows.take(5).forEach { row ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 4.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(text = row.description, style = MaterialTheme.typography.bodySmall, maxLines = 1)
                                        Text(text = row.formattedDate, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    if (row.isDuplicate) {
                                        Text(text = "DUPLICATE", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = finColors.gold)
                                    } else if (row.creditAmount > 0) {
                                        Text(text = "+${uiState.currencySymbol}${String.format(Locale.US, "%.2f", row.creditAmount)}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold, color = finColors.income)
                                    } else {
                                        Text(text = "-${uiState.currencySymbol}${String.format(Locale.US, "%.2f", row.debitAmount)}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold, color = finColors.rose)
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(8.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = onCancelWizard,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Back")
                                }
                                Button(
                                    onClick = onCommitImport,
                                    modifier = Modifier.weight(1f),
                                    colors = ButtonDefaults.buttonColors(containerColor = finColors.income)
                                ) {
                                    Text("Commit Import", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
