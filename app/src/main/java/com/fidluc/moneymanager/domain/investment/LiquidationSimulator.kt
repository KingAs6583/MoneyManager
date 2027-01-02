package com.fidluc.moneymanager.domain.investment

import androidx.compose.runtime.Immutable
import com.fidluc.moneymanager.core.utils.FinancialMathUtils
import com.fidluc.moneymanager.core.utils.TradingChargesCalculator
import com.fidluc.moneymanager.data.database.entity.InvestmentTradeEntity
import com.fidluc.moneymanager.data.database.model.AggregatedHolding
import com.fidluc.moneymanager.data.database.model.IntentTag
import com.fidluc.moneymanager.data.database.model.TradeType

/**
 * Capital gains holding period classification for exit simulation.
 */
enum class GainTerm {
    STCG,
    LTCG
}

/**
 * Editable assumptions for simulating broker holdings liquidation.
 * Defaults mirror [TradingChargesCalculator] delivery rules and current Indian equity tax rates.
 */
@Immutable
data class SimulatorAssumptions(
    val dpChargePerScrip: Double = DEFAULT_DP_CHARGE_PER_SCRIP,
    val stcgTaxRatePct: Double = DEFAULT_STCG_TAX_RATE_PCT,
    val ltcgTaxRatePct: Double = DEFAULT_LTCG_TAX_RATE_PCT,
    val applyLtcgExemption: Boolean = false,
    val ltcgExemptionAmount: Double = DEFAULT_LTCG_EXEMPTION_AMOUNT
) {
    companion object {
        const val DEFAULT_DP_CHARGE_PER_SCRIP = 15.93
        const val DEFAULT_STCG_TAX_RATE_PCT = 20.0
        const val DEFAULT_LTCG_TAX_RATE_PCT = 12.5
        const val DEFAULT_LTCG_EXEMPTION_AMOUNT = 125_000.0
    }
}

/**
 * Per-holding row produced by [LiquidationSimulator.simulate].
 */
@Immutable
data class HoldingSimulationRow(
    val symbol: String,
    val name: String,
    val assetType: String,
    val quantity: Double,
    val buyPrice: Double,
    val currentPrice: Double,
    val grossValue: Double,
    val grossGain: Double,
    val sellCharges: TradingChargesCalculator.ChargesBreakdown,
    val gainTerm: GainTerm,
    val estimatedTax: Double,
    val netInHand: Double,
    val isIncluded: Boolean
)

/**
 * Aggregate result of simulating liquidation of a broker's active equity/MF holdings.
 * Idle wallet cash is intentionally excluded.
 */
@Immutable
data class LiquidationSimulationResult(
    val rows: List<HoldingSimulationRow>,
    val includedCount: Int,
    val grossMarketValue: Double,
    val totalSellCharges: Double,
    val totalBrokerage: Double,
    val totalStt: Double,
    val totalExchangeAndSebi: Double,
    val totalGst: Double,
    val totalDpCharges: Double,
    val totalStcgGain: Double,
    val stcgTax: Double,
    val totalLtcgGain: Double,
    val ltcgTaxableGain: Double,
    val ltcgTax: Double,
    val totalTax: Double,
    val netInHandValue: Double
)

/**
 * Read-only, pure Kotlin simulator that estimates realistic in-hand cash
 * after deducting delivery sell charges, DP charges, and STCG/LTCG capital gains tax.
 */
object LiquidationSimulator {

    private const val ONE_YEAR_MILLIS = 365L * 86_400_000L
    private val SUPPORTED_ASSET_TYPES = setOf("STOCK", "EQUITY", "ETF", "MUTUAL_FUND", "MF")

    fun holdingKey(symbol: String, assetType: String): String =
        "${symbol.uppercase()}|${assetType.uppercase()}"

