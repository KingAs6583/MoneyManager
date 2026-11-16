package com.fidluc.moneymanager.feature.tax.engine

import com.fidluc.moneymanager.core.utils.FinancialMathUtils
import com.fidluc.moneymanager.data.database.entity.InvestmentPositionEntity
import com.fidluc.moneymanager.data.database.model.IntentTag
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.math.min

/**
 * Statutory Section 112A Tax-Free Capital Gains & Section 70/71 Tax-Loss Harvesting Engine.
 * Conforms to Budget 2024 LTCG ₹1.25L exemption limits and strict legal loss set-off rules.
 */
object TaxHarvestingEngine {

    const val STATUTORY_LTCG_EXEMPTION_LIMIT = 125_000.0 // Section 112A annual exemption

    /**
     * Evaluates open portfolio positions against current fiscal year's realized gains
     * to identify tax-free exemption harvesting and tax-loss set-off opportunities.
     */
    fun computeHarvestingOpportunities(
        positions: List<InvestmentPositionEntity>,
        realizedCgSummary: CapitalGainsSummary,
        config: TaxPolicyConfig = TaxPolicyConfig(),
        currentTimestamp: Long = System.currentTimeMillis()
    ): TaxHarvestingSummary {
        val annualLimit = config.ltcgExemptionLimit
        val realizedLtcgSoFar = realizedCgSummary.equityLtcg.coerceAtLeast(0.0)
        val remainingLtcgExemption = FinancialMathUtils.roundTo(
            (annualLimit - realizedLtcgSoFar).coerceAtLeast(0.0),
            2
        )

        val harvestOpportunities = mutableListOf<TaxHarvestingOpportunity>()
        val lossOpportunities = mutableListOf<TaxHarvestingOpportunity>()

        var totalHarvestableGains = 0.0
        var totalUnrealizedLosses = 0.0

        for (pos in positions) {
            // Only examine long-term investment holdings (ignore swing/day trading positions)
            if (pos.intentTag != IntentTag.LONG_TERM) continue
            if (pos.quantity <= 0.0) continue

            val isEquityOrMutualFund = pos.assetType.equals("EQUITY", ignoreCase = true) ||
                    pos.assetType.equals("MUTUAL_FUND", ignoreCase = true) ||
                    pos.assetType.equals("ETF", ignoreCase = true)

            val holdingDays = TimeUnit.MILLISECONDS.toDays(
                (currentTimestamp - pos.startDate).coerceAtLeast(0L)
            )
            val isLongTerm = if (isEquityOrMutualFund) holdingDays >= 365 else holdingDays >= 730

            val pnl = pos.unrealizedPnl

            if (pnl > 0.0) {
                // Section 112A Exemption Harvesting: Open profit in Equity held >= 365 days
                if (isEquityOrMutualFund && isLongTerm && remainingLtcgExemption > 0.0) {
                    val eligibleAmount =
                        FinancialMathUtils.roundTo(min(pnl, remainingLtcgExemption), 2)
                    totalHarvestableGains += eligibleAmount

                    val recommendation = if (pnl <= remainingLtcgExemption) {
                        "Book entire gain completely tax-free under Sec 112A before March 31"
                    } else {
                        "Book partial lot up to exemption ceiling completely tax-free"
                    }

                    harvestOpportunities.add(
                        TaxHarvestingOpportunity(
                            symbol = pos.symbol,
                            name = pos.name,
                            assetType = pos.assetType,
                            unrealizedPnl = FinancialMathUtils.roundTo(pnl, 2),
                            eligibleExemptionAmount = eligibleAmount,
                            holdingPeriodDays = holdingDays,
                            isLongTerm = true,
                            isLossHarvest = false,
                            recommendationText = recommendation
                        )
                    )
                }
            } else if (pnl < 0.0) {
                // Section 70/71 Tax-Loss Harvesting:
                val absLoss = FinancialMathUtils.roundTo(abs(pnl), 2)
                totalUnrealizedLosses += absLoss

                val recommendation = if (isLongTerm) {
                    "Long-Term Loss: Can legally set off against taxable LTCG exceeding 1.25L"
                } else {
                    "Short-Term Loss: Can legally set off against both STCG and taxable LTCG"
                }

                lossOpportunities.add(
                    TaxHarvestingOpportunity(
                        symbol = pos.symbol,
                        name = pos.name,
                        assetType = pos.assetType,
                        unrealizedPnl = FinancialMathUtils.roundTo(pnl, 2),
                        eligibleExemptionAmount = 0.0,
                        holdingPeriodDays = holdingDays,
                        isLongTerm = isLongTerm,
                        isLossHarvest = true,
                        recommendationText = recommendation
                    )
                )
            }
        }

        // Sort opportunities: highest exemption gain first, largest loss first
        val sortedHarvest = harvestOpportunities.sortedByDescending { it.eligibleExemptionAmount }
        val sortedLoss = lossOpportunities.sortedByDescending { abs(it.unrealizedPnl) }

        return TaxHarvestingSummary(
            annualLtcgExemptionLimit = annualLimit,
            realizedLtcgSoFar = realizedLtcgSoFar,
            remainingLtcgExemption = remainingLtcgExemption,
            harvestableOpportunities = sortedHarvest,
            totalHarvestableGains = FinancialMathUtils.roundTo(totalHarvestableGains, 2),
            taxLossOffsetOpportunities = sortedLoss,
            totalUnrealizedLosses = FinancialMathUtils.roundTo(totalUnrealizedLosses, 2)
        )
    }
}
