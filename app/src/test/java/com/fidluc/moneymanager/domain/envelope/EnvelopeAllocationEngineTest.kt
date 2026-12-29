package com.fidluc.moneymanager.domain.envelope

import com.fidluc.moneymanager.data.database.entity.EnvelopeEntity
import com.fidluc.moneymanager.data.database.entity.EnvelopeRuleEntity
import com.fidluc.moneymanager.data.database.model.RuleType
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Unit tests for EnvelopeAllocationEngine verifying two-layer decoupled allocation,
 * fixed amount deduction priority, percentage splits, cap checking, spillover routing,
 * and liquid cash residual pool reconciliation.
 */
class EnvelopeAllocationEngineTest {

    @Test
    fun fixedAmountsDeductedFirst_thenPercentagesSplitResidual() {
        val rules = listOf(
            // Envelope 1: Fixed ₹5,000 (e.g. Savings)
            EnvelopeRuleEntity(
                id = 1L,
                envelopeId = 101L,
                incomeCategoryId = 1L,
                ruleType = RuleType.FIXED_AMOUNT,
                allocationValue = 5000.0,
                priority = 1
            ),
            // Envelope 2: Fixed ₹3,000 (e.g. Shares)
            EnvelopeRuleEntity(
                id = 2L,
                envelopeId = 102L,
                incomeCategoryId = 1L,
                ruleType = RuleType.FIXED_AMOUNT,
                allocationValue = 3000.0,
                priority = 2
            ),
            // Envelope 3: 30% of Income (30% of 20,000 = 6,000)
            EnvelopeRuleEntity(
                id = 3L,
                envelopeId = 103L,
                incomeCategoryId = 1L,
                ruleType = RuleType.PERCENTAGE,
                allocationValue = 30.0,
                priority = 3
            ),
            // Envelope 4: 15% of Income (15% of 20,000 = 3,000)
            EnvelopeRuleEntity(
                id = 4L,
                envelopeId = 104L,
                incomeCategoryId = 1L,
                ruleType = RuleType.PERCENTAGE,
                allocationValue = 15.0,
                priority = 4
            )
        )

        val envelopes = listOf(
            EnvelopeEntity(id = 101L, name = "Savings"),
            EnvelopeEntity(id = 102L, name = "Shares"),
            EnvelopeEntity(id = 103L, name = "Groceries"),
            EnvelopeEntity(id = 104L, name = "Emergency")
        )
        val envelopeMap = envelopes.associateBy { it.id }

        // Incoming Salary = ₹20,000
        // Fixed: ₹5,000 + ₹3,000 = ₹8,000.
        // Remainder after fixed = ₹12,000.
        // Groceries (30% of ₹12,000) = ₹3,600.
        // Emergency (15% of ₹12,000) = ₹1,800.
        // Unallocated Pool = 12,000 - 3,600 - 1,800 = ₹6,600.
        val plan = EnvelopeAllocationEngine.calculateAllocations(
            incomeAmount = 20000.0,
            activeRules = rules,
            envelopeMap = envelopeMap,
            currentBalances = emptyMap()
        )

        assertEquals(4, plan.allocations.size)
        assertEquals(
            5000.0,
            plan.allocations.first { it.envelopeId == 101L }.allocatedAmount,
            0.001
        )
        assertEquals(
            3000.0,
            plan.allocations.first { it.envelopeId == 102L }.allocatedAmount,
            0.001
        )
        assertEquals(
            3600.0,
            plan.allocations.first { it.envelopeId == 103L }.allocatedAmount,
            0.001
        )
        assertEquals(
            1800.0,
            plan.allocations.first { it.envelopeId == 104L }.allocatedAmount,
            0.001
        )
        assertEquals(13400.0, plan.totalAllocated, 0.001)
        assertEquals(6600.0, plan.unallocatedPoolCash, 0.001)
    }

