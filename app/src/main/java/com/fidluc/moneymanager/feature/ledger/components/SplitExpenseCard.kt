package com.fidluc.moneymanager.feature.ledger.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.fidluc.moneymanager.core.ui.components.rememberCurrencyVisualTransformation
import com.fidluc.moneymanager.core.ui.help.HelpTopic
import com.fidluc.moneymanager.core.ui.help.InfoIconButton
import com.fidluc.moneymanager.core.ui.privacy.FinancialPrivacyFormatter
import com.fidluc.moneymanager.core.utils.FinancialMathUtils
import com.fidluc.moneymanager.core.utils.NumericInputGrouping
import com.fidluc.moneymanager.ui.theme.financialColors
import kotlin.math.abs

enum class SplitMode {
    EQUAL,
    EXACT
}

@Immutable
data class SplitParticipantUi(
    val name: String,
    val netBalance: Double = 0.0,
    val exactShareText: String = ""
)

@Immutable
data class SplitCalculationResult(
    val myShare: Double,
    val friendShares: List<Pair<String, Double>>,
    val isValid: Boolean
)

fun computeSplitShares(
    totalBill: Double,
    splitMode: SplitMode,
    participants: List<SplitParticipantUi>
): SplitCalculationResult {
    if (participants.isEmpty() || totalBill <= 0.0) {
        return SplitCalculationResult(
            myShare = FinancialMathUtils.roundFiat(totalBill.coerceAtLeast(0.0)),
            friendShares = emptyList(),
            isValid = false
        )
    }
    return when (splitMode) {
        SplitMode.EQUAL -> {
            val headcount = 1 + participants.size
            val totalCents =
                kotlin.math.round(FinancialMathUtils.roundFiat(totalBill) * 100.0).toLong()
            if (totalCents < headcount) {
                return SplitCalculationResult(
                    myShare = 0.0,
                    friendShares = participants.map { it.name to 0.0 },
                    isValid = false
                )
            }
            val baseCents = totalCents / headcount
            val remainder = (totalCents % headcount).toInt()
            // Distribute remainder cents one per person (starting with my share) so sum == totalBill exactly
            val myShareCents = baseCents + if (remainder > 0) 1L else 0L
            val friendShares = participants.mapIndexed { index, p ->
                val shareCents = baseCents + if (index + 1 < remainder) 1L else 0L
                p.name to FinancialMathUtils.roundFiat(shareCents / 100.0)
            }
            val myShare = FinancialMathUtils.roundFiat(myShareCents / 100.0)
            val valid = myShare > 0.0 && friendShares.all { it.second > 0.0 }
            SplitCalculationResult(myShare = myShare, friendShares = friendShares, isValid = valid)
        }

        SplitMode.EXACT -> {
            val friendShares = participants.map { p ->
                val share = FinancialMathUtils.roundFiat(
                    FinancialMathUtils.parseDecimalInput(p.exactShareText) ?: 0.0
                )
                p.name to share
            }
            val friendsSum = FinancialMathUtils.roundFiat(friendShares.sumOf { it.second })
            val myShare = FinancialMathUtils.roundFiat(totalBill - friendsSum)
            val valid = myShare > 0.0 && friendShares.all { it.second > 0.0 }
            SplitCalculationResult(myShare = myShare, friendShares = friendShares, isValid = valid)
        }
    }
}

/**
 * Collapsible Split Expense card for the Expense tab in AddTransactionScreen.
 * Collapsed by default; supports Equal and Exact splits across Personal Debt contacts.
 */
