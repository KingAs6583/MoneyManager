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
        assertTrue(envelopeRepository.observeActiveRules().first().isEmpty())
    }
}
