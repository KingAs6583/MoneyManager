package com.fidluc.moneymanager.core.automation

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TaxReminderWorkerTest {

    @Test
    fun shouldSkipForToggleGates_requiresBothMasterAndTaxReminderEnabled() {
        assertTrue(
            TaxReminderWorker.shouldSkipForToggleGates(
                notificationsEnabled = false,
                taxRemindersEnabled = true
            )
        )
        assertTrue(
            TaxReminderWorker.shouldSkipForToggleGates(
                notificationsEnabled = true,
                taxRemindersEnabled = false
            )
        )
        assertTrue(
            TaxReminderWorker.shouldSkipForToggleGates(
                notificationsEnabled = false,
                taxRemindersEnabled = false
            )
        )
        assertFalse(
            TaxReminderWorker.shouldSkipForToggleGates(
                notificationsEnabled = true,
                taxRemindersEnabled = true
            )
        )
    }

    @Test
    fun shouldSkipForFeatureGate_skipsNonDebugBuildsEvenWhenTogglesEnabled() {
        assertTrue(
            TaxReminderWorker.shouldSkipForFeatureGate(
                isDebugBuild = false,
                notificationsEnabled = true,
                taxRemindersEnabled = true
            )
        )
        assertFalse(
            TaxReminderWorker.shouldSkipForFeatureGate(
                isDebugBuild = true,
                notificationsEnabled = true,
                taxRemindersEnabled = true
            )
        )
        assertTrue(
            TaxReminderWorker.shouldSkipForFeatureGate(
                isDebugBuild = true,
                notificationsEnabled = false,
                taxRemindersEnabled = true
            )
        )
    }

    @Test
    fun dispatchMilestoneIfAllowed_permissionDenied_skipsNotifyAndKeyUpdate() = runTest {
        var notified = false
        var deniedCalled = false
        var markedKey: String? = null

        val dispatched = TaxReminderWorker.dispatchMilestoneIfAllowed(
            milestoneKey = "FY_2026_27_Q1",
            lastNotifiedKey = null,
            hasPermission = false,
            onPermissionDenied = { deniedCalled = true },
            onNotify = { notified = true },
            onMarkNotified = { markedKey = it }
        )

        assertFalse(dispatched)
        assertTrue(deniedCalled)
        assertFalse(notified)
        assertNull(markedKey)
    }

    @Test
    fun dispatchMilestoneIfAllowed_alreadyNotified_skipsDuplicate() = runTest {
        var notified = false
        var markedKey: String? = null

        val dispatched = TaxReminderWorker.dispatchMilestoneIfAllowed(
            milestoneKey = "FY_2026_27_Q1",
            lastNotifiedKey = "FY_2026_27_Q1",
            hasPermission = true,
            onPermissionDenied = { error("Should not call permission denied") },
            onNotify = { notified = true },
            onMarkNotified = { markedKey = it }
        )

        assertFalse(dispatched)
        assertFalse(notified)
        assertNull(markedKey)
    }

    @Test
    fun dispatchMilestoneIfAllowed_permittedAndNew_notifiesAndPersistsKey() = runTest {
        var notified = false
        var markedKey: String? = null

        val dispatched = TaxReminderWorker.dispatchMilestoneIfAllowed(
            milestoneKey = "FY_2026_27_Q2",
            lastNotifiedKey = "FY_2026_27_Q1",
            hasPermission = true,
            onPermissionDenied = { error("Should not call permission denied") },
            onNotify = { notified = true },
            onMarkNotified = { markedKey = it }
        )

        assertTrue(dispatched)
        assertTrue(notified)
        assertEquals("FY_2026_27_Q2", markedKey)
    }
}