@Composable
fun SplitExpenseCard(
    isSplitEnabled: Boolean,
    onToggleSplit: (Boolean) -> Unit,
    splitMode: SplitMode,
    onSplitModeChange: (SplitMode) -> Unit,
    totalBillAmount: Double,
    participants: List<SplitParticipantUi>,
    onParticipantExactShareChange: (String, String) -> Unit,
    onRemoveParticipant: (String) -> Unit,
    onOpenFriendPicker: () -> Unit,
    formatter: FinancialPrivacyFormatter,
    modifier: Modifier = Modifier
) {
    val calculation = remember(totalBillAmount, splitMode, participants) {
        computeSplitShares(totalBillAmount, splitMode, participants)
    }
    val finColors = MaterialTheme.financialColors

    Column(modifier = modifier.fillMaxWidth()) {
        Card(
            onClick = { onToggleSplit(!isSplitEnabled) },
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(
                1.dp,
                if (isSplitEnabled) MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
                else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
            ),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Column(modifier = Modifier.weight(1f, fill = false)) {
                        Text(
                            text = "Split this expense",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (isSplitEnabled && participants.isNotEmpty() && totalBillAmount > 0.0) {
                            Text(
                                text = "My share: ${formatter.format(calculation.myShare)} · ${participants.size} friend(s)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    InfoIconButton(
                        topic = HelpTopic.SPLIT_EXPENSE,
                        compact = true
                    )
                }

                Switch(
                    checked = isSplitEnabled,
                    onCheckedChange = onToggleSplit
                )
            }
        }

        AnimatedVisibility(visible = isSplitEnabled) {
            Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f)
                ),
                border = BorderStroke(
                    1.dp,
                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FilterChip(
                            selected = splitMode == SplitMode.EQUAL,
                            onClick = { onSplitModeChange(SplitMode.EQUAL) },
                            label = { Text("Equal") }
                        )
                        FilterChip(
                            selected = splitMode == SplitMode.EXACT,
                            onClick = { onSplitModeChange(SplitMode.EXACT) },
                            label = { Text("Exact (${formatter.currencySymbol})") }
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "My Share (Expense)",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = if (totalBillAmount > 0.0) formatter.format(calculation.myShare) else "${formatter.currencySymbol}0.00",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (calculation.myShare > 0.0 || participants.isEmpty()) {
                                MaterialTheme.colorScheme.onSurface
                            } else {
                                finColors.expense
                            }
                        )
                    }

                    if (participants.isNotEmpty()) {
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant.copy(
                                alpha = 0.4f
                            )
                        )
                        participants.forEachIndexed { idx, participant ->
                            val computedShare =
                                calculation.friendShares.getOrNull(idx)?.second ?: 0.0
                            val statusHint = when {
                                participant.netBalance > 0.005 -> "Owes you ${
                                    formatter.format(
                                        participant.netBalance
                                    )
                                }"

                                participant.netBalance < -0.005 -> "You owe ${
                                    formatter.format(
                                        abs(
                                            participant.netBalance
                                        )
                                    )
                                } (auto-nets)"

                                else -> "Receivable"
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = participant.name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = statusHint,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                if (splitMode == SplitMode.EQUAL) {
                                    Text(
                                        text = formatter.format(computedShare),
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                } else {
                                    OutlinedTextField(
                                        value = participant.exactShareText,
                                        onValueChange = { next ->
                                            onParticipantExactShareChange(
                                                participant.name,
                                                NumericInputGrouping.sanitizeDecimalInput(
                                                    next,
                                                    maxDecimals = 2
                                                )
                                            )
                                        },
                                        placeholder = { Text("0.00") },
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        visualTransformation = rememberCurrencyVisualTransformation(),
                                        modifier = Modifier.widthIn(min = 104.dp, max = 140.dp)
                                    )
                                }

                                IconButton(
                                    onClick = { onRemoveParticipant(participant.name) },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Remove ${participant.name}",
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }

                    OutlinedButton(
                        onClick = onOpenFriendPicker,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (participants.isEmpty()) "Add / Pick Friends" else "Edit Friends (${participants.size})"
                        )
                    }

                    if (participants.isNotEmpty() && totalBillAmount > 0.0 && !calculation.isValid) {
                        Text(
                            text = "Your share and each friend's share must all be greater than 0 and sum to ${
                                formatter.format(
                                    totalBillAmount
                                )
                            }.",
                            style = MaterialTheme.typography.bodySmall,
                            color = finColors.expense
                        )
                    }
                }
            }
        }
    }
}
