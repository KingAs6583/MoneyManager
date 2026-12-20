package com.fidluc.moneymanager.feature.ledger

import androidx.lifecycle.viewModelScope
import com.fidluc.moneymanager.core.MainDispatcherRule
import com.fidluc.moneymanager.data.repository.AccountRepository
import com.fidluc.moneymanager.data.repository.TransactionRepository
import com.fidluc.moneymanager.database.BaseDatabaseTest
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class LedgerViewModelTest : BaseDatabaseTest() {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private lateinit var accountRepository: AccountRepository
    private lateinit var transactionRepository: TransactionRepository
    private lateinit var viewModel: LedgerViewModel

    @Before
    override fun setUp() {
        super.setUp()
        accountRepository = AccountRepository(accountDao)
        transactionRepository = TransactionRepository(
            ledgerDao = ledgerDao,
            accountDao = accountDao,
            investmentTradeDao = investmentTradeDao,
            investmentDao = investmentDao,
            ledgerAnalyticsDao = ledgerAnalyticsDao
        )

        viewModel = LedgerViewModel(
            transactionRepository = transactionRepository,
            accountRepository = accountRepository
        )
    }

    @After
    fun tearDownViewModel() {
        viewModel.viewModelScope.cancel()
    }

    @Test
    fun headerUiState_initialStateIsNotNull() = runTest {
        val state = viewModel.headerUiState.first()
        assertNotNull(state)
        assertEquals(LedgerViewMode.DAY, state.viewMode)
    }

    @Test
    fun setViewMode_updatesViewModeInHeaderState() = runTest {
        viewModel.setViewMode(LedgerViewMode.MONTH)
        val state = viewModel.headerUiState.first { it.viewMode == LedgerViewMode.MONTH }
        assertEquals(LedgerViewMode.MONTH, state.viewMode)
    }

    @Test
    fun transactionsUiState_initialStateIsNotNull() = runTest {
        val state = viewModel.transactionsUiState.first()
        assertNotNull(state)
    }
}
