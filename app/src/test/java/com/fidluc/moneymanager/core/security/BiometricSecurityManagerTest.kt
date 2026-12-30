package com.fidluc.moneymanager.core.security

import android.app.Activity
import android.content.Context
import android.view.WindowManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.test.core.app.ApplicationProvider
import com.fidluc.moneymanager.core.datastore.AppSettingsDataStore
import com.fidluc.moneymanager.core.preferences.AutoLockTimeout
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [34])
class BiometricSecurityManagerTest {

    private lateinit var context: Context
    private lateinit var appSettingsDataStore: AppSettingsDataStore
    private val testDispatcher = UnconfinedTestDispatcher()
    private val testScope = TestScope(testDispatcher)

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        appSettingsDataStore = AppSettingsDataStore(context)
        // Clear preferences before each test
        context.getSharedPreferences("security_sync", Context.MODE_PRIVATE).edit().clear().commit()
        kotlinx.coroutines.runBlocking {
            appSettingsDataStore.setBiometricLockEnabled(false)
            appSettingsDataStore.setAutoLockTimeout(AutoLockTimeout.IMMEDIATELY)
        }
        context.getSharedPreferences("security_sync", Context.MODE_PRIVATE).edit().clear().commit()
    }

    @Test
    fun coldStart_whenBiometricEnabledInSyncPrefs_immediatelyStartsLocked() = runTest {
        // Pre-set biometric enabled in synchronous shared preferences and datastore
        val prefs = context.getSharedPreferences("security_sync", Context.MODE_PRIVATE)
        prefs.edit().putBoolean("biometric_enabled", true).commit()
        appSettingsDataStore.setBiometricLockEnabled(true)

        val securityManager = BiometricSecurityManager(
            context = context,
            appSettingsDataStore = appSettingsDataStore,
            scope = testScope
        )

        // Must be locked immediately on cold-start (no UI flash)
        assertTrue(securityManager.isAppLocked.value)

        // When user authenticates, unlock
        securityManager.unlock()
        assertFalse(securityManager.isAppLocked.value)

        // When app goes to background (onStop), should lock again immediately
        val mockLifecycleOwner = object : LifecycleOwner {
            override val lifecycle: Lifecycle = LifecycleRegistry(this)
        }
        securityManager.onStop(mockLifecycleOwner)
        assertTrue(securityManager.isAppLocked.value)
    }

    @Test
    fun coldStart_whenBiometricDisabled_startsUnlocked() = runTest {
        val securityManager = BiometricSecurityManager(
            context = context,
            appSettingsDataStore = appSettingsDataStore,
            scope = testScope
        )

        assertFalse(securityManager.isAppLocked.value)
    }

    @Test
    fun autoLockTimeout_staysUnlockedBeforeGraceAndLocksAfterGrace() = runTest {
        appSettingsDataStore.setBiometricLockEnabled(true)
        appSettingsDataStore.setAutoLockTimeout(AutoLockTimeout.THIRTY_SECONDS)

        val securityManager = BiometricSecurityManager(
            context = context,
            appSettingsDataStore = appSettingsDataStore,
            scope = testScope
        )
        securityManager.unlock()
        assertFalse(securityManager.isAppLocked.value)

        val owner = object : LifecycleOwner {
            override val lifecycle: Lifecycle = LifecycleRegistry(this)
        }
        securityManager.onStop(owner)
        shadowOf(android.os.Looper.getMainLooper()).idleFor(10, TimeUnit.SECONDS)
        securityManager.onStart(owner)
        assertFalse("Should remain unlocked before 30s timeout", securityManager.isAppLocked.value)

        securityManager.onStop(owner)
        shadowOf(android.os.Looper.getMainLooper()).idleFor(31, TimeUnit.SECONDS)
        securityManager.onStart(owner)
        assertTrue("Should lock after 30s timeout elapses", securityManager.isAppLocked.value)
    }

    @Test
    fun suppressNextAutoLock_skipsLockInGraceAndClearRestoresLock() = runTest {
        appSettingsDataStore.setBiometricLockEnabled(true)
        appSettingsDataStore.setAutoLockTimeout(AutoLockTimeout.IMMEDIATELY)

        val securityManager = BiometricSecurityManager(
            context = context,
            appSettingsDataStore = appSettingsDataStore,
            scope = testScope
        )
        securityManager.unlock()
        val owner = object : LifecycleOwner {
            override val lifecycle: Lifecycle = LifecycleRegistry(this)
        }

        securityManager.suppressNextAutoLock(60_000L)
        securityManager.onStop(owner)
        assertFalse(securityManager.isAppLocked.value)
        securityManager.onStart(owner)
        assertFalse(securityManager.isAppLocked.value)

        securityManager.suppressNextAutoLock(60_000L)
        securityManager.clearAutoLockSuppression()
        securityManager.onStop(owner)
        assertTrue(securityManager.isAppLocked.value)
    }

    @Test
    fun midSessionToggleOn_doesNotImmediatelyLockActiveSession() = runTest {
        val securityManager = BiometricSecurityManager(
            context = context,
            appSettingsDataStore = appSettingsDataStore,
            scope = testScope
        )
        assertFalse(securityManager.isAppLocked.value)

        appSettingsDataStore.setBiometricLockEnabled(true)
        testScheduler.advanceUntilIdle()
        assertFalse(
            "Mid-session toggle ON should not lock user out immediately",
            securityManager.isAppLocked.value
        )
    }

    @Test
    fun lock_noOpWhenDisabled_andLocksWhenEnabled() = runTest {
        val securityManager = BiometricSecurityManager(
            context = context,
            appSettingsDataStore = appSettingsDataStore,
            scope = testScope
        )
        securityManager.lock()
        assertFalse(securityManager.isAppLocked.value)

        appSettingsDataStore.setBiometricLockEnabled(true)
        testScheduler.advanceUntilIdle()
        securityManager.lock()
        assertTrue(securityManager.isAppLocked.value)
    }

    @Test
    fun setBiometricLockEnabled_mirrorsSynchronouslyToSecuritySyncPrefs() = runTest {
        val prefs = context.getSharedPreferences("security_sync", Context.MODE_PRIVATE)
        assertFalse(prefs.getBoolean("biometric_enabled", false))

        appSettingsDataStore.setBiometricLockEnabled(true)
        assertTrue(prefs.getBoolean("biometric_enabled", false))

        appSettingsDataStore.setAutoLockTimeout(AutoLockTimeout.ONE_MINUTE)
        assertEquals(60_000L, prefs.getLong("auto_lock_timeout_ms", 0L))
    }

    @Test
    fun suppressNextAutoLock_afterGraceExpires_locksOnStart() = runTest {
        appSettingsDataStore.setBiometricLockEnabled(true)
        appSettingsDataStore.setAutoLockTimeout(AutoLockTimeout.IMMEDIATELY)

        val securityManager = BiometricSecurityManager(
            context = context,
            appSettingsDataStore = appSettingsDataStore,
            scope = testScope
        )
        securityManager.unlock()
        val owner = object : LifecycleOwner {
            override val lifecycle: Lifecycle = LifecycleRegistry(this)
        }

        securityManager.suppressNextAutoLock(5_000L)
        securityManager.onStop(owner)
        assertFalse(securityManager.isAppLocked.value)

        shadowOf(android.os.Looper.getMainLooper()).idleFor(6, TimeUnit.SECONDS)
        securityManager.onStart(owner)
        assertTrue(
            "Should lock once suppression grace period expires",
            securityManager.isAppLocked.value
        )
    }

    @Test
    fun onStart_withoutPriorOnStop_doesNotLockUnlockedSession() = runTest {
        appSettingsDataStore.setBiometricLockEnabled(true)
        appSettingsDataStore.setAutoLockTimeout(AutoLockTimeout.IMMEDIATELY)

        val securityManager = BiometricSecurityManager(
            context = context,
            appSettingsDataStore = appSettingsDataStore,
            scope = testScope
        )
        securityManager.unlock()
        val owner = object : LifecycleOwner {
            override val lifecycle: Lifecycle = LifecycleRegistry(this)
        }

        securityManager.onStart(owner)
        assertFalse(securityManager.isAppLocked.value)
    }

    @Test
    fun updateWindowSecurity_togglesFlagSecureBasedOnLockAndForeground() = runTest {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        appSettingsDataStore.setBiometricLockEnabled(true)

        val securityManager = BiometricSecurityManager(
            context = context,
            appSettingsDataStore = appSettingsDataStore,
            scope = testScope
        )

        // Locked in foreground -> FLAG_SECURE set
        securityManager.updateWindowSecurity(activity, isForeground = true)
        assertTrue(
            (activity.window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE) != 0
        )

        // Unlocked in foreground -> FLAG_SECURE cleared (in-app screenshots allowed)
        securityManager.unlock()
        securityManager.updateWindowSecurity(activity, isForeground = true)
        assertFalse(
            (activity.window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE) != 0
        )

        // Unlocked in background -> FLAG_SECURE set (masks recents preview)
        securityManager.updateWindowSecurity(activity, isForeground = false)
        assertTrue(
            (activity.window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE) != 0
        )

        // Disabled -> FLAG_SECURE always cleared
        appSettingsDataStore.setBiometricLockEnabled(false)
        securityManager.updateWindowSecurity(activity, isForeground = false)
        assertFalse(
            (activity.window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE) != 0
        )
    }
}
