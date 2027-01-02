package com.fidluc.moneymanager.feature.investments.brokers

import com.fidluc.moneymanager.core.MainDispatcherRule
import com.fidluc.moneymanager.data.database.entity.InvestmentPositionEntity
import com.fidluc.moneymanager.data.database.entity.InvestmentTradeEntity
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.IntentTag
import com.fidluc.moneymanager.data.database.model.TradeType
import com.fidluc.moneymanager.data.repository.AccountRepository
import com.fidluc.moneymanager.data.repository.InvestmentRepository
import com.fidluc.moneymanager.data.repository.TransactionRepository
import com.fidluc.moneymanager.database.BaseDatabaseTest
import com.fidluc.moneymanager.feature.accounts.AccountDetailViewMode
import com.fidluc.moneymanager.testutil.cancelViewModelsAndJoin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.util.Calendar

@OptIn(ExperimentalCoroutinesApi::class)
class BrokerDetailViewModelTest : BaseDatabaseTest() {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private lateinit var accountRepository: AccountRepository
    private lateinit var investmentRepository: InvestmentRepository
    private lateinit var transactionRepository: TransactionRepository
    private lateinit var viewModel: BrokerDetailViewModel

    private var brokerId: Long = 0L
    private var bankId: Long = 0L

    @Before
    override fun setUp() {
        super.setUp()
        accountRepository = AccountRepository(accountDao)
        investmentRepository = InvestmentRepository(
            investmentDao = investmentDao,
            investmentTradeDao = investmentTradeDao,
            ledgerDao = ledgerDao,
            accountDao = accountDao
        )
        transactionRepository = TransactionRepository(
            ledgerDao = ledgerDao,
            accountDao = accountDao,
            investmentTradeDao = investmentTradeDao,
            investmentDao = investmentDao,
            ledgerAnalyticsDao = ledgerAnalyticsDao
        )

        runBlocking {
            bankId = accountRepository.createAccount(
                name = "HDFC Bank",
                type = AccountType.ASSET,
                subType = AccountSubType.BANK
            )
            brokerId = accountRepository.createAccount(
                name = "Zerodha",
                type = AccountType.ASSET,
                subType = AccountSubType.BROKERAGE
            )
        }

        viewModel = BrokerDetailViewModel(
            brokerId = brokerId,
            accountRepository = accountRepository,
            investmentRepository = investmentRepository,
            transactionRepository = transactionRepository
        )
    }

    @After
    fun tearDownViewModel() {
        cancelViewModelsAndJoin(viewModel)
    }

