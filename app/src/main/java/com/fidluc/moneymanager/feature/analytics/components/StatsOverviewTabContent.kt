package com.fidluc.moneymanager.feature.analytics.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.fidluc.moneymanager.BuildConfig
import com.fidluc.moneymanager.core.ui.components.FinanceCard
import com.fidluc.moneymanager.core.ui.components.SectionHeader
import com.fidluc.moneymanager.core.ui.help.HelpTopic
import com.fidluc.moneymanager.core.ui.help.InfoIconButton
import com.fidluc.moneymanager.core.ui.icons.ReceiptLong
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.core.utils.screenListContentPadding
import com.fidluc.moneymanager.feature.analytics.StatsOverviewUiState
import com.fidluc.moneymanager.ui.theme.financialColors
import java.util.Locale

/**
 * Overview Tab Content: Financial Health Scorecard, Net Worth summary,
 * 6-KPI Health Grid, Trading & Investment Intel, and Taxation shortcut.
 */
@Composable
fun StatsOverviewTabContent(
    modifier: Modifier = Modifier,
    state: StatsOverviewUiState,
    showTaxEntry: Boolean = BuildConfig.DEBUG,
    onSelectTrajectoryTimeframe: (com.fidluc.moneymanager.feature.analytics.TrendsTimeframe) -> Unit = {},
    onNavigateToTradingPnL: () -> Unit,
    onNavigateToTaxAndPnl: () -> Unit
) {
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors

    if (state.isLoading) {
        Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }

    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(16.dp),
        contentPadding = screenListContentPadding(hasFab = false),
        modifier = modifier.fillMaxSize()
    ) {
        item(key = "overview_monthly_digest") {
            MonthlyDigestCard(
                monthLabel = state.digestMonthLabel,
                income = state.digestIncome,
                expenses = state.digestExpenses,
                savingsRate = state.digestSavingsRate,
                netWorthDelta = state.digestNetWorthDelta,
                healthScore = state.healthScore,
                healthGrade = state.healthGrade,
                healthStatusLabel = state.healthStatusLabel,
                scoreBreakdown = state.scoreBreakdown,
                isMtdFallback = state.isMtdFallback
            )
        }

        item(key = "overview_net_worth_position") {
            NetWorthPositionCard(
                netWorth = state.netWorth,
                totalAssets = state.totalAssets,
                totalLiabilities = state.totalLiabilities,
                trajectory = state.netWorthTrajectory,
                trajectoryTimeframe = state.trajectoryTimeframe,
                onSelectTrajectoryTimeframe = onSelectTrajectoryTimeframe,
                formatter = formatter
            )
        }

        item(key = "overview_scorecard_header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                SectionHeader(
                    title = "Financial Health Scorecard",
                    badgeText = "Vital Indicators",
                    badgeColor = finColors.income,
                    modifier = Modifier.weight(1f)
                )
                InfoIconButton(
                    topic = HelpTopic.FINANCIAL_HEALTH_SCORECARD
                )
            }
        }

        item(key = "overview_kpi_row1") { OverviewKpiRowOne(state, formatter) }
        item(key = "overview_kpi_row2") { OverviewKpiRowTwo(state, formatter) }
        item(key = "overview_kpi_row3") { OverviewKpiRowThree(state, formatter) }

        if (state.swingClosedTradeCount > 0 || state.longTermHoldingCount > 0) {
            item(key = "overview_trading_header") {
                SectionHeader(
                    title = "Trading & Investment Intel",
                    badgeText = "Market Standing",
                    badgeColor = finColors.walletBlue
                )
            }

            item(key = "overview_trading_tiles") {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Max)
                ) {
                    val isSwingPositive = state.swingRealizedPnl >= 0.0
                    val swingPrefix =
                        if (isSwingPositive && state.swingRealizedPnl > 0.0) "+" else ""
                    val swingColor = if (isSwingPositive) finColors.income else finColors.expense

                    TradingIntelTile(
                        title = "Swing P&L",
                        primaryValue = "$swingPrefix${formatter.formatOverview(state.swingRealizedPnl)}",
                        subtitle = "${state.swingClosedTradeCount} closed trades",
                        valueColor = swingColor,
                        onClick = onNavigateToTradingPnL,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    )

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
                    val ltColor =
                        if ((ltCagr ?: 0.0) >= 0.0) finColors.income else finColors.expense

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
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    )
                }
            }
        }

        if (showTaxEntry) {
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
        }
    }
}
