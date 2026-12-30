package com.fidluc.moneymanager.database

import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.JournalEntryEntity
import com.fidluc.moneymanager.data.database.entity.LedgerEntryEntity
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.EntryType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Tests for AccountDao covering hierarchical category trees (parent_id),
 * native SQLite balance aggregations for all 5 account types, contra self-transfers,
 * and real-time offline net worth calculations.
 */
class AccountDaoTest : BaseDatabaseTest() {

    @Test
    fun categoryAndSubcategoryHierarchy_queriesCorrectlyByParentId() = runTest {
        // Parent Category: Food & Dining
        val parentFoodId = accountDao.insertAccount(
            AccountEntity(
                name = "Food & Dining",
                type = AccountType.EXPENSE,
                subType = AccountSubType.EXPENSE_CATEGORY
            )
        )

        // Subcategories
        val groceriesId = accountDao.insertAccount(
            AccountEntity(
                name = "Groceries",
                type = AccountType.EXPENSE,
                subType = AccountSubType.EXPENSE_CATEGORY,
                parentId = parentFoodId
            )
        )
        val restaurantsId = accountDao.insertAccount(
            AccountEntity(
                name = "Restaurants",
                type = AccountType.EXPENSE,
                subType = AccountSubType.EXPENSE_CATEGORY,
                parentId = parentFoodId
            )
        )

        val subAccounts = accountDao.observeSubAccounts(parentFoodId).first()
        assertEquals(2, subAccounts.size)
        assertTrue(subAccounts.any { it.id == groceriesId })
        assertTrue(subAccounts.any { it.id == restaurantsId })
    }

