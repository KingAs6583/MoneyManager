package com.fidluc.moneymanager.feature.investments.trading

import com.fidluc.moneymanager.core.utils.FiscalYearContext
import com.fidluc.moneymanager.core.utils.FiscalYearStartMonth
import com.fidluc.moneymanager.data.database.entity.InvestmentTradeEntity
import com.fidluc.moneymanager.data.database.model.IntentTag
import com.fidluc.moneymanager.data.database.model.TradeStatus
import com.fidluc.moneymanager.data.database.model.TradeType
import com.fidluc.moneymanager.feature.investments.trading.components.TradingTimeframe
import com.fidluc.moneymanager.feature.investments.trading.components.calculateTradingAnalytics
import com.fidluc.moneymanager.feature.investments.trading.components.getTimeframeStartMillis
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class TradingHistoryAnalyticsTest {

    @Test
    fun calculateTradingAnalytics_separatesRealizedAndNonRealizedCharges() {
        val trades = listOf(
            // Closed swing trade: gross 500, charges 50, net 450
            InvestmentTradeEntity(
                accountId = 1L,
                symbol = "TCS",
                companyName = "TCS",
                assetType = "EQUITY",
                intentTag = IntentTag.TRADING,
                tradeType = TradeType.SWING,
                tradeTimestamp = 1_000L,
                exitTimestamp = 86_401_000L,
                quantity = 5.0,
                entryPrice = 3_000.0,
                exitPrice = 3_100.0,
                totalCharges = 50.0,
                grossPnl = 500.0,
                netPnl = 450.0,
                tradeStatus = TradeStatus.CLOSED
            ),
            // Open swing trade: charges 20 (should NOT count in realizedChargesPaid)
            InvestmentTradeEntity(
                accountId = 1L,
                symbol = "INFY",
                companyName = "INFY",
                assetType = "EQUITY",
                intentTag = IntentTag.TRADING,
                tradeType = TradeType.SWING,
                tradeTimestamp = 2_000L,
                quantity = 10.0,
                entryPrice = 1_500.0,
                totalCharges = 20.0,
                tradeStatus = TradeStatus.OPEN
            ),
            // Long-term BUY order: charges 30 (should NOT count in realizedChargesPaid)
            InvestmentTradeEntity(
                accountId = 1L,
                symbol = "HDFCBANK",
                companyName = "HDFC Bank",
                assetType = "EQUITY",
                intentTag = IntentTag.LONG_TERM,
                tradeType = TradeType.BUY,
                tradeTimestamp = 3_000L,
                quantity = 10.0,
                entryPrice = 1_600.0,
                totalCharges = 30.0,
                tradeStatus = TradeStatus.CLOSED
            )
        )

        val result = calculateTradingAnalytics(trades)
        assertEquals(500.0, result.grossRealizedPnl, 0.001)
        assertEquals(450.0, result.netRealizedPnl, 0.001)
        assertEquals(50.0, result.realizedChargesPaid, 0.001)
        assertEquals(50.0, result.nonRealizedChargesPaid, 0.001)
        assertEquals(100.0, result.totalChargesPaid, 0.001)
        assertEquals(
            result.netRealizedPnl,
            result.grossRealizedPnl - result.realizedChargesPaid,
            0.001
        )
        assertFalse(result.hasLongTermSellsInRealized)
    }

    @Test
    fun calculateTradingAnalytics_flagsLongTermSellsInRealized() {
        val trades = listOf(
            InvestmentTradeEntity(
                accountId = 1L,
                symbol = "RELIANCE",
                companyName = "Reliance",
                assetType = "EQUITY",
                intentTag = IntentTag.LONG_TERM,
                tradeType = TradeType.SELL,
                tradeTimestamp = 1_000L,
                exitTimestamp = 1_000L,
                quantity = 2.0,
                entryPrice = 2_500.0,
                exitPrice = 2_800.0,
                totalCharges = 15.0,
                grossPnl = 600.0,
                netPnl = 585.0,
                tradeStatus = TradeStatus.CLOSED
            )
        )

        val result = calculateTradingAnalytics(trades)
        assertTrue(result.hasLongTermSellsInRealized)
    }

    @Test
    fun calculateTradingAnalytics_includesBreakevenInWinRateDenominator() {
        val trades = listOf(
            InvestmentTradeEntity(
                accountId = 1L,
                symbol = "WIN",
                companyName = "Win Co",
                assetType = "EQUITY",
                intentTag = IntentTag.TRADING,
                tradeType = TradeType.SWING,
                tradeTimestamp = 1_000L,
                exitTimestamp = 2_000L,
                quantity = 1.0,
                entryPrice = 100.0,
                exitPrice = 110.0,
                grossPnl = 10.0,
                netPnl = 10.0,
                tradeStatus = TradeStatus.CLOSED
            ),
            InvestmentTradeEntity(
                accountId = 1L,
                symbol = "EVEN",
                companyName = "Even Co",
                assetType = "EQUITY",
                intentTag = IntentTag.TRADING,
                tradeType = TradeType.SWING,
                tradeTimestamp = 1_000L,
                exitTimestamp = 2_000L,
                quantity = 1.0,
                entryPrice = 100.0,
                exitPrice = 100.0,
                grossPnl = 0.0,
                netPnl = 0.0,
                tradeStatus = TradeStatus.CLOSED
            )
        )

        val result = calculateTradingAnalytics(trades)
        assertEquals(1, result.winningCount)
        assertEquals(0, result.losingCount)
        assertEquals(1, result.breakevenCount)
        assertEquals(50.0, result.winRatePct, 0.001)
    }

    @Test
    fun getTimeframeStartMillis_usesConfiguredFiscalYearStartMonth() {
        val janFyStart = getTimeframeStartMillis(
            TradingTimeframe.THIS_FY,
            FiscalYearContext(FiscalYearStartMonth.JANUARY)
        )
        val cal = Calendar.getInstance().apply { timeInMillis = janFyStart }
        assertEquals(Calendar.JANUARY, cal.get(Calendar.MONTH))
        assertEquals(1, cal.get(Calendar.DAY_OF_MONTH))
    }
}
