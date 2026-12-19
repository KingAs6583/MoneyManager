package com.fidluc.moneymanager.core.data.portability

import android.content.Context
import androidx.core.net.toUri
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.fidluc.moneymanager.MoneyManagerApplication
import com.fidluc.moneymanager.core.utils.AppLogger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

/**
 * Periodic offline WorkManager worker that saves a rolling SQLite snapshot
 * into the user's designated Backups/ folder.
 */
class LocalAutoBackupWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    companion object {
        const val TAG = "LocalAutoBackupWorker"
        const val WORK_NAME = "local_folder_auto_backup_daily"
    }

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val app = applicationContext as? MoneyManagerApplication
            ?: return@withContext Result.failure()

        val settings = app.appSettingsDataStore
        val enabled = settings.localAutoBackupEnabledFlow.first()
        val rawTreeUri = settings.userWorkspaceTreeUriFlow.first()

        if (!enabled || rawTreeUri.isNullOrBlank()) {
            return@withContext Result.success()
        }

        val treeUri = rawTreeUri.toUri()
        val tempSnapshotFile = File(applicationContext.cacheDir, "local_auto_backup_stage.db")
        return@withContext try {
            FileOutputStream(tempSnapshotFile).use { out ->
                DatabaseBackupEngine.exportDatabaseToStream(
                    context = applicationContext,
                    database = app.database,
                    outputStream = out,
                    password = null
                )
            }
            val fileName = UserFolderBackupHelper.buildAutoBackupFileName(isEncrypted = false)
            val writeResult = UserFolderBackupHelper.writeBackupToUserFolder(
                context = applicationContext,
                treeUri = treeUri,
                sourceFile = tempSnapshotFile,
                fileName = fileName
            )
            if (writeResult.isSuccess) {
                settings.setLastLocalAutoBackupTs(System.currentTimeMillis())
                AppLogger.i(TAG, "Local folder auto-backup saved: $fileName")
                Result.success()
            } else {
                AppLogger.w(
                    TAG,
                    "Local folder auto-backup failed: ${writeResult.exceptionOrNull()?.message}"
                )
                Result.retry()
            }
        } catch (e: Exception) {
            AppLogger.e(TAG, "LocalAutoBackupWorker error: ${e.message}", e)
            Result.retry()
        } finally {
            DatabaseBackupEngine.secureWipeAndDelete(tempSnapshotFile)
        }
    }
}
