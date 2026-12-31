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
        if (!incomeAmount.isFinite() || incomeAmount <= 0.0 || activeRules.isEmpty()) {
            val safeIncome = if (incomeAmount.isFinite() && incomeAmount > 0.0) {
                FinancialMathUtils.roundTo(incomeAmount, 2)
            } else {
                0.0
            }
            return IncomeAllocationResult(
                totalIncome = safeIncome,
                totalAllocated = 0.0,
                unallocatedPoolCash = safeIncome,
                allocations = emptyList()
            )
        }

        val startingCash = FinancialMathUtils.roundTo(incomeAmount, 2)
        var remainingCash = startingCash
        val calculatedAllocations = mutableListOf<CalculatedEnvelopeAllocation>()

        // Partition active rules into Fixed Amount and Percentage rules in a single pass
        val fixedRules = mutableListOf<EnvelopeRuleEntity>()
        val percentageRules = mutableListOf<EnvelopeRuleEntity>()
        for (rule in activeRules) {
            if (!rule.isActive || !rule.allocationValue.isFinite() || rule.allocationValue <= 0.0) continue
            if (rule.ruleType == RuleType.FIXED_AMOUNT) {
                fixedRules.add(rule)
            } else if (rule.ruleType == RuleType.PERCENTAGE) {
                percentageRules.add(rule)
            }
        }
        val comparator = compareBy<EnvelopeRuleEntity> { it.priority }.thenBy { it.id }
        fixedRules.sortWith(comparator)
        percentageRules.sortWith(comparator)

        val runningBalances = currentBalances.toMutableMap()

        // Pass 1: Fixed amount rules
        for (rule in fixedRules) {
            if (remainingCash <= 0.0) break
            val targetEnvelope = envelopeMap[rule.envelopeId] ?: continue
            val desiredAmount =
                FinancialMathUtils.roundTo(min(rule.allocationValue, remainingCash), 2)
            if (desiredAmount <= 0.0) continue

            val currentBal = runningBalances[targetEnvelope.id] ?: 0.0
            val (directAmount, rawOverflow) = computeCapAndSpillover(
                desiredAmount = desiredAmount,
                targetEnvelope = targetEnvelope,
                currentBalance = currentBal
            )
            runningBalances[targetEnvelope.id] =
                FinancialMathUtils.roundTo(currentBal + directAmount, 2)

            val spilloverEnvelope = rule.spilloverEnvelopeId?.let { envelopeMap[it] }
            val finalSpilloverAmount = if (spilloverEnvelope != null && rawOverflow > 0.0) {
                val spilloverBal = runningBalances[spilloverEnvelope.id] ?: 0.0
                val (spilloverDirect, _) = computeCapAndSpillover(
                    desiredAmount = rawOverflow,
                    targetEnvelope = spilloverEnvelope,
                    currentBalance = spilloverBal
                )
                runningBalances[spilloverEnvelope.id] =
                    FinancialMathUtils.roundTo(spilloverBal + spilloverDirect, 2)
                spilloverDirect
            } else {
                0.0
            }

            calculatedAllocations.add(
                CalculatedEnvelopeAllocation(
                    envelopeId = targetEnvelope.id,
                    envelopeName = targetEnvelope.name,
                    allocatedAmount = directAmount,
                    spilloverEnvelopeId = rule.spilloverEnvelopeId,
                    spilloverEnvelopeName = spilloverEnvelope?.name,
                    spilloverAmount = finalSpilloverAmount,
                    ruleType = rule.ruleType,
                    ruleValue = rule.allocationValue
                )
            )

            val actualConsumed = FinancialMathUtils.roundTo(directAmount + finalSpilloverAmount, 2)
            remainingCash = FinancialMathUtils.roundTo(remainingCash - actualConsumed, 2)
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

            val currentBal = runningBalances[targetEnvelope.id] ?: 0.0
            val (directAmount, rawOverflow) = computeCapAndSpillover(
                desiredAmount = desiredAmount,
                targetEnvelope = targetEnvelope,
                currentBalance = currentBal
            )
            runningBalances[targetEnvelope.id] =
                FinancialMathUtils.roundTo(currentBal + directAmount, 2)

            val spilloverEnvelope = rule.spilloverEnvelopeId?.let { envelopeMap[it] }
            val finalSpilloverAmount = if (spilloverEnvelope != null && rawOverflow > 0.0) {
                val spilloverBal = runningBalances[spilloverEnvelope.id] ?: 0.0
                val (spilloverDirect, _) = computeCapAndSpillover(
                    desiredAmount = rawOverflow,
                    targetEnvelope = spilloverEnvelope,
                    currentBalance = spilloverBal
                )
                runningBalances[spilloverEnvelope.id] =
                    FinancialMathUtils.roundTo(spilloverBal + spilloverDirect, 2)
                spilloverDirect
            } else {
                0.0
            }

            calculatedAllocations.add(
                CalculatedEnvelopeAllocation(
                    envelopeId = targetEnvelope.id,
                    envelopeName = targetEnvelope.name,
                    allocatedAmount = directAmount,
                    spilloverEnvelopeId = rule.spilloverEnvelopeId,
                    spilloverEnvelopeName = spilloverEnvelope?.name,
                    spilloverAmount = finalSpilloverAmount,
                    ruleType = rule.ruleType,
                    ruleValue = rule.allocationValue
                )
            )

            val actualConsumed = FinancialMathUtils.roundTo(directAmount + finalSpilloverAmount, 2)
            remainingCash = FinancialMathUtils.roundTo(remainingCash - actualConsumed, 2)
        }

        val totalAllocated = FinancialMathUtils.roundTo(startingCash - remainingCash, 2)
        val unallocatedPool = FinancialMathUtils.roundTo(remainingCash, 2)

        return IncomeAllocationResult(
            totalIncome = startingCash,
            totalAllocated = totalAllocated,
            unallocatedPoolCash = max(0.0, unallocatedPool),
            allocations = calculatedAllocations
        )
    }

    /**
     * Flattens an [IncomeAllocationResult] into parallel `(envelopeId to amount)` pairs and
     * `spilloverFlags` lists ready for ledger persistence.
     */
    fun flattenAllocations(
        result: IncomeAllocationResult
    ): Pair<List<Pair<Long, Double>>, List<Boolean>> {
        val pairs = mutableListOf<Pair<Long, Double>>()
        val flags = mutableListOf<Boolean>()
        for (alloc in result.allocations) {
            pairs.add(Pair(alloc.envelopeId, alloc.allocatedAmount))
            flags.add(false)
            if (alloc.spilloverEnvelopeId != null && alloc.spilloverAmount > 0.0) {
                pairs.add(Pair(alloc.spilloverEnvelopeId, alloc.spilloverAmount))
                flags.add(true)
            }
        }
        return pairs to flags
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
