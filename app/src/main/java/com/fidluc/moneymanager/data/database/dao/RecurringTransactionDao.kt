package com.fidluc.moneymanager.data.database.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.fidluc.moneymanager.data.database.entity.RecurringTransactionEntity
import kotlinx.coroutines.flow.Flow

/**
 * Data Access Object for recurring transactions and scheduled bill reminders.
 */
@Dao
interface RecurringTransactionDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRecurring(entry: RecurringTransactionEntity): Long

    @Update
    suspend fun updateRecurring(entry: RecurringTransactionEntity)

    @Delete
    suspend fun deleteRecurring(entry: RecurringTransactionEntity)

    @Query("SELECT * FROM recurring_transactions WHERE id = :id LIMIT 1")
    suspend fun getRecurringById(id: Long): RecurringTransactionEntity?

    @Query("SELECT * FROM recurring_transactions WHERE is_active = 1 ORDER BY next_due_date ASC")
    fun observeActiveRecurring(): Flow<List<RecurringTransactionEntity>>

    @Query("SELECT * FROM recurring_transactions ORDER BY next_due_date ASC")
    fun observeAllRecurring(): Flow<List<RecurringTransactionEntity>>

    @Query(
        """
        SELECT * FROM recurring_transactions 
        WHERE is_active = 1 AND is_reminder_enabled = 1 AND next_due_date <= :thresholdTimestamp 
        ORDER BY next_due_date ASC
    """
    )
    fun observeDueReminders(thresholdTimestamp: Long): Flow<List<RecurringTransactionEntity>>

    @Query(
        """
        SELECT * FROM recurring_transactions 
        WHERE is_active = 1 AND auto_post = 1 AND next_due_date <= :currentTimestamp 
        ORDER BY next_due_date ASC
    """
    )
    suspend fun getDueAutoPostRecurringSync(currentTimestamp: Long): List<RecurringTransactionEntity>

    @Query("UPDATE recurring_transactions SET next_due_date = :nextDueDate, last_executed_date = :lastExecuted, updated_at = :updatedAt WHERE id = :id")
    suspend fun markExecuted(
        id: Long,
        nextDueDate: Long,
        lastExecuted: Long,
        updatedAt: Long = System.currentTimeMillis()
    )

    @Query("UPDATE recurring_transactions SET is_active = :isActive, updated_at = :updatedAt WHERE id = :id")
    suspend fun setRecurringActive(
        id: Long,
        isActive: Boolean,
        updatedAt: Long = System.currentTimeMillis()
    )

    @Query("SELECT * FROM recurring_transactions ORDER BY id ASC")
    suspend fun getAllRecurring(): List<RecurringTransactionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRecurringList(entries: List<RecurringTransactionEntity>): List<Long>

    @Query("UPDATE recurring_transactions SET next_due_date = next_due_date - :shiftMs, updated_at = :updatedAt WHERE is_active = 1")
    suspend fun shiftActiveDueDatesBack(
        shiftMs: Long,
        updatedAt: Long = System.currentTimeMillis()
    ): Int

    @Query("DELETE FROM recurring_transactions")
    suspend fun deleteAllRecurring()
}