    /**
     * Auto-classifies a holding as [GainTerm.LTCG] when held for > 365 days
     * (and tagged `LONG_TERM` if open BUY lots exist from FIFO replay), else [GainTerm.STCG].
     */
    fun classifyDefaultGainTerm(
        holding: AggregatedHolding,
        buyTrades: List<InvestmentTradeEntity>,
        nowMs: Long = System.currentTimeMillis()
    ): GainTerm {
        val symbolTrades = buyTrades
            .filter {
                it.symbol.equals(holding.symbol, ignoreCase = true) &&
                        it.assetType.equals(holding.assetType, ignoreCase = true) &&
                        it.intentTag == IntentTag.LONG_TERM
            }
            .sortedBy { it.tradeTimestamp }
        val openLots = ArrayDeque<Triple<Long, Double, IntentTag>>()
        for (t in symbolTrades) {
            when (t.tradeType) {
                TradeType.BUY -> {
                    if (t.quantity > 0.0) {
                        openLots.addLast(Triple(t.tradeTimestamp, t.quantity, t.intentTag))
                    }
                }

                TradeType.SELL -> {
                    var toSell = t.quantity
                    while (toSell > 1e-8 && openLots.isNotEmpty()) {
                        val (ts, lotQty, tag) = openLots.removeFirst()
                        if (lotQty > toSell + 1e-8) {
                            openLots.addFirst(Triple(ts, lotQty - toSell, tag))
                            toSell = 0.0
                        } else {
                            toSell -= lotQty
                        }
                    }
                }

                else -> Unit
            }
        }
        val hasAnyTrades = symbolTrades.isNotEmpty()
        val oldestOpenLot = openLots.firstOrNull()
        val purchaseMs = when {
            oldestOpenLot != null -> oldestOpenLot.first
            hasAnyTrades -> return GainTerm.STCG
            else -> holding.startDate ?: return GainTerm.STCG
        }

        val heldOverOneYear = (nowMs - purchaseMs) > ONE_YEAR_MILLIS
        if (!heldOverOneYear) return GainTerm.STCG

        val isLongTermIntent = !hasAnyTrades || openLots.any { it.third == IntentTag.LONG_TERM }
        return if (isLongTermIntent) GainTerm.LTCG else GainTerm.STCG
    }

