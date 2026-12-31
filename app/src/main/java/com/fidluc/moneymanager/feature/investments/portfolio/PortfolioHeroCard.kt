package com.fidluc.moneymanager.feature.investments.portfolio

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DividerDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.core.ui.privacy.FinancialPrivacyFormatter
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.core.utils.formatFixedSigned
import com.fidluc.moneymanager.feature.investments.PortfolioChip
import com.fidluc.moneymanager.feature.investments.PortfolioMetricsUiState
import com.fidluc.moneymanager.ui.theme.financialColors
import kotlin.math.abs

/**
 * Modern minimalist-style hero card displaying portfolio total value, invested amount, and P&L breakdown.
 */
@Composable
fun PortfolioHeroCard(
    modifier: Modifier = Modifier,
    metrics: PortfolioMetricsUiState,
    selectedChip: PortfolioChip,
    equityCount: Int,
    mutualFundCount: Int,
    fixedIncomeCount: Int = 0,
    formatter: FinancialPrivacyFormatter = LocalFinancialPrivacyFormatter.current,
    onNavigateToTradingPnL: () -> Unit,
    onRecordTradeClick: (() -> Unit)? = null,
    activeValue: Double? = null,
    activeInvested: Double? = null,
    activePnl: Double? = null,
    activeTitle: String? = null,
    stockValue: Double = 0.0,
    mfValue: Double = 0.0,
    fixedIncomeValue: Double = 0.0,
    openSwingCapital: Double = 0.0
) {
    val finColors = MaterialTheme.financialColors

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            1.dp,
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
        ),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            if (selectedChip != PortfolioChip.TRADING) {
                val displayValue = activeValue ?: metrics.totalPortfolioValue
                val displayInvested = activeInvested ?: metrics.totalInvestedAmount
                val displayPnl = activePnl ?: metrics.totalUnrealizedPnl
                val displayTitle = activeTitle ?: when (selectedChip) {
                    PortfolioChip.HOLDINGS -> "STOCKS & ETFS VALUE"
                    PortfolioChip.MUTUAL_FUNDS -> "MUTUAL FUNDS VALUE"
                    PortfolioChip.FIXED_INCOME -> "FIXED INCOME VALUE"
                    else -> "PORTFOLIO VALUE"
                }

                // Wealth & Holdings Hero - Modern Minimalist Style
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Column(modifier = Modifier.weight(1f, fill = false)) {
                        Text(
                            text = displayTitle,
                            style = MaterialTheme.typography.labelSmall,
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            letterSpacing = 0.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = formatter.formatOverview(displayValue),
                            style = MaterialTheme.typography.titleLarge.copy(fontSize = 20.sp),
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    Column(horizontalAlignment = Alignment.End) {
                        val isNeutral = abs(displayPnl) <= 0.005
                        val isPositive = displayPnl > 0.005
                        val pnlColor = when {
                            isNeutral -> MaterialTheme.colorScheme.onSurfaceVariant
                            isPositive -> finColors.income
                            else -> finColors.expense
                        }
                        val returnPct = if (displayInvested > 0.0) {
                            (displayPnl / displayInvested) * 100.0
                        } else 0.0
                        val pnlText = when {
                            isNeutral -> formatter.formatOverview(0.0)
                            isPositive -> formatter.formatSignedOverview(displayPnl)
                            else -> formatter.formatOverview(displayPnl)
                        }
                        val pctText = if (abs(returnPct) <= 0.005) {
                            "0.00%"
                        } else {
                            "${formatFixedSigned(returnPct, 2)}%"
                        }
                        Text(
                            text = if (selectedChip == PortfolioChip.FIXED_INCOME) "ACCRUED INTEREST" else "UNREALIZED P&L",
                            style = MaterialTheme.typography.labelSmall,
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            letterSpacing = 0.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.End
                        ) {
                            Text(
                                text = pnlText,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = pnlColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Surface(
                                shape = RoundedCornerShape(4.dp),
                                color = pnlColor.copy(alpha = 0.12f)
                            ) {
                                Text(
                                    text = pctText,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = pnlColor,
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                HorizontalDivider(color = DividerDefaults.color.copy(alpha = 0.35f))
                Spacer(modifier = Modifier.height(8.dp))

                // Sub-metrics: Invested Amount & Scrip Count
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f, fill = false)
                    ) {
                        Text(
                            text = "Invested: ",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = formatter.formatOverview(displayInvested),
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    val countParts = buildList {
                        when (selectedChip) {
                            PortfolioChip.HOLDINGS -> if (equityCount > 0) add("$equityCount Stocks/ETFs")
                            PortfolioChip.MUTUAL_FUNDS -> if (mutualFundCount > 0) add("$mutualFundCount Funds")
                            PortfolioChip.FIXED_INCOME -> if (fixedIncomeCount > 0) add("$fixedIncomeCount Positions")
                            else -> {
                                if (equityCount > 0) add("$equityCount Stocks")
                                if (mutualFundCount > 0) add("$mutualFundCount MFs")
                                if (fixedIncomeCount > 0) add("$fixedIncomeCount Fixed Inc")
                            }
                        }
                    }
                    val subtitle =
                        if (countParts.isNotEmpty()) countParts.joinToString(" • ") else "$equityCount Stocks • $mutualFundCount MFs"
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                val totalAssetVal = stockValue + mfValue + fixedIncomeValue
                if (totalAssetVal > 0.0) {
                    val stockPct = ((stockValue / totalAssetVal) * 100).toInt()
                    val mfPct = ((mfValue / totalAssetVal) * 100).toInt()
                    val fiPct = (100 - stockPct - mfPct).coerceAtLeast(0)

                    Spacer(modifier = Modifier.height(10.dp))

                    // Proportional Securities Allocation Bar
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp))
                    ) {
                        if (stockPct > 0) {
                            Box(
                                modifier = Modifier
                                    .weight(stockPct.toFloat())
                                    .fillMaxSize()
                                    .background(MaterialTheme.colorScheme.primary)
                            )
                        }
                        if (mfPct > 0) {
                            Box(
                                modifier = Modifier
                                    .weight(mfPct.toFloat())
                                    .fillMaxSize()
                                    .background(finColors.walletBlue)
                            )
                        }
                        if (fiPct > 0) {
                            Box(
                                modifier = Modifier
                                    .weight(fiPct.toFloat())
                                    .fillMaxSize()
                                    .background(finColors.gold)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    // Legend Badges
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (stockPct > 0) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primary)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "Stocks $stockPct%",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        if (mfPct > 0) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(finColors.walletBlue)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "MFs $mfPct%",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        if (fiPct > 0) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(finColors.gold)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "Fixed Inc $fiPct%",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            } else {
                // Swing Trading Performance Hero
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Column(modifier = Modifier.weight(1f, fill = false)) {
                        Text(
                            text = "REALIZED NET P&L",
                            style = MaterialTheme.typography.labelSmall,
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            letterSpacing = 0.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        val isNeutral = abs(metrics.tradingNetPnl) <= 0.005
                        val isProf = metrics.tradingNetPnl > 0.005
                        Text(
                            text = when {
                                isNeutral -> formatter.formatOverview(0.0)
                                isProf -> formatter.formatSignedOverview(metrics.tradingNetPnl)
                                else -> formatter.formatOverview(metrics.tradingNetPnl)
                            },
                            style = MaterialTheme.typography.titleLarge.copy(fontSize = 20.sp),
                            fontWeight = FontWeight.Bold,
                            color = when {
                                isNeutral -> MaterialTheme.colorScheme.onSurfaceVariant
                                isProf -> finColors.income
                                else -> finColors.expense
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    Column(horizontalAlignment = Alignment.End) {
                        val breakevenCount =
                            (metrics.closedSwingTradesCount - metrics.winningTradesCount - metrics.losingTradesCount).coerceAtLeast(
                                0
                            )
                        val totalCompleted = metrics.closedSwingTradesCount
                            .takeIf { it > 0 }
                            ?: (metrics.winningTradesCount + metrics.losingTradesCount)
                        val winRate =
                            if (totalCompleted > 0) (metrics.winningTradesCount * 100 / totalCompleted) else 0
                        Text(
                            text = "WIN RATE",
                            style = MaterialTheme.typography.labelSmall,
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            letterSpacing = 0.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.End
                        ) {
                            Text(
                                text = "$winRate%",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Surface(
                                shape = RoundedCornerShape(4.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant
                            ) {
                                val recordLabel = if (breakevenCount > 0) {
                                    "${metrics.winningTradesCount}W / ${metrics.losingTradesCount}L / ${breakevenCount}BE"
                                } else {
                                    "${metrics.winningTradesCount}W / ${metrics.losingTradesCount}L"
                                }
                                Text(
                                    text = recordLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                HorizontalDivider(color = DividerDefaults.color.copy(alpha = 0.35f))
                Spacer(modifier = Modifier.height(8.dp))

                // Sub-metrics: Realized Charges Paid & Open Positions / Capital
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f, fill = false)
                    ) {
                        Text(
                            text = "Realized Charges: ",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = formatter.formatNegativeOverview(metrics.tradingChargesPaid),
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Bold,
                            color = finColors.expense,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    val openLabel = if (openSwingCapital > 0.0) {
                        "Open: ${metrics.openSwingTradesCount} (${
                            formatter.formatOverview(
                                openSwingCapital
                            )
                        })"
                    } else {
                        "Open: ${metrics.openSwingTradesCount} Active"
                    }
                    Text(
                        text = openLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "View Full P&L & Analytics →",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = finColors.walletBlue,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .clickable { onNavigateToTradingPnL() }
                )

                if (onRecordTradeClick != null) {
                    Text(
                        text = "+ Record Trade",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        softWrap = false,
                        modifier = Modifier.clickable { onRecordTradeClick.invoke() }
                    )
                }
            }
        }
    }
}
