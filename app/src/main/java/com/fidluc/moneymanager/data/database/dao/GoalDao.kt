package com.fidluc.moneymanager.data.database.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.fidluc.moneymanager.data.database.entity.GoalEntity
import kotlinx.coroutines.flow.Flow

/**
 * Data Access Object for financial savings goals.
 */
@Dao
interface GoalDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertGoal(goal: GoalEntity): Long

    @Update
    suspend fun updateGoal(goal: GoalEntity)

    @Delete
    suspend fun deleteGoal(goal: GoalEntity)

    @Query("SELECT * FROM financial_goals WHERE id = :id LIMIT 1")
    suspend fun getGoalById(id: Long): GoalEntity?

    @Query("SELECT * FROM financial_goals WHERE is_completed = 0 ORDER BY target_date ASC, id ASC")
    fun observeActiveGoals(): Flow<List<GoalEntity>>

    @Query("SELECT * FROM financial_goals ORDER BY is_completed ASC, target_date ASC")
    fun observeAllGoals(): Flow<List<GoalEntity>>

    @Query("UPDATE financial_goals SET saved_amount = :savedAmount, updated_at = :updatedAt WHERE id = :id")
    suspend fun updateSavedAmount(
        id: Long,
        savedAmount: Double,
        updatedAt: Long = System.currentTimeMillis()
    )

    @Query("UPDATE financial_goals SET is_completed = :isCompleted, updated_at = :updatedAt WHERE id = :id")
    suspend fun setGoalCompleted(
        id: Long,
        isCompleted: Boolean,
        updatedAt: Long = System.currentTimeMillis()
    )

    @Query("SELECT * FROM financial_goals ORDER BY id ASC")
    suspend fun getAllGoals(): List<GoalEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertGoals(goals: List<GoalEntity>): List<Long>

    @Query("DELETE FROM financial_goals")
    suspend fun deleteAllGoals()
}
