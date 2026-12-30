package com.fidluc.moneymanager.feature.investments.brokers

import androidx.lifecycle.viewModelScope
import com.fidluc.moneymanager.core.MainDispatcherRule
import com.fidluc.moneymanager.data.database.entity.JournalEntryEntity
import com.fidluc.moneymanager.data.database.entity.LedgerEntryEntity
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.EntryType
import com.fidluc.moneymanager.data.repository.AccountRepository
import com.fidluc.moneymanager.data.repository.InvestmentRepository
import com.fidluc.moneymanager.data.repository.TransactionRepository
import com.fidluc.moneymanager.database.BaseDatabaseTest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class BrokerDetailViewModelTest : BaseDatabaseTest() {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private lateinit var accountRepo: AccountRepository
    private lateinit var investmentRepo: InvestmentRepository
    private lateinit var transactionRepo: TransactionRepository
    private lateinit var viewModel: BrokerDetailViewModel

    private var bankId: Long = 0L
    private var brokerId: Long = 0L

    @Before
    override fun setUp() {
        super.setUp()
        accountRepo = AccountRepository(accountDao, Dispatchers.Unconfined)
        investmentRepo =
            InvestmentRepository(investmentDao, investmentTradeDao, ledgerDao, accountDao)
        transactionRepo = TransactionRepository(
            ledgerDao = ledgerDao,
            accountDao = accountDao,
            investmentTradeDao = investmentTradeDao,
            investmentDao = investmentDao,
            ledgerAnalyticsDao = ledgerAnalyticsDao
        )

        runBlocking {
            bankId = accountRepo.createAccount("HDFC Bank", AccountType.ASSET, AccountSubType.BANK)
            brokerId =
                accountRepo.createAccount("Zerodha", AccountType.ASSET, AccountSubType.BROKERAGE)
            val equityId = accountRepo.createAccount(
                "Opening Equity",
                AccountType.EQUITY,
                AccountSubType.CAPITAL
            )
            ledgerDao.insertBalancedTransaction(
                JournalEntryEntity(description = "Opening Cash", timestamp = 1_000L),
                listOf(
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = bankId,
                        amount = 50_000.0,
                        entryType = EntryType.DEBIT
                    ),
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = equityId,
                        amount = 50_000.0,
                        entryType = EntryType.CREDIT
                    )
                )
            )
        }

        viewModel = BrokerDetailViewModel(
            brokerId = brokerId,
            accountRepository = accountRepo,
            investmentRepository = investmentRepo,
            transactionRepository = transactionRepo
        )
    }

    @After
    override fun tearDown() {
        viewModel.viewModelScope.cancel()
        super.tearDown()
    }

    @Test
    fun transferFunds_depositAndWithdrawUpdateBrokerCashBalance() = runTest {
        val initial = viewModel.summaryUiState.first { !it.isLoading }
        assertEquals("Zerodha", initial.account?.name)
        assertEquals(0.0, initial.cashBalance, 0.001)

        // Reject zero transfer
        viewModel.transferFunds(bankId, 0.0, isDeposit = true, notes = "Bad")
        assertTrue(viewModel.userMessage.first().contains("greater than zero", ignoreCase = true))

        // Deposit 20,000
        viewModel.transferFunds(bankId, 20_000.0, isDeposit = true, notes = "Add margin")
        assertTrue(viewModel.userMessage.first().contains("deposited", ignoreCase = true))
        val afterDeposit = viewModel.summaryUiState.first { it.cashBalance == 20_000.0 }
        assertEquals(20_000.0, afterDeposit.totalWealth, 0.001)

        // Withdraw 5,000
        viewModel.transferFunds(bankId, 5_000.0, isDeposit = false, notes = "Payout")
        assertTrue(viewModel.userMessage.first().contains("withdrawn", ignoreCase = true))
        val afterWithdraw = viewModel.summaryUiState.first { it.cashBalance == 15_000.0 }
        assertEquals(15_000.0, afterWithdraw.cashBalance, 0.001)
    }

    @Test
    fun transferFunds_rejectsNonFiniteAndNegativeAmountsAndDerivesHasMoreLedger() = runTest {
        viewModel.transferFunds(bankId, Double.NaN, isDeposit = true, notes = "NaN")
        assertTrue(viewModel.userMessage.first().contains("greater than zero", ignoreCase = true))

        viewModel.transferFunds(bankId, Double.POSITIVE_INFINITY, isDeposit = true, notes = "Inf")
        assertTrue(viewModel.userMessage.first().contains("greater than zero", ignoreCase = true))

        viewModel.transferFunds(bankId, -500.0, isDeposit = false, notes = "Neg")
        assertTrue(viewModel.userMessage.first().contains("greater than zero", ignoreCase = true))

        assertEquals(false, viewModel.hasMoreLedger.first())
    }
}
