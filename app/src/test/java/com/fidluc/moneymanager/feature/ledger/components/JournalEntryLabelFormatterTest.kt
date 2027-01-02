package com.fidluc.moneymanager.feature.ledger.components

import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.EntryType
import org.junit.Assert.assertEquals
import org.junit.Test

class JournalEntryLabelFormatterTest {

    @Test
    fun journalEntryLabelFormatter_mapsAllAccountTypesForPlainAndAccountingModes() {
        // Accounting mode (Dr/Cr)
        assertEquals(
            "Dr",
            JournalEntryLabelFormatter.chipLabel(
                AccountType.ASSET,
                AccountSubType.BANK,
                EntryType.DEBIT,
                false
            )
        )
        assertEquals(
            "Cr",
            JournalEntryLabelFormatter.chipLabel(
                AccountType.ASSET,
                AccountSubType.BANK,
                EntryType.CREDIT,
                false
            )
        )
        assertEquals(
            "Dr",
            JournalEntryLabelFormatter.chipLabel(
                AccountType.EXPENSE,
                AccountSubType.EXPENSE_CATEGORY,
                EntryType.DEBIT,
                false
            )
        )
        assertEquals(
            "Cr",
            JournalEntryLabelFormatter.chipLabel(null, null, EntryType.CREDIT, false)
        )

        // Plain-English (+/-) mode
        assertEquals(
            "Money In (+)",
            JournalEntryLabelFormatter.chipLabel(
                AccountType.ASSET,
                AccountSubType.BANK,
                EntryType.DEBIT,
                true
            )
        )
        assertEquals(
            "Money Out (-)",
            JournalEntryLabelFormatter.chipLabel(
                AccountType.ASSET,
                AccountSubType.CASH,
                EntryType.CREDIT,
                true
            )
        )
        assertEquals(
            "Bought (+)",
            JournalEntryLabelFormatter.chipLabel(
                AccountType.ASSET,
                AccountSubType.PHYSICAL_ASSET,
                EntryType.DEBIT,
                true
            )
        )
        assertEquals(
            "Sold (-)",
            JournalEntryLabelFormatter.chipLabel(
                AccountType.ASSET,
                AccountSubType.PHYSICAL_ASSET,
                EntryType.CREDIT,
                true
            )
        )
        assertEquals(
            "Lent Out (+)",
            JournalEntryLabelFormatter.chipLabel(
                AccountType.ASSET,
                AccountSubType.RECEIVABLE,
                EntryType.DEBIT,
                true
            )
        )
        assertEquals(
            "Got Back (-)",
            JournalEntryLabelFormatter.chipLabel(
                AccountType.ASSET,
                AccountSubType.RECEIVABLE,
                EntryType.CREDIT,
                true
            )
        )
        assertEquals(
            "Repaid (-)",
            JournalEntryLabelFormatter.chipLabel(
                AccountType.LIABILITY,
                AccountSubType.LOAN,
                EntryType.DEBIT,
                true
            )
        )
        assertEquals(
            "Borrowed (+)",
            JournalEntryLabelFormatter.chipLabel(
                AccountType.LIABILITY,
                AccountSubType.PAYABLE,
                EntryType.CREDIT,
                true
            )
        )
        assertEquals(
            "Spent (+)",
            JournalEntryLabelFormatter.chipLabel(
                AccountType.EXPENSE,
                AccountSubType.EXPENSE_CATEGORY,
                EntryType.DEBIT,
                true
            )
        )
        assertEquals(
            "Refund (-)",
            JournalEntryLabelFormatter.chipLabel(
                AccountType.EXPENSE,
                AccountSubType.EXPENSE_CATEGORY,
                EntryType.CREDIT,
                true
            )
        )
        assertEquals(
            "Reversal (-)",
            JournalEntryLabelFormatter.chipLabel(
                AccountType.INCOME,
                AccountSubType.INCOME_CATEGORY,
                EntryType.DEBIT,
                true
            )
        )
        assertEquals(
            "Earned (+)",
            JournalEntryLabelFormatter.chipLabel(
                AccountType.INCOME,
                AccountSubType.INCOME_CATEGORY,
                EntryType.CREDIT,
                true
            )
        )
        assertEquals(
            "Reduced (-)",
            JournalEntryLabelFormatter.chipLabel(
                AccountType.EQUITY,
                AccountSubType.CAPITAL,
                EntryType.DEBIT,
                true
            )
        )
        assertEquals(
            "Added (+)",
            JournalEntryLabelFormatter.chipLabel(
                AccountType.EQUITY,
                AccountSubType.CAPITAL,
                EntryType.CREDIT,
                true
            )
        )
        assertEquals(
            "In / +",
            JournalEntryLabelFormatter.chipLabel(null, null, EntryType.DEBIT, true)
        )
        assertEquals(
            "Out / -",
            JournalEntryLabelFormatter.chipLabel(null, null, EntryType.CREDIT, true)
        )

        // Add-leg and totals helpers
        assertEquals("In (+)", JournalEntryLabelFormatter.addLegLabel(EntryType.DEBIT, true))
        assertEquals("Out (-)", JournalEntryLabelFormatter.addLegLabel(EntryType.CREDIT, true))
        assertEquals("Debit", JournalEntryLabelFormatter.addLegLabel(EntryType.DEBIT, false))
        assertEquals("Credit", JournalEntryLabelFormatter.addLegLabel(EntryType.CREDIT, false))
        assertEquals("Total In (+)", JournalEntryLabelFormatter.totalPrefix(EntryType.DEBIT, true))
        assertEquals(
            "Total Out (-)",
            JournalEntryLabelFormatter.totalPrefix(EntryType.CREDIT, true)
        )
        assertEquals("Dr", JournalEntryLabelFormatter.totalPrefix(EntryType.DEBIT, false))
        assertEquals("Cr", JournalEntryLabelFormatter.totalPrefix(EntryType.CREDIT, false))
    }
}
