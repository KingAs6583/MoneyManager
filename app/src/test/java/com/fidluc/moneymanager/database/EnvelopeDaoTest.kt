package com.fidluc.moneymanager.database

import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.EnvelopeEntity
import com.fidluc.moneymanager.data.database.entity.EnvelopeRuleEntity
import com.fidluc.moneymanager.data.database.entity.EnvelopeTransactionEntity
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.RuleType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Tests for EnvelopeDao covering virtual bucket budgeting, income allocation rules,
 * inter-bucket transfers, overspending negative balances, and envelope archiving.
 */
class EnvelopeDaoTest : BaseDatabaseTest() {

    @Test
    fun allocationsAndSpending_computeCorrectBalancesInSQLite() = runTest {
        val rentEnvId = envelopeDao.insertEnvelope(
            EnvelopeEntity(
                name = "Rent & Utilities",
                colorHex = "#EF4444",
                iconName = "home",
                targetMonthlyBudget = 15000.0
            )
        )

        // 1. Allocate ₹15,000 on salary day
        envelopeDao.insertEnvelopeTransaction(
            EnvelopeTransactionEntity(
                envelopeId = rentEnvId,
                amount = 15000.0,
                timestamp = 1000L,
                notes = "Salary allocation"
            )
        )

        var balanceTuple = envelopeDao.observeEnvelopeBalanceById(rentEnvId).first()
        assertNotNull(balanceTuple)
        assertEquals(15000.0, balanceTuple!!.currentBalance, 0.001)
        assertEquals(15000.0, balanceTuple.totalAllocated, 0.001)
        assertEquals(0.0, balanceTuple.totalSpent, 0.001)

        // 2. Pay Rent ₹12,000
        envelopeDao.insertEnvelopeTransaction(
            EnvelopeTransactionEntity(
                envelopeId = rentEnvId,
                amount = -12000.0,
                timestamp = 2000L,
                notes = "Rent to landlord"
            )
        )

        balanceTuple = envelopeDao.observeEnvelopeBalanceById(rentEnvId).first()
        assertEquals(3000.0, balanceTuple!!.currentBalance, 0.001)
        assertEquals(15000.0, balanceTuple.totalAllocated, 0.001)
        assertEquals(12000.0, balanceTuple.totalSpent, 0.001)
    }

    @Test
    fun overspending_allowsNegativeBalanceForRolloverAlert() = runTest {
        val diningEnvId = envelopeDao.insertEnvelope(
            EnvelopeEntity(
                name = "Dining Out",
                colorHex = "#F59E0B",
                iconName = "restaurant",
                targetMonthlyBudget = 1000.0
            )
        )

        // Allocate only ₹500
        envelopeDao.insertEnvelopeTransaction(
            EnvelopeTransactionEntity(envelopeId = diningEnvId, amount = 500.0, timestamp = 1000L)
        )

        // Spend ₹700 (exceeds balance by ₹200)
        envelopeDao.insertEnvelopeTransaction(
            EnvelopeTransactionEntity(
                envelopeId = diningEnvId,
                amount = -700.0,
                timestamp = 2000L,
                notes = "Team lunch"
            )
        )

        // Balance drops negative to -200.0 per grill-me decision
        val balanceTuple = envelopeDao.observeEnvelopeBalanceById(diningEnvId).first()
        assertEquals(-200.0, balanceTuple!!.currentBalance, 0.001)
        assertEquals(500.0, balanceTuple.totalAllocated, 0.001)
        assertEquals(700.0, balanceTuple.totalSpent, 0.001)
    }

