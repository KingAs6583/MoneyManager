package com.fidluc.moneymanager.feature.accounts.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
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
import com.fidluc.moneymanager.core.ui.components.MoneyManagerModalBottomSheet
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.EnvelopeEntity

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MoveToEnvelopeSheet(
    envelopes: List<EnvelopeEntity>,
    categories: List<AccountEntity>,
    onDismiss: () -> Unit,
    onConfirm: (envelopeId: Long, categoryId: Long, amount: Double, notes: String) -> Unit
) {
    var selectedEnvelopeId by remember { mutableLongStateOf(envelopes.firstOrNull()?.id ?: 0L) }
    var selectedCategoryId by remember { mutableLongStateOf(categories.firstOrNull()?.id ?: 0L) }
    var amountText by remember { mutableStateOf("") }
    var notesText by remember { mutableStateOf("") }
    var envelopeExpanded by remember { mutableStateOf(false) }
    var categoryExpanded by remember { mutableStateOf(false) }

    MoneyManagerModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "Move Money to Envelope",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )

            ExposedDropdownMenuBox(
                expanded = envelopeExpanded,
                onExpandedChange = { envelopeExpanded = it }
            ) {
                val selectedEnv = envelopes.firstOrNull { it.id == selectedEnvelopeId }
                OutlinedTextField(
                    value = selectedEnv?.name ?: "Select Envelope",
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("Target Envelope") },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = envelopeExpanded) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .menuAnchor(
                            type = ExposedDropdownMenuAnchorType.PrimaryNotEditable,
                            enabled = true
                        )
                )
                ExposedDropdownMenu(
                    expanded = envelopeExpanded,
                    onDismissRequest = { envelopeExpanded = false }
                ) {
                    envelopes.forEach { env ->
                        DropdownMenuItem(
                            text = { Text(env.name) },
                            onClick = {
                                selectedEnvelopeId = env.id
                                envelopeExpanded = false
                            }
                        )
                    }
                }
            }

            ExposedDropdownMenuBox(
                expanded = categoryExpanded,
                onExpandedChange = { categoryExpanded = it }
            ) {
                val selectedCat = categories.firstOrNull { it.id == selectedCategoryId }
                OutlinedTextField(
                    value = selectedCat?.name ?: "Select Category",
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("Expense/Funding Category") },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = categoryExpanded) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .menuAnchor(
                            type = ExposedDropdownMenuAnchorType.PrimaryNotEditable,
                            enabled = true
                        )
                )
                ExposedDropdownMenu(
                    expanded = categoryExpanded,
                    onDismissRequest = { categoryExpanded = false }
                ) {
                    categories.forEach { cat ->
                        DropdownMenuItem(
                            text = { Text(cat.name) },
                            onClick = {
                                selectedCategoryId = cat.id
                                categoryExpanded = false
                            }
                        )
                    }
                }
            }

            OutlinedTextField(
                value = amountText,
                onValueChange = { amountText = it },
                label = { Text("Amount") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = notesText,
                onValueChange = { notesText = it },
                label = { Text("Notes / Memo (Optional)") },
                modifier = Modifier.fillMaxWidth()
            )

            val amountVal = remember(amountText) { amountText.toDoubleOrNull() ?: 0.0 }
            val canConfirm = selectedEnvelopeId > 0L && selectedCategoryId > 0L && amountVal > 0.0

            Button(
                onClick = {
                    onConfirm(
                        selectedEnvelopeId,
                        selectedCategoryId,
                        amountVal,
                        notesText
                    )
                },
                enabled = canConfirm,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                Text("Confirm Transfer", fontWeight = FontWeight.Bold)
            }

            Spacer(modifier = Modifier.height(20.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TransferToAccountSheet(
    otherAccounts: List<AccountEntity>,
    onDismiss: () -> Unit,
    onConfirm: (targetId: Long, amount: Double, notes: String) -> Unit
) {
    var selectedTargetId by remember { mutableLongStateOf(otherAccounts.firstOrNull()?.id ?: 0L) }
    var amountText by remember { mutableStateOf("") }
    var notesText by remember { mutableStateOf("") }
    var accountExpanded by remember { mutableStateOf(false) }

    MoneyManagerModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "Transfer to Another Account",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )

            ExposedDropdownMenuBox(
                expanded = accountExpanded,
                onExpandedChange = { accountExpanded = it }
            ) {
                val selectedAcc = otherAccounts.firstOrNull { it.id == selectedTargetId }
                OutlinedTextField(
                    value = selectedAcc?.name ?: "Select Destination Account",
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("Destination Account") },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = accountExpanded) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .menuAnchor(
                            type = ExposedDropdownMenuAnchorType.PrimaryNotEditable,
                            enabled = true
                        )
                )
                ExposedDropdownMenu(
                    expanded = accountExpanded,
                    onDismissRequest = { accountExpanded = false }
                ) {
                    otherAccounts.forEach { acc ->
                        DropdownMenuItem(
                            text = { Text("${acc.name} (${acc.currency})") },
                            onClick = {
                                selectedTargetId = acc.id
                                accountExpanded = false
                            }
                        )
                    }
                }
            }

            OutlinedTextField(
                value = amountText,
                onValueChange = { amountText = it },
                label = { Text("Transfer Amount") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = notesText,
                onValueChange = { notesText = it },
                label = { Text("Transfer Memo (Optional)") },
                modifier = Modifier.fillMaxWidth()
            )

            val amountVal = remember(amountText) { amountText.toDoubleOrNull() ?: 0.0 }
            val canConfirm = selectedTargetId > 0L && amountVal > 0.0

            Button(
                onClick = { onConfirm(selectedTargetId, amountVal, notesText) },
                enabled = canConfirm,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                Text("Execute Transfer", fontWeight = FontWeight.Bold)
            }

            Spacer(modifier = Modifier.height(20.dp))
        }
    }
}
