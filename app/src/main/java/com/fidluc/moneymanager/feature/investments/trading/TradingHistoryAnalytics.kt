package com.fidluc.moneymanager.feature.investments.trading.components

import com.fidluc.moneymanager.data.database.entity.InvestmentTradeEntity
import com.fidluc.moneymanager.data.database.model.IntentTag
import com.fidluc.moneymanager.data.database.model.TradeStatus
import com.fidluc.moneymanager.data.database.model.TradeType
import java.util.Calendar
import kotlin.math.abs

enum class TradingTimeframe(val label: String) {
    ALL_TIME("All Time"),
    THIS_MONTH("This Month"),
    LAST_3_MONTHS("Last 3 Months"),
    THIS_FY("This FY")
}

internal enum class TradeFilterMode {
    ALL,
    CLOSED_ONLY,
    OPEN_SWINGS
}

private const val DAY_IN_MILLIS = 86_400_000L

internal fun getTimeframeStartMillis(timeframe: TradingTimeframe): Long {
    if (timeframe == TradingTimeframe.ALL_TIME) return Long.MIN_VALUE
    val cal = Calendar.getInstance()
    return when (timeframe) {
        TradingTimeframe.ALL_TIME -> Long.MIN_VALUE
        TradingTimeframe.THIS_MONTH -> {
            cal.set(Calendar.DAY_OF_MONTH, 1)
            cal.set(Calendar.HOUR_OF_DAY, 0)
            cal.set(Calendar.MINUTE, 0)
            cal.set(Calendar.SECOND, 0)
            cal.set(Calendar.MILLISECOND, 0)
            cal.timeInMillis
        }

        TradingTimeframe.LAST_3_MONTHS -> {
            cal.add(Calendar.MONTH, -3)
            cal.set(Calendar.HOUR_OF_DAY, 0)
            cal.set(Calendar.MINUTE, 0)
            cal.set(Calendar.SECOND, 0)
            cal.set(Calendar.MILLISECOND, 0)
            cal.timeInMillis
        }

        TradingTimeframe.THIS_FY -> {
            val currentYear = cal.get(Calendar.YEAR)
            val currentMonth = cal.get(Calendar.MONTH)
            val startYear = if (currentMonth >= Calendar.APRIL) currentYear else currentYear - 1
            cal.set(startYear, Calendar.APRIL, 1, 0, 0, 0)
            cal.set(Calendar.MILLISECOND, 0)
            cal.timeInMillis
        }
    }
}

internal data class TradingAnalyticsData(
    val netRealizedPnl: Double = 0.0,
    val grossRealizedPnl: Double = 0.0,
    val totalChargesPaid: Double = 0.0,
    val chargesDragPct: Double = 0.0,
    val winRatePct: Double = 0.0,
    val profitFactor: Double = 0.0,
    val avgWin: Double = 0.0,
    val avgLoss: Double = 0.0,
    val payoffRatio: Double = 0.0,
    val bestTrade: InvestmentTradeEntity? = null,
    val worstTrade: InvestmentTradeEntity? = null,
    val avgHoldingDays: Double = 0.0,
    val closedTradesCount: Int = 0,
    val openSwingTradesCount: Int = 0,
    val winningCount: Int = 0,
    val losingCount: Int = 0
)

internal fun calculateTradingAnalytics(trades: List<InvestmentTradeEntity>): TradingAnalyticsData {
    var netRealizedPnl = 0.0
    var grossRealizedPnl = 0.0
    var totalChargesPaid = 0.0
    var totalGains = 0.0
    var totalLosses = 0.0
    var winningCount = 0
    var losingCount = 0
    var closedCount = 0
    var openCount = 0
    var holdingDaysSum = 0L
    var holdingDaysCount = 0
    var bestTrade: InvestmentTradeEntity? = null
    var worstTrade: InvestmentTradeEntity? = null

    for (trade in trades) {
        val isRealizedTrade = trade.tradeStatus == TradeStatus.CLOSED &&
                (trade.intentTag == IntentTag.TRADING || trade.tradeType == TradeType.SELL)
        if (isRealizedTrade) {
            totalChargesPaid += trade.totalCharges
            closedCount++
            netRealizedPnl += trade.netPnl
            grossRealizedPnl += trade.grossPnl
            if (trade.netPnl > 0.0) {
                winningCount++
                totalGains += trade.netPnl
            } else if (trade.netPnl < 0.0) {
                losingCount++
                totalLosses += abs(trade.netPnl)
            }
            if (bestTrade == null || trade.netPnl > bestTrade.netPnl) {
                bestTrade = trade
            }
            if (worstTrade == null || trade.netPnl < worstTrade.netPnl) {
                worstTrade = trade
            }
            if (trade.exitTimestamp != null && trade.exitTimestamp > trade.tradeTimestamp) {
                val durationDays =
                    maxOf(1L, (trade.exitTimestamp - trade.tradeTimestamp) / DAY_IN_MILLIS)
                holdingDaysSum += durationDays
                holdingDaysCount++
            }
        } else if (trade.tradeStatus == TradeStatus.OPEN) {
            openCount++
        }
    }

    val chargesDragPct =
        if (grossRealizedPnl > 0.0) (totalChargesPaid / grossRealizedPnl) * 100.0 else 0.0
    val totalClosed = winningCount + losingCount
    val winRatePct = if (totalClosed > 0) (winningCount.toDouble() / totalClosed) * 100.0 else 0.0
    val profitFactor =
        if (totalLosses > 0.0) totalGains / totalLosses else if (totalGains > 0.0) Double.POSITIVE_INFINITY else 0.0
    val avgWin = if (winningCount > 0) totalGains / winningCount else 0.0
    val avgLoss = if (losingCount > 0) totalLosses / losingCount else 0.0
    val payoffRatio =
        if (avgLoss > 0.0) avgWin / avgLoss else if (avgWin > 0.0) Double.POSITIVE_INFINITY else 0.0
    val avgHoldingDays =
        if (holdingDaysCount > 0) holdingDaysSum.toDouble() / holdingDaysCount else 0.0

    return TradingAnalyticsData(
        netRealizedPnl = netRealizedPnl,
        grossRealizedPnl = grossRealizedPnl,
        totalChargesPaid = totalChargesPaid,
        chargesDragPct = chargesDragPct,
        winRatePct = winRatePct,
        profitFactor = profitFactor,
        avgWin = avgWin,
        avgLoss = avgLoss,
        payoffRatio = payoffRatio,
        bestTrade = bestTrade,
        worstTrade = worstTrade,
        avgHoldingDays = avgHoldingDays,
        closedTradesCount = closedCount,
        openSwingTradesCount = openCount,
        winningCount = winningCount,
        losingCount = losingCount
    )
}
