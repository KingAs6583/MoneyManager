package com.fidluc.moneymanager.core.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.core.ui.privacy.LocalDateFormat
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.core.ui.privacy.PrivacyScalerMode
import com.fidluc.moneymanager.core.utils.DateUtils
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.EntryType
import com.fidluc.moneymanager.data.database.model.JournalWithLegs
import com.fidluc.moneymanager.ui.theme.financialColors
import com.fidluc.moneymanager.ui.theme.financialTypography

private data class TransactionCardData(
    val totalDebit: Double,
    val isIncome: Boolean,
    val isExpense: Boolean,
    val isTransfer: Boolean,
    val sourceAcc: String,
    val destAcc: String,
    val incomeAccount: AccountEntity?,
    val hasStealthIncome: Boolean,
    val amountColor: Color,
    val effectivePrefix: String,
    val routingString: String
)

/**
 * Standard reusable transaction card for Ledger, Account Detail, Category Detail,
 * and Dashboard screens.
 *
 * Automatically binds:
 * - [LocalFinancialPrivacyFormatter] for currency symbols, public privacy scaling, and masked mode
 * - [LocalDateFormat] for standardized date formatting without passing formats down screens
 * - Material 3 semantic financial colors (income emerald, expense rose, transfer blue)
 * - Tabular figures (tnum) to eliminate number jumping
 */
