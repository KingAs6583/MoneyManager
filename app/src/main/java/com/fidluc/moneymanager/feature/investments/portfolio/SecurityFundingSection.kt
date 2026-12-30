package com.fidluc.moneymanager.feature.investments.portfolio

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.core.ui.components.MoneyManagerTextField
import com.fidluc.moneymanager.core.ui.components.rememberCurrencyVisualTransformation
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.core.utils.FinancialMathUtils
import com.fidluc.moneymanager.core.utils.NumericInputGrouping
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.ui.theme.financialColors

@Composable
internal fun SecurityFundingSection(
    isOpeningBalance: Boolean,
    onOpeningBalanceChange: (Boolean) -> Unit,
    isFixedIncome: Boolean,
    isFixedDeposit: Boolean,
    brokerageAccounts: List<AccountEntity>,
    brokerBalances: Map<Long, Double>,
    selectedBrokerAccountId: Long?,
    onSelectBrokerAccount: (Long) -> Unit,
    bankAccounts: List<AccountEntity> = emptyList(),
    selectedBankAccountId: Long? = null,
    onSelectBankAccount: (Long) -> Unit = {},
    customBrokerName: String,
    onCustomBrokerNameChange: (String) -> Unit,
    onCreateBrokerageAccount: (String) -> Unit,
    brokerageFeeText: String,
    onBrokerageFeeChange: (String) -> Unit,
    taxesText: String,
    onTaxesChange: (String) -> Unit,
    quantityText: String,
    buyPriceText: String
) {
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "Pre-Existing Position / Opening Balance",
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        "Already held prior to tracking. Zero cash deduction.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(checked = isOpeningBalance, onCheckedChange = onOpeningBalanceChange)
            }

            if (isFixedDeposit) {
                if (isOpeningBalance) {
                    Text(
                        text = "Pre-existing Fixed Deposit - recorded against Opening Balances Equity with zero cash deduction.",
                        style = MaterialTheme.typography.bodySmall,
                        color = finColors.income
                    )
                } else {
                    Text(
                        text = "Deduct Principal From Bank / Cash Account",
                        style = MaterialTheme.typography.labelSmall
                    )
                    if (bankAccounts.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            bankAccounts.forEach { acc ->
                                FilterChip(
                                    selected = selectedBankAccountId == acc.id,
                                    onClick = { onSelectBankAccount(acc.id) },
                                    label = { Text(acc.name, fontSize = 12.sp) }
                                )
                            }
                        }
                    } else {
                        Text(
                            text = "No active Bank/Cash account found.",
                            style = MaterialTheme.typography.bodySmall,
                            color = finColors.gold
                        )
                    }
                }
            } else {
                Text(
                    text = when {
                        isOpeningBalance -> "Link to Demat / Vault Account (Zero cash deducted)"
                        isFixedIncome -> "Deduct Principal From Brokerage / Vault"
                        else -> "Deduct Funds From Brokerage Wallet"
                    },
                    style = MaterialTheme.typography.labelSmall
                )

                if (brokerageAccounts.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        brokerageAccounts.forEach { acc ->
                            val bal = brokerBalances[acc.id] ?: 0.0
                            FilterChip(
                                selected = selectedBrokerAccountId == acc.id,
                                onClick = { onSelectBrokerAccount(acc.id) },
                                label = {
                                    Text(
                                        "${acc.name} (${formatter.format(bal)})",
                                        fontSize = 12.sp
                                    )
                                }
                            )
                        }
                    }
                } else {
                    Card(
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = finColors.gold.copy(alpha = 0.12f)),
                        border = BorderStroke(1.dp, finColors.gold.copy(alpha = 0.4f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Info,
                                    contentDescription = null,
                                    tint = finColors.gold
                                )
                                Text(
                                    text = "No Demat Account Found",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Text(
                                text = "To organize holdings under a broker or demat account:",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                listOf(
                                    "Alpha Broker",
                                    "Prime Wealth",
                                    "Demat Vault"
                                ).forEach { brokerPreset ->
                                    OutlinedButton(
                                        onClick = { onCreateBrokerageAccount(brokerPreset) },
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text(brokerPreset, fontSize = 11.sp, maxLines = 1)
                                    }
                                }
                            }
                            MoneyManagerTextField(
                                value = customBrokerName,
                                onValueChange = onCustomBrokerNameChange,
                                label = "Custom Broker Name",
                                placeholder = "e.g. Alpha Broker, Prime Wealth",
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Button(
                                onClick = {
                                    onCreateBrokerageAccount(customBrokerName.ifBlank { "Main Demat" })
                                },
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    "+ Create Demat Account",
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                            }
                        }
                    }
                }

                if (!isOpeningBalance) {
                    if (!isFixedIncome) {
                        val currencyVisualTransformation = rememberCurrencyVisualTransformation()
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            MoneyManagerTextField(
                                value = brokerageFeeText,
                                onValueChange = {
                                    onBrokerageFeeChange(
                                        NumericInputGrouping.sanitizeDecimalInput(
                                            it,
                                            maxDecimals = 2
                                        )
                                    )
                                },
                                label = "Brokerage Fee (${formatter.currencySymbol})",
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                visualTransformation = currencyVisualTransformation,
                                modifier = Modifier.weight(1f)
                            )
                            MoneyManagerTextField(
                                value = taxesText,
                                onValueChange = {
                                    onTaxesChange(
                                        NumericInputGrouping.sanitizeDecimalInput(
                                            it,
                                            maxDecimals = 2
                                        )
                                    )
                                },
                                label = "STT & Taxes (${formatter.currencySymbol})",
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                visualTransformation = currencyVisualTransformation,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    val totalRequired = remember(
                        isFixedDeposit,
                        quantityText,
                        buyPriceText,
                        brokerageFeeText,
                        taxesText
                    ) {
                        val qty =
                            if (isFixedDeposit) 1.0 else (FinancialMathUtils.parseDecimalInput(
                                quantityText
                            ) ?: 0.0)
                        val buyP = FinancialMathUtils.parseDecimalInput(buyPriceText) ?: 0.0
                        val fees = FinancialMathUtils.parseDecimalInput(brokerageFeeText) ?: 0.0
                        val taxes = FinancialMathUtils.parseDecimalInput(taxesText) ?: 0.0
                        (qty * buyP) + fees + taxes
                    }
                    if (totalRequired > 0.0) {
                        Text(
                            text = "Total Outflow from Vault: ${formatter.format(totalRequired)}",
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            color = finColors.walletBlue
                        )
                        val selectedBal = selectedBrokerAccountId?.let { brokerBalances[it] } ?: 0.0
                        if (selectedBrokerAccountId != null && selectedBal + 0.001 < totalRequired) {
                            Text(
                                text = "Warning: Wallet balance (${formatter.format(selectedBal)}) is lower than ${
                                    formatter.format(
                                        totalRequired
                                    )
                                }. Transfer funds from Bank first or enable Pre-existing (Opening Balance) so this wallet doesn't go negative.",
                                style = MaterialTheme.typography.bodySmall,
                                color = finColors.gold
                            )
                        }
                    }
                }
            }
        }
    }
}

