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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import com.fidluc.moneymanager.core.ui.privacy.LocalDateFormat
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.core.utils.DateUtils
import com.fidluc.moneymanager.data.database.entity.InvestmentTradeEntity
import com.fidluc.moneymanager.data.database.model.TradeStatus
import com.fidluc.moneymanager.ui.theme.financialColors
import kotlin.math.abs
import kotlin.math.round

private const val MS_PER_DAY_LONG = 86_400_000L

private fun formatTwoDecimals(value: Double): String {
    val scaled = round(value * 100.0).toLong()
    val sign = if (scaled < 0L) "-" else ""
    val absScaled = abs(scaled)
    val whole = absScaled / 100L
    val frac = absScaled % 100L
    return buildString(12) {
        append(sign)
        append(whole)
        append('.')
        if (frac < 10L) append('0')
        append(frac)
    }
}

private fun formatSignedOneDecimalPercent(value: Double): String {
    val scaled = round(value * 10.0).toLong()
    val sign = if (value >= 0.0) "+" else "-"
    val absScaled = abs(scaled)
    val whole = absScaled / 10L
    val tenths = absScaled % 10L
    return buildString(8) {
        append(sign)
        append(whole)
        append('.')
        append(tenths)
        append('%')
    }
}

@Composable
fun SwingTradeCard(
    modifier: Modifier = Modifier,
    trade: InvestmentTradeEntity,
    brokerName: String,
    onClickTrade: () -> Unit,
    onCloseTrade: () -> Unit
) {
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors
    val isClosed = trade.tradeStatus == TradeStatus.CLOSED
    val isProfit = if (isClosed) trade.netPnl >= 0.0 else trade.grossPnl >= 0.0
    val qtyStr = if (trade.quantity % 1.0 == 0.0) {
        trade.quantity.toLong().toString()
    } else {
        formatTwoDecimals(trade.quantity)
    }

    val holdingDays = if (isClosed && trade.exitTimestamp != null) {
        maxOf(1L, (trade.exitTimestamp - trade.tradeTimestamp) / MS_PER_DAY_LONG)
    } else {
        0L
    }
    val isLongTerm = isClosed && holdingDays > 365L

    val investedAmount = trade.quantity * trade.entryPrice
    val netPnl = if (isClosed) trade.netPnl else trade.grossPnl
    val returnPct = if (investedAmount > 0.0) (netPnl / investedAmount) * 100.0 else 0.0

    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
        modifier = modifier
            .fillMaxWidth()
            .clickable { onClickTrade() }
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            // Header: Symbol, Broker Badge, Status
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
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Text(
                            text = brokerName,
                            style = MaterialTheme.typography.labelSmall,
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                                .widthIn(max = 130.dp),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (isClosed && trade.exitTimestamp != null) {
                        val taxColor = if (isLongTerm) finColors.income else finColors.walletBlue
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = taxColor.copy(alpha = 0.12f)
                        ) {
                            Text(
                                text = if (isLongTerm) "Long-term" else "Short-term",
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                color = taxColor,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                                maxLines = 1
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = if (isClosed) MaterialTheme.colorScheme.surfaceVariant else finColors.gold.copy(
                            alpha = 0.15f
                        )
                    ) {
                        Text(
                            text = if (isClosed) "CLOSED" else "OPEN",
                            style = MaterialTheme.typography.labelSmall,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isClosed) MaterialTheme.colorScheme.onSurfaceVariant else finColors.gold,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                            maxLines = 1
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Body: 2-Column Balanced Metric Grid
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Left Column: Execution Metrics
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "$qtyStr Qty • Entry: ${formatter.formatOverview(trade.entryPrice)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = formatter.subtitleMaxLines,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    if (isClosed && trade.exitPrice > 0.0) {
                        Text(
                            text = "Exit: ${formatter.formatOverview(trade.exitPrice)} • Invested: ${
                                formatter.formatOverview(
                                    investedAmount
                                )
                            }",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = formatter.subtitleMaxLines,
                            overflow = TextOverflow.Ellipsis
                        )
                    } else {
                        Text(
                            text = "Invested: ${formatter.formatOverview(investedAmount)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = formatter.subtitleMaxLines,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (trade.totalCharges > 0.0) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "Charges: -${formatter.formatOverview(trade.totalCharges)}",
                            style = MaterialTheme.typography.labelSmall,
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = formatter.subtitleMaxLines,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.width(12.dp))

                // Right Column: P&L or Exit Action
                Column(horizontalAlignment = Alignment.End) {
                    if (isClosed) {
                        Text(
                            text = (if (isProfit) "+" else "") + formatter.formatOverview(trade.netPnl),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (isProfit) finColors.income else finColors.expense,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = (if (isProfit) finColors.income else finColors.expense).copy(
                                alpha = 0.12f
                            )
                        ) {
                            Text(
                                text = formatSignedOneDecimalPercent(returnPct),
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isProfit) finColors.income else finColors.expense,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                                maxLines = 1
                            )
                        }
                    } else {
                        OutlinedButton(
                            onClick = onCloseTrade,
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.primary),
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier.height(32.dp)
                        ) {
                            Text(
                                "Exit Trade",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Subtle Footer: Date + Tap for Contract Note
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val dateFormatPattern = LocalDateFormat.current
                val dateLabel = if (isClosed && trade.exitTimestamp != null) {
                    "${
                        DateUtils.formatDate(
                            trade.exitTimestamp,
                            dateFormatPattern
                        )
                    } • Held ${holdingDays}d"
                } else {
                    "Entered ${DateUtils.formatDate(trade.tradeTimestamp, dateFormatPattern)}"
                }
                Text(
                    text = dateLabel,
                    style = MaterialTheme.typography.labelSmall,
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "Contract Note",
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 10.sp,
                        maxLines = 1,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.width(2.dp))
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(12.dp)
                    )
                }
            }
        }
    }
}