@Composable
fun StandardTransactionCard(
    transaction: JournalWithLegs,
    modifier: Modifier = Modifier,
    accountMap: Map<Long, AccountEntity> = emptyMap(),
    viewingAccountId: Long? = null,
    showDate: Boolean = true,
    allowExpand: Boolean = true,
    isSelectionMode: Boolean = false,
    isSelected: Boolean = false,
    runningBalance: Double? = null,
    onCardClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    onDetailClick: (() -> Unit)? = null,
    onVoid: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null
) {
    val formatter = LocalFinancialPrivacyFormatter.current
    val dateFormat = LocalDateFormat.current
    val finColors = MaterialTheme.financialColors

    val cardData = remember(
        transaction,
        accountMap,
        viewingAccountId,
        finColors,
        formatter.isStealthModeEnabled
    ) {
        val totalDebit = transaction.legs
            .filter { it.entryType == EntryType.DEBIT }
            .sumOf { it.amount }

        val types = transaction.legs.mapNotNull { accountMap[it.accountId]?.type }
        val isIncome = types.any { it == AccountType.INCOME }
        val isExpense = types.any { it == AccountType.EXPENSE }
        val isTransfer = !isIncome && !isExpense

        val creditLeg = transaction.legs.find { it.entryType == EntryType.CREDIT }
        val debitLeg = transaction.legs.find { it.entryType == EntryType.DEBIT }
        val sourceAcc = accountMap[creditLeg?.accountId]?.name ?: "Source"
        val destAcc = accountMap[debitLeg?.accountId]?.name ?: "Destination"

        val incomeAccount = transaction.legs.mapNotNull { accountMap[it.accountId] }
            .firstOrNull { it.type == AccountType.INCOME }
        val hasStealthIncome =
            isIncome && incomeAccount != null && incomeAccount.displayPercentage < 100.0 && formatter.isStealthModeEnabled

        val effectivePrefix = when {
            isTransfer && viewingAccountId == creditLeg?.accountId -> "-"
            isTransfer && viewingAccountId == debitLeg?.accountId -> "+"
            isIncome -> "+"
            isExpense -> "-"
            else -> ""
        }
        val amountColor = when {
            isTransfer && viewingAccountId == creditLeg?.accountId -> finColors.expense
            isTransfer && viewingAccountId == debitLeg?.accountId -> finColors.income
            isIncome -> finColors.income
            isExpense -> finColors.expense
            else -> finColors.walletBlue
        }

        val routingString = if (isTransfer && viewingAccountId != null) {
            when (viewingAccountId) {
                debitLeg?.accountId -> {
                    "Received from $sourceAcc"
                }

                creditLeg?.accountId -> {
                    "Transferred to $destAcc"
                }

                else -> {
                    "$sourceAcc -> $destAcc"
                }
            }
        } else {
            "$sourceAcc -> $destAcc"
        }

        TransactionCardData(
            totalDebit = totalDebit,
            isIncome = isIncome,
            isExpense = isExpense,
            isTransfer = isTransfer,
            sourceAcc = sourceAcc,
            destAcc = destAcc,
            incomeAccount = incomeAccount,
            hasStealthIncome = hasStealthIncome,
            amountColor = amountColor,
            effectivePrefix = effectivePrefix,
            routingString = routingString
        )
    }

    var isStealthRevealed by remember { mutableStateOf(false) }

    val effectiveAmount =
        if (cardData.hasStealthIncome && !isStealthRevealed && formatter.mode != PrivacyScalerMode.MASKED) {
            cardData.totalDebit * (cardData.incomeAccount!!.displayPercentage / 100.0)
        } else {
            cardData.totalDebit
        }

    val displayPrefix =
        if (cardData.hasStealthIncome && !isStealthRevealed && formatter.mode != PrivacyScalerMode.MASKED) {
            "~"
        } else {
            cardData.effectivePrefix
        }

    val dateString = remember(transaction.journal.timestamp, dateFormat) {
        DateUtils.formatDate(transaction.journal.timestamp, dateFormat)
    }
    val timeString = remember(transaction.journal.timestamp) {
        DateUtils.formatDate(transaction.journal.timestamp, "hh:mm a")
    }

    val (displayTitle, subtitleString) = remember(
        transaction,
        accountMap,
        cardData,
        showDate,
        dateString,
        timeString
    ) {
        val incomeLeg =
            transaction.legs.find { accountMap[it.accountId]?.type == AccountType.INCOME }
        val expenseLeg =
            transaction.legs.find { accountMap[it.accountId]?.type == AccountType.EXPENSE }
        val categoryName = when {
            incomeLeg != null -> accountMap[incomeLeg.accountId]?.name
            expenseLeg != null -> accountMap[expenseLeg.accountId]?.name
            else -> null
        }

        val legNote =
            transaction.legs.map { it.notes }.firstOrNull { it.isNotBlank() }?.trim() ?: ""
        val journalDesc = transaction.journal.description.trim()

        val isGenericPlaceholder = journalDesc.isBlank() ||
                journalDesc.equals("Expense", ignoreCase = true) ||
                journalDesc.equals("Income", ignoreCase = true) ||
                journalDesc.equals("Transfer", ignoreCase = true) ||
                journalDesc.equals("Self Transfer", ignoreCase = true)

        val customNote = when {
            !isGenericPlaceholder -> journalDesc
            legNote.isNotBlank() -> legNote
            else -> null
        }

        // Title: show custom note if entered, otherwise show Category name (e.g. "Salary" instead of "Income"), fallback to routing
        val title = customNote ?: categoryName ?: cardData.routingString

        // Subtitle (like old way): time/date • routingString (Source -> Destination)
        val timeOrDate = if (!showDate) timeString else dateString
        val subtitle = if (cardData.routingString.isNotBlank() && cardData.routingString != title) {
            "$timeOrDate • ${cardData.routingString}"
        } else {
            timeOrDate
        }

        Pair(title, subtitle)
    }

    var showVoidConfirm by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    if (showVoidConfirm) {
        ConfirmationDialog(
            title = "Void Transaction",
            message = "Are you sure you want to void this transaction? A balanced reversal entry will be posted.",
            onConfirm = {
                showVoidConfirm = false
                onVoid?.invoke()
            },
            onDismiss = { showVoidConfirm = false }
        )
    }

    if (showDeleteConfirm) {
        ConfirmationDialog(
            title = "Delete Transaction",
            message = "Are you sure you want to permanently delete this transaction?",
            onConfirm = {
                showDeleteConfirm = false
                onDelete?.invoke()
            },
            onDismiss = { showDeleteConfirm = false }
        )
    }

    FinancialListItem(
        title = displayTitle,
        subtitle = subtitleString,
        amountText = "$displayPrefix${formatter.formatOverview(effectiveAmount)}",
        amountColor = if (transaction.journal.isVoided) MaterialTheme.colorScheme.onSurfaceVariant else cardData.amountColor,
        supportingAmountText = runningBalance?.let { "Bal: ${formatter.formatOverview(it)}" },
        modifier = modifier,
        isVoided = transaction.journal.isVoided,
        isSelected = isSelected,
        leadingIconSlot = if (isSelectionMode) {
            {
                androidx.compose.material3.Checkbox(
                    checked = isSelected,
                    onCheckedChange = null
                )
            }
        } else {
            null
        },
        onClick = onCardClick,
        onLongClick = onLongClick,
        expandedContentSlot = if (allowExpand && !isSelectionMode) {
            {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    transaction.legs.forEach { leg ->
                        val acc = accountMap[leg.accountId]
                        val accName = acc?.name ?: "Account"
                        val (legPrefix, legColor) = when (acc?.type) {
                            AccountType.INCOME -> if (leg.entryType == EntryType.CREDIT) "+" to finColors.income else "-" to finColors.expense
                            AccountType.EXPENSE -> if (leg.entryType == EntryType.DEBIT) "-" to finColors.expense else "+" to finColors.income
                            AccountType.LIABILITY -> if (leg.entryType == EntryType.DEBIT) "+" to finColors.income else "-" to finColors.expense
                            AccountType.ASSET, AccountType.EQUITY, null -> if (leg.entryType == EntryType.DEBIT) "+" to finColors.income else "-" to finColors.expense
                        }
                        val legRole = if (leg.entryType == EntryType.DEBIT) "Dr" else "Cr"
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "$accName ($legRole)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "$legPrefix${formatter.format(leg.amount)}",
                                style = MaterialTheme.financialTypography.small,
                                color = legColor
                            )
                        }
                    }

                    if (onDetailClick != null || onVoid != null || onDelete != null) {
                        Spacer(modifier = Modifier.height(4.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (onDetailClick != null) {
                                TextButton(onClick = onDetailClick) {
                                    Text(
                                        text = "View Details",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = finColors.income
                                    )
                                }
                            } else {
                                Spacer(modifier = Modifier.width(1.dp))
                            }

                            Row {
                                if (onVoid != null && !transaction.journal.isVoided) {
                                    OutlinedButton(
                                        onClick = { showVoidConfirm = true },
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = finColors.coral)
                                    ) {
                                        Text("Void", fontSize = 12.sp)
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                }

                                if (onDelete != null) {
                                    OutlinedButton(
                                        onClick = { showDeleteConfirm = true },
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = finColors.expense)
                                    ) {
                                        Text("Delete", fontSize = 12.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else null
    )
}
