package com.fidluc.moneymanager.domain.investment

import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.EntryType
import com.fidluc.moneymanager.data.database.model.IntentTag
import com.fidluc.moneymanager.data.database.model.TradeType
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
class SecurityTradeExecutionEngineTest : BaseDatabaseTest() {

    private lateinit var engine: SecurityTradeExecutionEngine
    private val testDispatcher = UnconfinedTestDispatcher()
    private var brokerageAccId: Long = 0

    @Before
    override fun setUp() {
        super.setUp()
        engine = SecurityTradeExecutionEngine(
            investmentDao = investmentDao,
            investmentTradeDao = investmentTradeDao,
            ledgerDao = ledgerDao,
            accountDao = accountDao,
            ioDispatcher = testDispatcher
        )

        runTest(testDispatcher) {
            brokerageAccId = accountDao.insertAccount(
                AccountEntity(
                    name = "Zerodha Trading Account",
                    type = AccountType.ASSET,
                    subType = AccountSubType.BROKERAGE
                )
            )
        }
    }

    @Test
    fun buySecurity_createsDoubleEntryLegs_andUpdatesPositionAveragePrice() =
        runTest(testDispatcher) {
            val posId = engine.buySecurityFromBrokerageWallet(
                brokerageAccountId = brokerageAccId,
                symbol = "INFY",
                name = "Infosys Ltd",
                intentTag = IntentTag.LONG_TERM,
                quantity = 10.0,
                buyPrice = 1500.0,
                brokerageFee = 20.0,
                taxes = 15.0
            )

            assertTrue(posId > 0)
            val position = investmentDao.getPositionById(posId)
            assertNotNull(position)
            assertEquals("INFY", position?.symbol)
            assertEquals(10.0, position?.quantity ?: 0.0, 0.001)
            assertEquals(1500.0, position?.averageBuyPrice ?: 0.0, 0.001)

            val journals = ledgerDao.observeRecentTransactions(10).first()
            assertEquals(1, journals.size)
            val legs = ledgerDao.getLedgerEntriesByJournalId(journals[0].journal.id)
            val creditLeg = legs.find { it.entryType == EntryType.CREDIT }
            assertEquals(15035.0, creditLeg?.amount ?: 0.0, 0.001)

            val debitHoldingLeg =
                legs.find { it.entryType == EntryType.DEBIT && it.amount == 15000.0 }
            assertNotNull(debitHoldingLeg)

            engine.buySecurityFromBrokerageWallet(
                brokerageAccountId = brokerageAccId,
                symbol = "INFY",
                name = "Infosys Ltd",
                intentTag = IntentTag.LONG_TERM,
                quantity = 10.0,
                buyPrice = 1700.0
            )

            val updatedPosition = investmentDao.getPositionById(posId)
            assertEquals(20.0, updatedPosition?.quantity ?: 0.0, 0.001)
            assertEquals(1600.0, updatedPosition?.averageBuyPrice ?: 0.0, 0.001)
        }

    @Test
    fun buySecurity_withFrictionalBrokerageCharges_splitsGoldRuleCorrectly() =
        runTest(testDispatcher) {
            engine.buySecurityFromBrokerageWallet(
                brokerageAccountId = brokerageAccId,
                symbol = "TCS",
                name = "Tata Consultancy Services",
                quantity = 5.0,
                buyPrice = 3500.0,
                brokerageFee = 50.0,
                taxes = 35.0
            )

            val journals = ledgerDao.observeRecentTransactions(10).first()
            val legs = ledgerDao.getLedgerEntriesByJournalId(journals[0].journal.id)

            val baseHoldingLeg = legs.find { it.notes.startsWith("Cost Basis") }
            assertEquals(17500.0, baseHoldingLeg?.amount ?: 0.0, 0.001)

            val feeLeg = legs.find { it.notes == "Brokerage Fee" }
            assertEquals(50.0, feeLeg?.amount ?: 0.0, 0.001)

            val taxLeg = legs.find { it.notes.contains("STT") || it.notes.contains("Taxes") }
            assertEquals(35.0, taxLeg?.amount ?: 0.0, 0.001)
        }