    @Test
    fun defaultsToMonth_andFiltersTradesAndLedgerByPeriod() = runTest {
        val currentMonthCal = Calendar.getInstance().apply {
            set(Calendar.DAY_OF_MONTH, 10)
            set(Calendar.HOUR_OF_DAY, 12)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val prevMonthCal = (currentMonthCal.clone() as Calendar).apply {
            add(Calendar.MONTH, -1)
        }

        // Current month trade + deposit
        investmentTradeDao.insertTrade(
            InvestmentTradeEntity(
                accountId = brokerId,
                symbol = "INFY",
                companyName = "Infosys",
                assetType = "EQUITY",
                tradeType = TradeType.BUY,
                quantity = 5.0,
                entryPrice = 1500.0,
                tradeTimestamp = currentMonthCal.timeInMillis
            )
        )
        transactionRepository.recordTransfer(
            amount = 10000.0,
            fromAccountId = bankId,
            toAccountId = brokerId,
            description = "Current Month Deposit",
            timestamp = currentMonthCal.timeInMillis
        )

        // Previous month trade + deposit
        investmentTradeDao.insertTrade(
            InvestmentTradeEntity(
                accountId = brokerId,
                symbol = "TCS",
                companyName = "Tata Consultancy Services",
                assetType = "EQUITY",
                tradeType = TradeType.BUY,
                quantity = 2.0,
                entryPrice = 3800.0,
                tradeTimestamp = prevMonthCal.timeInMillis
            )
        )
        transactionRepository.recordTransfer(
            amount = 8000.0,
            fromAccountId = bankId,
            toAccountId = brokerId,
            description = "Prev Month Deposit",
            timestamp = prevMonthCal.timeInMillis
        )

        // Default is MONTH
        val initialPeriod = viewModel.periodUiState.first { it.selectedDateLabel.isNotBlank() }
        assertEquals(AccountDetailViewMode.MONTH, initialPeriod.viewMode)

        viewModel.onSelectDate(currentMonthCal.timeInMillis)
        val currTrades = viewModel.tradesUiState.first { it.isNotEmpty() }
        assertEquals(listOf("INFY"), currTrades.map { it.symbol })

        val currLedger = viewModel.ledgerUiState.first { it.isNotEmpty() }
        assertEquals(1, currLedger.size)
        assertEquals("Current Month Deposit", currLedger.single().journal.description)
        assertFalse(viewModel.hasMoreLedger.first())

        // Step back one month
        viewModel.onPreviousPeriod()
        val prevTrades = viewModel.tradesUiState.first { it.any { t -> t.symbol == "TCS" } }
        assertEquals(listOf("TCS"), prevTrades.map { it.symbol })

        val prevLedger = viewModel.ledgerUiState.first {
            it.any { j -> j.journal.description == "Prev Month Deposit" }
        }
        assertEquals(1, prevLedger.size)

        // Switch to ALL_TIME
        viewModel.setViewMode(AccountDetailViewMode.ALL_TIME)
        val allTrades = viewModel.tradesUiState.first { it.size == 2 }
        assertEquals(2, allTrades.size)
        val allLedger = viewModel.ledgerUiState.first { it.size == 2 }
        assertEquals(2, allLedger.size)
        assertEquals(
            "All Time",
            viewModel.periodUiState.first { it.viewMode == AccountDetailViewMode.ALL_TIME }.selectedDateLabel
        )
    }

    @Test
    fun dayMode_filtersToExactSelectedDay() = runTest {
        val day1 = Calendar.getInstance().apply {
            set(Calendar.DAY_OF_MONTH, 5)
            set(Calendar.HOUR_OF_DAY, 10)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val day2 = (day1.clone() as Calendar).apply {
            add(Calendar.DAY_OF_YEAR, 1)
        }

        investmentTradeDao.insertTrade(
            InvestmentTradeEntity(
                accountId = brokerId,
                symbol = "HDFCBANK",
                companyName = "HDFC Bank",
                assetType = "EQUITY",
                tradeType = TradeType.BUY,
                quantity = 3.0,
                entryPrice = 1600.0,
                tradeTimestamp = day1.timeInMillis
            )
        )
        investmentTradeDao.insertTrade(
            InvestmentTradeEntity(
                accountId = brokerId,
                symbol = "RELIANCE",
                companyName = "Reliance Industries",
                assetType = "EQUITY",
                tradeType = TradeType.BUY,
                quantity = 1.0,
                entryPrice = 2900.0,
                tradeTimestamp = day2.timeInMillis
            )
        )

        viewModel.setViewMode(AccountDetailViewMode.DAY)
        viewModel.onSelectDate(day1.timeInMillis)
        val day1Trades = viewModel.tradesUiState.first { it.any { t -> t.symbol == "HDFCBANK" } }
        assertEquals(listOf("HDFCBANK"), day1Trades.map { it.symbol })

        viewModel.onNextPeriod()
        val day2Trades = viewModel.tradesUiState.first { it.any { t -> t.symbol == "RELIANCE" } }
        assertEquals(listOf("RELIANCE"), day2Trades.map { it.symbol })
    }

    @Test
    fun loadMoreLedger_inMonthMode_doesNotChangeOrEmitLedgerState() = runTest {
        val bankId = accountRepository.createAccount(
            name = "HDFC Savings",
            type = AccountType.ASSET,
            subType = AccountSubType.BANK
        )
        val cal = Calendar.getInstance().apply {
            set(Calendar.DAY_OF_MONTH, 10)
        }
        transactionRepository.recordTransfer(
            amount = 5000.0,
            fromAccountId = bankId,
            toAccountId = brokerId,
            description = "Broker Topup",
            timestamp = cal.timeInMillis
        )

        viewModel.setViewMode(AccountDetailViewMode.MONTH)
        val emissions = mutableListOf<Int>()
        val collectJob = backgroundScope.launch(Dispatchers.Unconfined) {
            viewModel.ledgerUiState.collect { list ->
                emissions.add(list.size)
            }
        }
        try {
            viewModel.ledgerUiState.first { it.size == 1 }
            val emissionsBefore = emissions.size
            assertFalse(viewModel.hasMoreLedger.first())

            viewModel.loadMoreLedger()
            viewModel.loadMoreLedger()
            advanceUntilIdle()
            withContext(Dispatchers.Default) { delay(100L) }

            assertEquals(emissionsBefore, emissions.size)
            assertEquals(1, viewModel.ledgerUiState.value.size)
        } finally {
            collectJob.cancel()
        }
    }

    @Test
    fun tabCountsState_groupsMultiLotHoldingsAndTracksPeriodCounts() = runTest {
        val currentMonthCal = Calendar.getInstance().apply {
            set(Calendar.DAY_OF_MONTH, 12)
            set(Calendar.HOUR_OF_DAY, 11)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val prevMonthCal = (currentMonthCal.clone() as Calendar).apply {
            add(Calendar.MONTH, -1)
        }

        // Two lots of the same symbol + assetType (case/whitespace variant) -> 1 grouped holding
        investmentDao.insertPosition(
            InvestmentPositionEntity(
                accountId = brokerId,
                symbol = "INFY",
                name = "Infosys",
                assetType = "EQUITY",
                intentTag = IntentTag.LONG_TERM,
                quantity = 5.0,
                averageBuyPrice = 1500.0,
                currentPrice = 1600.0
            )
        )
        investmentDao.insertPosition(
            InvestmentPositionEntity(
                accountId = brokerId,
                symbol = " infy ",
                name = "Infosys",
                assetType = "equity",
                intentTag = IntentTag.LONG_TERM,
                quantity = 3.0,
                averageBuyPrice = 1520.0,
                currentPrice = 1600.0
            )
        )
        // Separate symbol -> total grouped count = 2
        investmentDao.insertPosition(
            InvestmentPositionEntity(
                accountId = brokerId,
                symbol = "TCS",
                name = "TCS",
                assetType = "EQUITY",
                intentTag = IntentTag.LONG_TERM,
                quantity = 1.0,
                averageBuyPrice = 3800.0,
                currentPrice = 3900.0
            )
        )

        investmentTradeDao.insertTrade(
            InvestmentTradeEntity(
                accountId = brokerId,
                symbol = "INFY",
                companyName = "Infosys",
                assetType = "EQUITY",
                tradeType = TradeType.BUY,
                quantity = 5.0,
                entryPrice = 1500.0,
                tradeTimestamp = currentMonthCal.timeInMillis
            )
        )
        investmentTradeDao.insertTrade(
            InvestmentTradeEntity(
                accountId = brokerId,
                symbol = "TCS",
                companyName = "TCS",
                assetType = "EQUITY",
                tradeType = TradeType.BUY,
                quantity = 1.0,
                entryPrice = 3800.0,
                tradeTimestamp = prevMonthCal.timeInMillis
            )
        )
        transactionRepository.recordTransfer(
            amount = 5000.0,
            fromAccountId = bankId,
            toAccountId = brokerId,
            description = "Month Deposit",
            timestamp = currentMonthCal.timeInMillis
        )
        transactionRepository.recordTransfer(
            amount = 2000.0,
            fromAccountId = bankId,
            toAccountId = brokerId,
            description = "Prev Deposit",
            timestamp = prevMonthCal.timeInMillis
        )

        viewModel.setViewMode(AccountDetailViewMode.MONTH)
        viewModel.onSelectDate(currentMonthCal.timeInMillis)
        val monthCounts = viewModel.tabCountsState.first {
            it.holdingCount == 2 && it.tradeCount == 1 && it.ledgerCount == 1
        }
        assertEquals(2, monthCounts.holdingCount)
        assertEquals(1, monthCounts.tradeCount)
        assertEquals(1, monthCounts.ledgerCount)
        assertFalse(viewModel.hasMoreLedger.first())

        viewModel.setViewMode(AccountDetailViewMode.ALL_TIME)
        val allTimeCounts = viewModel.tabCountsState.first {
            it.holdingCount == 2 && it.tradeCount == 2 && it.ledgerCount == 2
        }
        assertEquals(2, allTimeCounts.tradeCount)
        assertEquals(2, allTimeCounts.ledgerCount)
        assertFalse(viewModel.hasMoreLedger.first())
    }
}
