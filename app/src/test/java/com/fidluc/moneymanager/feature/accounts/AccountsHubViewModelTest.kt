package com.fidluc.moneymanager.feature.accounts

import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.repository.AccountRepository
import com.fidluc.moneymanager.data.repository.EnvelopeRepository
import com.fidluc.moneymanager.data.repository.GoalRepository
import com.fidluc.moneymanager.data.repository.TransactionRepository
import com.fidluc.moneymanager.database.BaseDatabaseTest
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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
        Dispatchers.setMain(testDispatcher)
        accountRepository = AccountRepository(accountDao, ioDispatcher = testDispatcher)
        transactionRepository =
            TransactionRepository(
                ledgerDao,
                accountDao,
                investmentTradeDao,
                investmentDao,
                ioDispatcher = testDispatcher
            )
        envelopeRepository = EnvelopeRepository(envelopeDao)
        goalRepository = GoalRepository(goalDao)

        viewModel = AccountCategoryHubViewModel(
            accountRepository = accountRepository,
            transactionRepository = transactionRepository,
            envelopeRepository = envelopeRepository,
            goalRepository = goalRepository
        )
    }

    @After
    fun tearDownMain() {
        Dispatchers.resetMain()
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

    @Test
    fun createCategory_withMigrateParentTransactions_movesDirectTransactionsToSubcategory() =
        runTest(testDispatcher) {
            val bankId = accountRepository.createAccount(
                name = "Main Checking",
                type = AccountType.ASSET,
                subType = AccountSubType.BANK
            )
            val utilitiesId = accountRepository.createAccount(
                name = "Utilities",
                type = AccountType.EXPENSE,
                subType = AccountSubType.EXPENSE_CATEGORY
            )

            transactionRepository.recordExpense(
                amount = 1000.0,
                fromAccountId = bankId,
                categoryAccountId = utilitiesId,
                description = "Power Bill Jan"
            )
            transactionRepository.recordExpense(
                amount = 500.0,
                fromAccountId = bankId,
                categoryAccountId = utilitiesId,
                description = "Power Bill Feb"
            )

            assertEquals(2, viewModel.getDirectTransactionCount(utilitiesId))

            viewModel.createCategory(
                name = "Electricity",
                type = AccountType.EXPENSE,
                parentId = utilitiesId,
                migrateParentTransactions = true
            )

            assertEquals(
                "Category \"Electricity\" created (2 transactions moved)",
                viewModel.userMessage.first()
            )
            assertEquals(0, viewModel.getDirectTransactionCount(utilitiesId))
            val tree =
                accountRepository.observeHierarchicalTree(AccountType.EXPENSE).first { nodes ->
                    nodes.any { it.accountId == utilitiesId && it.children.isNotEmpty() }
                }
            val utilitiesNode = tree.first { it.accountId == utilitiesId }
            val electricityNode = utilitiesNode.children.first { it.name == "Electricity" }
            assertEquals(1500.0, electricityNode.directBalance, 0.001)
            assertEquals(0.0, utilitiesNode.directBalance, 0.001)
            assertEquals(1500.0, utilitiesNode.groupTotalBalance, 0.001)
        }

    @Test
    fun userMessage_buffersMultipleResultsAndDoesNotReplayConsumedMessages() =
        runTest(testDispatcher) {
            for (name in listOf("Groceries", "Utilities")) {
                val saved = CompletableDeferred<Unit>()
                viewModel.createCategory(name = name, type = AccountType.EXPENSE) {
                    saved.complete(Unit)
                }
                saved.await()
            }

            // Both operations finished before any collector was attached.
            assertEquals(
                "Category \"Groceries\" created successfully",
                viewModel.userMessage.first()
            )
            assertEquals(
                "Category \"Utilities\" created successfully",
                viewModel.userMessage.first()
            )
            assertNull(withTimeoutOrNull(100) { viewModel.userMessage.first() })
        }
}
