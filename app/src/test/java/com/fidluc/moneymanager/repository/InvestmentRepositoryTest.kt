package com.fidluc.moneymanager.repository

import androidx.room.withTransaction
import com.fidluc.moneymanager.data.database.TransactionRunner
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.InvestmentPositionEntity
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.EntryType
import com.fidluc.moneymanager.data.database.model.IntentTag
import com.fidluc.moneymanager.data.database.model.TradeType
import com.fidluc.moneymanager.data.repository.InvestmentRepository
import com.fidluc.moneymanager.database.BaseDatabaseTest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class InvestmentRepositoryTest : BaseDatabaseTest() {

    private lateinit var investmentRepository: InvestmentRepository

    @Before
    override fun setUp() {
        super.setUp()
        investmentRepository = InvestmentRepository(
            investmentDao = investmentDao,
            investmentTradeDao = investmentTradeDao,
            ledgerDao = ledgerDao,
            accountDao = accountDao,
            ioDispatcher = Dispatchers.Unconfined,
            transactionRunner = object : TransactionRunner {
                override suspend fun <T> run(block: suspend () -> T): T =
                    db.withTransaction { block() }
            }
        )
    }

    @Test
    fun buySecurityFromBrokerageWallet_createsPositionAndTradeRecord() = runTest {
        val brokerAccountId = accountDao.insertAccount(
            AccountEntity(
                name = "Zerodha Equity",
                type = AccountType.ASSET,
                subType = AccountSubType.BROKERAGE
            )
        )

        val positionId = investmentRepository.buySecurityFromBrokerageWallet(
            brokerageAccountId = brokerAccountId,
            symbol = "INFY",
            name = "Infosys Ltd",
            assetType = "EQUITY",
            intentTag = IntentTag.LONG_TERM,
            quantity = 10.0,
            buyPrice = 1500.0,
            brokerageFee = 20.0,
            taxes = 15.0,
            notes = "Test Buy"
        )

        assertTrue(positionId > 0)

        // Verify Position
        val position = investmentDao.getPositionById(positionId)
        assertNotNull(position)
        assertEquals("INFY", position?.symbol)
        assertEquals(10.0, position?.quantity ?: 0.0, 0.001)

        // Verify Investment Trade is also recorded
        val trades = investmentTradeDao.observeAllTrades().first()
        assertEquals(1, trades.size)
        val trade = trades[0]
        assertEquals("INFY", trade.symbol)
        assertEquals(TradeType.BUY, trade.tradeType)
        assertEquals(10.0, trade.quantity, 0.001)
        assertEquals(1500.0, trade.entryPrice, 0.001)
        assertEquals(20.0, trade.brokerageFee, 0.001)
        assertEquals(15.0, trade.stt, 0.001)
    }

    @Test
    fun recordTradeWithDoubleEntry_sell_rejectsIfInsufficientQuantity() = runTest {
        val brokerAccountId = accountDao.insertAccount(
            AccountEntity(
                name = "Groww",
                type = AccountType.ASSET,
                subType = AccountSubType.BROKERAGE
            )
        )

        // Attempting to sell when position does not exist should throw
        var threw = false
        try {
            investmentRepository.recordTradeWithDoubleEntry(
                brokerAccountId = brokerAccountId,
                symbol = "RELIANCE",
                companyName = "Reliance Industries",
                assetType = "EQUITY",
                tradeType = TradeType.SELL,
                quantity = 50.0,
                price = 2500.0,
                brokerageFee = 0.0,
                stt = 0.0
            )
        } catch (_: IllegalArgumentException) {
            threw = true
        }
        assertTrue(threw)

        // Insert position with 10 units
        investmentDao.insertPosition(
            InvestmentPositionEntity(
                accountId = brokerAccountId,
                symbol = "RELIANCE",
                name = "Reliance Industries",
                assetType = "EQUITY",
                intentTag = IntentTag.LONG_TERM,
                quantity = 10.0,
                averageBuyPrice = 2400.0,
                currentPrice = 2500.0
            )
        )

        // Attempting to sell 15 units when owning 10 should throw
        var threwOverSell = false
        try {
            investmentRepository.recordTradeWithDoubleEntry(
                brokerAccountId = brokerAccountId,
                symbol = "RELIANCE",
                companyName = "Reliance Industries",
                assetType = "EQUITY",
                tradeType = TradeType.SELL,
                quantity = 15.0,
                price = 2500.0,
                brokerageFee = 0.0,
                stt = 0.0
            )
        } catch (_: IllegalArgumentException) {
            threwOverSell = true
        }
        assertTrue(threwOverSell)
    }

    @Test
    fun liquidateFixedIncomePosition_createsBalancedLedgerEntries() = runTest {
        val bankAccountId = accountDao.insertAccount(
            AccountEntity(
                name = "HDFC Savings",
                type = AccountType.ASSET,
                subType = AccountSubType.BANK
            )
        )

        val fdPositionId = investmentDao.insertPosition(
            InvestmentPositionEntity(
                accountId = bankAccountId,
                symbol = "FD-HDFC-001",
                name = "HDFC Fixed Deposit",
                assetType = "FD",
                intentTag = IntentTag.LONG_TERM,
                quantity = 1.0,
                averageBuyPrice = 100000.0,
                currentPrice = 100000.0
            )
        )

        // Liquidate with penalty (premature withdrawal): Received 98,000 out of 100,000 principal
        val txId = investmentRepository.liquidateFixedIncomePosition(
            positionId = fdPositionId,
            destinationBankAccountId = bankAccountId,
            finalSettlementAmount = 98000.0
        )

        assertTrue(txId > 0)

        // Position should be removed
        val deleted = investmentDao.getPositionById(fdPositionId)
        assertEquals(null, deleted)

        // Check trial balance of the generated ledger entry
        val legs = ledgerDao.getLedgerEntriesByJournalId(txId)
        val totalDebits = legs.filter { it.entryType == EntryType.DEBIT }.sumOf { it.amount }
        val totalCredits = legs.filter { it.entryType == EntryType.CREDIT }.sumOf { it.amount }
        assertEquals(totalDebits, totalCredits, 0.001)
        assertEquals(100000.0, totalCredits, 0.001) // Relieved 100k cost basis
    }

    @Test
    fun observeAggregatedHoldings_excludesCryptoPositionsByDefault() = runTest {
        val cryptoWalletId = accountDao.insertAccount(
            AccountEntity(
                name = "Cold Storage",
                type = AccountType.ASSET,
                subType = AccountSubType.BANK
            )
        )

        investmentDao.insertPosition(
            InvestmentPositionEntity(
                accountId = cryptoWalletId,
                symbol = "BTC",
                name = "Bitcoin",
                assetType = "CRYPTO",
                intentTag = IntentTag.LONG_TERM,
                quantity = 0.5,
                averageBuyPrice = 60000.0,
                currentPrice = 65000.0
            )
        )

        val holdings = investmentRepository.observeAggregatedHoldings().first()
        assertEquals(0, holdings.size)
    }

    @Test
    fun buySecurityFromBrokerageWallet_invalidBrokerAccount_rollsBackPosition() = runTest {
        val initialAccounts = accountDao.getAllAccounts().size
        val initialPositions = investmentDao.observeAllPositions().first().size

        var failed = false
        try {
            investmentRepository.buySecurityFromBrokerageWallet(
                brokerageAccountId = 999_999L,
                symbol = "ROLLBACK",
                name = "Rollback Corp",
                quantity = 10.0,
                buyPrice = 100.0
            )
        } catch (_: Exception) {
            failed = true
        }

        assertTrue(failed)
        assertEquals(initialAccounts, accountDao.getAllAccounts().size)
        assertEquals(initialPositions, investmentDao.observeAllPositions().first().size)
    }

    @Test
    fun updateHoldingDetails_mergeIntoExistingTicker_reassignsLedgerLegs() = runTest {
        val brokerAccountId = accountDao.insertAccount(
            AccountEntity(
                name = "Broker Merge",
                type = AccountType.ASSET,
                subType = AccountSubType.BROKERAGE
            )
        )
        investmentRepository.buySecurityFromBrokerageWallet(
            brokerageAccountId = brokerAccountId,
            symbol = "OLDT",
            name = "Old Ticker Corp",
            quantity = 10.0,
            buyPrice = 100.0
        )
        investmentRepository.buySecurityFromBrokerageWallet(
            brokerageAccountId = brokerAccountId,
            symbol = "NEWT",
            name = "New Ticker Corp",
            quantity = 5.0,
            buyPrice = 200.0
        )

        val oldAccBefore = accountDao.getAccountByNameAndTypeIncludingArchived(
            "Portfolio: OLDT",
            AccountType.ASSET
        )!!
        val newAccBefore = accountDao.getAccountByNameAndTypeIncludingArchived(
            "Portfolio: NEWT",
            AccountType.ASSET
        )!!

        investmentRepository.updateHoldingDetails(
            oldSymbol = "OLDT",
            newSymbol = "NEWT",
            newName = "New Ticker Corp",
            newAssetType = "STOCK",
            newCurrentPrice = 210.0
        )

        val allLegs = ledgerDao.getAllLedgerEntries()
        val oldLegs = allLegs.filter { it.accountId == oldAccBefore.id }
        val newLegs = allLegs.filter { it.accountId == newAccBefore.id }
        assertTrue("Old Portfolio account should have no remaining legs", oldLegs.isEmpty())
        assertEquals(
            "Merged Portfolio account should own both buy legs (10*100 + 5*200)",
            2000.0,
            newLegs.sumOf { if (it.entryType == EntryType.DEBIT) it.amount else -it.amount },
            0.01
        )
    }
}
