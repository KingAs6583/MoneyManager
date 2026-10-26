package com.fidluc.moneymanager.core.ui.util

import androidx.compose.ui.graphics.Color
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.EntryType
import com.fidluc.moneymanager.ui.theme.FinancialColorScheme

/**
 * Encapsulates user-friendly accounting badges tailored to the specific account context.
 * E.g., translates abstract DEBIT / CREDIT into "Inflow", "Outflow", "Borrowed", "Repaid",
 * while preserving the technical double-entry acronym [DR / CR] for audit fidelity.
 */
data class TransactionLegBadge(
    val userLabel: String,
    val technicalCode: String,
    val color: Color
) {
    val displayLabel: String
        get() = "$userLabel [$technicalCode]"
}

/**
 * Resolves user-friendly transaction badges based on AccountType and EntryType.
 */
fun getTransactionLegBadge(
    accountType: AccountType?,
    entryType: EntryType,
    colors: FinancialColorScheme
): TransactionLegBadge {
    return when (accountType) {
        AccountType.ASSET -> {
            if (entryType == EntryType.DEBIT) {
                TransactionLegBadge(userLabel = "Inflow", technicalCode = "DR", color = colors.income)
            } else {
                TransactionLegBadge(userLabel = "Outflow", technicalCode = "CR", color = colors.expense)
            }
        }
        AccountType.LIABILITY -> {
            if (entryType == EntryType.CREDIT) {
                // Credit to liability increases loan/debt balance (borrowed)
                TransactionLegBadge(userLabel = "Borrowed", technicalCode = "CR", color = colors.liability)
            } else {
                // Debit to liability decreases debt balance (repaid)
                TransactionLegBadge(userLabel = "Repaid", technicalCode = "DR", color = colors.income)
            }
        }
        AccountType.EXPENSE -> {
            TransactionLegBadge(
                userLabel = "Spent",
                technicalCode = if (entryType == EntryType.DEBIT) "DR" else "CR",
                color = colors.expense
            )
        }
        AccountType.INCOME -> {
            TransactionLegBadge(
                userLabel = "Earned",
                technicalCode = if (entryType == EntryType.CREDIT) "CR" else "DR",
                color = colors.income
            )
        }
        AccountType.EQUITY -> {
            if (entryType == EntryType.CREDIT) {
                TransactionLegBadge(userLabel = "Capital", technicalCode = "CR", color = colors.walletBlue)
            } else {
                TransactionLegBadge(userLabel = "Drawings", technicalCode = "DR", color = colors.expense)
            }
        }
        null -> {
            if (entryType == EntryType.DEBIT) {
                TransactionLegBadge(userLabel = "Debit", technicalCode = "DR", color = colors.income)
            } else {
                TransactionLegBadge(userLabel = "Credit", technicalCode = "CR", color = colors.transfer)
            }
        }
    }
}
