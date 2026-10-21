package com.fidluc.moneymanager.core.security

import android.app.Activity
import android.view.WindowManager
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
 * in-memory lock state, and dynamic FLAG_SECURE window masking.
 *
 * Implements bank-grade security:
 * - Strictly immediate lock on backgrounding when enabled.
 * - Dynamic FLAG_SECURE prevents recents switcher screen capture without blocking in-app screenshots.
 * - Opt-in default for 100% Google Play Console review crawler compliance.
 */
class BiometricSecurityManager(
    private val appSettingsDataStore: AppSettingsDataStore,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
) : DefaultLifecycleObserver {

    private val _isAppLocked = MutableStateFlow(false)
    val isAppLocked: StateFlow<Boolean> = _isAppLocked.asStateFlow()

    private var isBiometricEnabledCached: Boolean = false

    init {
        scope.launch {
            appSettingsDataStore.biometricLockFlow.collect { enabled ->
                isBiometricEnabledCached = enabled
                if (!enabled) {
                    _isAppLocked.value = false
                }
            }
        }
        ProcessLifecycleOwner.get().lifecycle.addObserver(this)
    }

    override fun onStop(owner: LifecycleOwner) {
        // Strictly immediate lock upon backgrounding if biometric lock is enabled
        if (isBiometricEnabledCached) {
            _isAppLocked.value = true
        }
    }

    fun unlock() {
        _isAppLocked.value = false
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
