package com.fidluc.moneymanager.feature.ledger.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.core.ui.privacy.FinancialPrivacyFormatter
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.EnvelopeEntity
import com.fidluc.moneymanager.data.database.entity.EnvelopeTransactionEntity
import com.fidluc.moneymanager.data.database.entity.ImportBatchEntity
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.EntryType
import com.fidluc.moneymanager.data.database.model.JournalWithLegs
import com.fidluc.moneymanager.data.database.model.SourceType
import com.fidluc.moneymanager.feature.ledger.LinkedSplitItem
import com.fidluc.moneymanager.ui.theme.financialColors
import com.fidluc.moneymanager.ui.theme.financialTypography
import kotlin.math.abs

@Composable
internal fun TransactionDetailHeaderSection(
    transaction: JournalWithLegs,
    accountMap: Map<Long, AccountEntity>,
    totalDebit: Double,
    isIncome: Boolean,
    isExpense: Boolean,
    amountPrefix: String,
    amountColor: Color,
    dateString: String,
    formatter: FinancialPrivacyFormatter,
    modifier: Modifier = Modifier
) {
    val finColors = MaterialTheme.financialColors

    Column(modifier = modifier.padding(top = 4.dp)) {
        Surface(
            shape = RoundedCornerShape(6.dp),
            color = amountColor.copy(alpha = 0.15f)
        ) {
            Text(
                text = when {
                    isIncome -> "INCOME"
                    isExpense -> "EXPENSE"
                    else -> "TRANSFER"
                },
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = amountColor,
                letterSpacing = 1.sp,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        val legNote =
            transaction.legs.firstOrNull { it.notes.isNotBlank() }?.notes?.trim()
                ?: ""
        val journalDesc = transaction.journal.description.trim()
        val isGenericDesc = journalDesc.isBlank() ||
                journalDesc.equals("Expense", ignoreCase = true) ||
                journalDesc.equals("Income", ignoreCase = true) ||
                journalDesc.equals("Transfer", ignoreCase = true) ||
                journalDesc.equals("Self Transfer", ignoreCase = true)

        val incomeLeg =
            transaction.legs.find { accountMap[it.accountId]?.type == AccountType.INCOME }
        val expenseLeg =
            transaction.legs.find { accountMap[it.accountId]?.type == AccountType.EXPENSE }
        val categoryName = when {
            incomeLeg != null -> accountMap[incomeLeg.accountId]?.name
            expenseLeg != null -> accountMap[expenseLeg.accountId]?.name
            else -> null
        }

        val detailTitle = when {
            !isGenericDesc -> journalDesc
            legNote.isNotBlank() -> legNote
            categoryName != null -> categoryName
            isIncome -> "Income Transaction"
            isExpense -> "Expense Transaction"
            else -> "Self Transfer"
        }

        Text(
            text = detailTitle,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )

        Spacer(modifier = Modifier.height(4.dp))

        Text(
            text = dateString,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(modifier = Modifier.height(12.dp))

        Text(
            text = "$amountPrefix${formatter.format(totalDebit)}",
            style = MaterialTheme.financialTypography.hero,
            color = if (transaction.journal.isVoided) MaterialTheme.colorScheme.onSurfaceVariant else amountColor
        )

        if (transaction.journal.isVoided) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "VOIDED / REVERSED",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = finColors.expense,
                modifier = Modifier
                    .background(
                        finColors.expense.copy(alpha = 0.15f),
                        RoundedCornerShape(4.dp)
                    )
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            )
        }
    }
}

@Composable
internal fun TransactionLedgerLegsCard(
    transaction: JournalWithLegs,
    accountMap: Map<Long, AccountEntity>,
    formatter: FinancialPrivacyFormatter,
    modifier: Modifier = Modifier
) {
    val finColors = MaterialTheme.financialColors

    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = modifier
            .fillMaxWidth()
            .border(
                1.dp,
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                RoundedCornerShape(14.dp)
            )
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "LEDGER LEGS",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                letterSpacing = 1.sp
            )

            transaction.legs.forEachIndexed { index, leg ->
                val acc = accountMap[leg.accountId]
                val accName = acc?.name ?: "Account"
                val (legPrefix, legColor) = when (acc?.type) {
                    AccountType.INCOME -> if (leg.entryType == EntryType.CREDIT) "+" to finColors.income else "-" to finColors.expense
                    AccountType.EXPENSE -> if (leg.entryType == EntryType.DEBIT) "-" to finColors.expense else "+" to finColors.income
                    AccountType.LIABILITY -> if (leg.entryType == EntryType.DEBIT) "+" to finColors.income else "-" to finColors.expense
                    AccountType.ASSET, AccountType.EQUITY, null -> if (leg.entryType == EntryType.DEBIT) "+" to finColors.income else "-" to finColors.expense
                }
                val legRole =
                    if (leg.entryType == EntryType.DEBIT) "Debit (Dr)" else "Credit (Cr)"

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f, fill = false)) {
                        Text(
                            text = accName,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (acc != null) {
                            Text(
                                text = "${acc.subType.name.replace("_", " ")} • $legRole",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Text(
                        text = "$legPrefix${formatter.format(leg.amount)}",
                        style = MaterialTheme.financialTypography.medium,
                        color = legColor
                    )
                }
                if (index < transaction.legs.size - 1) {
                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 4.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f)
                    )
                }
            }
        }
    }
}

