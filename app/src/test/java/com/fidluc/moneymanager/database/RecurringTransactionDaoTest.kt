package com.fidluc.moneymanager.database

import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.RecurringTransactionEntity
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.RecurrenceFrequency
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class RecurringTransactionDaoTest : BaseDatabaseTest() {

    private var fromAccountId: Long = 0L
    private var toAccountId: Long = 0L

    @Before
    override fun setUp() {
        super.setUp()
        runBlocking {
            fromAccountId = accountDao.insertAccount(
                AccountEntity(
                    name = "Main Checking",
                    type = AccountType.ASSET,
                    subType = AccountSubType.BANK,
                    currency = "USD"
                )
            )
            toAccountId = accountDao.insertAccount(
                AccountEntity(
                    name = "Rent Expense",
                    type = AccountType.EXPENSE,
                    subType = AccountSubType.EXPENSE_CATEGORY,
                    currency = "USD"
                )
            )
        }
    }

    @Test
    fun insertAndGetRecurringById() = runBlocking {
        val entry = RecurringTransactionEntity(
            title = "Monthly Rent",
            amount = 1200.0,
            fromAccountId = fromAccountId,
            toAccountId = toAccountId,
            frequency = RecurrenceFrequency.MONTHLY,
            nextDueDate = 1711929600000L,
            autoPost = true
        )

        val id = recurringTransactionDao.insertRecurring(entry)

        val fetched = recurringTransactionDao.getRecurringById(id)
        assertNotNull(fetched)
        assertEquals("Monthly Rent", fetched?.title)
        assertEquals(1200.0, fetched?.amount ?: 0.0, 0.01)
        assertTrue(fetched?.autoPost == true)
    }

    @Test
    fun observeActiveRecurring() = runBlocking {
        val active = RecurringTransactionEntity(
            title = "Gym Subscription",
            amount = 50.0,
            fromAccountId = fromAccountId,
            toAccountId = toAccountId,
            frequency = RecurrenceFrequency.MONTHLY,
            nextDueDate = 1711929600000L,
            isActive = true
        )
        val inactive = RecurringTransactionEntity(
            title = "Old Magazine",
            amount = 10.0,
            fromAccountId = fromAccountId,
            toAccountId = toAccountId,
            frequency = RecurrenceFrequency.MONTHLY,
            nextDueDate = 1711929600000L,
            isActive = false
        )

        recurringTransactionDao.insertRecurring(active)
        recurringTransactionDao.insertRecurring(inactive)

        val list = recurringTransactionDao.observeActiveRecurring().first()
        assertEquals(1, list.size)
        assertEquals("Gym Subscription", list[0].title)
    }

    @Test
    fun markExecuted() = runBlocking {
        val entry = RecurringTransactionEntity(
            title = "Netflix",
            amount = 15.0,
            fromAccountId = fromAccountId,
            toAccountId = toAccountId,
            frequency = RecurrenceFrequency.MONTHLY,
            nextDueDate = 1700000000000L
        )

        val id = recurringTransactionDao.insertRecurring(entry)
        val nextDue = 1702592000000L
        val executedAt = 1700000000000L

        recurringTransactionDao.markExecuted(id, nextDueDate = nextDue, lastExecuted = executedAt)

        val updated = recurringTransactionDao.getRecurringById(id)
        assertEquals(nextDue, updated?.nextDueDate)
        assertEquals(executedAt, updated?.lastExecutedDate)
    }

    @Test
    fun setRecurringActive() = runBlocking {
        val entry = RecurringTransactionEntity(
            title = "Internet Bill",
            amount = 60.0,
            fromAccountId = fromAccountId,
            toAccountId = toAccountId,
            frequency = RecurrenceFrequency.MONTHLY,
            nextDueDate = 1711929600000L,
            isActive = true
        )

        val id = recurringTransactionDao.insertRecurring(entry)
        recurringTransactionDao.setRecurringActive(id, false)

        val updated = recurringTransactionDao.getRecurringById(id)
        assertFalse(updated?.isActive == true)
    }
}
