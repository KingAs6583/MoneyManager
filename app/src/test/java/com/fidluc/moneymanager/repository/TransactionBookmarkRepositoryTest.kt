package com.fidluc.moneymanager.repository

import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.TransactionBookmarkEntity
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.EntryType
import com.fidluc.moneymanager.data.repository.TransactionBookmarkRepository
import com.fidluc.moneymanager.database.BaseDatabaseTest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class TransactionBookmarkRepositoryTest : BaseDatabaseTest() {

    private lateinit var bookmarkRepository: TransactionBookmarkRepository

    @Before
    override fun setUp() {
        super.setUp()
        bookmarkRepository = TransactionBookmarkRepository(
            bookmarkDao = transactionBookmarkDao,
            ledgerDao = ledgerDao
        )
    }

    @Test
    fun bookTemplate_expenseWithExclusiveTax_createsThreeBalancedLegs() = runTest {
        val bankId = accountDao.insertAccount(
            AccountEntity(
                name = "Checking Account",
                type = AccountType.ASSET,
                subType = AccountSubType.BANK
            )
        )
        val expenseId = accountDao.insertAccount(
            AccountEntity(
                name = "Office Equipment",
                type = AccountType.EXPENSE,
                subType = AccountSubType.EXPENSE_CATEGORY
            )
        )
        val taxAccountId = accountDao.insertAccount(
            AccountEntity(
                name = "GST Input Credit",
                type = AccountType.ASSET,
                subType = AccountSubType.RECEIVABLE
            )
        )

        val bookmark = TransactionBookmarkEntity(
            title = "MacBook Hardware",
            amount = 1000.0,
            transactionType = "EXPENSE",
            fromAccountId = bankId,
            toAccountId = expenseId,
            hasTax = true,
            taxRate = 18.0,
            taxMode = "EXCLUSIVE",
            taxAccountId = taxAccountId
        )
        val bookmarkId = bookmarkRepository.createBookmark(bookmark)

        val journalId = bookmarkRepository.bookTemplate(bookmarkId)
        assertTrue(journalId > 0)

        val journalWithLegs = ledgerDao.observeJournalWithLegs(journalId).first()
        val legs = journalWithLegs?.legs ?: emptyList()

        assertEquals(3, legs.size)

        val debits = legs.filter { it.entryType == EntryType.DEBIT }
        val credits = legs.filter { it.entryType == EntryType.CREDIT }

        val totalDebit = debits.sumOf { it.amount }
        val totalCredit = credits.sumOf { it.amount }

        assertEquals(1180.0, totalDebit, 0.01)
        assertEquals(1180.0, totalCredit, 0.01)

        val expenseLeg = debits.find { it.accountId == expenseId }
        val taxLeg = debits.find { it.accountId == taxAccountId }
        val bankLeg = credits.find { it.accountId == bankId }

        assertEquals(1000.0, expenseLeg?.amount ?: 0.0, 0.01)
        assertEquals(180.0, taxLeg?.amount ?: 0.0, 0.01)
        assertEquals(1180.0, bankLeg?.amount ?: 0.0, 0.01)
    }

    @Test
    fun bookTemplate_incomeWithTdsWithholding_createsThreeBalancedLegs() = runTest {
        val bankId = accountDao.insertAccount(
            AccountEntity(
                name = "Bank Savings",
                type = AccountType.ASSET,
                subType = AccountSubType.BANK
            )
        )
        val incomeCatId = accountDao.insertAccount(
            AccountEntity(
                name = "Consulting Income",
                type = AccountType.INCOME,
                subType = AccountSubType.INCOME_CATEGORY
            )
        )
        val tdsAccountId = accountDao.insertAccount(
            AccountEntity(
                name = "TDS Receivable",
                type = AccountType.ASSET,
                subType = AccountSubType.RECEIVABLE
            )
        )

        val bookmark = TransactionBookmarkEntity(
            title = "Monthly Retainer",
            amount = 100000.0,
            transactionType = "INCOME",
            fromAccountId = incomeCatId,
            toAccountId = bankId,
            hasTax = true,
            taxRate = 10.0,
            taxMode = "INCLUSIVE",
            taxAccountId = tdsAccountId
        )
        val bookmarkId = bookmarkRepository.createBookmark(bookmark)

        val journalId = bookmarkRepository.bookTemplate(bookmarkId)
        assertTrue(journalId > 0)

        val journalWithLegs = ledgerDao.observeJournalWithLegs(journalId).first()
        val legs = journalWithLegs?.legs ?: emptyList()

        assertEquals(3, legs.size)

        val debits = legs.filter { it.entryType == EntryType.DEBIT }
        val credits = legs.filter { it.entryType == EntryType.CREDIT }

        val totalDebit = debits.sumOf { it.amount }
        val totalCredit = credits.sumOf { it.amount }

        assertEquals(totalDebit, totalCredit, 0.01)

        val bankLeg = debits.find { it.accountId == bankId }
        val tdsLeg = debits.find { it.accountId == tdsAccountId }
        val incomeLeg = credits.find { it.accountId == incomeCatId }

        assertTrue((bankLeg?.amount ?: 0.0) > 0.0)
        assertTrue((tdsLeg?.amount ?: 0.0) > 0.0)
        assertEquals(100000.0, incomeLeg?.amount ?: 0.0, 0.01)
    }

    @Test(expected = IllegalArgumentException::class)
    fun bookTemplate_loanLinkedWithTaxEnabled_throwsIllegalArgumentException() = runTest {
        val debtLoanRepo = com.fidluc.moneymanager.data.repository.DebtLoanRepository(
            debtLoanDao = debtLoanDao,
            accountDao = accountDao,
            ledgerDao = ledgerDao
        )
        val repoWithLoan = TransactionBookmarkRepository(
            bookmarkDao = transactionBookmarkDao,
            ledgerDao = ledgerDao,
            debtLoanRepository = debtLoanRepo,
            accountDao = accountDao
        )
        val bankId = accountDao.insertAccount(
            AccountEntity(
                name = "EMI Bank",
                type = AccountType.ASSET,
                subType = AccountSubType.BANK
            )
        )
        val loanId = debtLoanRepo.createLoanWithLedgerEntry(
            counterpartyName = "HDFC Home Loan",
            debtType = com.fidluc.moneymanager.data.database.model.DebtType.FORMAL_LOAN,
            amount = 500000.0,
            bankAccountId = bankId
        )
        val loanAccountId = debtLoanRepo.getDebtLoanById(loanId)!!.accountId

        val bookmarkId = repoWithLoan.createBookmark(
            TransactionBookmarkEntity(
                title = "Loan EMI With Tax",
                amount = 10000.0,
                transactionType = "TRANSFER",
                fromAccountId = bankId,
                toAccountId = loanAccountId,
                debtLoanId = loanId,
                hasTax = true,
                taxRate = 18.0
            )
        )

        repoWithLoan.bookTemplate(bookmarkId)
    }

    @Test(expected = IllegalArgumentException::class)
    fun bookTemplate_nanCustomAmount_throwsIllegalArgumentException() = runTest {
        val bankId = accountDao.insertAccount(
            AccountEntity(
                name = "NaN Test Bank",
                type = AccountType.ASSET,
                subType = AccountSubType.BANK
            )
        )
        val expId = accountDao.insertAccount(
            AccountEntity(
                name = "NaN Test Expense",
                type = AccountType.EXPENSE,
                subType = AccountSubType.EXPENSE_CATEGORY
            )
        )
        val bookmarkId = bookmarkRepository.createBookmark(
            TransactionBookmarkEntity(
                title = "Regular Expense",
                amount = 500.0,
                transactionType = "EXPENSE",
                fromAccountId = bankId,
                toAccountId = expId
            )
        )
        bookmarkRepository.bookTemplate(bookmarkId, customAmount = Double.NaN)
    }

    @Test(expected = IllegalArgumentException::class)
    fun bookTemplate_nonFiniteTaxRate_throwsIllegalArgumentException() = runTest {
        val bankId = accountDao.insertAccount(
            AccountEntity(
                name = "NonFinite Tax Bank",
                type = AccountType.ASSET,
                subType = AccountSubType.BANK
            )
        )
        val expId = accountDao.insertAccount(
            AccountEntity(
                name = "NonFinite Tax Expense",
                type = AccountType.EXPENSE,
                subType = AccountSubType.EXPENSE_CATEGORY
            )
        )
        val taxId = accountDao.insertAccount(
            AccountEntity(
                name = "GST Input",
                type = AccountType.EXPENSE,
                subType = AccountSubType.EXPENSE_CATEGORY
            )
        )
        val bookmarkId = bookmarkRepository.createBookmark(
            TransactionBookmarkEntity(
                title = "Tax Expense",
                amount = 500.0,
                transactionType = "EXPENSE",
                fromAccountId = bankId,
                toAccountId = expId,
                hasTax = true,
                taxRate = Double.POSITIVE_INFINITY,
                taxAccountId = taxId
            )
        )
        bookmarkRepository.bookTemplate(bookmarkId)
    }
}
