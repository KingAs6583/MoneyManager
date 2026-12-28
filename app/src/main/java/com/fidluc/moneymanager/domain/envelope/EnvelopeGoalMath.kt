package com.fidluc.moneymanager.domain.envelope

import androidx.compose.runtime.Immutable
import com.fidluc.moneymanager.core.utils.FinancialMathUtils
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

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

    private const val AVG_MS_PER_MONTH = 30.4375 * 24.0 * 60.0 * 60.0 * 1000.0

    fun computeSavingsGoalMetrics(
        balance: Double,
        targetAmount: Double,
        targetDate: Long?,
        avgMonthlyInflow: Double,
        nowMillis: Long = System.currentTimeMillis()
    ): SavingsGoalMetrics {
        val safeTarget = max(0.0, targetAmount)
        val remainingGap = FinancialMathUtils.roundFiat(max(0.0, safeTarget - balance))
        val progressPercent = if (safeTarget > 0.0) {
            ((balance / safeTarget) * 100.0).toInt().coerceIn(0, 100)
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
            if (safeTarget > 0.0 && !isComplete && avgMonthlyInflow > 0.0) {
            val monthsNeeded = ceil(remainingGap / avgMonthlyInflow)
            nowMillis + (monthsNeeded * AVG_MS_PER_MONTH).toLong()
        } else {
            null
        }

        return SavingsGoalMetrics(
            targetAmount = safeTarget,
            currentBalance = balance,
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
        val safeDep = max(0.0, accumulatedDepreciation)
        val safeCost = max(0.0, purchaseCost)
        val prefundedPercent = if (safeCost > 0.0) {
            ((reserveBalance / safeCost) * 100.0).toInt().coerceAtLeast(0)
        } else {
            0
        }
        val shortfall = FinancialMathUtils.roundFiat(max(0.0, safeDep - reserveBalance))
        return AssetReserveMetrics(
            reserveBalance = reserveBalance,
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
        val safePrincipal = max(0.0, remainingPrincipal)
        val safeBalance = max(0.0, reserveBalance)
        val cappedApplicable = FinancialMathUtils.roundFiat(min(safeBalance, safePrincipal))
        val remainingGap = FinancialMathUtils.roundFiat(max(0.0, safePrincipal - safeBalance))
        val coveragePct = if (safePrincipal > 0.0) {
            ((safeBalance / safePrincipal) * 100.0).toInt().coerceIn(0, 100)
        } else {
            100
        }

        val estimatedInterestSaved = if (cappedApplicable > 0.0 && annualInterestRatePct > 0.0) {
            val monthlyRate = (annualInterestRatePct / 100.0) / 12.0
            if (emiAmount != null && emiAmount > safePrincipal * monthlyRate) {
                val origMonths = computeRemainingMonths(safePrincipal, emiAmount, monthlyRate)
                val newPrincipal = max(0.0, safePrincipal - cappedApplicable)
                val newMonths = computeRemainingMonths(newPrincipal, emiAmount, monthlyRate)
                val origInterest = max(0.0, origMonths * emiAmount - safePrincipal)
                val newInterest = max(0.0, newMonths * emiAmount - newPrincipal)
                FinancialMathUtils.roundFiat(max(0.0, origInterest - newInterest))
            } else {
                // Simple 1-year interest avoidance fallback when EMI is unknown
                FinancialMathUtils.roundFiat(cappedApplicable * (annualInterestRatePct / 100.0))
            }
        } else {
            0.0
        }

        return DebtPayoffMetrics(
            reserveBalance = reserveBalance,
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
        val safeFloor = max(0.0, floorAmount)
        val delta = FinancialMathUtils.roundFiat(reserveBalance - safeFloor)
        return ReserveFloorMetrics(
            reserveBalance = reserveBalance,
            floorAmount = safeFloor,
            bufferDelta = delta,
            hasFloor = safeFloor > 0.0,
            isAboveFloor = delta >= 0.0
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
