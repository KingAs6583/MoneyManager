package com.fidluc.moneymanager.domain.investment

import com.fidluc.moneymanager.core.utils.TradingChargesCalculator
import com.fidluc.moneymanager.data.database.entity.InvestmentTradeEntity
import com.fidluc.moneymanager.data.database.model.AggregatedHolding
import com.fidluc.moneymanager.data.database.model.IntentTag
import com.fidluc.moneymanager.data.database.model.TradeType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LiquidationSimulatorTest {

    private val nowMs = 1_767_225_600_000L // 2026-01-01 UTC
    private val oneDayMs = 86_400_000L

    private fun holding(
        symbol: String,
        qty: Double,
        buyPrice: Double,
        currentPrice: Double,
        startDate: Long? = null,
        isFixedIncome: Boolean = false
    ) = AggregatedHolding(
        symbol = symbol,
        name = symbol,
        assetType = if (isFixedIncome) "FIXED_DEPOSIT" else "EQUITY",
        totalQuantity = qty,
        weightedAveragePrice = buyPrice,
        currentPrice = currentPrice,
        totalInvestedAmount = qty * buyPrice,
        currentMarketValue = qty * currentPrice,
        unrealizedPnl = (currentPrice - buyPrice) * qty,
        returnPercentage = if (buyPrice > 0.0) ((currentPrice - buyPrice) / buyPrice) * 100.0 else 0.0,
        brokerBadges = emptyList(),
        isFixedIncome = isFixedIncome,
        startDate = startDate
    )

    private fun buyTrade(
        symbol: String,
        timestamp: Long,
        intentTag: IntentTag = IntentTag.LONG_TERM
    ) = InvestmentTradeEntity(
        id = 1L,
        accountId = 10L,
        symbol = symbol,
        companyName = symbol,
        assetType = "EQUITY",
        intentTag = intentTag,
        tradeType = TradeType.BUY,
        tradeTimestamp = timestamp,
        quantity = 10.0,
        entryPrice = 100.0,
        brokerageFee = 0.0
    )

    @Test
    fun `delivery sell charges match TradingChargesCalculator with custom DP override`() {
        val h = holding("INFY", qty = 10.0, buyPrice = 1000.0, currentPrice = 1500.0)
        val defaultResult = LiquidationSimulator.simulate(
            holdings = listOf(h),
            trades = emptyList(),
            assumptions = SimulatorAssumptions(dpChargePerScrip = 15.93),
            nowMs = nowMs
        )
        val expectedRaw = TradingChargesCalculator.calculateLegCharges(
            quantity = 10.0,
            price = 1500.0,
            tradeType = TradeType.SELL,
            intentTag = IntentTag.LONG_TERM
        )
        assertEquals(expectedRaw.totalCharges, defaultResult.totalSellCharges, 0.01)

        val zeroDpResult = LiquidationSimulator.simulate(
            holdings = listOf(h),
            trades = emptyList(),
            assumptions = SimulatorAssumptions(dpChargePerScrip = 0.0),
            nowMs = nowMs
        )
        assertEquals(0.0, zeroDpResult.totalDpCharges, 0.001)
        assertEquals(expectedRaw.totalCharges - 15.93, zeroDpResult.totalSellCharges, 0.01)
    }

    @Test
    fun `zero or negative gain produces zero tax while still deducting sell charges`() {
        val lossHolding = holding("TATAMOTORS", qty = 5.0, buyPrice = 1000.0, currentPrice = 800.0)
        val result = LiquidationSimulator.simulate(
            holdings = listOf(lossHolding),
            trades = emptyList(),
            nowMs = nowMs
        )
        assertEquals(0.0, result.totalTax, 0.001)
        assertTrue(result.totalSellCharges > 0.0)
        assertEquals(4000.0 - result.totalSellCharges, result.netInHandValue, 0.01)
    }

    @Test
    fun `auto classifies LTCG vs STCG from trade timestamps`() {
        val oldHolding = holding("TCS", qty = 1.0, buyPrice = 100.0, currentPrice = 200.0)
        val newHolding = holding("HDFCBANK", qty = 1.0, buyPrice = 100.0, currentPrice = 200.0)
        val trades = listOf(
            buyTrade("TCS", timestamp = nowMs - 400L * oneDayMs, intentTag = IntentTag.LONG_TERM),
            buyTrade(
                "HDFCBANK",
                timestamp = nowMs - 100L * oneDayMs,
                intentTag = IntentTag.LONG_TERM
            )
        )
        assertEquals(
            GainTerm.LTCG,
            LiquidationSimulator.classifyDefaultGainTerm(oldHolding, trades, nowMs)
        )
        assertEquals(
            GainTerm.STCG,
            LiquidationSimulator.classifyDefaultGainTerm(newHolding, trades, nowMs)
        )
    }

    @Test
    fun `LTCG annual exemption toggle caps taxable gain`() {
        val h = holding(
            "RELIANCE",
            qty = 100.0,
            buyPrice = 1000.0,
            currentPrice = 3000.0,
            startDate = nowMs - 500L * oneDayMs
        ) // grossGain = 200,000
        val withoutExemption = LiquidationSimulator.simulate(
            holdings = listOf(h),
            trades = emptyList(),
            assumptions = SimulatorAssumptions(applyLtcgExemption = false),
            nowMs = nowMs
        )
        val withExemption = LiquidationSimulator.simulate(
            holdings = listOf(h),
            trades = emptyList(),
            assumptions = SimulatorAssumptions(applyLtcgExemption = true),
            nowMs = nowMs
        )
        assertEquals(200_000.0, withoutExemption.ltcgTaxableGain, 0.01)
        assertEquals(75_000.0, withExemption.ltcgTaxableGain, 0.01)
        assertEquals(25_000.0, withoutExemption.ltcgTax, 0.01)
        assertEquals(9_375.0, withExemption.ltcgTax, 0.01)
    }

    @Test
    fun `excluded holdings do not affect gross charges tax or DP count`() {
        val h1 = holding("INFY", qty = 10.0, buyPrice = 100.0, currentPrice = 200.0)
        val h2 = holding("WIPRO", qty = 10.0, buyPrice = 100.0, currentPrice = 300.0)
        val result = LiquidationSimulator.simulate(
            holdings = listOf(h1, h2),
            trades = emptyList(),
            excludedSymbols = setOf(LiquidationSimulator.holdingKey("WIPRO", "EQUITY")),
            nowMs = nowMs
        )
        assertEquals(1, result.includedCount)
        assertEquals(2000.0, result.grossMarketValue, 0.01)
        assertEquals(15.93, result.totalDpCharges, 0.01)
        val wiproRow = result.rows.first { it.symbol == "WIPRO" }
        assertFalse(wiproRow.isIncluded)
        assertEquals(0.0, wiproRow.estimatedTax, 0.001)
    }

    @Test
    fun `empty holdings list returns all zeros`() {
        val result = LiquidationSimulator.simulate(holdings = emptyList(), trades = emptyList())
        assertEquals(0, result.includedCount)
        assertEquals(0.0, result.grossMarketValue, 0.0)
        assertEquals(0.0, result.totalSellCharges, 0.0)
        assertEquals(0.0, result.totalDpCharges, 0.0)
        assertEquals(0.0, result.totalTax, 0.0)
        assertEquals(0.0, result.netInHandValue, 0.0)
    }
}
