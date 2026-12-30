package com.fidluc.moneymanager.feature.analytics.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.data.database.model.CreditCardUtilizationTuple
import com.fidluc.moneymanager.domain.privacy.PrivacyScalerMode
import com.fidluc.moneymanager.ui.theme.financialColors
import com.fidluc.moneymanager.ui.theme.financialTypography

/**
 * Credit Card Utilization Card displaying aggregate limits, borrowed balances,
 * 30% credit score risk thresholds, and per-card breakdown rows.
 * Strictly adheres to modifier-first parameter order and dynamic currency formatting.
 */
@Composable
fun CreditUtilizationCard(
    modifier: Modifier = Modifier,
    cards: List<CreditCardUtilizationTuple>,
    onCardClick: ((accountId: Long) -> Unit)? = null
) {
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors

    val configuredCards = remember(cards) { cards.filter { it.creditLimit > 0.0 } }
    val unconfiguredCards = remember(cards) { cards.filter { it.creditLimit <= 0.0 } }
    val hasConfiguredLimits = configuredCards.isNotEmpty()
    val totalLimit = remember(configuredCards) { configuredCards.sumOf { it.creditLimit } }
    val configuredBalance = remember(configuredCards) {
        configuredCards.sumOf { it.currentBalance.coerceAtLeast(0.0) }
    }
    val unconfiguredBalance = remember(unconfiguredCards) {
        unconfiguredCards.sumOf { it.currentBalance.coerceAtLeast(0.0) }
    }
    val totalUsedBalance = configuredBalance
    val overallPercentage = remember(totalLimit, configuredBalance) {
        if (totalLimit > 0.0) {
            ((configuredBalance / totalLimit) * 100.0).coerceAtLeast(0.0)
        } else 0.0
    }

    val overallColor = when {
        !hasConfiguredLimits -> MaterialTheme.colorScheme.onSurfaceVariant
        overallPercentage < 30.0 -> finColors.income
        overallPercentage <= 50.0 -> finColors.gold
        else -> finColors.expense
    }

    val overallContainerColor = when {
        !hasConfiguredLimits -> MaterialTheme.colorScheme.surfaceVariant
        overallPercentage < 30.0 -> finColors.incomeContainer
        overallPercentage <= 50.0 -> finColors.goldContainer
        else -> finColors.expenseContainer
    }
    val overallOnContainerColor = when {
        !hasConfiguredLimits -> MaterialTheme.colorScheme.onSurfaceVariant
        overallPercentage < 30.0 -> finColors.onIncomeContainer
        overallPercentage <= 50.0 -> finColors.onGoldContainer
        else -> finColors.onExpenseContainer
    }

    val statusLabel = when {
        !hasConfiguredLimits -> "Set card limits to track"
        overallPercentage < 30.0 -> "Healthy (<30%)"
        overallPercentage <= 50.0 -> "Caution (30-50%)"
        else -> "High Risk (>50%)"
    }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "CREDIT CARDS",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        letterSpacing = 1.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = statusLabel,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = overallColor
                    )
                }

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = overallContainerColor
                ) {
                    Text(
                        text = if (hasConfiguredLimits) "${overallPercentage.toInt()}%" else "No Limit",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = overallOnContainerColor,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            LinearProgressIndicator(
                progress = { (overallPercentage / 100.0).toFloat().coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp)),
                color = overallColor,
                trackColor = MaterialTheme.colorScheme.surfaceVariant
            )

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Total Used",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = formatter.format(totalUsedBalance),
                        style = MaterialTheme.financialTypography.medium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                    Text(
                        text = "Total Limit",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = if (hasConfiguredLimits) formatter.format(totalLimit) else "Not set",
                        style = MaterialTheme.financialTypography.medium,
                        color = if (hasConfiguredLimits) finColors.income else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (unconfiguredBalance > 0.0) {
                Spacer(modifier = Modifier.height(6.dp))
                val unconfiguredPrefix =
                    if (formatter.mode == PrivacyScalerMode.MASKED) "" else "+ "
                Text(
                    text = "${unconfiguredPrefix}${formatter.format(unconfiguredBalance)} on cards without limit",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (cards.isNotEmpty()) {
                Spacer(modifier = Modifier.height(12.dp))
                cards.forEach { card ->
                    val cardHasLimit = card.creditLimit > 0.0
                    val cardPercent = card.utilizationPercentage
                    val cardColor = when {
                        !cardHasLimit -> MaterialTheme.colorScheme.onSurfaceVariant
                        cardPercent < 30.0 -> finColors.income
                        cardPercent <= 50.0 -> finColors.gold
                        else -> finColors.expense
                    }

                    Surface(
                        onClick = { onCardClick?.invoke(card.accountId) },
                        enabled = onCardClick != null,
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 3.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = card.accountName,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = formatter.titleMaxLines,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (card.paymentDueDay > 0) {
                                    Text(
                                        text = "Due on day ${card.paymentDueDay}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = formatter.subtitleMaxLines,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.width(8.dp))

                            Column(horizontalAlignment = Alignment.End) {
                                if (!cardHasLimit) {
                                    Text(
                                        text = if (formatter.useCompactOnCards) {
                                            formatter.formatOverview(card.currentBalance)
                                        } else {
                                            formatter.formatExact(card.currentBalance)
                                        },
                                        style = MaterialTheme.financialTypography.small,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                    Text(
                                        text = "No limit",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                } else if (formatter.useCompactOnCards) {
                                    Text(
                                        text = "${formatter.formatOverview(card.currentBalance)} / ${
                                            formatter.formatOverview(
                                                card.creditLimit
                                            )
                                        }",
                                        style = MaterialTheme.financialTypography.small,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                } else {
                                    Text(
                                        text = formatter.formatExact(card.currentBalance),
                                        style = MaterialTheme.financialTypography.small,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                    Text(
                                        text = "/ ${formatter.formatExact(card.creditLimit)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                                Text(
                                    text = if (cardHasLimit) {
                                        "${cardPercent.toInt()}% Utilized${if (onCardClick != null) " ›" else ""}"
                                    } else {
                                        "No limit${if (onCardClick != null) " ›" else ""}"
                                    },
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = cardColor,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
