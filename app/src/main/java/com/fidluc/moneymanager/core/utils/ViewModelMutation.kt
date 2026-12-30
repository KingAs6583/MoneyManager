package com.fidluc.moneymanager.core.utils

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext

/**
 * Launches a single-flight guarded ViewModel mutation with consistent
 * [CancellationException] rethrow, error reporting to [userMessage], and guaranteed cleanup.
 */
fun ViewModel.launchGuardedMutation(
    guard: SingleFlightGuard,
    userMessage: Channel<String>,
    errorMessage: String,
    dispatcher: CoroutineContext = EmptyCoroutineContext,
    onBusy: (() -> Unit)? = null,
    onStart: (() -> Unit)? = null,
    onFinish: (() -> Unit)? = null,
    onSuccess: (() -> Unit)? = null,
    block: suspend () -> String?
) {
    if (!guard.tryAcquire()) {
        onBusy?.invoke()
        return
    }
    onStart?.invoke()
    viewModelScope.launch(dispatcher) {
        try {
            val msg = block()
            if (!msg.isNullOrBlank()) userMessage.trySend(msg)
            onSuccess?.invoke()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            userMessage.trySend(e.message ?: errorMessage)
        } finally {
            onFinish?.invoke()
            guard.release()
        }
    }
}

/**
 * Launches a per-key guarded ViewModel mutation with consistent
 * [CancellationException] rethrow, error reporting to [userMessage], and guaranteed cleanup.
 */
fun <K : Any> ViewModel.launchKeyedMutation(
    guard: KeyedFlightGuard<K>,
    key: K,
    userMessage: Channel<String>,
    errorMessage: String,
    dispatcher: CoroutineContext = EmptyCoroutineContext,
    onBusy: (() -> Unit)? = null,
    onStart: (() -> Unit)? = null,
    onFinish: (() -> Unit)? = null,
    onSuccess: (() -> Unit)? = null,
    block: suspend () -> String?
) {
    if (!guard.tryAcquire(key)) {
        onBusy?.invoke()
        return
    }
    onStart?.invoke()
    viewModelScope.launch(dispatcher) {
        try {
            val msg = block()
            if (!msg.isNullOrBlank()) userMessage.trySend(msg)
            onSuccess?.invoke()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            userMessage.trySend(e.message ?: errorMessage)
        } finally {
            onFinish?.invoke()
            guard.release(key)
        }
    }
}
