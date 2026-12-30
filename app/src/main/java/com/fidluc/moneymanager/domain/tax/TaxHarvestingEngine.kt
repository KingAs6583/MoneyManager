package com.fidluc.moneymanager.domain.tax

import com.fidluc.moneymanager.core.utils.FinancialMathUtils
import com.fidluc.moneymanager.data.database.entity.InvestmentPositionEntity
import com.fidluc.moneymanager.data.database.model.IntentTag
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.math.min

/**
 * Statutory Section 112A Tax-Free Capital Gains & Section 70/71 Tax-Loss Harvesting Engine.
 * Conforms to Budget 2024 LTCG ₹1.25L exemption limits and strict legal loss set-off rules.
 */
object TaxHarvestingEngine {

    /**
     * Evaluates open portfolio positions against current fiscal year's realized gains
     * to identify tax-free exemption harvesting and tax-loss set-off opportunities.
     */
    fun computeHarvestingOpportunities(
        positions: List<InvestmentPositionEntity>,
        realizedCgSummary: CapitalGainsSummary,
        config: TaxPolicyConfig = TaxPolicyConfig(),
        profile: TaxProfileModel? = null,
        currentTimestamp: Long = System.currentTimeMillis()
    ): TaxHarvestingSummary {
        val annualLimit = profile?.ltcgAnnualExemption ?: config.ltcgExemptionLimit
        val realizedLtcgSoFar = realizedCgSummary.exemptLtcg.coerceAtLeast(0.0)
        val realizedEquityLtcg = realizedCgSummary.equityLtcg
        val remainingLtcgExemption = FinancialMathUtils.roundTo(
            (annualLimit - realizedLtcgSoFar).coerceAtLeast(0.0),
            2
        )

        val harvestOpportunities = mutableListOf<TaxHarvestingOpportunity>()
        val lossOpportunities = mutableListOf<TaxHarvestingOpportunity>()

        var totalHarvestableGains = 0.0
        var totalUnrealizedLosses = 0.0

        var currentRemainingExemption = remainingLtcgExemption
        val equityThreshold =
            (profile?.equityHoldingPeriodDays ?: config.equityHoldingPeriodDays).toLong()
        val otherThreshold =
            (profile?.otherAssetHoldingPeriodDays ?: config.otherAssetHoldingPeriodDays).toLong()
        val isIndia = profile == null || profile.countryCode.equals("IN", ignoreCase = true) ||
                profile.id.startsWith("in_") || profile.id.contains("_in_")

        for (pos in positions) {
            // Only examine long-term investment holdings (ignore swing/day trading positions)
            if (pos.intentTag != IntentTag.LONG_TERM) continue
            if (pos.quantity <= 0.0) continue

            val isEquityOrMutualFund = pos.assetType.equals("EQUITY", ignoreCase = true) ||
                    pos.assetType.equals("MUTUAL_FUND", ignoreCase = true) ||
                    pos.assetType.equals("ETF", ignoreCase = true)

            val hasValidStartDate = pos.startDate > 0L
            val holdingDays = if (hasValidStartDate) {
                TimeUnit.MILLISECONDS.toDays(
                    (currentTimestamp - pos.startDate).coerceAtLeast(0L)
                )
            } else 0L
            val isLongTerm = hasValidStartDate &&
                    (if (isEquityOrMutualFund) holdingDays >= equityThreshold else holdingDays >= otherThreshold)

            val pnl = pos.unrealizedPnl

            if (pnl > 0.0) {
                // Exemption Harvesting: Open profit in long-term holding
                // In India, Sec 112A exemption applies only to equity/mutual funds/ETFs;
                // non-IN profiles allow harvesting on any long-term capital asset.
                val eligibleAssetClass = if (isIndia) isEquityOrMutualFund else true
                if (eligibleAssetClass && isLongTerm && currentRemainingExemption > 0.0) {
                    val eligibleAmount =
                        FinancialMathUtils.roundTo(min(pnl, currentRemainingExemption), 2)
                    totalHarvestableGains += eligibleAmount
                    currentRemainingExemption =
                        FinancialMathUtils.roundTo(
                            (currentRemainingExemption - eligibleAmount).coerceAtLeast(
                                0.0
                            ), 2
                        )

                    val recommendation = if (isIndia) {
                        if (pnl <= eligibleAmount) {
                            "Book entire gain completely tax-free under Sec 112A before FY end"
                        } else {
                            "Book partial lot up to exemption ceiling completely tax-free"
                        }
                    } else {
                        if (pnl <= eligibleAmount) {
                            "Book entire long-term gain within statutory tax-free exemption limit"
                        } else {
                            "Book partial gain up to annual statutory exemption limit"
                        }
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
                // Tax-Loss Harvesting:
                val absLoss = FinancialMathUtils.roundTo(abs(pnl), 2)
                totalUnrealizedLosses += absLoss

                val recommendation = if (isIndia) {
                    if (isLongTerm) {
                        val limitLabel = if (annualLimit >= 100_000.0) {
                            String.format(Locale.ROOT, "%.2fL", annualLimit / 100_000.0)
                        } else {
                            String.format(Locale.ROOT, "%.0f", annualLimit)
                        }
                        "Long-Term Loss: Can legally set off against taxable LTCG exceeding $limitLabel"
                    } else {
                        "Short-Term Loss: Can legally set off against both STCG and taxable LTCG"
                    }
                } else {
                    if (isLongTerm) {
                        "Long-Term Capital Loss: Can offset long-term taxable capital gains"
                    } else {
                        "Short-Term Capital Loss: Can offset short-term and taxable capital gains"
                    }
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
            realizedEquityLtcg = realizedEquityLtcg,
            remainingLtcgExemption = remainingLtcgExemption,
            harvestableOpportunities = sortedHarvest,
            totalHarvestableGains = FinancialMathUtils.roundTo(totalHarvestableGains, 2),
            taxLossOffsetOpportunities = sortedLoss,
            totalUnrealizedLosses = FinancialMathUtils.roundTo(totalUnrealizedLosses, 2)
        )
    }
}
