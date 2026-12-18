package com.fidluc.moneymanager.data.repository

import com.fidluc.moneymanager.core.utils.toStandardizedName
import com.fidluc.moneymanager.data.database.dao.GoalDao
import com.fidluc.moneymanager.data.database.entity.GoalEntity
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.withContext

/**
 * Repository managing financial savings targets and progress tracking.
 */
class GoalRepository(
    private val goalDao: GoalDao,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {

    fun observeActiveGoals(): Flow<List<GoalEntity>> =
        goalDao.observeActiveGoals().distinctUntilChanged()

    fun observeAllGoals(): Flow<List<GoalEntity>> =
        goalDao.observeAllGoals().distinctUntilChanged()

    suspend fun getGoalById(id: Long): GoalEntity? = withContext(ioDispatcher) {
        goalDao.getGoalById(id)
    }

    suspend fun createGoal(goal: GoalEntity): Long = withContext(ioDispatcher) {
        goalDao.insertGoal(goal.copy(name = goal.name.toStandardizedName()))
    }

    suspend fun updateGoal(goal: GoalEntity) = withContext(ioDispatcher) {
        goalDao.updateGoal(
            goal.copy(
                name = goal.name.toStandardizedName(),
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun deleteGoal(goal: GoalEntity) = withContext(ioDispatcher) {
        goalDao.deleteGoal(goal)
    }

    suspend fun updateSavedAmount(id: Long, savedAmount: Double) = withContext(ioDispatcher) {
        goalDao.updateSavedAmount(id = id, savedAmount = savedAmount)
    }

    suspend fun setGoalCompleted(id: Long, isCompleted: Boolean) = withContext(ioDispatcher) {
        goalDao.setGoalCompleted(id = id, isCompleted = isCompleted)
    }
}
