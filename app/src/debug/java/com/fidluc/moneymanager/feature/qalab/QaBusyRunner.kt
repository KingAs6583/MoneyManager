package com.fidluc.moneymanager.feature.qalab

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext

/**
 * Runs a QA Lab coroutine action while holding [isBusy], rethrowing [CancellationException],
 * and reporting non-cancellation failures through [emitStatus].
 */
internal fun runQaBusyAction(
    scope: CoroutineScope,
    isBusy: MutableStateFlow<Boolean>,
    emitStatus: (String) -> Unit,
    errorPrefix: String,
    dispatcher: CoroutineContext = EmptyCoroutineContext,
    block: suspend () -> Unit
) {
    if (!isBusy.compareAndSet(false, true)) return
    val started = AtomicBoolean(false)
    val cleared = AtomicBoolean(false)
    fun releaseOnce() {
        if (cleared.compareAndSet(false, true)) {
            isBusy.value = false
        }
    }
    try {
        val job = scope.launch(dispatcher) {
            started.set(true)
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                emitStatus("$errorPrefix: ${e.message}")
            } finally {
                releaseOnce()
            }
        }
        job.invokeOnCompletion {
            if (!started.get()) {
                releaseOnce()
            }
        }
        if (job.isCancelled && !started.get()) {
            releaseOnce()
        }
    } catch (e: Throwable) {
        releaseOnce()
        throw e
    }
}

/**
 * Runs a non-blocking QA Lab coroutine action with [CancellationException] rethrow
 * and error reporting through [emitStatus].
 */
internal fun runQaAction(
    scope: CoroutineScope,
    emitStatus: (String) -> Unit,
    errorPrefix: String,
    dispatcher: CoroutineContext = EmptyCoroutineContext,
    block: suspend () -> Unit
) {
    scope.launch(dispatcher) {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            emitStatus("$errorPrefix: ${e.message}")
        }
    }
}
