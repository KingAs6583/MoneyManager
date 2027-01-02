package com.fidluc.moneymanager.domain.investment

import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.EntryType
import com.fidluc.moneymanager.data.database.model.TradeStatus
import com.fidluc.moneymanager.database.BaseDatabaseTest
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SwingTradeLifecycleEngineTest : BaseDatabaseTest() {

    private lateinit var engine: SwingTradeLifecycleEngine
    private val testDispatcher = UnconfinedTestDispatcher()
    private var brokerAccountId: Long = 0

    @Before
    override fun setUp() {
        super.setUp()
        engine = SwingTradeLifecycleEngine(
            investmentDao = investmentDao,
            investmentTradeDao = investmentTradeDao,
            ledgerDao = ledgerDao,
            accountDao = accountDao,
            ioDispatcher = testDispatcher
        )

        runTest(testDispatcher) {
            brokerAccountId = accountDao.insertAccount(
                AccountEntity(
                    name = "Angel One Trading Account",
                    type = AccountType.ASSET,
                    subType = AccountSubType.BROKERAGE
                )
            )
        }
    }

    @Test
    fun recordOpenSwingTrade_createsDoubleEntryAndOpenTradeRecord() = runTest(testDispatcher) {
        val tradeId = engine.recordOpenSwingTradeWithDoubleEntry(
            brokerAccountId = brokerAccountId,
            symbol = "TATAMOTORS",
            companyName = "Tata Motors Ltd",
            quantity = 50.0,
            entryPrice = 900.0,
            brokerageFee = 20.0,
            stt = 45.0,
            stampDuty = 5.0,
            exchangeCharges = 2.0,
            gst = 4.5,
            notes = "Breakout setup"
        )

        assertTrue(tradeId > 0)
        val trade = investmentTradeDao.getTradeById(tradeId)
        assertNotNull(trade)
        assertEquals("TATAMOTORS", trade?.symbol)
        assertEquals(50.0, trade?.quantity ?: 0.0, 0.001)
        assertEquals(900.0, trade?.entryPrice ?: 0.0, 0.001)
        assertEquals(TradeStatus.OPEN, trade?.tradeStatus)

        // Base cost = 45000, charges = 76.5, Total outflow = 45076.5
        val journals = ledgerDao.observeRecentTransactions(5).first()
        assertEquals(1, journals.size)
        val legs = ledgerDao.getLedgerEntriesByJournalId(journals[0].journal.id)
        val creditBrokerLeg = legs.find { it.entryType == EntryType.CREDIT }
        assertEquals(45076.5, creditBrokerLeg?.amount ?: 0.0, 0.001)
    }

    @Test
    fun closeSwingTrade_fullExitWithProfit_calculatesRealizedPnlAndRecordsClosure() =
        runTest(testDispatcher) {
            val tradeId = engine.recordOpenSwingTradeWithDoubleEntry(
                brokerAccountId = brokerAccountId,
                symbol = "BEL",
                companyName = "Bharat Electronics Ltd",
                quantity = 100.0,
                entryPrice = 280.0
            )

            // Close full 100 shares @ 320 -> Profit = (320 - 280) * 100 = 4000
            engine.closeSwingTradeWithDoubleEntry(
                tradeId = tradeId,
                exitPrice = 320.0,
                exitBrokerage = 20.0,
                exitStt = 32.0
            )

            val closedTrade = investmentTradeDao.getTradeById(tradeId)
            assertEquals(TradeStatus.CLOSED, closedTrade?.tradeStatus)
            assertEquals(320.0, closedTrade?.exitPrice ?: 0.0, 0.001)
            assertEquals(4000.0, closedTrade?.grossPnl ?: 0.0, 0.001)
        }

    @Test
    fun closeSwingTrade_partialExit_updatesRemainingQuantityAndCreatesClosedSlice() =
        runTest(testDispatcher) {
            val tradeId = engine.recordOpenSwingTradeWithDoubleEntry(
                brokerAccountId = brokerAccountId,
                symbol = "IRCTC",
                companyName = "IRCTC Ltd",
                quantity = 50.0,
                entryPrice = 1000.0
            )

            // Close 20 shares @ 1100
            engine.closeSwingTradeWithDoubleEntry(
                tradeId = tradeId,
                exitQuantity = 20.0,
                exitPrice = 1100.0
            )

            val remainingTrade = investmentTradeDao.getTradeById(tradeId)
            assertEquals(TradeStatus.OPEN, remainingTrade?.tradeStatus)
            assertEquals(30.0, remainingTrade?.quantity ?: 0.0, 0.001)

            val allTrades = investmentTradeDao.observeTradesBySymbol("IRCTC").first()
            val closedSlice = allTrades.find { it.tradeStatus == TradeStatus.CLOSED }
            assertNotNull(closedSlice)
            assertEquals(20.0, closedSlice?.quantity ?: 0.0, 0.001)
            assertEquals(2000.0, closedSlice?.grossPnl ?: 0.0, 0.001)
        }

    @Test
    fun closeSwingTrade_invalidQuantity_throwsIllegalArgumentException() = runTest(testDispatcher) {
        val tradeId = engine.recordOpenSwingTradeWithDoubleEntry(
            brokerAccountId = brokerAccountId,
            symbol = "WIPRO",
            companyName = "Wipro Ltd",
            quantity = 10.0,
            entryPrice = 450.0
        )

        try {
            engine.closeSwingTradeWithDoubleEntry(
                tradeId = tradeId,
                exitQuantity = 20.0,
                exitPrice = 500.0
            )
            fail("Expected IllegalArgumentException for overselling swing trade")
        } catch (_: IllegalArgumentException) {
            // Expected exception
        }
    }

    @Test
    fun convertHoldingToSwingTrade_filtersByAssetType_convertsOnlyMatchingHolding() =
        runTest(testDispatcher) {
            val equityPosId = investmentDao.insertPosition(
                com.fidluc.moneymanager.data.database.entity.InvestmentPositionEntity(
                    accountId = brokerAccountId,
                    symbol = "SOL",
                    name = "Solar Corp",
                    assetType = "EQUITY",
                    intentTag = com.fidluc.moneymanager.data.database.model.IntentTag.LONG_TERM,
                    quantity = 10.0,
                    averageBuyPrice = 100.0,
                    currentPrice = 110.0
                )
            )
            val cryptoPosId = investmentDao.insertPosition(
                com.fidluc.moneymanager.data.database.entity.InvestmentPositionEntity(
                    accountId = brokerAccountId,
                    symbol = "SOL",
                    name = "Solana",
                    assetType = "CRYPTO",
                    intentTag = com.fidluc.moneymanager.data.database.model.IntentTag.LONG_TERM,
                    quantity = 5.0,
                    averageBuyPrice = 12000.0,
                    currentPrice = 13500.0
                )
            )

            val convertedCount = engine.convertHoldingToSwingTrade(
                symbol = "SOL",
                assetType = "CRYPTO"
            )
            assertEquals(1, convertedCount)

            val equityAfter = investmentDao.getPositionById(equityPosId)
            val cryptoAfter = investmentDao.getPositionById(cryptoPosId)
            assertNotNull("Non-matching EQUITY position must remain untouched", equityAfter)
            assertEquals(
                com.fidluc.moneymanager.data.database.model.IntentTag.LONG_TERM,
                equityAfter!!.intentTag
            )
            org.junit.Assert.assertNull(
                "Converted CRYPTO position should be deleted and replaced by an open swing trade",
                cryptoAfter
            )
            val trades = investmentTradeDao.observeTradesBySymbol("SOL").first()
            assertEquals(1, trades.size)
            assertEquals("CRYPTO", trades[0].assetType)
            assertEquals(
                com.fidluc.moneymanager.data.database.model.IntentTag.TRADING,
                trades[0].intentTag
            )
            assertEquals(TradeStatus.OPEN, trades[0].tradeStatus)
        }

    @Test(expected = IllegalArgumentException::class)
    fun closeSwingTrade_rejectsInfiniteExitPrice() = runTest(testDispatcher) {
        val tradeId = engine.recordOpenSwingTradeWithDoubleEntry(
            brokerAccountId = brokerAccountId,
            symbol = "INFY",
            companyName = "Infosys Ltd",
            quantity = 5.0,
            entryPrice = 1500.0
        )
        engine.closeSwingTradeWithDoubleEntry(
            tradeId = tradeId,
            exitPrice = Double.POSITIVE_INFINITY
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun recordCompletedSwingTrade_rejectsNegativeCharges() = runTest(testDispatcher) {
        engine.recordCompletedSwingTradeWithDoubleEntry(
            brokerAccountId = brokerAccountId,
            symbol = "TCS",
            companyName = "TCS Ltd",
            quantity = 5.0,
            entryPrice = 3000.0,
            exitPrice = 3200.0,
            entryTimestamp = 1_000L,
            exitTimestamp = 2_000L,
            totalCharges = -10.0
        )
    }
}
