package com.fidluc.moneymanager.core.cloud.worker

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.fidluc.moneymanager.core.utils.AppLogger
import java.util.concurrent.TimeUnit

/**
 * Enterprise WorkManager scheduler for periodic daily backups to Google Drive.
 */
object GoogleDriveAutoBackupScheduler {

    private const val TAG = "DriveAutoBackupSched"

    /**
     * Schedules daily Google Drive backup running every 24 hours
     * when the device is connected to a network and battery is not low.
     */
    fun schedule(context: Context) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .setRequiresBatteryNotLow(true)
            .build()

        val dailyWorkRequest = PeriodicWorkRequestBuilder<GoogleDriveAutoBackupWorker>(
            24, TimeUnit.HOURS,
            2, TimeUnit.HOURS // flex interval
        )
            .setConstraints(constraints)
            .build()

        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            GoogleDriveAutoBackupWorker.WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            dailyWorkRequest
        )
        AppLogger.i(TAG, "Scheduled daily Google Drive auto-backup WorkManager task")
    }

    /**
     * Cancels any scheduled auto-backup WorkManager work.
     */
    fun cancel(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(GoogleDriveAutoBackupWorker.WORK_NAME)
        AppLogger.i(TAG, "Cancelled daily Google Drive auto-backup WorkManager task")
    }
}
