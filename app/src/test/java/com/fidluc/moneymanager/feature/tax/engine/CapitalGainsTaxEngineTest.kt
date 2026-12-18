package com.fidluc.moneymanager.feature.tax.engine

import com.fidluc.moneymanager.data.database.entity.InvestmentTradeEntity
import com.fidluc.moneymanager.data.database.model.IntentTag
import com.fidluc.moneymanager.data.database.model.TradeStatus
import com.fidluc.moneymanager.data.database.model.TradeType
import org.junit.Assert.assertEquals
import org.junit.Test

class CapitalGainsTaxEngineTest {

    private val dayMs = 1000L * 60L * 60L * 24L

    private fun closedTrade(
        assetType: String,
        netPnl: Double,
        holdingDays: Long
    ): InvestmentTradeEntity {
        val entryTime = 1_000_000L
        return InvestmentTradeEntity(
            accountId = 1L,
            symbol = "TEST",
            companyName = "Test Asset",
            assetType = assetType,
            intentTag = IntentTag.LONG_TERM,
            tradeType = TradeType.SELL,
            tradeStatus = TradeStatus.CLOSED,
            quantity = 10.0,
            entryPrice = 100.0,
            exitPrice = 100.0 + (netPnl / 10.0),
            netPnl = netPnl,
            tradeTimestamp = entryTime,
            exitTimestamp = entryTime + (holdingDays * dayMs)
        )
    }

    @Test
    fun equityLtcl_offsetsOtherLtcg_beforeTax() {
        val trades = listOf(
            closedTrade(assetType = "EQUITY", netPnl = -50_000.0, holdingDays = 400L),
            closedTrade(assetType = "GOLD", netPnl = 120_000.0, holdingDays = 800L)
        )

        val summary = CapitalGainsTaxEngine.computeCapitalGains(trades)

        // Net other LTCG = 120_000 - 50_000 = 70_000; 12.5% = 8_750
        assertEquals(8_750.0, summary.ltcgTax, 0.01)
    }

    @Test
    fun stcl_offsetsEquityLtcg_and_section112aExemptionApplies() {
        val trades = listOf(
            closedTrade(assetType = "EQUITY", netPnl = -25_000.0, holdingDays = 100L),
            closedTrade(assetType = "EQUITY", netPnl = 200_000.0, holdingDays = 400L)
        )

        val summary = CapitalGainsTaxEngine.computeCapitalGains(trades)

        // Net equity LTCG = 200_000 - 25_000 = 175_000; exempt = 125_000; taxable = 50_000; 12.5% = 6_250
        assertEquals(6_250.0, summary.ltcgTax, 0.01)
    }
}
