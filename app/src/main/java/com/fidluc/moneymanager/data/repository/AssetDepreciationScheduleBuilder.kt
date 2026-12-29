package com.fidluc.moneymanager.data.repository

import com.fidluc.moneymanager.core.utils.FinancialMathUtils
import com.fidluc.moneymanager.data.database.entity.DepreciationScheduleEntity
import com.fidluc.moneymanager.data.database.model.DepreciationMethod
import java.util.Calendar
import kotlin.math.pow

/**
 * Pure schedule generator for capitalized physical asset depreciation.
 *
 * Per product decision (S6-Q1), [DepreciationMethod.SINKING_FUND] and [DepreciationMethod.ANNUITY]
 * post equal Straight-Line (SLM) schedules to the ledger while SIP-hedge and opportunity-cost
 * figures are shown as advisory guidance in the UI.
 */
internal object AssetDepreciationScheduleBuilder {

    fun buildSchedules(
        assetId: Long,
        purchaseDate: Long,
        purchaseCost: Double,
        salvageValue: Double,
        usefulLifeMonths: Int,
        depreciationMethod: DepreciationMethod
    ): List<DepreciationScheduleEntity> {
        val isStraightOrEqual = depreciationMethod == DepreciationMethod.STRAIGHT_LINE ||
                depreciationMethod == DepreciationMethod.SINKING_FUND ||
                depreciationMethod == DepreciationMethod.ANNUITY
        val isReducingBalance = depreciationMethod == DepreciationMethod.REDUCING_BALANCE
        if (usefulLifeMonths <= 0 || (!isStraightOrEqual && !isReducingBalance)) return emptyList()
        if (!purchaseCost.isFinite() || !salvageValue.isFinite()) return emptyList()
        if (purchaseCost <= 0.0 || purchaseCost <= salvageValue) return emptyList()

        val clampedSalvage = salvageValue.coerceAtLeast(0.0)
        val schedules = ArrayList<DepreciationScheduleEntity>(usefulLifeMonths)
        val calendar = Calendar.getInstance().apply { timeInMillis = purchaseDate }

        if (isReducingBalance) {
            // Exact WDV monthly rate from salvage value, falling back to 20% p.a. when salvage == 0.
            val monthlyRate = if (clampedSalvage > 0.0) {
                1.0 - (clampedSalvage / purchaseCost).pow(1.0 / usefulLifeMonths.toDouble())
            } else {
                1.0 - 0.80.pow(1.0 / 12.0)
            }
            var remainingBook = purchaseCost
            var accumulated = 0.0

            for (i in 1..usefulLifeMonths) {
                val periodAmount = if (i == usefulLifeMonths) {
                    FinancialMathUtils.roundFiat((remainingBook - clampedSalvage).coerceAtLeast(0.0))
                } else {
                    val raw = remainingBook * monthlyRate
                    val maxAllowed = (remainingBook - clampedSalvage).coerceAtLeast(0.0)
                    FinancialMathUtils.roundFiat(raw.coerceAtMost(maxAllowed))
                }
                accumulated = FinancialMathUtils.roundFiat(accumulated + periodAmount)
                remainingBook = FinancialMathUtils.roundFiat(
                    (purchaseCost - accumulated).coerceAtLeast(clampedSalvage)
                )
                calendar.add(Calendar.MONTH, 1)
                if (periodAmount > 0.0) {
                    schedules.add(
                        DepreciationScheduleEntity(
                            assetId = assetId,
                            periodIndex = i,
                            periodTimestamp = calendar.timeInMillis,
                            depreciationAmount = periodAmount,
                            accumulatedDepreciation = accumulated,
                            bookValue = remainingBook
                        )
                    )
                }
            }
            return schedules
        }

        val depreciableAmount = FinancialMathUtils.roundFiat(
            (purchaseCost - clampedSalvage).coerceAtLeast(0.0)
        )
        if (depreciableAmount <= 0.0) return emptyList()
        val baseMonthly = FinancialMathUtils.roundFiat(depreciableAmount / usefulLifeMonths)

        var accumulated = 0.0

        for (i in 1..usefulLifeMonths) {
            val periodAmount = if (i == usefulLifeMonths) {
                FinancialMathUtils.roundFiat((depreciableAmount - accumulated).coerceAtLeast(0.0))
            } else {
                baseMonthly
            }
            accumulated = FinancialMathUtils.roundFiat(accumulated + periodAmount)
            calendar.add(Calendar.MONTH, 1)
            val bookValue = FinancialMathUtils.roundFiat(
                (purchaseCost - accumulated).coerceAtLeast(clampedSalvage)
            )
            schedules.add(
                DepreciationScheduleEntity(
                    assetId = assetId,
                    periodIndex = i,
                    periodTimestamp = calendar.timeInMillis,
                    depreciationAmount = periodAmount,
                    accumulatedDepreciation = accumulated,
                    bookValue = bookValue
                )
            )
        }
        return schedules
    }
}
