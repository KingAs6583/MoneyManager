package com.fidluc.moneymanager.feature.accounts.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.fidluc.moneymanager.core.ui.components.MoneyManagerModalBottomSheet
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.data.database.model.EnvelopeBalanceTuple
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FundEnvelopeBottomSheet(
    envelope: EnvelopeBalanceTuple,
    unallocatedCash: Double,
    onDismiss: () -> Unit,
    onConfirm: (amount: Double, notes: String) -> Unit,
    initialAmount: Double? = null,
    initialNotes: String? = null,
    isReleaseMode: Boolean = false
) {
    val formatter = LocalFinancialPrivacyFormatter.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var amountText by remember {
        mutableStateOf(
            if (initialAmount != null && initialAmount > 0.0) {
                if (initialAmount % 1.0 == 0.0) initialAmount.toLong().toString()
                else String.format(Locale.US, "%.2f", initialAmount)
            } else ""
        )
    }
    var notesText by remember { mutableStateOf(initialNotes ?: "") }

    val availableLimit = if (isReleaseMode) envelope.currentBalance else unallocatedCash
    val amt = amountText.toDoubleOrNull() ?: 0.0
    val isExceeding = availableLimit in 0.0..<amt
    val isEmptyPool = availableLimit <= 0.0

    MoneyManagerModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .imePadding()
                .navigationBarsPadding()
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = if (isReleaseMode) {
                    "Release to Pool: ${envelope.envelopeName}"
                } else {
                    "Fund Envelope: ${envelope.envelopeName}"
                },
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Text(
                text = if (isReleaseMode) {
                    "Return allocated funds from this envelope back to the unallocated cash pool."
                } else {
                    "Allocate unallocated liquid cash into this virtual budget envelope."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Available: ${formatter.formatExact(availableLimit)}",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isEmptyPool) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (availableLimit > 0.0) {
                    TextButton(
                        onClick = {
                            amountText = if (availableLimit % 1.0 == 0.0) {
                                availableLimit.toLong().toString()
                            } else {
                                String.format(Locale.US, "%.2f", availableLimit)
                            }
                        }
                    ) {
                        Text("Max", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }

            OutlinedTextField(
                value = amountText,
                onValueChange = { amountText = it },
                label = { Text(if (isReleaseMode) "Amount to Release" else "Amount to Allocate") },
                isError = isExceeding || isEmptyPool,
                supportingText = if (isExceeding) {
                    {
                        Text(
                            if (isReleaseMode) "Amount exceeds envelope balance" else "Amount exceeds unallocated cash",
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                } else if (isEmptyPool) {
                    {
                        Text(
                            if (isReleaseMode) "No envelope balance to release" else "No unallocated cash available",
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                } else null,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = notesText,
                onValueChange = { notesText = it },
                label = { Text("Notes (Optional)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(4.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Cancel", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }

                Button(
                    onClick = {
                        if (amt > 0.0 && !isExceeding && !isEmptyPool) {
                            val defaultNote =
                                if (isReleaseMode) "Released to unallocated pool" else "Manual allocation"
                            onConfirm(amt, notesText.ifBlank { defaultNote })
                        }
                    },
                    enabled = amt > 0.0 && !isExceeding && !isEmptyPool,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1.5f)
                ) {
                    Text(if (isReleaseMode) "Release" else "Allocate", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
