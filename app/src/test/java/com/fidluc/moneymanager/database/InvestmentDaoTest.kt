package com.fidluc.moneymanager.database

import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.CorporateActionEntity
import com.fidluc.moneymanager.data.database.entity.InvestmentPositionEntity
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.CorporateActionType
import com.fidluc.moneymanager.data.database.model.IntentTag
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Tests for InvestmentDao covering dual-intent portfolio separation (LONG_TERM vs TRADING),
 * native SQLite portfolio valuations, unrealized PnL, and corporate actions.
 */
class InvestmentDaoTest : BaseDatabaseTest() {

    @Test
    fun dualIntentSeparation_isolatesLongTermFromTradingPositions() = runTest {
        val brokerageAccountId = accountDao.insertAccount(
            AccountEntity(
                name = "Zerodha",
                type = AccountType.ASSET,
                subType = AccountSubType.BROKERAGE
            )
        )

        // 1. Long-Term Index ETF
        val nifyId = investmentDao.insertPosition(
            InvestmentPositionEntity(
                accountId = brokerageAccountId,
                symbol = "NIFTYBEES",
                name = "Nippon India Nifty 50 ETF",
                assetType = "ETF",
                intentTag = IntentTag.LONG_TERM,
                quantity = 500.0,
                averageBuyPrice = 250.0,
                currentPrice = 280.0
            )
        )

        // 2. Active Swing Trading Position
        val swingId = investmentDao.insertPosition(
            InvestmentPositionEntity(
                accountId = brokerageAccountId,
                symbol = "TATASTEEL",
                name = "Tata Steel Ltd",
                assetType = "EQUITY",
                intentTag = IntentTag.TRADING,
                quantity = 1000.0,
                averageBuyPrice = 140.0,
                currentPrice = 160.0
            )
        )

        val longTermPositions = investmentDao.observePositionsByIntent(IntentTag.LONG_TERM).first()
        assertEquals(1, longTermPositions.size)
        assertEquals("NIFTYBEES", longTermPositions[0].symbol)

        val tradingPositions = investmentDao.observePositionsByIntent(IntentTag.TRADING).first()
        assertEquals(1, tradingPositions.size)
        assertEquals("TATASTEEL", tradingPositions[0].symbol)

        // Native SQLite Portfolio Valuation (LONG_TERM active accounts only):
        // NIFTYBEES: 500 * 280 = 140,000 (TATASTEEL TRADING position is excluded)
        val totalValuation = investmentDao.observeTotalPortfolioValue().first()
        assertEquals(140000.0, totalValuation, 0.001)

        // Native SQLite Unrealized PnL (LONG_TERM active accounts only):
        // NIFTYBEES: (280 - 250) * 500 = 15,000
        val totalUnrealizedPnl = investmentDao.observeTotalUnrealizedPnl().first()
        assertEquals(15000.0, totalUnrealizedPnl, 0.001)
    }

    @Test
    fun corporateActions_logsStockSplitsAndDividendsAccurately() = runTest {
        val brokerageAccountId = accountDao.insertAccount(
            AccountEntity(
                name = "Groww",
                type = AccountType.ASSET,
                subType = AccountSubType.BROKERAGE
            )
        )

        val posId = investmentDao.insertPosition(
            InvestmentPositionEntity(
                accountId = brokerageAccountId,
                symbol = "INFY",
                name = "Infosys Ltd",
                intentTag = IntentTag.LONG_TERM,
                quantity = 100.0,
                averageBuyPrice = 1500.0,
                currentPrice = 1800.0
            )
        )

        // 1:2 Stock Split
        val splitActionId = investmentDao.insertCorporateAction(
            CorporateActionEntity(
                positionId = posId,
                actionType = CorporateActionType.STOCK_SPLIT,
                timestamp = 1000L,
                ratioNumerator = 2.0,
                ratioDenominator = 1.0,
                quantityDelta = 100.0,
                notes = "1:2 split doubles shares to 200"
            )
        )
        assertTrue(splitActionId > 0)

        // Cash Dividend of ₹2,500
        val dividendActionId = investmentDao.insertCorporateAction(
            CorporateActionEntity(
                positionId = posId,
                actionType = CorporateActionType.DIVIDEND,
                timestamp = 2000L,
                cashAmount = 2500.0,
                notes = "Interim dividend ₹12.50 per share"
            )
        )
        assertTrue(dividendActionId > 0)

        val actions = investmentDao.observeCorporateActions(posId).first()
        assertEquals(2, actions.size)
    }

