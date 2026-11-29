package com.fidluc.moneymanager.feature.analytics.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.fidluc.moneymanager.core.ui.components.FinanceCard
import com.fidluc.moneymanager.core.ui.privacy.FinancialPrivacyFormatter
import com.fidluc.moneymanager.feature.analytics.HealthStatus
import com.fidluc.moneymanager.feature.analytics.StatsOverviewUiState
import com.fidluc.moneymanager.ui.theme.financialColors
import java.util.Locale
import kotlin.math.abs

@Composable
internal fun NetWorthPositionCard(
    netWorth: Double,
    totalAssets: Double,
    totalLiabilities: Double,
    formatter: FinancialPrivacyFormatter,
    modifier: Modifier = Modifier
) {
    val finColors = MaterialTheme.financialColors
    FinanceCard(contentPadding = 14.dp, modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "NET WORTH",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = formatter.formatOverview(netWorth),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = if (netWorth >= 0.0) finColors.income else finColors.expense,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "ASSETS",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = formatter.formatOverview(totalAssets),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                Text(
                    text = "LIABILITIES",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = formatter.formatOverview(totalLiabilities),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = if (totalLiabilities > 0.0) finColors.expense else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
internal fun OverviewKpiRowOne(
    state: StatsOverviewUiState,
    formatter: FinancialPrivacyFormatter
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Max)
    ) {
        val prevSavingsRate = if (state.prevMonthIncome > 0.0) {
            ((state.prevMonthIncome - state.prevMonthExpenses) / state.prevMonthIncome) * 100.0
        } else 0.0
        val srDelta = state.digestSavingsRate - prevSavingsRate
        val srDeltaText = if (prevSavingsRate > 0.0) {
            String.format(
                Locale.US,
                "%s%.1f%% vs prev",
                if (srDelta >= 0) "↑ +" else "↓ ",
                abs(srDelta)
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
            healthLabel = when (srStatus) {
                HealthStatus.HEALTHY -> "Strong"
                HealthStatus.WARNING -> "Moderate"
                else -> "Low"
            },
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
        )

        val expenseDelta = state.digestExpenses - state.prevMonthExpenses
        val expenseDeltaPct = if (state.prevMonthExpenses > 0.0) {
            (expenseDelta / state.prevMonthExpenses) * 100.0
        } else 0.0
        val expenseDeltaText = if (state.prevMonthExpenses > 0.0) {
            String.format(
                Locale.US,
                "%s%.1f%% vs prev",
                if (expenseDelta >= 0) "↑ +" else "↓ ",
                abs(expenseDeltaPct)
            )
        } else null
        val expenseStatus = when {
            expenseDelta <= 0.0 -> HealthStatus.HEALTHY
            expenseDeltaPct <= 15.0 -> HealthStatus.WARNING
            else -> HealthStatus.CRITICAL
        }

        HealthKpiCard(
            title = "Burn Rate",
            value = formatter.formatOverview(state.digestExpenses),
            trendText = expenseDeltaText,
            trendPositive = expenseDelta <= 0.0,
            healthStatus = expenseStatus,
            healthLabel = if (expenseStatus == HealthStatus.HEALTHY) "Controlled" else "Elevated",
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
        )
    }
}

@Composable
internal fun OverviewKpiRowTwo(
    state: StatsOverviewUiState,
    formatter: FinancialPrivacyFormatter
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Max)
    ) {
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
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
        )

        val hasSpendData = state.digestExpenses > 0.0
        val daysStatus = when {
            !hasSpendData -> HealthStatus.NEUTRAL
            state.liquidCashDays >= 60.0 -> HealthStatus.HEALTHY
            state.liquidCashDays >= 30.0 -> HealthStatus.WARNING
            else -> HealthStatus.CRITICAL
        }
        val daysTrendText = when {
            !hasSpendData -> "No spend data"
            state.liquidCashDays >= 60.0 -> "60+ days runway"
            state.liquidCashDays >= 30.0 -> "30-day buffer"
            else -> "Restock emergency fund"
        }

        HealthKpiCard(
            title = "Liquid Runway",
            value = if (hasSpendData) String.format(
                Locale.US,
                "%.0f Days",
                state.liquidCashDays
            ) else "--",
            trendText = daysTrendText,
            trendPositive = if (hasSpendData) state.liquidCashDays >= 30.0 else null,
            healthStatus = daysStatus,
            healthLabel = when (daysStatus) {
                HealthStatus.HEALTHY -> "Robust"
                HealthStatus.WARNING -> "Adequate"
                HealthStatus.CRITICAL -> "Tight"
                HealthStatus.NEUTRAL -> "Idle"
            },
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
        )
    }
}

@Composable
internal fun OverviewKpiRowThree(
    state: StatsOverviewUiState,
    formatter: FinancialPrivacyFormatter
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Max)
    ) {
        val hasDebt = state.totalLiabilities > 0.0
        val debtRatio =
            if (state.totalAssets > 0.0) state.totalLiabilities / state.totalAssets else if (hasDebt) 1.0 else 0.0
        val debtStatus = when {
            !hasDebt -> HealthStatus.HEALTHY
            debtRatio > 0.6 -> HealthStatus.CRITICAL
            debtRatio > 0.3 || state.digestNetWorthDelta < 0.0 -> HealthStatus.WARNING
            else -> HealthStatus.HEALTHY
        }
        val debtLabel =
            if (!hasDebt) "Debt Free" else if (debtStatus == HealthStatus.CRITICAL) "High Debt" else "Active Debt"

        HealthKpiCard(
            title = "Debt Position",
            value = if (!hasDebt) formatter.formatOverview(0.0) else formatter.formatOverview(state.totalLiabilities),
            trendText = if (!hasDebt) "Zero liabilities" else String.format(
                Locale.US,
                "%.0f%% of assets",
                debtRatio * 100.0
            ),
            trendPositive = !hasDebt,
            healthStatus = debtStatus,
            healthLabel = debtLabel,
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
        )

        if (state.creditCards.isNotEmpty()) {
            val cu = state.creditUtilizationPct
            val cuStatus = when {
                cu < 30.0 -> HealthStatus.HEALTHY
                cu <= 60.0 -> HealthStatus.WARNING
                else -> HealthStatus.CRITICAL
            }
            HealthKpiCard(
                title = "Credit Usage",
                value = String.format(Locale.US, "%.1f%%", cu),
                trendText = when {
                    cu < 30.0 -> "Optimal (<30%)"
                    cu <= 60.0 -> "Moderate (<60%)"
                    else -> "Elevated utilization"
                },
                trendPositive = cu < 30.0,
                healthStatus = cuStatus,
                healthLabel = when (cuStatus) {
                    HealthStatus.HEALTHY -> "Low"
                    HealthStatus.WARNING -> "Moderate"
                    else -> "High"
                },
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
            )
        } else {
            HealthKpiCard(
                title = "Liquid Cash",
                value = formatter.formatOverview(state.liquidCash),
                trendText = "Cash & bank reserves",
                trendPositive = true,
                healthStatus = HealthStatus.HEALTHY,
                healthLabel = "Liquid",
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
            )
        }
    }
}