    @Test
    fun fiveAccountTypes_respectCorrectDebitAndCreditBalanceSigns() = runTest {
        val assetId = accountDao.insertAccount(
            AccountEntity(
                name = "Bank",
                type = AccountType.ASSET,
                subType = AccountSubType.BANK
            )
        )
        val liabilityId = accountDao.insertAccount(
            AccountEntity(
                name = "Credit Card",
                type = AccountType.LIABILITY,
                subType = AccountSubType.CREDIT_CARD
            )
        )
        val equityId = accountDao.insertAccount(
            AccountEntity(
                name = "Capital",
                type = AccountType.EQUITY,
                subType = AccountSubType.CAPITAL
            )
        )
        val incomeId = accountDao.insertAccount(
            AccountEntity(
                name = "Salary",
                type = AccountType.INCOME,
                subType = AccountSubType.INCOME_CATEGORY
            )
        )
        val expenseId = accountDao.insertAccount(
            AccountEntity(
                name = "Rent",
                type = AccountType.EXPENSE,
                subType = AccountSubType.EXPENSE_CATEGORY
            )
        )

        // 1. Initial funding: Debit Asset 50,000, Credit Equity 50,000
        ledgerDao.insertBalancedTransaction(
            JournalEntryEntity(timestamp = 1000L, description = "Owner Capital"),
            listOf(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = assetId,
                    amount = 50000.0,
                    entryType = EntryType.DEBIT
                ),
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = equityId,
                    amount = 50000.0,
                    entryType = EntryType.CREDIT
                )
            )
        )

        // 2. Salary Income: Debit Asset 30,000, Credit Income 30,000
        ledgerDao.insertBalancedTransaction(
            JournalEntryEntity(timestamp = 2000L, description = "Salary"),
            listOf(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = assetId,
                    amount = 30000.0,
                    entryType = EntryType.DEBIT
                ),
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = incomeId,
                    amount = 30000.0,
                    entryType = EntryType.CREDIT
                )
            )
        )

        // 3. Rent Expense: Debit Expense 15,000, Credit Asset 15,000
        ledgerDao.insertBalancedTransaction(
            JournalEntryEntity(timestamp = 3000L, description = "Rent"),
            listOf(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = expenseId,
                    amount = 15000.0,
                    entryType = EntryType.DEBIT
                ),
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = assetId,
                    amount = 15000.0,
                    entryType = EntryType.CREDIT
                )
            )
        )

        // 4. Credit Card Borrowing: Debit Expense 5,000, Credit Liability 5,000
        ledgerDao.insertBalancedTransaction(
            JournalEntryEntity(timestamp = 4000L, description = "Card purchase"),
            listOf(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = expenseId,
                    amount = 5000.0,
                    entryType = EntryType.DEBIT
                ),
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = liabilityId,
                    amount = 5000.0,
                    entryType = EntryType.CREDIT
                )
            )
        )

        // Verify native SQL balances
        val assetBal = accountDao.observeAccountBalanceById(assetId).first()
        val liabilityBal = accountDao.observeAccountBalanceById(liabilityId).first()
        val equityBal = accountDao.observeAccountBalanceById(equityId).first()
        val incomeBal = accountDao.observeAccountBalanceById(incomeId).first()
        val expenseBal = accountDao.observeAccountBalanceById(expenseId).first()

        assertEquals(65000.0, assetBal!!.currentBalance, 0.001) // 50k + 30k - 15k
        assertEquals(5000.0, liabilityBal!!.currentBalance, 0.001) // 5k credit liability
        assertEquals(50000.0, equityBal!!.currentBalance, 0.001)
        assertEquals(30000.0, incomeBal!!.currentBalance, 0.001)
        assertEquals(20000.0, expenseBal!!.currentBalance, 0.001) // 15k + 5k

        // Net Worth = Assets (65,000) - Liabilities (5,000) = 60,000
        val netWorth = accountDao.observeNetWorth().first()
        assertEquals(60000.0, netWorth, 0.001)
    }

    @Test
    fun contraEntries_selfTransfersLeaveNetWorthUnchanged() = runTest {
        val hdfcBank = accountDao.insertAccount(
            AccountEntity(
                name = "HDFC Bank",
                type = AccountType.ASSET,
                subType = AccountSubType.BANK
            )
        )
        val sbiBank = accountDao.insertAccount(
            AccountEntity(
                name = "SBI Bank",
                type = AccountType.ASSET,
                subType = AccountSubType.BANK
            )
        )
        val cashWallet = accountDao.insertAccount(
            AccountEntity(
                name = "Cash Wallet",
                type = AccountType.ASSET,
                subType = AccountSubType.CASH
            )
        )
        val equity = accountDao.insertAccount(
            AccountEntity(
                name = "Opening Equity",
                type = AccountType.EQUITY,
                subType = AccountSubType.CAPITAL
            )
        )

        // Initial funding of HDFC: ₹50,000
        ledgerDao.insertBalancedTransaction(
            JournalEntryEntity(timestamp = 1000L, description = "Initial Deposit"),
            listOf(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = hdfcBank,
                    amount = 50000.0,
                    entryType = EntryType.DEBIT
                ),
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = equity,
                    amount = 50000.0,
                    entryType = EntryType.CREDIT
                )
            )
        )

        val initialNetWorth = accountDao.observeNetWorth().first()
        assertEquals(50000.0, initialNetWorth, 0.001)

        // Contra Transfer 1: Bank-to-Bank (HDFC -> SBI ₹20,000)
        ledgerDao.insertBalancedTransaction(
            JournalEntryEntity(timestamp = 2000L, description = "Self Transfer to SBI"),
            listOf(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = sbiBank,
                    amount = 20000.0,
                    entryType = EntryType.DEBIT
                ),
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = hdfcBank,
                    amount = 20000.0,
                    entryType = EntryType.CREDIT
                )
            )
        )

        // Contra Transfer 2: ATM Cash Withdrawal (SBI -> Cash Wallet ₹5,000)
        ledgerDao.insertBalancedTransaction(
            JournalEntryEntity(timestamp = 3000L, description = "ATM Cash Withdrawal"),
            listOf(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = cashWallet,
                    amount = 5000.0,
                    entryType = EntryType.DEBIT
                ),
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = sbiBank,
                    amount = 5000.0,
                    entryType = EntryType.CREDIT
                )
            )
        )

        // Verify individual balances
        val hdfcBal = accountDao.observeAccountBalanceById(hdfcBank).first()
        val sbiBal = accountDao.observeAccountBalanceById(sbiBank).first()
        val cashBal = accountDao.observeAccountBalanceById(cashWallet).first()

        assertEquals(30000.0, hdfcBal!!.currentBalance, 0.001)
        assertEquals(15000.0, sbiBal!!.currentBalance, 0.001)
        assertEquals(5000.0, cashBal!!.currentBalance, 0.001)

        // Net Worth must remain exactly ₹50,000 with zero variance
        val finalNetWorth = accountDao.observeNetWorth().first()
        assertEquals(initialNetWorth, finalNetWorth, 0.001)
    }

    @Test
    fun observeNetWorthCreditCardUtilization_excludesCardsOutsideNetWorth_whileUnfilteredIncludesAll() =
        runTest {
            accountDao.insertAccount(
                AccountEntity(
                    name = "Included Card",
                    type = AccountType.LIABILITY,
                    subType = AccountSubType.CREDIT_CARD,
                    creditLimit = 50000.0,
                    includeInNetWorth = true
                )
            )
            accountDao.insertAccount(
                AccountEntity(
                    name = "Excluded Card",
                    type = AccountType.LIABILITY,
                    subType = AccountSubType.CREDIT_CARD,
                    creditLimit = 80000.0,
                    includeInNetWorth = false
                )
            )

            val allCards = accountDao.observeCreditCardUtilization().first()
            assertEquals(2, allCards.size)

            val netWorthCards = accountDao.observeNetWorthCreditCardUtilization().first()
            assertEquals(1, netWorthCards.size)
            assertEquals("Included Card", netWorthCards[0].accountName)
        }
}