    @Test
    fun recordCompletedSwingTrade_createsBalancedDoubleEntryAndMaintainsCashAccuracy() = runTest {
        val repo = com.fidluc.moneymanager.data.repository.InvestmentRepository(
            investmentDao = investmentDao,
            accountDao = accountDao,
            ledgerDao = ledgerDao,
            investmentTradeDao = investmentTradeDao
        )

        // 1. Setup Brokerage cash wallet with ₹50,000 opening balance
        val brokerAccId = accountDao.insertAccount(
            AccountEntity(
                name = "Zerodha Demat",
                type = AccountType.ASSET,
                subType = AccountSubType.BROKERAGE
            )
        )
        val openingEquityId = accountDao.insertAccount(
            AccountEntity(
                name = "Opening Equity",
                type = AccountType.EQUITY,
                subType = AccountSubType.CAPITAL
            )
        )
        ledgerDao.insertBalancedTransaction(
            com.fidluc.moneymanager.data.database.entity.JournalEntryEntity(
                timestamp = 500L,
                description = "Opening Cash Deposit",
                sourceType = com.fidluc.moneymanager.data.database.model.SourceType.MANUAL
            ),
            listOf(
                com.fidluc.moneymanager.data.database.entity.LedgerEntryEntity(
                    journalId = 0,
                    accountId = brokerAccId,
                    amount = 50000.0,
                    entryType = com.fidluc.moneymanager.data.database.model.EntryType.DEBIT,
                    notes = "Deposit to broker"
                ),
                com.fidluc.moneymanager.data.database.entity.LedgerEntryEntity(
                    journalId = 0,
                    accountId = openingEquityId,
                    amount = 50000.0,
                    entryType = com.fidluc.moneymanager.data.database.model.EntryType.CREDIT,
                    notes = "Opening equity"
                )
            )
        )

        val initialCash =
            accountDao.observeAccountBalanceById(brokerAccId).first()?.currentBalance ?: 0.0
        assertEquals(50000.0, initialCash, 0.001)

        // 2. Execute completed swing trade: Buy 10 @ 2000 (Cost = ₹20,000), Sell @ 2500 (Gross = ₹25,000), Charges = ₹50
        // Expected Net PnL = +₹4,950. Net cash deposited = 25,000 - 50 = ₹24,950.
        // Expected ending wallet cash = 50,000 - 20,000 + 24,950 = ₹54,950.
        val tradeId = repo.recordCompletedSwingTradeWithDoubleEntry(
            brokerAccountId = brokerAccId,
            symbol = "RELIANCE",
            companyName = "Reliance Industries Ltd",
            quantity = 10.0,
            entryPrice = 2000.0,
            exitPrice = 2500.0,
            entryTimestamp = 1000L,
            exitTimestamp = 2000L,
            totalCharges = 50.0,
            notes = "Swing trade completed"
        )
        assertTrue(tradeId > 0)

        // 3. Verify Broker Cash Wallet Balance is strictly ₹54,950 (initial 50,000 + 4,950 net P&L)
        val finalCash =
            accountDao.observeAccountBalanceById(brokerAccId).first()?.currentBalance ?: 0.0
        assertEquals(54950.0, finalCash, 0.001)

        // 4. Verify Trading Asset account has 0.0 remaining balance
        val tradingAssetAcc = accountDao.getAccountByName("Trading Asset: RELIANCE")
        assertNotNull(tradingAssetAcc)
        val assetBal =
            accountDao.observeAccountBalanceById(tradingAssetAcc!!.id).first()?.currentBalance
                ?: 0.0
        assertEquals(0.0, assetBal, 0.001)

        // 5. Verify trade entity fields
        val trade = investmentTradeDao.getTradeById(tradeId)
        assertNotNull(trade)
        assertEquals(5000.0, trade!!.grossPnl, 0.001)
        assertEquals(4950.0, trade.netPnl, 0.001)
        assertEquals(50.0, trade.totalCharges, 0.001)
        assertEquals(
            com.fidluc.moneymanager.data.database.model.TradeStatus.CLOSED,
            trade.tradeStatus
        )
    }

    @Test
    fun fixedIncomePositions_persistsAndObservesMultiAssetTypes() = runTest {
        val vaultId = accountDao.insertAccount(
            AccountEntity(
                name = "Term Deposit Vault",
                type = AccountType.ASSET,
                subType = AccountSubType.BROKERAGE
            )
        )
        val now = System.currentTimeMillis()
        val maturity = now + 365L * 86_400_000L

        // 1. Insert Fixed Deposit
        val fdId = investmentDao.insertPosition(
            InvestmentPositionEntity(
                accountId = vaultId,
                symbol = "SBI-1YR-FD",
                name = "SBI 1-Year Term Deposit",
                assetType = "FIXED_DEPOSIT",
                intentTag = IntentTag.LONG_TERM,
                quantity = 1.0,
                averageBuyPrice = 100000.0,
                currentPrice = 100000.0,
                interestRate = 7.1,
                maturityDate = maturity,
                compoundingFrequency = "QUARTERLY",
                isCumulative = true,
                faceValue = 100000.0
            )
        )
        assertTrue(fdId > 0)

        // 2. Insert Bond
        val bondId = investmentDao.insertPosition(
            InvestmentPositionEntity(
                accountId = vaultId,
                symbol = "SGBNOV30",
                name = "SGB 2030 Series I",
                assetType = "BOND",
                intentTag = IntentTag.LONG_TERM,
                quantity = 10.0,
                averageBuyPrice = 6200.0,
                currentPrice = 7250.0,
                interestRate = 2.5,
                maturityDate = maturity + 4 * 365L * 86_400_000L,
                compoundingFrequency = "SEMI_ANNUAL",
                isCumulative = false,
                faceValue = 1000.0
            )
        )
        assertTrue(bondId > 0)

        // 3. Query using observePositionsByAssetTypes
        val fixedIncomeList = investmentDao.observePositionsByAssetTypes(
            listOf("FIXED_DEPOSIT", "BOND"),
            IntentTag.LONG_TERM
        ).first()

        assertEquals(2, fixedIncomeList.size)
        val fd = fixedIncomeList.first { it.symbol == "SBI-1YR-FD" }
        assertEquals(7.1, fd.interestRate, 0.001)
        assertEquals("QUARTERLY", fd.compoundingFrequency)
        assertTrue(fd.isCumulative)

        val bond = fixedIncomeList.first { it.symbol == "SGBNOV30" }
        assertEquals(2.5, bond.interestRate, 0.001)
        assertEquals(1000.0, bond.faceValue, 0.001)
    }

