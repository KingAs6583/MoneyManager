package com.fidluc.moneymanager.feature.investments.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.core.ui.components.NetWorthSummaryCard
import com.fidluc.moneymanager.core.ui.components.StatCard
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.core.ui.privacy.LocalSettingsActions
import com.fidluc.moneymanager.core.utils.screenListContentPadding
import com.fidluc.moneymanager.data.database.entity.DepreciationScheduleEntity
import com.fidluc.moneymanager.feature.investments.InvestmentsOverviewTabUiState
import com.fidluc.moneymanager.ui.theme.financialColors

@Composable
fun InvestmentsOverviewTab(
    state: InvestmentsOverviewTabUiState,
    onApproveDepreciation: (DepreciationScheduleEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    val formatter = LocalFinancialPrivacyFormatter.current
    val settingsActions = LocalSettingsActions.current
    val finColors = MaterialTheme.financialColors

    // Memoize proportional wealth distribution calculations to avoid churn on recompositions
    val (cashVal, physicalVal, portfolioVal, cashPct, physicalPct, portfolioPct) = remember(
        state.totalPhysicalAssetValue,
        state.totalPortfolioValue,
        state.totalAssets
    ) {
        val physical = state.totalPhysicalAssetValue
        val portfolio = state.totalPortfolioValue
        val cash = (state.totalAssets - portfolio - physical).coerceAtLeast(0.0)
        val total = (cash + physical + portfolio).coerceAtLeast(1.0)
        val cPct = ((cash / total) * 100).toInt()
        val phPct = ((physical / total) * 100).toInt()
        val poPct = ((portfolio / total) * 100).toInt()
        Tuple6(cash, physical, portfolio, cPct, phPct, poPct)
    }

    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(14.dp),
        contentPadding = screenListContentPadding(hasFab = true),
        modifier = modifier.fillMaxSize()
    ) {
        // Hero Net Worth Card
        item {
            NetWorthSummaryCard(
                netWorth = state.netWorth,
                totalAssets = state.totalAssets,
                totalLiabilities = state.totalLiabilities,
                privacyMode = formatter.mode,
                onToggleMask = {
                    settingsActions.togglePrivacyMode()
                },
                modifier = Modifier.fillMaxWidth()
            )
        }

        // Proportional Wealth Distribution Bar
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(
                    1.dp,
                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "WEALTH DISTRIBUTION",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = finColors.income,
                            letterSpacing = 1.sp
                        )
                        Text(
                            text = "${formatter.formatOverview(state.totalAssets)} total",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))

                    // Multi-Segment Progress Track
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(12.dp)
                            .clip(RoundedCornerShape(6.dp))
                    ) {
                        if (cashPct > 0) {
                            Box(
                                modifier = Modifier
                                    .weight(cashPct.toFloat())
                                    .fillMaxSize()
                            ) {
                                Surface(
                                    color = finColors.walletBlue,
                                    modifier = Modifier.fillMaxSize()
                                ) {}
                            }
                        }
                        if (physicalPct > 0) {
                            Box(modifier = Modifier
                                .weight(physicalPct.toFloat())
                                .fillMaxSize()) {
                                Surface(
                                    color = finColors.gold,
                                    modifier = Modifier.fillMaxSize()
                                ) {}
                            }
                        }
                        if (portfolioPct > 0) {
                            Box(modifier = Modifier
                                .weight(portfolioPct.toFloat())
                                .fillMaxSize()) {
                                Surface(
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.fillMaxSize()
                                ) {}
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // Legend Badges
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // Cash Badge
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = finColors.walletBlue.copy(alpha = 0.10f),
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(
                                modifier = Modifier.padding(
                                    horizontal = 8.dp,
                                    vertical = 6.dp
                                )
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        modifier = Modifier
                                            .size(6.dp)
                                            .clip(RoundedCornerShape(3.dp))
                                            .background(finColors.walletBlue)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        "Cash $cashPct%",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = finColors.walletBlue,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 10.sp
                                    )
                                }
                                Text(
                                    formatter.formatOverview(cashVal),
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        // Physical Badge
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = finColors.gold.copy(alpha = 0.10f),
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(
                                modifier = Modifier.padding(
                                    horizontal = 8.dp,
                                    vertical = 6.dp
                                )
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        modifier = Modifier
                                            .size(6.dp)
                                            .clip(RoundedCornerShape(3.dp))
                                            .background(finColors.gold)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        "Physical $physicalPct%",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = finColors.gold,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 10.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    formatter.formatOverview(physicalVal),
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        // Stocks Badge
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.10f),
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(
                                modifier = Modifier.padding(
                                    horizontal = 8.dp,
                                    vertical = 6.dp
                                )
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        modifier = Modifier
                                            .size(6.dp)
                                            .clip(RoundedCornerShape(3.dp))
                                            .background(MaterialTheme.colorScheme.primary)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        "Shares $portfolioPct%",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 10.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    formatter.formatOverview(portfolioVal),
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }

        // Pending Depreciation Alert Banner
        if (state.pendingDepreciationReviews.isNotEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, finColors.gold, RoundedCornerShape(16.dp))
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "PENDING DEPRECIATION RUNS",
                            style = MaterialTheme.typography.labelSmall,
                            color = finColors.gold,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.sp
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        state.pendingDepreciationReviews.forEach { schedule ->
                            val assetName =
                                state.capitalizedAssets.find { it.assetId == schedule.assetId }?.name
                                    ?: "Asset #${schedule.assetId}"
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "$assetName • Month #${schedule.periodIndex}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "Amortization: ${formatter.format(schedule.depreciationAmount)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Button(
                                    onClick = { onApproveDepreciation(schedule) },
                                    colors = ButtonDefaults.buttonColors(containerColor = finColors.income),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.height(34.dp)
                                ) {
                                    Icon(
                                        Icons.Default.Check,
                                        contentDescription = "Approve",
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Post", fontSize = 11.sp)
                                }
                            }
                        }
                    }
                }
            }
        }

        // 2x2 Quick Metrics Grid
        item {
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                StatCard(
                    title = "Liquid Cash & Bank",
                    value = formatter.formatOverview(cashVal),
                    containerColor = finColors.walletBlue.copy(alpha = 0.12f),
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                StatCard(
                    title = "Physical Assets",
                    value = formatter.formatOverview(physicalVal),
                    containerColor = finColors.gold.copy(alpha = 0.12f),
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        item {
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                StatCard(
                    title = "Portfolio Value",
                    value = formatter.formatOverview(portfolioVal),
                    containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                StatCard(
                    title = "Total Debts",
                    value = formatter.formatOverview(state.totalLiabilities),
                    containerColor = finColors.rose.copy(alpha = 0.12f),
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

private data class Tuple6<A, B, C, D, E, F>(
    val a: A, val b: B, val c: C, val d: D, val e: E, val f: F
)
