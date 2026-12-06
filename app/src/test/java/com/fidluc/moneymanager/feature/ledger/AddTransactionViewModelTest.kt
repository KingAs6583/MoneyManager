package com.fidluc.moneymanager.feature.ledger

import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.repository.AccountRepository
import com.fidluc.moneymanager.data.repository.AssetRepository
import com.fidluc.moneymanager.data.repository.EnvelopeRepository
import com.fidluc.moneymanager.data.repository.TransactionBookmarkRepository
import com.fidluc.moneymanager.data.repository.TransactionRepository
import com.fidluc.moneymanager.database.BaseDatabaseTest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class AddTransactionViewModelTest : BaseDatabaseTest() {

    private lateinit var transactionRepository: TransactionRepository
    private lateinit var accountRepository: AccountRepository
    private lateinit var envelopeRepository: EnvelopeRepository
    private lateinit var assetRepository: AssetRepository
    private lateinit var bookmarkRepository: TransactionBookmarkRepository
    private lateinit var viewModel: AddTransactionViewModel

    @Before
    override fun setUp() {
        super.setUp()
        transactionRepository = TransactionRepository(ledgerDao, accountDao)
        accountRepository = AccountRepository(accountDao)
        envelopeRepository = EnvelopeRepository(envelopeDao)
        assetRepository = AssetRepository(assetDao)
        bookmarkRepository = TransactionBookmarkRepository(db.transactionBookmarkDao(), ledgerDao)

        viewModel = AddTransactionViewModel(
            transactionRepository = transactionRepository,
            accountRepository = accountRepository,
            envelopeRepository = envelopeRepository,
            assetRepository = assetRepository,
            bookmarkRepository = bookmarkRepository
        )
    }

    @Test
    fun paymentAccounts_includesCreditCardsAndExcludesTaxReceivables() = runTest {
        val hdfcBank = accountDao.insertAccount(
            AccountEntity(
                name = "HDFC Bank",
                type = AccountType.ASSET,
                subType = AccountSubType.BANK
            )
        )
        val cash = accountDao.insertAccount(
            AccountEntity(
                name = "Cash Wallet",
                type = AccountType.ASSET,
                subType = AccountSubType.CASH
            )
        )
        val creditCard = accountDao.insertAccount(
            AccountEntity(
                name = "SBI Credit Card",
                type = AccountType.LIABILITY,
                subType = AccountSubType.CREDIT_CARD
            )
        )
        val advanceTax = accountDao.insertAccount(
            AccountEntity(
                name = "Advance Tax Paid",
                type = AccountType.ASSET,
                subType = AccountSubType.RECEIVABLE
            )
        )

        val paymentAccounts = viewModel.paymentAccountsState.first { it.isNotEmpty() }
        val accountIds = paymentAccounts.map { it.id }

        assertTrue(accountIds.contains(hdfcBank))
        assertTrue(accountIds.contains(cash))
        assertTrue(accountIds.contains(creditCard))
        assertTrue(!accountIds.contains(advanceTax))
    }

    @Test
    fun depositAccounts_excludesCreditCardsAndTaxReceivables() = runTest {
        val hdfcBank = accountDao.insertAccount(
            AccountEntity(
                name = "HDFC Bank",
                type = AccountType.ASSET,
                subType = AccountSubType.BANK
            )
        )
        val creditCard = accountDao.insertAccount(
            AccountEntity(
                name = "SBI Credit Card",
                type = AccountType.LIABILITY,
                subType = AccountSubType.CREDIT_CARD
            )
        )
        val tdsReceivable = accountDao.insertAccount(
            AccountEntity(
                name = "TDS Receivable",
                type = AccountType.ASSET,
                subType = AccountSubType.RECEIVABLE
            )
        )

        val depositAccounts = viewModel.depositAccountsState.first { it.isNotEmpty() }
        val accountIds = depositAccounts.map { it.id }

        assertTrue(accountIds.contains(hdfcBank))
        assertTrue(!accountIds.contains(creditCard))
        assertTrue(!accountIds.contains(tdsReceivable))
    }

    @Test
    fun loadTransactionForEdit_expenseWithTaxAndFriction_derivesBaseAmountWithoutCompounding() =
        runTest {
            val cc = accountDao.insertAccount(
                AccountEntity(
                    name = "Axis Credit Card",
                    type = AccountType.LIABILITY,
                    subType = AccountSubType.CREDIT_CARD
                )
            )
            val dining = accountDao.insertAccount(
                AccountEntity(
                    name = "Dining Out",
                    type = AccountType.EXPENSE,
                    subType = AccountSubType.EXPENSE_CATEGORY
                )
            )

            // Expense: Base = 1000.0, Tax = 180.0, Friction = 20.0 -> Gross = 1200.0
            val journalId = transactionRepository.recordExpense(
                amount = 1000.0,
                fromAccountId = cc,
                categoryAccountId = dining,
                description = "Team Dinner",
                taxAmount = 180.0,
                frictionalCost = 20.0
            )

            val prefill = viewModel.loadTransactionForEdit(journalId).first()
            assertNotNull(prefill)
            assertEquals(1, prefill!!.tabIndex) // Expense tab
            assertEquals(
                1000.0,
                prefill.baseAmount,
                0.001
            ) // Correct base amount derived from gross - tax - friction!
            assertEquals(cc, prefill.primaryAccountId) // Credit card resolved as payment account
            assertEquals(dining, prefill.secondaryAccountId)
            assertEquals(180.0, prefill.taxAmount, 0.001)
            assertEquals(20.0, prefill.frictionalCost, 0.001)
        }

    @Test
    fun loadTransactionForEdit_multiLegIncomeWithTds_resolvesGrossIncomeAndLiquidDepositAccount() =
        runTest {
            val bank = accountDao.insertAccount(
                AccountEntity(
                    name = "ICICI Bank",
                    type = AccountType.ASSET,
                    subType = AccountSubType.BANK
                )
            )
            val consulting = accountDao.insertAccount(
                AccountEntity(
                    name = "Consulting Income",
                    type = AccountType.INCOME,
                    subType = AccountSubType.INCOME_CATEGORY
                )
            )

            // Gross Income: 50,000.0, TDS withheld: 5,000.0 -> Net deposit: 45,000.0
            val journalId = transactionRepository.recordIncome(
                amount = 50000.0,
                toAccountId = bank,
                categoryAccountId = consulting,
                description = "Consulting Invoice #101",
                taxAmount = 5000.0, // TDS
                frictionalCost = 0.0
            )

            val prefill = viewModel.loadTransactionForEdit(journalId).first()
            assertNotNull(prefill)
            assertEquals(0, prefill!!.tabIndex) // Income tab
            assertEquals(50000.0, prefill.baseAmount, 0.001) // Gross revenue, not net or TDS!
            assertEquals(bank, prefill.primaryAccountId) // Liquid deposit account
            assertEquals(consulting, prefill.secondaryAccountId)
            assertEquals(5000.0, prefill.taxAmount, 0.001)
        }

    @Test
    fun transferAccounts_excludesPersonalLendingPayable() = runTest {
        val hdfcBank = accountDao.insertAccount(
            AccountEntity(
                name = "HDFC Bank",
                type = AccountType.ASSET,
                subType = AccountSubType.BANK
            )
        )
        val personalLoanFromFriend = accountDao.insertAccount(
            AccountEntity(
                name = "Borrowed from Alex",
                type = AccountType.LIABILITY,
                subType = AccountSubType.PAYABLE
            )
        )
        val bankLoan = accountDao.insertAccount(
            AccountEntity(
                name = "Home Loan",
                type = AccountType.LIABILITY,
                subType = AccountSubType.LOAN
            )
        )

        val transferAccounts = viewModel.transferAccountsState.first { it.isNotEmpty() }
        val accountIds = transferAccounts.map { it.id }

        assertTrue(accountIds.contains(hdfcBank))
        assertTrue(accountIds.contains(bankLoan))
        // Verify personal lending (PAYABLE) is strictly excluded from transfer accounts
        assertTrue(!accountIds.contains(personalLoanFromFriend))
    }
}
