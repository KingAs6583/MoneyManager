package com.fidluc.moneymanager.core.cloud.worker

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.fidluc.moneymanager.MoneyManagerApplication
import com.fidluc.moneymanager.core.utils.AppLogger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Background worker that executes an automated daily database backup to Google Drive.
 * Triggered periodically by WorkManager when battery is not low and network is connected.
 */
class GoogleDriveAutoBackupWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    companion object {
        const val TAG = "DriveAutoBackupWorker"
        const val WORK_NAME = "google_drive_auto_backup_daily"
        private const val BACKUP_MAX_AGE_MS = 5L * 24 * 60 * 60 * 1000L // 5 days in ms
    }

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        AppLogger.i(TAG, "Starting daily automated Google Drive backup worker")
        val app = applicationContext as? MoneyManagerApplication
            ?: return@withContext Result.failure()

        val googleDriveBackupManager = app.googleDriveBackupManager
        val dataPortabilityRepository = app.dataPortabilityRepository

        // Ensure session is active
        if (!googleDriveBackupManager.isAccountConnected.value) {
            googleDriveBackupManager.checkExistingSignIn()
        }

        if (!googleDriveBackupManager.isAccountConnected.value) {
            AppLogger.w(TAG, "Google Drive account not connected, cannot execute auto backup")
            return@withContext Result.retry()
        }

        try {
            // 1. Create fresh database snapshot
            val snapshot = dataPortabilityRepository.createQuickDatabaseBackup(
                context = applicationContext,
                password = null
            )

            // 2. Upload to Google Drive folder
            val timeStamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.getDefault()).format(Date())
            val uploadResult = googleDriveBackupManager.uploadBackup(
                file = snapshot.file,
                isEncrypted = false,
                remoteFileName = "mmbackup_${timeStamp}.db"
            )

            if (uploadResult.isFailure) {
                AppLogger.e(
                    TAG,
                    "Failed uploading auto-backup to Drive: ${uploadResult.exceptionOrNull()?.message}"
                )
                return@withContext Result.retry()
            }

            // 3. Age-based retention: prune Drive backups older than 5 days, always keep latest 1
            val freshBackups = googleDriveBackupManager.syncCloudBackups()
                .getOrNull()
                ?.sortedByDescending { it.modifiedTimeEpoch }
                ?: emptyList()
            val cutoff = System.currentTimeMillis() - BACKUP_MAX_AGE_MS
            freshBackups.drop(1).forEach { item ->
                if (item.modifiedTimeEpoch < cutoff) {
                    googleDriveBackupManager.deleteBackup(item.id)
                    AppLogger.i(TAG, "Pruned stale auto-backup (>5d): ${item.name}")
                }
            }

            AppLogger.i(TAG, "Daily automated Google Drive backup successfully completed!")
            Result.success()
        } catch (e: Exception) {
            AppLogger.e(TAG, "Error in GoogleDriveAutoBackupWorker: ${e.message}", e)
            Result.retry()
        }
    }
}
