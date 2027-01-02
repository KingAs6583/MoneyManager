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
        val fundedTxns = envelopeDao.observeEnvelopeMovementLedger(fundedId).first()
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
        assertTrue(envelopeDao.observeEnvelopeMovementLedger(emptyId).first().isEmpty())
    }

    @Test
    fun releaseToPoolIfAvailable_blocksProtectedEnvelope() = runTest {
        val protectedId = envelopeDao.insertEnvelope(
            EnvelopeEntity(
                name = "Emergency Reserve",
                colorHex = "#6366F1",
                iconName = "shield",
                envelopeType = com.fidluc.moneymanager.data.database.model.EnvelopeType.RESERVE,
                floorAmount = 5000.0,
                isProtected = true
            )
        )
        envelopeDao.insertEnvelopeTransaction(
            EnvelopeTransactionEntity(
                envelopeId = protectedId,
                amount = 1000.0,
                timestamp = 1000L,
                notes = "Seed"
            )
        )

        var threw = false
        try {
            envelopeDao.releaseToPoolIfAvailable(protectedId, 500.0, "Try release")
        } catch (_: IllegalStateException) {
            threw = true
        }
        assertTrue("Expected IllegalStateException for protected envelope release", threw)
        assertEquals(1000.0, envelopeDao.getEnvelopeBalanceSync(protectedId), 0.001)
    }

    @Test
    fun reserveFields_persistAndProjectInBalanceTuple() = runTest {
        val targetDate = 1_800_000_000_000L
        val envId = envelopeDao.insertEnvelope(
            EnvelopeEntity(
                name = "Goal Vault",
                colorHex = "#10B981",
                iconName = "target",
                targetDate = targetDate,
                floorAmount = 2500.0,
                linkedAccountId = 42L,
                envelopeType = com.fidluc.moneymanager.data.database.model.EnvelopeType.SAVINGS_GOAL
            )
        )

        val tuple = envelopeDao.observeEnvelopeBalanceById(envId).first()
        org.junit.Assert.assertNotNull(tuple)
        assertEquals(targetDate, tuple!!.targetDate)
        assertEquals(2500.0, tuple.floorAmount, 0.001)
        assertEquals(42L, tuple.linkedAccountId)
    }

    @Test
    fun applyBackfillRows_hardBlocksWhenExceedingUnallocatedPool() = runTest {
        val envId = envelopeDao.insertEnvelope(
            EnvelopeEntity(name = "Reserve", colorHex = "#000000", iconName = "box")
        )
        var threw = false
        try {
            envelopeDao.applyBackfillRows(
                rows = listOf(
                    EnvelopeTransactionEntity(
                        envelopeId = envId,
                        amount = 500.0,
                        timestamp = 1000L,
                        notes = "Over pool"
                    )
                ),
                enforcePoolLimit = true
            )
        } catch (_: IllegalStateException) {
            threw = true
        }
        assertTrue("Expected IllegalStateException when backfill exceeds pool", threw)
        assertEquals(0.0, envelopeDao.getEnvelopeBalanceSync(envId), 0.001)
    }

    @Test
    fun getEnvelopeInflowSince_excludesVoidedAndReversalJournals() = runTest {
        val envId = envelopeDao.insertEnvelope(
            EnvelopeEntity(name = "Goal", colorHex = "#10B981", iconName = "target")
        )
        val validJournalId = ledgerDao.insertJournalEntry(
            com.fidluc.moneymanager.data.database.entity.JournalEntryEntity(
                timestamp = 2_000L,
                description = "Valid",
                isVoided = false
            )
        )
        val voidedJournalId = ledgerDao.insertJournalEntry(
            com.fidluc.moneymanager.data.database.entity.JournalEntryEntity(
                timestamp = 2_000L,
                description = "Voided",
                isVoided = true
            )
        )
        val reversalJournalId = ledgerDao.insertJournalEntry(
            com.fidluc.moneymanager.data.database.entity.JournalEntryEntity(
                timestamp = 2_000L,
                description = "Reversal",
                reversalOfId = voidedJournalId
            )
        )
        envelopeDao.insertEnvelopeTransactions(
            listOf(
                EnvelopeTransactionEntity(
                    envelopeId = envId,
                    journalEntryId = null,
                    amount = 100.0,
                    timestamp = 2_000L,
                    notes = "Manual"
                ),
                EnvelopeTransactionEntity(
                    envelopeId = envId,
                    journalEntryId = validJournalId,
                    amount = 200.0,
                    timestamp = 2_000L,
                    notes = "Valid"
                ),
                EnvelopeTransactionEntity(
                    envelopeId = envId,
                    journalEntryId = voidedJournalId,
                    amount = 500.0,
                    timestamp = 2_000L,
                    notes = "Voided"
                ),
                EnvelopeTransactionEntity(
                    envelopeId = envId,
                    journalEntryId = reversalJournalId,
                    amount = 300.0,
                    timestamp = 2_000L,
                    notes = "Reversal"
                )
            )
        )
        val inflow = envelopeDao.getEnvelopeInflowSince(envId, startTime = 1_000L)
        assertEquals(300.0, inflow, 0.001)
    }

    @Test
    fun applyBackfillRows_blocksProtectedDebitAndOverdraft() = runTest {
        val protectedId = envelopeDao.insertEnvelope(
            EnvelopeEntity(
                name = "Protected",
                colorHex = "#000000",
                iconName = "shield",
                isProtected = true
            )
        )
        var threwProtected = false
        try {
            envelopeDao.applyBackfillRows(
                rows = listOf(
                    EnvelopeTransactionEntity(
                        envelopeId = protectedId,
                        amount = -10.0,
                        timestamp = 1_000L,
                        notes = "Debit"
                    )
                ),
                enforcePoolLimit = false
            )
        } catch (_: IllegalStateException) {
            threwProtected = true
        }
        assertTrue("Expected IllegalStateException for debit on protected envelope", threwProtected)

        val openId = envelopeDao.insertEnvelope(
            EnvelopeEntity(
                name = "Open",
                colorHex = "#000000",
                iconName = "box",
                isProtected = false
            )
        )
        envelopeDao.insertEnvelopeTransaction(
            EnvelopeTransactionEntity(
                envelopeId = openId,
                amount = 50.0,
                timestamp = 1_000L,
                notes = "Seed"
            )
        )
        var threwOverdraft = false
        try {
            envelopeDao.applyBackfillRows(
                rows = listOf(
                    EnvelopeTransactionEntity(
                        envelopeId = openId,
                        amount = -100.0,
                        timestamp = 2_000L,
                        notes = "Overdraft"
                    )
                ),
                enforcePoolLimit = false
            )
        } catch (_: IllegalStateException) {
            threwOverdraft = true
        }
        assertTrue("Expected IllegalStateException for debit overdraft", threwOverdraft)
        assertEquals(50.0, envelopeDao.getEnvelopeBalanceSync(openId), 0.001)
    }

    @Test
    fun observeEnvelopeMovementLedger_projectsJournalSourceType() = runTest {
        val envId = envelopeDao.insertEnvelope(
            EnvelopeEntity(name = "Asset Depr", colorHex = "#6366F1", iconName = "shield")
        )
        val journalId = ledgerDao.insertJournalEntry(
            com.fidluc.moneymanager.data.database.entity.JournalEntryEntity(
                timestamp = 2_000L,
                description = "Monthly Depreciation",
                sourceType = com.fidluc.moneymanager.data.database.model.SourceType.DEPRECIATION
            )
        )
        envelopeDao.insertEnvelopeTransaction(
            EnvelopeTransactionEntity(
                envelopeId = envId,
                journalEntryId = journalId,
                amount = 1_250.0,
                timestamp = 2_000L,
                notes = "Car depr"
            )
        )

        val rows = envelopeDao.observeEnvelopeMovementLedger(envId).first()
        assertEquals(1, rows.size)
        assertEquals("DEPRECIATION", rows[0].journalSourceType)
    }

    @Test
    fun getBackfillCandidateLegs_projectsEntryTypeAndAccountType() = runTest {
        val bankId = accountDao.insertAccount(
            AccountEntity(
                name = "HDFC Bank",
                type = AccountType.ASSET,
                subType = AccountSubType.BANK
            )
        )
        val salaryId = accountDao.insertAccount(
            AccountEntity(
                name = "Salary",
                type = AccountType.INCOME,
                subType = AccountSubType.INCOME_CATEGORY
            )
        )
        ledgerDao.insertBalancedTransaction(
            com.fidluc.moneymanager.data.database.entity.JournalEntryEntity(
                timestamp = 5_000L,
                description = "Monthly Salary"
            ),
            listOf(
                com.fidluc.moneymanager.data.database.entity.LedgerEntryEntity(
                    journalId = 0,
                    accountId = bankId,
                    amount = 25_000.0,
                    entryType = com.fidluc.moneymanager.data.database.model.EntryType.DEBIT
                ),
                com.fidluc.moneymanager.data.database.entity.LedgerEntryEntity(
                    journalId = 0,
                    accountId = salaryId,
                    amount = 25_000.0,
                    entryType = com.fidluc.moneymanager.data.database.model.EntryType.CREDIT
                )
            )
        )

        val candidates = envelopeDao.getBackfillCandidateLegs(
            accountId = salaryId,
            startTime = 0L,
            endTime = 10_000L
        )
        assertEquals(1, candidates.size)
        assertEquals("CREDIT", candidates[0].entryType)
        assertEquals("INCOME", candidates[0].accountType)
    }

    @Test
    fun getActivePercentageSumExcluding_filtersInactiveFixedAndExcludedRule() = runTest {
        val salaryId = accountDao.insertAccount(
            AccountEntity(
                name = "Salary",
                type = AccountType.INCOME,
                subType = AccountSubType.INCOME_CATEGORY
            )
        )
        val envId = envelopeDao.insertEnvelope(
            EnvelopeEntity(name = "Needs", colorHex = "#10B981", iconName = "wallet")
        )
        val activePctId = envelopeDao.insertEnvelopeRule(
            EnvelopeRuleEntity(
                envelopeId = envId,
                incomeCategoryId = salaryId,
                ruleType = RuleType.PERCENTAGE,
                allocationValue = 40.0,
                priority = 1,
                isActive = true
            )
        )
        envelopeDao.insertEnvelopeRule(
            EnvelopeRuleEntity(
                envelopeId = envId,
                incomeCategoryId = salaryId,
                ruleType = RuleType.PERCENTAGE,
                allocationValue = 25.0,
                priority = 2,
                isActive = true
            )
        )
        envelopeDao.insertEnvelopeRule(
            EnvelopeRuleEntity(
                envelopeId = envId,
                incomeCategoryId = salaryId,
                ruleType = RuleType.PERCENTAGE,
                allocationValue = 30.0,
                priority = 3,
                isActive = false
            )
        )
        envelopeDao.insertEnvelopeRule(
            EnvelopeRuleEntity(
                envelopeId = envId,
                incomeCategoryId = salaryId,
                ruleType = RuleType.FIXED_AMOUNT,
                allocationValue = 5000.0,
                priority = 4,
                isActive = true
            )
        )

        assertEquals(65.0, envelopeDao.getActivePercentageSumExcluding(salaryId, 0L), 0.001)
        assertEquals(
            25.0,
            envelopeDao.getActivePercentageSumExcluding(salaryId, activePctId),
            0.001
        )
    }

    @Test
    fun deleteArchivedEnvelopeById_deletesOnlyArchived() = runTest {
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
                name = "Archived",
                colorHex = "#9CA3AF",
                iconName = "archive",
                isArchived = true
            )
        )

        assertEquals(0, envelopeDao.deleteArchivedEnvelopeById(activeId))
        assertNotNull(envelopeDao.getEnvelopeById(activeId))

        assertEquals(1, envelopeDao.deleteArchivedEnvelopeById(archivedId))
        assertEquals(null, envelopeDao.getEnvelopeById(archivedId))
    }

    @Test
    fun deleteManualEnvelopeTransactionById_deletesOnlyManualNonTransfer() = runTest {
        val envA = envelopeDao.insertEnvelope(
            EnvelopeEntity(name = "Env A", colorHex = "#10B981", iconName = "wallet")
        )
        val envB = envelopeDao.insertEnvelope(
            EnvelopeEntity(name = "Env B", colorHex = "#2563EB", iconName = "wallet")
        )
        val journalId = ledgerDao.insertJournalEntry(
            com.fidluc.moneymanager.data.database.entity.JournalEntryEntity(
                timestamp = 1_000L,
                description = "Linked"
            )
        )
        val manualId = envelopeDao.insertEnvelopeTransaction(
            EnvelopeTransactionEntity(
                envelopeId = envA,
                amount = 100.0,
                timestamp = 1_000L,
                notes = "Manual"
            )
        )
        val linkedId = envelopeDao.insertEnvelopeTransaction(
            EnvelopeTransactionEntity(
                envelopeId = envA,
                journalEntryId = journalId,
                amount = 200.0,
                timestamp = 2_000L,
                notes = "Linked"
            )
        )
        val transferId = envelopeDao.insertEnvelopeTransaction(
            EnvelopeTransactionEntity(
                envelopeId = envA,
                transferToEnvelopeId = envB,
                amount = -50.0,
                timestamp = 3_000L,
                notes = "Transfer"
            )
        )

        assertEquals(0, envelopeDao.deleteManualEnvelopeTransactionById(linkedId))
        assertEquals(0, envelopeDao.deleteManualEnvelopeTransactionById(transferId))
        assertEquals(1, envelopeDao.deleteManualEnvelopeTransactionById(manualId))
        assertEquals(150.0, envelopeDao.getEnvelopeBalanceSync(envA), 0.001)
    }

    @Test
    fun applyBackfillRows_rejectsArchivedEnvelope() = runTest {
        val archivedId = envelopeDao.insertEnvelope(
            EnvelopeEntity(
                name = "Archived Env",
                colorHex = "#9CA3AF",
                iconName = "archive",
                isArchived = true
            )
        )
        var thrown: IllegalStateException? = null
        try {
            envelopeDao.applyBackfillRows(
                rows = listOf(
                    EnvelopeTransactionEntity(
                        envelopeId = archivedId,
                        amount = 100.0,
                        timestamp = 1_000L,
                        notes = "Backfill"
                    )
                ),
                enforcePoolLimit = false
            )
        } catch (e: IllegalStateException) {
            thrown = e
        }
        assertNotNull(thrown)
        assertTrue(thrown!!.message!!.contains("archived", ignoreCase = true))
    }

    @Test
    fun transferBetweenEnvelopes_guardsInsufficientBalanceArchivedAndMissing() = runTest {
        val envA = envelopeDao.insertEnvelope(
            EnvelopeEntity(name = "Active A", colorHex = "#06423B", iconName = "wallet")
        )
        val envB = envelopeDao.insertEnvelope(
            EnvelopeEntity(name = "Active B", colorHex = "#10B981", iconName = "wallet")
        )
        val envArchived = envelopeDao.insertEnvelope(
            EnvelopeEntity(
                name = "Archived Dest",
                colorHex = "#9CA3AF",
                iconName = "archive",
                isArchived = true
            )
        )
        envelopeDao.insertEnvelopeTransaction(
            EnvelopeTransactionEntity(envelopeId = envA, amount = 500.0, timestamp = 1_000L)
        )

        // Insufficient balance
        var insufficient: IllegalStateException? = null
        try {
            envelopeDao.transferBetweenEnvelopes(envA, envB, 600.0)
        } catch (e: IllegalStateException) {
            insufficient = e
        }
        assertNotNull(insufficient)
        assertTrue(insufficient!!.message!!.contains("Insufficient", ignoreCase = true))

        // Archived destination
        var archivedErr: IllegalStateException? = null
        try {
            envelopeDao.transferBetweenEnvelopes(envA, envArchived, 100.0)
        } catch (e: IllegalStateException) {
            archivedErr = e
        }
        assertNotNull(archivedErr)
        assertTrue(archivedErr!!.message!!.contains("archived", ignoreCase = true))

        // Missing envelope
        var missingErr: IllegalArgumentException? = null
        try {
            envelopeDao.transferBetweenEnvelopes(envA, 999_999L, 100.0)
        } catch (e: IllegalArgumentException) {
            missingErr = e
        }
        assertNotNull(missingErr)
    }

    @Test
    fun allocateFundsIfAvailable_rejectsArchivedAndMissingEnvelope() = runTest {
        val archivedId = envelopeDao.insertEnvelope(
            EnvelopeEntity(
                name = "Archived Pool Target",
                colorHex = "#9CA3AF",
                iconName = "archive",
                isArchived = true
            )
        )
        var archivedErr: IllegalStateException? = null
        try {
            envelopeDao.allocateFundsIfAvailable(archivedId, 50.0, "test")
        } catch (e: IllegalStateException) {
            archivedErr = e
        }
        assertNotNull(archivedErr)
        assertTrue(archivedErr!!.message!!.contains("archived", ignoreCase = true))

        var missingErr: IllegalArgumentException? = null
        try {
            envelopeDao.allocateFundsIfAvailable(999_999L, 50.0, "test")
        } catch (e: IllegalArgumentException) {
            missingErr = e
        }
        assertNotNull(missingErr)
    }

    @Test
    fun saveRuleAtomic_upsertsExistingActiveRuleForSameCategoryAndEnvelope() = runTest {
        val incomeId = accountDao.insertAccount(
            AccountEntity(
                name = "Bonus",
                type = AccountType.INCOME,
                subType = AccountSubType.INCOME_CATEGORY
            )
        )
        val envId = envelopeDao.insertEnvelope(
            EnvelopeEntity(name = "Goals", colorHex = "#06423B", iconName = "wallet")
        )
        val firstId = envelopeDao.saveRuleAtomic(
            EnvelopeRuleEntity(
                incomeCategoryId = incomeId,
                envelopeId = envId,
                ruleType = RuleType.PERCENTAGE,
                allocationValue = 40.0,
                priority = 1
            )
        ) { _, _ -> }
        val secondId = envelopeDao.saveRuleAtomic(
            EnvelopeRuleEntity(
                incomeCategoryId = incomeId,
                envelopeId = envId,
                ruleType = RuleType.PERCENTAGE,
                allocationValue = 65.0,
                priority = 2
            )
        ) { _, _ -> }

        assertEquals(firstId, secondId)
        val saved = envelopeDao.getRuleById(firstId)
        assertNotNull(saved)
        assertEquals(65.0, saved!!.allocationValue, 0.001)
        assertEquals(2, saved.priority)
    }

    @Test
    fun allocateFundsIfAvailable_insufficientPoolErrorUsesFormattedCurrency() = runTest {
        val envId = envelopeDao.insertEnvelope(
            EnvelopeEntity(name = "Travel", colorHex = "#10B981", iconName = "plane")
        )
        val requested = 1234.56
        var err: IllegalStateException? = null
        try {
            envelopeDao.allocateFundsIfAvailable(envId, requested, "Over pool")
        } catch (e: IllegalStateException) {
            err = e
        }
        assertNotNull(err)
        val msg = err!!.message!!
        val expectedAvailable =
            com.fidluc.moneymanager.core.utils.FinancialMathUtils.formatCurrency(0.0)
        val expectedRequested =
            com.fidluc.moneymanager.core.utils.FinancialMathUtils.formatCurrency(requested)
        assertTrue(
            "Expected formatted available '$expectedAvailable' in '$msg'",
            msg.contains(expectedAvailable)
        )
        assertTrue(
            "Expected formatted requested '$expectedRequested' in '$msg'",
            msg.contains(expectedRequested)
        )
    }
}

