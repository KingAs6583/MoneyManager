package com.fidluc.moneymanager.core.cloud.worker

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.work.ListenableWorker
import com.fidluc.moneymanager.data.database.MoneyManagerDatabase
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

@RunWith(RobolectricTestRunner::class)
class GoogleDriveAutoBackupWorkerTest {

    @Test
    fun executeSnapshotAndUpload_usesCacheDirDoesNotEvictLocalBackupsAndWipesTempFile() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbFile = context.getDatabasePath(MoneyManagerDatabase.DATABASE_NAME).apply {
            parentFile?.mkdirs()
        }
        val fileDb = Room.databaseBuilder(
            context,
            MoneyManagerDatabase::class.java,
            MoneyManagerDatabase.DATABASE_NAME
        )
            .allowMainThreadQueries()
            .build()
        val cacheDir = File(context.cacheDir, "drive_worker_test_cache").apply {
            deleteRecursively()
            mkdirs()
        }
        val backupsDir = File(context.filesDir, "backups").apply {
            deleteRecursively()
            mkdirs()
        }
        val existingBackups = (1..5).map { idx ->
            File(backupsDir, "QuickBackup_2026050${idx}_120000.db").apply {
                writeText("slot-$idx")
            }
        }

        var capturedTempFile: File? = null
        var capturedRemoteName: String? = null
        try {
            // Ensure schema is materialized on disk before snapshotting
            fileDb.openHelper.writableDatabase

            val result = GoogleDriveAutoBackupWorker.executeSnapshotAndUpload(
                context = context,
                database = fileDb,
                cacheDir = cacheDir,
                upload = { file, remoteFileName ->
                    capturedTempFile = file
                    capturedRemoteName = remoteFileName
                    Result.success(Unit)
                }
            )

            assertEquals(ListenableWorker.Result.success(), result)
            assertTrue(capturedTempFile != null)
            assertEquals(cacheDir.canonicalPath, capturedTempFile?.parentFile?.canonicalPath)
            assertFalse(
                "Temp snapshot must be wiped/deleted in finally",
                capturedTempFile?.exists() == true
            )
            assertTrue(
                "Remote filename must match mmbackup_yyyyMMdd_HHmm.db",
                Regex("""^mmbackup_\d{8}_\d{4}\.db$""").matches(capturedRemoteName.orEmpty())
            )
            existingBackups.forEach { file ->
                assertTrue("Local 5-slot backup ${file.name} must remain untouched", file.exists())
            }
        } finally {
            fileDb.close()
            dbFile.delete()
            File("${dbFile.absolutePath}-wal").delete()
            File("${dbFile.absolutePath}-shm").delete()
            cacheDir.deleteRecursively()
            backupsDir.deleteRecursively()
        }
    }

    @Test
    fun executeSnapshotAndUpload_uploadFailure_wipesTempFileAndRetries() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbFile = context.getDatabasePath(MoneyManagerDatabase.DATABASE_NAME).apply {
            parentFile?.mkdirs()
        }
        val fileDb = Room.databaseBuilder(
            context,
            MoneyManagerDatabase::class.java,
            MoneyManagerDatabase.DATABASE_NAME
        )
            .allowMainThreadQueries()
            .build()
        val cacheDir = File(context.cacheDir, "drive_worker_fail_cache").apply {
            deleteRecursively()
            mkdirs()
        }
        var capturedTempFile: File? = null
        try {
            fileDb.openHelper.writableDatabase

            val result = GoogleDriveAutoBackupWorker.executeSnapshotAndUpload(
                context = context,
                database = fileDb,
                cacheDir = cacheDir,
                upload = { file, _ ->
                    capturedTempFile = file
                    Result.failure<Unit>(IllegalStateException("Network unavailable"))
                }
            )

            assertEquals(ListenableWorker.Result.retry(), result)
            assertFalse(
                "Temp snapshot must be wiped/deleted even when upload fails",
                capturedTempFile?.exists() == true
            )
        } finally {
            fileDb.close()
            dbFile.delete()
            File("${dbFile.absolutePath}-wal").delete()
            File("${dbFile.absolutePath}-shm").delete()
            cacheDir.deleteRecursively()
        }
    }

    @Test
    fun executeSnapshotAndUpload_missingCacheDir_returnsRetryWithoutCrash() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val fileDb = Room.inMemoryDatabaseBuilder(
            context,
            MoneyManagerDatabase::class.java
        )
            .allowMainThreadQueries()
            .build()
        val nonExistentCacheDir =
            File(context.cacheDir, "does_not_exist_for_test_${System.nanoTime()}")

        try {
            val result = GoogleDriveAutoBackupWorker.executeSnapshotAndUpload(
                context = context,
                database = fileDb,
                cacheDir = nonExistentCacheDir,
                upload = { _, _ -> Result.success(Unit) }
            )

            assertEquals(ListenableWorker.Result.retry(), result)
        } finally {
            fileDb.close()
        }
    }
}
