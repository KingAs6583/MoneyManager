package com.fidluc.moneymanager.feature.debts.components

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.core.ui.components.MoneyManagerTextField
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.model.DebtLoanSummaryTuple
import com.fidluc.moneymanager.domain.debt.LoanAmortizationEngine
import com.fidluc.moneymanager.ui.theme.financialColors
import kotlinx.coroutines.launch

/**
 * Smart Modal Bottom Sheet for recording institutional loan EMI payments with split double-entry legs:
 * - Principal Reduction (Debit Loan Liability)
 * - Interest Expense (Debit P&L Expense Category)
 * - Source Bank/Cash (Credit Bank Asset)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SmartEmiRepaymentSheet(
    debt: DebtLoanSummaryTuple,
    bankAccounts: List<AccountEntity>,
    expenseCategories: List<AccountEntity>,
    onDismiss: () -> Unit,
    onConfirm: (
        principal: Double,
        interest: Double,
        interestExpenseAccountId: Long?,
        bankAccountId: Long,
        notes: String
    ) -> Unit,
    modifier: Modifier = Modifier
) {
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val coroutineScope = rememberCoroutineScope()

    val dismissWithAnimation: (() -> Unit) -> Unit = { onFinished ->
        coroutineScope.launch {
            sheetState.hide()
        }.invokeOnCompletion {
            if (!sheetState.isVisible) {
                onFinished()
            }
        }
    }

    // Initial default total: prefilled emiAmount if set and <= currentBalance, else currentBalance
    val defaultTotal = if (debt.emiAmount != null && debt.emiAmount > 0.0) {
        debt.emiAmount
    } else {
        debt.currentBalance
    }

    var totalPaymentText by remember {
        mutableStateOf(
            if (defaultTotal % 1.0 == 0.0) defaultTotal.toLong()
                .toString() else defaultTotal.toString()
        )
    }

    val initialSplit = remember(defaultTotal, debt.currentBalance, debt.interestRate) {
        LoanAmortizationEngine.calculateSmartSplit(
            totalPayment = defaultTotal,
            outstandingBalance = debt.currentBalance,
            annualInterestRatePercent = debt.interestRate
        )
    }

    var principalText by remember { mutableStateOf(initialSplit.first.toString()) }
    var interestText by remember { mutableStateOf(initialSplit.second.toString()) }
    var userManuallyEditedSplit by remember { mutableStateOf(false) }

    // When total payment changes, re-estimate split if user hasn't overridden
    LaunchedEffect(totalPaymentText) {
        if (!userManuallyEditedSplit) {
            val total = totalPaymentText.toDoubleOrNull() ?: 0.0
            val (p, i) = LoanAmortizationEngine.calculateSmartSplit(
                totalPayment = total,
                outstandingBalance = debt.currentBalance,
                annualInterestRatePercent = debt.interestRate
            )
            principalText = if (p % 1.0 == 0.0) p.toLong().toString() else p.toString()
            interestText = if (i % 1.0 == 0.0) i.toLong().toString() else i.toString()
        }
    }

    var selectedBankId by remember {
        mutableLongStateOf(bankAccounts.firstOrNull()?.id ?: 0L)
    }

    LaunchedEffect(bankAccounts) {
        if (selectedBankId == 0L && bankAccounts.isNotEmpty()) {
            selectedBankId = bankAccounts.first().id
        }
    }

    var selectedExpenseCategoryId by remember {
        val interestCategory = expenseCategories.firstOrNull {
            it.name.contains("Interest", ignoreCase = true) || it.name.contains(
                "Finance",
                ignoreCase = true
            )
        } ?: expenseCategories.firstOrNull()
        mutableStateOf(interestCategory?.id)
    }

    LaunchedEffect(expenseCategories) {
        if (selectedExpenseCategoryId == null && expenseCategories.isNotEmpty()) {
            val interestCategory = expenseCategories.firstOrNull {
                it.name.contains("Interest", ignoreCase = true) || it.name.contains(
                    "Finance",
                    ignoreCase = true
                )
            } ?: expenseCategories.firstOrNull()
            selectedExpenseCategoryId = interestCategory?.id
        }
    }

    var notes by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
        ) {
            Text(
                text = "Record EMI Payment",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "${debt.counterpartyName} • Remaining: ${formatter.format(debt.currentBalance)}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(16.dp))

            // Total EMI Amount
            MoneyManagerTextField(
                value = totalPaymentText,
                onValueChange = {
                    totalPaymentText = it
                    userManuallyEditedSplit = false
                    errorMessage = null
                },
                label = "Total EMI Payment (${formatter.currencySymbol})",
                placeholder = "0.00",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(12.dp))

            // Principal vs Interest Breakdown Card
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "DOUBLE-ENTRY SPLIT",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            letterSpacing = 1.sp
                        )
                        if (debt.interestRate > 0.0) {
                            Text(
                                text = "${debt.interestRate}% p.a. calculated",
                                fontSize = 10.sp,
                                color = finColors.walletBlue,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        MoneyManagerTextField(
                            value = principalText,
                            onValueChange = {
                                principalText = it
                                userManuallyEditedSplit = true
                                errorMessage = null
                            },
                            label = "Principal (Liability)",
                            placeholder = "0.00",
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )

                        MoneyManagerTextField(
                            value = interestText,
                            onValueChange = {
                                interestText = it
                                userManuallyEditedSplit = true
                                errorMessage = null
                            },
                            label = "Interest (Expense)",
                            placeholder = "0.00",
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Interest Expense Category Picker (if interest > 0)
            val parsedInterest = interestText.toDoubleOrNull() ?: 0.0
            if (parsedInterest > 0.0 && expenseCategories.isNotEmpty()) {
                Text(
                    text = "INTEREST EXPENSE CATEGORY",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    letterSpacing = 1.sp
                )
                Spacer(modifier = Modifier.height(6.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    expenseCategories.forEach { category ->
                        val isSelected = selectedExpenseCategoryId == category.id
                        FilterChip(
                            selected = isSelected,
                            onClick = { selectedExpenseCategoryId = category.id },
                            label = {
                                Text(
                                    text = category.name,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                )
                            },
                            leadingIcon = if (isSelected) {
                                {
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            } else null,
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = finColors.coral,
                                selectedLabelColor = Color.White
                            )
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
            }

            // Paid From Account Selector
            Text(
                text = "PAID FROM (SOURCE ACCOUNT)",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                letterSpacing = 1.sp
            )
            Spacer(modifier = Modifier.height(6.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                bankAccounts.forEach { acc ->
                    val isSelected = selectedBankId == acc.id
                    FilterChip(
                        selected = isSelected,
                        onClick = {
                            selectedBankId = acc.id
                            errorMessage = null
                        },
                        label = {
                            Text(
                                text = acc.name,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                            )
                        },
                        leadingIcon = if (isSelected) {
                            {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        } else null,
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = finColors.walletBlue,
                            selectedLabelColor = Color.White
                        )
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            MoneyManagerTextField(
                value = notes,
                onValueChange = { notes = it },
                label = "Notes / Reference (optional)",
                placeholder = "e.g., Month 14 Auto-debit",
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            if (errorMessage != null) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = errorMessage!!,
                    style = MaterialTheme.typography.bodySmall,
                    color = finColors.coral
                )
            }

            Spacer(modifier = Modifier.height(18.dp))

            var showEmiConfirmDialog by remember { mutableStateOf(false) }
            Button(
                onClick = {
                    val p = principalText.toDoubleOrNull() ?: 0.0
                    val i = interestText.toDoubleOrNull() ?: 0.0
                    if (p <= 0.0 && i <= 0.0) {
                        errorMessage = "Please enter a valid principal or interest amount"
                        return@Button
                    }
                    if (selectedBankId == 0L) {
                        errorMessage = "Please select a funding bank account"
                        return@Button
                    }
                    if (p > debt.currentBalance + 0.01) {
                        errorMessage =
                            "Principal cannot exceed remaining balance of ${formatter.format(debt.currentBalance)}"
                        return@Button
                    }
                    showEmiConfirmDialog = true
                },
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = finColors.walletBlue),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                Text(
                    text = "Record EMI Payment",
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = Color.White
                )
            }

            if (showEmiConfirmDialog) {
                val p = principalText.toDoubleOrNull() ?: 0.0
                val i = interestText.toDoubleOrNull() ?: 0.0
                com.fidluc.moneymanager.core.ui.components.ConfirmationDialog(
                    title = "Confirm EMI Payment",
                    message = "Record EMI payment of ${formatter.format(p + i)} (Principal ${
                        formatter.format(
                            p
                        )
                    } + Interest ${formatter.format(i)}) for '${debt.counterpartyName}'?",
                    confirmButtonText = "Record EMI",
                    onConfirm = {
                        showEmiConfirmDialog = false
                        dismissWithAnimation {
                            onConfirm(
                                p,
                                i,
                                if (i > 0.0) selectedExpenseCategoryId else null,
                                selectedBankId,
                                notes.trim()
                            )
                            onDismiss()
                        }
                    },
                    onDismiss = { showEmiConfirmDialog = false }
                )
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}
