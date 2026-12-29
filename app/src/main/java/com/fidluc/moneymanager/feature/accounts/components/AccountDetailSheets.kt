package com.fidluc.moneymanager.feature.accounts.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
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
import com.fidluc.moneymanager.core.ui.components.SearchableBottomSheetSelector
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.EnvelopeEntity

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MoveToEnvelopeSheet(
    envelopes: List<EnvelopeEntity>,
    onDismiss: () -> Unit,
    onConfirm: (envelopeId: Long, amount: Double, notes: String) -> Unit,
    isSaving: Boolean = false
) {
    var selectedEnvelopeId by remember { mutableLongStateOf(0L) }
    var amountText by remember { mutableStateOf("") }
    var notesText by remember { mutableStateOf("") }

    MoneyManagerModalBottomSheet(
        onDismissRequest = { if (!isSaving) onDismiss() }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "Move Money to Envelope",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )

            val selectedEnv = envelopes.firstOrNull { it.id == selectedEnvelopeId }
            SearchableBottomSheetSelector(
                label = "Target Envelope",
                items = envelopes,
                selectedItem = selectedEnv,
                onSelect = { selectedEnvelopeId = it.id },
                itemLabel = { it.name },
                itemKey = { it.id },
                searchPlaceholder = "Search envelope...",
                placeholder = "Select Envelope"
            )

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
            val canConfirm =
                !isSaving && selectedEnvelopeId > 0L && amountVal.isFinite() && amountVal > 0.0

            Button(
                onClick = {
                    onConfirm(
                        selectedEnvelopeId,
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
                if (isSaving) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                }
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
    isCreditCardPayment: Boolean = false,
    isSaving: Boolean = false,
    onDismiss: () -> Unit,
    onConfirm: (accountId: Long, amount: Double, notes: String) -> Unit
) {
    var selectedTargetId by remember { mutableLongStateOf(0L) }
    var amountText by remember { mutableStateOf("") }
    var notesText by remember { mutableStateOf("") }

    MoneyManagerModalBottomSheet(
        onDismissRequest = { if (!isSaving) onDismiss() }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = if (isCreditCardPayment) "Pay Card Bill" else "Transfer to Another Account",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )

            val selectedAcc = otherAccounts.firstOrNull { it.id == selectedTargetId }
            SearchableBottomSheetSelector(
                label = if (isCreditCardPayment) "Pay From Account" else "Destination Account",
                items = otherAccounts,
                selectedItem = selectedAcc,
                onSelect = { selectedTargetId = it.id },
                itemLabel = { it.name },
                itemSecondaryLabel = { it.currency },
                itemKey = { it.id },
                searchPlaceholder = if (isCreditCardPayment) "Search bank or cash account..." else "Search destination account...",
                placeholder = if (isCreditCardPayment) "Select Pay From Account" else "Select Destination Account"
            )

            OutlinedTextField(
                value = amountText,
                onValueChange = { amountText = it },
                label = { Text(if (isCreditCardPayment) "Payment Amount" else "Transfer Amount") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = notesText,
                onValueChange = { notesText = it },
                label = { Text(if (isCreditCardPayment) "Payment Memo (Optional)" else "Transfer Memo (Optional)") },
                modifier = Modifier.fillMaxWidth()
            )

            val amountVal = remember(amountText) { amountText.toDoubleOrNull() ?: 0.0 }
            val canConfirm =
                !isSaving && selectedTargetId > 0L && amountVal.isFinite() && amountVal > 0.0

            Button(
                onClick = { onConfirm(selectedTargetId, amountVal, notesText) },
                enabled = canConfirm,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                if (isSaving) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                }
                Text(
                    if (isCreditCardPayment) "Pay Bill" else "Execute Transfer",
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(modifier = Modifier.height(20.dp))
        }
    }
}
