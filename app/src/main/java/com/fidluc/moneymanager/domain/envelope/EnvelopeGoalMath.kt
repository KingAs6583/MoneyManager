package com.fidluc.moneymanager.domain.envelope

import androidx.compose.runtime.Immutable
import com.fidluc.moneymanager.core.utils.FinancialMathUtils
import com.fidluc.moneymanager.data.database.model.EnvelopeType
import com.fidluc.moneymanager.data.database.model.RolloverMode
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

@Immutable
data class EnvelopeProgressMetrics(
    val isSpending: Boolean,
    val hasTarget: Boolean,
    val hasCap: Boolean,
    val progressPercent: Int,
    val progressRatio: Float,
    val label: String
)

@Immutable
data class SavingsGoalMetrics(
    val targetAmount: Double,
    val currentBalance: Double,
    val remainingGap: Double,
    val progressPercent: Int,
    val requiredMonthlyContribution: Double?,
    val estimatedCompletionMillis: Long?,
    val isComplete: Boolean
)

@Immutable
data class AssetReserveMetrics(
    val reserveBalance: Double,
    val accumulatedDepreciation: Double,
    val purchaseCost: Double,
    val prefundedPercent: Int,
    val shortfallVsDepreciation: Double,
    val isUnderfunded: Boolean
)

@Immutable
data class DebtPayoffMetrics(
    val reserveBalance: Double,
    val remainingPrincipal: Double,
    val payoffCoveragePercent: Int,
    val remainingGap: Double,
    val cappedApplicableAmount: Double,
    val estimatedInterestSaved: Double
)

@Immutable
data class ReserveFloorMetrics(
    val reserveBalance: Double,
    val floorAmount: Double,
    val bufferDelta: Double,
    val hasFloor: Boolean,
    val isAboveFloor: Boolean
)

/**
 * Pure domain calculations for Envelope Type-specific health & goal cards.
 * Zero DB or Compose dependencies.
 */
object EnvelopeGoalMath {

    const val AVG_MS_PER_MONTH = 30.4375 * 24.0 * 60.0 * 60.0 * 1000.0

    private fun Double.finiteOrZero(): Double = if (isFinite()) this else 0.0

    fun computeSavingsGoalMetrics(
        balance: Double,
        targetAmount: Double,
        targetDate: Long?,
        avgMonthlyInflow: Double,
        nowMillis: Long = System.currentTimeMillis()
    ): SavingsGoalMetrics {
        val safeBalance = balance.finiteOrZero()
        val safeTarget = max(0.0, targetAmount.finiteOrZero())
        val safeInflow = avgMonthlyInflow.finiteOrZero()
        val remainingGap = FinancialMathUtils.roundFiat(max(0.0, safeTarget - safeBalance))
        val progressPercent = if (safeTarget > 0.0) {
            ((safeBalance / safeTarget) * 100.0).toInt().coerceIn(0, 100)
        } else {
            0
        }
        val isComplete = safeTarget > 0.0 && remainingGap <= 0.0

        val requiredMonthly =
            if (safeTarget > 0.0 && !isComplete && targetDate != null && targetDate > nowMillis) {
                val monthsLeft = max(1.0, (targetDate - nowMillis) / AVG_MS_PER_MONTH)
                FinancialMathUtils.roundFiat(remainingGap / monthsLeft)
            } else {
                null
            }

        val estimatedCompletionMillis =
            if (safeTarget > 0.0 && !isComplete && safeInflow > 0.0) {
                val monthsNeeded = ceil(remainingGap / safeInflow)
                nowMillis + (monthsNeeded * AVG_MS_PER_MONTH).toLong()
            } else {
                null
            }

        return SavingsGoalMetrics(
            targetAmount = safeTarget,
            currentBalance = safeBalance,
            remainingGap = remainingGap,
            progressPercent = progressPercent,
            requiredMonthlyContribution = requiredMonthly,
            estimatedCompletionMillis = estimatedCompletionMillis,
            isComplete = isComplete
        )
    }

    fun computeAssetReserveMetrics(
        reserveBalance: Double,
        accumulatedDepreciation: Double,
        purchaseCost: Double
    ): AssetReserveMetrics {
        val safeBalance = reserveBalance.finiteOrZero()
        val safeDep = max(0.0, accumulatedDepreciation.finiteOrZero())
        val safeCost = max(0.0, purchaseCost.finiteOrZero())
        val prefundedPercent = if (safeCost > 0.0) {
            ((safeBalance / safeCost) * 100.0).toInt().coerceAtLeast(0)
        } else {
            0
        }
        val shortfall = FinancialMathUtils.roundFiat(max(0.0, safeDep - safeBalance))
        return AssetReserveMetrics(
            reserveBalance = safeBalance,
            accumulatedDepreciation = safeDep,
            purchaseCost = safeCost,
            prefundedPercent = prefundedPercent,
            shortfallVsDepreciation = shortfall,
            isUnderfunded = safeDep > 0.0 && shortfall > 0.0
        )
    }

