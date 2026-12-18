package com.fidluc.moneymanager.feature.analytics

import androidx.lifecycle.viewModelScope
import com.fidluc.moneymanager.core.MainDispatcherRule
import com.fidluc.moneymanager.data.repository.AccountRepository
import com.fidluc.moneymanager.data.repository.InvestmentRepository
import com.fidluc.moneymanager.data.repository.TransactionRepository
import com.fidluc.moneymanager.database.BaseDatabaseTest
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class StatsViewModelTest : BaseDatabaseTest() {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private lateinit var accountRepository: AccountRepository
    private lateinit var transactionRepository: TransactionRepository
    private lateinit var investmentRepository: InvestmentRepository
    private lateinit var healthViewModel: StatsHealthViewModel
    private lateinit var splitViewModel: StatsSplitViewModel
    private lateinit var trendsViewModel: StatsTrendsViewModel

    @Before
    override fun setUp() {
        super.setUp()
        accountRepository = AccountRepository(accountDao)
        transactionRepository =
            TransactionRepository(
                ledgerDao,
                accountDao,
                investmentTradeDao,
                investmentDao,
                ledgerAnalyticsDao = ledgerAnalyticsDao
            )
        investmentRepository =
            InvestmentRepository(investmentDao, investmentTradeDao, ledgerDao, accountDao)

        healthViewModel = StatsHealthViewModel(
            accountRepository = accountRepository,
            transactionRepository = transactionRepository,
            investmentRepository = investmentRepository
        )
        splitViewModel = StatsSplitViewModel(transactionRepository = transactionRepository)
        trendsViewModel = StatsTrendsViewModel(transactionRepository = transactionRepository)
    }

    @After
    fun tearDownViewModel() {
        healthViewModel.viewModelScope.cancel()
        splitViewModel.viewModelScope.cancel()
        trendsViewModel.viewModelScope.cancel()
    }

    @Test
    fun breakdownDomainState_defaultsToExpenses() = runTest {
        val domain = splitViewModel.breakdownDomainState.first()
        assertEquals(BreakdownDomain.EXPENSES, domain)
    }

    @Test
    fun selectedCategoryState_defaultsToNull() = runTest {
        val category = splitViewModel.selectedCategoryState.first()
        assertEquals(null, category)
    }
}