    @Test
    fun percentageRulesCalculateAgainstNetRemainingCash_notGrossIncome() {
        val rules = listOf(
            EnvelopeRuleEntity(
                id = 1L,
                envelopeId = 101L,
                incomeCategoryId = 1L,
                ruleType = RuleType.FIXED_AMOUNT,
                allocationValue = 8000.0,
                priority = 1
            ),
            EnvelopeRuleEntity(
                id = 2L,
                envelopeId = 102L,
                incomeCategoryId = 1L,
                ruleType = RuleType.PERCENTAGE,
                allocationValue = 50.0,
                priority = 2
            ),
            EnvelopeRuleEntity(
                id = 3L,
                envelopeId = 103L,
                incomeCategoryId = 1L,
                ruleType = RuleType.PERCENTAGE,
                allocationValue = 50.0,
                priority = 3
            )
        )

        val envelopes = listOf(
            EnvelopeEntity(id = 101L, name = "Rent"),
            EnvelopeEntity(id = 102L, name = "Savings"),
            EnvelopeEntity(id = 103L, name = "Investments")
        )
        val envelopeMap = envelopes.associateBy { it.id }

        // Incoming Salary = ₹10,000
        // Pass 1: Fixed ₹8,000 Rent -> Remaining = ₹2,000
        // Pass 2: 50% Savings = ₹1,000, 50% Investments = ₹1,000
        // Total Allocated = ₹10,000, Unallocated = ₹0
        val plan = EnvelopeAllocationEngine.calculateAllocations(
            incomeAmount = 10000.0,
            activeRules = rules,
            envelopeMap = envelopeMap,
            currentBalances = emptyMap()
        )

        assertEquals(3, plan.allocations.size)
        assertEquals(
            8000.0,
            plan.allocations.first { it.envelopeId == 101L }.allocatedAmount,
            0.001
        )
        assertEquals(
            1000.0,
            plan.allocations.first { it.envelopeId == 102L }.allocatedAmount,
            0.001
        )
        assertEquals(
            1000.0,
            plan.allocations.first { it.envelopeId == 103L }.allocatedAmount,
            0.001
        )
        assertEquals(10000.0, plan.totalAllocated, 0.001)
        assertEquals(0.0, plan.unallocatedPoolCash, 0.001)
    }

    @Test
    fun capEnforcement_reroutesExcessToSpilloverEnvelope() {
        val rules = listOf(
            // Target Envelope: Fixed ₹5,000 with Spillover to Envelope 202L
            EnvelopeRuleEntity(
                id = 1L,
                envelopeId = 201L,
                incomeCategoryId = 1L,
                ruleType = RuleType.FIXED_AMOUNT,
                allocationValue = 5000.0,
                priority = 1,
                spilloverEnvelopeId = 202L
            )
        )

        val envelopes = listOf(
            EnvelopeEntity(id = 201L, name = "Emergency Fund", capAmount = 50000.0),
            EnvelopeEntity(id = 202L, name = "Opportunity Fund", capAmount = 0.0)
        )
        val envelopeMap = envelopes.associateBy { it.id }

        // Current balance in Emergency Fund is ₹48,000 (only room for ₹2,000 before hitting ₹50,000 cap)
        val currentBalances = mapOf(201L to 48000.0, 202L to 0.0)

        val plan = EnvelopeAllocationEngine.calculateAllocations(
            incomeAmount = 5000.0,
            activeRules = rules,
            envelopeMap = envelopeMap,
            currentBalances = currentBalances
        )

        // ₹2,000 to Emergency Fund (hits cap of 50,000)
        // ₹3,000 spillover to Opportunity Fund
        val emergencyAlloc = plan.allocations.first { it.envelopeId == 201L }

        assertEquals(2000.0, emergencyAlloc.allocatedAmount, 0.001)
        assertEquals(3000.0, emergencyAlloc.spilloverAmount, 0.001)
        assertEquals(202L, emergencyAlloc.spilloverEnvelopeId)
        assertEquals(5000.0, plan.totalAllocated, 0.001)
        assertEquals(0.0, plan.unallocatedPoolCash, 0.001)
    }

    @Test
    fun zeroRules_retainsEntireIncomeInUnallocatedCashPool() {
        val plan = EnvelopeAllocationEngine.calculateAllocations(
            incomeAmount = 50000.0,
            activeRules = emptyList(),
            envelopeMap = emptyMap(),
            currentBalances = emptyMap()
        )

        assertEquals(0, plan.allocations.size)
        assertEquals(0.0, plan.totalAllocated, 0.001)
        assertEquals(50000.0, plan.unallocatedPoolCash, 0.001)
    }

