package com.fidluc.moneymanager.core.ui.components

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
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.core.ui.privacy.LocalDateFormat
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.core.utils.DateUtils
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.EntryType
import com.fidluc.moneymanager.data.database.model.JournalWithLegs
import com.fidluc.moneymanager.data.database.model.SourceType
import com.fidluc.moneymanager.domain.privacy.PrivacyScalerMode
import com.fidluc.moneymanager.ui.theme.financialColors
import com.fidluc.moneymanager.ui.theme.financialTypography

internal enum class TransferColorRole {
    INCOME,
    EXPENSE,
    NEUTRAL
}

internal data class TransferPresentation(
    val prefix: String,
    val colorRole: TransferColorRole,
    val routingString: String
)

internal fun resolveTransferPresentation(
    isIncome: Boolean,
    isExpense: Boolean,
    isTransfer: Boolean,
    viewingAccountId: Long?,
    debitAccountId: Long?,
    creditAccountId: Long?,
    sourceAcc: String,
    destAcc: String,
    viewingSubType: AccountSubType?,
    sourceSubType: AccountSubType?,
    destSubType: AccountSubType?
): TransferPresentation {
    val isP2pReceivableView = isTransfer && viewingSubType == AccountSubType.RECEIVABLE
    val isP2pPayableView = isTransfer && viewingSubType == AccountSubType.PAYABLE
    val isLoanView = isTransfer && viewingSubType == AccountSubType.LOAN
    val isCreditCardView = isTransfer && viewingSubType == AccountSubType.CREDIT_CARD

    val prefix = when {
        isP2pReceivableView && viewingAccountId == debitAccountId -> "-"
        isP2pReceivableView && viewingAccountId == creditAccountId -> "+"
        isP2pPayableView && viewingAccountId == creditAccountId -> "+"
        isP2pPayableView && viewingAccountId == debitAccountId -> "-"
        isLoanView && viewingAccountId == debitAccountId -> "-"
        isLoanView && viewingAccountId == creditAccountId -> "+"
        isTransfer && viewingAccountId == creditAccountId -> "-"
        isTransfer && viewingAccountId == debitAccountId -> "+"
        isIncome -> "+"
        isExpense -> "-"
        else -> ""
    }
    val colorRole = when {
        isP2pReceivableView && viewingAccountId == debitAccountId -> TransferColorRole.EXPENSE
        isP2pReceivableView && viewingAccountId == creditAccountId -> TransferColorRole.INCOME
        isP2pPayableView && viewingAccountId == creditAccountId -> TransferColorRole.INCOME
        isP2pPayableView && viewingAccountId == debitAccountId -> TransferColorRole.EXPENSE
        isLoanView && viewingAccountId == debitAccountId -> TransferColorRole.EXPENSE
        isLoanView && viewingAccountId == creditAccountId -> TransferColorRole.INCOME
        isTransfer && viewingAccountId == creditAccountId -> TransferColorRole.EXPENSE
        isTransfer && viewingAccountId == debitAccountId -> TransferColorRole.INCOME
        isIncome -> TransferColorRole.INCOME
        isExpense -> TransferColorRole.EXPENSE
        else -> TransferColorRole.NEUTRAL
    }

    val routingString = if (isTransfer && viewingAccountId != null) {
        when {
            isP2pReceivableView && viewingAccountId == debitAccountId ->
                "Lent via $sourceAcc"

            isP2pReceivableView && viewingAccountId == creditAccountId ->
                "Repaid into $destAcc"

            isP2pPayableView && viewingAccountId == creditAccountId ->
                "Borrowed into $destAcc"

            isP2pPayableView && viewingAccountId == debitAccountId ->
                "Paid back via $sourceAcc"

            isLoanView && viewingAccountId == debitAccountId ->
                "Paid via $sourceAcc"

            isLoanView && viewingAccountId == creditAccountId ->
                "Disbursed into $destAcc"

            isCreditCardView && viewingAccountId == debitAccountId ->
                "Bill paid from $sourceAcc"

            viewingAccountId == creditAccountId && destSubType == AccountSubType.RECEIVABLE ->
                "Lent to $destAcc"

            viewingAccountId == debitAccountId && sourceSubType == AccountSubType.RECEIVABLE ->
                "Repaid by $sourceAcc"

            viewingAccountId == debitAccountId && sourceSubType == AccountSubType.PAYABLE ->
                "Borrowed from $sourceAcc"

            viewingAccountId == creditAccountId && destSubType == AccountSubType.PAYABLE ->
                "Paid back to $destAcc"

            viewingAccountId == debitAccountId ->
                "Received from $sourceAcc"

            viewingAccountId == creditAccountId ->
                "Transferred to $destAcc"

            else -> "$sourceAcc -> $destAcc"
        }
    } else {
        "$sourceAcc -> $destAcc"
    }

    return TransferPresentation(
        prefix = prefix,
        colorRole = colorRole,
        routingString = routingString
    )
}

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
    val routingString: String,
    val displayTitle: String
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
        val legs = transaction.legs
        val totalDebit = JournalDisplayResolver.resolveDisplayAmount(
            legs = legs,
            viewingAccountId = viewingAccountId
        )
        val badDebtInfo = JournalDisplayResolver.resolveBadDebtRecoveryInfo(legs, accountMap)
        val isP2pSplitView = JournalDisplayResolver.isP2pSplitLegView(
            legs = legs,
            accountMap = accountMap,
            viewingAccountId = viewingAccountId
        )
        var isIncome = false
        var isExpense = false
        var creditLegAccountId: Long? = null
        var debitLegAccountId: Long? = null
        var incomeAccount: AccountEntity? = null
        var expenseAccountName: String? = null
        var legNote: String? = null

        for (i in legs.indices) {
            val leg = legs[i]
            val account = accountMap[leg.accountId]
            if (leg.entryType == EntryType.DEBIT) {
                if (debitLegAccountId == null) debitLegAccountId = leg.accountId
            } else if (leg.entryType == EntryType.CREDIT) {
                if (creditLegAccountId == null) creditLegAccountId = leg.accountId
            }
            if (account != null) {
                when (account.type) {
                    AccountType.INCOME -> {
                        isIncome = true
                        if (incomeAccount == null) incomeAccount = account
                    }

                    AccountType.EXPENSE -> {
                        isExpense = true
                        if (expenseAccountName == null) expenseAccountName = account.name
                    }

                    else -> Unit
                }
            }
            if (legNote == null && leg.notes.isNotBlank()) {
                legNote = leg.notes.trim()
            }
        }

        val effectiveDebitAccountId = when {
            badDebtInfo != null -> badDebtInfo.depositAccountId ?: debitLegAccountId
            isP2pSplitView && viewingAccountId != null &&
                    JournalDisplayResolver.dominantEntryTypeForAccount(
                        legs,
                        viewingAccountId
                    ) == EntryType.DEBIT ->
                viewingAccountId

            else -> debitLegAccountId
        }
        val effectiveCreditAccountId = when {
            badDebtInfo != null -> badDebtInfo.incomeAccountId ?: creditLegAccountId
            isP2pSplitView && viewingAccountId != null &&
                    JournalDisplayResolver.dominantEntryTypeForAccount(
                        legs,
                        viewingAccountId
                    ) == EntryType.CREDIT ->
                viewingAccountId

            else -> creditLegAccountId
        }

        val isTransfer = (!isIncome && !isExpense) || isP2pSplitView
        val sourceAccount = effectiveCreditAccountId?.let { accountMap[it] }
        val destAccount = effectiveDebitAccountId?.let { accountMap[it] }
        val sourceAcc = sourceAccount?.name ?: "Source"
        val destAcc = destAccount?.name ?: "Destination"

        val hasStealthIncome =
            isIncome && !isP2pSplitView && incomeAccount != null && incomeAccount.displayPercentage < 100.0 && formatter.isStealthModeEnabled

        val presentation = if (badDebtInfo != null) {
            TransferPresentation(
                prefix = "+",
                colorRole = TransferColorRole.INCOME,
                routingString = if (badDebtInfo.depositAccountId != null) {
                    "Recovered into $destAcc"
                } else {
                    "Recovered"
                }
            )
        } else {
            resolveTransferPresentation(
                isIncome = isIncome && !isP2pSplitView,
                isExpense = isExpense && !isP2pSplitView,
                isTransfer = isTransfer,
                viewingAccountId = viewingAccountId,
                debitAccountId = effectiveDebitAccountId,
                creditAccountId = effectiveCreditAccountId,
                sourceAcc = sourceAcc,
                destAcc = destAcc,
                viewingSubType = viewingAccountId?.let { accountMap[it]?.subType },
                sourceSubType = sourceAccount?.subType,
                destSubType = destAccount?.subType
            )
        }
        val effectivePrefix = presentation.prefix
        val amountColor = when (presentation.colorRole) {
            TransferColorRole.INCOME -> finColors.income
            TransferColorRole.EXPENSE -> finColors.expense
            TransferColorRole.NEUTRAL -> finColors.walletBlue
        }
        val routingString = presentation.routingString

        val categoryName = incomeAccount?.name ?: expenseAccountName
        val journalDesc = transaction.journal.description.trim()
        val isGenericPlaceholder = journalDesc.isBlank() ||
                journalDesc.equals("Expense", ignoreCase = true) ||
                journalDesc.equals("Income", ignoreCase = true) ||
                journalDesc.equals("Transfer", ignoreCase = true) ||
                journalDesc.equals("Self Transfer", ignoreCase = true)
        val customNote = when {
            !isGenericPlaceholder -> journalDesc
            !legNote.isNullOrBlank() -> legNote
            else -> null
        }
        // Title: show custom note if entered, otherwise show Category name (e.g. "Salary" instead of "Income"), fallback to routing
        val displayTitle = customNote ?: categoryName ?: routingString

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
            routingString = routingString,
            displayTitle = displayTitle
        )
    }

    val isStealthMasked = cardData.hasStealthIncome && formatter.mode != PrivacyScalerMode.MASKED
    val effectiveAmount = if (isStealthMasked) {
        cardData.totalDebit * (cardData.incomeAccount!!.displayPercentage / 100.0)
    } else {
        cardData.totalDebit
    }
    val displayPrefix = if (isStealthMasked) "~" else cardData.effectivePrefix

    val amountText = remember(displayPrefix, effectiveAmount, formatter) {
        "$displayPrefix${formatter.formatOverview(effectiveAmount)}"
    }
    val supportingAmountText = remember(runningBalance, formatter) {
        runningBalance?.let { "Bal: ${formatter.formatExact(it)}" }
    }

    val timeOrDate = remember(transaction.journal.timestamp, dateFormat, showDate) {
        if (showDate) {
            DateUtils.formatDate(transaction.journal.timestamp, dateFormat)
        } else {
            DateUtils.formatDate(transaction.journal.timestamp, "hh:mm a")
        }
    }

    val subtitleString = remember(
        cardData.routingString,
        cardData.displayTitle,
        cardData.sourceAcc,
        cardData.destAcc,
        cardData.isIncome,
        cardData.isExpense,
        viewingAccountId,
        timeOrDate,
        transaction.journal.sourceType
    ) {
        val parts = ArrayList<String>(3)
        parts.add(timeOrDate)
        val cleanRouting = when {
            cardData.routingString.isBlank() -> ""
            cardData.displayTitle.contains(cardData.routingString, ignoreCase = true) -> ""
            (cardData.isExpense || cardData.isIncome) &&
                    cardData.displayTitle.contains(" · ") -> {
                val accountOnly = if (cardData.isExpense) cardData.sourceAcc else cardData.destAcc
                if (cardData.displayTitle.contains(
                        accountOnly,
                        ignoreCase = true
                    )
                ) "" else accountOnly
            }

            else -> cardData.routingString
        }
        if (cleanRouting.isNotBlank()) {
            parts.add(cleanRouting)
        }
        if (transaction.journal.sourceType == SourceType.STATEMENT_IMPORT) {
            parts.add("Imported")
        }
        parts.joinToString(" • ")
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
        title = cardData.displayTitle,
        subtitle = subtitleString,
        amountText = amountText,
        amountColor = if (transaction.journal.isVoided) MaterialTheme.colorScheme.onSurfaceVariant else cardData.amountColor,
        supportingAmountText = supportingAmountText,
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
                    val hasRail = !transaction.journal.paymentRail.isNullOrBlank()
                    val hasRef = transaction.journal.referenceNo.isNotBlank()
                    if (hasRail || hasRef) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (hasRail) {
                                Surface(
                                    shape = RoundedCornerShape(4.dp),
                                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f)
                                ) {
                                    Text(
                                        text = transaction.journal.paymentRail,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.padding(
                                            horizontal = 5.dp,
                                            vertical = 1.dp
                                        )
                                    )
                                }
                            }
                            if (hasRef) {
                                Text(
                                    text = "Ref: ${transaction.journal.referenceNo.removePrefix("REF-")}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                            }
                        }
                    }
                    val semanticLegLabels =
                        setOf("EMI Principal", "EMI Interest", "Capitalized Asset Cost")
                    val firstUserNote = transaction.legs
                        .map { it.notes.trim() }
                        .firstOrNull { it.isNotEmpty() && it !in semanticLegLabels }
                    if (!firstUserNote.isNullOrBlank() &&
                        !firstUserNote.equals(
                            transaction.journal.description.trim(),
                            ignoreCase = true
                        )
                    ) {
                        Text(
                            text = "Notes: $firstUserNote",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    val bankNarr = transaction.journal.bankNarration?.trim()
                    if (!bankNarr.isNullOrBlank() &&
                        !bankNarr.equals(transaction.journal.description.trim(), ignoreCase = true)
                    ) {
                        Text(
                            text = "Bank: $bankNarr",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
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
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "$accName ($legRole)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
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