    @Test
    fun interEnvelopeTransfer_movesFundsAtomicallyBetweenBuckets() = runTest {
        val groceriesId = envelopeDao.insertEnvelope(
            EnvelopeEntity(
                name = "Groceries",
                colorHex = "#10B981",
                iconName = "cart"
            )
        )
        val bufferId = envelopeDao.insertEnvelope(
            EnvelopeEntity(
                name = "Buffer Fund",
                colorHex = "#6366F1",
                iconName = "shield"
            )
        )

        // Fund buffer with ₹5,000
        envelopeDao.insertEnvelopeTransaction(
            EnvelopeTransactionEntity(envelopeId = bufferId, amount = 5000.0, timestamp = 1000L)
        )

        // Move ₹1,500 from Buffer to Groceries to cover extra expenses
        envelopeDao.transferBetweenEnvelopes(
            fromEnvelopeId = bufferId,
            toEnvelopeId = groceriesId,
            amount = 1500.0,
            timestamp = 2000L,
            notes = "Cover groceries deficit"
        )

        val bufferBal = envelopeDao.observeEnvelopeBalanceById(bufferId).first()
        val grocBal = envelopeDao.observeEnvelopeBalanceById(groceriesId).first()

        assertEquals(3500.0, bufferBal!!.currentBalance, 0.001)
        assertEquals(1500.0, grocBal!!.currentBalance, 0.001)
    }

    @Test
    fun archivingEnvelope_excludesItFromActiveBalances() = runTest {
        val activeId = envelopeDao.insertEnvelope(
            EnvelopeEntity(
                name = "Active",
                colorHex = "#10B981",
                iconName = "check",
                isArchived = false
            )
        )
        val archivedId = envelopeDao.insertEnvelope(
            EnvelopeEntity(
                name = "Old Holiday",
                colorHex = "#9CA3AF",
                iconName = "archive",
                isArchived = true
            )
        )

        val activeEnvelopes = envelopeDao.observeAllActiveEnvelopes().first()
        assertEquals(1, activeEnvelopes.size)
        assertEquals(activeId, activeEnvelopes[0].id)

        val activeBalances = envelopeDao.observeAllEnvelopeBalances().first()
        assertEquals(1, activeBalances.size)
        assertEquals(activeId, activeBalances[0].envelopeId)
    }

    @Test
    fun envelopeRules_prioritizeAndStorePercentageAndFixedAllocations() = runTest {
        val incomeCatId = accountDao.insertAccount(
            AccountEntity(
                name = "Salary",
                type = AccountType.INCOME,
                subType = AccountSubType.INCOME_CATEGORY
            )
        )
        val emergencyId = envelopeDao.insertEnvelope(
            EnvelopeEntity(
                name = "Emergency",
                colorHex = "#EF4444",
                iconName = "alert"
            )
        )

        val ruleId = envelopeDao.insertEnvelopeRule(
            EnvelopeRuleEntity(
                envelopeId = emergencyId,
                incomeCategoryId = incomeCatId,
                ruleType = RuleType.PERCENTAGE,
                allocationValue = 20.0, // 20% of incoming income
                priority = 1,
                isActive = true
            )
        )
        assertTrue(ruleId > 0)

        val rules = envelopeDao.observeRulesForEnvelope(emergencyId).first()
        assertEquals(1, rules.size)
        assertEquals(RuleType.PERCENTAGE, rules[0].ruleType)
        assertEquals(20.0, rules[0].allocationValue, 0.001)
        assertEquals(1, rules[0].priority)
    }

    @Test
    fun protectedReserve_blocksInterEnvelopeTransfer_antiStealing() = runTest {
        val protectedReserveId = envelopeDao.insertEnvelope(
            EnvelopeEntity(
                name = "Gold Reserve",
                colorHex = "#F59E0B",
                iconName = "lock",
                isProtected = true
            )
        )
        val spendingId = envelopeDao.insertEnvelope(
            EnvelopeEntity(
                name = "Snacks",
                colorHex = "#10B981",
                iconName = "cart",
                isProtected = false
            )
        )

        // Fund protected reserve with ₹10,000
        envelopeDao.insertEnvelopeTransaction(
            EnvelopeTransactionEntity(
                envelopeId = protectedReserveId,
                amount = 10000.0,
                timestamp = 1000L
            )
        )

        // Attempt to transfer ₹2,000 from protected reserve to snacks
        var exceptionThrown = false
        try {
            envelopeDao.transferBetweenEnvelopes(
                fromEnvelopeId = protectedReserveId,
                toEnvelopeId = spendingId,
                amount = 2000.0,
                timestamp = 2000L,
                notes = "Steal from reserve"
            )
        } catch (e: IllegalStateException) {
            exceptionThrown = true
        }

        // Must fail and balance remain intact
        assertTrue(exceptionThrown)
        val reserveBal = envelopeDao.observeEnvelopeBalanceById(protectedReserveId).first()
        val snacksBal = envelopeDao.observeEnvelopeBalanceById(spendingId).first()

        assertEquals(10000.0, reserveBal!!.currentBalance, 0.001)
        assertEquals(0.0, snacksBal!!.currentBalance, 0.001)
    }

