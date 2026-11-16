package com.fidluc.moneymanager.feature.analytics.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.fidluc.moneymanager.core.ui.components.FinanceCard
import com.fidluc.moneymanager.core.ui.components.SectionHeader
import com.fidluc.moneymanager.core.ui.icons.ReceiptLong
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.core.utils.screenListContentPadding
import com.fidluc.moneymanager.feature.analytics.HealthStatus
import com.fidluc.moneymanager.feature.analytics.StatsOverviewUiState
import com.fidluc.moneymanager.ui.theme.financialColors
import java.util.Locale

/**
 * Overview Tab Content: Financial Health Scorecard.
 * Features:
 * - Executive Monthly Digest Card (last closed month pulse narrative)
 * - 6-KPI Health Grid: Savings Rate, Burn Rate, Net Worth Δ, Liquid Cash Days, Debt Velocity, Credit Utilization
 * - 2-Tile Trading & Investment Intel: Swing Realized P&L + Long-Term CAGR
 * - Compact Taxation Action Shortcut
 */
@Composable
fun StatsOverviewTabContent(
    modifier: Modifier = Modifier,
    state: StatsOverviewUiState,
    onNavigateToTradingPnL: () -> Unit,
    onNavigateToTaxAndPnl: () -> Unit
) {
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors

    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(16.dp),
        contentPadding = screenListContentPadding(hasFab = false),
        modifier = modifier.fillMaxSize()
    ) {
        // 1. Executive Monthly Digest & Health Scorecard
        item(key = "overview_monthly_digest") {
            MonthlyDigestCard(
                monthLabel = state.digestMonthLabel,
                income = state.digestIncome,
                expenses = state.digestExpenses,
                saved = state.digestSaved,
                savingsRate = state.digestSavingsRate,
                netWorthDelta = state.digestNetWorthDelta,
                healthScore = state.healthScore,
                healthGrade = state.healthGrade,
                healthStatusLabel = state.healthStatusLabel
            )
        }

        // 2. Health Scorecard Section Header
        item(key = "overview_scorecard_header") {
            SectionHeader(
                title = "Financial Health Scorecard",
                badgeText = "Vital Indicators",
                badgeColor = finColors.income
            )
        }

        // 3. Health KPI Grid (2 columns x 3 rows)

        // Row 1: Savings Rate & Burn Rate
        item(key = "overview_kpi_row1") {
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                // KPI 1: Savings Rate
                val prevSavingsRate = if (state.prevMonthIncome > 0.0) {
                    ((state.prevMonthIncome - state.prevMonthExpenses) / state.prevMonthIncome) * 100.0
                } else 0.0
                val srDelta = state.digestSavingsRate - prevSavingsRate
                val srDeltaText = if (prevSavingsRate > 0.0) {
                    String.format(
                        Locale.US,
                        "%s%.1f%% vs prev",
                        if (srDelta >= 0) "↑ +" else "↓ ",
                        srDelta
                    )
                } else null

                val srStatus = when {
                    state.digestSavingsRate >= 20.0 -> HealthStatus.HEALTHY
                    state.digestSavingsRate >= 10.0 -> HealthStatus.WARNING
                    else -> HealthStatus.CRITICAL
                }

                HealthKpiCard(
                    title = "Savings Rate",
                    value = String.format(Locale.US, "%.1f%%", state.digestSavingsRate),
                    trendText = srDeltaText,
                    trendPositive = srDelta >= 0.0,
                    healthStatus = srStatus,
                    healthLabel = if (srStatus == HealthStatus.HEALTHY) "Strong" else if (srStatus == HealthStatus.WARNING) "Moderate" else "Low",
                    modifier = Modifier.weight(1f)
                )

                // KPI 2: Monthly Burn Rate (Expenses)
                val expenseDelta = state.digestExpenses - state.prevMonthExpenses
                val expenseDeltaPct = if (state.prevMonthExpenses > 0.0) {
                    (expenseDelta / state.prevMonthExpenses) * 100.0
                } else 0.0
                val expenseDeltaText = if (state.prevMonthExpenses > 0.0) {
                    String.format(
                        Locale.US,
                        "%s%.1f%% vs prev",
                        if (expenseDelta >= 0) "↑ +" else "↓ ",
                        expenseDeltaPct
                    )
                } else null

                // For expenses: lower is better!
                val expenseStatus = when {
                    expenseDelta <= 0.0 -> HealthStatus.HEALTHY
                    expenseDeltaPct <= 15.0 -> HealthStatus.WARNING
                    else -> HealthStatus.CRITICAL
                }

                HealthKpiCard(
                    title = "Burn Rate",
                    value = formatter.formatOverview(state.digestExpenses),
                    trendText = expenseDeltaText,
                    trendPositive = expenseDelta <= 0.0, // down is green
                    healthStatus = expenseStatus,
                    healthLabel = if (expenseStatus == HealthStatus.HEALTHY) "Controlled" else "Elevated",
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Row 2: Net Worth Δ & Liquid Cash Days
        item(key = "overview_kpi_row2") {
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                // KPI 3: Net Worth Δ (Cashflow Surplus / Deficit)
                val nwDelta = state.digestNetWorthDelta
                val nwPrefix = if (nwDelta > 0.0) "+" else ""
                val nwStatus = when {
                    nwDelta > 0.0 -> HealthStatus.HEALTHY
                    nwDelta == 0.0 -> HealthStatus.NEUTRAL
                    else -> HealthStatus.CRITICAL
                }

                HealthKpiCard(
                    title = "Net Worth Δ",
                    value = "$nwPrefix${formatter.formatOverview(nwDelta)}",
                    trendText = if (nwDelta >= 0.0) "Net accumulation" else "Capital contraction",
                    trendPositive = nwDelta >= 0.0,
                    healthStatus = nwStatus,
                    healthLabel = if (nwDelta >= 0.0) "Surplus" else "Deficit",
                    modifier = Modifier.weight(1f)
                )

                // KPI 4: Liquid Cash Days
                val daysStatus = when {
                    state.liquidCashDays >= 60.0 -> HealthStatus.HEALTHY
                    state.liquidCashDays >= 30.0 -> HealthStatus.WARNING
                    else -> HealthStatus.CRITICAL
                }
                val daysTrendText = when {
                    state.liquidCashDays >= 60.0 -> "60+ days runway"
                    state.liquidCashDays >= 30.0 -> "30-day buffer"
                    else -> "Restock emergency fund"
                }

                HealthKpiCard(
                    title = "Liquid Runway",
                    value = String.format(Locale.US, "%.0f Days", state.liquidCashDays),
                    trendText = daysTrendText,
                    trendPositive = state.liquidCashDays >= 30.0,
                    healthStatus = daysStatus,
                    healthLabel = if (daysStatus == HealthStatus.HEALTHY) "Robust" else if (daysStatus == HealthStatus.WARNING) "Adequate" else "Tight",
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Row 3: Debt Position & Credit Utilization
        item(key = "overview_kpi_row3") {
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                // KPI 5: Debt Position
                val hasDebt = state.totalLiabilities > 0.0
                val debtStatus =
                    if (!hasDebt) HealthStatus.HEALTHY else if (state.digestNetWorthDelta >= 0.0) HealthStatus.HEALTHY else HealthStatus.WARNING
                val debtLabel = if (!hasDebt) "Debt Free" else "Active Debt"

                HealthKpiCard(
                    title = "Debt Position",
                    value = if (!hasDebt) "₹0" else formatter.formatOverview(state.totalLiabilities),
                    trendText = if (!hasDebt) "Zero liabilities" else "Monitored obligations",
                    trendPositive = !hasDebt,
                    healthStatus = debtStatus,
                    healthLabel = debtLabel,
                    modifier = Modifier.weight(1f)
                )

                // KPI 6: Credit Utilization (or Liquid Cash if no cards)
                if (state.creditCards.isNotEmpty()) {
                    val cu = state.creditUtilizationPct
                    val cuStatus = when {
                        cu < 30.0 -> HealthStatus.HEALTHY
                        cu <= 60.0 -> HealthStatus.WARNING
                        else -> HealthStatus.CRITICAL
                    }
                    val cuTrend = when {
                        cu < 30.0 -> "Optimal (<30%)"
                        cu <= 60.0 -> "Moderate (<60%)"
                        else -> "Elevated utilization"
                    }

                    HealthKpiCard(
                        title = "Credit Usage",
                        value = String.format(Locale.US, "%.1f%%", cu),
                        trendText = cuTrend,
                        trendPositive = cu < 30.0,
                        healthStatus = cuStatus,
                        healthLabel = if (cuStatus == HealthStatus.HEALTHY) "Low" else if (cuStatus == HealthStatus.WARNING) "Moderate" else "High",
                        modifier = Modifier.weight(1f)
                    )
                } else {
                    HealthKpiCard(
                        title = "Liquid Cash",
                        value = formatter.formatOverview(state.liquidCash),
                        trendText = "Cash & bank reserves",
                        trendPositive = true,
                        healthStatus = HealthStatus.HEALTHY,
                        healthLabel = "Liquid",
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // 4. Trading & Investment Intel Section Header
        item(key = "overview_trading_header") {
            SectionHeader(
                title = "Trading & Investment Intel",
                badgeText = "Market Standing",
                badgeColor = finColors.walletBlue
            )
        }

        // 5. 2-Tile Trading Intel Grid (Swing P&L + Long-Term CAGR)
        item(key = "overview_trading_tiles") {
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                // Tile A: Swing Realized P&L
                val isSwingPositive = state.swingRealizedPnl >= 0.0
                val swingPrefix = if (isSwingPositive && state.swingRealizedPnl > 0.0) "+" else ""
                val swingColor = if (isSwingPositive) finColors.income else finColors.expense

                TradingIntelTile(
                    title = "Swing P&L",
                    primaryValue = "$swingPrefix${formatter.formatOverview(state.swingRealizedPnl)}",
                    subtitle = "${state.swingClosedTradeCount} closed trades",
                    valueColor = swingColor,
                    onClick = onNavigateToTradingPnL,
                    modifier = Modifier.weight(1f)
                )

                // Tile B: Long-Term CAGR / Simple Return
                val ltCagr = state.longTermCagr
                val ltTitle = if (state.isSimpleReturn) "Holdings Return" else "Long-Term CAGR"
                val ltValue = if (ltCagr != null) {
                    val sign = if (ltCagr > 0.0) "+" else ""
                    String.format(
                        Locale.US,
                        "%s%.1f%%%s",
                        sign,
                        ltCagr,
                        if (state.isSimpleReturn) "" else " p.a."
                    )
                } else {
                    "No holdings"
                }
                val ltColor = if ((ltCagr ?: 0.0) >= 0.0) finColors.income else finColors.expense

                TradingIntelTile(
                    title = ltTitle,
                    primaryValue = ltValue,
                    subtitle = "${state.longTermHoldingCount} holdings · ${
                        formatter.formatOverview(
                            state.longTermCurrentValue
                        )
                    }",
                    valueColor = ltColor,
                    onClick = onNavigateToTradingPnL,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // 6. Contextual Taxation Action Strip
        item(key = "overview_action_taxation") {
            FinanceCard(
                onClick = onNavigateToTaxAndPnl,
                containerColor = finColors.gold.copy(alpha = 0.06f),
                borderColor = finColors.gold.copy(alpha = 0.25f),
                contentPadding = 14.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        SectionHeader(
                            title = "Taxation & Annual P&L",
                            badgeText = "Fiscal Regimes",
                            badgeColor = finColors.gold
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "New vs Old Regime comparison, Capital Gains (STCG/LTCG), and Advance Tax quarterly tracking.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Icon(
                        imageVector = Icons.Outlined.ReceiptLong,
                        contentDescription = "Tax & P&L",
                        tint = finColors.gold
                    )
                }
            }
        }

        item { Spacer(modifier = Modifier.height(72.dp)) }
    }
}
