package com.fidluc.moneymanager.feature.tax.engine

import com.fidluc.moneymanager.core.utils.FinancialMathUtils
import com.fidluc.moneymanager.data.database.entity.InvestmentTradeEntity
import com.fidluc.moneymanager.data.database.model.IntentTag
import com.fidluc.moneymanager.data.database.model.TradeStatus
import java.util.concurrent.TimeUnit

/**
 * Universal Capital Gains Tax calculator parameterized by dynamic regional Tax Profiles.
 */
object UniversalCapitalGainsEngine {

    fun computeCapitalGains(
        trades: List<InvestmentTradeEntity>,
        profile: TaxProfileModel
    ): CapitalGainsSummary {
        var equityStcg = 0.0
        var equityLtcg = 0.0
        var tradingGains = 0.0
        var otherStcg = 0.0
        var otherLtcg = 0.0

        val closedTrades = trades.filter { it.tradeStatus == TradeStatus.CLOSED }

        for (trade in closedTrades) {
            val netPnl = FinancialMathUtils.roundFiat(trade.netPnl)

            if (trade.intentTag == IntentTag.TRADING) {
                tradingGains += netPnl
                continue
            }

            val holdingDays =
                if (trade.tradeTimestamp > 0 && trade.exitTimestamp != null && trade.exitTimestamp > 0) {
                    TimeUnit.MILLISECONDS.toDays(trade.exitTimestamp - trade.tradeTimestamp)
                } else {
                    0L
                }

            val isEquity = trade.assetType.equals("EQUITY", ignoreCase = true) ||
                    trade.assetType.equals("MUTUAL_FUND", ignoreCase = true) ||
                    trade.assetType.equals("ETF", ignoreCase = true)

            val thresholdDays = if (isEquity) {
                profile.equityHoldingPeriodDays
            } else {
                profile.otherAssetHoldingPeriodDays
            }

            val isLongTerm = holdingDays >= thresholdDays

            if (isEquity) {
                if (isLongTerm) {
                    equityLtcg += netPnl
                } else {
                    equityStcg += netPnl
                }
            } else {
                if (isLongTerm) {
                    otherLtcg += netPnl
                } else {
                    otherStcg += netPnl
                }
            }
        }

        // Evaluate capital loss set-off (STCL offsetting taxable LTCG)
        var netLtcg = (equityLtcg + otherLtcg)
        var netStcg = (equityStcg + otherStcg)

        if (netStcg < 0.0 && netLtcg > 0.0 && profile.allowStclAgainstLtcg) {
            val stclAbs = kotlin.math.abs(netStcg)
            netLtcg = (netLtcg - stclAbs).coerceAtLeast(0.0)
            netStcg = 0.0
        }

        val totalLtcg = netLtcg.coerceAtLeast(0.0)
        val remainingExemption = profile.ltcgAnnualExemption.coerceAtLeast(0.0)
        val exemptLtcg = if (totalLtcg > 0.0 && remainingExemption > 0.0) {
            Math.min(totalLtcg, remainingExemption)
        } else 0.0

        val taxableLtcg = (totalLtcg - exemptLtcg).coerceAtLeast(0.0)
        val taxableStcg = netStcg.coerceAtLeast(0.0)

        val ltcgTax = FinancialMathUtils.roundFiat(taxableLtcg * profile.ltcgRate)
        val stcgTax = FinancialMathUtils.roundFiat(taxableStcg * profile.stcgRate)
        val totalCapGainsTax = FinancialMathUtils.roundFiat(ltcgTax + stcgTax)

        val totalRealized = FinancialMathUtils.roundFiat(
            equityStcg + equityLtcg + tradingGains + otherStcg + otherLtcg
        )

        return CapitalGainsSummary(
            equityStcg = FinancialMathUtils.roundFiat(equityStcg),
            equityLtcg = FinancialMathUtils.roundFiat(equityLtcg),
            exemptLtcg = FinancialMathUtils.roundFiat(exemptLtcg),
            taxableLtcg = FinancialMathUtils.roundFiat(taxableLtcg),
            tradingBusinessGains = FinancialMathUtils.roundFiat(tradingGains),
            otherStcg = FinancialMathUtils.roundFiat(otherStcg),
            otherLtcg = FinancialMathUtils.roundFiat(otherLtcg),
            totalRealizedGains = totalRealized,
            stcgTax = stcgTax,
            ltcgTax = ltcgTax,
            totalCapitalGainsTax = totalCapGainsTax
        )
    }
}
