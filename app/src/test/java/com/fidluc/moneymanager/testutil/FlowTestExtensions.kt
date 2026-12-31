package com.fidluc.moneymanager.testutil

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.Assert.assertNull

/**
 * Awaits the first emission from this [Flow] matching [predicate] within [timeoutMs].
 */
suspend fun <T> Flow<T>.awaitEvent(
    timeoutMs: Long = 5_000L,
    onIo: Boolean = true,
    predicate: suspend (T) -> Boolean = { true }
): T {
    val block: suspend () -> T = {
        withTimeout(timeoutMs) {
            first(predicate)
        }
    }
    return if (onIo) withContext(Dispatchers.IO) { block() } else block()
}

/**
 * Asserts that this [Flow] emits no item within [timeoutMs].
 */
suspend fun <T> Flow<T>.assertNoEvent(
    message: String,
    timeoutMs: Long = 100L,
    onIo: Boolean = false
) {
    val emitted = if (onIo) {
        withContext(Dispatchers.IO) {
            withTimeoutOrNull(timeoutMs) { first() }
        }
    } else {
        withTimeoutOrNull(timeoutMs) { first() }
    }
    assertNull(message, emitted)
}

/**
 * Cancels each ViewModel's scope and awaits full completion before closing Room in `@After`/`tearDown`.
 * Do not call inside `runTest { ... }`; use [cancelViewModelsAndJoinSuspend] instead to avoid deadlocking.
 */
fun cancelViewModelsAndJoin(vararg viewModels: ViewModel) {
    runBlocking {
        viewModels.forEach { vm ->
            vm.viewModelScope.coroutineContext[Job]?.cancelAndJoin()
        }
    }
}

/**
 * Cancels each ViewModel's scope and awaits full completion from inside a suspending test
 * (such as `runTest { ... }`) without blocking the test thread via `runBlocking`.
 */
suspend fun cancelViewModelsAndJoinSuspend(vararg viewModels: ViewModel) {
    withContext(NonCancellable) {
        viewModels.forEach { vm ->
            vm.viewModelScope.coroutineContext[Job]?.cancelAndJoin()
        }
    }
}
