package com.fidluc.moneymanager.feature.envelopes.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.core.ui.privacy.LocalDateFormat
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.core.utils.DateUtils
import com.fidluc.moneymanager.data.database.entity.EnvelopeTransactionEntity
import com.fidluc.moneymanager.data.database.model.EnvelopeMovementLedgerItem
import com.fidluc.moneymanager.ui.theme.financialColors
import com.fidluc.moneymanager.ui.theme.financialTypography

/**
 * Rich Cash Movement Item in the Envelope Audit Ledger.
 */
internal fun isSpilloverMovement(
    movementSource: String,
    journalEntryId: Long?,
    notes: String
): Boolean {
    val trimmedNotes = notes.trim()
    val hasSpilloverPrefix =
        trimmedNotes.startsWith("Auto-allocation (Spillover):", ignoreCase = true)
    if (movementSource == EnvelopeTransactionEntity.SOURCE_INCOME_RULE) {
        return hasSpilloverPrefix ||
                trimmedNotes.endsWith("(Spillover)", ignoreCase = true)
    }
    return movementSource == EnvelopeTransactionEntity.SOURCE_MANUAL &&
            journalEntryId != null &&
            hasSpilloverPrefix
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun EnvelopeMovementItem(
    modifier: Modifier = Modifier,
    transaction: EnvelopeMovementLedgerItem,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null
) {
    val formatter = LocalFinancialPrivacyFormatter.current
    val dateFormat = LocalDateFormat.current
    val finColors = MaterialTheme.financialColors
    val isTransfer = transaction.transferToEnvelopeId != null
    val isPositive = transaction.amount > 0.0
    val trimmedNotes = transaction.notes.trim()
    val isSpillover = isSpilloverMovement(
        movementSource = transaction.movementSource,
        journalEntryId = transaction.journalEntryId,
        notes = trimmedNotes
    )

    val titleText = when {
        isTransfer -> {
            val counterparty =
                transaction.transferEnvelopeName ?: "Envelope #${transaction.transferToEnvelopeId}"
            if (isPositive) "Transfer from $counterparty" else "Transfer to $counterparty"
        }

        !transaction.journalDescription.isNullOrBlank() -> {
            transaction.journalDescription
        }

        transaction.notes.isNotBlank() -> {
            transaction.notes
        }

        isPositive -> "Manual Allocation / Pool Fund"
        else -> "Expense Debit"
    }

    val movementColor = when {
        isTransfer -> finColors.walletBlue
        isPositive -> finColors.income
        else -> finColors.expense
    }

    val movementIcon = when {
        isTransfer -> Icons.Default.Refresh
        isPositive -> Icons.Default.Add
        else -> Icons.Default.KeyboardArrowDown
    }

    val typeBadgeText = when {
        isTransfer -> if (isPositive) "TRANSFER IN" else "TRANSFER OUT"
        isPositive -> "INFLOW"
        else -> "OUTFLOW"
    }

    val sourceBadgeText = when {
        isTransfer -> "Transfer"
        transaction.journalEntryId == null -> "Manual"
        else -> when (transaction.journalSourceType?.uppercase()) {
            "DEPRECIATION" -> "Asset Depr."
            "STATEMENT_IMPORT" -> "Import"
            "RECURRING_RULE" -> "Recurring"
            "MANUAL" -> "Ledger"
            null, "" -> "Ledger"
            else -> transaction.journalSourceType.replace("_", " ")
                .lowercase()
                .replaceFirstChar { it.titlecase() }
        }
    }

    val interactionSource = remember { MutableInteractionSource() }
    val indication = if (onClick != null) LocalIndication.current else null

    Card(
        shape = RoundedCornerShape(10.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (onClick != null || onLongClick != null) {
                    Modifier.combinedClickable(
                        interactionSource = interactionSource,
                        indication = indication,
                        onClick = { onClick?.invoke() },
                        onLongClick = onLongClick
                    )
                } else {
                    Modifier
                }
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .background(movementColor.copy(alpha = 0.12f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = movementIcon,
                        contentDescription = null,
                        tint = movementColor,
                        modifier = Modifier.size(18.dp)
                    )
                }

                Column(modifier = Modifier.weight(1f, fill = false)) {
                    Text(
                        text = titleText,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = formatter.titleMaxLines,
                        overflow = TextOverflow.Ellipsis
                    )

                    Spacer(modifier = Modifier.height(2.dp))

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = movementColor.copy(alpha = 0.12f)
                        ) {
                            Text(
                                text = typeBadgeText,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = movementColor,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                            )
                        }

                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
                        ) {
                            Text(
                                text = sourceBadgeText,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                            )
                        }

                        if (isSpillover) {
                            Surface(
                                shape = RoundedCornerShape(4.dp),
                                color = finColors.gold.copy(alpha = 0.14f)
                            ) {
                                Text(
                                    text = "Spillover",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = finColors.gold,
                                    maxLines = 1,
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                )
                            }
                        }

                        Text(
                            text = DateUtils.formatRelativeDate(transaction.timestamp),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Text(
                            text = "• ${
                                DateUtils.formatDateWithTime(
                                    transaction.timestamp,
                                    dateFormat
                                )
                            }",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            Text(
                text = formatter.format(transaction.amount),
                style = MaterialTheme.financialTypography.medium,
                color = movementColor
            )
        }
    }
}

