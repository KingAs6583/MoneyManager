package com.fidluc.moneymanager.core.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.core.ui.help.HelpTopic
import com.fidluc.moneymanager.core.ui.help.InfoIconButton
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.core.utils.FinancialMathUtils
import com.fidluc.moneymanager.data.database.model.EnvelopeBalanceTuple
import com.fidluc.moneymanager.ui.theme.financialColors
import com.fidluc.moneymanager.ui.theme.financialTypography
import kotlin.math.abs
import kotlin.math.max

/**
 * Liquid Reconciliation Hero:
 * Visually and mathematically reconciles:
 * Total Liquid Bank Cash = ∑ Envelopes + Unallocated Free Cash.
 *
 * Features:
 * 1. Total Liquid Cash hero amount with exact split percentages (Allocated vs Unallocated).
 * 2. Visual Palette Strip: A multi-colored stacked horizontal bar showing each envelope's
 *    slice of liquid wealth, concluding with the Free Buffer slice.
 * 3. Interactive: Tapping the Unallocated Free Cash chip or strip opens the Quick Distribution sheet.
 * 4. Deficit handling: Clear over-allocation warning if envelopes exceed liquid bank cash.
 *
 * 100% vector icons, zero emojis, high-performance L1 cache friendly.
 */
@Composable
fun LiquidReconciliationHeroCard(
    totalLiquidCash: Double,
    totalAllocated: Double,
    unallocatedCash: Double,
    modifier: Modifier = Modifier,
    onDistributeCashClick: (() -> Unit)? = null,
    onRulesClick: (() -> Unit)? = null
) {
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors

    val denominator = max(totalLiquidCash, totalAllocated).coerceAtLeast(1.0)
    val allocatedPct = ((totalAllocated / denominator) * 100.0).coerceIn(0.0, 100.0).toInt()
    val allocatedRatio = (totalAllocated / denominator).toFloat().coerceIn(0f, 1f)
    val freeRatio = (max(0.0, unallocatedCash) / denominator).toFloat().coerceIn(0f, 1f)

    FinanceCard(
        contentPadding = 12.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Column {
            // Row 1: Header Label + Hero Liquid Cash Amount
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "TOTAL LIQUID CASH",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            letterSpacing = 0.3.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        InfoIconButton(
                            topic = HelpTopic.LIQUID_RECONCILIATION,
                            compact = true,
                            contentDescription = "Explain Free Buffer & Deficit"
                        )
                    }
                    Text(
                        text = "In Bank & Cash Accounts",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Text(
                    text = formatter.formatOverview(totalLiquidCash),
                    style = MaterialTheme.financialTypography.large,
                    fontWeight = FontWeight.Bold,
                    color = finColors.walletBlue,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Row 2: Sleek Two-Tone Allocation Bar (6dp)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
            ) {
                if (allocatedRatio > 0f) {
                    Box(
                        modifier = Modifier
                            .weight(allocatedRatio)
                            .fillMaxHeight()
                            .background(finColors.walletBlue)
                    )
                }
                if (freeRatio > 0f) {
                    Box(
                        modifier = Modifier
                            .weight(freeRatio)
                            .fillMaxHeight()
                            .background(finColors.income)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Row 3: Two Clean Metric Columns (Allocated in Envelopes vs Free Buffer)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Left Column: Allocated in Envelopes
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .background(finColors.walletBlue, CircleShape)
                        )
                        Text(
                            text = "Allocated ($allocatedPct%)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = formatter.formatOverview(totalAllocated),
                        style = MaterialTheme.financialTypography.medium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // Right Column: Free Buffer (or Deficit Warning)
                val bufferContainerColor = if (unallocatedCash >= 0) {
                    finColors.incomeContainer.copy(alpha = 0.45f)
                } else {
                    finColors.expenseContainer.copy(alpha = 0.45f)
                }
                val bufferContentColor = if (unallocatedCash >= 0) {
                    finColors.onIncomeContainer
                } else {
                    finColors.onExpenseContainer
                }
                val bufferDotColor =
                    if (unallocatedCash >= 0) finColors.income else finColors.expense
                val freeBufferContent: @Composable () -> Unit = {
                    Column(
                        horizontalAlignment = Alignment.End,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .background(bufferDotColor, CircleShape)
                            )
                            Text(
                                text = if (unallocatedCash >= 0) "Free Buffer" else "Deficit",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = bufferContentColor,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = formatter.formatOverview(unallocatedCash),
                            style = MaterialTheme.financialTypography.medium,
                            fontWeight = FontWeight.Bold,
                            color = bufferContentColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (onDistributeCashClick != null && unallocatedCash > 0.0) {
                    Surface(
                        onClick = onDistributeCashClick,
                        shape = RoundedCornerShape(8.dp),
                        color = bufferContainerColor,
                        modifier = Modifier.minimumInteractiveComponentSize(),
                        content = freeBufferContent
                    )
                } else {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = bufferContainerColor,
                        content = freeBufferContent
                    )
                }
            }

            // Deficit Alert Banner (only if unallocatedCash < 0)
            if (unallocatedCash < 0.0) {
                Spacer(modifier = Modifier.height(10.dp))
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = finColors.expense.copy(alpha = 0.08f),
                    border = BorderStroke(1.dp, finColors.expense.copy(alpha = 0.25f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Warning,
                            contentDescription = null,
                            tint = finColors.expense,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "Envelopes exceed bank cash by ${
                                formatter.format(
                                    abs(
                                        unallocatedCash
                                    )
                                )
                            }. Rebalance allocations.",
                            style = MaterialTheme.typography.bodySmall,
                            color = finColors.expense,
                            fontSize = 11.sp
                        )
                    }
                }
            }

            // Action Affordances: Distribute Cash & Income Rules
            if (onRulesClick != null || onDistributeCashClick != null) {
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (onDistributeCashClick != null && unallocatedCash > 0.0) {
                        Surface(
                            onClick = onDistributeCashClick,
                            shape = RoundedCornerShape(8.dp),
                            color = finColors.incomeContainer.copy(alpha = 0.55f),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .heightIn(min = 36.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Distribute Cash",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = finColors.onIncomeContainer,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    if (onRulesClick != null) {
                        Surface(
                            onClick = onRulesClick,
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .heightIn(min = 36.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Income Rules ›",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private val DISTRIBUTE_QUICK_AMOUNTS = listOf(500.0, 1000.0, 5000.0)

/**
 * Interactive Modal Bottom Sheet to distribute unallocated free cash into virtual envelopes.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DistributeFreeCashSheet(
    unallocatedCash: Double,
    envelopes: List<EnvelopeBalanceTuple>,
    onDismiss: () -> Unit,
    onFundEnvelope: (envelopeId: Long, amount: Double, notes: String) -> Boolean
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors

    var selectedEnvelopeId by remember { mutableStateOf<Long?>(null) }
    var allocateAmountText by remember { mutableStateOf("") }

    fun suggestedAmountFor(env: EnvelopeBalanceTuple): String {
        if (unallocatedCash <= 0.0) return ""
        val target = if (env.monthlyTarget > 0.0 && env.currentBalance < env.monthlyTarget) {
            minOf(unallocatedCash, env.monthlyTarget - env.currentBalance)
        } else {
            minOf(unallocatedCash, 1000.0)
        }
        return FinancialMathUtils.formatEditableAmount(target)
    }

    MoneyManagerModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp)
        ) {
            // Sheet Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Distribute Free Cash",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "${
                            formatter.format(
                                max(
                                    0.0,
                                    unallocatedCash
                                )
                            )
                        } unallocated buffer available",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (unallocatedCash >= 0) finColors.income else finColors.expense,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Clear, contentDescription = "Close")
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Quick Fill Section if envelope selected
            if (selectedEnvelopeId != null) {
                val targetEnv = envelopes.find { it.envelopeId == selectedEnvelopeId }
                if (targetEnv != null) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        border = BorderStroke(1.dp, finColors.income.copy(alpha = 0.3f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Target: ${targetEnv.envelopeName}",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(onClick = { selectedEnvelopeId = null }) {
                                    Text("Change", fontSize = 11.sp)
                                }
                            }

                            Spacer(modifier = Modifier.height(6.dp))

                            val parsedAmount = remember(allocateAmountText) {
                                FinancialMathUtils.parseDecimalInput(allocateAmountText)
                            }
                            val isExceedingPool = parsedAmount != null &&
                                    parsedAmount.isFinite() &&
                                    FinancialMathUtils.roundFiat(parsedAmount) >
                                    FinancialMathUtils.roundFiat(max(0.0, unallocatedCash))
                            val isAllocateAmountValid = parsedAmount != null &&
                                    parsedAmount.isFinite() &&
                                    parsedAmount > 0.0 &&
                                    !isExceedingPool

                            OutlinedTextField(
                                value = allocateAmountText,
                                onValueChange = { allocateAmountText = it },
                                label = { Text("Amount to Allocate") },
                                isError = isExceedingPool,
                                supportingText = if (isExceedingPool) {
                                    {
                                        Text(
                                            text = "Exceeds free buffer (${
                                                formatter.formatExact(max(0.0, unallocatedCash))
                                            })",
                                            color = MaterialTheme.colorScheme.error
                                        )
                                    }
                                } else null,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )

                            Spacer(modifier = Modifier.height(8.dp))

                            // Quick fill chips (cumulative, clamped to available free buffer)
                            val maxPool = max(0.0, unallocatedCash)
                            val currentVal =
                                parsedAmount?.takeIf { it.isFinite() && it > 0.0 } ?: 0.0
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                DISTRIBUTE_QUICK_AMOUNTS.forEach { quickAmt ->
                                    val canAdd = maxPool > 0.0 &&
                                            FinancialMathUtils.roundFiat(currentVal) <
                                            FinancialMathUtils.roundFiat(maxPool)
                                    Surface(
                                        onClick = {
                                            if (canAdd) {
                                                val next = minOf(maxPool, currentVal + quickAmt)
                                                allocateAmountText =
                                                    FinancialMathUtils.formatEditableAmount(next)
                                            }
                                        },
                                        shape = RoundedCornerShape(6.dp),
                                        color = if (canAdd) MaterialTheme.colorScheme.surface
                                        else MaterialTheme.colorScheme.surface.copy(alpha = 0.5f),
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .heightIn(min = 36.dp)
                                    ) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier.padding(
                                                horizontal = 8.dp,
                                                vertical = 4.dp
                                            )
                                        ) {
                                            Text(
                                                text = "+${quickAmt.toInt()}",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = if (canAdd) MaterialTheme.colorScheme.onSurface
                                                else MaterialTheme.colorScheme.onSurfaceVariant.copy(
                                                    alpha = 0.5f
                                                )
                                            )
                                        }
                                    }
                                }

                                if (unallocatedCash > 0) {
                                    Surface(
                                        onClick = {
                                            allocateAmountText =
                                                FinancialMathUtils.formatEditableAmount(
                                                    unallocatedCash
                                                )
                                        },
                                        shape = RoundedCornerShape(6.dp),
                                        color = finColors.incomeContainer.copy(alpha = 0.6f),
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .heightIn(min = 36.dp)
                                    ) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier.padding(
                                                horizontal = 8.dp,
                                                vertical = 4.dp
                                            )
                                        ) {
                                            Text(
                                                text = "Max",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = finColors.onIncomeContainer,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            Button(
                                onClick = {
                                    val amt = parsedAmount ?: 0.0
                                    if (isAllocateAmountValid &&
                                        onFundEnvelope(
                                            targetEnv.envelopeId,
                                            amt,
                                            "Allocated from free liquid cash"
                                        )
                                    ) {
                                        selectedEnvelopeId = null
                                        allocateAmountText = ""
                                        onDismiss()
                                    }
                                },
                                enabled = isAllocateAmountValid,
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                            ) {
                                Text("Fund Envelope", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                }
            }

            // Envelope Selection List
            Text(
                text = "Select an Envelope to Allocate Cash Into:",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(8.dp))

            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 280.dp)
            ) {
                items(
                    items = envelopes,
                    key = { it.envelopeId },
                    contentType = { "distribute_envelope_item" }
                ) { env ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (selectedEnvelopeId == env.envelopeId) finColors.income.copy(
                            alpha = 0.1f
                        ) else MaterialTheme.colorScheme.surface,
                        border = BorderStroke(
                            1.dp,
                            if (selectedEnvelopeId == env.envelopeId) finColors.income else MaterialTheme.colorScheme.outlineVariant.copy(
                                alpha = 0.4f
                            )
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                selectedEnvelopeId = env.envelopeId
                                if (allocateAmountText.isBlank() && unallocatedCash > 0.0) {
                                    allocateAmountText = suggestedAmountFor(env)
                                }
                            }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                AccountAvatar(name = env.envelopeName, size = 32.dp)
                                Column {
                                    Text(
                                        text = env.envelopeName,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "Current: ${formatter.format(env.currentBalance)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (env.currentBalance >= 0) finColors.income else finColors.expense
                                    )
                                }
                            }

                            Button(
                                onClick = {
                                    selectedEnvelopeId = env.envelopeId
                                    if (unallocatedCash > 0.0) {
                                        allocateAmountText = suggestedAmountFor(env)
                                    }
                                },
                                shape = RoundedCornerShape(6.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .heightIn(min = 36.dp)
                            ) {
                                Text("Fund", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

