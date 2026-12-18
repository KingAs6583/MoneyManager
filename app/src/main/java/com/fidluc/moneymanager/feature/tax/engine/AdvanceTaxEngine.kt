package com.fidluc.moneymanager.feature.tax.engine

import com.fidluc.moneymanager.core.utils.FinancialMathUtils
import com.fidluc.moneymanager.core.utils.FiscalYearContext
import com.fidluc.moneymanager.core.utils.FiscalYearStartMonth
import java.util.Calendar

object AdvanceTaxEngine {

    const val STATUTORY_LIABILITY_THRESHOLD =
        10_000.0 // Advance tax mandatory if net tax >= ₹10,000

    /**
     * Evaluates statutory Advance Tax milestones based on total tax liability and actual tax payments.
     *
     * @param totalTaxLiability Estimated annual tax liability (before deducting advance tax / TDS)
     * @param tdsWithheld TDS credits withheld at source
     * @param advanceTaxPaid Total advance tax paid to date
     * @param currentTimestamp Current evaluation time
     * @param fyContext Active Fiscal Year Context
     */
    fun evaluateMilestones(
        totalTaxLiability: Double,
        tdsWithheld: Double,
        advanceTaxPaid: Double,
        currentTimestamp: Long = System.currentTimeMillis(),
        fyContext: FiscalYearContext = FiscalYearContext(),
        config: TaxPolicyConfig = TaxPolicyConfig()
    ): List<AdvanceTaxMilestone> {
        val netTaxSubjectToAdvance = (totalTaxLiability - tdsWithheld).coerceAtLeast(0.0)
        val isExemptFromAdvanceTax = netTaxSubjectToAdvance < config.advanceTaxThreshold

        val (fyStart, _) = fyContext.getFiscalYearRange(currentTimestamp)
        val cal = Calendar.getInstance().apply { timeInMillis = fyStart }
        val startYear = cal.get(Calendar.YEAR)

        // Generate the 4 statutory milestone dates
        val milestonesConfig = if (fyContext.startMonth == FiscalYearStartMonth.APRIL) {
            // Standard Indian Income Tax Dates
            listOf(
                Triple("Q1", "June 15", 0.15),
                Triple("Q2", "September 15", 0.45),
                Triple("Q3", "December 15", 0.75),
                Triple("Q4", "March 15", 1.00)
            )
        } else {
            // Adapted for custom calendar quarters
            listOf(
                Triple("Q1", "End of Q1", 0.15),
                Triple("Q2", "End of Q2", 0.45),
                Triple("Q3", "End of Q3", 0.75),
                Triple("Q4", "End of Q4", 1.00)
            )
        }

        val result = mutableListOf<AdvanceTaxMilestone>()

        for ((index, config) in milestonesConfig.withIndex()) {
            val (qName, dateLabel, pct) = config

            // Precise milestone date timestamp calculation for any fiscal start month
            val targetMonth = (fyContext.startMonth.calendarMonth + (index * 3) + 2) % 12
            val milestoneYear =
                if (targetMonth < fyContext.startMonth.calendarMonth) startYear + 1 else startYear

            val milestoneCal = Calendar.getInstance().apply {
                set(Calendar.YEAR, milestoneYear)
                set(Calendar.MONTH, targetMonth)
                set(Calendar.DAY_OF_MONTH, 15)
                set(Calendar.HOUR_OF_DAY, 23)
                set(Calendar.MINUTE, 59)
                set(Calendar.SECOND, 59)
                set(Calendar.MILLISECOND, 999)
            }

            val milestoneTimestamp = milestoneCal.timeInMillis
            val isPastDue = currentTimestamp > milestoneTimestamp

            val targetAmount = if (isExemptFromAdvanceTax) 0.0 else FinancialMathUtils.roundTo(
                netTaxSubjectToAdvance * pct,
                2
            )
            val shortfall = (targetAmount - advanceTaxPaid).coerceAtLeast(0.0)
            val isFulfilled = advanceTaxPaid >= targetAmount || isExemptFromAdvanceTax

            result.add(
                AdvanceTaxMilestone(
                    quarterName = qName,
                    dueDateLabel = dateLabel,
                    cumulativePercentage = pct * 100.0,
                    cumulativeTargetAmount = targetAmount,
                    cumulativePaidAmount = FinancialMathUtils.roundTo(advanceTaxPaid, 2),
                    shortfallAmount = FinancialMathUtils.roundTo(shortfall, 2),
                    isFulfilled = isFulfilled,
                    isPastDue = isPastDue,
                    dueDateTimestamp = milestoneTimestamp
                )
            )
        }

        return result
    }
}
