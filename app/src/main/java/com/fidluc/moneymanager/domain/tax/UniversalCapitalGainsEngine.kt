package com.fidluc.moneymanager.domain.tax

import com.fidluc.moneymanager.core.utils.FinancialMathUtils
import com.fidluc.moneymanager.data.database.entity.InvestmentTradeEntity
import com.fidluc.moneymanager.data.database.model.IntentTag
import com.fidluc.moneymanager.data.database.model.TradeStatus
import java.util.concurrent.TimeUnit
import kotlin.math.abs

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
            val rawPnl = trade.netPnl
            if (!rawPnl.isFinite()) continue
            val netPnl = FinancialMathUtils.roundFiat(rawPnl)

            if (trade.intentTag == IntentTag.TRADING) {
                tradingGains += netPnl
                continue
            }

            val holdingDays =
                if (trade.tradeTimestamp > 0 && trade.exitTimestamp != null && trade.exitTimestamp > 0) {
                    TimeUnit.MILLISECONDS.toDays(trade.exitTimestamp - trade.tradeTimestamp)
                        .coerceAtLeast(0L)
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

        // Evaluate capital loss set-off (LTCL cross-offsets across equity/other LTCG;
        // STCL offsets STCG then LTCG if allowed by profile)
        var netEquityLtcg = equityLtcg
        var netOtherLtcg = otherLtcg
        if (netEquityLtcg < 0.0 && netOtherLtcg > 0.0) {
            val absorbed = minOf(abs(netEquityLtcg), netOtherLtcg)
            netOtherLtcg -= absorbed
            netEquityLtcg += absorbed
        } else if (netOtherLtcg < 0.0 && netEquityLtcg > 0.0) {
            val absorbed = minOf(abs(netOtherLtcg), netEquityLtcg)
            netEquityLtcg -= absorbed
            netOtherLtcg += absorbed
        }
        var netStcg = (equityStcg + otherStcg)

        fun absorbLtcg(lossAmount: Double): Double {
            var remaining = lossAmount
            if (remaining > 0.0 && netOtherLtcg > 0.0) {
                val used = minOf(remaining, netOtherLtcg)
                netOtherLtcg -= used
                remaining -= used
            }
            if (remaining > 0.0 && netEquityLtcg > 0.0) {
                val used = minOf(remaining, netEquityLtcg)
                netEquityLtcg -= used
                remaining -= used
            }
            return lossAmount - remaining
        }

        // 1. Intra-year STCL offsetting positive LTCG
        var stclSetOffAgainstLtcg = 0.0
        if (netStcg < 0.0 && (netEquityLtcg + netOtherLtcg) > 0.0 && profile.allowStclAgainstLtcg) {
            val absorbed = absorbLtcg(abs(netStcg))
            netStcg += absorbed
            stclSetOffAgainstLtcg = absorbed
        }

        // 2. Prior-year carried-forward STCL (offsets STCG first, then LTCG if allowed)
        var remainingPriorStcl =
            if (priorYearStcl.isFinite()) priorYearStcl.coerceAtLeast(0.0) else 0.0
        var priorStclUsed = 0.0
        if (remainingPriorStcl > 0.0 && netStcg > 0.0) {
            val used = minOf(remainingPriorStcl, netStcg)
            netStcg -= used
            remainingPriorStcl -= used
            priorStclUsed += used
        }
        if (remainingPriorStcl > 0.0 && (netEquityLtcg + netOtherLtcg) > 0.0 && profile.allowStclAgainstLtcg) {
            val used = absorbLtcg(remainingPriorStcl)
            remainingPriorStcl -= used
            priorStclUsed += used
        }

        // 3. Prior-year carried-forward LTCL (offsets LTCG only)
        var remainingPriorLtcl =
            if (priorYearLtcl.isFinite()) priorYearLtcl.coerceAtLeast(0.0) else 0.0
        var priorLtclUsed = 0.0
        if (remainingPriorLtcl > 0.0 && (netEquityLtcg + netOtherLtcg) > 0.0) {
            val used = absorbLtcg(remainingPriorLtcl)
            remainingPriorLtcl -= used
            priorLtclUsed += used
        }

        val netLtcg = netEquityLtcg + netOtherLtcg
        // Unabsorbed losses to carry forward
        val carryForwardStcl =
            (if (netStcg < 0.0) abs(netStcg) else 0.0) + remainingPriorStcl
        val carryForwardLtcgLoss =
            (if (netLtcg < 0.0) abs(netLtcg) else 0.0) + remainingPriorLtcl

        val positiveEquityLtcg = netEquityLtcg.coerceAtLeast(0.0)
        val positiveOtherLtcg = netOtherLtcg.coerceAtLeast(0.0)
        val remainingExemption = profile.ltcgAnnualExemption.coerceAtLeast(0.0)
        val isEquityOnlyExemption = profile.countryCode.equals("IN", ignoreCase = true)
        val exemptEquityLtcg = if (positiveEquityLtcg > 0.0 && remainingExemption > 0.0) {
            minOf(positiveEquityLtcg, remainingExemption)
        } else 0.0
        val exemptOtherLtcg = if (!isEquityOnlyExemption && positiveOtherLtcg > 0.0) {
            val leftoverExemption = (remainingExemption - exemptEquityLtcg).coerceAtLeast(0.0)
            minOf(positiveOtherLtcg, leftoverExemption)
        } else 0.0
        val exemptLtcg = exemptEquityLtcg + exemptOtherLtcg

        val taxableEquityLtcg = (positiveEquityLtcg - exemptEquityLtcg).coerceAtLeast(0.0)
        val taxableOtherLtcg = (positiveOtherLtcg - exemptOtherLtcg).coerceAtLeast(0.0)
        val taxableLtcg = taxableEquityLtcg + taxableOtherLtcg
        val taxableStcg = netStcg.coerceAtLeast(0.0)

        val ltcgTax = FinancialMathUtils.roundFiat(
            (taxableEquityLtcg * profile.ltcgRate) + (taxableOtherLtcg * profile.otherLtcgRate)
        )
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
