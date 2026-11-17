package com.fidluc.moneymanager.core.security

import android.app.Activity
import android.content.Context
import android.view.WindowManager
import androidx.core.content.edit
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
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
 * Implements bank-grade security:
 * - Configurable inactivity timeout (Immediately, 30s, 1m, 5m).
 * - Dynamic FLAG_SECURE prevents recents switcher screen capture without blocking in-app screenshots.
 * - Opt-in default for 100% Google Play Console review crawler compliance.
 */
class BiometricSecurityManager(
    context: Context? = null,
    private val appSettingsDataStore: AppSettingsDataStore,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
) : DefaultLifecycleObserver {

    private val prefs = context?.getSharedPreferences("security_sync", Context.MODE_PRIVATE)
    private var isBiometricEnabledCached: Boolean =
        prefs?.getBoolean("biometric_enabled", false) ?: false
    private var autoLockTimeoutCached: Long = prefs?.getLong("auto_lock_timeout_ms", 0L) ?: 0L
    private var lastBackgroundTimestamp: Long = 0L

    private val _isAppLocked = MutableStateFlow(isBiometricEnabledCached)
    val isAppLocked: StateFlow<Boolean> = _isAppLocked.asStateFlow()

    init {
        scope.launch {
            appSettingsDataStore.biometricLockFlow.collect { enabled ->
                isBiometricEnabledCached = enabled
                prefs?.edit { putBoolean("biometric_enabled", enabled) }
                if (!enabled) {
                    _isAppLocked.value = false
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

    override fun onStop(owner: LifecycleOwner) {
        lastBackgroundTimestamp = System.currentTimeMillis()
        if (isBiometricEnabledCached && autoLockTimeoutCached == 0L) {
            _isAppLocked.value = true
        }
    }

    override fun onStart(owner: LifecycleOwner) {
        if (isBiometricEnabledCached && !_isAppLocked.value && lastBackgroundTimestamp > 0L) {
            val elapsed = System.currentTimeMillis() - lastBackgroundTimestamp
            if (elapsed >= autoLockTimeoutCached) {
                _isAppLocked.value = true
            }
        }
    }

    fun unlock() {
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
