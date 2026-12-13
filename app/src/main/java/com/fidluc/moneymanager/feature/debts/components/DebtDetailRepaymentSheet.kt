package com.fidluc.moneymanager.feature.debts.components

import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.core.ui.components.ConfirmationDialog
import com.fidluc.moneymanager.core.ui.components.MoneyManagerModalBottomSheet
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.model.DebtLoanSummaryTuple
import com.fidluc.moneymanager.data.database.model.DebtType
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DebtDetailRepaymentModalSheet(
    summary: DebtLoanSummaryTuple,
    bankAccounts: List<AccountEntity>,
    onDismiss: () -> Unit,
    onConfirm: (amount: Double, bankAccountId: Long, notes: String) -> Unit,
    isAdditionalPrincipal: Boolean = false
) {
    val formatter = LocalFinancialPrivacyFormatter.current
    val isLent = summary.debtType == DebtType.LENT_TO_OTHER

    var amountText by remember {
        mutableStateOf(if (isAdditionalPrincipal) "" else summary.currentBalance.toString())
    }
    var selectedBankId by remember { mutableLongStateOf(bankAccounts.firstOrNull()?.id ?: 0L) }
    var notes by remember { mutableStateOf("") }
    var bankDropdownExpanded by remember { mutableStateOf(false) }

    MoneyManagerModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp)
        ) {
            Text(
                text = when {
                    isAdditionalPrincipal && isLent -> "Lend More"
                    isAdditionalPrincipal -> "Borrow Again"
                    isLent -> "Receive Repayment"
                    else -> "Make Repayment"
                },
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = if (isAdditionalPrincipal) {
                    "${summary.counterpartyName} • Current Balance: ${formatter.format(summary.currentBalance)}"
                } else {
                    "${summary.counterpartyName} • Remaining: ${formatter.format(summary.currentBalance)}"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(14.dp))

            OutlinedTextField(
                value = amountText,
                onValueChange = { amountText = it },
                label = {
                    Text(
                        if (isAdditionalPrincipal) "Amount (${formatter.currencySymbol})"
                        else "Repayment Amount (${formatter.currencySymbol})"
                    )
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            if (!isAdditionalPrincipal) {
                Spacer(modifier = Modifier.height(6.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        0.25 to "25%",
                        0.50 to "50%",
                        0.75 to "75%",
                        1.0 to "Full Payoff"
                    ).forEach { (pct, label) ->
                        val targetAmount = (summary.currentBalance * pct)
                        val isSelected = (amountText.toDoubleOrNull() ?: 0.0) == targetAmount

                        FilterChip(
                            selected = isSelected,
                            onClick = {
                                amountText = String.format(Locale.US, "%.2f", targetAmount)
                            },
                            label = {
                                Text(
                                    label,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            },
                            modifier = Modifier.heightIn(min = 32.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            if (bankAccounts.isNotEmpty()) {
                val selectedAccount =
                    bankAccounts.firstOrNull { it.id == selectedBankId } ?: bankAccounts.first()

                ExposedDropdownMenuBox(
                    expanded = bankDropdownExpanded,
                    onExpandedChange = { bankDropdownExpanded = it },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedTextField(
                        value = selectedAccount.name,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text(if (isLent) "Deposit Into Account" else "Pay From Account") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = bankDropdownExpanded) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                    )

                    ExposedDropdownMenu(
                        expanded = bankDropdownExpanded,
                        onDismissRequest = { bankDropdownExpanded = false }
                    ) {
                        bankAccounts.forEach { acc ->
                            DropdownMenuItem(
                                text = { Text(acc.name) },
                                onClick = {
                                    selectedBankId = acc.id
                                    bankDropdownExpanded = false
                                }
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                label = { Text("Notes (Optional)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(18.dp))

            var showPayoffConfirm by remember { mutableStateOf(false) }
            Button(
                onClick = {
                    val amount = amountText.toDoubleOrNull() ?: 0.0
                    if (amount > 0.0) {
                        if (summary.currentBalance > 0.001 && amount >= summary.currentBalance - 0.01) {
                            showPayoffConfirm = true
                        } else {
                            onConfirm(amount, selectedBankId, notes)
                        }
                    }
                },
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
            ) {
                Text("Confirm Repayment Transaction", fontWeight = FontWeight.Bold)
            }

            if (showPayoffConfirm) {
                ConfirmationDialog(
                    title = "Confirm Full Payoff",
                    message = "This repayment settles the full remaining balance for '${summary.counterpartyName}'. Continue?",
                    confirmButtonText = "Settle Balance",
                    onConfirm = {
                        showPayoffConfirm = false
                        val amount = amountText.toDoubleOrNull() ?: 0.0
                        if (amount > 0.0) {
                            onConfirm(amount, selectedBankId, notes)
                        }
                    },
                    onDismiss = { showPayoffConfirm = false }
                )
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}
