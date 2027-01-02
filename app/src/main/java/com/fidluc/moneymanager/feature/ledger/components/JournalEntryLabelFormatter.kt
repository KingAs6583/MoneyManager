package com.fidluc.moneymanager.feature.ledger.components

import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.EntryType

/**
 * Pure, allocation-free formatter translating accounting Debit/Credit legs into
 * plain-English (+/-) verbs tailored to each account class and subtype.
 *
 * All returned strings stay strictly ASCII/Latin-1 (no emojis) for compact ART storage.
 */
object JournalEntryLabelFormatter {

    fun chipLabel(
        accountType: AccountType?,
        accountSubType: AccountSubType?,
        entryType: EntryType,
        usePlainLabels: Boolean
    ): String {
        if (!usePlainLabels) {
            return if (entryType == EntryType.DEBIT) "Dr" else "Cr"
        }
        if (accountType == null) {
            return if (entryType == EntryType.DEBIT) "In / +" else "Out / -"
        }
        return when (accountType) {
            AccountType.ASSET -> when (accountSubType) {
                AccountSubType.PHYSICAL_ASSET ->
                    if (entryType == EntryType.DEBIT) "Bought (+)" else "Sold (-)"

                AccountSubType.RECEIVABLE ->
                    if (entryType == EntryType.DEBIT) "Lent Out (+)" else "Got Back (-)"

                else ->
                    if (entryType == EntryType.DEBIT) "Money In (+)" else "Money Out (-)"
            }

            AccountType.LIABILITY ->
                if (entryType == EntryType.DEBIT) "Repaid (-)" else "Borrowed (+)"

            AccountType.EXPENSE ->
                if (entryType == EntryType.DEBIT) "Spent (+)" else "Refund (-)"

            AccountType.INCOME ->
                if (entryType == EntryType.DEBIT) "Reversal (-)" else "Earned (+)"

            AccountType.EQUITY ->
                if (entryType == EntryType.DEBIT) "Reduced (-)" else "Added (+)"
        }
    }

    fun addLegLabel(suggestedNextEntryType: EntryType, usePlainLabels: Boolean): String =
        if (!usePlainLabels) {
            if (suggestedNextEntryType == EntryType.DEBIT) "Debit" else "Credit"
        } else {
            if (suggestedNextEntryType == EntryType.DEBIT) "In (+)" else "Out (-)"
        }

    fun totalPrefix(entryType: EntryType, usePlainLabels: Boolean): String =
        if (!usePlainLabels) {
            if (entryType == EntryType.DEBIT) "Dr" else "Cr"
        } else {
            if (entryType == EntryType.DEBIT) "Total In (+)" else "Total Out (-)"
        }
}
