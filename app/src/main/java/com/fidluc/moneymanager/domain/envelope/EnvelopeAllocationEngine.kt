package com.fidluc.moneymanager.domain.envelope

import androidx.compose.runtime.Immutable
import com.fidluc.moneymanager.core.utils.FinancialMathUtils
import com.fidluc.moneymanager.data.database.entity.EnvelopeEntity
import com.fidluc.moneymanager.data.database.entity.EnvelopeRuleEntity
import com.fidluc.moneymanager.data.database.model.RuleType
import kotlin.math.max
import kotlin.math.min

/**
 * Single calculated distribution leg targeting an envelope from income rules.
 */
@Immutable
data class CalculatedEnvelopeAllocation(
    val envelopeId: Long,
    val envelopeName: String,
    val allocatedAmount: Double,
    val spilloverEnvelopeId: Long? = null,
    val spilloverEnvelopeName: String? = null,
    val spilloverAmount: Double = 0.0,
    val ruleType: RuleType,
    val ruleValue: Double
)

/**
 * Result of evaluating income allocation rules against an incoming transaction amount.
 */
@Immutable
data class IncomeAllocationResult(
    val totalIncome: Double,
    val totalAllocated: Double,
    val unallocatedPoolCash: Double,
    val allocations: List<CalculatedEnvelopeAllocation>
)

/**
 * Pure domain rules engine for automated virtual envelope income distribution.
 * Implements two-layer decoupled cash splitting, envelope cap enforcement,
 * spillover overflow routing, and liquid pool reconciliation.
 */
object EnvelopeAllocationEngine {

    /**
     * Evaluates category-specific allocation rules against the incoming amount.
     * Enforces:
     * 1. Fixed amount rules executed first by priority.
     * 2. Percentage rules evaluated against remaining income.
     * 3. Envelope cap checks with automatic overflow redirection to spillover envelope.
     * 4. Strict residual cash preservation in unallocated pool.
     */
    fun calculateAllocations(
        incomeAmount: Double,
        activeRules: List<EnvelopeRuleEntity>,
        envelopeMap: Map<Long, EnvelopeEntity>,
        currentBalances: Map<Long, Double> = emptyMap()
    ): IncomeAllocationResult {
        if (incomeAmount <= 0.0 || activeRules.isEmpty()) {
            return IncomeAllocationResult(
                totalIncome = max(0.0, incomeAmount),
                totalAllocated = 0.0,
                unallocatedPoolCash = max(0.0, incomeAmount),
                allocations = emptyList()
            )
        }

        var remainingCash = FinancialMathUtils.roundTo(incomeAmount, 2)
        val calculatedAllocations = mutableListOf<CalculatedEnvelopeAllocation>()

        // Sort rules by priority ascending (priority 0 executes before 1)
        val sortedRules = activeRules.filter { it.isActive }.sortedWith(
            compareBy<EnvelopeRuleEntity> { it.priority }.thenBy { it.id }
        )

        // Split into Fixed Amount rules (first pass) and Percentage rules (second pass)
        val fixedRules = sortedRules.filter { it.ruleType == RuleType.FIXED_AMOUNT }
        val percentageRules = sortedRules.filter { it.ruleType == RuleType.PERCENTAGE }

        // Pass 1: Fixed amount rules
        for (rule in fixedRules) {
            if (remainingCash <= 0.0) break
            val targetEnvelope = envelopeMap[rule.envelopeId] ?: continue
            val desiredAmount =
                FinancialMathUtils.roundTo(min(rule.allocationValue, remainingCash), 2)
            if (desiredAmount <= 0.0) continue

            val (directAmount, overflowAmount) = computeCapAndSpillover(
                desiredAmount = desiredAmount,
                targetEnvelope = targetEnvelope,
                currentBalance = currentBalances[rule.envelopeId] ?: 0.0
            )

            val spilloverEnvelope = rule.spilloverEnvelopeId?.let { envelopeMap[it] }
            calculatedAllocations.add(
                CalculatedEnvelopeAllocation(
                    envelopeId = targetEnvelope.id,
                    envelopeName = targetEnvelope.name,
                    allocatedAmount = directAmount,
                    spilloverEnvelopeId = rule.spilloverEnvelopeId,
                    spilloverEnvelopeName = spilloverEnvelope?.name,
                    spilloverAmount = overflowAmount,
                    ruleType = rule.ruleType,
                    ruleValue = rule.allocationValue
                )
            )

            remainingCash = FinancialMathUtils.roundTo(remainingCash - desiredAmount, 2)
        }

        // Pass 2: Percentage rules on net cash remaining after Pass 1 fixed deductions
        val cashAvailableForPercentages = remainingCash
        for (rule in percentageRules) {
            if (remainingCash <= 0.0) break
            val targetEnvelope = envelopeMap[rule.envelopeId] ?: continue
            val pctFraction = (rule.allocationValue / 100.0).coerceIn(0.0, 1.0)
            val computedAmount =
                FinancialMathUtils.roundTo(cashAvailableForPercentages * pctFraction, 2)
            val desiredAmount = FinancialMathUtils.roundTo(min(computedAmount, remainingCash), 2)
            if (desiredAmount <= 0.0) continue

            val (directAmount, overflowAmount) = computeCapAndSpillover(
                desiredAmount = desiredAmount,
                targetEnvelope = targetEnvelope,
                currentBalance = currentBalances[rule.envelopeId] ?: 0.0
            )

            val spilloverEnvelope = rule.spilloverEnvelopeId?.let { envelopeMap[it] }
            calculatedAllocations.add(
                CalculatedEnvelopeAllocation(
                    envelopeId = targetEnvelope.id,
                    envelopeName = targetEnvelope.name,
                    allocatedAmount = directAmount,
                    spilloverEnvelopeId = rule.spilloverEnvelopeId,
                    spilloverEnvelopeName = spilloverEnvelope?.name,
                    spilloverAmount = overflowAmount,
                    ruleType = rule.ruleType,
                    ruleValue = rule.allocationValue
                )
            )

            remainingCash = FinancialMathUtils.roundTo(remainingCash - desiredAmount, 2)
        }

        val totalAllocated = FinancialMathUtils.roundTo(incomeAmount - remainingCash, 2)
        val unallocatedPool = FinancialMathUtils.roundTo(remainingCash, 2)

        return IncomeAllocationResult(
            totalIncome = incomeAmount,
            totalAllocated = totalAllocated,
            unallocatedPoolCash = max(0.0, unallocatedPool),
            allocations = calculatedAllocations
        )
    }

    /**
     * Determines direct allocation and spillover based on envelope cap amount.
     */
    private fun computeCapAndSpillover(
        desiredAmount: Double,
        targetEnvelope: EnvelopeEntity,
        currentBalance: Double
    ): Pair<Double, Double> {
        val cap = targetEnvelope.capAmount
        if (cap <= 0.0) {
            return Pair(desiredAmount, 0.0)
        }

        val remainingCapacity = FinancialMathUtils.roundTo(max(0.0, cap - currentBalance), 2)
        val directAmount = FinancialMathUtils.roundTo(min(desiredAmount, remainingCapacity), 2)
        val overflowAmount = FinancialMathUtils.roundTo(desiredAmount - directAmount, 2)

        return Pair(directAmount, overflowAmount)
    }
}
