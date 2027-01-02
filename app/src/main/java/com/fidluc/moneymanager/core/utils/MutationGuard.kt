package com.fidluc.moneymanager.core.utils

import java.util.Collections
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Thread-safe single-flight mutation guard for preventing duplicate concurrent ViewModel writes.
 */
class SingleFlightGuard {
    private val inFlight = AtomicBoolean(false)

    fun tryAcquire(): Boolean = inFlight.compareAndSet(false, true)

    fun release() {
        inFlight.set(false)
    }

    inline fun <T> withGuard(onBusy: () -> T, block: () -> T): T {
        if (!tryAcquire()) return onBusy()
        return try {
            block()
        } finally {
            release()
        }
    }
}

/**
 * Thread-safe per-key mutation guard for preventing duplicate concurrent writes on the same ID.
 */
class KeyedFlightGuard<K : Any> {
    private val inFlightIds: MutableSet<K> = Collections.synchronizedSet(mutableSetOf())

    fun tryAcquire(key: K): Boolean = inFlightIds.add(key)

    fun release(key: K) {
        inFlightIds.remove(key)
    }
}