@Composable
internal fun TransactionEnvelopeImpactCard(
    envelopeTransactions: List<EnvelopeTransactionEntity>,
    envelopeMap: Map<Long, EnvelopeEntity>,
    formatter: FinancialPrivacyFormatter,
    modifier: Modifier = Modifier
) {
    val finColors = MaterialTheme.financialColors

    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = modifier
            .fillMaxWidth()
            .border(
                1.dp,
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                RoundedCornerShape(14.dp)
            )
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "VIRTUAL ENVELOPE ALLOCATION",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                letterSpacing = 1.sp
            )

            envelopeTransactions.forEachIndexed { index, envTx ->
                val envName = envelopeMap[envTx.envelopeId]?.name ?: "Envelope"
                val isPositive = envTx.amount >= 0
                val envPrefix = if (isPositive) "+" else "-"
                val envColor = if (isPositive) finColors.income else finColors.expense

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = envName,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "$envPrefix${formatter.format(abs(envTx.amount))}",
                        style = MaterialTheme.financialTypography.medium,
                        color = envColor,
                        maxLines = 1,
                        softWrap = false
                    )
                }
                if (index < envelopeTransactions.size - 1) {
                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 4.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f)
                    )
                }
            }
        }
    }
}

@Composable
internal fun TransactionMetadataCard(
    transaction: JournalWithLegs,
    importBatch: ImportBatchEntity?,
    formatter: FinancialPrivacyFormatter,
    modifier: Modifier = Modifier
) {
    val finColors = MaterialTheme.financialColors

    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = modifier
            .fillMaxWidth()
            .border(
                1.dp,
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                RoundedCornerShape(14.dp)
            )
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "DETAILS",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                letterSpacing = 1.sp
            )

            if (transaction.journal.referenceNo.isNotBlank()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Reference #",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    Text(
                        transaction.journal.referenceNo,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Source",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    softWrap = false
                )
                Spacer(modifier = Modifier.weight(1f))
                val sourceLabel = when (transaction.journal.sourceType) {
                    SourceType.STATEMENT_IMPORT -> {
                        val fmt = importBatch?.sourceName?.trim().orEmpty()
                        if (fmt.isNotEmpty() && !fmt.equals(
                                "STATEMENT_SANDBOX",
                                ignoreCase = true
                            )
                        ) {
                            val prettyFmt = when (fmt.uppercase()) {
                                "EXCEL" -> "Excel"
                                "PDF" -> "PDF"
                                "CSV" -> "CSV"
                                else -> fmt
                            }
                            "Statement Import · $prettyFmt"
                        } else {
                            "Statement Import"
                        }
                    }

                    SourceType.RECURRING_RULE -> "Recurring Rule"
                    SourceType.DEPRECIATION -> "Depreciation"
                    SourceType.MANUAL -> "Manual"
                }
                Text(
                    sourceLabel,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            importBatch?.fileName?.takeIf { it.isNotBlank() }?.let { fileName ->
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        "Statement File",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        fileName,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            transaction.journal.paymentRail?.takeIf { it.isNotBlank() }?.let { rail ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Payment Rail",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    Text(
                        rail,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (transaction.journal.taxAmount > 0.0) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Tax / GST",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        formatter.format(transaction.journal.taxAmount),
                        style = MaterialTheme.financialTypography.small,
                        color = finColors.coral,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            if (transaction.journal.frictionalCost > 0.0) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Frictional Fees",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        formatter.format(transaction.journal.frictionalCost),
                        style = MaterialTheme.financialTypography.small,
                        color = finColors.coral,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            val notes = transaction.legs.firstOrNull { it.notes.isNotBlank() }?.notes
            if (!notes.isNullOrBlank() && !notes.equals(
                    transaction.journal.description.trim(),
                    ignoreCase = true
                )
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        "Notes",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    SelectionContainer {
                        Text(
                            notes,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            val bankNarration = transaction.journal.bankNarration?.trim()
            if (!bankNarration.isNullOrBlank()) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        "Original Bank Narration",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        SelectionContainer {
                            Text(
                                bankNarration,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun TransactionLinkedSplitsCard(
    linkedSplits: List<LinkedSplitItem>,
    formatter: FinancialPrivacyFormatter,
    onNavigateToTransaction: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val finColors = MaterialTheme.financialColors

    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
        ),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Linked P2P Splits",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            linkedSplits.forEach { split ->
                val rowModifier = Modifier.fillMaxWidth()
                val rowContent: @Composable () -> Unit = {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = split.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = formatter.format(split.amount),
                            style = MaterialTheme.financialTypography.small,
                            fontWeight = FontWeight.SemiBold,
                            color = finColors.walletBlue
                        )
                    }
                }
                if (split.isNavigable) {
                    Surface(
                        onClick = { onNavigateToTransaction(split.journalId) },
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surface,
                        modifier = rowModifier,
                        content = rowContent
                    )
                } else {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surface,
                        modifier = rowModifier,
                        content = rowContent
                    )
                }
            }
        }
    }
}

@Composable
internal fun TransactionDetailActionsSection(
    transaction: JournalWithLegs,
    onEditRuleClick: () -> Unit,
    onVoidClick: () -> Unit,
    onDeleteClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val finColors = MaterialTheme.financialColors

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (transaction.journal.sourceType == SourceType.STATEMENT_IMPORT &&
            !transaction.journal.isVoided &&
            transaction.legs.size == 2 &&
            transaction.journal.linkedAssetId == null
        ) {
            OutlinedButton(
                onClick = onEditRuleClick,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Edit,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Edit & Save Rule",
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
        if (!transaction.journal.isVoided) {
            OutlinedButton(
                onClick = onVoidClick,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
            ) {
                Text(
                    text = "Void / Reverse Transaction",
                    fontWeight = FontWeight.Bold,
                    color = finColors.gold
                )
            }
        } else {
            OutlinedButton(
                onClick = {},
                enabled = false,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
            ) {
                Text(
                    text = "Transaction Already Voided",
                    fontWeight = FontWeight.Normal,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        OutlinedButton(
            onClick = onDeleteClick,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Delete,
                contentDescription = null,
                tint = finColors.rose,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "Delete Transaction",
                fontWeight = FontWeight.Bold,
                color = finColors.rose
            )
        }
    }
}