    /**
     * Runs the exit simulation over the broker's [holdings].
     *
     * Fixed-income holdings are excluded from equity sell-charge simulation.
     * [excludedSymbols] allows toggling individual holdings off without affecting DP counts or tax.
     * [termOverrides] allows overriding the auto-classified [GainTerm] per symbol.
     */
    fun simulate(
        holdings: List<AggregatedHolding>,
        trades: List<InvestmentTradeEntity>,
        assumptions: SimulatorAssumptions = SimulatorAssumptions(),
        excludedSymbols: Set<String> = emptySet(),
        termOverrides: Map<String, GainTerm> = emptyMap(),
        nowMs: Long = System.currentTimeMillis()
    ): LiquidationSimulationResult {
        val eligibleHoldings = holdings.filter {
            !it.isFixedIncome &&
                    it.totalQuantity > 0.0 &&
                    it.assetType.uppercase() in SUPPORTED_ASSET_TYPES
        }
        if (eligibleHoldings.isEmpty()) {
            return LiquidationSimulationResult(
                rows = emptyList(),
                includedCount = 0,
                grossMarketValue = 0.0,
                totalSellCharges = 0.0,
                totalBrokerage = 0.0,
                totalStt = 0.0,
                totalExchangeAndSebi = 0.0,
                totalGst = 0.0,
                totalDpCharges = 0.0,
                totalStcgGain = 0.0,
                stcgTax = 0.0,
                totalLtcgGain = 0.0,
                ltcgTaxableGain = 0.0,
                ltcgTax = 0.0,
                totalTax = 0.0,
                netInHandValue = 0.0
            )
        }

        val dpOverride =
            FinancialMathUtils.roundTo(assumptions.dpChargePerScrip.coerceAtLeast(0.0), 2)
        val stcgRate = assumptions.stcgTaxRatePct.coerceAtLeast(0.0) / 100.0
        val ltcgRate = assumptions.ltcgTaxRatePct.coerceAtLeast(0.0) / 100.0

        val baseRows = eligibleHoldings.map { holding ->
            val key = holdingKey(holding.symbol, holding.assetType)
            val isIncluded = key !in excludedSymbols
            val gainTerm = termOverrides[key] ?: classifyDefaultGainTerm(holding, trades, nowMs)
            val currentPrice = holding.currentPrice.coerceAtLeast(0.0)
            val buyPrice = holding.weightedAveragePrice.coerceAtLeast(0.0)
            val grossValue =
                FinancialMathUtils.roundTo(holding.currentMarketValue.coerceAtLeast(0.0), 2)
            val costBasis =
                FinancialMathUtils.roundTo(holding.totalInvestedAmount.coerceAtLeast(0.0), 2)
            val grossGain = FinancialMathUtils.roundTo(grossValue - costBasis, 2)

            val rawCharges = TradingChargesCalculator.calculateLegCharges(
                quantity = holding.totalQuantity,
                price = currentPrice,
                tradeType = TradeType.SELL,
                intentTag = IntentTag.LONG_TERM
            )
            val adjustedCharges = rawCharges.copy(
                dpCharges = dpOverride,
                totalCharges = FinancialMathUtils.roundTo(
                    rawCharges.brokerageFee +
                            rawCharges.stt +
                            rawCharges.stampDuty +
                            rawCharges.exchangeTurnoverFee +
                            rawCharges.sebiFee +
                            rawCharges.gst +
                            dpOverride,
                    2
                )
            )

            HoldingSimulationRow(
                symbol = holding.symbol,
                name = holding.name,
                assetType = holding.assetType,
                quantity = holding.totalQuantity,
                buyPrice = buyPrice,
                currentPrice = currentPrice,
                grossValue = grossValue,
                grossGain = grossGain,
                sellCharges = adjustedCharges,
                gainTerm = gainTerm,
                estimatedTax = 0.0,
                netInHand = FinancialMathUtils.roundTo(
                    grossValue - adjustedCharges.totalCharges,
                    2
                ),
                isIncluded = isIncluded
            )
        }

        val includedRows = baseRows.filter { it.isIncluded }
        val totalStcgGain = FinancialMathUtils.roundTo(
            includedRows.filter { it.gainTerm == GainTerm.STCG }.sumOf { it.grossGain },
            2
        )
        val totalLtcgGain = FinancialMathUtils.roundTo(
            includedRows.filter { it.gainTerm == GainTerm.LTCG }.sumOf { it.grossGain },
            2
        )

        val ltcgExemption = if (assumptions.applyLtcgExemption) {
            assumptions.ltcgExemptionAmount.coerceAtLeast(0.0)
        } else {
            0.0
        }
        val stcgTaxableGain = totalStcgGain.coerceAtLeast(0.0)
        val ltcgTaxableGain = FinancialMathUtils.roundTo(
            (totalLtcgGain - ltcgExemption).coerceAtLeast(0.0),
            2
        )
        val stcgTax = FinancialMathUtils.roundTo(stcgTaxableGain * stcgRate, 2)
        val ltcgTax = FinancialMathUtils.roundTo(ltcgTaxableGain * ltcgRate, 2)
        val totalTax = FinancialMathUtils.roundTo(stcgTax + ltcgTax, 2)

        val stcgAlloc = allocateTaxInPaise(
            totalTaxRupees = stcgTax,
            eligibleItems = baseRows.mapIndexedNotNull { idx, row ->
                if (row.isIncluded && row.gainTerm == GainTerm.STCG && row.grossGain > 0.0) {
                    idx to row.grossGain
                } else null
            }
        )
        val ltcgAlloc = allocateTaxInPaise(
            totalTaxRupees = ltcgTax,
            eligibleItems = baseRows.mapIndexedNotNull { idx, row ->
                if (row.isIncluded && row.gainTerm == GainTerm.LTCG && row.grossGain > 0.0) {
                    idx to row.grossGain
                } else null
            }
        )

        val finalRows = baseRows.mapIndexed { idx, row ->
            val rowTax = if (!row.isIncluded || row.grossGain <= 0.0) {
                0.0
            } else {
                when (row.gainTerm) {
                    GainTerm.STCG -> stcgAlloc[idx] ?: 0.0
                    GainTerm.LTCG -> ltcgAlloc[idx] ?: 0.0
                }
            }
            val netInHand = FinancialMathUtils.roundTo(
                row.grossValue - row.sellCharges.totalCharges - rowTax,
                2
            )
            row.copy(estimatedTax = rowTax, netInHand = netInHand)
        }

        val grossMarketValue = FinancialMathUtils.roundTo(includedRows.sumOf { it.grossValue }, 2)
        val totalBrokerage =
            FinancialMathUtils.roundTo(includedRows.sumOf { it.sellCharges.brokerageFee }, 2)
        val totalStt = FinancialMathUtils.roundTo(includedRows.sumOf { it.sellCharges.stt }, 2)
        val totalExchangeAndSebi = FinancialMathUtils.roundTo(
            includedRows.sumOf { it.sellCharges.exchangeTurnoverFee + it.sellCharges.sebiFee },
            2
        )
        val totalGst = FinancialMathUtils.roundTo(includedRows.sumOf { it.sellCharges.gst }, 2)
        val totalDpCharges =
            FinancialMathUtils.roundTo(includedRows.sumOf { it.sellCharges.dpCharges }, 2)
        val totalSellCharges =
            FinancialMathUtils.roundTo(includedRows.sumOf { it.sellCharges.totalCharges }, 2)
        val netInHandValue =
            FinancialMathUtils.roundTo(grossMarketValue - totalSellCharges - totalTax, 2)

        return LiquidationSimulationResult(
            rows = finalRows,
            includedCount = includedRows.size,
            grossMarketValue = grossMarketValue,
            totalSellCharges = totalSellCharges,
            totalBrokerage = totalBrokerage,
            totalStt = totalStt,
            totalExchangeAndSebi = totalExchangeAndSebi,
            totalGst = totalGst,
            totalDpCharges = totalDpCharges,
            totalStcgGain = totalStcgGain,
            stcgTax = stcgTax,
            totalLtcgGain = totalLtcgGain,
            ltcgTaxableGain = ltcgTaxableGain,
            ltcgTax = ltcgTax,
            totalTax = totalTax,
            netInHandValue = netInHandValue
        )
    }

