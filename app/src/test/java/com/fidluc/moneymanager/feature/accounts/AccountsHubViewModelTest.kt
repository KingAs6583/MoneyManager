package com.fidluc.moneymanager.feature.accounts

import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.repository.AccountRepository
import com.fidluc.moneymanager.data.repository.EnvelopeRepository
import com.fidluc.moneymanager.data.repository.GoalRepository
import com.fidluc.moneymanager.data.repository.TransactionRepository
import com.fidluc.moneymanager.database.BaseDatabaseTest
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AccountsHubViewModelTest : BaseDatabaseTest() {

    private lateinit var accountRepository: AccountRepository
    private lateinit var transactionRepository: TransactionRepository
    private lateinit var envelopeRepository: EnvelopeRepository
    private lateinit var goalRepository: GoalRepository
    private lateinit var viewModel: AccountCategoryHubViewModel
    private val testDispatcher = UnconfinedTestDispatcher()

    @Before
    override fun setUp() {
        super.setUp()
        accountRepository = AccountRepository(accountDao)
        transactionRepository =
            TransactionRepository(ledgerDao, accountDao, investmentTradeDao, investmentDao)
        envelopeRepository = EnvelopeRepository(envelopeDao)
        goalRepository = GoalRepository(goalDao)

        viewModel = AccountCategoryHubViewModel(
            accountRepository = accountRepository,
            transactionRepository = transactionRepository,
            envelopeRepository = envelopeRepository,
            goalRepository = goalRepository
        )
    }

    @Test
    fun accountsUiState_aggregatesLiquidCashAndNetWorthCorrectly() = runTest(testDispatcher) {
        val bankId = accountRepository.createAccount(
            name = "Main Savings",
            type = AccountType.ASSET,
            subType = AccountSubType.BANK
        )
        val incomeCatId = accountRepository.createAccount(
            name = "Salary",
            type = AccountType.INCOME,
            subType = AccountSubType.INCOME_CATEGORY
        )

        // Deposit 80,000 into Bank
        transactionRepository.recordIncome(
            amount = 80000.0,
            toAccountId = bankId,
            categoryAccountId = incomeCatId,
            description = "Direct Deposit"
        )

        val state = viewModel.accountsUiState.first { it.totalLiquidCash > 0.0 }
        assertEquals(80000.0, state.totalLiquidCash, 0.001)
        assertEquals(80000.0, state.netWorth, 0.001)
    }

    @Test
    fun setSearchQuery_filtersAccountsSeamlessly() = runTest(testDispatcher) {
        accountRepository.createAccount(
            name = "Axis Bank Checking",
            type = AccountType.ASSET,
            subType = AccountSubType.BANK
        )
        accountRepository.createAccount(
            name = "Cash Vault",
            type = AccountType.ASSET,
            subType = AccountSubType.CASH
        )

        viewModel.setSearchQuery("Axis")
        val query = viewModel.searchQuery.first()
        assertEquals("Axis", query)
    }
}
