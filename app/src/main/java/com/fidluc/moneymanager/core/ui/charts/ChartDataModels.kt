package com.fidluc.moneymanager.core.ui.charts

import androidx.compose.ui.graphics.Color

enum class ChartPeriod(val label: String) {
    DAILY("Daily"),
    WEEKLY("Weekly"),
    MONTHLY("Monthly"),
    YEARLY("Yearly")
}

data class ChartDataPoint(
    val label: String,
    val value: Float,
    val description: String? = null
)

data class ChartSummaryStats(
    val total: Float,
    val average: Float,
    val peakLabel: String,
    val peakValue: Float,
    val period: ChartPeriod
)

data class PieSlice(
    val label: String,
    val value: Float,
    val color: Color = Color.Unspecified
)
