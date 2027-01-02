package com.fidluc.moneymanager.feature.debts.components

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.core.ui.components.ConfirmationDialog
import com.fidluc.moneymanager.core.ui.components.LoadingActionButton
import com.fidluc.moneymanager.core.ui.components.MoneyManagerModalBottomSheet
import com.fidluc.moneymanager.core.ui.components.SearchableBottomSheetSelector
import com.fidluc.moneymanager.core.ui.components.rememberCurrencyVisualTransformation
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.core.utils.FinancialMathUtils
import com.fidluc.moneymanager.core.utils.NumericInputGrouping
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.model.DebtLoanSummaryTuple
import com.fidluc.moneymanager.data.database.model.DebtType

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DebtDetailRepaymentModalSheet(
    summary: DebtLoanSummaryTuple,
    bankAccounts: List<AccountEntity>,
    onDismiss: () -> Unit,
    onConfirm: (amount: Double, bankAccountId: Long, notes: String) -> Unit,
    isAdditionalPrincipal: Boolean = false,
    isMutating: Boolean = false
) {
    val formatter = LocalFinancialPrivacyFormatter.current
    val isLent = summary.debtType == DebtType.LENT_TO_OTHER

    var amountText by remember {
        mutableStateOf(
            if (isAdditionalPrincipal) "" else FinancialMathUtils.formatEditableAmount(summary.currentBalance)
        )
    }
    var selectedBankId by remember { mutableLongStateOf(0L) }
    var notes by remember { mutableStateOf("") }

    MoneyManagerModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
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

            val parsedAmount = FinancialMathUtils.parseDecimalInput(amountText)
            val isAmountValid =
                parsedAmount != null && parsedAmount.isFinite() && parsedAmount > 0.0
            val effectiveBankId =
                bankAccounts.firstOrNull { it.id == selectedBankId }?.id ?: 0L
            val isFormValid = isAmountValid && effectiveBankId > 0L

            OutlinedTextField(
                value = amountText,
                onValueChange = {
                    amountText = if (NumericInputGrouping.isPendingDecimalComma(it)) {
                        it
                    } else {
                        NumericInputGrouping.sanitizeDecimalInput(it, maxDecimals = 2)
                    }
                },
                label = {
                    Text(
                        if (isAdditionalPrincipal) "Amount (${formatter.currencySymbol})"
                        else "Repayment Amount (${formatter.currencySymbol})"
                    )
                },
                isError = amountText.isNotBlank() && !isAmountValid,
                supportingText = if (amountText.isNotBlank() && !isAmountValid) {
                    { Text("Enter a valid amount greater than 0") }
                } else null,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                visualTransformation = rememberCurrencyVisualTransformation(),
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
                    QUICK_REPAYMENT_PCTS.forEach { (pct, label) ->
                        val targetAmount =
                            FinancialMathUtils.roundFiat(
                                summary.currentBalance * pct
                            )
                        val isSelected =
                            parsedAmount != null &&
                                    FinancialMathUtils.roundFiat(
                                        parsedAmount
                                    ) == targetAmount

                        FilterChip(
                            selected = isSelected,
                            onClick = {
                                amountText = FinancialMathUtils.formatEditableAmount(targetAmount)
                            },
                            label = {
                                Text(
                                    text = label,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            modifier = Modifier.heightIn(min = 32.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            if (bankAccounts.isNotEmpty()) {
                val selectedAccount = bankAccounts.firstOrNull { it.id == selectedBankId }
                SearchableBottomSheetSelector(
                    label = if (isLent) "Deposit Into Account" else "Pay From Account",
                    items = bankAccounts,
                    selectedItem = selectedAccount,
                    onSelect = { selectedBankId = it.id },
                    itemLabel = { it.name },
                    itemKey = { it.id },
                    searchPlaceholder = "Search account...",
                    placeholder = "Select account"
                )
                if (selectedBankId == 0L) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = if (isLent) "Select a deposit account to continue." else "Select a payment account to continue.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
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
            var pendingPayoffAmount by remember { mutableDoubleStateOf(0.0) }
            var pendingPayoffBankId by remember { mutableLongStateOf(0L) }
            var pendingPayoffNotes by remember { mutableStateOf("") }
            if (bankAccounts.isEmpty()) {
                Text(
                    text = "Add a bank or cash account before recording this repayment.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(bottom = 8.dp)
                )
            }
            val confirmLabel = when {
                isAdditionalPrincipal && isLent -> "Confirm Lending"
                isAdditionalPrincipal -> "Confirm Borrowing"
                else -> "Confirm Repayment"
            }
            LoadingActionButton(
                text = confirmLabel,
                isLoading = isMutating,
                enabled = isFormValid,
                onClick = {
                    val amount = parsedAmount ?: 0.0
                    if (isFormValid) {
                        if (!isAdditionalPrincipal && summary.currentBalance > 0.001 && amount >= summary.currentBalance - 0.01) {
                            pendingPayoffAmount = amount
                            pendingPayoffBankId = effectiveBankId
                            pendingPayoffNotes = notes
                            showPayoffConfirm = true
                        } else {
                            onConfirm(amount, effectiveBankId, notes)
                        }
                    }
                },
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            )

            if (showPayoffConfirm) {
                ConfirmationDialog(
                    title = "Confirm Full Payoff",
                    message = "This repayment settles the full remaining balance for '${summary.counterpartyName}'. Continue?",
                    confirmButtonText = "Settle Balance",
                    onConfirm = {
                        showPayoffConfirm = false
                        if (pendingPayoffAmount > 0.0 && pendingPayoffBankId > 0L) {
                            onConfirm(pendingPayoffAmount, pendingPayoffBankId, pendingPayoffNotes)
                        }
                    },
                    onDismiss = { showPayoffConfirm = false }
                )
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

private val QUICK_REPAYMENT_PCTS = listOf(
    0.25 to "25%",
    0.50 to "50%",
    0.75 to "75%",
    1.0 to "Full Payoff"
)
