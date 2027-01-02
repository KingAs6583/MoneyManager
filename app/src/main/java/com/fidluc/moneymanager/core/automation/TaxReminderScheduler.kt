package com.fidluc.moneymanager.core.automation

import android.content.Context
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.fidluc.moneymanager.BuildConfig
import com.fidluc.moneymanager.core.utils.AppLogger
import java.util.concurrent.TimeUnit

/**
 * Schedules or cancels daily offline Advance / Estimated Tax deadline checks via WorkManager.
 */
object TaxReminderScheduler {

    private const val TAG = "TaxReminderScheduler"

    fun schedule(context: Context) {
        if (!BuildConfig.DEBUG) {
            cancel(context)
            return
        }
        val request = PeriodicWorkRequestBuilder<TaxReminderWorker>(
            24, TimeUnit.HOURS,
            2, TimeUnit.HOURS
        ).build()

        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            TaxReminderWorker.WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            request
        )
        AppLogger.i(TAG, "Scheduled daily tax deadline reminder check")
    }

    fun cancel(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(TaxReminderWorker.WORK_NAME)
        AppLogger.i(TAG, "Cancelled daily tax deadline reminder check")
    }
}
