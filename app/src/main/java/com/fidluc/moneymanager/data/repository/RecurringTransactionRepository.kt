package com.fidluc.moneymanager.data.repository

import com.fidluc.moneymanager.data.database.dao.RecurringTransactionDao
import com.fidluc.moneymanager.data.database.entity.RecurringTransactionEntity
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.withContext

/**
 * Repository managing recurring transactions, subscriptions, and payment reminders.
 */
class RecurringTransactionRepository(
    private val recurringTransactionDao: RecurringTransactionDao,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {

    fun observeActiveRecurring(): Flow<List<RecurringTransactionEntity>> =
        recurringTransactionDao.observeActiveRecurring().distinctUntilChanged()

    fun observeAllRecurring(): Flow<List<RecurringTransactionEntity>> =
        recurringTransactionDao.observeAllRecurring().distinctUntilChanged()

    fun observeDueReminders(thresholdTimestamp: Long): Flow<List<RecurringTransactionEntity>> =
        recurringTransactionDao.observeDueReminders(thresholdTimestamp).distinctUntilChanged()

    suspend fun getRecurringById(id: Long): RecurringTransactionEntity? =
        withContext(ioDispatcher) {
            recurringTransactionDao.getRecurringById(id)
        }

    suspend fun createRecurring(entry: RecurringTransactionEntity): Long =
        withContext(ioDispatcher) {
            recurringTransactionDao.insertRecurring(entry)
        }

    suspend fun updateRecurring(entry: RecurringTransactionEntity) = withContext(ioDispatcher) {
        recurringTransactionDao.updateRecurring(entry.copy(updatedAt = System.currentTimeMillis()))
    }

    suspend fun deleteRecurring(entry: RecurringTransactionEntity) = withContext(ioDispatcher) {
        recurringTransactionDao.deleteRecurring(entry)
    }

    suspend fun markExecuted(id: Long, nextDueDate: Long, lastExecuted: Long) =
        withContext(ioDispatcher) {
            recurringTransactionDao.markExecuted(
                id = id,
                nextDueDate = nextDueDate,
                lastExecuted = lastExecuted
            )
        }

    suspend fun setRecurringActive(id: Long, isActive: Boolean) = withContext(ioDispatcher) {
        recurringTransactionDao.setRecurringActive(id = id, isActive = isActive)
    }
}
