package com.fidluc.moneymanager.feature.investments.portfolio

import androidx.lifecycle.viewModelScope
import com.fidluc.moneymanager.core.MainDispatcherRule
import com.fidluc.moneymanager.data.database.entity.InvestmentPositionEntity
import com.fidluc.moneymanager.data.database.entity.InvestmentTradeEntity
import com.fidluc.moneymanager.data.database.entity.JournalEntryEntity
import com.fidluc.moneymanager.data.database.entity.LedgerEntryEntity
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.EntryType
import com.fidluc.moneymanager.data.database.model.IntentTag
import com.fidluc.moneymanager.data.database.model.TradeStatus
import com.fidluc.moneymanager.data.database.model.TradeType
import com.fidluc.moneymanager.data.repository.AccountRepository
import com.fidluc.moneymanager.data.repository.InvestmentRepository
import com.fidluc.moneymanager.database.BaseDatabaseTest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class StockDetailViewModelTest : BaseDatabaseTest() {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private lateinit var accountRepo: AccountRepository
    private lateinit var investmentRepo: InvestmentRepository
    private lateinit var viewModel: StockDetailViewModel

    private var brokerId: Long = 0L
    private var bankId: Long = 0L

    @Before
    override fun setUp() {
        super.setUp()
        accountRepo = AccountRepository(accountDao, Dispatchers.Unconfined)
        investmentRepo =
            InvestmentRepository(investmentDao, investmentTradeDao, ledgerDao, accountDao)

        runBlocking {
            bankId = accountRepo.createAccount("HDFC Bank", AccountType.ASSET, AccountSubType.BANK)
            brokerId =
                accountRepo.createAccount("Zerodha", AccountType.ASSET, AccountSubType.BROKERAGE)
            investmentDao.insertPosition(
                InvestmentPositionEntity(
                    accountId = brokerId,
                    symbol = "INFY",
                    name = "Infosys Ltd",
                    assetType = "EQUITY",
                    quantity = 10.0,
                    averageBuyPrice = 1_500.0,
                    currentPrice = 1_600.0,
                    intentTag = IntentTag.LONG_TERM
                )
            )
        }

        viewModel = StockDetailViewModel(
            symbol = "INFY",
            investmentRepository = investmentRepo,
            accountRepository = accountRepo,
            assetType = "EQUITY"
        )
    }

    @After
    override fun tearDown() {
        runBlocking {
            viewModel.viewModelScope.coroutineContext[Job]?.cancelAndJoin()
        }
        super.tearDown()
    }

    @Test
    fun uiState_loadsHoldingBrokersAndBanks() = runTest {
        val state = viewModel.uiState.first { it.holding != null }
        assertNotNull(state.holding)
        assertEquals("INFY", state.holding?.symbol)
        assertEquals(10.0, state.holding?.totalQuantity ?: 0.0, 0.001)
        assertEquals(1, state.brokerAccounts.size)
        assertEquals(1, state.bankAccounts.size)
    }

    @Test
    fun updateLtpAndRecordDividend_updateHoldingAndEmitMessages() = runTest {
        viewModel.uiState.first { it.holding != null }

        viewModel.updateLtp(1_750.0)
        assertTrue(viewModel.userMessage.first().contains("1750", ignoreCase = true))
        val updated = viewModel.uiState.first { it.holding?.currentPrice == 1_750.0 }
        assertEquals(1_750.0, updated.holding?.currentPrice ?: 0.0, 0.001)

        viewModel.recordDividend(
            brokerAccountId = brokerId,
            destinationBankAccountId = bankId,
            grossAmount = 500.0,
            taxWithheld = 50.0,
            notes = "Interim dividend"
        )
        assertTrue(viewModel.userMessage.first().contains("Dividend", ignoreCase = true))
    }

    @Test
    fun updateHoldingDetails_renamesSymbolAndUpdatesPrice() = runTest {
        viewModel.uiState.first { it.holding != null }

        viewModel.updateHoldingDetails(
            newSymbol = "infy2",
            newName = "Infosys ADR",
            newAssetType = "EQUITY",
            newCurrentPrice = 1_800.0,
            newAverageBuyPrice = 1_550.0
        )
        assertTrue(viewModel.userMessage.first().contains("INFY2", ignoreCase = true))
        val renamed = viewModel.uiState.first { it.holding?.symbol == "INFY2" }
        assertEquals(1_800.0, renamed.holding?.currentPrice ?: 0.0, 0.001)
    }

    @Test
    fun uiState_computesRealizedPnlDividendsAndHasLinkedTrades() = runTest {
        investmentTradeDao.insertTrade(
            InvestmentTradeEntity(
                accountId = brokerId,
                symbol = "INFY",
                companyName = "Infosys Ltd",
                assetType = "EQUITY",
                intentTag = IntentTag.LONG_TERM,
                tradeType = TradeType.SELL,
                tradeTimestamp = 10_000L,
                exitTimestamp = 10_000L,
                quantity = 2.0,
                entryPrice = 1_500.0,
                exitPrice = 1_650.0,
                totalCharges = 20.0,
                grossPnl = 300.0,
                netPnl = 280.0,
                tradeStatus = TradeStatus.CLOSED
            )
        )
        viewModel.recordDividend(
            brokerAccountId = brokerId,
            destinationBankAccountId = bankId,
            grossAmount = 200.0,
            taxWithheld = 0.0,
            notes = "Final dividend"
        )
        viewModel.userMessage.first()

        val state = viewModel.uiState.first { it.hasLinkedTrades && it.totalDividends > 0.0 }
        assertTrue(state.hasLinkedTrades)
        assertEquals(280.0, state.realizedPnl, 0.001)
        assertEquals(200.0, state.totalDividends, 0.001)
        // Unrealized = 10 * (1600 - 1500) = 1000; Total = 1000 + 280 + 200 = 1480
        assertEquals(1_480.0, state.totalReturn, 0.001)
    }

    @Test
    fun convertToSwingTrade_filtersStrictlyBySymbolAndAssetType() = runTest {
        investmentDao.insertPosition(
            InvestmentPositionEntity(
                accountId = brokerId,
                symbol = "INFY",
                name = "Infosys Fund",
                assetType = "MUTUAL_FUND",
                quantity = 2.0,
                averageBuyPrice = 1_500.0,
                currentPrice = 1_600.0,
                intentTag = IntentTag.LONG_TERM
            )
        )
        viewModel.uiState.first { it.holding?.assetType == "EQUITY" }

        assertTrue(viewModel.convertToSwingTrade())
        viewModel.convertedToSwingEvent.first()

        val remaining = investmentDao.getPositionsBySymbol("INFY")
        assertEquals(1, remaining.size)
        assertEquals("MUTUAL_FUND", remaining.first().assetType)
    }

    @Test
    fun orphanedDividends_scopedBySingleAssetTypeAndBlockedWhenAmbiguous() = runTest {
        val dividendIncomeId = accountRepo.createAccount(
            "Dividend Income",
            AccountType.INCOME,
            AccountSubType.INCOME_CATEGORY
        )
        val journalId = ledgerDao.insertJournalEntry(
            JournalEntryEntity(
                timestamp = 20_000L,
                description = "Exited dividend"
            )
        )
        ledgerDao.insertLedgerEntries(
            listOf(
                LedgerEntryEntity(
                    journalId = journalId,
                    accountId = bankId,
                    entryType = EntryType.DEBIT,
                    amount = 250.0,
                    notes = "Net Dividend"
                ),
                LedgerEntryEntity(
                    journalId = journalId,
                    accountId = dividendIncomeId,
                    entryType = EntryType.CREDIT,
                    amount = 250.0,
                    notes = "Gross Dividend from EXITSYM"
                )
            )
        )
        investmentTradeDao.insertTrade(
            InvestmentTradeEntity(
                accountId = brokerId,
                symbol = "EXITSYM",
                companyName = "Exit Corp",
                assetType = "EQUITY",
                intentTag = IntentTag.LONG_TERM,
                tradeType = TradeType.SELL,
                tradeTimestamp = 15_000L,
                exitTimestamp = 15_000L,
                quantity = 5.0,
                entryPrice = 100.0,
                exitPrice = 120.0,
                totalCharges = 0.0,
                grossPnl = 100.0,
                netPnl = 100.0,
                tradeStatus = TradeStatus.CLOSED
            )
        )

        val equityVm = StockDetailViewModel("EXITSYM", investmentRepo, accountRepo, "EQUITY")
        val etfVm = StockDetailViewModel("EXITSYM", investmentRepo, accountRepo, "ETF")
        try {
            val equityState = equityVm.uiState.first { !it.isLoading && it.hasLinkedTrades }
            assertEquals(250.0, equityState.totalDividends, 0.001)

            val etfState = etfVm.uiState.first { !it.isLoading }
            assertFalse(etfState.hasLinkedTrades)
            assertTrue(etfState.trades.isEmpty())
            assertEquals(0.0, etfState.realizedPnl, 0.001)
            assertEquals(0.0, etfState.totalDividends, 0.001)

            // Introduce a second asset type for the same symbol; orphaned dividend becomes ambiguous.
            investmentDao.insertPosition(
                InvestmentPositionEntity(
                    accountId = brokerId,
                    symbol = "EXITSYM",
                    name = "Exit Fund",
                    assetType = "MUTUAL_FUND",
                    quantity = 1.0,
                    averageBuyPrice = 100.0,
                    currentPrice = 110.0,
                    intentTag = IntentTag.LONG_TERM
                )
            )
            investmentRepo.observeAggregatedHoldings(
                brokerAccountId = null,
                assetTypes = listOf("EQUITY", "MUTUAL_FUND", "ETF")
            ).first { list -> list.any { it.symbol == "EXITSYM" && it.assetType == "MUTUAL_FUND" } }

            val ambiguousState =
                equityVm.uiState.first { !it.isLoading && it.totalDividends == 0.0 }
            assertEquals(0.0, ambiguousState.totalDividends, 0.001)

            val leakedEtfState = withTimeoutOrNull(200L) {
                etfVm.uiState.first {
                    it.holding != null ||
                            it.hasLinkedTrades ||
                            it.trades.isNotEmpty() ||
                            it.realizedPnl != 0.0 ||
                            it.totalDividends != 0.0
                }
            }
            assertNull(leakedEtfState)
            val etfAfterSecondType = etfVm.uiState.value
            assertNull(etfAfterSecondType.holding)
            assertFalse(etfAfterSecondType.hasLinkedTrades)
            assertTrue(etfAfterSecondType.trades.isEmpty())
            assertEquals(0.0, etfAfterSecondType.realizedPnl, 0.001)
            assertEquals(0.0, etfAfterSecondType.totalDividends, 0.001)
        } finally {
            equityVm.viewModelScope.coroutineContext[Job]?.cancelAndJoin()
            etfVm.viewModelScope.coroutineContext[Job]?.cancelAndJoin()
        }
    }
}
