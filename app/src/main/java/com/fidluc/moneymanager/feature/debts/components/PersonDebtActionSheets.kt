package com.fidluc.moneymanager.feature.debts.components

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.fidluc.moneymanager.core.ui.components.LoadingActionButton
import com.fidluc.moneymanager.core.ui.components.MoneyManagerDatePickerDialog
import com.fidluc.moneymanager.core.ui.components.MoneyManagerModalBottomSheet
import com.fidluc.moneymanager.core.ui.components.MoneyManagerTextField
import com.fidluc.moneymanager.core.ui.components.rememberCurrencyVisualTransformation
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.core.utils.FinancialMathUtils
import com.fidluc.moneymanager.core.utils.NumericInputGrouping
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.model.DebtLoanSummaryTuple
import com.fidluc.moneymanager.ui.theme.financialColors
import kotlinx.collections.immutable.ImmutableList
import java.util.concurrent.TimeUnit

private val EXTEND_DAY_OPTIONS = listOf(7, 15, 30)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExtendDueDateSheet(
    summary: DebtLoanSummaryTuple,
    isMutating: Boolean,
    onDismiss: () -> Unit,
    onConfirmDate: (Long) -> Unit
) {
    val baseDue = remember(summary.dueDate) {
        maxOf(summary.dueDate ?: System.currentTimeMillis(), System.currentTimeMillis())
    }
    var showCustomDatePicker by remember { mutableStateOf(false) }

    if (showCustomDatePicker) {
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = baseDue)
        MoneyManagerDatePickerDialog(
            state = pickerState,
            onDismissRequest = { showCustomDatePicker = false },
            onConfirm = { picked ->
                picked?.let { onConfirmDate(it) }
                showCustomDatePicker = false
            }
        )
    }

    MoneyManagerModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Extend Due Date",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Choose a new due date for ${summary.counterpartyName}.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                EXTEND_DAY_OPTIONS.forEach { days ->
                    OutlinedButton(
                        enabled = !isMutating,
                        onClick = {
                            onConfirmDate(baseDue + TimeUnit.DAYS.toMillis(days.toLong()))
                        },
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                    ) {
                        Text(
                            text = "+$days Days",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            Button(
                enabled = !isMutating,
                onClick = { showCustomDatePicker = true },
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
            ) {
                Text(
                    text = "Pick Custom Date",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WriteOffBadDebtSheet(
    summary: DebtLoanSummaryTuple,
    isMutating: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (amount: Double, notes: String) -> Unit
) {
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors
    var writeOffNote by remember { mutableStateOf("") }

    MoneyManagerModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "Write Off Bad Debt?",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Write off ${formatter.formatExact(summary.currentBalance)} owed by ${summary.counterpartyName} as a Bad Debt expense. Your bank balance will not change.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            MoneyManagerTextField(
                value = writeOffNote,
                onValueChange = { writeOffNote = it },
                label = "Reason / Note (Optional)",
                placeholder = "e.g. Unrecoverable",
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    enabled = !isMutating,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                ) {
                    Text("Cancel", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                LoadingActionButton(
                    text = "Write Off",
                    isLoading = isMutating,
                    onClick = { onConfirm(summary.currentBalance, writeOffNote) },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = finColors.rose,
                        contentColor = finColors.onRose
                    ),
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecoverBadDebtSheet(
    summary: DebtLoanSummaryTuple,
    maxRecoverable: Double,
    bankAccounts: ImmutableList<AccountEntity>,
    isMutating: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (amount: Double, depositAccountId: Long, notes: String) -> Unit
) {
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors
    var recoverAmountText by remember { mutableStateOf("") }
    var recoverNote by remember { mutableStateOf("") }
    var selectedBankId by remember { mutableStateOf<Long?>(null) }

    val parsedAmt = remember(recoverAmountText) {
        FinancialMathUtils.parseDecimalInput(recoverAmountText)
    }
    val isRecoveryInputError = recoverAmountText.isNotBlank() && (
            parsedAmt == null || parsedAmt <= 0.0 || parsedAmt > maxRecoverable + 0.005
            )
    val recoveryAmt = parsedAmt ?: 0.0
    val isRecoveryValid = recoveryAmt > 0.0 && recoveryAmt <= maxRecoverable + 0.005

    MoneyManagerModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "Recover Bad Debt",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Record money recovered from ${summary.counterpartyName} as Bad Debt Recovery income (max ${
                    formatter.formatExact(maxRecoverable)
                }).",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            MoneyManagerTextField(
                value = recoverAmountText,
                onValueChange = {
                    recoverAmountText =
                        NumericInputGrouping.sanitizeDecimalInput(it, maxDecimals = 2)
                },
                label = "Recovered Amount",
                placeholder = "0.00",
                isError = isRecoveryInputError,
                supportingText = if (isRecoveryInputError) {
                    {
                        Text(
                            "Enter an amount between 0.01 and ${formatter.formatExact(maxRecoverable)}"
                        )
                    }
                } else null,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                visualTransformation = rememberCurrencyVisualTransformation(),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            if (bankAccounts.isNotEmpty()) {
                Text(
                    text = "Deposit To",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    bankAccounts.forEach { acc ->
                        FilterChip(
                            selected = selectedBankId == acc.id,
                            onClick = { selectedBankId = acc.id },
                            label = {
                                Text(
                                    text = acc.name,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        )
                    }
                }
                if (selectedBankId == null) {
                    Text(
                        text = "Select a deposit account to enable recovery.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                Text(
                    text = "No active bank or cash account found. Add one first.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
            MoneyManagerTextField(
                value = recoverNote,
                onValueChange = { recoverNote = it },
                label = "Note (Optional)",
                placeholder = "e.g. Partial recovery via UPI",
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    enabled = !isMutating,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                ) {
                    Text("Cancel", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                LoadingActionButton(
                    text = "Record Recovery",
                    isLoading = isMutating,
                    enabled = isRecoveryValid && selectedBankId != null,
                    onClick = {
                        val bankId = selectedBankId ?: return@LoadingActionButton
                        if (!isRecoveryValid) return@LoadingActionButton
                        onConfirm(recoveryAmt, bankId, recoverNote)
                    },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = finColors.income,
                        contentColor = finColors.onIncome
                    ),
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}
