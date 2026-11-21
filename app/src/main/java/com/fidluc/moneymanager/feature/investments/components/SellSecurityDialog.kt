package com.fidluc.moneymanager.feature.investments.components

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.core.ui.components.MoneyManagerAlertDialog
import com.fidluc.moneymanager.core.ui.components.MoneyManagerTextField
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.InvestmentPositionEntity
import com.fidluc.moneymanager.ui.theme.financialColors
import kotlin.math.abs

/**
 * Double-entry compliant stock/fund selling and trimming dialog.
 * Previews live Realized Capital Gain / Loss and net proceeds before confirming.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SellSecurityDialog(
    position: InvestmentPositionEntity,
    destinationAccounts: List<AccountEntity>,
    onDismiss: () -> Unit,
    onConfirm: (
        sharesToSell: Double,
        sellPrice: Double,
        brokerageFee: Double,
        taxes: Double,
        destinationAccountId: Long,
        notes: String
    ) -> Unit
) {
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors
    var sharesText by remember { mutableStateOf("") }
    var priceText by remember { mutableStateOf(if (position.currentPrice > 0.0) position.currentPrice.toString() else "") }
    var feeText by remember { mutableStateOf("") }
    var taxText by remember { mutableStateOf("") }
    var selectedAccountId by remember { mutableStateOf(destinationAccounts.firstOrNull()?.id) }
    var notesText by remember { mutableStateOf("") }

    val shares = sharesText.toDoubleOrNull() ?: 0.0
    val price = priceText.toDoubleOrNull() ?: 0.0
    val fees = feeText.toDoubleOrNull() ?: 0.0
    val taxes = taxText.toDoubleOrNull() ?: 0.0

    val costRelieved = shares * position.averageBuyPrice
    val grossProceeds = shares * price
    val netProceeds = (grossProceeds - fees - taxes).coerceAtLeast(0.0)
    val realizedGainLoss = grossProceeds - costRelieved

    val isValid =
        shares > 0.0 && shares <= position.quantity && price > 0.0 && selectedAccountId != null

    MoneyManagerAlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(
                    text = "Sell / Trim Security",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "${position.symbol} • ${position.quantity} shares @ Avg ${
                        formatter.format(
                            position.averageBuyPrice
                        )
                    }",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Shares to Sell",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    SuggestionChip(
                        onClick = { sharesText = position.quantity.toString() },
                        label = { Text("Sell All (${position.quantity})", fontSize = 11.sp) }
                    )
                }

                MoneyManagerTextField(
                    value = sharesText,
                    onValueChange = { sharesText = it },
                    label = "Quantity to Sell",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )

                MoneyManagerTextField(
                    value = priceText,
                    onValueChange = { priceText = it },
                    label = "Selling Price per Share (${formatter.currencySymbol})",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MoneyManagerTextField(
                        value = feeText,
                        onValueChange = { feeText = it },
                        label = "Brokerage (${formatter.currencySymbol})",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                    MoneyManagerTextField(
                        value = taxText,
                        onValueChange = { taxText = it },
                        label = "STT / Tax (${formatter.currencySymbol})",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                }

                // Destination Brokerage / Bank Account
                Text(
                    text = "Deposit Net Proceeds To",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    destinationAccounts.forEach { acc ->
                        FilterChip(
                            selected = selectedAccountId == acc.id,
                            onClick = { selectedAccountId = acc.id },
                            label = { Text(acc.name, fontSize = 12.sp) }
                        )
                    }
                }

                // Live Proceeds & Gain/Loss preview
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = when {
                        realizedGainLoss > 0.0001 -> finColors.income.copy(alpha = 0.15f)
                        realizedGainLoss < -0.0001 -> finColors.expense.copy(alpha = 0.15f)
                        else -> MaterialTheme.colorScheme.surfaceVariant
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                "Net Proceeds:",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                formatter.format(netProceeds),
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = when {
                                    realizedGainLoss > 0.0001 -> "Realized Capital Gain:"
                                    realizedGainLoss < -0.0001 -> "Realized Capital Loss:"
                                    else -> "Break-even:"
                                },
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.sp,
                                color = when {
                                    realizedGainLoss > 0.0001 -> finColors.income
                                    realizedGainLoss < -0.0001 -> finColors.expense
                                    else -> MaterialTheme.colorScheme.onSurface
                                }
                            )
                            Text(
                                text = (if (realizedGainLoss >= 0) "+" else "-") + formatter.format(
                                    abs(realizedGainLoss)
                                ),
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                color = when {
                                    realizedGainLoss > 0.0001 -> finColors.income
                                    realizedGainLoss < -0.0001 -> finColors.expense
                                    else -> MaterialTheme.colorScheme.onSurface
                                }
                            )
                        }
                    }
                }

                MoneyManagerTextField(
                    value = notesText,
                    onValueChange = { notesText = it },
                    label = "Order Notes (Optional)",
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (isValid) {
                        onConfirm(
                            shares,
                            price,
                            fees,
                            taxes,
                            selectedAccountId!!,
                            notesText
                        )
                    }
                },
                enabled = isValid,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
            ) {
                Text("Confirm Sale", color = Color.White)
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
