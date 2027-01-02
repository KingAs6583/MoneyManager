package com.fidluc.moneymanager.feature.accounts.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.core.ui.icons.ArrowDropDown
import com.fidluc.moneymanager.core.ui.icons.ArrowDropUp
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.domain.privacy.PrivacyScalerMode
import com.fidluc.moneymanager.feature.accounts.AccountDetailHeaderUiState
import com.fidluc.moneymanager.ui.theme.financialColors
import com.fidluc.moneymanager.ui.theme.financialTypography
import java.util.Locale
import kotlin.math.abs

@Composable
internal fun AccountDetailHeaderCard(
    headerState: AccountDetailHeaderUiState,
    onOpenEnvelopeTransfer: () -> Unit,
    onOpenAccountTransfer: () -> Unit
) {
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors
    var isHeaderExpanded by rememberSaveable { mutableStateOf(false) }

    val effectivePct = headerState.account?.displayPercentage ?: 100.0
    val isMasked = formatter.mode == PrivacyScalerMode.MASKED
    val appliesStealthScaling = !isMasked &&
            formatter.isStealthModeEnabled &&
            effectivePct < 100.0 &&
            !headerState.isPersonAccount &&
            !headerState.isCreditCard &&
            !headerState.isLoanAccount
    val stealthFactor = if (appliesStealthScaling) effectivePct / 100.0 else 1.0
    val stealthPrefix = if (appliesStealthScaling) "~" else ""

    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
            if (headerState.showCarryOver) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Opening: $stealthPrefix${formatter.formatExact(headerState.openingBalance * stealthFactor)}",
                        style = MaterialTheme.financialTypography.caption,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .padding(end = 8.dp)
                    )
                    Text(
                        text = "Closing: $stealthPrefix${formatter.formatExact(headerState.closingBalance * stealthFactor)}",
                        style = MaterialTheme.financialTypography.caption,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            when {
                headerState.isPersonAccount -> {
                    val isPayable = headerState.account?.subType == AccountSubType.PAYABLE
                    val receivableSigned =
                        if (isPayable) -headerState.balance else headerState.balance
                    val positionLabel = when {
                        receivableSigned > 0.005 -> "OWES YOU"
                        receivableSigned < -0.005 -> "YOU OWE"
                        else -> "SETTLED IN FULL"
                    }
                    val positionColor = when {
                        receivableSigned > 0.005 -> finColors.income
                        receivableSigned < -0.005 -> finColors.expense
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    CompactHeaderTitleRow(
                        label = positionLabel,
                        labelColor = positionColor,
                        amountText = formatter.formatExact(abs(receivableSigned)),
                        amountColor = positionColor,
                        isExpanded = isHeaderExpanded,
                        onToggleExpand = { isHeaderExpanded = !isHeaderExpanded }
                    )
                    AnimatedVisibility(visible = isHeaderExpanded) {
                        HeaderSingleActionRow(
                            actionText = "Record Payment",
                            actionColor = MaterialTheme.colorScheme.primary,
                            onClick = onOpenAccountTransfer
                        )
                    }
                }

                headerState.isCreditCard -> {
                    CompactHeaderTitleRow(
                        label = "OUTSTANDING BALANCE",
                        labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        amountText = formatter.formatExact(headerState.balance),
                        amountColor = if (headerState.balance > 0.0) finColors.expense else finColors.income,
                        isExpanded = isHeaderExpanded,
                        onToggleExpand = { isHeaderExpanded = !isHeaderExpanded }
                    )
                    AnimatedVisibility(visible = isHeaderExpanded) {
                        Column {
                            if (headerState.creditLimit > 0.0) {
                                Spacer(modifier = Modifier.height(6.dp))
                                LinearProgressIndicator(
                                    progress = {
                                        (headerState.creditUtilizationPercent / 100.0).toFloat()
                                            .coerceIn(0f, 1f)
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(5.dp)
                                        .clip(RoundedCornerShape(3.dp)),
                                    color = when {
                                        headerState.creditUtilizationPercent > 70.0 -> finColors.expense
                                        headerState.creditUtilizationPercent > 30.0 -> finColors.gold
                                        else -> finColors.income
                                    },
                                    trackColor = MaterialTheme.colorScheme.surfaceVariant
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "Limit: ${formatter.formatExact(headerState.creditLimit)} (${
                                            String.format(
                                                Locale.US,
                                                "%.1f%%",
                                                headerState.creditUtilizationPercent
                                            )
                                        })",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier
                                            .weight(1f, fill = false)
                                            .padding(end = 8.dp)
                                    )
                                    Text(
                                        text = "Available: ${formatter.format(headerState.availableCredit)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            if (headerState.paymentDueDay > 0 || headerState.billingCycleDay > 0) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    if (headerState.billingCycleDay > 0) {
                                        Text(
                                            text = "Cycle Day: ${headerState.billingCycleDay}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier
                                                .weight(1f, fill = false)
                                                .padding(end = 8.dp)
                                        )
                                    }
                                    if (headerState.paymentDueDay > 0) {
                                        Text(
                                            text = "Payment Due: Day ${headerState.paymentDueDay}",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = finColors.expense,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }

                            HeaderSingleActionRow(
                                actionText = "Pay Card Bill",
                                actionColor = finColors.expense,
                                onClick = onOpenAccountTransfer
                            )
                        }
                    }
                }

                headerState.isLoanAccount -> {
                    CompactHeaderTitleRow(
                        label = "REMAINING LOAN PRINCIPAL",
                        labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        amountText = formatter.formatExact(abs(headerState.balance)),
                        amountColor = if (headerState.balance > 0.0) finColors.expense else finColors.income,
                        isExpanded = isHeaderExpanded,
                        onToggleExpand = { isHeaderExpanded = !isHeaderExpanded }
                    )
                    AnimatedVisibility(visible = isHeaderExpanded) {
                        HeaderSingleActionRow(
                            actionText = "Record Payment",
                            actionColor = finColors.expense,
                            onClick = onOpenAccountTransfer
                        )
                    }
                }

                else -> {
                    val displayedBalance = headerState.balance * stealthFactor
                    CompactHeaderTitleRow(
                        label = "CURRENT BALANCE",
                        labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        amountText = stealthPrefix + formatter.formatExact(displayedBalance),
                        amountColor = if (displayedBalance >= 0.0) finColors.income else finColors.expense,
                        isExpanded = isHeaderExpanded,
                        onToggleExpand = { isHeaderExpanded = !isHeaderExpanded }
                    )
                    AnimatedVisibility(visible = isHeaderExpanded) {
                        Column {
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                TextButton(
                                    onClick = onOpenEnvelopeTransfer,
                                    modifier = Modifier.heightIn(min = 40.dp)
                                ) {
                                    Text(
                                        text = "To Envelope",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = finColors.walletBlue
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                TextButton(
                                    onClick = onOpenAccountTransfer,
                                    modifier = Modifier.heightIn(min = 40.dp)
                                ) {
                                    Text(
                                        text = "Transfer",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CompactHeaderTitleRow(
    label: String,
    labelColor: Color,
    amountText: String,
    amountColor: Color,
    isExpanded: Boolean,
    onToggleExpand: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = labelColor,
            letterSpacing = 1.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = amountText,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = amountColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            IconButton(
                onClick = onToggleExpand,
                modifier = Modifier.sizeIn(minWidth = 44.dp, minHeight = 44.dp)
            ) {
                Icon(
                    imageVector = if (isExpanded) Icons.Filled.ArrowDropUp else Icons.Filled.ArrowDropDown,
                    contentDescription = if (isExpanded) "Collapse Header" else "Expand Header",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun HeaderSingleActionRow(
    actionText: String,
    actionColor: Color,
    onClick: () -> Unit
) {
    Column {
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = onClick, modifier = Modifier.heightIn(min = 40.dp)) {
                Text(
                    text = actionText,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = actionColor
                )
            }
        }
    }
}
