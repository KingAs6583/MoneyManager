package com.fidluc.moneymanager.core.cloud.worker

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.fidluc.moneymanager.MoneyManagerApplication
import com.fidluc.moneymanager.core.data.portability.BackupCryptoHelper
import com.fidluc.moneymanager.core.data.portability.DatabaseBackupEngine
import com.fidluc.moneymanager.core.utils.AppLogger
import com.fidluc.moneymanager.core.utils.DateUtils
import com.fidluc.moneymanager.data.database.MoneyManagerDatabase
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.Result as KotlinResult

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
        internal fun createTempSnapshotFile(cacheDir: File): File =
            File.createTempFile("drive_auto_backup_", ".db", cacheDir)

        internal suspend fun executeSnapshotAndUpload(
            context: Context,
            database: MoneyManagerDatabase,
            cacheDir: File,
            upload: suspend (file: File, remoteFileName: String) -> KotlinResult<*>,
            onSuccessPrune: suspend () -> Unit = {}
        ): Result {
            var tempSnapshotFile: File? = null
            return try {
                val tempFile = createTempSnapshotFile(cacheDir)
                tempSnapshotFile = tempFile
                // 1. Snapshot to temp file in cacheDir so the user's 5-slot local backups are never evicted
                DatabaseBackupEngine.snapshotDatabaseToFile(
                    context = context,
                    database = database,
                    destFile = tempFile
                )

                // 2. Upload to Google Drive folder
                val timeStamp = DateUtils.formatFileTimestamp()
                val uploadResult = upload(tempFile, "mmbackup_${timeStamp}.db")

                if (uploadResult.isFailure) {
                    AppLogger.e(
                        TAG,
                        "Failed uploading auto-backup to Drive: ${uploadResult.exceptionOrNull()?.message}"
                    )
                    return Result.retry()
                }

                onSuccessPrune()
                AppLogger.i(TAG, "Daily automated Google Drive backup successfully completed!")
                Result.success()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AppLogger.e(TAG, "Error in GoogleDriveAutoBackupWorker: ${e.message}", e)
                Result.retry()
            } finally {
                tempSnapshotFile?.let { BackupCryptoHelper.secureWipeAndDelete(it) }
            }
        }
    }

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        AppLogger.i(TAG, "Starting daily automated Google Drive backup worker")
        val app = applicationContext as? MoneyManagerApplication
            ?: return@withContext Result.failure()

        val googleDriveBackupManager = app.googleDriveBackupManager

        // Ensure session is active
        if (!googleDriveBackupManager.isAccountConnected.value) {
            googleDriveBackupManager.checkExistingSignIn()
        }

        if (!googleDriveBackupManager.isAccountConnected.value) {
            AppLogger.w(TAG, "Google Drive account not connected, cannot execute auto backup")
            return@withContext Result.retry()
        }

        executeSnapshotAndUpload(
            context = applicationContext,
            database = app.database,
            cacheDir = applicationContext.cacheDir,
            upload = { file, remoteFileName ->
                googleDriveBackupManager.uploadBackup(
                    file = file,
                    isEncrypted = false,
                    remoteFileName = remoteFileName
                )
            },
            onSuccessPrune = {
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
            }
        )
    }
}
