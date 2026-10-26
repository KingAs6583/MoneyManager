package com.fidluc.moneymanager.feature.investments.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DividerDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.core.utils.TradingChargesCalculator
import com.fidluc.moneymanager.data.database.entity.InvestmentTradeEntity
import com.fidluc.moneymanager.ui.theme.financialColors

@Composable
fun CloseSwingTradeDialog(
    trade: InvestmentTradeEntity,
    brokerName: String,
    onDismiss: () -> Unit,
    onConfirmClose: (exitPrice: Double, brokerage: Double, stt: Double, otherCharges: Double) -> Unit
) {
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors

    var exitPriceText by remember { mutableStateOf("") }
    val exitPrice = exitPriceText.toDoubleOrNull() ?: 0.0

    // Compute live exit charges
    val roundTrip = remember(exitPrice) {
        if (exitPrice > 0.0) {
            TradingChargesCalculator.calculateSwingRoundTrip(
                quantity = trade.quantity,
                entryPrice = trade.entryPrice,
                exitPrice = exitPrice
            )
        } else null
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(
                    text = "Close Swing: ${trade.symbol}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${trade.quantity} shares • Entry: ${formatter.format(trade.entryPrice)} ($brokerName)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = exitPriceText,
                    onValueChange = { exitPriceText = it },
                    label = { Text("Exit / Selling Price per Share") },
                    placeholder = { Text("e.g. 2940.00") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(10.dp),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                if (roundTrip != null) {
                    Spacer(modifier = Modifier.height(14.dp))
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (roundTrip.netPnl >= 0.0) finColors.income.copy(alpha = 0.12f) else finColors.expense.copy(
                            alpha = 0.12f
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Gross Gain/Loss:",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = (if (roundTrip.grossPnl >= 0.0) "+" else "") + formatter.format(
                                        roundTrip.grossPnl
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Total Charges (STT+Broker+GST):",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "-${formatter.format(roundTrip.totalCharges)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = finColors.expense,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            HorizontalDivider(color = DividerDefaults.color.copy(alpha = 0.5f))
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Real In-Pocket Net:",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = if (roundTrip.netPnl >= 0.0) finColors.income else finColors.expense
                                )
                                Text(
                                    text = (if (roundTrip.netPnl >= 0.0) "+" else "") + formatter.format(
                                        roundTrip.netPnl
                                    ),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = if (roundTrip.netPnl >= 0.0) finColors.income else finColors.expense
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (exitPrice > 0.0 && roundTrip != null) {
                        val exitLeg = roundTrip.exitCharges
                        val other =
                            exitLeg.stampDuty + exitLeg.exchangeTurnoverFee + exitLeg.sebiFee + exitLeg.gst + exitLeg.dpCharges
                        onConfirmClose(exitPrice, exitLeg.brokerageFee, exitLeg.stt, other)
                    }
                },
                enabled = exitPrice > 0.0,
                colors = ButtonDefaults.buttonColors(containerColor = finColors.income),
                shape = RoundedCornerShape(8.dp)
            ) {
                Text("Confirm Exit Trade", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
