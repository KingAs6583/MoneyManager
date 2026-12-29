package com.fidluc.moneymanager.repository

import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.EnvelopeRuleEntity
import com.fidluc.moneymanager.data.database.entity.JournalEntryEntity
import com.fidluc.moneymanager.data.database.entity.LedgerEntryEntity
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.EntryType
import com.fidluc.moneymanager.data.database.model.EnvelopeType
import com.fidluc.moneymanager.data.database.model.RolloverMode
import com.fidluc.moneymanager.data.database.model.RuleType
import com.fidluc.moneymanager.data.repository.EnvelopeRepository
import com.fidluc.moneymanager.database.BaseDatabaseTest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class EnvelopeRepositoryTest : BaseDatabaseTest() {

    private lateinit var envelopeRepository: EnvelopeRepository

    @Before
    override fun setUp() {
        super.setUp()
        envelopeRepository = EnvelopeRepository(
            envelopeDao = envelopeDao,
            ioDispatcher = Dispatchers.Unconfined
        )
    }

    private suspend fun seedLiquidCash(amount: Double): Pair<Long, Long> {
        val bankId = accountDao.insertAccount(
            AccountEntity(
                name = "HDFC Bank",
                type = AccountType.ASSET,
                subType = AccountSubType.BANK
            )
        )
        val equityId = accountDao.insertAccount(
            AccountEntity(
                name = "Opening Balance Equity",
                type = AccountType.EQUITY,
                subType = AccountSubType.CAPITAL
            )
        )
        val journalId = ledgerDao.insertBalancedTransaction(
            JournalEntryEntity(description = "Opening Cash", timestamp = 1_000L),
            listOf(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = bankId,
                    amount = amount,
                    entryType = EntryType.DEBIT
                ),
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = equityId,
                    amount = amount,
                    entryType = EntryType.CREDIT
                )
            )
        )
        return bankId to journalId
    }

    @Test
    fun createEnvelope_standardizesNameAndSetsOpeningBalance() = runTest {
        seedLiquidCash(20_000.0)

        val id = envelopeRepository.createEnvelope(
            name = "  groceries   fund ",
            colorHex = "#4CAF50",
            iconName = "shopping_cart",
            targetMonthlyBudget = 8_000.0,
            capAmount = 15_000.0,
            rolloverMode = RolloverMode.ACCUMULATE,
            envelopeType = EnvelopeType.SPENDING,
            initialBalance = 5_000.0
        )

        assertTrue(id > 0)
        val env = envelopeRepository.getEnvelopeById(id)
        assertNotNull(env)
        assertEquals("Groceries Fund", env?.name)

        val balance = envelopeRepository.observeEnvelopeBalance(id).first()
        assertEquals(5_000.0, balance?.currentBalance ?: 0.0, 0.001)
        assertEquals(5_000.0, envelopeRepository.observeTotalEnvelopeAllocatedCash().first(), 0.001)
    }

    @Test(expected = IllegalArgumentException::class)
    fun createEnvelope_negativeInitialBalanceThrows() = runTest {
        envelopeRepository.createEnvelope(
            name = "Invalid",
            colorHex = "#000000",
            iconName = "wallet",
            initialBalance = -100.0
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun createEnvelope_duplicateNameThrows() = runTest {
        envelopeRepository.createEnvelope("Bills", "#FF0000", "receipt")
        envelopeRepository.createEnvelope("Bills", "#00FF00", "receipt")
    }

    @Test
    fun archiveAndRestoreEnvelope_releasesBalanceAndIsolatesArchivedList() = runTest {
        seedLiquidCash(10_000.0)
        val id = envelopeRepository.createEnvelope(
            name = "Vacation",
            colorHex = "#2196F3",
            iconName = "flight",
            initialBalance = 4_000.0
        )

        val env = envelopeRepository.getEnvelopeById(id)!!
        envelopeRepository.archiveEnvelope(env)

        assertTrue(envelopeRepository.observeActiveEnvelopes().first().isEmpty())
        assertEquals(1, envelopeRepository.observeArchivedEnvelopes().first().size)
        assertEquals(0.0, envelopeRepository.observeTotalEnvelopeAllocatedCash().first(), 0.001)

        envelopeRepository.restoreEnvelope(envelopeRepository.getEnvelopeById(id)!!)
        assertEquals(1, envelopeRepository.observeActiveEnvelopes().first().size)
        assertTrue(envelopeRepository.observeArchivedEnvelopes().first().isEmpty())
    }

    @Test
    fun allocateReleaseAndTransferBetweenEnvelopes_maintainTotals() = runTest {
        seedLiquidCash(10_000.0)
        val billsId = envelopeRepository.createEnvelope("Bills", "#FF5722", "receipt")
        val diningId = envelopeRepository.createEnvelope("Dining", "#9C27B0", "restaurant")

        envelopeRepository.allocateFunds(billsId, 6_000.0, notes = "Payday split")
        assertEquals(
            6_000.0,
            envelopeRepository.observeEnvelopeBalance(billsId).first()?.currentBalance ?: 0.0,
            0.001
        )

        envelopeRepository.transferBetweenEnvelopes(
            billsId,
            diningId,
            2_000.0,
            notes = "Cover dinner"
        )
        assertEquals(
            4_000.0,
            envelopeRepository.observeEnvelopeBalance(billsId).first()?.currentBalance ?: 0.0,
            0.001
        )
        assertEquals(
            2_000.0,
            envelopeRepository.observeEnvelopeBalance(diningId).first()?.currentBalance ?: 0.0,
            0.001
        )

        envelopeRepository.releaseToPool(diningId, 500.0, notes = "Rebalance")
        assertEquals(
            1_500.0,
            envelopeRepository.observeEnvelopeBalance(diningId).first()?.currentBalance ?: 0.0,
            0.001
        )
        assertEquals(5_500.0, envelopeRepository.observeTotalEnvelopeAllocatedCash().first(), 0.001)
    }

    @Test(expected = IllegalArgumentException::class)
    fun allocateFunds_rejectsAmountBelowOneCent() = runTest {
        val billsId = envelopeRepository.createEnvelope("Bills", "#FF5722", "receipt")
        envelopeRepository.allocateFunds(billsId, 0.001, enforcePoolLimit = false)
    }

    @Test
    fun replaceIncomeAllocationsForJournal_replacesPreviousRows() = runTest {
        val (_, journalId) = seedLiquidCash(10_000.0)
        val envA = envelopeRepository.createEnvelope("Needs", "#4CAF50", "home")
        val envB = envelopeRepository.createEnvelope("Wants", "#FFC107", "star")

        envelopeRepository.replaceIncomeAllocationsForJournal(
            journalId = journalId,
            allocations = listOf(envA to 3_000.0, envB to 2_000.0),
            timestamp = 2_000L
        )
        assertEquals(2, envelopeRepository.getEnvelopeTransactionsByJournalId(journalId).size)

        envelopeRepository.replaceIncomeAllocationsForJournal(
            journalId = journalId,
            allocations = listOf(envA to 4_500.0, envB to 0.0),
            timestamp = 3_000L
        )
        val replaced = envelopeRepository.getEnvelopeTransactionsByJournalId(journalId)
        assertEquals(1, replaced.size)
        assertEquals(envA, replaced.first().envelopeId)
        assertEquals(4_500.0, replaced.first().amount, 0.001)
    }

    @Test
    fun envelopeRules_crudAndQueriesWorkCorrectly() = runTest {
        val incomeCatId = accountDao.insertAccount(
            AccountEntity(
                name = "Salary",
                type = AccountType.INCOME,
                subType = AccountSubType.INCOME_CATEGORY
            )
        )
        val envId = envelopeRepository.createEnvelope("Savings", "#009688", "savings")

        val ruleId = envelopeRepository.saveRule(
            EnvelopeRuleEntity(
                incomeCategoryId = incomeCatId,
                envelopeId = envId,
                ruleType = RuleType.PERCENTAGE,
                allocationValue = 20.0,
                priority = 1
            )
        )

        val fetched = envelopeRepository.getRuleById(ruleId)
        assertNotNull(fetched)
        assertEquals(20.0, fetched?.allocationValue ?: 0.0, 0.001)
        assertEquals(1, envelopeRepository.observeAllRules().first().size)
        assertEquals(1, envelopeRepository.observeRulesForEnvelope(envId).first().size)
        assertEquals(1, envelopeRepository.getRulesForIncomeCategorySync(incomeCatId).size)

        envelopeRepository.updateRule(fetched!!.copy(allocationValue = 30.0))
        assertEquals(30.0, envelopeRepository.getRuleById(ruleId)?.allocationValue ?: 0.0, 0.001)

        envelopeRepository.deleteRule(envelopeRepository.getRuleById(ruleId)!!)
        assertNull(envelopeRepository.getRuleById(ruleId))
        assertTrue(envelopeRepository.observeAllRules().first().isEmpty())
    }

    @Test
    fun reserveEnvelope_forcesAccumulateRolloverModeOnCreateAndUpdate() = runTest {
        val envId = envelopeRepository.createEnvelope(
            name = "Contingency Reserve",
            colorHex = "#6366F1",
            iconName = "shield",
            floorAmount = 50_000.0,
            rolloverMode = com.fidluc.moneymanager.data.database.model.RolloverMode.SWEEP_TO_POOL,
            envelopeType = com.fidluc.moneymanager.data.database.model.EnvelopeType.RESERVE,
            isProtected = true
        )

        val created = envelopeRepository.getEnvelopeById(envId)!!
        assertEquals(
            com.fidluc.moneymanager.data.database.model.RolloverMode.ACCUMULATE,
            created.rolloverMode
        )

        envelopeRepository.updateEnvelope(
            created.copy(rolloverMode = com.fidluc.moneymanager.data.database.model.RolloverMode.SWEEP_TO_POOL)
        )
        val updated = envelopeRepository.getEnvelopeById(envId)!!
        assertEquals(
            com.fidluc.moneymanager.data.database.model.RolloverMode.ACCUMULATE,
            updated.rolloverMode
        )
    }

    @Test
    fun computeAndApplyBackfill_sumsMultiLegSkipsExistingAndGuardsProtectedDebit() = runTest {
        val bankId = accountDao.insertAccount(
            AccountEntity(
                name = "Test Bank",
                type = AccountType.ASSET,
                subType = AccountSubType.BANK,
                includeInNetWorth = true
            )
        )
        val salaryId = accountDao.insertAccount(
            AccountEntity(
                name = "Salary",
                type = AccountType.INCOME,
                subType = AccountSubType.INCOME_CATEGORY
            )
        )
        // Two legs on same account in one balanced journal (600 + 400 = 1000)
        ledgerDao.insertBalancedTransaction(
            JournalEntryEntity(timestamp = 1_000L, description = "Split Salary"),
            listOf(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = bankId,
                    amount = 1000.0,
                    entryType = EntryType.DEBIT
                ),
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = salaryId,
                    amount = 600.0,
                    entryType = EntryType.CREDIT
                ),
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = salaryId,
                    amount = 400.0,
                    entryType = EntryType.CREDIT
                )
            )
        )

        val envId = envelopeRepository.createEnvelope(
            name = "Protected Reserve",
            colorHex = "#6366F1",
            iconName = "shield",
            envelopeType = com.fidluc.moneymanager.data.database.model.EnvelopeType.RESERVE,
            isProtected = true
        )

        // Percentage backfill sums both legs (10% of 1000 = 100)
        val preview = envelopeRepository.computeBackfillPreview(
            envelopeId = envId,
            accountId = salaryId,
            startTime = 0L,
            endTime = 2_000L,
            isFill = true,
            isFixedAmount = false,
            value = 10.0,
            skipExistingLinked = true
        )
        assertEquals(1, preview.matchedCount)
        assertEquals(100.0, preview.totalDelta, 0.001)

        envelopeRepository.applyBackfill(envId, preview.rowsToInsert)

        // Re-running with skipExistingLinked skips already-linked journal
        val rerun = envelopeRepository.computeBackfillPreview(
            envelopeId = envId,
            accountId = salaryId,
            startTime = 0L,
            endTime = 2_000L,
            isFill = true,
            isFixedAmount = false,
            value = 10.0,
            skipExistingLinked = true
        )
        assertEquals(0, rerun.matchedCount)
        assertEquals(1, rerun.skippedCount)

        // Debit backfill on protected envelope is hard-blocked
        val debitPreview = envelopeRepository.computeBackfillPreview(
            envelopeId = envId,
            accountId = salaryId,
            startTime = 0L,
            endTime = 2_000L,
            isFill = false,
            isFixedAmount = true,
            value = 50.0,
            skipExistingLinked = false
        )
        var threw = false
        try {
            envelopeRepository.applyBackfill(envId, debitPreview.rowsToInsert)
        } catch (_: IllegalStateException) {
            threw = true
        }
        assertTrue("Expected IllegalStateException for debit backfill on protected envelope", threw)
    }

    @Test
    fun computeBackfillPreview_incomeIgnoresDebitAndExpenseIgnoresCredit() = runTest {
        val bankId = accountDao.insertAccount(
            AccountEntity(name = "HDFC", type = AccountType.ASSET, subType = AccountSubType.BANK)
        )
        val salaryId = accountDao.insertAccount(
            AccountEntity(
                name = "Salary",
                type = AccountType.INCOME,
                subType = AccountSubType.INCOME_CATEGORY
            )
        )
        val foodId = accountDao.insertAccount(
            AccountEntity(
                name = "Groceries",
                type = AccountType.EXPENSE,
                subType = AccountSubType.EXPENSE_CATEGORY
            )
        )
        // Income inflow (CREDIT 5000) and outgoing reversal on income category (DEBIT 1000)
        ledgerDao.insertBalancedTransaction(
            JournalEntryEntity(timestamp = 1_000L, description = "Monthly Salary"),
            listOf(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = bankId,
                    amount = 5_000.0,
                    entryType = EntryType.DEBIT
                ),
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = salaryId,
                    amount = 5_000.0,
                    entryType = EntryType.CREDIT
                )
            )
        )
        ledgerDao.insertBalancedTransaction(
            JournalEntryEntity(timestamp = 1_500L, description = "Salary Clawback"),
            listOf(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = salaryId,
                    amount = 1_000.0,
                    entryType = EntryType.DEBIT
                ),
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = bankId,
                    amount = 1_000.0,
                    entryType = EntryType.CREDIT
                )
            )
        )
        // Expense outflow (DEBIT 800) and refund on expense category (CREDIT 200)
        ledgerDao.insertBalancedTransaction(
            JournalEntryEntity(timestamp = 2_000L, description = "Market Run"),
            listOf(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = foodId,
                    amount = 800.0,
                    entryType = EntryType.DEBIT
                ),
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = bankId,
                    amount = 800.0,
                    entryType = EntryType.CREDIT
                )
            )
        )
        ledgerDao.insertBalancedTransaction(
            JournalEntryEntity(timestamp = 2_500L, description = "Store Refund"),
            listOf(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = bankId,
                    amount = 200.0,
                    entryType = EntryType.DEBIT
                ),
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = foodId,
                    amount = 200.0,
                    entryType = EntryType.CREDIT
                )
            )
        )

        val envId = envelopeRepository.createEnvelope("Backfill Test", "#10B981", "wallet")

        val incomePreview = envelopeRepository.computeBackfillPreview(
            envelopeId = envId, accountId = salaryId, startTime = 0L, endTime = 5_000L,
            isFill = true, isFixedAmount = false, value = 10.0, skipExistingLinked = true
        )
        assertEquals(1, incomePreview.matchedCount)
        assertEquals(500.0, incomePreview.totalDelta, 0.001)

        val expensePreview = envelopeRepository.computeBackfillPreview(
            envelopeId = envId, accountId = foodId, startTime = 0L, endTime = 5_000L,
            isFill = false, isFixedAmount = false, value = 100.0, skipExistingLinked = true
        )
        assertEquals(1, expensePreview.matchedCount)
        assertEquals(-800.0, expensePreview.totalDelta, 0.001)
    }

    @Test
    fun saveAndUpdateRule_hardBlocksPercentageSumAbove100() = runTest {
        val incomeCatId = accountDao.insertAccount(
            AccountEntity(
                name = "Bonus",
                type = AccountType.INCOME,
                subType = AccountSubType.INCOME_CATEGORY
            )
        )
        val envA = envelopeRepository.createEnvelope("Env A", "#10B981", "wallet")
        val envB = envelopeRepository.createEnvelope("Env B", "#3B82F6", "wallet")

        val ruleAId = envelopeRepository.saveRule(
            EnvelopeRuleEntity(
                incomeCategoryId = incomeCatId,
                envelopeId = envA,
                ruleType = RuleType.PERCENTAGE,
                allocationValue = 70.0,
                priority = 1,
                isActive = true
            )
        )

        var threwOnSave = false
        try {
            envelopeRepository.saveRule(
                EnvelopeRuleEntity(
                    incomeCategoryId = incomeCatId,
                    envelopeId = envB,
                    ruleType = RuleType.PERCENTAGE,
                    allocationValue = 40.0,
                    priority = 2,
                    isActive = true
                )
            )
        } catch (_: IllegalStateException) {
            threwOnSave = true
        }
        assertTrue("Expected saveRule to block > 100% total", threwOnSave)

        // Disabling rule A allows saving rule B at 40%
        val ruleA = envelopeRepository.getRuleById(ruleAId)!!
        envelopeRepository.updateRule(ruleA.copy(isActive = false))
        val ruleBId = envelopeRepository.saveRule(
            EnvelopeRuleEntity(
                incomeCategoryId = incomeCatId,
                envelopeId = envB,
                ruleType = RuleType.PERCENTAGE,
                allocationValue = 40.0,
                priority = 2,
                isActive = true
            )
        )
        assertTrue(ruleBId > 0L)
    }

    @Test
    fun deleteArchivedEnvelope_deletesOnlyArchivedAndPreservesLedger() = runTest {
        val (_, journalId) = seedLiquidCash(10_000.0)
        val envId = envelopeRepository.createEnvelope(
            "Temp Vault",
            "#6366F1",
            "wallet",
            initialBalance = 2_000.0
        )

        // Active envelope must NOT be deleted permanently
        assertEquals(false, envelopeRepository.deleteArchivedEnvelope(envId))
        assertNotNull(envelopeRepository.getEnvelopeById(envId))

        // Archive then permanently delete
        envelopeRepository.archiveEnvelope(envelopeRepository.getEnvelopeById(envId)!!)
        assertEquals(true, envelopeRepository.deleteArchivedEnvelope(envId))
        assertNull(envelopeRepository.getEnvelopeById(envId))

        // Physical ledger journal remains intact
        assertNotNull(ledgerDao.getJournalEntryById(journalId))
    }

    @Test
    fun deleteManualEnvelopeTransaction_deletesOnlyManualNonTransferRows() = runTest {
        val (_, journalId) = seedLiquidCash(10_000.0)
        val envA = envelopeRepository.createEnvelope("Bucket A", "#10B981", "wallet")
        val envB = envelopeRepository.createEnvelope("Bucket B", "#3B82F6", "wallet")

        // Manual allocation
        envelopeRepository.allocateFunds(envA, 1_000.0, notes = "Manual fill")
        // Transfer row
        envelopeRepository.transferBetweenEnvelopes(envA, envB, 200.0, notes = "Shift")
        // Journal-linked row
        envelopeRepository.replaceIncomeAllocationsForJournal(
            journalId,
            listOf(envA to 500.0),
            timestamp = 2_000L
        )

        val rows = envelopeRepository.observeEnvelopeMovementLedger(envA).first()
        val manualRow = rows.first { it.journalEntryId == null && it.transferToEnvelopeId == null }
        val transferRow = rows.first { it.transferToEnvelopeId != null }
        val journalRow = rows.first { it.journalEntryId != null }

        assertEquals(false, envelopeRepository.deleteManualEnvelopeTransaction(transferRow.id))
        assertEquals(false, envelopeRepository.deleteManualEnvelopeTransaction(journalRow.id))
        assertEquals(true, envelopeRepository.deleteManualEnvelopeTransaction(manualRow.id))
    }

    @Test
    fun computeBackfillPreview_assetFiltersByDirection() = runTest {
        val bankId = accountDao.insertAccount(
            AccountEntity(name = "HDFC", type = AccountType.ASSET, subType = AccountSubType.BANK)
        )
        val salaryId = accountDao.insertAccount(
            AccountEntity(
                name = "Salary",
                type = AccountType.INCOME,
                subType = AccountSubType.INCOME_CATEGORY
            )
        )
        val foodId = accountDao.insertAccount(
            AccountEntity(
                name = "Groceries",
                type = AccountType.EXPENSE,
                subType = AccountSubType.EXPENSE_CATEGORY
            )
        )
        // Deposit into bank (DEBIT 4000)
        ledgerDao.insertBalancedTransaction(
            JournalEntryEntity(timestamp = 1_000L, description = "Deposit"),
            listOf(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = bankId,
                    amount = 4_000.0,
                    entryType = EntryType.DEBIT
                ),
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = salaryId,
                    amount = 4_000.0,
                    entryType = EntryType.CREDIT
                )
            )
        )
        // Withdrawal from bank (CREDIT 750)
        ledgerDao.insertBalancedTransaction(
            JournalEntryEntity(timestamp = 2_000L, description = "Spend"),
            listOf(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = foodId,
                    amount = 750.0,
                    entryType = EntryType.DEBIT
                ),
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = bankId,
                    amount = 750.0,
                    entryType = EntryType.CREDIT
                )
            )
        )
        val envId = envelopeRepository.createEnvelope("Buffer", "#3B82F6", "wallet")

        val fillPreview = envelopeRepository.computeBackfillPreview(
            envelopeId = envId,
            accountId = bankId,
            startTime = 0L,
            endTime = 5_000L,
            isFill = true,
            isFixedAmount = false,
            value = 100.0,
            skipExistingLinked = false
        )
        assertEquals(1, fillPreview.matchedCount)
        assertEquals(4_000.0, fillPreview.totalDelta, 0.001)

        val drainPreview = envelopeRepository.computeBackfillPreview(
            envelopeId = envId,
            accountId = bankId,
            startTime = 0L,
            endTime = 5_000L,
            isFill = false,
            isFixedAmount = false,
            value = 100.0,
            skipExistingLinked = false
        )
        assertEquals(1, drainPreview.matchedCount)
        assertEquals(-750.0, drainPreview.totalDelta, 0.001)
    }

    @Test
    fun computeBackfillPreview_rejectsReversedDatesAndExcludesEquity() = runTest {
        val envId = envelopeRepository.createEnvelope("Backfill Guard", "#3B82F6", "wallet")
        var dateErr: IllegalArgumentException? = null
        try {
            envelopeRepository.computeBackfillPreview(
                envelopeId = envId,
                accountId = 1L,
                startTime = 5_000L,
                endTime = 1_000L,
                isFill = true,
                isFixedAmount = true,
                value = 100.0,
                skipExistingLinked = false
            )
        } catch (e: IllegalArgumentException) {
            dateErr = e
        }
        assertNotNull(dateErr)

        val equityId = accountDao.insertAccount(
            AccountEntity(
                name = "Opening Equity",
                type = AccountType.EQUITY,
                subType = AccountSubType.CAPITAL
            )
        )
        val bankId = accountDao.insertAccount(
            AccountEntity(
                name = "Main Bank",
                type = AccountType.ASSET,
                subType = AccountSubType.BANK
            )
        )
        ledgerDao.insertBalancedTransaction(
            JournalEntryEntity(timestamp = 2_000L, description = "Opening"),
            listOf(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = bankId,
                    amount = 5_000.0,
                    entryType = EntryType.DEBIT
                ),
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = equityId,
                    amount = 5_000.0,
                    entryType = EntryType.CREDIT
                )
            )
        )
        val preview = envelopeRepository.computeBackfillPreview(
            envelopeId = envId,
            accountId = equityId,
            startTime = 0L,
            endTime = 5_000L,
            isFill = true,
            isFixedAmount = false,
            value = 100.0,
            skipExistingLinked = false
        )
        assertEquals(0, preview.matchedCount)
    }

    @Test
    fun createEnvelope_duplicateArchivedNameMentionsArchived() = runTest {
        val id = envelopeRepository.createEnvelope("Travel Fund", "#3B82F6", "wallet")
        val entity = envelopeRepository.getEnvelopeById(id)!!
        envelopeRepository.archiveEnvelope(entity)

        var err: IllegalArgumentException? = null
        try {
            envelopeRepository.createEnvelope("Travel Fund", "#3B82F6", "wallet")
        } catch (e: IllegalArgumentException) {
            err = e
        }
        assertNotNull(err)
        assertTrue(err!!.message!!.contains("archived", ignoreCase = true))
    }
}
