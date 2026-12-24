package com.fidluc.moneymanager.repository

import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.RecurringTransactionEntity
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.RecurrenceFrequency
import com.fidluc.moneymanager.data.repository.RecurringTransactionRepository
import com.fidluc.moneymanager.database.BaseDatabaseTest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class RecurringTransactionRepositoryTest : BaseDatabaseTest() {

    private lateinit var repository: RecurringTransactionRepository
    private var bankId: Long = 0L
    private var expenseId: Long = 0L

    @Before
    override fun setUp() {
        super.setUp()
        repository = RecurringTransactionRepository(
            recurringTransactionDao = recurringTransactionDao,
            ioDispatcher = Dispatchers.Unconfined
        )
        kotlinx.coroutines.runBlocking {
            bankId = accountDao.insertAccount(
                AccountEntity(
                    name = "HDFC Bank",
                    type = AccountType.ASSET,
                    subType = AccountSubType.BANK
                )
            )
            expenseId = accountDao.insertAccount(
                AccountEntity(
                    name = "Subscriptions",
                    type = AccountType.EXPENSE,
                    subType = AccountSubType.EXPENSE_CATEGORY
                )
            )
        }
    }

    @Test
    fun createUpdateAndDeleteRecurring_persistAndReflectInStreams() = runTest {
        val id = repository.createRecurring(
            RecurringTransactionEntity(
                title = "Netflix",
                amount = 649.0,
                fromAccountId = bankId,
                toAccountId = expenseId,
                frequency = RecurrenceFrequency.MONTHLY,
                nextDueDate = 10_000L
            )
        )

        assertTrue(id > 0)
        val created = repository.getRecurringById(id)
        assertNotNull(created)
        assertEquals("Netflix", created?.title)

        repository.updateRecurring(created!!.copy(title = "Netflix 4K", amount = 799.0))
        val updated = repository.getRecurringById(id)!!
        assertEquals("Netflix 4K", updated.title)
        assertEquals(799.0, updated.amount, 0.001)
        assertEquals(1, repository.observeAllRecurring().first().size)

        repository.deleteRecurring(updated)
        assertNull(repository.getRecurringById(id))
        assertTrue(repository.observeAllRecurring().first().isEmpty())
    }

    @Test
    fun setRecurringActive_isolatesActiveFromPausedRules() = runTest {
        val id = repository.createRecurring(
            RecurringTransactionEntity(
                title = "Gym Membership",
                amount = 1_500.0,
                fromAccountId = bankId,
                toAccountId = expenseId,
                frequency = RecurrenceFrequency.MONTHLY,
                nextDueDate = 20_000L
            )
        )

        assertEquals(1, repository.observeActiveRecurring().first().size)

        repository.setRecurringActive(id, isActive = false)
        assertTrue(repository.observeActiveRecurring().first().isEmpty())
        assertEquals(1, repository.observeAllRecurring().first().size)
        assertFalse(repository.getRecurringById(id)!!.isActive)

        repository.setRecurringActive(id, isActive = true)
        assertEquals(1, repository.observeActiveRecurring().first().size)
    }

    @Test
    fun observeDueRemindersAndMarkExecuted_advanceNextDueDate() = runTest {
        val id = repository.createRecurring(
            RecurringTransactionEntity(
                title = "Internet Bill",
                amount = 999.0,
                fromAccountId = bankId,
                toAccountId = expenseId,
                frequency = RecurrenceFrequency.MONTHLY,
                nextDueDate = 5_000L,
                isReminderEnabled = true
            )
        )
        repository.createRecurring(
            RecurringTransactionEntity(
                title = "Future Rent",
                amount = 15_000.0,
                fromAccountId = bankId,
                toAccountId = expenseId,
                frequency = RecurrenceFrequency.MONTHLY,
                nextDueDate = 50_000L,
                isReminderEnabled = true
            )
        )

        val dueNow = repository.observeDueReminders(thresholdTimestamp = 10_000L).first()
        assertEquals(1, dueNow.size)
        assertEquals(id, dueNow.first().id)

        repository.markExecuted(id = id, nextDueDate = 35_000L, lastExecuted = 5_000L)
        val afterExec = repository.getRecurringById(id)!!
        assertEquals(35_000L, afterExec.nextDueDate)
        assertEquals(5_000L, afterExec.lastExecutedDate)
        assertTrue(repository.observeDueReminders(thresholdTimestamp = 10_000L).first().isEmpty())
    }
}