    @Test
    fun categorySpecificRules_filteredCorrectly() = runTest {
        val cat100Id = accountDao.insertAccount(
            AccountEntity(
                name = "Salary",
                type = AccountType.INCOME,
                subType = AccountSubType.INCOME_CATEGORY
            )
        )
        val cat200Id = accountDao.insertAccount(
            AccountEntity(
                name = "Dividends",
                type = AccountType.INCOME,
                subType = AccountSubType.INCOME_CATEGORY
            )
        )
        val envId = envelopeDao.insertEnvelope(
            EnvelopeEntity(
                name = "Savings",
                colorHex = "#3B82F6",
                iconName = "piggy"
            )
        )

        envelopeDao.insertEnvelopeRule(
            EnvelopeRuleEntity(
                envelopeId = envId,
                incomeCategoryId = cat100Id,
                ruleType = RuleType.PERCENTAGE,
                allocationValue = 30.0,
                priority = 1
            )
        )
        envelopeDao.insertEnvelopeRule(
            EnvelopeRuleEntity(
                envelopeId = envId,
                incomeCategoryId = cat200Id,
                ruleType = RuleType.PERCENTAGE,
                allocationValue = 10.0,
                priority = 1
            )
        )

        val cat100Rules = envelopeDao.getRulesForIncomeCategorySync(cat100Id)
        val cat200Rules = envelopeDao.getRulesForIncomeCategorySync(cat200Id)

        assertEquals(1, cat100Rules.size)
        assertEquals(30.0, cat100Rules[0].allocationValue, 0.001)

        assertEquals(1, cat200Rules.size)
        assertEquals(10.0, cat200Rules[0].allocationValue, 0.001)
    }

    @Test
    fun archiveEnvelopeAndReleaseBalance_fundedAndEmptyEnvelopes() = runTest {
        val fundedId = envelopeDao.insertEnvelope(
            EnvelopeEntity(
                name = "Vacation",
                colorHex = "#10B981",
                iconName = "plane"
            )
        )
        envelopeDao.insertEnvelopeTransaction(
            EnvelopeTransactionEntity(
                envelopeId = fundedId,
                amount = 1500.0,
                timestamp = 1000L,
                notes = "Initial deposit"
            )
        )

        envelopeDao.archiveEnvelopeAndReleaseBalance(fundedId, now = 2000L)

        val archivedFunded = envelopeDao.getEnvelopeById(fundedId)
        assertTrue(archivedFunded!!.isArchived)
        assertEquals(0.0, envelopeDao.getEnvelopeBalanceSync(fundedId), 0.001)
        val fundedTxns = envelopeDao.observeEnvelopeTransactions(fundedId).first()
        val releaseTxn = fundedTxns.firstOrNull { it.notes == "Auto-released on archive" }
        org.junit.Assert.assertNotNull(releaseTxn)
        assertEquals(-1500.0, releaseTxn!!.amount, 0.001)

        val emptyId = envelopeDao.insertEnvelope(
            EnvelopeEntity(
                name = "Empty Bucket",
                colorHex = "#64748B",
                iconName = "box"
            )
        )
        envelopeDao.archiveEnvelopeAndReleaseBalance(emptyId, now = 3000L)

        val archivedEmpty = envelopeDao.getEnvelopeById(emptyId)
        assertTrue(archivedEmpty!!.isArchived)
        assertTrue(envelopeDao.observeEnvelopeTransactions(emptyId).first().isEmpty())
    }
}

