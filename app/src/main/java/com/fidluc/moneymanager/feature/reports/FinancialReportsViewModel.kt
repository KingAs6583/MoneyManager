package com.fidluc.moneymanager.feature.reports

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.fidluc.moneymanager.BuildConfig
import com.fidluc.moneymanager.core.data.portability.DatePreset
import com.fidluc.moneymanager.core.data.portability.ReportType
import com.fidluc.moneymanager.core.data.portability.UserWorkspaceFolders
import com.fidluc.moneymanager.core.data.portability.WorkspaceSubfolder
import com.fidluc.moneymanager.core.datastore.AppSettingsDataStore
import com.fidluc.moneymanager.core.ui.util.LastExportedFile
import com.fidluc.moneymanager.core.ui.util.resolveExportDisplayName
import com.fidluc.moneymanager.core.utils.openOutputStreamTruncated
import com.fidluc.moneymanager.data.repository.DataPortabilityRepository
import com.fidluc.moneymanager.data.repository.TaxTemplateRepository
import com.fidluc.moneymanager.domain.tax.TaxPolicyConfig
import com.fidluc.moneymanager.domain.tax.TaxProfileModel
import com.fidluc.moneymanager.feature.tax.TaxpayerType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.TimeZone

/**
 * Dedicated ViewModel for Financial Reports & CSV Export.
 * Manages report type selection, date boundaries, live 3-metric preview, and SAF CSV export.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class FinancialReportsViewModel(
    application: Application,
    private val dataPortabilityRepository: DataPortabilityRepository,
    private val appSettingsDataStore: AppSettingsDataStore,
    private val taxTemplateRepository: TaxTemplateRepository? = null
) : AndroidViewModel(application) {

    private val appContext: Context get() = getApplication<Application>().applicationContext

    private data class ReportsConfig(
        val selectedReportType: ReportType = ReportType.PNL,
        val selectedDatePreset: DatePreset = DatePreset.CURRENT_FY,
        val customStartDate: Long = System.currentTimeMillis() - (30L * 24 * 60 * 60 * 1000),
        val customEndDate: Long = System.currentTimeMillis()
    )

    private data class PreviewQueryKey(
        val reportType: ReportType,
        val startTime: Long,
        val endTime: Long,
        val taxPolicyConfig: TaxPolicyConfig,
        val taxProfile: TaxProfileModel?
    )

    private data class PreviewLoadState(
        val summary: ReportPreviewSummary = ReportPreviewSummary(),
        val isLoading: Boolean = true,
        val errorMessage: String? = null
    )

    private data class ResolvedReportRange(
        val config: ReportsConfig,
        val fyMonth: String,
        val startTime: Long,
        val endTime: Long
    )

    private val _reportsConfig = MutableStateFlow(ReportsConfig())
    private val _isExporting = MutableStateFlow(false)
    private val _userMessage = Channel<String>(Channel.BUFFERED)
    private val _lastExportedFile = MutableStateFlow<LastExportedFile?>(null)

    val isExporting: StateFlow<Boolean> = _isExporting.asStateFlow()
    val userMessage: Flow<String> = _userMessage.receiveAsFlow()
    val lastExportedFile: StateFlow<LastExportedFile?> = _lastExportedFile.asStateFlow()

    fun clearLastExportedFile() {
        _lastExportedFile.value = null
    }

    val reportsFolderInitialUri: StateFlow<Uri?> = appSettingsDataStore.userWorkspaceTreeUriFlow
        .map { raw ->
            UserWorkspaceFolders.resolveSubfolderUri(
                context = appContext,
                treeUri = raw?.let(Uri::parse),
                subfolder = WorkspaceSubfolder.REPORTS
            )
        }
        .flowOn(Dispatchers.IO)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = null
        )

    private val resolvedRangeFlow = combine(
        _reportsConfig,
        appSettingsDataStore.fiscalYearStartMonthFlow
    ) { config, fyMonth ->
        val (start, end) = calculateDateRange(
            preset = config.selectedDatePreset,
            customStart = config.customStartDate,
            customEnd = config.customEndDate,
            fiscalYearStartMonth = fyMonth
        )
        ResolvedReportRange(
            config = config,
            fyMonth = fyMonth,
            startTime = start,
            endTime = end
        )
    }.flowOn(Dispatchers.Default)

    private val previewFlow = combine(
        resolvedRangeFlow,
        appSettingsDataStore.taxPolicyConfigFlow,
        taxTemplateRepository?.activeProfileFlow ?: flowOf(null)
    ) { resolved, taxPolicy, taxProfile ->
        PreviewQueryKey(
            resolved.config.selectedReportType,
            resolved.startTime,
            resolved.endTime,
            taxPolicy,
            taxProfile
        )
    }
        .distinctUntilChanged()
        .flatMapLatest { key ->
            flow {
                emit(PreviewLoadState(isLoading = true))
                if (!isReportTypeAllowed(key.reportType, BuildConfig.DEBUG)) {
                    emit(
                        PreviewLoadState(
                            summary = ReportPreviewSummary(title = "Preview Unavailable"),
                            isLoading = false,
                            errorMessage = "This report is not available in this build."
                        )
                    )
                    return@flow
                }
                try {
                    val summary = dataPortabilityRepository.computeReportPreview(
                        reportType = key.reportType,
                        startTime = key.startTime,
                        endTime = key.endTime,
                        taxPolicyConfig = key.taxPolicyConfig,
                        taxProfile = key.taxProfile
                    )
                    emit(
                        PreviewLoadState(
                            summary = summary,
                            isLoading = false,
                            errorMessage = null
                        )
                    )
                } catch (e: CancellationException) {
                    throw e
                } catch (e: IllegalArgumentException) {
                    emit(
                        PreviewLoadState(
                            summary = ReportPreviewSummary(title = "Preview Unavailable"),
                            isLoading = false,
                            errorMessage = e.localizedMessage
                                ?: "Selected period is not supported for this report."
                        )
                    )
                } catch (e: Exception) {
                    emit(
                        PreviewLoadState(
                            summary = ReportPreviewSummary(title = "Preview Unavailable"),
                            isLoading = false,
                            errorMessage = e.localizedMessage ?: "Unable to compute report preview."
                        )
                    )
                }
            }
        }

    val uiState: StateFlow<FinancialReportsUiState> = combine(
        resolvedRangeFlow,
        appSettingsDataStore.currencySymbolFlow,
        previewFlow,
        _isExporting
    ) { resolved, currency, previewState, exporting ->
        FinancialReportsUiState(
            selectedReportType = resolved.config.selectedReportType,
            selectedDatePreset = resolved.config.selectedDatePreset,
            customStartDate = resolved.config.customStartDate,
            customEndDate = resolved.config.customEndDate,
            computedStartDate = resolved.startTime,
            computedEndDate = resolved.endTime,
            fiscalYearStartMonth = resolved.fyMonth,
            currencySymbol = currency,
            preview = previewState.summary,
            isLoadingPreview = previewState.isLoading,
            previewError = previewState.errorMessage,
            isExporting = exporting
        )
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = FinancialReportsUiState(isLoadingPreview = true)
    )

    fun setReportType(type: ReportType) {
        if (!isReportTypeAllowed(type, BuildConfig.DEBUG)) return
        _reportsConfig.update { it.copy(selectedReportType = type) }
    }

    fun setDatePreset(preset: DatePreset) {
        _reportsConfig.update { it.copy(selectedDatePreset = preset) }
    }

    fun setCustomDateRange(startMillis: Long, endMillis: Long) {
        val (orderedStart, orderedEnd) = if (startMillis <= endMillis) {
            startMillis to endMillis
        } else {
            endMillis to startMillis
        }
        val normalizedStart = normalizeStartOfDay(orderedStart)
        val normalizedEnd = normalizeEndOfDay(orderedEnd)
        _reportsConfig.update {
            it.copy(
                selectedDatePreset = DatePreset.CUSTOM,
                customStartDate = normalizedStart,
                customEndDate = normalizedEnd
            )
        }
    }

    fun exportReportToUri(uri: Uri) {
        if (!_isExporting.compareAndSet(expect = false, update = true)) return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val config = _reportsConfig.value
                if (!isReportTypeAllowed(config.selectedReportType, BuildConfig.DEBUG)) {
                    _userMessage.trySend("This report is not available in this build.")
                    return@launch
                }
                val currentUi = uiState.value
                val (startTime, endTime) = if (currentUi.computedStartDate > 0L &&
                    currentUi.computedEndDate >= currentUi.computedStartDate &&
                    currentUi.selectedDatePreset == config.selectedDatePreset &&
                    currentUi.customStartDate == config.customStartDate &&
                    currentUi.customEndDate == config.customEndDate
                ) {
                    currentUi.computedStartDate to currentUi.computedEndDate
                } else {
                    val fyStartMonthStr = appSettingsDataStore.fiscalYearStartMonthFlow.first()
                    calculateDateRange(
                        preset = config.selectedDatePreset,
                        customStart = config.customStartDate,
                        customEnd = config.customEndDate,
                        fiscalYearStartMonth = fyStartMonthStr
                    )
                }
                val currency = appSettingsDataStore.currencySymbolFlow.first()

                if (config.selectedReportType == ReportType.FISCAL_YEAR_WORKBOOK) {
                    var exportedCount = 0
                    val taxPolicyConfig = appSettingsDataStore.taxPolicyConfigFlow.first()
                    val activeProfile = taxTemplateRepository?.activeProfileFlow?.first()
                    val savedTaxpayerType = appSettingsDataStore.taxpayerTypeFlow.first()
                        ?.let { name -> runCatching { TaxpayerType.valueOf(name) }.getOrNull() }
                        ?: TaxpayerType.SALARIED
                    val taxContext = dataPortabilityRepository.computeFiscalYearTaxContext(
                        startTime = startTime,
                        endTime = endTime,
                        taxpayerType = savedTaxpayerType,
                        taxProfile = activeProfile,
                        taxPolicyConfig = taxPolicyConfig
                    )
                    appContext.contentResolver.openOutputStreamTruncated(uri)?.use { out ->
                        exportedCount = dataPortabilityRepository.exportFiscalYearWorkbookXlsx(
                            startTime = startTime,
                            endTime = endTime,
                            outputStream = out,
                            taxContext = taxContext
                        )
                    } ?: throw IllegalStateException("Unable to open destination file.")
                    val fileName = resolveExportDisplayName(
                        context = appContext,
                        uri = uri,
                        fallback = "FiscalYear_Workbook.xlsx"
                    )
                    _lastExportedFile.value = LastExportedFile(
                        fileName = fileName,
                        uri = uri,
                        mimeType = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                        canOpenDirectly = true
                    )
                    _userMessage.trySend(
                        "Fiscal-Year Workbook (.xlsx) exported ($exportedCount transactions)."
                    )
                } else {
                    val csvContent = when (config.selectedReportType) {
                        ReportType.PNL -> dataPortabilityRepository.generatePnlReport(
                            startTime,
                            endTime,
                            currency
                        )

                        ReportType.BALANCE_SHEET -> dataPortabilityRepository.generateBalanceSheetReport(
                            endTime,
                            currency
                        )

                        ReportType.LEDGER_LOG -> dataPortabilityRepository.generateLedgerLogReport(
                            startTime,
                            endTime,
                            currency
                        )

                        ReportType.TAX_CAPITAL_GAINS -> dataPortabilityRepository.generateTaxCapitalGainsReport(
                            startTime,
                            endTime,
                            currency,
                            config = appSettingsDataStore.taxPolicyConfigFlow.first(),
                            profile = taxTemplateRepository?.activeProfileFlow?.first()
                        )

                        ReportType.CATEGORY_SPEND -> dataPortabilityRepository.generateCategorySpendReport(
                            startTime,
                            endTime,
                            currency
                        )

                        ReportType.FISCAL_YEAR_WORKBOOK -> ""
                    }

                    appContext.contentResolver.openOutputStreamTruncated(uri)?.use { out ->
                        out.bufferedWriter().use { it.write(csvContent) }
                    } ?: throw IllegalStateException("Unable to open destination file.")
                    val fileName = resolveExportDisplayName(
                        context = appContext,
                        uri = uri,
                        fallback = "${config.selectedReportType.name.lowercase()}.csv"
                    )
                    _lastExportedFile.value = LastExportedFile(
                        fileName = fileName,
                        uri = uri,
                        mimeType = "text/csv",
                        canOpenDirectly = true
                    )
                    _userMessage.trySend(
                        "${config.selectedReportType.displayName} exported successfully."
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _userMessage.trySend("Export failed: ${e.localizedMessage ?: "Unknown error"}")
            } finally {
                _isExporting.value = false
            }
        }
    }

    companion object {
        internal fun isReportTypeAllowed(
            type: ReportType,
            isDebugBuild: Boolean
        ): Boolean = isDebugBuild || type != ReportType.TAX_CAPITAL_GAINS

        fun localMillisToUtcMidnight(localMillis: Long): Long {
            val localCal = Calendar.getInstance().apply { timeInMillis = localMillis }
            return Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
                clear()
                set(
                    localCal.get(Calendar.YEAR),
                    localCal.get(Calendar.MONTH),
                    localCal.get(Calendar.DAY_OF_MONTH),
                    0,
                    0,
                    0
                )
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
        }

        private fun normalizeStartOfDay(utcMillis: Long): Long {
            val utcCal =
                Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = utcMillis }
            return Calendar.getInstance().apply {
                clear()
                set(
                    utcCal.get(Calendar.YEAR),
                    utcCal.get(Calendar.MONTH),
                    utcCal.get(Calendar.DAY_OF_MONTH),
                    0,
                    0,
                    0
                )
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
        }

        private fun normalizeEndOfDay(utcMillis: Long): Long {
            val utcCal =
                Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = utcMillis }
            return Calendar.getInstance().apply {
                clear()
                set(
                    utcCal.get(Calendar.YEAR),
                    utcCal.get(Calendar.MONTH),
                    utcCal.get(Calendar.DAY_OF_MONTH),
                    23,
                    59,
                    59
                )
                set(Calendar.MILLISECOND, 999)
            }.timeInMillis
        }

        private fun resolveFiscalStartMonth(fiscalYearStartMonth: String): Int =
            when (fiscalYearStartMonth.uppercase()) {
                "APRIL" -> Calendar.APRIL
                "JULY" -> Calendar.JULY
                "OCTOBER" -> Calendar.OCTOBER
                else -> Calendar.JANUARY
            }

        fun calculateDateRange(
            preset: DatePreset,
            customStart: Long,
            customEnd: Long,
            fiscalYearStartMonth: String,
            nowMillis: Long = System.currentTimeMillis()
        ): Pair<Long, Long> {
            val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
            return when (preset) {
                DatePreset.CURRENT_FY, DatePreset.LAST_FY -> {
                    val currentYear = cal.get(Calendar.YEAR)
                    val currentMonth = cal.get(Calendar.MONTH)
                    val startMonthCal = resolveFiscalStartMonth(fiscalYearStartMonth)
                    var fyStartYear =
                        if (currentMonth >= startMonthCal) currentYear else currentYear - 1
                    if (preset == DatePreset.LAST_FY) fyStartYear -= 1
                    cal.set(fyStartYear, startMonthCal, 1, 0, 0, 0)
                    cal.set(Calendar.MILLISECOND, 0)
                    val start = cal.timeInMillis
                    cal.add(Calendar.YEAR, 1)
                    cal.add(Calendar.MILLISECOND, -1)
                    start to cal.timeInMillis
                }

                DatePreset.CURRENT_CY -> {
                    val currentYear = cal.get(Calendar.YEAR)
                    cal.set(currentYear, Calendar.JANUARY, 1, 0, 0, 0)
                    cal.set(Calendar.MILLISECOND, 0)
                    val start = cal.timeInMillis
                    cal.set(currentYear, Calendar.DECEMBER, 31, 23, 59, 59)
                    cal.set(Calendar.MILLISECOND, 999)
                    start to cal.timeInMillis
                }

                DatePreset.LAST_3_MONTHS -> {
                    cal.set(Calendar.DAY_OF_MONTH, cal.getActualMaximum(Calendar.DAY_OF_MONTH))
                    cal.set(Calendar.HOUR_OF_DAY, 23)
                    cal.set(Calendar.MINUTE, 59)
                    cal.set(Calendar.SECOND, 59)
                    cal.set(Calendar.MILLISECOND, 999)
                    val end = cal.timeInMillis

                    val startCal = Calendar.getInstance().apply {
                        timeInMillis = nowMillis
                        add(Calendar.MONTH, -2)
                        set(Calendar.DAY_OF_MONTH, 1)
                        set(Calendar.HOUR_OF_DAY, 0)
                        set(Calendar.MINUTE, 0)
                        set(Calendar.SECOND, 0)
                        set(Calendar.MILLISECOND, 0)
                    }
                    startCal.timeInMillis to end
                }

                DatePreset.THIS_MONTH -> {
                    cal.set(Calendar.DAY_OF_MONTH, 1)
                    cal.set(Calendar.HOUR_OF_DAY, 0)
                    cal.set(Calendar.MINUTE, 0)
                    cal.set(Calendar.SECOND, 0)
                    cal.set(Calendar.MILLISECOND, 0)
                    val start = cal.timeInMillis
                    cal.set(Calendar.DAY_OF_MONTH, cal.getActualMaximum(Calendar.DAY_OF_MONTH))
                    cal.set(Calendar.HOUR_OF_DAY, 23)
                    cal.set(Calendar.MINUTE, 59)
                    cal.set(Calendar.SECOND, 59)
                    cal.set(Calendar.MILLISECOND, 999)
                    start to cal.timeInMillis
                }

                DatePreset.LAST_MONTH -> {
                    cal.add(Calendar.MONTH, -1)
                    cal.set(Calendar.DAY_OF_MONTH, 1)
                    cal.set(Calendar.HOUR_OF_DAY, 0)
                    cal.set(Calendar.MINUTE, 0)
                    cal.set(Calendar.SECOND, 0)
                    cal.set(Calendar.MILLISECOND, 0)
                    val start = cal.timeInMillis
                    cal.set(Calendar.DAY_OF_MONTH, cal.getActualMaximum(Calendar.DAY_OF_MONTH))
                    cal.set(Calendar.HOUR_OF_DAY, 23)
                    cal.set(Calendar.MINUTE, 59)
                    cal.set(Calendar.SECOND, 59)
                    cal.set(Calendar.MILLISECOND, 999)
                    start to cal.timeInMillis
                }

                DatePreset.CUSTOM -> customStart to customEnd
            }
        }
    }
}
