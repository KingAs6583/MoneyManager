package com.fidluc.moneymanager

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.biometric.BiometricPrompt
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.fidluc.moneymanager.ui.App
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Main Activity extending FragmentActivity for AndroidX BiometricPrompt support.
 * Manages dynamic FLAG_SECURE window masking on pause/resume and root lock overlay state.
 */
class MainActivity : FragmentActivity() {

    private val app get() = application as MoneyManagerApplication
    private val securityManager get() = app.biometricSecurityManager
    private val authManager get() = app.biometricAuthManager

    private var lockErrorMessage by mutableStateOf<String?>(null)
    private var canDisableLockToRecover by mutableStateOf(false)
    private var canUseDevicePinToRecover by mutableStateOf(false)
    private var canOpenSecuritySettings by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        authManager.reattachPendingLegacyCredential(
            activity = this,
            onSuccess = {
                lockErrorMessage = null
                canDisableLockToRecover = false
                canUseDevicePinToRecover = false
                canOpenSecuritySettings = false
                securityManager.unlock()
                securityManager.updateWindowSecurity(this, isForeground = true)
                triggerMilestoneEvaluationSafe()
            },
            onCancel = {
                // Remain on lock screen overlay
            }
        )
        setContent {
            val isLocked by securityManager.isAppLocked.collectAsStateWithLifecycle()
            App(
                isLocked = isLocked,
                onUnlockRequested = { promptUnlock() },
                lockErrorMessage = lockErrorMessage,
                canDisableLockToRecover = canDisableLockToRecover,
                onDisableLockAndRecover = { disableLockAndRecover() },
                canUseDevicePinToRecover = canUseDevicePinToRecover,
                onUseDevicePinRequested = { promptLegacyDevicePinUnlock() },
                canOpenSecuritySettings = canOpenSecuritySettings,
                onOpenSecuritySettings = { openSecuritySettings() }
            )
        }
    }

    override fun onResume() {
        super.onResume()
        securityManager.updateWindowSecurity(this, isForeground = true)
        if (!securityManager.isAppLocked.value) {
            triggerMilestoneEvaluationSafe()
        }
    }

    override fun onPause() {
        super.onPause()
        securityManager.updateWindowSecurity(this, isForeground = false)
    }

    private fun triggerMilestoneEvaluationSafe() {
        lifecycleScope.launch(Dispatchers.Default) {
            runCatching {
                app.achievementEngine.evaluateDailyStreak()
                app.achievementEngine.evaluateFinancialMilestones()
            }
        }
    }

    private fun openSecuritySettings() {
        runCatching {
            startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS))
        }.onFailure {
            runCatching { startActivity(Intent(Settings.ACTION_SETTINGS)) }
        }
    }

    private fun disableLockAndRecover() {
        lifecycleScope.launch {
            app.appSettingsDataStore.setBiometricLockEnabled(false)
            lockErrorMessage = null
            canDisableLockToRecover = false
            canUseDevicePinToRecover = false
            canOpenSecuritySettings = false
            securityManager.unlock()
            securityManager.updateWindowSecurity(this@MainActivity, isForeground = true)
            triggerMilestoneEvaluationSafe()
        }
    }

    private fun shouldOfferDisableLockRecovery(errorCode: Int): Boolean =
        errorCode == BiometricPrompt.ERROR_NO_DEVICE_CREDENTIAL ||
                (errorCode == BiometricPrompt.ERROR_NO_BIOMETRICS &&
                        !authManager.canFallbackToLegacyDeviceCredential())

    private fun promptLegacyDevicePinUnlock() {
        lockErrorMessage = null
        canUseDevicePinToRecover = false
        authManager.authenticateWithLegacyDeviceCredential(
            activity = this,
            title = "Unlock Money Manager",
            subtitle = "Enter your device PIN, pattern, or password",
            onSuccess = {
                lockErrorMessage = null
                canDisableLockToRecover = false
                canUseDevicePinToRecover = false
                canOpenSecuritySettings = false
                securityManager.unlock()
                securityManager.updateWindowSecurity(this, isForeground = true)
                triggerMilestoneEvaluationSafe()
            },
            onError = { errorCode, errString ->
                lockErrorMessage = errString.toString()
                    .ifBlank { "Unable to verify your device credential. Please try again." }
                canDisableLockToRecover = shouldOfferDisableLockRecovery(errorCode)
                canOpenSecuritySettings = errorCode == BiometricPrompt.ERROR_UNABLE_TO_PROCESS
            },
            onCancel = {
                canUseDevicePinToRecover = authManager.canFallbackToLegacyDeviceCredential()
            }
        )
    }

    private fun promptUnlock() {
        lockErrorMessage = null
        canDisableLockToRecover = false
        canUseDevicePinToRecover = false
        canOpenSecuritySettings = false
        authManager.authenticate(
            activity = this,
            title = "Unlock Money Manager",
            subtitle = "Verify your identity to view your finances",
            onSuccess = {
                lockErrorMessage = null
                canDisableLockToRecover = false
                canUseDevicePinToRecover = false
                canOpenSecuritySettings = false
                securityManager.unlock()
                securityManager.updateWindowSecurity(this, isForeground = true)
                triggerMilestoneEvaluationSafe()
            },
            onError = { errorCode, errString ->
                lockErrorMessage = errString.toString()
                    .ifBlank { "Unable to verify your identity. Please try again." }
                canDisableLockToRecover = shouldOfferDisableLockRecovery(errorCode)
                canOpenSecuritySettings = errorCode == BiometricPrompt.ERROR_UNABLE_TO_PROCESS
                canUseDevicePinToRecover =
                    (errorCode == BiometricPrompt.ERROR_LOCKOUT ||
                            errorCode == BiometricPrompt.ERROR_LOCKOUT_PERMANENT) &&
                            authManager.canFallbackToLegacyDeviceCredential()
            },
            onCancel = {
                // Remain on lock screen overlay
            }
        )
    }
}
