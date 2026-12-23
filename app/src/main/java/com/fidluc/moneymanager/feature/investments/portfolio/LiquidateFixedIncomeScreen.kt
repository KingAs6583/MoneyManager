package com.fidluc.moneymanager.feature.investments.portfolio

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.core.ui.components.AppScreenContainer
import com.fidluc.moneymanager.core.ui.components.DrilldownTopBar
import com.fidluc.moneymanager.core.ui.components.MoneyManagerTextField
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.model.AggregatedHolding
import com.fidluc.moneymanager.ui.theme.financialColors
import java.util.Locale

/**
 * ModalBottomSheet for double-entry liquidation of Fixed Deposits, Recurring Deposits, and Bonds.
 * Transfers maturity proceeds into a designated bank account and books accrued interest income.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LiquidateFixedIncomeScreen(
    holding: AggregatedHolding,
    bankAccounts: List<AccountEntity>,
    onNavigateBack: () -> Unit,
    onConfirm: (positionId: Long, destinationBankAccountId: Long, finalSettlementAmount: Double) -> Unit,
    modifier: Modifier = Modifier,
    snackbarHostState: SnackbarHostState? = null
) {
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors
    val initialSettlement =
        if (holding.currentMarketValue > 0.0) holding.currentMarketValue else holding.totalInvestedAmount
    var settlementAmountText by remember {
        mutableStateOf(String.format(Locale.US, "%.2f", initialSettlement))
    }
    var selectedBankAccountId by remember {
        mutableStateOf(bankAccounts.firstOrNull()?.id)
    }

    val parsedAmount = settlementAmountText.toDoubleOrNull() ?: 0.0
    val realizedInterest = (parsedAmount - holding.totalInvestedAmount).coerceAtLeast(0.0)
    val penaltyLoss = (holding.totalInvestedAmount - parsedAmount).coerceAtLeast(0.0)
    val selectedBankName =
        bankAccounts.find { it.id == selectedBankAccountId }?.name ?: "Selected Bank"

    AppScreenContainer(
        topBar = {
            DrilldownTopBar(
                title = "Liquidate Position",
                subtitle = holding.name.ifBlank { holding.symbol },
                onNavigateBack = onNavigateBack,
                showPrivacyToggle = true
            )
        },
        bottomBar = {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 20.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        TextButton(
                            onClick = onNavigateBack,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Cancel", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }

                        Button(
                            onClick = {
                                val bankId = selectedBankAccountId ?: return@Button
                                onConfirm(holding.positionId, bankId, parsedAmount)
                            },
                            enabled = parsedAmount > 0.0 && selectedBankAccountId != null && holding.positionId > 0L,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1.5f)
                        ) {
                            Text("Confirm Settlement", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        },
        snackbarHostState = snackbarHostState,
        isStandalone = true,
        modifier = modifier.fillMaxSize()
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Card(
                shape = RoundedCornerShape(10.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Principal Deposited",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = formatter.formatExact(holding.totalInvestedAmount),
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Accrued Interest",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "+${formatter.formatExact(holding.accruedInterest)}",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = finColors.income
                        )
                    }

                    if (holding.interestRate > 0.0) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Annual Interest Rate",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "${holding.interestRate}% p.a.",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }

            MoneyManagerTextField(
                value = settlementAmountText,
                onValueChange = { settlementAmountText = it },
                label = "Final Settlement Proceeds (${formatter.currencySymbol})",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Deposit Funds Into Bank",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (bankAccounts.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        bankAccounts.forEach { bank ->
                            FilterChip(
                                selected = selectedBankAccountId == bank.id,
                                onClick = { selectedBankAccountId = bank.id },
                                label = { Text(bank.name, fontSize = 12.sp) }
                            )
                        }
                    }
                } else {
                    Text(
                        text = "No active bank accounts found. Create a bank account first.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }

            if (parsedAmount > 0.0 && selectedBankAccountId != null) {
                Card(
                    shape = RoundedCornerShape(8.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = finColors.walletBlue.copy(alpha = 0.08f)
                    ),
                    border = BorderStroke(1.dp, finColors.walletBlue.copy(alpha = 0.25f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "Double-Entry Ledger Impact:",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = finColors.walletBlue
                        )
                        val thirdLegLine = if (penaltyLoss > 0.0001) {
                            "- Debit Early Withdrawal Penalty: +${formatter.formatExact(penaltyLoss)}"
                        } else {
                            "- Credit Interest Income: +${formatter.formatExact(realizedInterest)}"
                        }
                        Text(
                            text = "- Debit Bank: $selectedBankName (+${
                                formatter.formatExact(
                                    parsedAmount
                                )
                            })\n" +
                                    "- Credit Principal: -${formatter.formatExact(holding.totalInvestedAmount)}\n" +
                                    thirdLegLine,
                            style = MaterialTheme.typography.bodySmall,
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}