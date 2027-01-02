package com.fidluc.moneymanager.core.data.portability

import android.content.Context
import com.fidluc.moneymanager.data.database.MoneyManagerDatabase
import kotlinx.coroutines.CancellationException
import java.io.File

/**
 * Shared lifecycle runner for workers that snapshot the Room database to a temporary cache file,
 * run an IO action (SAF write or Drive upload), rethrow [CancellationException], and always
 * securely wipe and delete the temporary snapshot in a `finally` block.
 */
internal suspend fun <T> withTempDatabaseSnapshot(
    prefix: String,
    cacheDir: File? = null,
    snapshotToFile: suspend (File) -> Unit,
    wipeFile: (File) -> Unit = DatabaseBackupEngine::secureWipeAndDelete,
    createTempFile: () -> File = {
        File.createTempFile(
            prefix,
            ".db",
            requireNotNull(cacheDir) { "cacheDir is required when createTempFile is not provided" }
        )
    },
    action: suspend (File) -> T
): T {
    var tempSnapshotFile: File? = null
    return try {
        val tempFile = createTempFile()
        tempSnapshotFile = tempFile
        snapshotToFile(tempFile)
        action(tempFile)
    } catch (e: CancellationException) {
        throw e
    } finally {
        tempSnapshotFile?.let(wipeFile)
    }
}

/**
 * Convenience overload that snapshots [database] with [DatabaseBackupEngine.snapshotDatabaseToFile].
 */
internal suspend fun <T> withTempDatabaseSnapshot(
    context: Context,
    database: MoneyManagerDatabase,
    prefix: String,
    cacheDir: File,
    snapshotDb: (Context, MoneyManagerDatabase, File) -> Unit = { ctx, db, dest ->
        DatabaseBackupEngine.snapshotDatabaseToFile(ctx, db, dest)
    },
    wipeFile: (File) -> Unit = DatabaseBackupEngine::secureWipeAndDelete,
    action: suspend (File) -> T
): T = withTempDatabaseSnapshot(
    prefix = prefix,
    cacheDir = cacheDir,
    snapshotToFile = { dest -> snapshotDb(context, database, dest) },
    wipeFile = wipeFile,
    action = action
)
