package com.fidluc.moneymanager.feature.envelopes

import androidx.lifecycle.viewModelScope
import com.fidluc.moneymanager.core.MainDispatcherRule
import com.fidluc.moneymanager.data.database.entity.EnvelopeRuleEntity
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.RuleType
import com.fidluc.moneymanager.data.repository.AccountRepository
import com.fidluc.moneymanager.data.repository.EnvelopeRepository
import com.fidluc.moneymanager.database.BaseDatabaseTest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class EnvelopeRulesViewModelTest : BaseDatabaseTest() {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private lateinit var accountRepo: AccountRepository
    private lateinit var envelopeRepo: EnvelopeRepository
    private lateinit var viewModel: EnvelopeRulesViewModel

    private var salaryId: Long = 0L
    private var ruleId: Long = 0L

    @Before
    override fun setUp() {
        super.setUp()
        accountRepo = AccountRepository(accountDao, Dispatchers.Unconfined)
        envelopeRepo = EnvelopeRepository(envelopeDao, Dispatchers.Unconfined)

        runBlocking {
            salaryId = accountRepo.createAccount(
                "Salary",
                AccountType.INCOME,
                AccountSubType.INCOME_CATEGORY
            )
            val savingsId = envelopeRepo.createEnvelope("Savings", "#009688", "savings")
            ruleId = envelopeRepo.saveRule(
                EnvelopeRuleEntity(
                    incomeCategoryId = salaryId,
                    envelopeId = savingsId,
                    ruleType = RuleType.PERCENTAGE,
                    allocationValue = 25.0,
                    priority = 1,
                    isActive = true
                )
            )
        }

        viewModel = EnvelopeRulesViewModel(
            envelopeRepository = envelopeRepo,
            accountRepository = accountRepo
        )
    }

    @After
    override fun tearDown() {
        viewModel.viewModelScope.cancel()
        super.tearDown()
    }

    @Test
    fun categoryRulesItems_aggregatesPercentageAndFixedTotals() = runTest {
        val items = viewModel.categoryRulesItems.first { it.isNotEmpty() }
        val salaryItem = items.first { it.category.id == salaryId }
        assertEquals(25.0, salaryItem.totalPercentage, 0.001)
        assertEquals(0.0, salaryItem.totalFixed, 0.001)
        assertEquals(1, salaryItem.rules.size)
    }

    @Test
    fun toggleAndDeleteRule_updateDatabaseAndEmitMessage() = runTest {
        val rule = envelopeRepo.getRuleById(ruleId)!!
        viewModel.toggleRuleActive(rule)
        val toggled = envelopeRepo.observeAllRules()
            .first { rules -> rules.firstOrNull { it.id == ruleId }?.isActive == false }
        assertFalse(toggled.first { it.id == ruleId }.isActive)

        viewModel.deleteRule(envelopeRepo.getRuleById(ruleId)!!)
        assertTrue(viewModel.userMessage.first { it.contains("deleted", ignoreCase = true) }
            .contains("deleted", ignoreCase = true))
        assertTrue(envelopeRepo.observeAllRules().first().isEmpty())
    }

    @Test
    fun categoryRulesItems_preservesRawTotalPercentageAboveHundred() = runTest {
        val envA = envelopeRepo.createEnvelope("Needs", "#2196F3", "home")
        val envB = envelopeRepo.createEnvelope("Wants", "#FF9800", "star")
        // Deactivate seeded 25% rule so active percentage rules sum strictly to 100.004
        val existing = envelopeRepo.getRuleById(ruleId)!!
        envelopeRepo.saveRule(existing.copy(isActive = false))
        envelopeRepo.saveRule(
            EnvelopeRuleEntity(
                incomeCategoryId = salaryId,
                envelopeId = envA,
                ruleType = RuleType.PERCENTAGE,
                allocationValue = 50.002,
                priority = 2,
                isActive = true
            )
        )
        // Seed legacy >100% row directly in DAO (repository hard-blocks new saves above 100%)
        envelopeDao.insertEnvelopeRule(
            EnvelopeRuleEntity(
                incomeCategoryId = salaryId,
                envelopeId = envB,
                ruleType = RuleType.PERCENTAGE,
                allocationValue = 50.002,
                priority = 3,
                isActive = true
            )
        )

        val salaryItem = viewModel.categoryRulesItems
            .first { list -> list.firstOrNull { it.category.id == salaryId }?.rules?.size == 3 }
            .first { it.category.id == salaryId }

        assertTrue(
            "Expected unrounded totalPercentage > 100.0, got ${salaryItem.totalPercentage}",
            salaryItem.totalPercentage > 100.0
        )
        assertEquals(100.004, salaryItem.totalPercentage, 0.0001)
    }

    @Test
    fun toggleRuleActive_blocksReenablingRuleWhenTotalExceeds100() = runTest {
        val envA = envelopeRepo.createEnvelope("Needs Reenable", "#2196F3", "home")
        val envB = envelopeRepo.createEnvelope("Wants Reenable", "#FF9800", "star")
        val existing = envelopeRepo.getRuleById(ruleId)!!
        envelopeRepo.saveRule(existing.copy(isActive = false))

        envelopeRepo.saveRule(
            EnvelopeRuleEntity(
                incomeCategoryId = salaryId,
                envelopeId = envA,
                ruleType = RuleType.PERCENTAGE,
                allocationValue = 80.0,
                priority = 2,
                isActive = true
            )
        )
        val inactiveId = envelopeRepo.saveRule(
            EnvelopeRuleEntity(
                incomeCategoryId = salaryId,
                envelopeId = envB,
                ruleType = RuleType.PERCENTAGE,
                allocationValue = 30.0,
                priority = 3,
                isActive = false
            )
        )
        val inactiveRule = envelopeRepo.getRuleById(inactiveId)!!
        assertTrue(viewModel.toggleRuleActive(inactiveRule))
        assertTrue(viewModel.userMessage.first().contains("exceeds 100%", ignoreCase = true))
        assertFalse(envelopeRepo.getRuleById(inactiveId)!!.isActive)
    }
}
