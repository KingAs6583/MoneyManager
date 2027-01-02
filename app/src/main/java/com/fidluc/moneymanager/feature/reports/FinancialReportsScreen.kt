package com.fidluc.moneymanager.feature.reports

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fidluc.moneymanager.BuildConfig
import com.fidluc.moneymanager.core.data.portability.CreateDocumentInFolderRequest
import com.fidluc.moneymanager.core.data.portability.CreateDocumentWithInitialUriContract
import com.fidluc.moneymanager.core.data.portability.ReportType
import com.fidluc.moneymanager.core.security.securityManager
import com.fidluc.moneymanager.core.ui.components.AppScreenContainer
import com.fidluc.moneymanager.core.ui.components.DrilldownTopBar
import com.fidluc.moneymanager.core.ui.components.InlineDisclaimerStrip
import com.fidluc.moneymanager.core.ui.components.LastExportedFileBanner
import com.fidluc.moneymanager.core.ui.components.MoneyManagerDatePickerDefaults
import com.fidluc.moneymanager.core.ui.help.HelpTopic
import com.fidluc.moneymanager.core.ui.help.InfoIconButton
import com.fidluc.moneymanager.core.ui.icons.FileDownload
import com.fidluc.moneymanager.core.ui.privacy.LocalDateFormat
import com.fidluc.moneymanager.core.ui.util.launchWithAutoLockSuppression
import com.fidluc.moneymanager.core.ui.util.openExportedFile
import com.fidluc.moneymanager.core.ui.util.shareExportedFile
import com.fidluc.moneymanager.core.utils.DateUtils
import com.fidluc.moneymanager.feature.reports.components.DateScopingCard
import com.fidluc.moneymanager.feature.reports.components.ReportLivePreviewCard
import com.fidluc.moneymanager.feature.reports.components.ReportTypeSelectorCard
import kotlinx.coroutines.launch

