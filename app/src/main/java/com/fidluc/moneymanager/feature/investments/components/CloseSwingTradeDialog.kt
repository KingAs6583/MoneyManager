package com.fidluc.moneymanager.feature.investments.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DividerDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.fidluc.moneymanager.core.ui.components.MoneyManagerModalBottomSheet
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.core.utils.TradingChargesCalculator
import com.fidluc.moneymanager.data.database.entity.InvestmentTradeEntity
import com.fidluc.moneymanager.ui.theme.financialColors

/**
 * BottomSheet to cleanly exit/close a swing position with live Zerodha/Groww
 * round-trip tax deduction calculations and net realized P&L preview.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CloseSwingTradeSheet(
    modifier: Modifier = Modifier,
    trade: InvestmentTradeEntity,
    brokerName: String,
    onDismiss: () -> Unit,
    onConfirmClose: (exitPrice: Double, brokerage: Double, stt: Double, otherCharges: Double) -> Unit,
    onNavigateToTradingPnL: () -> Unit = {}
) {
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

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

    MoneyManagerModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .imePadding()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Column {
                Text(
                    text = "Close Swing: ${trade.symbol}",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(2.dp))
                val qtyStr = if (trade.quantity % 1.0 == 0.0) trade.quantity.toLong()
                    .toString() else "%.2f".format(trade.quantity)
                Text(
                    text = "$qtyStr shares • Entry: ${formatter.format(trade.entryPrice)} ($brokerName)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            OutlinedTextField(
                value = exitPriceText,
                onValueChange = { exitPriceText = it },
                label = { Text("Exit Price per Share (${formatter.currencySymbol})") },
                placeholder = { Text("e.g. 2940.00") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                shape = RoundedCornerShape(10.dp),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            if (roundTrip != null) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (roundTrip.netPnl >= 0.0) finColors.income.copy(alpha = 0.12f) else finColors.expense.copy(
                        alpha = 0.12f
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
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
                                text = "Total Charges (STT+Brokerage+GST):",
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
                        Spacer(modifier = Modifier.height(8.dp))
                        HorizontalDivider(color = DividerDefaults.color.copy(alpha = 0.4f))
                        Spacer(modifier = Modifier.height(8.dp))
                        Column(
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Real In-Pocket Net P&L (After Charges):",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = (if (roundTrip.netPnl >= 0.0) "+" else "") + formatter.format(
                                    roundTrip.netPnl
                                ),
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (roundTrip.netPnl >= 0.0) finColors.income else finColors.expense
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            // Action Buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                ) {
                    Text("Cancel", fontWeight = FontWeight.SemiBold)
                }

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
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                ) {
                    Text("Confirm Exit Trade", fontWeight = FontWeight.Bold, color = Color.White)
                }
            }

            TextButton(
                onClick = {
                    onDismiss()
                    onNavigateToTradingPnL()
                },
                modifier = Modifier.align(Alignment.CenterHorizontally)
            ) {
                Text(
                    text = "View Full Trading History & P&L →",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = finColors.walletBlue
                )
            }

            Spacer(modifier = Modifier.height(20.dp))
        }
    }
}

/**
 * Backward compatibility wrapper delegating to CloseSwingTradeSheet.
 */
@Composable
fun CloseSwingTradeDialog(
    modifier: Modifier = Modifier,
    trade: InvestmentTradeEntity,
    brokerName: String,
    onDismiss: () -> Unit,
    onConfirmClose: (exitPrice: Double, brokerage: Double, stt: Double, otherCharges: Double) -> Unit,
    onNavigateToTradingPnL: () -> Unit = {}
) {
    CloseSwingTradeSheet(
        modifier = modifier,
        trade = trade,
        brokerName = brokerName,
        onDismiss = onDismiss,
        onConfirmClose = onConfirmClose,
        onNavigateToTradingPnL = onNavigateToTradingPnL
    )
}
