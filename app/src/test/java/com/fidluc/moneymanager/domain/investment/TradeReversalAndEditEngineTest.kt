package com.fidluc.moneymanager.domain.investment

import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.IntentTag
import com.fidluc.moneymanager.data.database.model.TradeStatus
import com.fidluc.moneymanager.data.database.model.TradeType
import com.fidluc.moneymanager.data.repository.TransactionRepository
import com.fidluc.moneymanager.database.BaseDatabaseTest
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TradeReversalAndEditEngineTest : BaseDatabaseTest() {

    private lateinit var securityEngine: SecurityTradeExecutionEngine
    private lateinit var swingEngine: SwingTradeLifecycleEngine
    private lateinit var reversalEngine: TradeReversalAndEditEngine
    private lateinit var transactionRepository: TransactionRepository
    private val testDispatcher = UnconfinedTestDispatcher()
    private var brokerageAccId: Long = 0

    @Before
    override fun setUp() {
        super.setUp()
        securityEngine = SecurityTradeExecutionEngine(
            investmentDao = investmentDao,
            investmentTradeDao = investmentTradeDao,
            ledgerDao = ledgerDao,
            accountDao = accountDao,
            ioDispatcher = testDispatcher
        )
        swingEngine = SwingTradeLifecycleEngine(
            investmentDao = investmentDao,
            investmentTradeDao = investmentTradeDao,
            ledgerDao = ledgerDao,
            accountDao = accountDao,
            ioDispatcher = testDispatcher
        )
        reversalEngine = TradeReversalAndEditEngine(
            investmentDao = investmentDao,
            investmentTradeDao = investmentTradeDao,
            ledgerDao = ledgerDao,
            securityTradeExecutionEngine = securityEngine,
            swingTradeLifecycleEngine = swingEngine,
            ioDispatcher = testDispatcher
        )
        transactionRepository = TransactionRepository(
            ledgerDao = ledgerDao,
            accountDao = accountDao,
            investmentTradeDao = investmentTradeDao,
            investmentDao = investmentDao,
            ioDispatcher = testDispatcher
        )

        runTest(testDispatcher) {
            brokerageAccId = accountDao.insertAccount(
                AccountEntity(
                    name = "Zerodha Demat",
                    type = AccountType.ASSET,
                    subType = AccountSubType.BROKERAGE
                )
            )
        }
    }

    @Test
    fun voidBuyTrade_recalculatesAveragePriceAndVoidsLedger() = runTest(testDispatcher) {
        val trade1Id = securityEngine.recordTradeWithDoubleEntry(
            brokerAccountId = brokerageAccId,
            symbol = "TCS",
            companyName = "Tata Consultancy Services",
            intentTag = IntentTag.LONG_TERM,
            tradeType = TradeType.BUY,
            quantity = 10.0,
            price = 100.0,
            brokerageFee = 10.0
        )
        val trade2Id = securityEngine.recordTradeWithDoubleEntry(
            brokerAccountId = brokerageAccId,
            symbol = "TCS",
            companyName = "Tata Consultancy Services",
            intentTag = IntentTag.LONG_TERM,
            tradeType = TradeType.BUY,
            quantity = 10.0,
            price = 200.0,
            brokerageFee = 20.0
        )

        val beforePos =
            investmentDao.getPositionBySymbolAndAccount("TCS", brokerageAccId, IntentTag.LONG_TERM)
        assertNotNull(beforePos)
        assertEquals(20.0, beforePos!!.quantity, 0.001)
        assertEquals(150.0, beforePos.averageBuyPrice, 0.001)

        reversalEngine.voidTrade(trade2Id, "Entered wrong price")

        val afterPos =
            investmentDao.getPositionBySymbolAndAccount("TCS", brokerageAccId, IntentTag.LONG_TERM)
        assertNotNull(afterPos)
        assertEquals(10.0, afterPos!!.quantity, 0.001)
        assertEquals(100.0, afterPos.averageBuyPrice, 0.001)

        val trade2 = investmentTradeDao.getTradeById(trade2Id)
        assertEquals(TradeStatus.CANCELLED, trade2?.tradeStatus)
        assertTrue(trade1Id > 0)
    }

    @Test
    fun voidBuyTrade_whenSharesAlreadySold_throwsAndPreservesState() = runTest(testDispatcher) {
        val buyTradeId = securityEngine.recordTradeWithDoubleEntry(
            brokerAccountId = brokerageAccId,
            symbol = "INFY",
            companyName = "Infosys",
            intentTag = IntentTag.LONG_TERM,
            tradeType = TradeType.BUY,
            quantity = 10.0,
            price = 1000.0
        )
        securityEngine.recordTradeWithDoubleEntry(
            brokerAccountId = brokerageAccId,
            symbol = "INFY",
            companyName = "Infosys",
            intentTag = IntentTag.LONG_TERM,
            tradeType = TradeType.SELL,
            quantity = 6.0,
            price = 1200.0
        )

        try {
            reversalEngine.voidTrade(buyTradeId)
            fail("Expected IllegalStateException when voiding buy with sold shares")
        } catch (expected: IllegalStateException) {
            assertTrue(expected.message?.contains("already been sold") == true)
        }

        val pos =
            investmentDao.getPositionBySymbolAndAccount("INFY", brokerageAccId, IntentTag.LONG_TERM)
        assertEquals(4.0, pos?.quantity ?: 0.0, 0.001)
    }

    @Test
    fun replaceBuyTrade_atomicallyUpdatesPositionAndBrokerageCash() = runTest(testDispatcher) {
        val originalTradeId = securityEngine.recordTradeWithDoubleEntry(
            brokerAccountId = brokerageAccId,
            symbol = "RELIANCE",
            companyName = "Reliance Industries",
            intentTag = IntentTag.LONG_TERM,
            tradeType = TradeType.BUY,
            quantity = 10.0,
            price = 100.0,
            brokerageFee = 20.0
        )

        val newTradeId = reversalEngine.replaceTrade(
            oldTradeId = originalTradeId,
            brokerAccountId = brokerageAccId,
            symbol = "RELIANCE",
            companyName = "Reliance Industries",
            assetType = "EQUITY",
            intentTag = IntentTag.LONG_TERM,
            tradeType = TradeType.BUY,
            quantity = 10.0,
            price = 120.0,
            brokerageFee = 25.0
        )

        assertTrue(newTradeId > 0 && newTradeId != originalTradeId)
        val oldTrade = investmentTradeDao.getTradeById(originalTradeId)
        assertEquals(TradeStatus.CANCELLED, oldTrade?.tradeStatus)

        val pos = investmentDao.getPositionBySymbolAndAccount(
            "RELIANCE",
            brokerageAccId,
            IntentTag.LONG_TERM
        )
        assertNotNull(pos)
        assertEquals(10.0, pos!!.quantity, 0.001)
        assertEquals(120.0, pos.averageBuyPrice, 0.001)

        val brokerageBalance =
            accountDao.observeAccountBalanceById(brokerageAccId).first()?.currentBalance ?: 0.0
        assertEquals(-1225.0, brokerageBalance, 0.01)
    }

    @Test
    fun swingTrade_openCanVoid_closedIsBlocked() = runTest(testDispatcher) {
        val openSwingId = swingEngine.recordOpenSwingTradeWithDoubleEntry(
            brokerAccountId = brokerageAccId,
            symbol = "HDFCBANK",
            companyName = "HDFC Bank",
            quantity = 5.0,
            entryPrice = 1600.0
        )
        val closedSwingId = swingEngine.recordOpenSwingTradeWithDoubleEntry(
            brokerAccountId = brokerageAccId,
            symbol = "ICICIBANK",
            companyName = "ICICI Bank",
            quantity = 5.0,
            entryPrice = 1100.0
        )
        swingEngine.closeSwingTradeWithDoubleEntry(
            tradeId = closedSwingId,
            exitPrice = 1200.0
        )

        reversalEngine.voidTrade(openSwingId)
        assertEquals(
            TradeStatus.CANCELLED,
            investmentTradeDao.getTradeById(openSwingId)?.tradeStatus
        )

        try {
            reversalEngine.voidTrade(closedSwingId)
            fail("Expected IllegalStateException for closed swing trade")
        } catch (expected: IllegalStateException) {
            assertTrue(expected.message?.contains("Closed swing trades") == true)
        }
    }

    @Test
    fun transactionRepository_voidAndDelete_syncTradeAndPosition() = runTest(testDispatcher) {
        val t1 = securityEngine.recordTradeWithDoubleEntry(
            brokerAccountId = brokerageAccId,
            symbol = "WIPRO",
            companyName = "Wipro",
            intentTag = IntentTag.LONG_TERM,
            tradeType = TradeType.BUY,
            quantity = 10.0,
            price = 400.0
        )
        val t2 = securityEngine.recordTradeWithDoubleEntry(
            brokerAccountId = brokerageAccId,
            symbol = "WIPRO",
            companyName = "Wipro",
            intentTag = IntentTag.LONG_TERM,
            tradeType = TradeType.BUY,
            quantity = 10.0,
            price = 500.0
        )

        val trade2JournalId = investmentTradeDao.getTradeById(t2)!!.journalId!!
        transactionRepository.voidTransaction(trade2JournalId, "Ledger void")

        val afterVoidPos = investmentDao.getPositionBySymbolAndAccount(
            "WIPRO",
            brokerageAccId,
            IntentTag.LONG_TERM
        )
        assertEquals(10.0, afterVoidPos?.quantity ?: 0.0, 0.001)
        assertEquals(400.0, afterVoidPos?.averageBuyPrice ?: 0.0, 0.001)
        assertEquals(TradeStatus.CANCELLED, investmentTradeDao.getTradeById(t2)?.tradeStatus)

        val trade1JournalId = investmentTradeDao.getTradeById(t1)!!.journalId!!
        transactionRepository.deleteTransaction(trade1JournalId)

        assertNull(investmentTradeDao.getTradeById(t1))
        assertNull(
            investmentDao.getPositionBySymbolAndAccount(
                "WIPRO",
                brokerageAccId,
                IntentTag.LONG_TERM
            )
        )
        assertTrue(
            ledgerDao.observeRecentTransactions(10).first()
                .none { it.journal.id == trade1JournalId })
    }

    @Test
    fun replaceTrade_withNonFinitePrice_throwsWithoutVoidingOriginalTrade() =
        runTest(testDispatcher) {
            val originalTradeId = securityEngine.recordTradeWithDoubleEntry(
                brokerAccountId = brokerageAccId,
                symbol = "MARUTI",
                companyName = "Maruti Suzuki",
                intentTag = IntentTag.LONG_TERM,
                tradeType = TradeType.BUY,
                quantity = 2.0,
                price = 10_000.0
            )

            try {
                reversalEngine.replaceTrade(
                    oldTradeId = originalTradeId,
                    brokerAccountId = brokerageAccId,
                    symbol = "MARUTI",
                    companyName = "Maruti Suzuki",
                    assetType = "EQUITY",
                    intentTag = IntentTag.LONG_TERM,
                    tradeType = TradeType.BUY,
                    quantity = 2.0,
                    price = Double.NaN
                )
                fail("Expected IllegalArgumentException for NaN price")
            } catch (_: IllegalArgumentException) {
                // Expected exception
            }

            val stillActive = checkNotNull(investmentTradeDao.getTradeById(originalTradeId)) {
                "Original trade should remain intact after invalid replacement input"
            }
            assertTrue(stillActive.tradeStatus != TradeStatus.CANCELLED)
        }
}
