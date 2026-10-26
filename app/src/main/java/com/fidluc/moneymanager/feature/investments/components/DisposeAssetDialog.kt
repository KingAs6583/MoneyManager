package com.fidluc.moneymanager.feature.investments.components

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import com.fidluc.moneymanager.core.ui.components.MoneyManagerTextField
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.model.AssetBookValueTuple
import com.fidluc.moneymanager.ui.theme.financialColors
import kotlin.math.abs

/**
 * Double-entry compliant physical asset disposal & liquidation dialog.
 * Previews live Realized Gain / Loss before confirming ledger writes.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DisposeAssetDialog(
    asset: AssetBookValueTuple,
    destinationAccounts: List<AccountEntity>,
    onDismiss: () -> Unit,
    onConfirm: (
        disposalType: String,
        grossSalePrice: Double,
        sellingFees: Double,
        destinationAccountId: Long?,
        notes: String
    ) -> Unit
) {
    val finColors = MaterialTheme.financialColors
    var selectedType by remember { mutableStateOf("SOLD") } // "SOLD", "SCRAPPED", "DONATED"
    var grossPriceText by remember { mutableStateOf("") }
    var sellingFeeText by remember { mutableStateOf("") }
    var selectedAccountId by remember { mutableStateOf(destinationAccounts.firstOrNull()?.id) }
    var notesText by remember { mutableStateOf("") }

    val grossPrice = grossPriceText.toDoubleOrNull() ?: 0.0
    val sellingFee = sellingFeeText.toDoubleOrNull() ?: 0.0
    val netProceeds =
        if (selectedType == "SOLD") (grossPrice - sellingFee).coerceAtLeast(0.0) else 0.0
    val diff = netProceeds - asset.netBookValue

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(
                    text = "Liquidate / Dispose Asset",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${asset.name} (Current Book Value: ₹${"%.2f".format(asset.netBookValue)})",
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
                // Disposal Type Selector
                Text(
                    text = "Disposal Type",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        "SOLD" to "Sold / Sold to Buyer",
                        "SCRAPPED" to "Scrapped / Written Off",
                        "DONATED" to "Donated"
                    ).forEach { (type, label) ->
                        FilterChip(
                            selected = selectedType == type,
                            onClick = { selectedType = type },
                            label = { Text(label, fontSize = 12.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = finColors.walletBlue.copy(alpha = 0.2f),
                                selectedLabelColor = finColors.walletBlue
                            )
                        )
                    }
                }

                if (selectedType == "SOLD") {
                    MoneyManagerTextField(
                        value = grossPriceText,
                        onValueChange = { grossPriceText = it },
                        label = "Gross Sale Price (₹)",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.fillMaxWidth()
                    )

                    MoneyManagerTextField(
                        value = sellingFeeText,
                        onValueChange = { sellingFeeText = it },
                        label = "Commission / Selling Fees (₹) (Optional)",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.fillMaxWidth()
                    )

                    // Destination Bank Account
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

                    // Live Gain / Loss preview badge
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = when {
                            diff > 0.0001 -> finColors.income.copy(alpha = 0.15f)
                            diff < -0.0001 -> finColors.expense.copy(alpha = 0.15f)
                            else -> MaterialTheme.colorScheme.surfaceVariant
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = when {
                                    diff > 0.0001 -> "Realized Capital Gain"
                                    diff < -0.0001 -> "Realized Capital Loss"
                                    else -> "Break-even (No Gain/Loss)"
                                },
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.sp,
                                color = when {
                                    diff > 0.0001 -> finColors.income
                                    diff < -0.0001 -> finColors.expense
                                    else -> MaterialTheme.colorScheme.onSurface
                                }
                            )
                            Text(
                                text = "${if (diff >= 0) "+" else "-"}₹${"%.2f".format(abs(diff))}",
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                color = when {
                                    diff > 0.0001 -> finColors.income
                                    diff < -0.0001 -> finColors.expense
                                    else -> MaterialTheme.colorScheme.onSurface
                                }
                            )
                        }
                    }
                } else {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = finColors.expense.copy(
                                alpha = 0.1f
                            )
                        ),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Remaining book value of ₹${"%.2f".format(asset.netBookValue)} will be recognized as a 100% disposal loss in the ledger. Zero cash proceeds.",
                            fontSize = 12.sp,
                            color = finColors.expense,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                MoneyManagerTextField(
                    value = notesText,
                    onValueChange = { notesText = it },
                    label = "Disposal Notes (Optional)",
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirm(
                        selectedType,
                        grossPrice,
                        sellingFee,
                        if (selectedType == "SOLD") selectedAccountId else null,
                        notesText
                    )
                },
                enabled = selectedType != "SOLD" || (grossPrice > 0.0 && selectedAccountId != null),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (selectedType == "SOLD") finColors.income else finColors.expense
                )
            ) {
                Text(
                    if (selectedType == "SOLD") "Confirm Sale" else "Confirm Disposal",
                    color = Color.White
                )
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
