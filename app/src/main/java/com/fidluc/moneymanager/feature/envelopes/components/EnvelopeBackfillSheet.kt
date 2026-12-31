package com.fidluc.moneymanager.feature.envelopes.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.fidluc.moneymanager.core.ui.components.MoneyManagerDatePickerDialog
import com.fidluc.moneymanager.core.ui.components.MoneyManagerModalBottomSheet
import com.fidluc.moneymanager.core.ui.components.MoneyManagerTextField
import com.fidluc.moneymanager.core.ui.components.SearchableBottomSheetSelector
import com.fidluc.moneymanager.core.ui.privacy.LocalDateFormat
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.core.utils.DateUtils
import com.fidluc.moneymanager.core.utils.FinancialMathUtils
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.repository.EnvelopeRepository
import com.fidluc.moneymanager.ui.theme.financialColors

/**
 * One-time run-time historical backfill sheet.
 * Computes matched transactions on demand without persisting rule condition columns.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EnvelopeBackfillSheet(
    envelopeName: String,
    currentBalance: Double,
    unallocatedCash: Double,
    isProtected: Boolean,
    accounts: List<AccountEntity>,
    preview: EnvelopeRepository.BackfillPreview?,
    isApplying: Boolean = false,
    onClearPreview: () -> Unit,
    onComputePreview: (
        accountId: Long,
        startTime: Long,
        endTime: Long,
        isFill: Boolean,
        isFixedAmount: Boolean,
        value: Double,
        skipExistingLinked: Boolean
    ) -> Unit,
    onApply: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val dateFormat = LocalDateFormat.current
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors

    val now = remember { System.currentTimeMillis() }
    val yearAgo = remember(now) { now - 365L * 24L * 60L * 60L * 1000L }

    var selectedAccount by remember { mutableStateOf<AccountEntity?>(null) }
    var startTime by remember { mutableLongStateOf(yearAgo) }
    var endTime by remember { mutableLongStateOf(now) }
    var isFill by remember { mutableStateOf(true) }
    var isFixedAmount by remember { mutableStateOf(true) }
    var valueText by remember { mutableStateOf("") }
    var skipExisting by remember { mutableStateOf(true) }

    var pickingStartDate by remember { mutableStateOf(false) }
    var pickingEndDate by remember { mutableStateOf(false) }

    val parsedValue = remember(valueText) { FinancialMathUtils.parseDecimalInput(valueText) }
    val eligibleAccounts = remember(accounts) {
        accounts.filter { it.type != AccountType.EQUITY }
    }
    val canPreview = selectedAccount != null &&
            parsedValue != null && parsedValue.isFinite() && parsedValue > 0.0 &&
            startTime <= endTime &&
            (isFill || !isProtected)

    MoneyManagerModalBottomSheet(
        onDismissRequest = { if (!isApplying) onDismiss() },
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Backfill from History",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "One-time calculation for \"$envelopeName\" — does not create a recurring rule.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            SearchableBottomSheetSelector(
                label = "Match Category / Account",
                items = eligibleAccounts,
                selectedItem = selectedAccount,
                onSelect = { selectedAccount = it; onClearPreview() },
                itemLabel = { "${it.name} (${it.type.name})" },
                itemKey = { it.id },
                searchPlaceholder = "Search account or category...",
                placeholder = "Select Category / Account"
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = { pickingStartDate = true },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                ) {
                    Text(
                        text = "From: ${DateUtils.formatDate(startTime, dateFormat)}",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                OutlinedButton(
                    onClick = { pickingEndDate = true },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                ) {
                    Text(
                        text = "To: ${DateUtils.formatDate(endTime, dateFormat)}",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Effect",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = isFill,
                        onClick = { isFill = true; onClearPreview() },
                        label = { Text("Fill (+)") }
                    )
                    FilterChip(
                        selected = !isFill,
                        onClick = { isFill = false; onClearPreview() },
                        enabled = !isProtected,
                        label = { Text("Drain (-)") }
                    )
                }
                if (isProtected) {
                    Text(
                        text = "Drain is blocked while envelope is protected.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Calculation",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = isFixedAmount,
                        onClick = { isFixedAmount = true; onClearPreview() },
                        label = { Text("Fixed (${formatter.currencySymbol})") }
                    )
                    FilterChip(
                        selected = !isFixedAmount,
                        onClick = { isFixedAmount = false; onClearPreview() },
                        label = { Text("% of Tx") }
                    )
                }
            }

            MoneyManagerTextField(
                value = valueText,
                onValueChange = { valueText = it; onClearPreview() },
                label = if (isFixedAmount) "Fixed Amount per Match (${formatter.currencySymbol})" else "Percentage of Transaction (%)",
                placeholder = if (isFixedAmount) "e.g. 10000" else "e.g. 100",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Checkbox(
                    checked = skipExisting,
                    onCheckedChange = { skipExisting = it; onClearPreview() }
                )
                Text(
                    text = "Skip transactions already linked to this envelope",
                    style = MaterialTheme.typography.bodySmall
                )
            }

            OutlinedButton(
                onClick = {
                    val acc = selectedAccount ?: return@OutlinedButton
                    val v = parsedValue ?: return@OutlinedButton
                    onComputePreview(
                        acc.id,
                        startTime,
                        endTime,
                        isFill,
                        isFixedAmount,
                        v,
                        skipExisting
                    )
                },
                enabled = canPreview,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 44.dp)
            ) {
                Text("Preview Matches", fontWeight = FontWeight.SemiBold)
            }

            if (preview != null) {
                val exceedsPool = preview.totalDelta > 0.0 &&
                        FinancialMathUtils.roundFiat(preview.totalDelta) >
                        FinancialMathUtils.roundFiat(unallocatedCash)
                val exceedsBalance = preview.totalDelta < 0.0 &&
                        FinancialMathUtils.roundFiat(currentBalance + preview.totalDelta) < 0.0
                HorizontalDivider()
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "LIVE PREVIEW",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "• ${preview.matchedCount} matching ${if (preview.matchedCount == 1) "transaction" else "transactions"} (${preview.skippedCount} skipped)",
                            style = MaterialTheme.typography.bodySmall
                        )
                        val deltaColor =
                            if (preview.totalDelta >= 0.0) finColors.income else finColors.rose
                        Text(
                            text = "• Net Delta: ${if (preview.totalDelta >= 0.0) "+" else ""}${
                                formatter.formatExact(
                                    preview.totalDelta
                                )
                            }",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                            color = deltaColor
                        )
                        Text(
                            text = "• Projected Balance: ${formatter.formatExact(currentBalance)} → ${
                                formatter.formatExact(
                                    currentBalance + preview.totalDelta
                                )
                            }",
                            style = MaterialTheme.typography.bodySmall
                        )
                        if (exceedsPool) {
                            Text(
                                text = "Exceeds available Unallocated Pool (${
                                    formatter.formatExact(
                                        unallocatedCash
                                    )
                                }). Reduce amount or narrow date range.",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = finColors.rose
                            )
                        }
                        if (exceedsBalance) {
                            Text(
                                text = "Exceeds current envelope balance (${
                                    formatter.formatExact(
                                        currentBalance
                                    )
                                }). Reduce amount or narrow date range.",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = finColors.rose
                            )
                        }
                    }
                }

                Button(
                    onClick = onApply,
                    enabled = !isApplying && preview.matchedCount > 0 && !exceedsPool && !exceedsBalance,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                ) {
                    if (isApplying) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                    }
                    Text(
                        text = "Apply Backfill (${preview.matchedCount} ${if (preview.matchedCount == 1) "entry" else "entries"})",
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))
        }
    }

    if (pickingStartDate) {
        val state = rememberDatePickerState(
            initialSelectedDateMillis = DateUtils.localMillisToUtcPickerMillis(startTime)
        )
        MoneyManagerDatePickerDialog(
            state = state,
            onDismissRequest = { pickingStartDate = false },
            onConfirm = {
                state.selectedDateMillis?.let {
                    startTime = DateUtils.utcPickerMillisToLocalStartOfDay(it)
                    onClearPreview()
                }
                pickingStartDate = false
            }
        )
    }

    if (pickingEndDate) {
        val state = rememberDatePickerState(
            initialSelectedDateMillis = DateUtils.localMillisToUtcPickerMillis(endTime)
        )
        MoneyManagerDatePickerDialog(
            state = state,
            onDismissRequest = { pickingEndDate = false },
            onConfirm = {
                state.selectedDateMillis?.let {
                    endTime = DateUtils.utcPickerMillisToLocalEndOfDay(it)
                    onClearPreview()
                }
                pickingEndDate = false
            }
        )
    }
}
