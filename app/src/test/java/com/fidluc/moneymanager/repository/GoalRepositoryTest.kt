package com.fidluc.moneymanager.repository

import com.fidluc.moneymanager.data.database.entity.EnvelopeEntity
import com.fidluc.moneymanager.data.database.entity.GoalEntity
import com.fidluc.moneymanager.data.repository.GoalRepository
import com.fidluc.moneymanager.database.BaseDatabaseTest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class GoalRepositoryTest : BaseDatabaseTest() {

    private lateinit var goalRepository: GoalRepository

    @Before
    override fun setUp() {
        super.setUp()
        goalRepository = GoalRepository(
            goalDao = goalDao,
            ioDispatcher = Dispatchers.Unconfined
        )
    }

    @Test
    fun createGoal_persistsAndCalculatesProgressAccurately() = runTest {
        val goalId = goalRepository.createGoal(
            GoalEntity(
                name = "Emergency Fund",
                targetAmount = 100000.0,
                savedAmount = 25000.0
            )
        )

        assertTrue(goalId > 0)
        val goal = goalRepository.getGoalById(goalId)
        assertNotNull(goal)
        assertEquals("Emergency Fund", goal?.name)
        assertEquals(100000.0, goal?.targetAmount ?: 0.0, 0.001)
        assertEquals(25000.0, goal?.savedAmount ?: 0.0, 0.001)
        assertEquals(25.0, goal?.progressPercentage ?: 0.0, 0.001)
        assertEquals(75000.0, goal?.remainingAmount ?: 0.0, 0.001)
    }

    @Test
    fun setGoalCompleted_updatesStatusAndIsolatesActiveGoals() = runTest {
        val goalId = goalRepository.createGoal(
            GoalEntity(
                name = "MacBook Pro",
                targetAmount = 150000.0,
                savedAmount = 150000.0
            )
        )

        var activeGoals = goalRepository.observeActiveGoals().first()
        assertEquals(1, activeGoals.size)

        goalRepository.setGoalCompleted(goalId, true)

        activeGoals = goalRepository.observeActiveGoals().first()
        assertEquals(0, activeGoals.size)

        val allGoals = goalRepository.observeAllGoals().first()
        assertEquals(1, allGoals.size)
        assertTrue(allGoals[0].isCompleted)
    }

    @Test
    fun createGoal_linkedToEnvelope_persistsForeignKeyCorrectly() = runTest {
        val envId = envelopeDao.insertEnvelope(
            EnvelopeEntity(
                name = "Car Down Payment",
                colorHex = "#3B82F6",
                iconName = "car",
                targetMonthlyBudget = 20000.0
            )
        )

        val goalId = goalRepository.createGoal(
            GoalEntity(
                name = "New EV Down Payment",
                targetAmount = 300000.0,
                savedAmount = 40000.0,
                envelopeId = envId
            )
        )

        val retrieved = goalRepository.getGoalById(goalId)
        assertNotNull(retrieved)
        assertEquals(envId, retrieved?.envelopeId)
    }
}
