package com.fidluc.moneymanager.core.security

import android.app.Activity
import android.content.Context
import android.view.WindowManager
import androidx.core.content.edit
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import com.fidluc.moneymanager.MoneyManagerApplication
import com.fidluc.moneymanager.core.datastore.AppSettingsDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Manages foreground/background lifecycle lock transitions via ProcessLifecycleOwner,
 * in-memory lock state, inactivity timeout grace period, and dynamic FLAG_SECURE window masking.
 *
 * Implements biometric lock security:
 * - Configurable inactivity timeout (Immediately, 30s, 1m, 5m).
 * - Dynamic FLAG_SECURE prevents recents switcher screen capture without blocking in-app screenshots.
 * - Opt-in default for 100% Google Play Console review crawler compliance.
 */
class BiometricSecurityManager(
    context: Context? = null,
    private val appSettingsDataStore: AppSettingsDataStore,
    scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
) : DefaultLifecycleObserver {

    private val prefs = context?.getSharedPreferences("security_sync", Context.MODE_PRIVATE)

    @Volatile
    private var isBiometricEnabledCached: Boolean =
        prefs?.getBoolean("biometric_enabled", false) ?: false

    @Volatile
    private var autoLockTimeoutCached: Long = prefs?.getLong("auto_lock_timeout_ms", 0L) ?: 0L

    @Volatile
    private var lastBackgroundTimestamp: Long = 0L

    @Volatile
    private var autoLockSuppressedUntil: Long = 0L

    @Volatile
    private var hasUnlockedInSession: Boolean = false

    @Volatile
    private var initialEmissionHandled: Boolean = false

    private val _isAppLocked = MutableStateFlow(isBiometricEnabledCached)
    val isAppLocked: StateFlow<Boolean> = _isAppLocked.asStateFlow()

    init {
        scope.launch {
            appSettingsDataStore.biometricLockFlow.collect { enabled ->
                val isFirstEmission = !initialEmissionHandled
                initialEmissionHandled = true
                val wasEnabled = isBiometricEnabledCached
                isBiometricEnabledCached = enabled
                prefs?.edit { putBoolean("biometric_enabled", enabled) }
                if (!enabled) {
                    _isAppLocked.value = false
                } else if (!isFirstEmission && !wasEnabled) {
                    // Mid-session toggle ON from Settings: do not immediately lock the user out.
                    // Lock will engage on the next background resume or cold start.
                    hasUnlockedInSession = true
                } else if (!hasUnlockedInSession) {
                    _isAppLocked.value = true
                }
            }
        }
        scope.launch {
            appSettingsDataStore.autoLockTimeoutFlow.collect { timeout ->
                autoLockTimeoutCached = timeout.millis
                prefs?.edit { putLong("auto_lock_timeout_ms", timeout.millis) }
            }
        }
        try {
            ProcessLifecycleOwner.get().lifecycle.addObserver(this)
        } catch (_: Exception) {
            // Gracefully ignore in non-Android / unit test environments
        }
    }

    private fun getMonotonicTimestamp(): Long {
        return try {
            android.os.SystemClock.elapsedRealtime()
        } catch (_: Throwable) {
            System.currentTimeMillis()
        }
    }

    /**
     * Temporarily suppresses auto-lock transitions when launching external system activities
     * such as Storage Access Framework file pickers, system share sheets, or Google OAuth.
     */
    fun suppressNextAutoLock(durationMs: Long = 120_000L) {
        autoLockSuppressedUntil = getMonotonicTimestamp() + durationMs
    }

    /**
     * Clears any pending external-activity auto-lock suppression when a prompt returns or is
     * canceled without triggering a background transition.
     */
    fun clearAutoLockSuppression() {
        autoLockSuppressedUntil = 0L
    }

    override fun onStop(owner: LifecycleOwner) {
        val now = getMonotonicTimestamp()
        lastBackgroundTimestamp = now
        // If an external system intent (file picker / share sheet) was launched within grace period, do not lock
        if (now < autoLockSuppressedUntil) {
            return
        }
        if (isBiometricEnabledCached && autoLockTimeoutCached == 0L) {
            _isAppLocked.value = true
        }
    }

    override fun onStart(owner: LifecycleOwner) {
        val now = getMonotonicTimestamp()
        // If returning from external activity within suppression grace period, clear suppression and stay unlocked
        if (now < autoLockSuppressedUntil) {
            autoLockSuppressedUntil = 0L
            return
        }
        autoLockSuppressedUntil = 0L
        if (isBiometricEnabledCached && !_isAppLocked.value && lastBackgroundTimestamp > 0L) {
            val elapsed = now - lastBackgroundTimestamp
            if (elapsed >= autoLockTimeoutCached) {
                _isAppLocked.value = true
            }
        }
    }

    fun unlock() {
        hasUnlockedInSession = true
        _isAppLocked.value = false
        lastBackgroundTimestamp = 0L
    }

    fun lock() {
        if (isBiometricEnabledCached) {
            _isAppLocked.value = true
        }
    }

    /**
     * Dynamic FLAG_SECURE:
     * Masks the Android Task Switcher (recents screen) with a blank preview when leaving
     * foreground or while locked, but allows normal screenshots while unlocked in foreground.
     */
    fun updateWindowSecurity(activity: Activity, isForeground: Boolean) {
        val shouldProtect = !isForeground || _isAppLocked.value
        if (shouldProtect && isBiometricEnabledCached) {
            activity.window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        } else {
            activity.window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }
}

/**
 * Convenience accessor for the application-wide BiometricSecurityManager.
 */
val Context.securityManager: BiometricSecurityManager
    get() = (applicationContext as MoneyManagerApplication).biometricSecurityManager

