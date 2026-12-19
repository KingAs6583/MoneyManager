package com.fidluc.moneymanager.feature.investments

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.DividerDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.core.ui.privacy.LocalDateFormat
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.core.utils.DateUtils
import com.fidluc.moneymanager.data.database.entity.InvestmentTradeEntity
import com.fidluc.moneymanager.data.database.model.IntentTag
import com.fidluc.moneymanager.data.database.model.TradeStatus
import com.fidluc.moneymanager.domain.investment.TradeReversalAndEditEngine
import com.fidluc.moneymanager.ui.theme.financialColors
import com.fidluc.moneymanager.ui.theme.financialTypography

/**
 * Modern minimalist-style Contract Note BottomSheet detailing trade execution and itemized statutory fees.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TradeContractNoteScreen(
    modifier: Modifier = Modifier,
    trade: InvestmentTradeEntity,
    brokerName: String,
    onNavigateBack: () -> Unit,
    onNavigateToTradingPnL: () -> Unit = {},
    onEditTrade: ((InvestmentTradeEntity) -> Unit)? = null
) {
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors
    val dateFormatPattern = LocalDateFormat.current

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text("Contract Note - ${trade.symbol}") },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .padding(innerPadding)
                .imePadding()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 8.dp)
                ) {
                    // Header
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 8.dp)
                        ) {
                            Text(
                                text = trade.symbol,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = trade.companyName.ifBlank { trade.symbol },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (trade.intentTag == IntentTag.TRADING) finColors.gold.copy(
                                alpha = 0.15f
                            ) else MaterialTheme.colorScheme.primary.copy(
                                alpha = 0.15f
                            )
                        ) {
                            Text(
                                text = if (trade.intentTag == IntentTag.TRADING) "SWING TRADE" else "DELIVERY",
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (trade.intentTag == IntentTag.TRADING) finColors.gold else MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // Sub-details
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Demat: $brokerName",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = DateUtils.formatDateWithTime(
                                trade.exitTimestamp ?: trade.tradeTimestamp,
                                dateFormatPattern,
                                "hh:mm a"
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                    HorizontalDivider(color = DividerDefaults.color.copy(alpha = 0.5f))
                    Spacer(modifier = Modifier.height(14.dp))

                    // Pricing & Quantities
                    Text(
                        text = "EXECUTION DETAILS",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp
                    )
                    Spacer(modifier = Modifier.height(8.dp))

                    ContractNoteRow(label = "Order Type", value = trade.tradeType.name)
                    ContractNoteRow(label = "Executed Quantity", value = "${trade.quantity}")
                    if (trade.tradeStatus == TradeStatus.CLOSED && trade.exitTimestamp != null && trade.exitTimestamp > trade.tradeTimestamp) {
                        ContractNoteRow(
                            label = "Acquisition Date",
                            value = DateUtils.formatDateWithTime(
                                trade.tradeTimestamp,
                                dateFormatPattern,
                                "hh:mm a"
                            )
                        )
                        ContractNoteRow(
                            label = "Execution Date",
                            value = DateUtils.formatDateWithTime(
                                trade.exitTimestamp,
                                dateFormatPattern,
                                "hh:mm a"
                            )
                        )
                    }
                    ContractNoteRow(
                        label = "Entry / Buy Price",
                        value = formatter.format(trade.entryPrice)
                    )
                    if (trade.tradeStatus == TradeStatus.CLOSED && trade.exitPrice > 0.0) {
                        ContractNoteRow(
                            label = "Exit / Sell Price",
                            value = formatter.format(trade.exitPrice)
                        )
                        ContractNoteRow(
                            label = "Gross Trade Profit",
                            value = (if (trade.grossPnl >= 0.0) "+" else "") + formatter.format(
                                trade.grossPnl
                            ),
                            valueColor = if (trade.grossPnl >= 0.0) finColors.income else finColors.expense
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    HorizontalDivider(color = DividerDefaults.color.copy(alpha = 0.5f))
                    Spacer(modifier = Modifier.height(14.dp))

                    // Statutory & Regulatory Charges
                    Text(
                        text = "STATUTORY & BROKERAGE CHARGES",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp
                    )
                    Spacer(modifier = Modifier.height(8.dp))

                    ContractNoteRow(
                        label = "Brokerage Commissions",
                        value = formatter.format(trade.brokerageFee)
                    )
                    ContractNoteRow(
                        label = "Securities Transaction Tax (STT)",
                        value = formatter.format(trade.stt)
                    )
                    ContractNoteRow(label = "Stamp Duty", value = formatter.format(trade.stampDuty))
                    ContractNoteRow(
                        label = "Exchange & SEBI Turnover Fee",
                        value = formatter.format(trade.exchangeTurnoverFee)
                    )
                    ContractNoteRow(
                        label = "GST (18% on fees)",
                        value = formatter.format(trade.gst)
                    )
                    if (trade.dpCharges > 0.0) {
                        ContractNoteRow(
                            label = "DP Charges (CDSL/NSDL)",
                            value = formatter.format(trade.dpCharges)
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    HorizontalDivider(color = DividerDefaults.color.copy(alpha = 0.5f))
                    Spacer(modifier = Modifier.height(8.dp))

                    ContractNoteRow(
                        label = "Total Statutory Charges Deducted",
                        value = formatter.format(trade.totalCharges),
                        isBold = true,
                        valueColor = finColors.expense
                    )

                    if (trade.tradeStatus == TradeStatus.CLOSED && trade.exitPrice > 0.0) {
                        Spacer(modifier = Modifier.height(14.dp))
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (trade.netPnl >= 0.0) finColors.income.copy(alpha = 0.12f) else finColors.expense.copy(
                                alpha = 0.12f
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 14.dp)
                            ) {
                                Text(
                                    text = "REAL IN-POCKET NET P&L",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (trade.netPnl >= 0.0) finColors.income else finColors.expense
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = (if (trade.netPnl >= 0.0) "+" else "") + formatter.format(
                                        trade.netPnl
                                    ),
                                    style = MaterialTheme.financialTypography.large,
                                    fontWeight = FontWeight.Bold,
                                    color = if (trade.netPnl >= 0.0) finColors.income else finColors.expense
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "Credited intact to $brokerName",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                }

                HorizontalDivider(color = DividerDefaults.color.copy(alpha = 0.35f))

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 12.dp)
                ) {
                    if (onEditTrade != null && TradeReversalAndEditEngine.isTradeEditable(trade)) {
                        Button(
                            onClick = {
                                onNavigateBack()
                                onEditTrade(trade)
                            },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 44.dp)
                        ) {
                            Text(
                                text = "Edit Trade",
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                    }

                    OutlinedButton(
                        onClick = {
                            onNavigateBack()
                            onNavigateToTradingPnL()
                        },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 44.dp)
                    ) {
                        Text(
                            text = "View Full Trading P&L History",
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp
                        )
                    }
                }
            }
        }
    }

}

@Composable
private fun ContractNoteRow(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    isBold: Boolean = false,
    valueColor: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurface
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (isBold) FontWeight.Bold else FontWeight.Normal,
            color = if (isBold) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1.3f),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (isBold) FontWeight.Bold else FontWeight.SemiBold,
            color = valueColor,
            modifier = Modifier.weight(1f),
            textAlign = TextAlign.End,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
