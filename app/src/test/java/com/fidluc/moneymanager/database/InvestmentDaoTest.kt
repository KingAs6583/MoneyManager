package com.fidluc.moneymanager.database

import com.fidluc.moneymanager.database.entity.AccountEntity
import com.fidluc.moneymanager.database.entity.CorporateActionEntity
import com.fidluc.moneymanager.database.entity.InvestmentPositionEntity
import com.fidluc.moneymanager.database.model.AccountSubType
import com.fidluc.moneymanager.database.model.AccountType
import com.fidluc.moneymanager.database.model.CorporateActionType
import com.fidluc.moneymanager.database.model.IntentTag
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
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
            AccountEntity(name = "Zerodha", type = AccountType.ASSET, subType = AccountSubType.BROKERAGE)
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

        // Native SQLite Portfolio Valuation:
        // (500 * 280 = 140,000) + (1000 * 160 = 160,000) = 300,000
        val totalValuation = investmentDao.observeTotalPortfolioValue().first()
        assertEquals(300000.0, totalValuation, 0.001)

        // Native SQLite Unrealized PnL:
        // (280 - 250) * 500 = 15,000
        // (160 - 140) * 1000 = 20,000
        // Total Unrealized Gain = 35,000
        val totalUnrealizedPnl = investmentDao.observeTotalUnrealizedPnl().first()
        assertEquals(35000.0, totalUnrealizedPnl, 0.001)
    }

    @Test
    fun corporateActions_logsStockSplitsAndDividendsAccurately() = runTest {
        val brokerageAccountId = accountDao.insertAccount(
            AccountEntity(name = "Groww", type = AccountType.ASSET, subType = AccountSubType.BROKERAGE)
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
}
