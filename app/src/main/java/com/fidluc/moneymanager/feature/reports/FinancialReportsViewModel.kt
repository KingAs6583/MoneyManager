package com.fidluc.moneymanager.feature.reports

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fidluc.moneymanager.core.data.portability.DatePreset
import com.fidluc.moneymanager.core.data.portability.ReportType
import com.fidluc.moneymanager.core.datastore.AppSettingsDataStore
import com.fidluc.moneymanager.data.repository.DataPortabilityRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Calendar

/**
 * Dedicated ViewModel for Financial Reports & Tax Statements.
 * Anti-God Object: strictly manages report type selection, date boundaries, and CSV/PDF export.
 */
class FinancialReportsViewModel(
    private val dataPortabilityRepository: DataPortabilityRepository,
    appSettingsDataStore: AppSettingsDataStore
) : ViewModel() {

    private data class ReportsConfig(
        val selectedReportType: ReportType = ReportType.PNL,
        val selectedDatePreset: DatePreset = DatePreset.CURRENT_FY,
        val customStartDate: Long = System.currentTimeMillis() - (30L * 24 * 60 * 60 * 1000),
        val customEndDate: Long = System.currentTimeMillis()
    )

    private val _reportsConfig = MutableStateFlow(ReportsConfig())
    private val _isExporting = MutableStateFlow(false)
    private val _userMessage = MutableStateFlow<String?>(null)

    val isExporting: StateFlow<Boolean> = _isExporting.asStateFlow()
    val userMessage: StateFlow<String?> = _userMessage.asStateFlow()

    val uiState: StateFlow<FinancialReportsUiState> = combine(
        _reportsConfig,
        appSettingsDataStore.currencySymbolFlow,
        appSettingsDataStore.fiscalYearStartMonthFlow,
        _isExporting,
        _userMessage
    ) { config, currency, fyMonth, exporting, message ->
        val (start, end) = calculateDateRange(
            preset = config.selectedDatePreset,
            customStart = config.customStartDate,
            customEnd = config.customEndDate,
            fiscalYearStartMonth = fyMonth
        )

        val preview = generatePreviewSummary(
            reportType = config.selectedReportType
        )

        FinancialReportsUiState(
            selectedReportType = config.selectedReportType,
            selectedDatePreset = config.selectedDatePreset,
            customStartDate = config.customStartDate,
            customEndDate = config.customEndDate,
            computedStartDate = start,
            computedEndDate = end,
            fiscalYearStartMonth = fyMonth,
            currencySymbol = currency,
            preview = preview,
            isExporting = exporting,
            userMessage = message
        )
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = FinancialReportsUiState()
    )

    fun setReportType(type: ReportType) {
        _reportsConfig.update { it.copy(selectedReportType = type) }
    }

    fun setDatePreset(preset: DatePreset) {
        _reportsConfig.update { it.copy(selectedDatePreset = preset) }
    }

    fun setCustomDateRange(start: Long, end: Long) {
        _reportsConfig.update {
            it.copy(
                selectedDatePreset = DatePreset.CUSTOM,
                customStartDate = start,
                customEndDate = end
            )
        }
    }

    fun clearUserMessage() {
        _userMessage.value = null
    }

    /**
     * Exports the selected financial report to the chosen SAF URI.
     */
    fun exportReportToUri(context: Context, uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            _isExporting.value = true
            try {
                val state = uiState.value
                val startTime = state.computedStartDate
                val endTime = state.computedEndDate
                val currency = state.currencySymbol

                val csvContent = when (state.selectedReportType) {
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
                }

                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.bufferedWriter().use { it.write(csvContent) }
                }

                _isExporting.value = false
                _userMessage.value =
                    "${state.selectedReportType.displayName} exported successfully."
            } catch (e: Exception) {
                _isExporting.value = false
                _userMessage.value = "Export failed: ${e.localizedMessage ?: "Unknown error"}"
            }
        }
    }

    private fun generatePreviewSummary(
        reportType: ReportType
    ): ReportPreviewSummary {
        return when (reportType) {
            ReportType.PNL -> ReportPreviewSummary(
                title = "Income & Expense Statement",
                metric1Label = "Itemized Revenues",
                metric2Label = "Itemized Expenses",
                netLabel = "Net Operating Surplus"
            )

            ReportType.BALANCE_SHEET -> ReportPreviewSummary(
                title = "Statement of Financial Position",
                metric1Label = "Total Assets",
                metric2Label = "Total Liabilities",
                netLabel = "Net Equity / Net Worth"
            )

            ReportType.LEDGER_LOG -> ReportPreviewSummary(
                title = "Double-Entry Audit Journal",
                metric1Label = "Debit Legs",
                metric2Label = "Credit Legs",
                netLabel = "Trial Balance Parity"
            )
        }
    }

    companion object {
        fun calculateDateRange(
            preset: DatePreset,
            customStart: Long,
            customEnd: Long,
            fiscalYearStartMonth: String
        ): Pair<Long, Long> {
            val cal = Calendar.getInstance()
            return when (preset) {
                DatePreset.CURRENT_FY -> {
                    val currentYear = cal.get(Calendar.YEAR)
                    val currentMonth = cal.get(Calendar.MONTH)
                    val isAprilFy = fiscalYearStartMonth.equals("APRIL", ignoreCase = true)

                    if (isAprilFy) {
                        val fyStartYear =
                            if (currentMonth >= Calendar.APRIL) currentYear else currentYear - 1
                        cal.set(fyStartYear, Calendar.APRIL, 1, 0, 0, 0)
                        cal.set(Calendar.MILLISECOND, 0)
                        val start = cal.timeInMillis

                        cal.set(fyStartYear + 1, Calendar.MARCH, 31, 23, 59, 59)
                        cal.set(Calendar.MILLISECOND, 999)
                        val end = cal.timeInMillis
                        Pair(start, end)
                    } else {
                        cal.set(currentYear, Calendar.JANUARY, 1, 0, 0, 0)
                        cal.set(Calendar.MILLISECOND, 0)
                        val start = cal.timeInMillis

                        cal.set(currentYear, Calendar.DECEMBER, 31, 23, 59, 59)
                        cal.set(Calendar.MILLISECOND, 999)
                        val end = cal.timeInMillis
                        Pair(start, end)
                    }
                }

                DatePreset.CURRENT_CY -> {
                    val currentYear = cal.get(Calendar.YEAR)
                    cal.set(currentYear, Calendar.JANUARY, 1, 0, 0, 0)
                    cal.set(Calendar.MILLISECOND, 0)
                    val start = cal.timeInMillis

                    cal.set(currentYear, Calendar.DECEMBER, 31, 23, 59, 59)
                    cal.set(Calendar.MILLISECOND, 999)
                    val end = cal.timeInMillis
                    Pair(start, end)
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
                    val end = cal.timeInMillis
                    Pair(start, end)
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
                    val end = cal.timeInMillis
                    Pair(start, end)
                }

                DatePreset.CUSTOM -> {
                    Pair(customStart, customEnd)
                }
            }
        }
    }
}
