package com.fidluc.moneymanager.feature.qalab

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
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

    @Test
    fun runQaBusyAction_alreadyCancelledScope_resetsIsBusyImmediately() {
        val cancelledScope = CoroutineScope(Job())
        cancelledScope.cancel()
        val isBusy = MutableStateFlow(false)
        val statuses = mutableListOf<String>()

        runQaBusyAction(
            scope = cancelledScope,
            isBusy = isBusy,
            emitStatus = statuses::add,
            errorPrefix = "Seed failed"
        ) {
            error("must not execute on cancelled scope")
        }

        assertFalse("isBusy must reset when scope is already cancelled", isBusy.value)
        assertTrue(statuses.isEmpty())
    }

    @Test
    fun runQaBusyAction_cancelJob1ThenStartJob2_doesNotClearJob2IsBusy() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val isBusy = MutableStateFlow(false)
        val statuses = mutableListOf<String>()
        val scope1 = CoroutineScope(Job())
        var job2Executed = false

        runQaBusyAction(
            scope = scope1,
            isBusy = isBusy,
            emitStatus = statuses::add,
            errorPrefix = "Job1",
            dispatcher = dispatcher
        ) {
            error("job1 should be cancelled before running")
        }
        assertTrue(isBusy.value)

        // Cancel queued job1; StandardTestDispatcher completes the cancelled job on runCurrent(), firing invokeOnCompletion.
        val job2Gate = CompletableDeferred<Unit>()
        scope1.cancel()
        assertTrue("job1 remains active until dispatcher drains its cancellation", isBusy.value)
        testScheduler.runCurrent()
        assertFalse("job1 cancellation must release isBusy once drained", isBusy.value)

        runQaBusyAction(
            scope = this,
            isBusy = isBusy,
            emitStatus = statuses::add,
            errorPrefix = "Job2",
            dispatcher = dispatcher
        ) {
            job2Gate.await()
            job2Executed = true
        }
        assertTrue("job2 must hold isBusy while pending", isBusy.value)
        testScheduler.runCurrent()
        assertTrue("job2 must still hold isBusy after job1 drains", isBusy.value)

        job2Gate.complete(Unit)
        advanceUntilIdle()
        assertTrue("job2 must have executed", job2Executed)
        assertFalse("isBusy must be false once job2 finishes", isBusy.value)
        assertTrue(statuses.isEmpty())
    }

    @Test
    fun runQaBusyAction_cancelSuspendedJob1ThenStartJob2_job1FinallyDoesNotClearJob2IsBusy() =
        runTest {
            val dispatcher = StandardTestDispatcher(testScheduler)
            val isBusy = MutableStateFlow(false)
            val statuses = mutableListOf<String>()
            val scope1 = CoroutineScope(Job())
            val job1Gate = CompletableDeferred<Unit>()
            val job2Gate = CompletableDeferred<Unit>()
            var job1Started = false
            var job2Executed = false

            runQaBusyAction(
                scope = scope1,
                isBusy = isBusy,
                emitStatus = statuses::add,
                errorPrefix = "Job1",
                dispatcher = dispatcher
            ) {
                job1Started = true
                job1Gate.await()
            }
            testScheduler.runCurrent()
            assertTrue("job1 must have started and suspended", job1Started)
            assertTrue("job1 must hold isBusy while suspended", isBusy.value)

            scope1.cancel()
            testScheduler.runCurrent()
            assertFalse("job1 finally block must release isBusy after cancellation", isBusy.value)

            runQaBusyAction(
                scope = this,
                isBusy = isBusy,
                emitStatus = statuses::add,
                errorPrefix = "Job2",
                dispatcher = dispatcher
            ) {
                job2Gate.await()
                job2Executed = true
            }
            assertTrue("job2 must hold isBusy while pending", isBusy.value)
            testScheduler.runCurrent()
            assertTrue("job2 must still hold isBusy while suspended", isBusy.value)

            job2Gate.complete(Unit)
            advanceUntilIdle()
            assertTrue("job2 must have executed", job2Executed)
            assertFalse("isBusy must be false once job2 finishes", isBusy.value)
        assertTrue(statuses.isEmpty())
    }
}