    @Test
    fun investmentIntelQueries_excludeArchivedBrokers_andCountBreakevenSwingTrades() = runTest {
        val activeBroker = accountDao.insertAccount(
            AccountEntity(
                name = "Active Broker",
                type = AccountType.ASSET,
                subType = AccountSubType.BROKERAGE,
                isActive = true
            )
        )
        val archivedBroker = accountDao.insertAccount(
            AccountEntity(
                name = "Archived Broker",
                type = AccountType.ASSET,
                subType = AccountSubType.BROKERAGE,
                isActive = false
            )
        )
        val now = System.currentTimeMillis()
        investmentDao.insertPosition(
            InvestmentPositionEntity(
                accountId = activeBroker,
                symbol = "TCS",
                name = "TCS",
                assetType = "EQUITY",
                intentTag = IntentTag.LONG_TERM,
                quantity = 2.0,
                averageBuyPrice = 3000.0,
                currentPrice = 3500.0
            )
        )
        investmentDao.insertPosition(
            InvestmentPositionEntity(
                accountId = archivedBroker,
                symbol = "OLDCO",
                name = "Old Co",
                assetType = "EQUITY",
                intentTag = IntentTag.LONG_TERM,
                quantity = 5.0,
                averageBuyPrice = 100.0,
                currentPrice = 200.0
            )
        )

        val ltSummary = investmentDao.observeLongTermHoldingsSummary().first()
        assertEquals(1, ltSummary.holdingCount)
        assertEquals(6000.0, ltSummary.totalCostBasis, 0.001)
        assertEquals(7000.0, ltSummary.totalCurrentValue, 0.001)
        assertEquals(7000.0, investmentDao.observeTotalPortfolioValue().first(), 0.001)
        assertEquals(6000.0, investmentDao.observeTotalInvestedAmount().first(), 0.001)
        assertEquals(1000.0, investmentDao.observeTotalUnrealizedPnl().first(), 0.001)

        // Closed breakeven swing trade on active broker (netPnl = 0.0)
        investmentTradeDao.insertTrade(
            com.fidluc.moneymanager.data.database.entity.InvestmentTradeEntity(
                accountId = activeBroker,
                symbol = "SBIN",
                companyName = "SBI",
                assetType = "EQUITY",
                intentTag = IntentTag.TRADING,
                tradeStatus = com.fidluc.moneymanager.data.database.model.TradeStatus.CLOSED,
                tradeType = com.fidluc.moneymanager.data.database.model.TradeType.BUY,
                quantity = 10.0,
                entryPrice = 500.0,
                exitPrice = 500.0,
                tradeTimestamp = now - 86_400_000L,
                exitTimestamp = now,
                netPnl = 0.0
            )
        )
        // Closed winning swing trade on archived broker (must be excluded)
        investmentTradeDao.insertTrade(
            com.fidluc.moneymanager.data.database.entity.InvestmentTradeEntity(
                accountId = archivedBroker,
                symbol = "OLD",
                companyName = "Old",
                assetType = "EQUITY",
                intentTag = IntentTag.TRADING,
                tradeStatus = com.fidluc.moneymanager.data.database.model.TradeStatus.CLOSED,
                tradeType = com.fidluc.moneymanager.data.database.model.TradeType.BUY,
                quantity = 10.0,
                entryPrice = 100.0,
                exitPrice = 200.0,
                tradeTimestamp = now - 86_400_000L,
                exitTimestamp = now,
                netPnl = 1000.0,
                totalCharges = 75.0
            )
        )

        assertEquals(1, investmentTradeDao.observeClosedSwingTradesCount().first())
        assertEquals(0.0, investmentTradeDao.observeTotalRealizedNetPnl().first(), 0.001)
        assertEquals(0.0, investmentTradeDao.observeTradingChargesPaid().first(), 0.001)
    }
}