/**
 * Full-screen destination for Financial Reports & CSV Statements.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FinancialReportsScreen(
    modifier: Modifier = Modifier,
    viewModel: FinancialReportsViewModel,
    onNavigateBack: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val isExporting by viewModel.isExporting.collectAsStateWithLifecycle()
    val lastExportedFile by viewModel.lastExportedFile.collectAsStateWithLifecycle()
    val coroutineScope = rememberCoroutineScope()
    val reportsInitialUri by viewModel.reportsFolderInitialUri.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val dateFormatPattern = LocalDateFormat.current

    var showDateRangePicker by rememberSaveable { mutableStateOf(false) }
    val initialPickerStartUtc = remember(uiState.customStartDate) {
        FinancialReportsViewModel.localMillisToUtcMidnight(uiState.customStartDate)
    }
    val initialPickerEndUtc = remember(uiState.customEndDate) {
        FinancialReportsViewModel.localMillisToUtcMidnight(uiState.customEndDate)
    }
    val dateRangePickerState = rememberDateRangePickerState(
        initialSelectedStartDateMillis = initialPickerStartUtc,
        initialSelectedEndDateMillis = initialPickerEndUtc
    )

    val createReportCsvLauncher = rememberLauncherForActivityResult(
        contract = CreateDocumentWithInitialUriContract("text/csv")
    ) { uri ->
        context.securityManager.clearAutoLockSuppression()
        if (uri != null) {
            viewModel.exportReportToUri(uri)
        }
    }

    val createReportXlsxLauncher = rememberLauncherForActivityResult(
        contract = CreateDocumentWithInitialUriContract(
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
        )
    ) { uri ->
        context.securityManager.clearAutoLockSuppression()
        if (uri != null) {
            viewModel.exportReportToUri(uri)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.userMessage.collect {
            snackbarHostState.showSnackbar(it)
        }
    }

    AppScreenContainer(
        modifier = modifier.fillMaxSize(),
        isStandalone = true,
        topBar = {
            DrilldownTopBar(
                title = "Financial Reports",
                onNavigateBack = onNavigateBack,
                showPrivacyToggle = true,
                actions = {
                    InfoIconButton(
                        topic = HelpTopic.FINANCIAL_REPORTS_GUIDE,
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
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                ReportTypeSelectorCard(
                    selectedReportType = uiState.selectedReportType,
                    showTaxReports = BuildConfig.DEBUG,
                    onSelectReportType = { viewModel.setReportType(it) }
                )

                DateScopingCard(
                    selectedPreset = uiState.selectedDatePreset,
                    fiscalYearStartMonth = uiState.fiscalYearStartMonth,
                    computedStartDate = uiState.computedStartDate,
                    computedEndDate = uiState.computedEndDate,
                    dateFormatPattern = dateFormatPattern,
                    onSelectPreset = { viewModel.setDatePreset(it) },
                    onOpenCustomPicker = {
                        dateRangePickerState.setSelection(
                            startDateMillis = FinancialReportsViewModel.localMillisToUtcMidnight(
                                uiState.customStartDate
                            ),
                            endDateMillis = FinancialReportsViewModel.localMillisToUtcMidnight(
                                uiState.customEndDate
                            )
                        )
                        showDateRangePicker = true
                    }
                )

                ReportLivePreviewCard(
                    preview = uiState.preview,
                    isLoading = uiState.isLoadingPreview,
                    errorMessage = uiState.previewError
                )

                LastExportedFileBanner(
                    exportedFile = lastExportedFile,
                    onOpen = { file ->
                        if (!openExportedFile(context, file.uri, file.mimeType)) {
                            coroutineScope.launch {
                                snackbarHostState.showSnackbar("No app found to open this file.")
                            }
                        }
                    },
                    onShare = { file ->
                        shareExportedFile(
                            context,
                            file.uri,
                            file.mimeType,
                            "Share ${file.fileName}"
                        )
                    },
                    onDismiss = viewModel::clearLastExportedFile
                )
            }

            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 2.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    InlineDisclaimerStrip(
                        text = "Generated from your logged entries — verify with a qualified advisor for official filing.",
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 10.dp)
                    )
                    Button(
                        onClick = {
                            val isXlsx =
                                uiState.selectedReportType == ReportType.FISCAL_YEAR_WORKBOOK
                            val ext = if (isXlsx) "xlsx" else "csv"
                            val defaultFileName =
                                "${uiState.selectedReportType.filenamePrefix}_${DateUtils.formatFileTimestamp()}.$ext"
                            val request = CreateDocumentInFolderRequest(
                                fileName = defaultFileName,
                                initialUri = reportsInitialUri
                            )
                            launchWithAutoLockSuppression(
                                context = context,
                                onNotFound = {
                                    coroutineScope.launch {
                                        snackbarHostState.showSnackbar("No file manager available to save this report.")
                                    }
                                }
                            ) {
                                if (isXlsx) {
                                    createReportXlsxLauncher.launch(request)
                                } else {
                                    createReportCsvLauncher.launch(request)
                                }
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                            .heightIn(min = 52.dp),
                        enabled = !isExporting && !uiState.isLoadingPreview && uiState.previewError == null,
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        if (isExporting) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                color = MaterialTheme.colorScheme.onPrimary,
                                strokeWidth = 2.dp
                            )
                        } else {
                            Icon(
                                Icons.Filled.FileDownload,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            val exportLabel =
                                if (uiState.selectedReportType == ReportType.FISCAL_YEAR_WORKBOOK) {
                                    "Export ${uiState.selectedReportType.displayName}"
                                } else {
                                    "Export ${uiState.selectedReportType.displayName} (CSV)"
                                }
                            Text(
                                text = exportLabel,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }

    if (showDateRangePicker) {
        DatePickerDialog(
            onDismissRequest = { showDateRangePicker = false },
            shape = MoneyManagerDatePickerDefaults.Shape,
            colors = MoneyManagerDatePickerDefaults.colors(),
            confirmButton = {
                TextButton(
                    onClick = {
                        val start = dateRangePickerState.selectedStartDateMillis
                        val rawEnd = dateRangePickerState.selectedEndDateMillis
                        if (start != null && rawEnd != null) {
                            viewModel.setCustomDateRange(start, rawEnd)
                        }
                        showDateRangePicker = false
                    }
                ) {
                    Text(
                        "Confirm",
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showDateRangePicker = false }) {
                    Text("Cancel", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        ) {
            DateRangePicker(
                state = dateRangePickerState,
                showModeToggle = false,
                colors = MoneyManagerDatePickerDefaults.colors(),
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}