    @Test
    fun sellSecurity_fullLiquidation_calculatesRealizedPnlAndClosesPosition() =
        runTest(testDispatcher) {
            val posId = engine.buySecurityFromBrokerageWallet(
                brokerageAccountId = brokerageAccId,
                symbol = "RELIANCE",
                name = "Reliance Industries",
                intentTag = IntentTag.LONG_TERM,
                quantity = 10.0,
                buyPrice = 2400.0
            )

            val journalId = engine.sellSecurityToBrokerageWallet(
                positionId = posId,
                sharesToSell = 10.0,
                sellPrice = 2600.0,
                brokerageFee = 25.0,
                taxes = 15.0,
                destinationAccountId = brokerageAccId
            )

            assertTrue(journalId > 0)
            // Position was completely liquidated so it was deleted
            val closedPos = investmentDao.getPositionById(posId)
            assertTrue(closedPos == null || closedPos.quantity == 0.0)

            // Verify Realized Capital Gain in Ledger legs
            val legs = ledgerDao.getLedgerEntriesByJournalId(journalId)
            val gainLeg = legs.find { it.notes == "Realized Capital Gain" }
            assertNotNull(gainLeg)
            assertEquals(2000.0, gainLeg?.amount ?: 0.0, 0.001)
        }

    @Test
    fun sellSecurity_partialSale_updatesRemainingPositionQuantityAccurately() =
        runTest(testDispatcher) {
            val posId = engine.buySecurityFromBrokerageWallet(
                brokerageAccountId = brokerageAccId,
                symbol = "HDFCBANK",
                name = "HDFC Bank Ltd",
                quantity = 100.0,
                buyPrice = 1400.0
            )

            engine.sellSecurityToBrokerageWallet(
                positionId = posId,
                sharesToSell = 40.0,
                sellPrice = 1500.0,
                destinationAccountId = brokerageAccId
            )

            val remainingPos = investmentDao.getPositionById(posId)
            assertEquals(60.0, remainingPos?.quantity ?: 0.0, 0.001)
            assertEquals(1400.0, remainingPos?.averageBuyPrice ?: 0.0, 0.001)
        }

    @Test
    fun sellSecurity_insufficientQuantity_throwsIllegalArgumentException() =
        runTest(testDispatcher) {
            val posId = engine.buySecurityFromBrokerageWallet(
                brokerageAccountId = brokerageAccId,
                symbol = "SBIN",
                name = "State Bank of India",
                quantity = 10.0,
                buyPrice = 600.0
            )

            try {
                engine.sellSecurityToBrokerageWallet(
                    positionId = posId,
                    sharesToSell = 15.0,
                    sellPrice = 650.0,
                    destinationAccountId = brokerageAccId
                )
                fail("Expected IllegalArgumentException when attempting to oversell position")
            } catch (_: IllegalArgumentException) {
                // Expected exception
            }

            val pos = investmentDao.getPositionById(posId)
            assertEquals(10.0, pos?.quantity ?: 0.0, 0.001)
        }

    @Test(expected = IllegalArgumentException::class)
    fun buySecurity_rejectsNaNQuantity() = runTest(testDispatcher) {
        engine.buySecurityFromBrokerageWallet(
            brokerageAccountId = brokerageAccId,
            symbol = "BADQTY",
            name = "Invalid Qty",
            quantity = Double.NaN,
            buyPrice = 100.0
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun recordTrade_rejectsNegativeBrokerageFee() = runTest(testDispatcher) {
        engine.recordTradeWithDoubleEntry(
            brokerAccountId = brokerageAccId,
            symbol = "BADFEE",
            companyName = "Invalid Fee",
            tradeType = TradeType.BUY,
            quantity = 10.0,
            price = 100.0,
            brokerageFee = -5.0
        )
    }
}
