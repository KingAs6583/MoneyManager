package com.fidluc.moneymanager.feature.envelopes

import com.fidluc.moneymanager.core.MainDispatcherRule
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.RuleType
import com.fidluc.moneymanager.data.repository.AccountRepository
import com.fidluc.moneymanager.data.repository.EnvelopeRepository
import com.fidluc.moneymanager.database.BaseDatabaseTest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
import com.fidluc.moneymanager.testutil.cancelViewModelsAndJoin
import com.fidluc.moneymanager.testutil.cancelViewModelsAndJoinSuspend

@OptIn(ExperimentalCoroutinesApi::class)
class CreateEnvelopeRuleViewModelTest : BaseDatabaseTest() {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private lateinit var accountRepo: AccountRepository
    private lateinit var envelopeRepo: EnvelopeRepository
    private lateinit var viewModel: CreateEnvelopeRuleViewModel

    private var salaryId: Long = 0L
    private var billsId: Long = 0L
    private var reserveId: Long = 0L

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
            billsId = envelopeRepo.createEnvelope("Bills", "#FF5722", "receipt")
            reserveId = envelopeRepo.createEnvelope("Reserve", "#3F51B5", "shield")
        }

        viewModel = CreateEnvelopeRuleViewModel(
            initialCategoryId = salaryId,
            initialRuleId = null,
            envelopeRepository = envelopeRepo,
            accountRepository = accountRepo
        )
    }

    @After
    override fun tearDown() {
        cancelViewModelsAndJoin(viewModel)
        super.tearDown()
    }

    @Test
    fun saveRule_rejectsInvalidPercentageAndSelfSpillover() = runTest {
        var called = false
        viewModel.saveRule(salaryId, billsId, RuleType.PERCENTAGE, 0.0, 1, null) { called = true }
        assertTrue(viewModel.userMessage.first().contains("positive", ignoreCase = true))
        assertFalse(called)

        viewModel.saveRule(salaryId, billsId, RuleType.PERCENTAGE, 120.0, 1, null) { called = true }
        assertTrue(viewModel.userMessage.first().contains("100%", ignoreCase = true))
        assertFalse(called)

        viewModel.saveRule(salaryId, billsId, RuleType.PERCENTAGE, 30.0, 1, billsId) {
            called = true
        }
        assertTrue(viewModel.userMessage.first().contains("same", ignoreCase = true))
        assertFalse(called)
    }

    @Test
    fun saveRule_rejectsZeroOrNegativePriority() = runTest {
        var succeeded = false
        viewModel.saveRule(salaryId, billsId, RuleType.PERCENTAGE, 40.0, 0, reserveId) {
            succeeded = true
        }
        assertTrue(
            viewModel.userMessage.first()
                .contains("Priority must be 1 or higher", ignoreCase = true)
        )
        assertFalse(succeeded)
        assertTrue(envelopeRepo.observeAllRules().first().isEmpty())

        viewModel.saveRule(salaryId, billsId, RuleType.PERCENTAGE, 40.0, -3, reserveId) {
            succeeded = true
        }
        assertTrue(
            viewModel.userMessage.first()
                .contains("Priority must be 1 or higher", ignoreCase = true)
        )
        assertFalse(succeeded)
    }

    @Test
    fun saveRule_rejectsInvalidIdsAndNonFiniteValue() = runTest {
        var called = false
        viewModel.saveRule(0L, billsId, RuleType.PERCENTAGE, 20.0, 1, null) { called = true }
        assertTrue(viewModel.userMessage.first().contains("income category", ignoreCase = true))
        assertFalse(called)

        viewModel.saveRule(salaryId, 0L, RuleType.PERCENTAGE, 20.0, 1, null) { called = true }
        assertTrue(viewModel.userMessage.first().contains("target envelope", ignoreCase = true))
        assertFalse(called)

        viewModel.saveRule(salaryId, billsId, RuleType.PERCENTAGE, Double.NaN, 1, null) {
            called = true
        }
        assertTrue(viewModel.userMessage.first().contains("finite", ignoreCase = true))
        assertFalse(called)

        viewModel.saveRule(
            salaryId,
            billsId,
            RuleType.FIXED_AMOUNT,
            Double.POSITIVE_INFINITY,
            1,
            null
        ) {
            called = true
        }
        assertTrue(viewModel.userMessage.first().contains("finite", ignoreCase = true))
        assertFalse(called)
    }

    @Test
    fun incomeCategories_excludesArchivedAndNonIncomeCategoryRows() = runTest {
        val archivedId = accountRepo.createAccount(
            "Old Salary",
            AccountType.INCOME,
            AccountSubType.INCOME_CATEGORY
        )
        accountRepo.archiveAccount(accountRepo.getAccountById(archivedId)!!)
        accountRepo.createAccount(
            "Income Group",
            AccountType.INCOME,
            AccountSubType.CAPITAL
        )

        val cats = viewModel.incomeCategories.first { it.isNotEmpty() }
        assertEquals(listOf(salaryId), cats.map { it.id })
    }

    @Test
    fun missingInitialRuleId_setsRuleNotFoundTrue() = runTest {
        val missingVm = CreateEnvelopeRuleViewModel(
            initialCategoryId = null,
            initialRuleId = 999_999L,
            envelopeRepository = envelopeRepo,
            accountRepository = accountRepo
        )
        try {
            assertTrue(missingVm.ruleNotFound.first { it })
        } finally {
            cancelViewModelsAndJoinSuspend(missingVm)
        }
    }

    @Test
    fun saveRule_blocksWhenActivePercentageSumExceeds100() = runTest {
        envelopeRepo.saveRule(
            com.fidluc.moneymanager.data.database.entity.EnvelopeRuleEntity(
                incomeCategoryId = salaryId,
                envelopeId = billsId,
                ruleType = RuleType.PERCENTAGE,
                allocationValue = 70.0,
                priority = 1,
                spilloverEnvelopeId = null
            )
        )

        var succeeded = false
        viewModel.saveRule(salaryId, reserveId, RuleType.PERCENTAGE, 40.0, 2, null) {
            succeeded = true
        }
        val msg = viewModel.userMessage.first()
        assertTrue(msg.contains("exceeds 100%", ignoreCase = true))
        assertTrue(msg.contains("30.00%"))
        assertFalse(succeeded)
    }

    @Test
    fun updateRule_excludesCurrentRuleFromPercentageLimit() = runTest {
        val ruleId = envelopeRepo.saveRule(
            com.fidluc.moneymanager.data.database.entity.EnvelopeRuleEntity(
                incomeCategoryId = salaryId,
                envelopeId = billsId,
                ruleType = RuleType.PERCENTAGE,
                allocationValue = 60.0,
                priority = 1,
                spilloverEnvelopeId = null
            )
        )
        envelopeRepo.saveRule(
            com.fidluc.moneymanager.data.database.entity.EnvelopeRuleEntity(
                incomeCategoryId = salaryId,
                envelopeId = reserveId,
                ruleType = RuleType.PERCENTAGE,
                allocationValue = 20.0,
                priority = 2,
                spilloverEnvelopeId = null
            )
        )

        val editVm = CreateEnvelopeRuleViewModel(
            initialCategoryId = salaryId,
            initialRuleId = ruleId,
            envelopeRepository = envelopeRepo,
            accountRepository = accountRepo
        )
        try {
            editVm.existingRule.first { it?.id == ruleId }
            var succeeded = false
            editVm.saveRule(salaryId, billsId, RuleType.PERCENTAGE, 80.0, 1, null) {
                succeeded = true
            }
            assertTrue(editVm.userMessage.first().contains("updated", ignoreCase = true))
            assertTrue(succeeded)
            assertEquals(80.0, envelopeRepo.getRuleById(ruleId)!!.allocationValue, 0.001)
        } finally {
            cancelViewModelsAndJoinSuspend(editVm)
        }
    }
}
