package com.fidluc.moneymanager.core.security

import android.content.Context
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.test.core.app.ApplicationProvider
import com.fidluc.moneymanager.core.datastore.AppSettingsDataStore
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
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
        kotlinx.coroutines.runBlocking { appSettingsDataStore.setBiometricLockEnabled(false) }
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
}