    private fun allocateTaxInPaise(
        totalTaxRupees: Double,
        eligibleItems: List<Pair<Int, Double>>
    ): Map<Int, Double> {
        val totalPaise = kotlin.math.round(totalTaxRupees * 100.0).toLong()
        val gainSum = eligibleItems.sumOf { it.second }
        if (totalPaise <= 0L || gainSum <= 0.0 || eligibleItems.isEmpty()) return emptyMap()
        val baseAlloc = eligibleItems.map { (idx, gain) ->
            val exact = totalPaise * (gain / gainSum)
            val floored = kotlin.math.floor(exact).toLong()
            Triple(idx, floored, exact - floored)
        }
        var remainder = totalPaise - baseAlloc.sumOf { it.second }
        val result = HashMap<Int, Long>(baseAlloc.size)
        for ((idx, floored, _) in baseAlloc) {
            result[idx] = floored
        }
        val byFractionDesc = baseAlloc.sortedByDescending { it.third }
        var k = 0
        while (remainder > 0L && byFractionDesc.isNotEmpty()) {
            val idx = byFractionDesc[k % byFractionDesc.size].first
            result[idx] = (result[idx] ?: 0L) + 1L
            remainder--
            k++
        }
        return result.mapValues { it.value / 100.0 }
    }
}
