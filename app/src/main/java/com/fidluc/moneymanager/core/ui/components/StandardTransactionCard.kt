package com.fidluc.moneymanager.core.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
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
    allowExpand: Boolean = true,
    onCardClick: (() -> Unit)? = null,
    onDetailClick: (() -> Unit)? = null,
    onVoid: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null
) {
    val formatter = LocalFinancialPrivacyFormatter.current
    val dateFormat = LocalDateFormat.current
    val finColors = MaterialTheme.financialColors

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
        isIncome && incomeAccount != null && incomeAccount.displayPercentage < 100.0
    // Keep state in case we still want to toggle it or use it, though without the badge click it might be unused.
    // However, if we're "fixing the business logic leak", maybe we just calculate the real amount.
    // The instructions said: "reusing the existing calculation logic for totalDebit, stealthIncome, formatting, and date"
    var isStealthRevealed by remember { mutableStateOf(false) }

    val effectiveAmount =
        if (hasStealthIncome && !isStealthRevealed && formatter.mode != PrivacyScalerMode.MASKED) {
            totalDebit * (incomeAccount.displayPercentage / 100.0)
        } else {
            totalDebit
        }

    val effectivePrefix = when {
        hasStealthIncome && !isStealthRevealed && formatter.mode != PrivacyScalerMode.MASKED -> "~"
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

    val dateString = DateUtils.formatDate(transaction.journal.timestamp, dateFormat)

    val routingString = if (isTransfer && viewingAccountId != null) {
        if (viewingAccountId == debitLeg?.accountId) {
            "Received from $sourceAcc"
        } else if (viewingAccountId == creditLeg?.accountId) {
            "Transferred to $destAcc"
        } else {
            "$sourceAcc ➔ $destAcc"
        }
    } else {
        "$sourceAcc ➔ $destAcc"
    }

    val subtitleString = if (isTransfer) "$dateString • $routingString" else dateString

    FinancialListItem(
        title = transaction.journal.description,
        subtitle = subtitleString,
        amountText = "$effectivePrefix${formatter.format(effectiveAmount)}",
        amountColor = if (transaction.journal.isVoided) MaterialTheme.colorScheme.onSurfaceVariant else amountColor,
        modifier = modifier,
        isVoided = transaction.journal.isVoided,
        onClick = onCardClick,
        expandedContentSlot = if (allowExpand) {
            {
                Column {
                    Text(
                        text = "$sourceAcc ➔ $destAcc",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    if (onDetailClick != null || onVoid != null || onDelete != null) {
                        Spacer(modifier = Modifier.height(12.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (onDetailClick != null) {
                                TextButton(onClick = onDetailClick) {
                                    Text(
                                        text = "View Full Detail →",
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
                                        onClick = onVoid,
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = finColors.coral)
                                    ) {
                                        Text("Void", fontSize = 12.sp)
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                }

                                if (onDelete != null) {
                                    OutlinedButton(
                                        onClick = onDelete,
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
