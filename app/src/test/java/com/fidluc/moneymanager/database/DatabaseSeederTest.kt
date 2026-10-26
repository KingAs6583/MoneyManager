package com.fidluc.moneymanager.database

import com.fidluc.moneymanager.data.database.DatabaseSeeder
import com.fidluc.moneymanager.data.database.model.IntentTag
import com.fidluc.moneymanager.data.database.model.TradeStatus
import com.fidluc.moneymanager.data.repository.InvestmentRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Ignore
import org.junit.Test

/**
 * Verification test suite for [DatabaseSeeder] asserting complete database integrity,
 * multi-broker portfolio aggregation, swing trade metrics, and double-entry ledger balance.
 */
@Ignore("Seeder test ignored per user instruction")
class DatabaseSeederTest : BaseDatabaseTest() {

    private lateinit var investmentRepository: InvestmentRepository

    override fun setUp() {
        super.setUp()
        investmentRepository = InvestmentRepository(
            investmentDao = investmentDao,
            investmentTradeDao = investmentTradeDao,
            ledgerDao = ledgerDao,
            accountDao = accountDao,
            ioDispatcher = Dispatchers.Unconfined
        )
    }

    @Test
    fun seedDatabase_populatesAllAccountsAndBalancesCleanly() = runBlocking {
        // Execute master seed
        DatabaseSeeder.seedDatabase(db.openHelper.writableDatabase)

        // 1. Verify Accounts
        val accounts = accountDao.getAllAccounts()
        assertTrue("Expected at least 25 accounts seeded", accounts.size >= 25)

        val zerodha = accountDao.getAccountByName("Zerodha Brokerage Vault")
        assertNotNull("Zerodha Brokerage Vault account must exist", zerodha)

        val groww = accountDao.getAccountByName("Groww Brokerage Account")
        assertNotNull("Groww Brokerage Account must exist", groww)

        // 2. Verify Double-Entry Balance for EVERY Journal Entry
        val cursor = db.openHelper.writableDatabase.query(
            """
            SELECT journal_id,
                   ROUND(SUM(CASE WHEN entry_type = 'DEBIT' THEN amount ELSE 0 END), 2) AS debits,
                   ROUND(SUM(CASE WHEN entry_type = 'CREDIT' THEN amount ELSE 0 END), 2) AS credits
            FROM ledger_entries
            GROUP BY journal_id
            HAVING ABS(debits - credits) > 0.001
            """.trimIndent()
        )
        val unbalancedCount = cursor.count
        cursor.close()
        assertEquals(
            "Double-entry invariant violated: all journal entries must balance debits == credits",
            0,
            unbalancedCount
        )
    }

    @Test
    fun seedDatabase_populatesMultiBrokerSecuritiesAndAggregatesCorrectly() = runBlocking {
        DatabaseSeeder.seedDatabase(db.openHelper.writableDatabase)

        val positions = investmentDao.observeAllPositions().first()
        assertTrue("Expected at least 7 positions seeded", positions.size >= 7)

        // Verify scrip aggregation combining Zerodha + Groww for RELIANCE
        val aggregatedList = investmentRepository.observeAggregatedHoldings().first()
        val relianceHolding = aggregatedList.find { it.symbol == "RELIANCE" }
        assertNotNull("RELIANCE holding must exist in aggregated portfolio", relianceHolding)

        // 30 shares @ 2400 (Zerodha) + 20 shares @ 2500 (Groww) = 50 shares @ 2440 weighted average
        assertEquals(50.0, relianceHolding!!.totalQuantity, 0.001)
        assertEquals(2440.0, relianceHolding.weightedAveragePrice, 0.01)
        assertEquals(122000.0, relianceHolding.totalInvestedAmount, 0.01)
        assertEquals(142500.0, relianceHolding.currentMarketValue, 0.01)
        assertEquals(20500.0, relianceHolding.unrealizedPnl, 0.01)
        assertEquals(2, relianceHolding.brokerBadges.size)

        // Verify mutual fund positions
        val mutualFunds =
            investmentDao.observePositionsByAssetType("MUTUAL_FUND", IntentTag.LONG_TERM).first()
        assertEquals(2, mutualFunds.size)
        assertTrue(mutualFunds.any { it.symbol == "PARAG_PARIKH" })
        assertTrue(mutualFunds.any { it.symbol == "HDFC_MIDCAP" })
    }

    @Test
    fun seedDatabase_populatesSwingTradesAndCalculatesAccuratePnl() = runBlocking {
        DatabaseSeeder.seedDatabase(db.openHelper.writableDatabase)

        val swingTrades = investmentTradeDao.observeSwingTrades().first()
        assertEquals(3, swingTrades.size)

        val winnerTrade = swingTrades.find { it.symbol == "TATASTEEL" }
        assertNotNull(winnerTrade)
        assertEquals(TradeStatus.CLOSED, winnerTrade!!.tradeStatus)
        assertEquals(5000.0, winnerTrade.grossPnl, 0.01)
        assertEquals(101.89, winnerTrade.totalCharges, 0.01)
        assertEquals(4898.11, winnerTrade.netPnl, 0.01)

        val loserTrade = swingTrades.find { it.symbol == "PAYTM" }
        assertNotNull(loserTrade)
        assertEquals(TradeStatus.CLOSED, loserTrade!!.tradeStatus)
        assertEquals(-2000.0, loserTrade.grossPnl, 0.01)
        assertEquals(85.50, loserTrade.totalCharges, 0.01)
        assertEquals(-2085.50, loserTrade.netPnl, 0.01)

        val openTrade = swingTrades.find { it.symbol == "SBIN" }
        assertNotNull(openTrade)
        assertEquals(TradeStatus.OPEN, openTrade!!.tradeStatus)
        assertEquals(0.0, openTrade.netPnl, 0.01)

        val allTrades = investmentTradeDao.observeAllTrades().first()
        val orderBook = allTrades.filter { it.intentTag == IntentTag.LONG_TERM }
        assertTrue("Expected order book trades for delivery executions", orderBook.size >= 6)
    }

    @Test
    fun resetDatabase_isIdempotentAndReseedsCleanly() = runBlocking {
        // First run
        DatabaseSeeder.seedDatabase(db.openHelper.writableDatabase)
        val initialAccounts = accountDao.getAllAccounts().size

        // Reseed
        db.resetDatabase()
        val reseededAccounts = accountDao.getAllAccounts().size

        assertEquals(initialAccounts, reseededAccounts)
    }
}
