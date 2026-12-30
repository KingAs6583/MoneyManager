package com.fidluc.moneymanager.feature.qalab

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class QaBusyRunnerTest {

    @Test
    fun runQaBusyAction_doubleTapBeforeDispatcherRuns_executesOnlyOnce() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val isBusy = MutableStateFlow(false)
        val statuses = mutableListOf<String>()
        var executions = 0

        runQaBusyAction(
            scope = this,
            isBusy = isBusy,
            emitStatus = statuses::add,
            errorPrefix = "Err",
            dispatcher = dispatcher
        ) {
            executions++
        }
        assertTrue("isBusy must flip to true synchronously before launch executes", isBusy.value)

        runQaBusyAction(
            scope = this,
            isBusy = isBusy,
            emitStatus = statuses::add,
            errorPrefix = "Err",
            dispatcher = dispatcher
        ) {
            executions++
        }

        advanceUntilIdle()
        assertEquals(1, executions)
        assertFalse(isBusy.value)
        assertTrue(statuses.isEmpty())
    }

    @Test
    fun runQaBusyAction_exception_emitsErrorStatusAndResetsIsBusy() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val isBusy = MutableStateFlow(false)
        val statuses = mutableListOf<String>()

        runQaBusyAction(
            scope = this,
            isBusy = isBusy,
            emitStatus = statuses::add,
            errorPrefix = "Seed failed",
            dispatcher = dispatcher
        ) {
            throw IllegalStateException("disk full")
        }

        advanceUntilIdle()
        assertFalse(isBusy.value)
        assertEquals(listOf("Seed failed: disk full"), statuses)
    }

    @Test
    fun runQaBusyAction_cancellation_resetsIsBusyWithoutEmittingError() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val isBusy = MutableStateFlow(false)
        val statuses = mutableListOf<String>()

        runQaBusyAction(
            scope = this,
            isBusy = isBusy,
            emitStatus = statuses::add,
            errorPrefix = "Seed failed",
            dispatcher = dispatcher
        ) {
            throw CancellationException("cancelled")
        }

        advanceUntilIdle()
        assertFalse(isBusy.value)
        assertTrue(statuses.isEmpty())
    }
}
