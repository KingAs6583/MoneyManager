package com.fidluc.moneymanager.core.ui.components

import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.LedgerEntryEntity
import com.fidluc.moneymanager.data.database.entity.LedgerPostingTags
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.EntryType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class JournalDisplayResolverTest {

    private val bank = AccountEntity(
        id = 1L, name = "HDFC Bank", type = AccountType.ASSET, subType = AccountSubType.BANK
    )
    private val food = AccountEntity(
        id = 2L,
        name = "Food",
        type = AccountType.EXPENSE,
        subType = AccountSubType.EXPENSE_CATEGORY
    )
    private val friendA = AccountEntity(
        id = 3L, name = "Alice", type = AccountType.ASSET, subType = AccountSubType.RECEIVABLE
    )
    private val friendB = AccountEntity(
        id = 4L, name = "Bob", type = AccountType.ASSET, subType = AccountSubType.RECEIVABLE
    )
    private val recoveryIncome = AccountEntity(
        id = 5L,
        name = "Bad Debt Recovery",
        type = AccountType.INCOME,
        subType = AccountSubType.INCOME_CATEGORY
    )
    private val accountMap =
        listOf(bank, food, friendA, friendB, recoveryIncome).associateBy { it.id }

    @Test
    fun `bad debt recovery 4-leg tagged journal resolves to 500 not 1000`() {
        val legs = listOf(
            LedgerEntryEntity(
                journalId = 1,
                accountId = friendA.id,
                amount = 500.0,
                entryType = EntryType.DEBIT,
                postingTag = LedgerPostingTags.BAD_DEBT_RECOVERY_REINSTATEMENT
            ),
            LedgerEntryEntity(
                journalId = 1,
                accountId = recoveryIncome.id,
                amount = 500.0,
                entryType = EntryType.CREDIT,
                postingTag = LedgerPostingTags.BAD_DEBT_RECOVERY
            ),
            LedgerEntryEntity(
                journalId = 1,
                accountId = bank.id,
                amount = 500.0,
                entryType = EntryType.DEBIT
            ),
            LedgerEntryEntity(
                journalId = 1,
                accountId = friendA.id,
                amount = 500.0,
                entryType = EntryType.CREDIT,
                postingTag = LedgerPostingTags.BAD_DEBT_RECOVERY_REINSTATEMENT
            )
        )

        assertEquals(
            500.0,
            JournalDisplayResolver.resolveDisplayAmount(legs, viewingAccountId = null),
            0.001
        )
        assertEquals(
            500.0,
            JournalDisplayResolver.resolveDisplayAmount(legs, viewingAccountId = friendA.id),
            0.001
        )

        val info = JournalDisplayResolver.resolveBadDebtRecoveryInfo(legs, accountMap)
        assertNotNull(info)
        assertEquals(recoveryIncome.id, info?.incomeAccountId)
        assertEquals(bank.id, info?.depositAccountId)
    }

    @Test
    fun `legacy bad debt recovery without reinstatement tag still resolves to 500 and bank`() {
        val legs = listOf(
            LedgerEntryEntity(
                journalId = 2,
                accountId = friendA.id,
                amount = 500.0,
                entryType = EntryType.DEBIT
            ),
            LedgerEntryEntity(
                journalId = 2,
                accountId = recoveryIncome.id,
                amount = 500.0,
                entryType = EntryType.CREDIT,
                postingTag = LedgerPostingTags.BAD_DEBT_RECOVERY
            ),
            LedgerEntryEntity(
                journalId = 2,
                accountId = bank.id,
                amount = 500.0,
                entryType = EntryType.DEBIT
            ),
            LedgerEntryEntity(
                journalId = 2,
                accountId = friendA.id,
                amount = 500.0,
                entryType = EntryType.CREDIT
            )
        )

        assertEquals(500.0, JournalDisplayResolver.resolveDisplayAmount(legs), 0.001)
        val info = JournalDisplayResolver.resolveBadDebtRecoveryInfo(legs, accountMap)
        assertEquals(bank.id, info?.depositAccountId)
    }

    @Test
    fun `split expense returns friend share when viewed from receivable account and full total globally`() {
        val legs = listOf(
            LedgerEntryEntity(
                journalId = 3,
                accountId = food.id,
                amount = 400.0,
                entryType = EntryType.DEBIT
            ),
            LedgerEntryEntity(
                journalId = 3,
                accountId = friendA.id,
                amount = 400.0,
                entryType = EntryType.DEBIT
            ),
            LedgerEntryEntity(
                journalId = 3,
                accountId = friendB.id,
                amount = 400.0,
                entryType = EntryType.DEBIT
            ),
            LedgerEntryEntity(
                journalId = 3,
                accountId = bank.id,
                amount = 1200.0,
                entryType = EntryType.CREDIT
            )
        )

        assertEquals(
            400.0,
            JournalDisplayResolver.resolveDisplayAmount(legs, viewingAccountId = friendA.id),
            0.001
        )
        assertEquals(
            1200.0,
            JournalDisplayResolver.resolveDisplayAmount(legs, viewingAccountId = null),
            0.001
        )
        assertTrue(JournalDisplayResolver.isP2pSplitLegView(legs, accountMap, friendA.id))
        assertFalse(JournalDisplayResolver.isP2pSplitLegView(legs, accountMap, bank.id))
        assertEquals(
            EntryType.DEBIT,
            JournalDisplayResolver.dominantEntryTypeForAccount(legs, friendA.id)
        )
    }

    @Test
    fun `standard 2-leg expense returns debit sum`() {
        val legs = listOf(
            LedgerEntryEntity(
                journalId = 4,
                accountId = food.id,
                amount = 250.0,
                entryType = EntryType.DEBIT
            ),
            LedgerEntryEntity(
                journalId = 4,
                accountId = bank.id,
                amount = 250.0,
                entryType = EntryType.CREDIT
            )
        )

        assertEquals(
            250.0,
            JournalDisplayResolver.resolveDisplayAmount(legs, viewingAccountId = bank.id),
            0.001
        )
        assertEquals(
            250.0,
            JournalDisplayResolver.resolveDisplayAmount(legs, viewingAccountId = null),
            0.001
        )
        assertFalse(JournalDisplayResolver.isP2pSplitLegView(legs, accountMap, bank.id))
    }

    @Test
    fun `contact receivable containing TDS stays P2P split view while exact TDS account is excluded`() {
        val tdsConsulting = AccountEntity(
            id = 50L,
            name = "Lent: TDS Consulting",
            type = AccountType.ASSET,
            subType = AccountSubType.RECEIVABLE
        )
        val tdsTax = AccountEntity(
            id = 51L,
            name = "TDS Receivable",
            type = AccountType.ASSET,
            subType = AccountSubType.RECEIVABLE
        )
        val map = accountMap + (tdsConsulting.id to tdsConsulting) + (tdsTax.id to tdsTax)
        val legs = listOf(
            LedgerEntryEntity(
                journalId = 9,
                accountId = food.id,
                amount = 400.0,
                entryType = EntryType.DEBIT
            ),
            LedgerEntryEntity(
                journalId = 9,
                accountId = tdsConsulting.id,
                amount = 800.0,
                entryType = EntryType.DEBIT
            ),
            LedgerEntryEntity(
                journalId = 9,
                accountId = bank.id,
                amount = 1200.0,
                entryType = EntryType.CREDIT
            )
        )

        assertTrue(JournalDisplayResolver.isP2pSplitLegView(legs, map, tdsConsulting.id))
        assertFalse(JournalDisplayResolver.isP2pSplitLegView(legs, map, tdsTax.id))
    }
}
