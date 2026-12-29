package com.fidluc.moneymanager.core.datastore

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [34])
class AppConfigDataStoreTest {

    private lateinit var context: Context
    private lateinit var appConfigDataStore: AppConfigDataStore

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        appConfigDataStore = AppConfigDataStore(context)
        runBlocking { appConfigDataStore.clear() }
    }

    @Test
    fun reconcileOnboardingFlag_whenSyncPrefTrueAndDataStoreFalse_updatesDataStore() = runTest {
        context.getSharedPreferences("app_config_sync", Context.MODE_PRIVATE)
            .edit()
            .putBoolean("onboarding_completed", true)
            .commit()

        assertTrue(appConfigDataStore.isOnboardingCompletedSync)
        assertFalse(appConfigDataStore.isOnboardingCompletedFlow.first())

        appConfigDataStore.reconcileOnboardingFlagFromSyncPrefs()

        assertTrue(appConfigDataStore.isOnboardingCompletedFlow.first())
    }

    @Test
    fun reconcileOnboardingFlag_whenSyncPrefFalse_leavesDataStoreFalse() = runTest {
        context.getSharedPreferences("app_config_sync", Context.MODE_PRIVATE)
            .edit()
            .putBoolean("onboarding_completed", false)
            .commit()

        appConfigDataStore.reconcileOnboardingFlagFromSyncPrefs()

        assertFalse(appConfigDataStore.isOnboardingCompletedFlow.first())
    }

    @Test
    fun clear_resetsBothSyncPrefsAndDataStore() = runTest {
        appConfigDataStore.setOnboardingCompleted(true)
        assertTrue(appConfigDataStore.isOnboardingCompletedSync)
        assertTrue(appConfigDataStore.isOnboardingCompletedFlow.first())

        appConfigDataStore.clear()

        assertFalse(appConfigDataStore.isOnboardingCompletedSync)
        assertFalse(appConfigDataStore.isOnboardingCompletedFlow.first())
    }

    @Test
    fun reconcileOnboardingFlag_whenBothTrue_remainsTrueIdempotently() = runTest {
        appConfigDataStore.setOnboardingCompleted(true)
        appConfigDataStore.reconcileOnboardingFlagFromSyncPrefs()
        assertTrue(appConfigDataStore.isOnboardingCompletedSync)
        assertTrue(appConfigDataStore.isOnboardingCompletedFlow.first())
    }

    @Test
    fun milestonesAndCatchUpTimestamp_roundTripAndResetCleanly() = runTest {
        appConfigDataStore.setLastCatchUpTimestamp(1_700_000_000_000L)
        assertEquals(1_700_000_000_000L, appConfigDataStore.lastCatchUpTimestampFlow.first())

        appConfigDataStore.updateStreak(
            currentStreak = 5,
            longestStreak = 12,
            date = "2026-12-29",
            timestamp = 1_700_000_001_000L
        )
        appConfigDataStore.unlockBadge("first_expense")
        appConfigDataStore.markBadgeCelebrated("first_expense")

        assertEquals(5, appConfigDataStore.currentStreakDaysFlow.first())
        assertEquals(12, appConfigDataStore.longestStreakDaysFlow.first())
        assertEquals("2026-12-29", appConfigDataStore.lastStreakDateFlow.first())
        assertTrue(appConfigDataStore.unlockedBadgesFlow.first().contains("first_expense"))
        assertTrue(appConfigDataStore.celebratedBadgesFlow.first().contains("first_expense"))

        appConfigDataStore.resetMilestones()
        assertEquals(0, appConfigDataStore.currentStreakDaysFlow.first())
        assertEquals(0, appConfigDataStore.longestStreakDaysFlow.first())
        assertTrue(appConfigDataStore.unlockedBadgesFlow.first().isEmpty())
        assertTrue(appConfigDataStore.celebratedBadgesFlow.first().isEmpty())
    }
}