    fun computeDebtPayoffMetrics(
        reserveBalance: Double,
        remainingPrincipal: Double,
        annualInterestRatePct: Double,
        emiAmount: Double?
    ): DebtPayoffMetrics {
        val safePrincipal = max(0.0, remainingPrincipal.finiteOrZero())
        val safeBalance = max(0.0, reserveBalance.finiteOrZero())
        val safeRate = max(0.0, annualInterestRatePct.finiteOrZero())
        val safeEmi = emiAmount?.takeIf { it.isFinite() && it > 0.0 }
        val cappedApplicable = FinancialMathUtils.roundFiat(min(safeBalance, safePrincipal))
        val remainingGap = FinancialMathUtils.roundFiat(max(0.0, safePrincipal - safeBalance))
        val coveragePct = if (safePrincipal > 0.0) {
            ((safeBalance / safePrincipal) * 100.0).toInt().coerceIn(0, 100)
        } else {
            100
        }

        val estimatedInterestSaved = if (cappedApplicable > 0.0 && safeRate > 0.0) {
            val monthlyRate = (safeRate / 100.0) / 12.0
            if (safeEmi != null && safeEmi > safePrincipal * monthlyRate) {
                val origMonths = computeRemainingMonths(safePrincipal, safeEmi, monthlyRate)
                val newPrincipal = max(0.0, safePrincipal - cappedApplicable)
                val newMonths = computeRemainingMonths(newPrincipal, safeEmi, monthlyRate)
                val origInterest = max(0.0, origMonths * safeEmi - safePrincipal)
                val newInterest = max(0.0, newMonths * safeEmi - newPrincipal)
                FinancialMathUtils.roundFiat(max(0.0, origInterest - newInterest))
            } else {
                // Simple 1-year interest avoidance fallback when EMI is unknown
                FinancialMathUtils.roundFiat(cappedApplicable * (safeRate / 100.0))
            }
        } else {
            0.0
        }

        return DebtPayoffMetrics(
            reserveBalance = reserveBalance.finiteOrZero(),
            remainingPrincipal = safePrincipal,
            payoffCoveragePercent = coveragePct,
            remainingGap = remainingGap,
            cappedApplicableAmount = cappedApplicable,
            estimatedInterestSaved = estimatedInterestSaved
        )
    }

    fun computeReserveFloorMetrics(
        reserveBalance: Double,
        floorAmount: Double
    ): ReserveFloorMetrics {
        val safeBalance = reserveBalance.finiteOrZero()
        val safeFloor = max(0.0, floorAmount.finiteOrZero())
        val delta = FinancialMathUtils.roundFiat(safeBalance - safeFloor)
        return ReserveFloorMetrics(
            reserveBalance = safeBalance,
            floorAmount = safeFloor,
            bufferDelta = delta,
            hasFloor = safeFloor > 0.0,
            isAboveFloor = delta >= 0.0
        )
    }

    fun computeEnvelopeProgress(
        envelopeType: EnvelopeType,
        rolloverMode: RolloverMode,
        currentBalance: Double,
        totalSpent: Double,
        monthlyTarget: Double,
        capAmount: Double
    ): EnvelopeProgressMetrics {
        val safeBalance = currentBalance.finiteOrZero()
        val safeSpent = totalSpent.finiteOrZero()
        val safeTarget = monthlyTarget.finiteOrZero()
        val safeCap = capAmount.finiteOrZero()

        val isSpending = envelopeType == EnvelopeType.SPENDING ||
                rolloverMode == RolloverMode.SWEEP_TO_POOL
        val hasTarget = safeTarget > 0.0
        val hasCap = safeCap > 0.0
        val ceiling = if (hasCap) safeCap else safeTarget

        val progressPct = when {
            isSpending && hasTarget -> ((safeSpent / safeTarget) * 100.0).toInt().coerceAtLeast(0)
            !isSpending && ceiling > 0.0 -> ((safeBalance / ceiling) * 100.0).toInt()
                .coerceAtLeast(0)

            isSpending && hasCap -> ((safeBalance / safeCap) * 100.0).toInt().coerceAtLeast(0)
            else -> 0
        }
        val progressRatio = (progressPct / 100f).coerceIn(0f, 1f)
        val label = when {
            isSpending && hasTarget -> "$progressPct% Spent"
            !isSpending && ceiling > 0.0 -> "$progressPct% Accumulated"
            else -> "$progressPct%"
        }
        return EnvelopeProgressMetrics(
            isSpending = isSpending,
            hasTarget = hasTarget,
            hasCap = hasCap,
            progressPercent = progressPct,
            progressRatio = progressRatio,
            label = label
        )
    }

    private fun computeRemainingMonths(
        principal: Double,
        emi: Double,
        monthlyRate: Double
    ): Double {
        if (principal <= 0.0 || emi <= 0.0 || monthlyRate <= 0.0) return 0.0
        val ratio = 1.0 - (principal * monthlyRate) / emi
        if (ratio <= 0.0) return 0.0
        return -kotlin.math.ln(ratio) / kotlin.math.ln(1.0 + monthlyRate)
    }
}
