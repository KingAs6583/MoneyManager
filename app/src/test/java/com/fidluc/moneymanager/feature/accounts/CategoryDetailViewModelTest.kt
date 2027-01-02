package com.fidluc.moneymanager.feature.accounts

import com.fidluc.moneymanager.core.MainDispatcherRule
import com.fidluc.moneymanager.data.database.entity.JournalEntryEntity
import com.fidluc.moneymanager.data.database.entity.LedgerEntryEntity
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.EntryType
import com.fidluc.moneymanager.data.repository.AccountRepository
import com.fidluc.moneymanager.data.repository.EnvelopeRepository
import com.fidluc.moneymanager.data.repository.TransactionRepository
import com.fidluc.moneymanager.database.BaseDatabaseTest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import com.fidluc.moneymanager.testutil.cancelViewModelsAndJoin
import com.fidluc.moneymanager.testutil.cancelViewModelsAndJoinSuspend

@OptIn(ExperimentalCoroutinesApi::class)
class CategoryDetailViewModelTest : BaseDatabaseTest() {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private lateinit var accountRepo: AccountRepository
    private lateinit var transactionRepo: TransactionRepository
    private lateinit var envelopeRepo: EnvelopeRepository
    private lateinit var viewModel: CategoryDetailViewModel

    private var parentId: Long = 0L
    private var subId: Long = 0L
    private var envId: Long = 0L

    @Before
    override fun setUp() {
        super.setUp()
        accountRepo = AccountRepository(accountDao, Dispatchers.Unconfined)
        envelopeRepo = EnvelopeRepository(envelopeDao, Dispatchers.Unconfined)
        transactionRepo = TransactionRepository(
            ledgerDao = ledgerDao,
            accountDao = accountDao,
            investmentTradeDao = investmentTradeDao,
            investmentDao = investmentDao,
            ledgerAnalyticsDao = ledgerAnalyticsDao
        )

        runBlocking {
            val bankId =
                accountRepo.createAccount("HDFC Bank", AccountType.ASSET, AccountSubType.BANK)
            parentId = accountRepo.createAccount(
                "Food",
                AccountType.EXPENSE,
                AccountSubType.EXPENSE_CATEGORY
            )
            subId = accountRepo.createAccount(
                "Groceries",
                AccountType.EXPENSE,
                AccountSubType.EXPENSE_CATEGORY,
                parentId = parentId
            )
            envId = envelopeRepo.createEnvelope("Needs", "#4CAF50", "home")

            val now = System.currentTimeMillis()
            ledgerDao.insertBalancedTransaction(
                JournalEntryEntity(description = "Direct Snack", timestamp = now),
                listOf(
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = parentId,
                        amount = 200.0,
                        entryType = EntryType.DEBIT
                    ),
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = bankId,
                        amount = 200.0,
                        entryType = EntryType.CREDIT
                    )
                )
            )
            ledgerDao.insertBalancedTransaction(
                JournalEntryEntity(description = "Supermarket", timestamp = now),
                listOf(
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = subId,
                        amount = 800.0,
                        entryType = EntryType.DEBIT
                    ),
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = bankId,
                        amount = 800.0,
                        entryType = EntryType.CREDIT
                    )
                )
            )
        }

        viewModel = CategoryDetailViewModel(
            categoryId = parentId,
            accountRepository = accountRepo,
            transactionRepository = transactionRepo,
            envelopeRepository = envelopeRepo,
            initialPeriod = CategoryPeriodScope.ALL_TIME
        )
    }

    @After
    override fun tearDown() {
        cancelViewModelsAndJoin(viewModel)
        super.tearDown()
    }

    @Test
    fun summaryAndTransactions_aggregateParentAndSubcategory() = runTest {
        val summary = viewModel.summaryUiState.first { !it.isLoading }
        assertTrue(summary.isParentCategory)
        assertEquals(200.0, summary.directBalance, 0.001)
        assertEquals(1_000.0, summary.groupTotalBalance, 0.001)
        assertEquals(2, summary.subcategories.size)

        val allTxs = viewModel.transactionsUiState.first { it.size == 2 }
        assertEquals(2, allTxs.size)

        viewModel.setFilterAccountId(subId)
        val filtered = viewModel.transactionsUiState.first { it.size == 1 }
        assertEquals("Supermarket", filtered.single().journal.description)
    }

    @Test
    fun periodAndMonthNavigation_coerceFutureOffsetToZero() = runTest {
        viewModel.stepMonth(5)
        assertEquals(0, viewModel.summaryUiState.first { !it.isLoading }.monthOffset)

        viewModel.stepMonth(-2)
        assertEquals(
            -2,
            viewModel.summaryUiState.first { !it.isLoading && it.monthOffset == -2 }.monthOffset
        )

        viewModel.setSelectedPeriod(CategoryPeriodScope.THIS_FISCAL_YEAR)
        assertEquals(CategoryPeriodScope.THIS_FISCAL_YEAR, viewModel.selectedPeriod.value)
    }

    @Test
    fun saveAndDeleteAllocationRule_updateEnvelopeRulesState() = runTest {
        viewModel.saveAllocationRule(envId, 20.0)
        assertTrue(viewModel.userMessage.first().contains("saved", ignoreCase = true))

        val rulesState = viewModel.envelopeRulesUiState.first { it.envelopeRules.isNotEmpty() }
        val savedRule = rulesState.envelopeRules.single()
        assertEquals(20.0, savedRule.allocationValue, 0.001)

        viewModel.deleteRule(savedRule)
        assertTrue(viewModel.userMessage.first().contains("removed", ignoreCase = true))
        assertTrue(viewModel.envelopeRulesUiState.first { it.envelopeRules.isEmpty() }.envelopeRules.isEmpty())
    }

    @Test
    fun saveAllocationRule_rejectsInvalidPercentages() = runTest {
        for (invalid in listOf(0.0, -1.0, 101.0, Double.NaN, Double.POSITIVE_INFINITY)) {
            assertFalse(viewModel.saveAllocationRule(envId, invalid))
            assertEquals(
                "Allocation percentage must be greater than 0 and at most 100.",
                viewModel.userMessage.first()
            )
        }
    }

    @Test
    fun incomeCategory_alwaysReportsZeroSpendShare() = runTest {
        val incomeId = accountRepo.createAccount(
            name = "Freelance",
            type = AccountType.INCOME,
            subType = AccountSubType.INCOME_CATEGORY
        )
        val bankId = accountRepo.createAccount(
            name = "Checking",
            type = AccountType.ASSET,
            subType = AccountSubType.BANK
        )
        transactionRepo.recordIncome(
            amount = 5000.0,
            toAccountId = bankId,
            categoryAccountId = incomeId,
            description = "Client Payment"
        )
        val incomeVm = CategoryDetailViewModel(
            categoryId = incomeId,
            accountRepository = accountRepo,
            transactionRepository = transactionRepo,
            envelopeRepository = envelopeRepo,
            initialPeriod = CategoryPeriodScope.ALL_TIME
        )
        try {
            val summary = incomeVm.summaryUiState.first { !it.isLoading }
            assertTrue(summary.isIncome)
            assertEquals(0.0, summary.spendSharePercentage, 0.0001)
        } finally {
            cancelViewModelsAndJoinSuspend(incomeVm)
        }
    }
}
