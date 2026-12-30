package com.fidluc.moneymanager.feature.reports

import androidx.compose.runtime.Immutable
import com.fidluc.moneymanager.core.data.portability.DatePreset
import com.fidluc.moneymanager.core.data.portability.ReportType

/**
 * Summary metrics of the report for live preview.
 */
@Immutable
data class ReportPreviewSummary(
    val title: String = "",
    val metric1Label: String = "",
    val metric1Value: Double = 0.0,
    val metric1Override: String? = null,
    val metric2Label: String = "",
    val metric2Value: Double = 0.0,
    val metric2Override: String? = null,
    val netLabel: String = "",
    val netValue: Double = 0.0,
    val netOverride: String? = null,
    val isNetFavorable: Boolean = true
)

/**
 * UI State for the Financial Reports & Tax Statements screen.
 * Strictly single-responsibility: report configuration, date boundaries, and export state.
 */
@Immutable
data class FinancialReportsUiState(
    val selectedReportType: ReportType = ReportType.PNL,
    val selectedDatePreset: DatePreset = DatePreset.CURRENT_FY,
    val customStartDate: Long = System.currentTimeMillis() - (30L * 24 * 60 * 60 * 1000),
    val customEndDate: Long = System.currentTimeMillis(),
    val computedStartDate: Long = 0L,
    val computedEndDate: Long = 0L,
    val fiscalYearStartMonth: String = "APRIL",
    val currencySymbol: String = "₹",
    val preview: ReportPreviewSummary = ReportPreviewSummary(),
    val isLoadingPreview: Boolean = false,
    val previewError: String? = null,
    val isExporting: Boolean = false
)
