package com.fidluc.moneymanager.feature.accounts.components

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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SheetState
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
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
import com.fidluc.moneymanager.core.ui.components.MoneyManagerModalBottomSheet
import com.fidluc.moneymanager.core.ui.components.MoneyManagerTextField
import com.fidluc.moneymanager.core.ui.components.rememberCurrencyVisualTransformation
import com.fidluc.moneymanager.core.utils.FinancialMathUtils
import com.fidluc.moneymanager.core.utils.NumericInputGrouping
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType

private data class InlineAccountTypeOption(
    val label: String,
    val type: AccountType,
    val subType: AccountSubType
)

private val INLINE_ACCOUNT_OPTIONS = listOf(
    InlineAccountTypeOption(
        "Bank Account (Savings / Current)",
        AccountType.ASSET,
        AccountSubType.BANK
    ),
    InlineAccountTypeOption(
        "Cash in Hand / Physical Wallet",
        AccountType.ASSET,
        AccountSubType.CASH
    ),
    InlineAccountTypeOption("Credit Card", AccountType.LIABILITY, AccountSubType.CREDIT_CARD),
    InlineAccountTypeOption(
        "Physical Asset (Property / Gold)",
        AccountType.ASSET,
        AccountSubType.PHYSICAL_ASSET
    ),
    InlineAccountTypeOption("Brokerage / Investment", AccountType.ASSET, AccountSubType.BROKERAGE),
    InlineAccountTypeOption(
        "Friend / P2P Lending (Receivable)",
        AccountType.ASSET,
        AccountSubType.RECEIVABLE
    ),
    InlineAccountTypeOption(
        "Friend / P2P Borrowed (Payable)",
        AccountType.LIABILITY,
        AccountSubType.PAYABLE
    ),
    InlineAccountTypeOption("Loan / Payable", AccountType.LIABILITY, AccountSubType.LOAN)
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InlineAccountCreationSheet(
    initialName: String = "",
    initialSubType: AccountSubType? = null,
    initialBalance: String = "",
    allowSpecializedTypes: Boolean = true,
    onDismiss: () -> Unit,
    onAccountCreated: (
        name: String,
        type: AccountType,
        subType: AccountSubType,
        initialBalance: Double,
        annualInterestRate: Double
    ) -> Unit,
    sheetState: SheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
) {
    val availableOptions = remember(allowSpecializedTypes) {
        if (allowSpecializedTypes) {
            INLINE_ACCOUNT_OPTIONS
        } else {
            INLINE_ACCOUNT_OPTIONS.filter {
                it.subType == AccountSubType.BANK ||
                        it.subType == AccountSubType.CASH ||
                        it.subType == AccountSubType.CREDIT_CARD
            }
        }
    }
    var name by remember(initialName) { mutableStateOf(initialName) }
    var nameError by remember { mutableStateOf<String?>(null) }
    var selectedOption by remember(availableOptions, initialSubType) {
        mutableStateOf(
            availableOptions.firstOrNull { it.subType == initialSubType }
                ?: availableOptions[0]
        )
    }
    var dropdownExpanded by remember { mutableStateOf(false) }
    var initialBalanceText by remember { mutableStateOf(initialBalance) }
    var balanceError by remember { mutableStateOf<String?>(null) }
    var annualInterestRateText by remember { mutableStateOf("") }
    var interestRateError by remember { mutableStateOf<String?>(null) }

    MoneyManagerModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .verticalScroll(rememberScrollState())
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "New Account",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )

            // Quick Purpose Presets
            Text(
                text = "QUICK PRESETS",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                letterSpacing = 1.sp
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = name.contains("Salary", ignoreCase = true),
                    onClick = {
                        name = "Salary Account"
                        selectedOption = INLINE_ACCOUNT_OPTIONS[0]
                    },
                    label = { Text("Salary Account", fontSize = 12.sp, maxLines = 1) }
                )
                FilterChip(
                    selected = name.contains("Daily", ignoreCase = true) || name.contains(
                        "Cash",
                        ignoreCase = true
                    ),
                    onClick = {
                        name = "Daily Cash Wallet"
                        selectedOption = INLINE_ACCOUNT_OPTIONS[1]
                    },
                    label = { Text("Daily Cash", fontSize = 12.sp, maxLines = 1) }
                )
                FilterChip(
                    selected = name.contains(
                        "Savings",
                        ignoreCase = true
                    ) || name.contains("Emergency", ignoreCase = true),
                    onClick = {
                        name = "Emergency Savings"
                        selectedOption = INLINE_ACCOUNT_OPTIONS[0]
                    },
                    label = { Text("Savings", fontSize = 12.sp, maxLines = 1) }
                )
            }

            // Name
            MoneyManagerTextField(
                value = name,
                onValueChange = {
                    name = it
                    if (it.isNotBlank()) nameError = null
                },
                label = "Account Name *",
                placeholder = "e.g. Salary Bank, Cash",
                isError = nameError != null,
                supportingText = nameError?.let { err -> { Text(err) } },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            // Account Type Dropdown
            ExposedDropdownMenuBox(
                expanded = dropdownExpanded,
                onExpandedChange = { dropdownExpanded = it }
            ) {
                OutlinedTextField(
                    value = selectedOption.label,
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("Account Type *") },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = dropdownExpanded) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .menuAnchor(
                            type = ExposedDropdownMenuAnchorType.PrimaryNotEditable,
                            enabled = true
                        )
                )
                ExposedDropdownMenu(
                    expanded = dropdownExpanded,
                    onDismissRequest = { dropdownExpanded = false }
                ) {
                    availableOptions.forEach { option ->
                        DropdownMenuItem(
                            text = { Text(option.label) },
                            onClick = {
                                selectedOption = option
                                dropdownExpanded = false
                            }
                        )
                    }
                }
            }

            if (!allowSpecializedTypes) {
                Text(
                    text = "For Loans, P2P lending, Investments, or Physical Assets, use the Loans & Debts or Investments hubs.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (selectedOption.subType == AccountSubType.LOAN) {
                OutlinedTextField(
                    value = annualInterestRateText,
                    onValueChange = {
                        annualInterestRateText =
                            if (NumericInputGrouping.isPendingDecimalComma(it)) {
                                it
                            } else {
                                NumericInputGrouping.sanitizeDecimalInput(it, maxDecimals = 2)
                            }
                        interestRateError = null
                    },
                    label = { Text("Annual Interest Rate (%) *") },
                    placeholder = { Text("e.g. 9.5 (enter 0 for interest-free)") },
                    isError = interestRateError != null,
                    supportingText = interestRateError?.let { err -> { Text(err) } },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            // Opening Balance
            MoneyManagerTextField(
                value = initialBalanceText,
                onValueChange = {
                    initialBalanceText = if (NumericInputGrouping.isPendingDecimalComma(it)) {
                        it
                    } else {
                        NumericInputGrouping.sanitizeDecimalInput(it, maxDecimals = 2)
                    }
                    balanceError = null
                },
                label = "Opening Balance (Optional)",
                placeholder = "0.00",
                isError = balanceError != null,
                supportingText = balanceError?.let { err -> { Text(err) } },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                visualTransformation = rememberCurrencyVisualTransformation(),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(4.dp))

            Button(
                onClick = {
                    if (name.isBlank()) {
                        nameError = "Account name is required"
                        return@Button
                    }
                    val balance = if (initialBalanceText.isBlank()) {
                        0.0
                    } else {
                        FinancialMathUtils.parseDecimalInput(initialBalanceText)
                    }
                    if (balance == null || !balance.isFinite() || balance < 0.0) {
                        balanceError = "Enter a valid non-negative opening balance"
                        return@Button
                    }
                    val annualInterestRate = if (selectedOption.subType == AccountSubType.LOAN) {
                        if (annualInterestRateText.isBlank()) {
                            interestRateError =
                                "Enter annual interest rate (use 0 for interest-free loan)"
                            return@Button
                        }
                        val parsedRate = FinancialMathUtils.parseBoundedDecimal(
                            raw = annualInterestRateText,
                            min = 0.0,
                            max = 100.0
                        )
                        if (parsedRate == null) {
                            interestRateError = "Enter a valid interest rate between 0 and 100%"
                            return@Button
                        }
                        parsedRate
                    } else {
                        0.0
                    }
                    onAccountCreated(
                        name.trim(),
                        selectedOption.type,
                        selectedOption.subType,
                        balance,
                        annualInterestRate
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                Text("Save Account", fontWeight = FontWeight.Bold)
            }
        }
    }
}
