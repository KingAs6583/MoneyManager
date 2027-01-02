package com.fidluc.moneymanager.feature.accounts.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import com.fidluc.moneymanager.domain.envelope.EnvelopeGoalMath
import com.fidluc.moneymanager.ui.theme.financialColors
import com.fidluc.moneymanager.ui.theme.financialTypography

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun InteractiveEnvelopeCard(
    envelope: EnvelopeBalanceTuple,
    onFundClick: () -> Unit,
    onTransferClick: () -> Unit,
    onCoverDeficitClick: (() -> Unit)? = null,
    onEditClick: (() -> Unit)? = null,
    onDetailClick: (() -> Unit)? = null
) {
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors
    var menuExpanded by remember { mutableStateOf(false) }

    FinanceCard(
        onClick = onDetailClick,
        contentPadding = 14.dp
    ) {
        Column {
            // Row 1: Icon/Avatar + Name + Badges on Left | Available Balance on Right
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
                        size = 36.dp
                    )

                    Column(modifier = Modifier.weight(1f, fill = false)) {
                        Text(
                            text = envelope.envelopeName,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = formatter.titleMaxLines,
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
                                    text = if (envelope.rolloverMode == RolloverMode.ACCUMULATE) "RETAIN" else "RESET",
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

                            if (envelope.envelopeType != EnvelopeType.SPENDING) {
                                Surface(
                                    shape = RoundedCornerShape(4.dp),
                                    color = finColors.walletBlue.copy(alpha = 0.12f)
                                ) {
                                    Text(
                                        text = when (envelope.envelopeType) {
                                            EnvelopeType.SAVINGS_GOAL -> "GOAL"
                                            EnvelopeType.ASSET_RESERVE -> "ASSET"
                                            EnvelopeType.DEBT_PAYOFF -> "DEBT"
                                            EnvelopeType.RESERVE -> "RESERVE"
                                            EnvelopeType.SPENDING -> ""
                                        },
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        softWrap = false,
                                        color = finColors.walletBlue,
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
                        text = formatter.formatOverview(envelope.currentBalance),
                        style = MaterialTheme.financialTypography.medium,
                        fontWeight = FontWeight.Bold,
                        color = if (envelope.currentBalance >= 0) finColors.income else finColors.expense,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (envelope.currentBalance >= 0) "Available" else "Overspent",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (envelope.currentBalance >= 0) MaterialTheme.colorScheme.onSurfaceVariant else finColors.expense
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
            Spacer(modifier = Modifier.height(8.dp))

            // Row 2: Target & Cap Header (if set)
            if (envelope.monthlyTarget > 0.0 || envelope.capAmount > 0.0) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (envelope.monthlyTarget > 0.0) {
                        Text(
                            text = "Target: ${formatter.formatOverview(envelope.monthlyTarget)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Spacer(modifier = Modifier.width(1.dp))
                    }

                    if (envelope.capAmount > 0.0) {
                        Text(
                            text = "Cap: ${formatter.formatOverview(envelope.capAmount)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
            }

            // Progress Bar with Percentage or Flexible Budget indicator (aligned with EnvelopeHeroCard)
            val progressMetrics = remember(
                envelope.envelopeType,
                envelope.rolloverMode,
                envelope.currentBalance,
                envelope.totalSpent,
                envelope.monthlyTarget,
                envelope.capAmount
            ) {
                EnvelopeGoalMath.computeEnvelopeProgress(
                    envelopeType = envelope.envelopeType,
                    rolloverMode = envelope.rolloverMode,
                    currentBalance = envelope.currentBalance,
                    totalSpent = envelope.totalSpent,
                    monthlyTarget = envelope.monthlyTarget,
                    capAmount = envelope.capAmount
                )
            }
            val isSpending = progressMetrics.isSpending
            val hasTarget = progressMetrics.hasTarget
            val hasCap = progressMetrics.hasCap
            val progressPct = progressMetrics.progressPercent
            val progress = progressMetrics.progressRatio
            val progressLabel = progressMetrics.label

            if (hasTarget || hasCap) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier
                            .weight(1f)
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp)),
                        color = when {
                            envelope.currentBalance < 0.0 -> finColors.expense
                            isSpending && hasTarget && progressPct > 100 -> finColors.expense
                            else -> finColors.walletBlue
                        },
                        trackColor = MaterialTheme.colorScheme.surfaceVariant
                    )
                    Text(
                        text = progressLabel,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isSpending && hasTarget && progressPct > 100) finColors.expense
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
            } else {
                Surface(
                    shape = RoundedCornerShape(4.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                ) {
                    Text(
                        text = "Flexible Budget",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
            }

            // Metrics: Allocated & Spent
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Allocated: ${formatter.formatOverview(envelope.totalAllocated)}",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "Spent: ${formatter.formatOverview(envelope.totalSpent)}",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(8.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
            Spacer(modifier = Modifier.height(8.dp))

            // Row 3: Action Buttons [+ Fund] [Move] and Menu ⋮
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (envelope.currentBalance < 0.0 && onCoverDeficitClick != null) {
                        Button(
                            onClick = onCoverDeficitClick,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = finColors.expense,
                                contentColor = finColors.onExpense
                            ),
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .heightIn(min = 36.dp)
                        ) {
                            Text(
                                "Cover Deficit",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    } else {
                        Button(
                            onClick = onFundClick,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = finColors.income,
                                contentColor = finColors.onIncome
                            ),
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .heightIn(min = 36.dp)
                        ) {
                            Text(
                                "Fund",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = onTransferClick,
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .heightIn(min = 36.dp)
                    ) {
                        Text(
                            "Move",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (onEditClick != null) {
                    Box {
                        IconButton(
                            onClick = { menuExpanded = true },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(
                                Icons.Default.MoreVert,
                                contentDescription = "Envelope Options",
                                modifier = Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        DropdownMenu(
                            expanded = menuExpanded,
                            onDismissRequest = { menuExpanded = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("Edit") },
                                leadingIcon = {
                                    Icon(
                                        Icons.Default.Edit,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                },
                                onClick = {
                                    menuExpanded = false
                                    onEditClick()
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}
