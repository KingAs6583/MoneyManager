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
        profile: TaxProfileModel,
        priorYearStcl: Double = 0.0,
        priorYearLtcl: Double = 0.0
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

        // Evaluate capital loss set-off (STCL offsets STCG then LTCG if allowed; LTCL offsets LTCG only)
        var netLtcg = (equityLtcg + otherLtcg)
        var netStcg = (equityStcg + otherStcg)

        // 1. Intra-year STCL offsetting positive LTCG
        var stclSetOffAgainstLtcg = 0.0
        if (netStcg < 0.0 && netLtcg > 0.0 && profile.allowStclAgainstLtcg) {
            val stclAbs = kotlin.math.abs(netStcg)
            val absorbed = minOf(stclAbs, netLtcg)
            netLtcg -= absorbed
            netStcg += absorbed
            stclSetOffAgainstLtcg = absorbed
        }

        // 2. Prior-year carried-forward STCL (offsets STCG first, then LTCG if allowed)
        var remainingPriorStcl = priorYearStcl.coerceAtLeast(0.0)
        var priorStclUsed = 0.0
        if (remainingPriorStcl > 0.0 && netStcg > 0.0) {
            val used = minOf(remainingPriorStcl, netStcg)
            netStcg -= used
            remainingPriorStcl -= used
            priorStclUsed += used
        }
        if (remainingPriorStcl > 0.0 && netLtcg > 0.0 && profile.allowStclAgainstLtcg) {
            val used = minOf(remainingPriorStcl, netLtcg)
            netLtcg -= used
            remainingPriorStcl -= used
            priorStclUsed += used
        }

        // 3. Prior-year carried-forward LTCL (offsets LTCG only)
        var remainingPriorLtcl = priorYearLtcl.coerceAtLeast(0.0)
        var priorLtclUsed = 0.0
        if (remainingPriorLtcl > 0.0 && netLtcg > 0.0) {
            val used = minOf(remainingPriorLtcl, netLtcg)
            netLtcg -= used
            remainingPriorLtcl -= used
            priorLtclUsed += used
        }

        // Unabsorbed losses to carry forward
        val carryForwardStcl =
            (if (netStcg < 0.0) kotlin.math.abs(netStcg) else 0.0) + remainingPriorStcl
        val carryForwardLtcgLoss =
            (if (netLtcg < 0.0) kotlin.math.abs(netLtcg) else 0.0) + remainingPriorLtcl

        val totalLtcg = netLtcg.coerceAtLeast(0.0)
        val remainingExemption = profile.ltcgAnnualExemption.coerceAtLeast(0.0)
        val exemptLtcg = if (totalLtcg > 0.0 && remainingExemption > 0.0) {
            minOf(totalLtcg, remainingExemption)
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
            totalCapitalGainsTax = totalCapGainsTax,
            stclSetOffAgainstLtcg = FinancialMathUtils.roundFiat(stclSetOffAgainstLtcg),
            priorYearStclUsed = FinancialMathUtils.roundFiat(priorStclUsed),
            priorYearLtclUsed = FinancialMathUtils.roundFiat(priorLtclUsed),
            carryForwardStcl = FinancialMathUtils.roundFiat(carryForwardStcl),
            carryForwardLtcgLoss = FinancialMathUtils.roundFiat(carryForwardLtcgLoss)
        )
    }
}
