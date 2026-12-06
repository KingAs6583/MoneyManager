package com.fidluc.moneymanager.core.data.portability

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.fidluc.moneymanager.core.utils.AppLogger
import java.util.concurrent.TimeUnit

/**
 * Schedules periodic 24-hour local user-folder backups via WorkManager (no network required).
 */
object LocalAutoBackupScheduler {

    private const val TAG = "LocalAutoBackupSched"

    fun schedule(context: Context) {
        val constraints = Constraints.Builder()
            .setRequiresBatteryNotLow(true)
            .build()

        val request = PeriodicWorkRequestBuilder<LocalAutoBackupWorker>(
            24, TimeUnit.HOURS,
            2, TimeUnit.HOURS
        )
            .setConstraints(constraints)
            .build()

        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            LocalAutoBackupWorker.WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            request
        )
        AppLogger.i(TAG, "Scheduled daily local folder auto-backup")
    }

    fun cancel(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(LocalAutoBackupWorker.WORK_NAME)
        AppLogger.i(TAG, "Cancelled daily local folder auto-backup")
    }
}
