package com.fidluc.moneymanager.core.cloud.worker

import androidx.work.ListenableWorker
import com.fidluc.moneymanager.testutil.WorkerTestFixtures.withFileDbAndCache
import com.fidluc.moneymanager.testutil.WorkerTestFixtures.withTempDbAndCache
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
    fun executeSnapshotAndUpload_usesCacheDirDoesNotEvictLocalBackupsAndWipesTempFile() =
        withFileDbAndCache(
            cacheDirName = "drive_worker_test_cache",
            createBackupsDir = true
        ) { context, fileDb, cacheDir, backupsDir ->
            val existingBackups = (1..5).map { idx ->
                File(backupsDir, "QuickBackup_2026050${idx}_120000.db").apply {
                    writeText("slot-$idx")
                }
            }

            var capturedTempFile: File? = null
            var capturedRemoteName: String? = null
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
        }

    @Test
    fun executeSnapshotAndUpload_uploadFailure_wipesTempFileAndRetries() =
        withFileDbAndCache(cacheDirName = "drive_worker_fail_cache") { context, fileDb, cacheDir, _ ->
            var capturedTempFile: File? = null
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
        }

    @Test
    fun executeSnapshotAndUpload_missingCacheDir_returnsRetryWithoutCrash() =
        withTempDbAndCache(cacheDirPrefix = "drive_worker_missing_") { context, db, cacheDir ->
            val nonExistentCacheDir =
                File(cacheDir, "does_not_exist_for_test_${System.nanoTime()}")

            val result = GoogleDriveAutoBackupWorker.executeSnapshotAndUpload(
                context = context,
                database = db,
                cacheDir = nonExistentCacheDir,
                upload = { _, _ -> Result.success(Unit) }
            )

            assertEquals(ListenableWorker.Result.retry(), result)
        }
}