    @Test
    fun nonFiniteAndNegativeIncome_returnSafeZeroedResult() {
        val rules = listOf(
            EnvelopeRuleEntity(
                id = 1L,
                envelopeId = 10L,
                incomeCategoryId = 1L,
                ruleType = RuleType.PERCENTAGE,
                allocationValue = 50.0,
                priority = 1
            )
        )
        val envMap = mapOf(10L to EnvelopeEntity(id = 10L, name = "Bills"))

        for (bad in listOf(
            Double.NaN,
            Double.POSITIVE_INFINITY,
            Double.NEGATIVE_INFINITY,
            -100.0,
            0.0
        )) {
            val plan = EnvelopeAllocationEngine.calculateAllocations(bad, rules, envMap)
            assertEquals(0.0, plan.totalIncome, 0.001)
            assertEquals(0.0, plan.totalAllocated, 0.001)
            assertEquals(0.0, plan.unallocatedPoolCash, 0.001)
            assertEquals(0, plan.allocations.size)
        }
    }

    @Test
    fun threeDecimalIncome_roundsStartingCashWithoutDrift() {
        val rules = listOf(
            EnvelopeRuleEntity(
                id = 1L,
                envelopeId = 10L,
                incomeCategoryId = 1L,
                ruleType = RuleType.PERCENTAGE,
                allocationValue = 50.0,
                priority = 1
            )
        )
        val envMap = mapOf(10L to EnvelopeEntity(id = 10L, name = "Bills"))

        val plan = EnvelopeAllocationEngine.calculateAllocations(100.004, rules, envMap)
        assertEquals(100.0, plan.totalIncome, 0.001)
        assertEquals(50.0, plan.totalAllocated, 0.001)
        assertEquals(50.0, plan.unallocatedPoolCash, 0.001)
    }

    @Test
    fun spilloverTargetCapAndInactiveOrMissingRules_handledSafely() {
        val rules = listOf(
            EnvelopeRuleEntity(
                id = 1L,
                envelopeId = 1L,
                incomeCategoryId = 1L,
                ruleType = RuleType.FIXED_AMOUNT,
                allocationValue = 5000.0,
                priority = 1,
                spilloverEnvelopeId = 2L
            ),
            EnvelopeRuleEntity(
                id = 2L,
                envelopeId = 1L,
                incomeCategoryId = 1L,
                ruleType = RuleType.FIXED_AMOUNT,
                allocationValue = 999.0,
                priority = 2,
                isActive = false
            ),
            EnvelopeRuleEntity(
                id = 3L,
                envelopeId = 999L,
                incomeCategoryId = 1L,
                ruleType = RuleType.PERCENTAGE,
                allocationValue = 20.0,
                priority = 3
            ),
            EnvelopeRuleEntity(
                id = 4L,
                envelopeId = 1L,
                incomeCategoryId = 1L,
                ruleType = RuleType.PERCENTAGE,
                allocationValue = Double.NaN,
                priority = 4
            )
        )
        val envMap = mapOf(
            1L to EnvelopeEntity(id = 1L, name = "Target", capAmount = 2000.0),
            2L to EnvelopeEntity(id = 2L, name = "Spillover", capAmount = 1500.0)
        )

        val plan = EnvelopeAllocationEngine.calculateAllocations(
            incomeAmount = 5000.0,
            activeRules = rules,
            envelopeMap = envMap,
            currentBalances = mapOf(1L to 1000.0, 2L to 1000.0)
        )
        assertEquals(1, plan.allocations.size)
        val alloc = plan.allocations.first()
        assertEquals(1000.0, alloc.allocatedAmount, 0.001)
        assertEquals(500.0, alloc.spilloverAmount, 0.001)
        assertEquals(1500.0, plan.totalAllocated, 0.001)
        assertEquals(3500.0, plan.unallocatedPoolCash, 0.001)
    }
}
