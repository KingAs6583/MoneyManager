package com.fidluc.moneymanager.feature.investments.components

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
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
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.core.ui.components.ConfirmationDialog
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.ui.theme.financialColors
import java.util.Locale

enum class CorporateActionMode {
    DIVIDEND,
    STOCK_SPLIT,
    BONUS_SHARES
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecordCorporateActionSheet(
    symbol: String,
    brokerAccounts: List<AccountEntity>,
    bankAccounts: List<AccountEntity>,
    currentQuantity: Double,
    onDismiss: () -> Unit,
    onRecordDividend: (brokerAccountId: Long?, destinationBankId: Long, grossAmount: Double, taxWithheld: Double, notes: String) -> Unit,
    onRecordSplit: (brokerAccountId: Long?, ratioNumerator: Double, ratioDenominator: Double, notes: String) -> Unit,
    onRecordBonus: (brokerAccountId: Long?, bonusNumerator: Double, bonusDenominator: Double, notes: String) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val finColors = MaterialTheme.financialColors
    val formatter = LocalFinancialPrivacyFormatter.current

    var selectedMode by remember { mutableStateOf(CorporateActionMode.DIVIDEND) }

    // Demat Broker selection
    var selectedBrokerId by remember { mutableStateOf(brokerAccounts.firstOrNull()?.id) }
    var brokerMenuExpanded by remember { mutableStateOf(false) }

    // Bank Account selection (for dividend)
    var selectedBankId by remember { mutableStateOf(bankAccounts.firstOrNull()?.id) }
    var bankMenuExpanded by remember { mutableStateOf(false) }

    // Dividend Form Fields
    var grossDividendInput by remember { mutableStateOf("") }
    var tdsInput by remember { mutableStateOf("") }

    // Split / Bonus Form Fields
    var ratioNumeratorInput by remember { mutableStateOf("2") }
    var ratioDenominatorInput by remember { mutableStateOf("1") }

    var notesInput by remember { mutableStateOf("") }

    val grossAmount = grossDividendInput.toDoubleOrNull() ?: 0.0
    val tdsAmount = tdsInput.toDoubleOrNull() ?: 0.0
    val netCashReceived = (grossAmount - tdsAmount).coerceAtLeast(0.0)

    val ratioNum = ratioNumeratorInput.toDoubleOrNull() ?: 1.0
    val ratioDen = ratioDenominatorInput.toDoubleOrNull() ?: 1.0

    val calculatedNewQty = when (selectedMode) {
        CorporateActionMode.DIVIDEND -> currentQuantity
        CorporateActionMode.STOCK_SPLIT -> {
            if (ratioDen > 0.0) currentQuantity * (ratioNum / ratioDen) else currentQuantity
        }

        CorporateActionMode.BONUS_SHARES -> {
            if (ratioDen > 0.0) currentQuantity + (currentQuantity * (ratioNum / ratioDen)) else currentQuantity
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
        modifier = Modifier.imePadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
        ) {
            val canSubmit = when (selectedMode) {
                CorporateActionMode.DIVIDEND -> grossAmount > 0.0 && selectedBankId != null && tdsAmount < grossAmount
                CorporateActionMode.STOCK_SPLIT, CorporateActionMode.BONUS_SHARES -> ratioNum > 0.0 && ratioDen > 0.0
            }

            var showCorporateActionConfirm by remember { mutableStateOf(false) }
            val commitAction: () -> Unit = {
                when (selectedMode) {
                    CorporateActionMode.DIVIDEND -> {
                        selectedBankId?.let { bankId ->
                            onRecordDividend(
                                selectedBrokerId,
                                bankId,
                                grossAmount,
                                tdsAmount,
                                notesInput
                            )
                        }
                    }

                    CorporateActionMode.STOCK_SPLIT -> {
                        onRecordSplit(selectedBrokerId, ratioNum, ratioDen, notesInput)
                    }

                    CorporateActionMode.BONUS_SHARES -> {
                        onRecordBonus(selectedBrokerId, ratioNum, ratioDen, notesInput)
                    }
                }
                onDismiss()
            }

            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 16.dp)
            ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Corporate Action",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "For $symbol • Holding $currentQuantity Qty",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Mode Selector Chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = selectedMode == CorporateActionMode.DIVIDEND,
                    onClick = { selectedMode = CorporateActionMode.DIVIDEND },
                    label = {
                        Text(
                            "Dividend Payout",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = finColors.income.copy(alpha = 0.15f),
                        selectedLabelColor = finColors.income
                    )
                )

                FilterChip(
                    selected = selectedMode == CorporateActionMode.STOCK_SPLIT,
                    onClick = {
                        selectedMode = CorporateActionMode.STOCK_SPLIT
                        ratioNumeratorInput = "2"
                        ratioDenominatorInput = "1"
                    },
                    label = {
                        Text(
                            "Stock Split",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                )

                FilterChip(
                    selected = selectedMode == CorporateActionMode.BONUS_SHARES,
                    onClick = {
                        selectedMode = CorporateActionMode.BONUS_SHARES
                        ratioNumeratorInput = "1"
                        ratioDenominatorInput = "1"
                    },
                    label = {
                        Text(
                            "Bonus Issue",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Broker Demat Account Selector (if multiple brokers exist)
            if (brokerAccounts.size > 1) {
                ExposedDropdownMenuBox(
                    expanded = brokerMenuExpanded,
                    onExpandedChange = { brokerMenuExpanded = !brokerMenuExpanded },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    val brokerName = brokerAccounts.firstOrNull { it.id == selectedBrokerId }?.name
                        ?: "All Demat Accounts"
                    OutlinedTextField(
                        value = brokerName,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Holding Demat Account") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = brokerMenuExpanded) },
                        modifier = Modifier
                            .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                            .fillMaxWidth()
                    )
                    ExposedDropdownMenu(
                        expanded = brokerMenuExpanded,
                        onDismissRequest = { brokerMenuExpanded = false }
                    ) {
                        brokerAccounts.forEach { acc ->
                            DropdownMenuItem(
                                text = { Text(acc.name) },
                                onClick = {
                                    selectedBrokerId = acc.id
                                    brokerMenuExpanded = false
                                }
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
            }

            // Mode-specific input fields
            when (selectedMode) {
                CorporateActionMode.DIVIDEND -> {
                    // Bank Account Selector
                    ExposedDropdownMenuBox(
                        expanded = bankMenuExpanded,
                        onExpandedChange = { bankMenuExpanded = !bankMenuExpanded },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        val bankName = bankAccounts.firstOrNull { it.id == selectedBankId }?.name
                            ?: "Select Payout Account"
                        OutlinedTextField(
                            value = bankName,
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Receiving Bank Account *") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = bankMenuExpanded) },
                            modifier = Modifier
                                .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                                .fillMaxWidth()
                        )
                        ExposedDropdownMenu(
                            expanded = bankMenuExpanded,
                            onDismissRequest = { bankMenuExpanded = false }
                        ) {
                            bankAccounts.forEach { bank ->
                                DropdownMenuItem(
                                    text = { Text(bank.name) },
                                    onClick = {
                                        selectedBankId = bank.id
                                        bankMenuExpanded = false
                                    }
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedTextField(
                            value = grossDividendInput,
                            onValueChange = { grossDividendInput = it },
                            label = { Text("Gross Dividend (${formatter.currencySymbol}) *") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )

                        OutlinedTextField(
                            value = tdsInput,
                            onValueChange = { tdsInput = it },
                            label = { Text("TDS / Tax (${formatter.currencySymbol})") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // Summary Card for Double-Entry Preview
                    Card(
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(
                                alpha = 0.5f
                            )
                        ),
                        border = BorderStroke(
                            1.dp,
                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Net Cash Received in Bank",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = formatter.format(netCashReceived),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = finColors.income
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Double-Entry: Debits Bank (+${
                                    formatter.format(
                                        netCashReceived
                                    )
                                }) & Tax (+${formatter.format(tdsAmount)}), Credits Dividend Income (${
                                    formatter.format(
                                        grossAmount
                                    )
                                }).",
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                CorporateActionMode.STOCK_SPLIT, CorporateActionMode.BONUS_SHARES -> {
                    val labelNum =
                        if (selectedMode == CorporateActionMode.STOCK_SPLIT) "New Shares (Ratio)" else "Bonus Shares"
                    val labelDen =
                        if (selectedMode == CorporateActionMode.STOCK_SPLIT) "Old Shares (Ratio)" else "Per Existing Shares"

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedTextField(
                            value = ratioNumeratorInput,
                            onValueChange = { ratioNumeratorInput = it },
                            label = { Text(labelNum) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )

                        OutlinedTextField(
                            value = ratioDenominatorInput,
                            onValueChange = { ratioDenominatorInput = it },
                            label = { Text(labelDen) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // Holding Impact Card
                    Card(
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(
                                alpha = 0.5f
                            )
                        ),
                        border = BorderStroke(
                            1.dp,
                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Position Quantity Impact",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                val formattedNewQty =
                                    if (calculatedNewQty % 1.0 == 0.0) calculatedNewQty.toLong()
                                        .toString()
                                    else String.format(Locale.US, "%.2f", calculatedNewQty)
                                Text(
                                    text = "$currentQuantity → $formattedNewQty Qty",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = if (selectedMode == CorporateActionMode.STOCK_SPLIT)
                                    "Total cost basis remains preserved; per-share average price adjusts inversely."
                                else
                                    "New bonus shares are credited at zero extra cash outlay; average cost basis adjusts proportionally.",
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            OutlinedTextField(
                value = notesInput,
                onValueChange = { notesInput = it },
                label = { Text("Notes / Reference (Optional)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp)
            ) {
                Button(
                    onClick = {
                        if (selectedMode == CorporateActionMode.DIVIDEND) {
                            commitAction()
                        } else {
                            showCorporateActionConfirm = true
                        }
                    },
                    enabled = canSubmit,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (selectedMode == CorporateActionMode.DIVIDEND) finColors.income else MaterialTheme.colorScheme.primary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                ) {
                    Text(
                        text = when (selectedMode) {
                            CorporateActionMode.DIVIDEND -> "Record Dividend Payout (${
                                formatter.format(
                                    grossAmount
                                )
                            })"

                            CorporateActionMode.STOCK_SPLIT -> "Execute Stock Split"
                            CorporateActionMode.BONUS_SHARES -> "Apply Bonus Issue"
                        },
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        color = Color.White
                    )
                }
            }

            if (showCorporateActionConfirm) {
                val actionLabel =
                    if (selectedMode == CorporateActionMode.STOCK_SPLIT) "Stock Split" else "Bonus Issue"
                ConfirmationDialog(
                    title = "Confirm $actionLabel",
                    message = "Applying a $ratioNum:$ratioDen $actionLabel will adjust held share quantities and cost basis across your positions. Continue?",
                    confirmButtonText = "Apply",
                    onConfirm = {
                        showCorporateActionConfirm = false
                        commitAction()
                    },
                    onDismiss = { showCorporateActionConfirm = false }
                )
            }
        }
    }
}
