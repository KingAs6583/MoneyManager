package com.fidluc.moneymanager.feature.envelopes.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.core.ui.components.AccountAvatar
import com.fidluc.moneymanager.core.ui.components.FinanceCard
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.data.database.model.EnvelopeBalanceTuple
import com.fidluc.moneymanager.data.database.model.EnvelopeType
import com.fidluc.moneymanager.data.database.model.RolloverMode
import com.fidluc.moneymanager.ui.theme.financialColors
import com.fidluc.moneymanager.ui.theme.financialTypography
import kotlin.math.abs

/**
 * Hero card for Envelope Detail screen showing available balance, spending cap/target progress, and actions.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EnvelopeHeroCard(
    modifier: Modifier = Modifier,
    envelope: EnvelopeBalanceTuple,
    onCoverDeficitFromPool: (Double) -> Unit,
    onFundClick: () -> Unit,
    onTransferClick: () -> Unit
) {
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors
    val isOverspent = envelope.currentBalance < 0.0
    val isSpending =
        envelope.envelopeType == EnvelopeType.SPENDING || envelope.rolloverMode == RolloverMode.SWEEP_TO_POOL

    FinanceCard(
        modifier = modifier,
        contentPadding = 16.dp
    ) {
        Column {
            // Row 1: Avatar + Name + Strategy Badge on Left | Available Balance on Right
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    AccountAvatar(
                        name = envelope.envelopeName,
                        size = 38.dp
                    )

                    Column(modifier = Modifier.weight(1f, fill = false)) {
                        Text(
                            text = envelope.envelopeName,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )

                        Spacer(modifier = Modifier.height(2.dp))

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(4.dp),
                                color = if (envelope.rolloverMode == RolloverMode.ACCUMULATE) {
                                    finColors.gold.copy(alpha = 0.12f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant
                                }
                            ) {
                                Text(
                                    text = if (envelope.rolloverMode == RolloverMode.ACCUMULATE) "SINKING FUND" else "MONTHLY RESET",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    softWrap = false,
                                    color = if (envelope.rolloverMode == RolloverMode.ACCUMULATE) finColors.gold else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(
                                        horizontal = 5.dp,
                                        vertical = 1.5.dp
                                    )
                                )
                            }

                            if (envelope.isProtected) {
                                Surface(
                                    shape = RoundedCornerShape(4.dp),
                                    color = finColors.gold.copy(alpha = 0.15f)
                                ) {
                                    Text(
                                        text = "PROTECTED",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        softWrap = false,
                                        color = finColors.gold,
                                        modifier = Modifier.padding(
                                            horizontal = 5.dp,
                                            vertical = 1.5.dp
                                        )
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = formatter.format(envelope.currentBalance),
                        style = MaterialTheme.financialTypography.medium,
                        fontWeight = FontWeight.Bold,
                        color = if (isOverspent) finColors.rose else finColors.income,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (isOverspent) "Overspent" else "Available",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isOverspent) finColors.rose else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Row 2: Target & Cap Header (if set)
            val hasTarget = envelope.monthlyTarget > 0.0
            val hasCap = envelope.capAmount > 0.0

            if (hasTarget || hasCap) {
                Spacer(modifier = Modifier.height(10.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (isSpending && hasTarget) {
                        Text(
                            text = "Target: ${formatter.format(envelope.monthlyTarget)}",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else if (hasCap) {
                        Text(
                            text = "Cap: ${formatter.format(envelope.capAmount)}",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Spacer(modifier = Modifier.width(1.dp))
                    }

                    if (isSpending) {
                        val pct =
                            if (envelope.monthlyTarget > 0.0) ((envelope.totalSpent / envelope.monthlyTarget) * 100.0).toInt() else 0
                        Text(
                            text = "$pct% Spent",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (pct > 100) finColors.rose else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        val ceiling =
                            if (envelope.capAmount > 0.0) envelope.capAmount else envelope.monthlyTarget
                        val pct =
                            ((envelope.currentBalance / ceiling) * 100.0).toInt()
                                .coerceAtLeast(0)
                        Text(
                            text = "$pct% Accumulated",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = finColors.income
                        )
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                // 8dp Sleek Rounded Progress Bar
                val progressRatio = if (isSpending && hasTarget) {
                    (envelope.totalSpent / envelope.monthlyTarget).toFloat().coerceIn(0f, 1f)
                } else if (!isSpending) {
                    val ceiling = if (hasCap) envelope.capAmount else envelope.monthlyTarget
                    (envelope.currentBalance / ceiling).toFloat().coerceIn(0f, 1f)
                } else 0f

                LinearProgressIndicator(
                    progress = { progressRatio },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp)),
                    color = when {
                        isOverspent -> finColors.rose
                        isSpending && progressRatio >= 1f -> finColors.rose
                        isSpending -> finColors.walletBlue
                        else -> finColors.income
                    },
                    trackColor = MaterialTheme.colorScheme.surfaceVariant
                )

                Spacer(modifier = Modifier.height(4.dp))

                // Bottom details under progress
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Spent: ${formatter.format(envelope.totalSpent)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 11.sp
                    )
                    Text(
                        text = "Allocated: ${formatter.format(envelope.totalAllocated)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 11.sp
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Row 3: Action Buttons [+ Fund] [⇄ Move] [Cover Deficit (if < 0)]
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isOverspent) {
                    val deficitAmount = abs(envelope.currentBalance)
                    Button(
                        onClick = { onCoverDeficitFromPool(deficitAmount) },
                        colors = ButtonDefaults.buttonColors(containerColor = finColors.rose),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 38.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(
                            "Cover Deficit",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Button(
                    onClick = onFundClick,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 38.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Icon(
                        Icons.Default.Add,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Fund", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }

                OutlinedButton(
                    onClick = onTransferClick,
                    enabled = !envelope.isProtected,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 38.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Icon(
                        Icons.Default.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Move", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

