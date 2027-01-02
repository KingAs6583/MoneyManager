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
 * [CancellationException] rethrow, guaranteed cleanup, and release-before-notify ordering
 * so callbacks and message collectors can immediately start a follow-up mutation.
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
    onError: ((String) -> Unit)? = null,
    block: suspend () -> String?
): Boolean {
    if (!guard.tryAcquire()) {
        onBusy?.invoke()
        return false
    }
    onStart?.invoke()
    viewModelScope.launch(dispatcher) {
        var message: String? = null
        var errorMsg: String? = null
        var succeeded = false
        try {
            message = block()
            succeeded = true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            errorMsg = e.message ?: errorMessage
        } finally {
            onFinish?.invoke()
            guard.release()
        }
        if (succeeded) {
            if (!message.isNullOrBlank()) userMessage.trySend(message)
            onSuccess?.invoke()
        } else if (errorMsg != null) {
            if (onError != null) onError(errorMsg) else userMessage.trySend(errorMsg)
        }
    }
    return true
}

/**
 * Launches a per-key guarded ViewModel mutation with consistent
 * [CancellationException] rethrow, guaranteed cleanup, and release-before-notify ordering
 * so callbacks and message collectors can immediately start a follow-up mutation.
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
    onError: ((String) -> Unit)? = null,
    block: suspend () -> String?
): Boolean {
    if (!guard.tryAcquire(key)) {
        onBusy?.invoke()
        return false
    }
    onStart?.invoke()
    viewModelScope.launch(dispatcher) {
        var message: String? = null
        var errorMsg: String? = null
        var succeeded = false
        try {
            message = block()
            succeeded = true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            errorMsg = e.message ?: errorMessage
        } finally {
            onFinish?.invoke()
            guard.release(key)
        }
        if (succeeded) {
            if (!message.isNullOrBlank()) userMessage.trySend(message)
            onSuccess?.invoke()
        } else if (errorMsg != null) {
            if (onError != null) onError(errorMsg) else userMessage.trySend(errorMsg)
        }
    }
    return true
}
