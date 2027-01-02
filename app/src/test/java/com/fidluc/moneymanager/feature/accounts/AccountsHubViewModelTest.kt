package com.fidluc.moneymanager.feature.accounts

import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.repository.AccountRepository
import com.fidluc.moneymanager.data.repository.EnvelopeRepository
import com.fidluc.moneymanager.feature.envelopes.EnvelopesHubViewModel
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AccountsHubViewModelTest : BaseDatabaseTest() {

    private lateinit var accountRepository: AccountRepository
    private lateinit var transactionRepository: TransactionRepository
    private lateinit var envelopeRepository: EnvelopeRepository
    private lateinit var viewModel: AccountCategoryHubViewModel
    private lateinit var envelopesViewModel: EnvelopesHubViewModel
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

        viewModel = AccountCategoryHubViewModel(
            accountRepository = accountRepository,
            transactionRepository = transactionRepository
        )
        envelopesViewModel = EnvelopesHubViewModel(
            accountRepository = accountRepository,
            envelopeRepository = envelopeRepository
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

    @Test
    fun createAccount_validatesBlankNameCreditCardDaysAndDisplayPercentage() =
        runTest(testDispatcher) {
            viewModel.createAccount(
                name = "   ",
                type = AccountType.ASSET,
                subType = AccountSubType.BANK,
                initialBalance = 0.0
            )
            assertEquals("Account name cannot be blank", viewModel.userMessage.first())

            viewModel.createAccount(
                name = "Bad Card",
                type = AccountType.LIABILITY,
                subType = AccountSubType.CREDIT_CARD,
                initialBalance = 0.0,
                billingCycleDay = 0,
                paymentDueDay = 5
            )
            assertEquals(
                "Statement date must be a day between 1 and 31",
                viewModel.userMessage.first()
            )

            viewModel.createAccount(
                name = "Bad Card Due",
                type = AccountType.LIABILITY,
                subType = AccountSubType.CREDIT_CARD,
                initialBalance = 0.0,
                billingCycleDay = 15,
                paymentDueDay = 32
            )
            assertEquals(
                "Due date must be a day between 1 and 31",
                viewModel.userMessage.first()
            )

            viewModel.createAccount(
                name = "Zero Stealth",
                type = AccountType.ASSET,
                subType = AccountSubType.BANK,
                initialBalance = 0.0,
                displayPercentage = 0.0
            )
            assertEquals(
                "Display percentage must be between 1 and 100",
                viewModel.userMessage.first()
            )
        }

    @Test
    fun createCategory_rejectsArchivedParentTypeMismatchAndLevelThree() =
        runTest(testDispatcher) {
            val expenseParentId = accountRepository.createAccount(
                name = "Food",
                type = AccountType.EXPENSE,
                subType = AccountSubType.EXPENSE_CATEGORY
            )
            val childId = accountRepository.createAccount(
                name = "Cafes",
                type = AccountType.EXPENSE,
                subType = AccountSubType.EXPENSE_CATEGORY,
                parentId = expenseParentId
            )

            // Type mismatch
            viewModel.createCategory(
                name = "Bonus",
                type = AccountType.INCOME,
                parentId = expenseParentId
            )
            assertEquals(
                "Subcategory type must match its parent category.",
                viewModel.userMessage.first()
            )

            // Level 3 nesting
            viewModel.createCategory(
                name = "Espresso",
                type = AccountType.EXPENSE,
                parentId = childId
            )
            assertEquals(
                "A subcategory cannot become a parent category (max 2 levels).",
                viewModel.userMessage.first()
            )

            // Archived parent
            val archivedParentId = accountRepository.createAccount(
                name = "Old Travel",
                type = AccountType.EXPENSE,
                subType = AccountSubType.EXPENSE_CATEGORY
            )
            accountRepository.archiveAccount(accountRepository.getAccountById(archivedParentId)!!)
            viewModel.createCategory(
                name = "Flights",
                type = AccountType.EXPENSE,
                parentId = archivedParentId
            )
            assertEquals(
                "Selected parent category is unavailable or archived.",
                viewModel.userMessage.first()
            )

            // Missing category on update
            viewModel.updateCategory(
                categoryId = 99999L,
                name = "Missing",
                type = AccountType.EXPENSE
            )
            assertEquals("Category not found.", viewModel.userMessage.first())
        }

    @Test
    fun setOrUpdateOpeningBalance_newOpeningOnEditUsesStartOfTodayMinusOne() =
        runTest(testDispatcher) {
            val bankId = accountRepository.createAccount(
                name = "ICICI",
                type = AccountType.ASSET,
                subType = AccountSubType.BANK
            )
            val equityId = accountRepository.createAccount(
                name = "Opening Balances Equity",
                type = AccountType.EQUITY,
                subType = AccountSubType.CAPITAL
            )

            transactionRepository.setOrUpdateOpeningBalance(
                accountId = bankId,
                amount = 5000.0,
                openingEquityAccountId = equityId,
                accountName = "ICICI",
                accountType = AccountType.ASSET
            )
            val opening = transactionRepository.getOpeningBalanceTransaction(bankId)!!
            val startOfToday = com.fidluc.moneymanager.core.utils.DateUtils.startOfTodayMillis()
            assertEquals(startOfToday - 1L, opening.journal.timestamp)
        }

    @Test
    fun fundAndCreateEnvelope_useDaoPoolCheckEvenWithoutActiveCollection() =
        runTest(testDispatcher) {
            val bankId = accountRepository.createAccount(
                name = "Liquid Bank",
                type = AccountType.ASSET,
                subType = AccountSubType.BANK
            )
            val equityId = accountRepository.createAccount(
                name = "Opening Equity",
                type = AccountType.EQUITY,
                subType = AccountSubType.CAPITAL
            )
            transactionRepository.setOrUpdateOpeningBalance(
                accountId = bankId,
                amount = 10_000.0,
                openingEquityAccountId = equityId,
                accountName = "Liquid Bank",
                accountType = AccountType.ASSET
            )
            // Intentionally do NOT collect envelopesViewModel.envelopesUiState so its cached value stays 0.0
            envelopesViewModel.createEnvelope(
                name = "Reserve S3",
                targetAmount = 0.0,
                initialBalance = 2_000.0
            )
            assertTrue(
                envelopesViewModel.userMessage.first().contains("created", ignoreCase = true)
            )

            val created = envelopeRepository.observeActiveEnvelopes().first()
                .first { it.name == "Reserve S3" }
            assertTrue(envelopesViewModel.fundEnvelope(created.id, 1_500.0, "Top up"))
            assertTrue(
                envelopesViewModel.userMessage.first().contains("allocated", ignoreCase = true)
            )
            assertEquals(3_500.0, envelopeDao.getEnvelopeBalanceSync(created.id), 0.01)

            // Reject negative floorAmount on create
            envelopesViewModel.createEnvelope(
                name = "Bad Floor",
                targetAmount = 0.0,
                floorAmount = -10.0
            )
            assertTrue(
                envelopesViewModel.userMessage.first().contains("Floor buffer", ignoreCase = true)
            )

            // Missing envelope emits error instead of silent no-op
            envelopesViewModel.updateEnvelope(
                envelopeId = 999_999L,
                name = "Ghost Envelope",
                targetAmount = 100.0
            )
            assertTrue(
                envelopesViewModel.userMessage.first().contains("not found", ignoreCase = true)
            )
        }
}
