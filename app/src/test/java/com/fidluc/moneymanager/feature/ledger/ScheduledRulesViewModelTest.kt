package com.fidluc.moneymanager.feature.ledger

import androidx.lifecycle.viewModelScope
import com.fidluc.moneymanager.core.MainDispatcherRule
import com.fidluc.moneymanager.data.database.entity.RecurringTransactionEntity
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.RecurrenceFrequency
import com.fidluc.moneymanager.data.repository.AccountRepository
import com.fidluc.moneymanager.data.repository.RecurringTransactionRepository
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
class ScheduledRulesViewModelTest : BaseDatabaseTest() {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private lateinit var recurringRepo: RecurringTransactionRepository
    private lateinit var accountRepo: AccountRepository
    private lateinit var viewModel: ScheduledRulesViewModel

    private var bankId: Long = 0L
    private var expenseId: Long = 0L
    private var ruleId: Long = 0L

    @Before
    override fun setUp() {
        super.setUp()
        recurringRepo =
            RecurringTransactionRepository(recurringTransactionDao, Dispatchers.Unconfined)
        accountRepo = AccountRepository(accountDao, Dispatchers.Unconfined)

        runBlocking {
            bankId = accountRepo.createAccount("HDFC Bank", AccountType.ASSET, AccountSubType.BANK)
            expenseId = accountRepo.createAccount(
                "Music",
                AccountType.EXPENSE,
                AccountSubType.EXPENSE_CATEGORY
            )
            ruleId = recurringRepo.createRecurring(
                RecurringTransactionEntity(
                    title = "Spotify",
                    amount = 119.0,
                    fromAccountId = bankId,
                    toAccountId = expenseId,
                    frequency = RecurrenceFrequency.MONTHLY,
                    nextDueDate = System.currentTimeMillis() - 10_000L,
                    isReminderEnabled = true
                )
            )
        }

        viewModel = ScheduledRulesViewModel(
            recurringRepo = recurringRepo,
            accountRepo = accountRepo
        )
    }

    @After
    override fun tearDown() {
        viewModel.viewModelScope.cancel()
        super.tearDown()
    }

    @Test
    fun uiState_loadsRulesDueRemindersAndAccountNames() = runTest {
        val state = viewModel.uiState.first { !it.isLoading }
        assertEquals(1, state.rules.size)
        assertEquals(1, state.dueReminders.size)
        assertEquals("HDFC Bank", state.accountNameMap[bankId])
    }

    @Test
    fun toggleActiveAndDeleteRule_persistChanges() = runTest {
        val rule = recurringRepo.getRecurringById(ruleId)!!
        viewModel.toggleActive(rule)
        val paused = viewModel.uiState.first { it.rules.any { r -> r.id == ruleId && !r.isActive } }
        assertFalse(paused.rules.first().isActive)

        viewModel.deleteRule(paused.rules.first())
        val afterDelete = viewModel.uiState.first { !it.isLoading && it.rules.isEmpty() }
        assertTrue(afterDelete.rules.isEmpty())
    }

    @Test
    fun uiState_retainsArchivedAccountNames() = runTest {
        val bank = accountRepo.getAccountById(bankId)!!
        accountRepo.archiveAccount(bank)
        val state = viewModel.uiState.first { !it.isLoading }
        assertEquals("HDFC Bank", state.accountNameMap[bankId])
    }
}
