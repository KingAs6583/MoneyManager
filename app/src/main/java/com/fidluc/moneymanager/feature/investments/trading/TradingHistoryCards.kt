package com.fidluc.moneymanager.feature.investments.trading.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DividerDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.core.ui.icons.ArrowDropDown
import com.fidluc.moneymanager.core.ui.icons.ArrowDropUp
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.core.utils.DateUtils
import com.fidluc.moneymanager.core.utils.formatFixed
import com.fidluc.moneymanager.data.database.entity.InvestmentTradeEntity
import com.fidluc.moneymanager.data.database.model.IntentTag
import com.fidluc.moneymanager.data.database.model.TradeStatus
import com.fidluc.moneymanager.data.database.model.TradeType
import com.fidluc.moneymanager.feature.investments.trading.TradingAnalyticsData
import com.fidluc.moneymanager.ui.theme.financialColors
import com.fidluc.moneymanager.ui.theme.financialTypography

private const val DAY_IN_MILLIS = 86_400_000L

@Composable
internal fun TradingHeroCard(
    timeframeLabel: String,
    analytics: TradingAnalyticsData
) {
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors
    val isProf = analytics.netRealizedPnl >= 0.0

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Text(
                text = "REALIZED IN-POCKET NET P&L • ${timeframeLabel.uppercase()}",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                letterSpacing = 0.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = (if (isProf) "+" else "") + formatter.format(analytics.netRealizedPnl),
                style = MaterialTheme.typography.headlineMedium.copy(fontSize = 28.sp),
                fontWeight = FontWeight.Bold,
                color = if (isProf) finColors.income else finColors.expense,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = if (analytics.hasLongTermSellsInRealized) {
                    "Swing P&L includes entry + exit fees • Long-term sells reflect sell-side fees only"
                } else {
                    "Net profit credited after entry & exit STT, exchange fees & brokerages"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(14.dp))
            HorizontalDivider(color = DividerDefaults.color.copy(alpha = 0.4f))
            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1.1f)) {
                    Text(
                        text = "Gross Realized",
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    val isGrossProf = analytics.grossRealizedPnl >= 0.0
                    Text(
                        text = (if (isGrossProf) "+" else "") + formatter.formatOverview(analytics.grossRealizedPnl),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (isGrossProf) finColors.income else finColors.expense,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Realized Charges",
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = formatter.formatNegativeOverview(analytics.realizedChargesPaid),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = finColors.expense,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Column(
                    modifier = Modifier.weight(0.9f),
                    horizontalAlignment = Alignment.End
                ) {
                    Text(
                        text = "Charges Drag",
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    val dragVal = analytics.chargesDragPct
                    val dragStr = when {
                        dragVal == null -> "N/A"
                        dragVal > 0.0 -> "${formatFixed(dragVal, 1)}%"
                        else -> "0.0%"
                    }
                    Text(
                        text = dragStr,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = when {
                            dragVal == null -> finColors.expense
                            dragVal > 20.0 -> finColors.expense
                            dragVal > 10.0 -> finColors.gold
                            else -> MaterialTheme.colorScheme.onSurface
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (analytics.nonRealizedChargesPaid > 0.0) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Open / buy order fees excluded from realized P&L: -${
                        formatter.formatOverview(
                            analytics.nonRealizedChargesPaid
                        )
                    }",
                    style = MaterialTheme.typography.labelSmall,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
internal fun TradingEdgeCard(analytics: TradingAnalyticsData) {
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors

    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = "TRADING EDGE & DISCIPLINE",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                letterSpacing = 0.5.sp
            )
            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Profit Factor",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    val pfStr = if (analytics.profitFactor.isInfinite()) "∞"
                    else "${formatFixed(analytics.profitFactor, 2)}x"
                    Text(
                        text = pfStr,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = when {
                            analytics.profitFactor >= 1.5 -> finColors.income
                            analytics.profitFactor >= 1.0 -> finColors.gold
                            else -> finColors.coral
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Gross Wins / Losses",
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.End
                ) {
                    Text(
                        text = "Payoff Ratio",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    val payoffStr = if (analytics.payoffRatio.isInfinite()) "∞"
                    else "${formatFixed(analytics.payoffRatio, 2)}:1"
                    Text(
                        text = payoffStr,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (analytics.payoffRatio >= 1.5) finColors.income else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Avg Win / Avg Loss",
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider(color = DividerDefaults.color.copy(alpha = 0.25f))
            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Win Rate",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    val totalClosed =
                        analytics.winningCount + analytics.losingCount + analytics.breakevenCount
                    val winRateStr = if (totalClosed > 0) {
                        "${formatFixed(analytics.winRatePct, 1)}%"
                    } else "-"
                    Text(
                        text = winRateStr,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = when {
                            totalClosed == 0 -> MaterialTheme.colorScheme.onSurfaceVariant
                            analytics.winRatePct >= 50.0 -> finColors.income
                            else -> finColors.coral
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (analytics.breakevenCount > 0) {
                            "${analytics.winningCount}W / ${analytics.losingCount}L / ${analytics.breakevenCount}E"
                        } else {
                            "${analytics.winningCount}W / ${analytics.losingCount}L"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.End
                ) {
                    Text(
                        text = "Avg Holding Duration",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    val holdingStr = when {
                        !analytics.hasMeasuredHoldingDuration -> "N/A"
                        analytics.avgHoldingDays <= 0.0 -> "Intraday"
                        analytics.avgHoldingDays < 1.0 -> "${
                            formatFixed(
                                analytics.avgHoldingDays * 24.0,
                                1
                            )
                        } Hrs"

                        else -> "${formatFixed(analytics.avgHoldingDays, 1)} Days"
                    }
                    Text(
                        text = holdingStr,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${analytics.closedTradesCount} Closed Trades",
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            val bestTrade = analytics.bestTrade
            val worstTrade = analytics.worstTrade
            if ((bestTrade != null && bestTrade.netPnl > 0.0) || (worstTrade != null && worstTrade.netPnl < 0.0)) {
                Spacer(modifier = Modifier.height(10.dp))
                HorizontalDivider(color = DividerDefaults.color.copy(alpha = 0.25f))
                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (bestTrade != null && bestTrade.netPnl > 0.0) {
                        Text(
                            text = "Best: ${bestTrade.symbol} (+${formatter.formatOverview(bestTrade.netPnl)})",
                            style = MaterialTheme.typography.labelSmall,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = finColors.income,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                    } else {
                        Spacer(modifier = Modifier.width(1.dp))
                    }

                    if (worstTrade != null && worstTrade.netPnl < 0.0) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Worst: ${worstTrade.symbol} (${
                                formatter.formatOverview(
                                    worstTrade.netPnl
                                )
                            })",
                            style = MaterialTheme.typography.labelSmall,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = finColors.expense,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun TradingHistoryTradeCard(
    trade: InvestmentTradeEntity,
    brokerName: String,
    onCardClick: () -> Unit,
    onExitTradeClick: () -> Unit
) {
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors
    val isBuy = trade.tradeType == TradeType.BUY
    val isSell = trade.tradeType == TradeType.SELL
    val isSwing = trade.tradeType == TradeType.SWING || trade.intentTag == IntentTag.TRADING
    val isClosed = trade.tradeStatus == TradeStatus.CLOSED
    val isBreakeven = isClosed && !isBuy && kotlin.math.abs(trade.netPnl) <= 0.005
    val isProfTrade = trade.netPnl > 0.005

    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onCardClick)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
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
                        text = trade.symbol,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = formatter.titleMaxLines,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Text(
                            text = brokerName,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            maxLines = formatter.subtitleMaxLines,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = when {
                        !isClosed -> finColors.gold.copy(alpha = 0.15f)
                        isBuy -> MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                        isBreakeven -> MaterialTheme.colorScheme.surfaceVariant
                        isProfTrade -> finColors.income.copy(alpha = 0.12f)
                        else -> finColors.expense.copy(alpha = 0.12f)
                    }
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Icon(
                            imageVector = when {
                                !isClosed -> Icons.Default.Star
                                isBuy -> Icons.Default.Add
                                isProfTrade -> Icons.Filled.ArrowDropUp
                                else -> Icons.Filled.ArrowDropDown
                            },
                            contentDescription = null,
                            tint = when {
                                !isClosed -> finColors.gold
                                isBuy -> MaterialTheme.colorScheme.primary
                                isBreakeven -> MaterialTheme.colorScheme.onSurfaceVariant
                                isProfTrade -> finColors.income
                                else -> finColors.expense
                            },
                            modifier = Modifier.size(13.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = when {
                                !isClosed -> "OPEN SWING"
                                isBuy -> "BUY"
                                isBreakeven -> "EVEN"
                                isProfTrade -> "WIN"
                                else -> "LOSS"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            color = when {
                                !isClosed -> finColors.gold
                                isBuy -> MaterialTheme.colorScheme.primary
                                isBreakeven -> MaterialTheme.colorScheme.onSurfaceVariant
                                isProfTrade -> finColors.income
                                else -> finColors.expense
                            }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            val qtyStr = formatter.formatQuantity(trade.quantity)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f, fill = false)) {
                    val actionPrefix = when {
                        isBuy -> "Bought @"
                        isSell -> "Sold @"
                        else -> "Entry @"
                    }
                    val actionPrice =
                        if (isSell && trade.exitPrice > 0.0) trade.exitPrice else trade.entryPrice
                    Text(
                        text = "$qtyStr Shares • $actionPrefix ${formatter.format(actionPrice)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (isClosed && isSwing && trade.exitPrice > 0.0) {
                        Text(
                            text = "Exited @ ${formatter.format(trade.exitPrice)}",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    } else if (isSell && trade.entryPrice > 0.0) {
                        Text(
                            text = "Avg Cost: ${formatter.format(trade.entryPrice)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.width(10.dp))

                if (isBuy) {
                    Column(horizontalAlignment = Alignment.End) {
                        val totalOutflow = trade.quantity * trade.entryPrice + trade.totalCharges
                        Text(
                            text = formatter.format(totalOutflow),
                            style = MaterialTheme.financialTypography.medium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.End,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Total Outflow",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.End,
                            maxLines = 1
                        )
                    }
                } else if (isClosed) {
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = (if (isProfTrade) "+" else "") + formatter.format(trade.netPnl),
                            style = MaterialTheme.financialTypography.medium,
                            fontWeight = FontWeight.Bold,
                            color = when {
                                isBreakeven -> MaterialTheme.colorScheme.onSurfaceVariant
                                isProfTrade -> finColors.income
                                else -> finColors.expense
                            },
                            textAlign = TextAlign.End,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (trade.totalCharges > 0.0) {
                            val chargesPrefix =
                                if (isSell && trade.intentTag == IntentTag.LONG_TERM) {
                                    "Sell-side charges:"
                                } else {
                                    "Charges:"
                                }
                            Text(
                                text = "$chargesPrefix -${formatter.format(trade.totalCharges)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = finColors.expense.copy(alpha = 0.8f),
                                textAlign = TextAlign.End,
                                maxLines = 1
                            )
                        }
                    }
                } else {
                    OutlinedButton(
                        onClick = onExitTradeClick,
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.height(32.dp)
                    ) {
                        Text(
                            text = "Exit Trade",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))
            val holdingDurationStr =
                if (isClosed && isSwing && trade.exitTimestamp != null && trade.exitTimestamp >= trade.tradeTimestamp) {
                    val elapsedMillis = trade.exitTimestamp - trade.tradeTimestamp
                    val isSameCalendarDay =
                        DateUtils.formatDate(trade.tradeTimestamp) ==
                                DateUtils.formatDate(trade.exitTimestamp)
                    when {
                        isSameCalendarDay && elapsedMillis < DAY_IN_MILLIS -> " • Intraday"
                        elapsedMillis < DAY_IN_MILLIS -> " • Overnight"
                        else -> " • Held ${elapsedMillis / DAY_IN_MILLIS}d"
                    }
                } else ""
            Text(
                text = "${DateUtils.formatDateTime(trade.exitTimestamp ?: trade.tradeTimestamp)}$holdingDurationStr",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
