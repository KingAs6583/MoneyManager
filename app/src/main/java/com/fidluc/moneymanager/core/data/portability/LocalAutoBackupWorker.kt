package com.fidluc.moneymanager.core.data.portability

import android.content.Context
import androidx.core.net.toUri
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.fidluc.moneymanager.MoneyManagerApplication
import com.fidluc.moneymanager.core.utils.AppLogger
import com.fidluc.moneymanager.data.database.MoneyManagerDatabase
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.File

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

        internal fun shouldSkipBackup(enabled: Boolean, rawTreeUri: String?): Boolean =
            !enabled || rawTreeUri.isNullOrBlank()

        internal suspend fun executeSnapshotAndWrite(
            context: Context,
            database: MoneyManagerDatabase,
            cacheDir: File,
            runAttemptCount: Int,
            writeSnapshot: suspend (sourceFile: File, fileName: String) -> kotlin.Result<Unit>,
            onSuccess: suspend () -> Unit,
            snapshotDb: (Context, MoneyManagerDatabase, File) -> Unit = { ctx, db, dest ->
                DatabaseBackupEngine.snapshotDatabaseToFile(ctx, db, dest)
            }
        ): Result = try {
            withTempDatabaseSnapshot(
                context = context,
                database = database,
                prefix = "local_auto_backup_",
                cacheDir = cacheDir,
                snapshotDb = snapshotDb
            ) { tempSnapshotFile ->
                val fileName = UserFolderBackupHelper.buildAutoBackupFileName(isEncrypted = false)
                val writeResult = writeSnapshot(tempSnapshotFile, fileName)
                if (writeResult.isSuccess) {
                    onSuccess()
                    AppLogger.i(TAG, "Local folder auto-backup saved: $fileName")
                    Result.success()
                } else {
                    val err = writeResult.exceptionOrNull()
                    AppLogger.w(TAG, "Local folder auto-backup failed: ${err?.message}")
                    if (err is SecurityException || err is NonRetryableBackupException) {
                        Result.failure()
                    } else if (runAttemptCount < 3) {
                        Result.retry()
                    } else {
                        Result.failure()
                    }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: SecurityException) {
            AppLogger.e(TAG, "LocalAutoBackupWorker permanent permission error: ${e.message}", e)
            Result.failure()
        } catch (e: NonRetryableBackupException) {
            AppLogger.e(TAG, "LocalAutoBackupWorker permanent config error: ${e.message}", e)
            Result.failure()
        } catch (e: Exception) {
            AppLogger.e(TAG, "LocalAutoBackupWorker error: ${e.message}", e)
            if (runAttemptCount < 3) Result.retry() else Result.failure()
        }
    }

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val app = applicationContext as? MoneyManagerApplication
            ?: return@withContext Result.failure()

        val settings = app.appSettingsDataStore
        val enabled = settings.localAutoBackupEnabledFlow.first()
        val rawTreeUri = settings.userWorkspaceTreeUriFlow.first()

        if (shouldSkipBackup(enabled, rawTreeUri)) {
            return@withContext Result.success()
        }

        val treeUri = rawTreeUri!!.toUri()
        executeSnapshotAndWrite(
            context = applicationContext,
            database = app.database,
            cacheDir = applicationContext.cacheDir,
            runAttemptCount = runAttemptCount,
            writeSnapshot = { sourceFile, fileName ->
                UserFolderBackupHelper.writeBackupToUserFolder(
                    context = applicationContext,
                    treeUri = treeUri,
                    sourceFile = sourceFile,
                    fileName = fileName
                ).map { }
            },
            onSuccess = {
                settings.setLastLocalAutoBackupTs(System.currentTimeMillis())
            }
        )
    }
}
