package com.fidluc.moneymanager.feature.envelopes.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.data.database.model.EnvelopeBalanceTuple
import com.fidluc.moneymanager.data.database.model.RuleType
import com.fidluc.moneymanager.ui.theme.financialColors

/**
 * Dialog for creating a new percentage or fixed income allocation rule.
 */
@Composable
fun CreateRuleDialog(
    modifier: Modifier = Modifier,
    envelopes: List<EnvelopeBalanceTuple>,
    onDismiss: () -> Unit,
    onConfirm: (envelopeId: Long, ruleType: RuleType, value: Double) -> Unit
) {
    var selectedIndex by remember { mutableIntStateOf(0) }
    var ruleType by remember { mutableStateOf(RuleType.PERCENTAGE) }
    var valueText by remember { mutableStateOf("") }
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = modifier,
        title = {
            Text(
                "New Income Allocation Rule",
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Select Target Envelope:",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                envelopes.forEachIndexed { idx, env ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { selectedIndex = idx }
                            .padding(vertical = 4.dp)
                    ) {
                        Text(
                            text = env.envelopeName,
                            fontSize = 13.sp,
                            fontWeight = if (selectedIndex == idx) FontWeight.Bold else FontWeight.Normal,
                            color = if (selectedIndex == idx) finColors.income else MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                OutlinedTextField(
                    value = valueText,
                    onValueChange = { valueText = it },
                    label = { Text(if (ruleType == RuleType.PERCENTAGE) "Allocation Percentage (%)" else "Fixed Amount (${formatter.currencySymbol})") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val valNum = valueText.toDoubleOrNull() ?: return@Button
                    val envId = envelopes.getOrNull(selectedIndex)?.envelopeId ?: return@Button
                    onConfirm(envId, ruleType, valNum)
                },
                colors = ButtonDefaults.buttonColors(containerColor = finColors.income)
            ) {
                Text("Create Rule", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

/**
 * Dialog for creating a new budget envelope.
 */
@Composable
fun CreateEnvelopeDialog(
    modifier: Modifier = Modifier,
    onDismiss: () -> Unit,
    onConfirm: (name: String, target: Double) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var targetText by remember { mutableStateOf("") }
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = modifier,
        title = { Text("New Budget Envelope", color = MaterialTheme.colorScheme.onSurface) },
        text = {
            Column {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Envelope Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(
                    value = targetText,
                    onValueChange = { targetText = it },
                    label = { Text("Monthly Budget Target (${formatter.currencySymbol})") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (name.isNotBlank()) {
                        onConfirm(name, targetText.toDoubleOrNull() ?: 0.0)
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = finColors.walletBlue)
            ) {
                Text("Create")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        containerColor = MaterialTheme.colorScheme.surface
    )
}

/**
 * Dialog for moving funds between virtual envelopes.
 */
@Composable
fun TransferFundsDialog(
    modifier: Modifier = Modifier,
    envelopes: List<EnvelopeBalanceTuple>,
    onDismiss: () -> Unit,
    onConfirm: (fromId: Long, toId: Long, amount: Double) -> Unit
) {
    var fromIndex by remember { mutableIntStateOf(0) }
    var toIndex by remember { mutableIntStateOf(if (envelopes.size > 1) 1 else 0) }
    var amountText by remember { mutableStateOf("") }
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = modifier,
        title = { Text("Inter-Envelope Transfer", color = MaterialTheme.colorScheme.onSurface) },
        text = {
            Column {
                Text(
                    "Move funds between virtual buckets without affecting bank ledger.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    "From: ${envelopes.getOrNull(fromIndex)?.envelopeName}",
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    "To: ${envelopes.getOrNull(toIndex)?.envelopeName}",
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it },
                    label = { Text("Amount (${formatter.currencySymbol})") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val amount = amountText.toDoubleOrNull() ?: return@Button
                    val fromId = envelopes.getOrNull(fromIndex)?.envelopeId ?: return@Button
                    val toId = envelopes.getOrNull(toIndex)?.envelopeId ?: return@Button
                    if (fromId != toId) {
                        onConfirm(fromId, toId, amount)
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = finColors.walletBlue)
            ) {
                Text("Transfer")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        containerColor = MaterialTheme.colorScheme.surface
    )
}

/**
 * Dialog for directly adding manual funds into an envelope.
 */
@Composable
fun FundEnvelopeDialog(
    modifier: Modifier = Modifier,
    envelope: EnvelopeBalanceTuple,
    onDismiss: () -> Unit,
    onConfirm: (amount: Double) -> Unit
) {
    var amountText by remember { mutableStateOf("") }
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = modifier,
        title = {
            Text(
                "Fund ${envelope.envelopeName}",
                color = MaterialTheme.colorScheme.onSurface
            )
        },
        text = {
            OutlinedTextField(
                value = amountText,
                onValueChange = { amountText = it },
                label = { Text("Allocation Amount (${formatter.currencySymbol})") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            Button(
                onClick = {
                    val amount = amountText.toDoubleOrNull() ?: return@Button
                    onConfirm(amount)
                },
                colors = ButtonDefaults.buttonColors(containerColor = finColors.income)
            ) {
                Text("Add Funds")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        containerColor = MaterialTheme.colorScheme.surface
    )
}

