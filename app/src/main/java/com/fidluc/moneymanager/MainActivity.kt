package com.fidluc.moneymanager

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val isLocked by securityManager.isAppLocked.collectAsStateWithLifecycle()
            App(
                isLocked = isLocked,
                onUnlockRequested = { promptUnlock() }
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

    private fun promptUnlock() {
        authManager.authenticate(
            activity = this,
            title = "Unlock Money Manager",
            subtitle = "Verify your identity to view your finances",
            onSuccess = {
                securityManager.unlock()
                securityManager.updateWindowSecurity(this, isForeground = true)
                triggerMilestoneEvaluationSafe()
            },
            onError = { _, _ ->
                // Remain on lock screen overlay
            },
            onCancel = {
                // Remain on lock screen overlay
            }
        )
    }
}
