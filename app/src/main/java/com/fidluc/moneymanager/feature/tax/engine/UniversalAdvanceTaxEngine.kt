package com.fidluc.moneymanager.feature.tax.engine

import com.fidluc.moneymanager.core.utils.FinancialMathUtils
import java.util.Calendar

/**
 * Universal statutory Advance or Estimated Tax milestone evaluator parameterized by the active Tax Profile.
 */
object UniversalAdvanceTaxEngine {

    fun computeMilestones(
        netEstimatedTaxLiability: Double,
        cumulativeAdvanceTaxPaidSoFar: Double,
        fiscalYearStartMillis: Long,
        profile: TaxProfileModel
    ): List<AdvanceTaxMilestone> {
        if (profile.advanceTaxSchedule.isEmpty()) return emptyList()

        val cal = Calendar.getInstance()
        cal.timeInMillis = fiscalYearStartMillis
        val fyStartYear = cal.get(Calendar.YEAR)
        val currentTime = System.currentTimeMillis()

        val effectiveLiability =
            if (profile.advanceTaxThreshold > 0.0 && netEstimatedTaxLiability < profile.advanceTaxThreshold) {
                0.0
            } else {
                netEstimatedTaxLiability
            }

        return profile.advanceTaxSchedule.map { item ->
            // Milestone due date calculation
            val dueCal = Calendar.getInstance()
            // If milestone month is before the fiscal start month, it rolls into the next calendar year
            val milestoneYear =
                if (item.month < profile.fiscalYearStartMonth) fyStartYear + 1 else fyStartYear
            dueCal.set(Calendar.YEAR, milestoneYear)
            dueCal.set(Calendar.MONTH, item.month - 1)
            dueCal.set(Calendar.DAY_OF_MONTH, 1)
            val clampedDay = item.day.coerceIn(1, dueCal.getActualMaximum(Calendar.DAY_OF_MONTH))
            dueCal.set(Calendar.DAY_OF_MONTH, clampedDay)
            dueCal.set(Calendar.HOUR_OF_DAY, 23)
            dueCal.set(Calendar.MINUTE, 59)
            dueCal.set(Calendar.SECOND, 59)
            dueCal.set(Calendar.MILLISECOND, 999)
            val dueTimestamp = dueCal.timeInMillis

            val targetAmount = FinancialMathUtils.roundFiat(
                (effectiveLiability * item.pct) / 100.0
            )
            val shortfall = (targetAmount - cumulativeAdvanceTaxPaidSoFar).coerceAtLeast(0.0)
            val isFulfilled =
                targetAmount == 0.0 || (cumulativeAdvanceTaxPaidSoFar >= targetAmount)
            val isPastDue = currentTime > dueTimestamp && !isFulfilled && targetAmount > 0.0

            val monthNames = arrayOf(
                "Jan", "Feb", "Mar", "Apr", "May", "Jun",
                "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"
            )
            val monthLabel = monthNames.getOrElse(item.month - 1) { "Month ${item.month}" }
            val dueDateLabel = "$monthLabel ${item.day}"

            AdvanceTaxMilestone(
                quarterName = item.quarter,
                dueDateLabel = dueDateLabel,
                cumulativePercentage = item.pct,
                cumulativeTargetAmount = targetAmount,
                cumulativePaidAmount = cumulativeAdvanceTaxPaidSoFar,
                shortfallAmount = FinancialMathUtils.roundFiat(shortfall),
                isFulfilled = isFulfilled,
                isPastDue = isPastDue,
                dueDateTimestamp = dueTimestamp
            )
        }
    }
}
