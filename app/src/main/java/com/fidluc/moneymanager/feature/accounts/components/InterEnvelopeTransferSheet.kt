package com.fidluc.moneymanager.feature.accounts.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.core.ui.components.MoneyManagerModalBottomSheet
import com.fidluc.moneymanager.core.ui.icons.ChevronRight
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.data.database.model.EnvelopeBalanceTuple
import com.fidluc.moneymanager.ui.theme.financialColors

private enum class EnvelopePickerTarget {
    SOURCE,
    DESTINATION
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InterEnvelopeTransferSheet(
    envelopes: List<EnvelopeBalanceTuple>,
    onDismiss: () -> Unit,
    onConfirm: (fromId: Long, toId: Long, amount: Double, notes: String) -> Unit,
    modifier: Modifier = Modifier,
    initialFromId: Long? = null,
    initialToId: Long? = null,
    initialAmount: Double? = null
) {
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val defaultFrom = envelopes.firstOrNull { it.envelopeId == initialFromId }
        ?: envelopes.firstOrNull { !it.isProtected }
        ?: envelopes.first()
    var fromEnvelope by remember { mutableStateOf(defaultFrom) }
    var toEnvelope by remember {
        mutableStateOf<EnvelopeBalanceTuple?>(
            envelopes.firstOrNull { it.envelopeId == initialToId }
        )
    }
    var amountText by remember {
        mutableStateOf(
            if (initialAmount != null && initialAmount > 0.0) {
                String.format(java.util.Locale.US, "%.2f", initialAmount)
            } else ""
        )
    }
    var notesText by remember { mutableStateOf("") }

    var pickingTarget by remember { mutableStateOf<EnvelopePickerTarget?>(null) }
    var pickerSearchQuery by remember { mutableStateOf("") }

    val amount = amountText.toDoubleOrNull() ?: 0.0
    val selectedTo = toEnvelope
    val isValid = amount > 0.0 &&
            selectedTo != null &&
            fromEnvelope.envelopeId != selectedTo.envelopeId &&
            !fromEnvelope.isProtected &&
            amount <= fromEnvelope.currentBalance

    MoneyManagerModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        modifier = modifier
    ) {
        AnimatedContent(
            targetState = pickingTarget,
            label = "EnvelopePickerTransition"
        ) { target ->
            if (target != null) {
                // Envelope Selection & Search View
                val isSource = target == EnvelopePickerTarget.SOURCE
                val filteredEnvelopes = remember(
                    envelopes,
                    pickerSearchQuery,
                    isSource,
                    fromEnvelope.envelopeId,
                    toEnvelope?.envelopeId
                ) {
                    val excludedId =
                        if (isSource) toEnvelope?.envelopeId else fromEnvelope.envelopeId
                    val candidates = if (excludedId != null) {
                        envelopes.filter { it.envelopeId != excludedId }
                    } else {
                        envelopes
                    }
                    if (pickerSearchQuery.isBlank()) candidates
                    else candidates.filter {
                        it.envelopeName.contains(pickerSearchQuery, ignoreCase = true) ||
                                it.envelopeType.name.contains(pickerSearchQuery, ignoreCase = true)
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 8.dp)
                        .navigationBarsPadding()
                        .imePadding(),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        IconButton(onClick = {
                            pickingTarget = null
                            pickerSearchQuery = ""
                        }) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back to transfer"
                            )
                        }
                        Spacer(modifier = Modifier.width(4.dp))
                        Column {
                            Text(
                                text = if (isSource) "Select Source Envelope" else "Select Destination Envelope",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (isSource) "Choose envelope to debit funds from" else "Choose envelope to receive funds",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    OutlinedTextField(
                        value = pickerSearchQuery,
                        onValueChange = { pickerSearchQuery = it },
                        placeholder = { Text("Search envelopes by name or type...") },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.Search,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        },
                        trailingIcon = {
                            if (pickerSearchQuery.isNotBlank()) {
                                IconButton(onClick = { pickerSearchQuery = "" }) {
                                    Icon(
                                        imageVector = Icons.Default.Clear,
                                        contentDescription = "Clear search"
                                    )
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (filteredEnvelopes.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 32.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "No envelopes match '$pickerSearchQuery'",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 380.dp)
                        ) {
                            items(
                                items = filteredEnvelopes,
                                key = { it.envelopeId },
                                contentType = { "envelope_selector_item" }
                            ) { env ->
                                val isCurrentlySelected =
                                    if (isSource) env.envelopeId == fromEnvelope.envelopeId else env.envelopeId == toEnvelope?.envelopeId
                                val isDisabled = isSource && env.isProtected

                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (isCurrentlySelected) MaterialTheme.colorScheme.primaryContainer.copy(
                                        alpha = 0.35f
                                    )
                                    else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                                    border = BorderStroke(
                                        width = if (isCurrentlySelected) 1.5.dp else 1.dp,
                                        color = if (isCurrentlySelected) finColors.income else MaterialTheme.colorScheme.outlineVariant
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable(enabled = !isDisabled) {
                                            if (isSource) {
                                                fromEnvelope = env
                                            } else {
                                                toEnvelope = env
                                            }
                                            pickingTarget = null
                                            pickerSearchQuery = ""
                                        }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(
                                            horizontal = 14.dp,
                                            vertical = 12.dp
                                        ),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Text(
                                                    text = env.envelopeName,
                                                    style = MaterialTheme.typography.bodyLarge,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = if (isDisabled) MaterialTheme.colorScheme.onSurface.copy(
                                                        alpha = 0.4f
                                                    ) else MaterialTheme.colorScheme.onSurface
                                                )
                                                if (env.isProtected) {
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                    Surface(
                                                        shape = RoundedCornerShape(4.dp),
                                                        color = MaterialTheme.colorScheme.errorContainer
                                                    ) {
                                                        Text(
                                                            text = "Protected",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.onErrorContainer,
                                                            modifier = Modifier.padding(
                                                                horizontal = 6.dp,
                                                                vertical = 2.dp
                                                            )
                                                        )
                                                    }
                                                }
                                            }
                                            Text(
                                                text = "Type: ${
                                                    env.envelopeType.name.lowercase()
                                                        .replaceFirstChar { it.uppercase() }
                                                }",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Column(horizontalAlignment = Alignment.End) {
                                            Text(
                                                text = formatter.format(env.currentBalance),
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = if (isDisabled) MaterialTheme.colorScheme.onSurfaceVariant.copy(
                                                    alpha = 0.4f
                                                ) else finColors.income
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                // Main Transfer Form
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 8.dp)
                        .imePadding()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Column {
                        Text(
                            text = "Transfer Between Envelopes",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "Move virtual funds between budget buckets without affecting bank balances.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    // Source Envelope Card (Tap to pick)
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Source Envelope (Debit)",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { pickingTarget = EnvelopePickerTarget.SOURCE }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = fromEnvelope.envelopeName,
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "Available Balance: ${formatter.format(fromEnvelope.currentBalance)}${if (fromEnvelope.isProtected) " • Protected Reserve" else ""}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (fromEnvelope.isProtected) MaterialTheme.colorScheme.error else finColors.income
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Outlined.ChevronRight,
                                    contentDescription = "Select Source Envelope",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    if (fromEnvelope.isProtected) {
                        Text(
                            text = "Anti-stealing policy: This reserve envelope is protected. Funds cannot be transferred out of it.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }

                    // Quick Swap Direction Button (prevents getting trapped when reversing 2 envelopes)
                    val currentTo = toEnvelope
                    if (currentTo != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.Center
                        ) {
                            OutlinedButton(
                                onClick = {
                                    val prevFrom = fromEnvelope
                                    fromEnvelope = currentTo
                                    toEnvelope = prevFrom
                                },
                                shape = RoundedCornerShape(20.dp),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = "⇅ Swap Direction",
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                        }
                    }

                    // Destination Envelope Card (Tap to pick)
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Destination Envelope (Credit)",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { pickingTarget = EnvelopePickerTarget.DESTINATION }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    val dest = toEnvelope
                                    if (dest != null) {
                                        Text(
                                            text = dest.envelopeName,
                                            style = MaterialTheme.typography.bodyLarge,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = "Current Balance: ${formatter.format(dest.currentBalance)}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    } else {
                                        Text(
                                            text = "Select destination envelope",
                                            style = MaterialTheme.typography.bodyLarge,
                                            fontWeight = FontWeight.Medium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            text = "Tap to choose where funds will move",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Icon(
                                    imageVector = Icons.Outlined.ChevronRight,
                                    contentDescription = "Select Destination Envelope",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    // Transfer Amount Field & Quick Chips
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(
                            value = amountText,
                            onValueChange = { amountText = it },
                            label = { Text("Transfer Amount (${formatter.currencySymbol})") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )

                        if (fromEnvelope.currentBalance > 0.0) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                val maxAmt = fromEnvelope.currentBalance
                                val quickAmounts =
                                    listOf(500.0, 1000.0, 2000.0).filter { it <= maxAmt }
                                quickAmounts.forEach { qAmt ->
                                    OutlinedButton(
                                        onClick = { amountText = qAmt.toLong().toString() },
                                        shape = RoundedCornerShape(8.dp),
                                        contentPadding = PaddingValues(
                                            horizontal = 8.dp,
                                            vertical = 2.dp
                                        ),
                                        modifier = Modifier.heightIn(min = 36.dp)
                                    ) {
                                        Text(
                                            "+${formatter.currencySymbol}${qAmt.toInt()}",
                                            fontSize = 11.sp
                                        )
                                    }
                                }
                                OutlinedButton(
                                    onClick = {
                                        amountText = if (maxAmt % 1.0 == 0.0) maxAmt.toLong()
                                            .toString() else "%.2f".format(maxAmt)
                                    },
                                    shape = RoundedCornerShape(8.dp),
                                    contentPadding = PaddingValues(
                                        horizontal = 8.dp,
                                        vertical = 2.dp
                                    ),
                                    modifier = Modifier.heightIn(min = 36.dp)
                                ) {
                                    Text(
                                        "Max Balance",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }

                    OutlinedTextField(
                        value = notesText,
                        onValueChange = { notesText = it },
                        label = { Text("Notes (Optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(modifier = Modifier.height(4.dp))

                    // Action Buttons
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = onDismiss,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                        ) {
                            Text("Cancel", fontWeight = FontWeight.SemiBold)
                        }

                        Button(
                            onClick = {
                                val dest = toEnvelope
                                if (isValid && dest != null) {
                                    onConfirm(
                                        fromEnvelope.envelopeId,
                                        dest.envelopeId,
                                        amount,
                                        notesText.ifBlank { "Inter-envelope transfer" }
                                    )
                                }
                            },
                            enabled = isValid,
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                            modifier = Modifier
                                .weight(1f)
                                .height(44.dp)
                        ) {
                            Text(
                                "Transfer Funds",
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        }
                    }
                }
            }
        }
    }
}

