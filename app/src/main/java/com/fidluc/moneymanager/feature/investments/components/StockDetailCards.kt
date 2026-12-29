package com.fidluc.moneymanager.feature.investments.components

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
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.core.utils.DateUtils
import com.fidluc.moneymanager.data.database.entity.CorporateActionEntity
import com.fidluc.moneymanager.data.database.entity.InvestmentTradeEntity
import com.fidluc.moneymanager.data.database.model.AggregatedHolding
import com.fidluc.moneymanager.data.database.model.BrokerLotBadge
import com.fidluc.moneymanager.data.database.model.CorporateActionType
import com.fidluc.moneymanager.data.database.model.TradeType
import com.fidluc.moneymanager.ui.theme.financialColors
import java.util.Locale
import kotlin.math.abs

@Composable
internal fun StockHeroCard(
    holding: AggregatedHolding?,
    isPositive: Boolean,
    returnPctStr: String,
    qtyStr: String,
    realizedPnl: Double = 0.0,
    totalDividends: Double = 0.0,
    totalReturn: Double = holding?.unrealizedPnl ?: 0.0,
    dateFormatPattern: String = "dd MMM yyyy",
    onEditLtpClick: () -> Unit
) {
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors
    val pnl = holding?.unrealizedPnl ?: 0.0
    val isNeutral = abs(pnl) <= 0.005
    val pnlColor = when {
        isNeutral -> MaterialTheme.colorScheme.onSurfaceVariant
        isPositive -> finColors.income
        else -> finColors.expense
    }
    val pnlText = when {
        isNeutral -> formatter.formatOverview(0.0)
        isPositive -> "+" + formatter.formatOverview(pnl)
        else -> formatter.formatOverview(pnl)
    }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f, fill = false)) {
                    Text(
                        text = "CURRENT VALUE",
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        letterSpacing = 0.5.sp
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = formatter.formatOverview(holding?.currentMarketValue ?: 0.0),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Invested: ${formatter.formatOverview(holding?.totalInvestedAmount ?: 0.0)} • $qtyStr Qty",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "UNREALIZED P&L",
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        letterSpacing = 0.5.sp
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = pnlText,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = pnlColor
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = pnlColor.copy(alpha = 0.12f)
                    ) {
                        Text(
                            text = returnPctStr,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = pnlColor,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            if (abs(realizedPnl) > 0.005 || totalDividends > 0.005) {
                Spacer(modifier = Modifier.height(10.dp))
                val parts = buildList {
                    if (abs(realizedPnl) > 0.005) {
                        val sign = if (realizedPnl > 0.0) "+" else ""
                        add("Realized: $sign${formatter.formatOverview(realizedPnl)}")
                    }
                    if (totalDividends > 0.005) {
                        add("Dividends: +${formatter.formatOverview(totalDividends)}")
                    }
                    val totalSign = if (totalReturn > 0.005) "+" else ""
                    val totalVal = if (abs(totalReturn) <= 0.005) 0.0 else totalReturn
                    add("Total Return: $totalSign${formatter.formatOverview(totalVal)}")
                }
                Text(
                    text = parts.joinToString(" • "),
                    style = MaterialTheme.typography.labelSmall,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f, fill = false)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "LTP: ",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = formatter.format(holding?.currentPrice ?: 0.0),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "(Avg: ${formatter.format(holding?.weightedAveragePrice ?: 0.0)})",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    val updatedAt = holding?.priceUpdatedAt ?: 0L
                    if (updatedAt > 0L) {
                        Text(
                            text = "Updated ${DateUtils.formatDate(updatedAt, dateFormatPattern)}",
                            style = MaterialTheme.typography.labelSmall,
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
                        )
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                OutlinedButton(
                    onClick = onEditLtpClick,
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier.height(32.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Edit,
                        contentDescription = null,
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Edit LTP", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
internal fun BrokerBadgeCard(
    badge: BrokerLotBadge,
    currentPrice: Double
) {
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors
    val lotCost = badge.quantity * badge.averageBuyPrice
    val lotMarketVal = badge.quantity * currentPrice
    val lotPnl = lotMarketVal - lotCost
    val lotReturnPct = if (lotCost > 0.0) (lotPnl / lotCost) * 100.0 else 0.0
    val lotPnlPositive = lotPnl >= 0.0
    val bQtyStr = formatter.formatQuantity(badge.quantity)

    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = badge.brokerName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = (if (lotPnlPositive) "+" else "") + formatter.formatOverview(lotPnl) +
                            String.format(Locale.US, " (%+.1f%%)", lotReturnPct),
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Bold,
                    color = if (lotPnlPositive) finColors.income else finColors.expense,
                    maxLines = 1
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "$bQtyStr Qty • Avg ${formatter.format(badge.averageBuyPrice)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "Val: ${formatter.formatOverview(lotMarketVal)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
internal fun CorporateActionCard(
    action: CorporateActionEntity,
    dateFormatPattern: String
) {
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors
    val isDividend = action.actionType == CorporateActionType.DIVIDEND
    val badgeColor = when (action.actionType) {
        CorporateActionType.DIVIDEND -> finColors.income
        CorporateActionType.STOCK_SPLIT -> MaterialTheme.colorScheme.primary
        CorporateActionType.BONUS_SHARES -> MaterialTheme.colorScheme.tertiary
        CorporateActionType.RIGHTS_ISSUE -> MaterialTheme.colorScheme.secondary
    }

    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = badgeColor.copy(alpha = 0.12f)
                    ) {
                        Text(
                            text = action.actionType.name.replace("_", " "),
                            style = MaterialTheme.typography.labelSmall,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = badgeColor,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = when (action.actionType) {
                            CorporateActionType.DIVIDEND -> "Payout: +${formatter.format(action.cashAmount)}"
                            CorporateActionType.STOCK_SPLIT -> "Split ${action.ratioNumerator.toInt()}:${action.ratioDenominator.toInt()}"
                            CorporateActionType.BONUS_SHARES -> "Bonus ${action.ratioNumerator.toInt()}:${action.ratioDenominator.toInt()} (+${if (action.quantityDelta % 1.0 == 0.0) action.quantityDelta.toLong() else action.quantityDelta} shares)"
                            CorporateActionType.RIGHTS_ISSUE -> "Rights Issue"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = formatter.titleMaxLines,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "${
                        DateUtils.formatDateWithTime(
                            action.timestamp,
                            dateFormatPattern,
                            "hh:mm a"
                        )
                    }${if (action.notes.isNotBlank()) " • ${action.notes}" else ""}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = formatter.subtitleMaxLines,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (isDividend && action.cashAmount > 0.0) {
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "+${formatter.formatOverview(action.cashAmount)}",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    color = finColors.income,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
internal fun StockTradeHistoryCard(
    trade: InvestmentTradeEntity,
    brokerName: String,
    dateFormatPattern: String,
    onClick: () -> Unit
) {
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors
    val isBuy = trade.tradeType == TradeType.BUY
    val orderQtyStr = formatter.formatQuantity(trade.quantity)

    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = (if (isBuy) MaterialTheme.colorScheme.primary else finColors.expense).copy(
                            alpha = 0.12f
                        )
                    ) {
                        Text(
                            text = trade.tradeType.name,
                            style = MaterialTheme.typography.labelSmall,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isBuy) MaterialTheme.colorScheme.primary else finColors.expense,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "$orderQtyStr Qty @ ${formatter.format(trade.entryPrice)}",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = formatter.titleMaxLines,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "$brokerName • ${
                        DateUtils.formatDateWithTime(
                            trade.exitTimestamp ?: trade.tradeTimestamp,
                            dateFormatPattern,
                            "hh:mm a"
                        )
                    }",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = formatter.subtitleMaxLines,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = formatter.format(trade.quantity * trade.entryPrice),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1
                )
                if (trade.totalCharges > 0.0) {
                    Text(
                        text = "Fees: -${formatter.format(trade.totalCharges)}",
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }
        }
    }
}
