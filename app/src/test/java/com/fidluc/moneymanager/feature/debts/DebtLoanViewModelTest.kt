package com.fidluc.moneymanager.feature.debts

import androidx.lifecycle.viewModelScope
import com.fidluc.moneymanager.core.MainDispatcherRule
import com.fidluc.moneymanager.data.repository.AccountRepository
import com.fidluc.moneymanager.data.repository.DebtLoanRepository
import com.fidluc.moneymanager.database.BaseDatabaseTest
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DebtLoanViewModelTest : BaseDatabaseTest() {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private lateinit var debtLoanRepository: DebtLoanRepository
    private lateinit var accountRepository: AccountRepository
    private lateinit var viewModel: DebtLoanViewModel

    @Before
    override fun setUp() {
        super.setUp()
        debtLoanRepository = DebtLoanRepository(debtLoanDao, accountDao, ledgerDao)
        accountRepository = AccountRepository(accountDao)

        viewModel = DebtLoanViewModel(
            debtLoanRepository = debtLoanRepository,
            accountRepository = accountRepository
        )
    }

    @After
    fun tearDownViewModel() {
        viewModel.viewModelScope.cancel()
    }

    @Test
    fun counterpartyOptions_initialStateIsNotNull() = runTest {
        val options = viewModel.counterpartyOptions.first()
        assertNotNull(options)
    }
}
