package com.fidluc.moneymanager.domain.tax

import com.fidluc.moneymanager.core.utils.FinancialMathUtils
import com.fidluc.moneymanager.data.database.entity.InvestmentTradeEntity
import com.fidluc.moneymanager.data.database.model.IntentTag
import com.fidluc.moneymanager.data.database.model.TradeStatus
import com.fidluc.moneymanager.data.database.model.TradeType
import kotlin.math.abs
import kotlin.math.min

object CapitalGainsTaxEngine {

    const val BULLION_LTCG_RATE = 0.125 // 12.5% without indexation

    /**
     * Evaluates closed trades and asset liquidations to compute STCG, LTCG, exemptions, and capital gains tax.
     */
    fun computeCapitalGains(
        trades: List<InvestmentTradeEntity>,
        config: TaxPolicyConfig = TaxPolicyConfig()
    ): CapitalGainsSummary {
        var equityStcg = 0.0
        var equityLtcg = 0.0
        var tradingGains = 0.0
        var otherStcg = 0.0
        var otherLtcg = 0.0

        for (trade in trades) {
            val isClosedSell =
                (trade.tradeType == TradeType.SELL && trade.tradeStatus == TradeStatus.CLOSED) ||
                        (trade.tradeType == TradeType.SWING && trade.tradeStatus == TradeStatus.CLOSED)

            if (!isClosedSell) continue

            val gainOrLoss = trade.netPnl

            // IntentTag.TRADING represents speculative or active swing trading -> taxed as business income
            if (trade.intentTag == IntentTag.TRADING) {
                tradingGains += gainOrLoss
                continue
            }

            // Calculate holding period in days
            val entryTime = trade.tradeTimestamp
            val exitTime = trade.exitTimestamp ?: trade.tradeTimestamp
            val holdingDays = ((exitTime - entryTime) / (1000L * 60 * 60 * 24)).coerceAtLeast(0)

            val isEquityOrMutualFund = trade.assetType.equals("EQUITY", ignoreCase = true) ||
                    trade.assetType.equals("MUTUAL_FUND", ignoreCase = true) ||
                    trade.assetType.equals("ETF", ignoreCase = true)

            if (isEquityOrMutualFund) {
                // Listed equity / equity mutual funds: holding threshold from active tax policy/template
                if (holdingDays >= config.equityHoldingPeriodDays) {
                    equityLtcg += gainOrLoss
                } else {
                    equityStcg += gainOrLoss
                }
            } else {
                // Gold / Bullion / Physical Assets: holding threshold from active tax policy/template
                if (holdingDays >= config.otherAssetHoldingPeriodDays) {
                    otherLtcg += gainOrLoss
                } else {
                    otherStcg += gainOrLoss
                }
            }
        }

        // Net positive gains with Section 70/71 LTCL and STCL set-off
        var netEquityLtcg = equityLtcg
        var netOtherLtcg = otherLtcg

        // LTCL can offset LTCG across equity and other long-term assets
        if (netEquityLtcg < 0.0 && netOtherLtcg > 0.0) {
            val ltclAbs = abs(netEquityLtcg)
            val absorbed = min(ltclAbs, netOtherLtcg)
            netOtherLtcg -= absorbed
            netEquityLtcg += absorbed
        } else if (netOtherLtcg < 0.0 && netEquityLtcg > 0.0) {
            val ltclAbs = abs(netOtherLtcg)
            val absorbed = min(ltclAbs, netEquityLtcg)
            netEquityLtcg -= absorbed
            netOtherLtcg += absorbed
        }

        var netLtcg = netEquityLtcg.coerceAtLeast(0.0)
        var netOtherLtcgPos = netOtherLtcg.coerceAtLeast(0.0)
        var netEquityStcg = equityStcg
        var netOtherStcg = otherStcg
        // Country-independent STCL cross-offset between short-term buckets before spilling to LTCG;
        // keep non-equity STCG out of equityStcg's template stcgRate calculation.
        if (netEquityStcg < 0.0 && netOtherStcg > 0.0) {
            val absorbed = min(abs(netEquityStcg), netOtherStcg)
            netOtherStcg -= absorbed
            netEquityStcg += absorbed
        } else if (netOtherStcg < 0.0 && netEquityStcg > 0.0) {
            val absorbed = min(abs(netOtherStcg), netEquityStcg)
            netEquityStcg -= absorbed
            netOtherStcg += absorbed
        }
        var remainingStcl = (if (netEquityStcg < 0.0) abs(netEquityStcg) else 0.0) +
                (if (netOtherStcg < 0.0) abs(netOtherStcg) else 0.0)
        if (config.allowStclAgainstLtcg) {
            if (remainingStcl > 0.0 && netLtcg > 0.0) {
                val absorbed = min(remainingStcl, netLtcg)
                netLtcg -= absorbed
                remainingStcl -= absorbed
            }
            if (remainingStcl > 0.0 && netOtherLtcgPos > 0.0) {
                val absorbed = min(remainingStcl, netOtherLtcgPos)
                netOtherLtcgPos -= absorbed
            }
        }

        val positiveEquityStcg = netEquityStcg.coerceAtLeast(0.0)
        val positiveEquityLtcg = netLtcg
        val positiveOtherLtcg = netOtherLtcgPos

        // Section 112A LTCG Exemption (configurable, defaults to ₹1,25,000)
        val exemptLtcg = positiveEquityLtcg.coerceAtMost(config.ltcgExemptionLimit)
        val taxableEquityLtcg = (positiveEquityLtcg - exemptLtcg).coerceAtLeast(0.0)

        val stcgTax = FinancialMathUtils.roundTo(positiveEquityStcg * config.stcgRate, 2)
        val ltcgTax = FinancialMathUtils.roundTo(
            (taxableEquityLtcg * config.ltcgRate) + (positiveOtherLtcg * config.otherLtcgRate),
            2
        )
        val totalTax = FinancialMathUtils.roundTo(stcgTax + ltcgTax, 2)
        val totalGains = FinancialMathUtils.roundTo(
            equityStcg + equityLtcg + tradingGains + otherStcg + otherLtcg,
            2
        )

        return CapitalGainsSummary(
            equityStcg = FinancialMathUtils.roundTo(equityStcg, 2),
            equityLtcg = FinancialMathUtils.roundTo(equityLtcg, 2),
            exemptLtcg = FinancialMathUtils.roundTo(exemptLtcg, 2),
            taxableLtcg = FinancialMathUtils.roundTo(taxableEquityLtcg + positiveOtherLtcg, 2),
            tradingBusinessGains = FinancialMathUtils.roundTo(tradingGains, 2),
            otherStcg = FinancialMathUtils.roundTo(otherStcg, 2),
            otherLtcg = FinancialMathUtils.roundTo(otherLtcg, 2),
            totalRealizedGains = totalGains,
            stcgTax = stcgTax,
            ltcgTax = ltcgTax,
            totalCapitalGainsTax = totalTax
        )
    }
}
