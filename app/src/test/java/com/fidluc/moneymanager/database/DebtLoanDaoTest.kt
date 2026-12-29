package com.fidluc.moneymanager.database

import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.DebtLoanEntity
import com.fidluc.moneymanager.data.database.entity.JournalEntryEntity
import com.fidluc.moneymanager.data.database.entity.LedgerEntryEntity
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.DebtStatus
import com.fidluc.moneymanager.data.database.model.DebtType
import com.fidluc.moneymanager.data.database.model.EntryType
import com.fidluc.moneymanager.data.database.model.InterestCalculationType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Tests for DebtLoanDao covering friend loans, dedicated counterparty sub-accounts,
 * partial repayments, native ledger settlements, and status updates.
 */
class DebtLoanDaoTest : BaseDatabaseTest() {

    @Test
    fun friendLendingAndPartialRepayment_tracksOutstandingBalanceAccurately() = runTest {
        val bankAccountId = accountDao.insertAccount(
            AccountEntity(
                name = "Bank",
                type = AccountType.ASSET,
                subType = AccountSubType.BANK
            )
        )
        val equityId = accountDao.insertAccount(
            AccountEntity(
                name = "Capital",
                type = AccountType.EQUITY,
                subType = AccountSubType.CAPITAL
            )
        )

        // Initial Bank Funding ₹20,000
        ledgerDao.insertBalancedTransaction(
            JournalEntryEntity(timestamp = 1000L, description = "Funding"),
            listOf(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = bankAccountId,
                    amount = 20000.0,
                    entryType = EntryType.DEBIT
                ),
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = equityId,
                    amount = 20000.0,
                    entryType = EntryType.CREDIT
                )
            )
        )

        // 1. Dedicated Sub-Account for friend Rahul under ACCOUNTS_RECEIVABLE per grill-me decision
        val rahulAccountId = accountDao.insertAccount(
            AccountEntity(
                name = "Lent: Rahul",
                type = AccountType.ASSET,
                subType = AccountSubType.RECEIVABLE
            )
        )

        val debtId = debtLoanDao.insertDebtLoan(
            DebtLoanEntity(
                accountId = rahulAccountId,
                counterpartyName = "Rahul",
                debtType = DebtType.LENT_TO_OTHER,
                principalAmount = 5000.0,
                startDate = 2000L
            )
        )
        assertTrue(debtId > 0)

        // Lend ₹5,000 to Rahul: Debit Receivable: Rahul ₹5,000, Credit Bank ₹5,000
        ledgerDao.insertBalancedTransaction(
            JournalEntryEntity(timestamp = 2000L, description = "Loan to Rahul"),
            listOf(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = rahulAccountId,
                    amount = 5000.0,
                    entryType = EntryType.DEBIT
                ),
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = bankAccountId,
                    amount = 5000.0,
                    entryType = EntryType.CREDIT
                )
            )
        )

        var outstanding = debtLoanDao.observeOutstandingBalance(rahulAccountId).first()
        assertEquals(5000.0, outstanding, 0.001)

        var bankBal = accountDao.observeAccountBalanceById(bankAccountId).first()
        assertEquals(15000.0, bankBal!!.currentBalance, 0.001)

        // 2. Rahul partially repays ₹2,000: Debit Bank ₹2,000, Credit Receivable: Rahul ₹2,000
        ledgerDao.insertBalancedTransaction(
            JournalEntryEntity(timestamp = 3000L, description = "Partial repayment from Rahul"),
            listOf(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = bankAccountId,
                    amount = 2000.0,
                    entryType = EntryType.DEBIT
                ),
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = rahulAccountId,
                    amount = 2000.0,
                    entryType = EntryType.CREDIT
                )
            )
        )

        outstanding = debtLoanDao.observeOutstandingBalance(rahulAccountId).first()
        assertEquals(3000.0, outstanding, 0.001)

        bankBal = accountDao.observeAccountBalanceById(bankAccountId).first()
        assertEquals(17000.0, bankBal!!.currentBalance, 0.001)

        // 3. Rahul settles remaining ₹3,000
        ledgerDao.insertBalancedTransaction(
            JournalEntryEntity(timestamp = 4000L, description = "Final settlement from Rahul"),
            listOf(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = bankAccountId,
                    amount = 3000.0,
                    entryType = EntryType.DEBIT
                ),
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = rahulAccountId,
                    amount = 3000.0,
                    entryType = EntryType.CREDIT
                )
            )
        )

        outstanding = debtLoanDao.observeOutstandingBalance(rahulAccountId).first()
        assertEquals(0.0, outstanding, 0.001)

        debtLoanDao.updateDebtStatus(debtId, DebtStatus.SETTLED)
        val settledDebt = debtLoanDao.getDebtLoanById(debtId)
        assertNotNull(settledDebt)
        assertEquals(DebtStatus.SETTLED, settledDebt!!.status)
    }

    @Test
    fun unrecoveredBadDebtWriteOff_recognizesLegacyUntaggedLegsAfterCategoryRename() = runTest {
        val bankId = accountDao.insertAccount(
            AccountEntity(
                name = "Bank",
                type = AccountType.ASSET,
                subType = AccountSubType.BANK
            )
        )
        val rahulAccountId = accountDao.insertAccount(
            AccountEntity(
                name = "Lent: Rahul",
                type = AccountType.ASSET,
                subType = AccountSubType.RECEIVABLE
            )
        )
        val writeOffCatId = accountDao.insertAccount(
            AccountEntity(
                name = "Written Off Debts", // renamed from "Bad Debt / Write-Off"
                type = AccountType.EXPENSE,
                subType = AccountSubType.EXPENSE_CATEGORY
            )
        )
        val recoveryCatId = accountDao.insertAccount(
            AccountEntity(
                name = "Old Debt Recovered", // renamed from "Bad Debt Recovery"
                type = AccountType.INCOME,
                subType = AccountSubType.INCOME_CATEGORY
            )
        )
        val unrelatedExpenseId = accountDao.insertAccount(
            AccountEntity(
                name = "Misc Expense",
                type = AccountType.EXPENSE,
                subType = AccountSubType.EXPENSE_CATEGORY
            )
        )

        // Legacy untagged write-off journal (recognized via description prefix after rename)
        ledgerDao.insertBalancedTransaction(
            JournalEntryEntity(timestamp = 1_000L, description = "Bad Debt Write-Off: Rahul"),
            listOf(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = writeOffCatId,
                    amount = 2000.0,
                    entryType = EntryType.DEBIT,
                    postingTag = null
                ),
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = rahulAccountId,
                    amount = 2000.0,
                    entryType = EntryType.CREDIT,
                    postingTag = null
                )
            )
        )
        // Unrelated untagged expense leg mentioning Rahul (must be ignored)
        ledgerDao.insertBalancedTransaction(
            JournalEntryEntity(timestamp = 1_500L, description = "Gift to Rahul"),
            listOf(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = unrelatedExpenseId,
                    amount = 500.0,
                    entryType = EntryType.DEBIT,
                    postingTag = null
                ),
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = rahulAccountId,
                    amount = 500.0,
                    entryType = EntryType.CREDIT,
                    postingTag = null
                )
            )
        )
        // Legacy untagged partial recovery journal (matches PersonalDebtLedgerDelegate 4-leg pattern)
        ledgerDao.insertBalancedTransaction(
            JournalEntryEntity(timestamp = 2_000L, description = "Bad Debt Recovery: Rahul"),
            listOf(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = rahulAccountId,
                    amount = 750.0,
                    entryType = EntryType.DEBIT,
                    postingTag = null
                ),
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = recoveryCatId,
                    amount = 750.0,
                    entryType = EntryType.CREDIT,
                    postingTag = null
                ),
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = bankId,
                    amount = 750.0,
                    entryType = EntryType.DEBIT,
                    postingTag = null
                ),
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = rahulAccountId,
                    amount = 750.0,
                    entryType = EntryType.CREDIT,
                    postingTag = null
                )
            )
        )

        val expectedRemaining = 1250.0 // 2000 - 750
        assertEquals(
            expectedRemaining,
            debtLoanDao.getUnrecoveredBadDebtWriteOffSync(rahulAccountId),
            0.001
        )
        assertEquals(
            expectedRemaining,
            debtLoanDao.observeUnrecoveredBadDebtWriteOff(rahulAccountId).first(),
            0.001
        )
    }

    @Test
    fun debtLoanSummaries_projectsInterestType_andWriteOffIsScopedPerAccount() = runTest {
        val bankId = accountDao.insertAccount(
            AccountEntity(name = "Bank", type = AccountType.ASSET, subType = AccountSubType.BANK)
        )
        val loanAccId = accountDao.insertAccount(
            AccountEntity(
                name = "Loan: FlatAuto",
                type = AccountType.LIABILITY,
                subType = AccountSubType.LOAN
            )
        )
        debtLoanDao.insertDebtLoan(
            DebtLoanEntity(
                accountId = loanAccId,
                counterpartyName = "FlatAuto",
                debtType = DebtType.FORMAL_LOAN,
                principalAmount = 50_000.0,
                interestRate = 10.0,
                interestType = InterestCalculationType.FLAT,
                startDate = 1_000L
            )
        )
        val summaries = debtLoanDao.observeDebtLoanSummaries().first()
        val flatSummary = summaries.first { it.accountId == loanAccId }
        assertEquals(InterestCalculationType.FLAT, flatSummary.interestType)

        val aliceAccId = accountDao.insertAccount(
            AccountEntity(
                name = "Lent: Alice",
                type = AccountType.ASSET,
                subType = AccountSubType.RECEIVABLE
            )
        )
        val bobAccId = accountDao.insertAccount(
            AccountEntity(
                name = "Lent: Bob",
                type = AccountType.ASSET,
                subType = AccountSubType.RECEIVABLE
            )
        )
        val woCatId = accountDao.insertAccount(
            AccountEntity(
                name = "Bad Debt / Write-Off",
                type = AccountType.EXPENSE,
                subType = AccountSubType.EXPENSE_CATEGORY
            )
        )
        ledgerDao.insertBalancedTransaction(
            JournalEntryEntity(timestamp = 2_000L, description = "Bad Debt Write-Off: Alice"),
            listOf(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = woCatId,
                    amount = 300.0,
                    entryType = EntryType.DEBIT
                ),
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = aliceAccId,
                    amount = 300.0,
                    entryType = EntryType.CREDIT
                )
            )
        )
        assertEquals(300.0, debtLoanDao.getUnrecoveredBadDebtWriteOffSync(aliceAccId), 0.001)
        assertEquals(0.0, debtLoanDao.getUnrecoveredBadDebtWriteOffSync(bobAccId), 0.001)
    }
}
