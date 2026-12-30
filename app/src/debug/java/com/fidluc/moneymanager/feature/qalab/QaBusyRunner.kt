package com.fidluc.moneymanager.feature.qalab

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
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
    try {
        scope.launch(dispatcher) {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                emitStatus("$errorPrefix: ${e.message}")
            } finally {
                isBusy.value = false
            }
        }
    } catch (e: Throwable) {
        isBusy.value = false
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
