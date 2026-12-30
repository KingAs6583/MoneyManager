package com.fidluc.moneymanager.core.data.portability

import androidx.work.ListenableWorker
import com.fidluc.moneymanager.testutil.WorkerTestFixtures.withTempDbAndCache
import kotlinx.coroutines.CancellationException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

@RunWith(RobolectricTestRunner::class)
class LocalAutoBackupWorkerTest {

    @Test
    fun shouldSkipBackup_disabledOrBlankUri_returnsTrue() {
        assertTrue(
            LocalAutoBackupWorker.shouldSkipBackup(
                enabled = false,
                rawTreeUri = "content://tree"
            )
        )
        assertTrue(LocalAutoBackupWorker.shouldSkipBackup(enabled = true, rawTreeUri = null))
        assertTrue(LocalAutoBackupWorker.shouldSkipBackup(enabled = true, rawTreeUri = "   "))
        assertFalse(
            LocalAutoBackupWorker.shouldSkipBackup(
                enabled = true,
                rawTreeUri = "content://tree"
            )
        )
    }

    @Test
    fun executeSnapshotAndWrite_success_marksTimestampAndWipesTempFile() =
        withTempDbAndCache { context, db, cacheDir ->
            var capturedTemp: File? = null
            var successCalled = false

            val result = LocalAutoBackupWorker.executeSnapshotAndWrite(
                context = context,
                database = db,
                cacheDir = cacheDir,
                runAttemptCount = 0,
                snapshotDb = { _, _, dest -> dest.writeText("sqlite-bytes") },
                writeSnapshot = { file, _ ->
                    capturedTemp = file
                    Result.success(Unit)
                },
                onSuccess = { successCalled = true }
            )

            assertEquals(ListenableWorker.Result.success(), result)
            assertTrue(successCalled)
            assertTrue(capturedTemp != null)
            assertFalse("Temp snapshot must be wiped", capturedTemp!!.exists())
        }

    @Test
    fun executeSnapshotAndWrite_cancellation_rethrowsAndWipesTempFile() =
        withTempDbAndCache { context, db, cacheDir ->
            var capturedTemp: File? = null
            var threw = false

            try {
                LocalAutoBackupWorker.executeSnapshotAndWrite(
                    context = context,
                    database = db,
                    cacheDir = cacheDir,
                    runAttemptCount = 0,
                    snapshotDb = { _, _, dest -> dest.writeText("sqlite-bytes") },
                    writeSnapshot = { file, _ ->
                        capturedTemp = file
                        throw CancellationException("worker cancelled")
                    },
                    onSuccess = {}
                )
            } catch (_: CancellationException) {
                threw = true
            }

            assertTrue("CancellationException must propagate", threw)
            assertTrue(capturedTemp != null)
            assertFalse("Temp snapshot must be wiped on cancellation", capturedTemp!!.exists())
        }

    @Test
    fun executeSnapshotAndWrite_securityFailure_returnsFailureAndWipesTempFile() =
        withTempDbAndCache { context, db, cacheDir ->
            var capturedTemp: File? = null

            val result = LocalAutoBackupWorker.executeSnapshotAndWrite(
                context = context,
                database = db,
                cacheDir = cacheDir,
                runAttemptCount = 0,
                snapshotDb = { _, _, dest -> dest.writeText("sqlite-bytes") },
                writeSnapshot = { file, _ ->
                    capturedTemp = file
                    Result.failure(SecurityException("revoked SAF"))
                },
                onSuccess = {}
            )

            assertEquals(ListenableWorker.Result.failure(), result)
            assertFalse("Temp snapshot must be wiped", capturedTemp!!.exists())
        }

    @Test
    fun executeSnapshotAndWrite_nonRetryableFailure_returnsFailureAndWipesTempFile() =
        withTempDbAndCache { context, db, cacheDir ->
            var capturedTemp: File? = null

            val result = LocalAutoBackupWorker.executeSnapshotAndWrite(
                context = context,
                database = db,
                cacheDir = cacheDir,
                runAttemptCount = 0,
                snapshotDb = { _, _, dest -> dest.writeText("sqlite-bytes") },
                writeSnapshot = { file, _ ->
                    capturedTemp = file
                    Result.failure(NonRetryableBackupException("folder missing"))
                },
                onSuccess = {}
            )

            assertEquals(ListenableWorker.Result.failure(), result)
            assertFalse("Temp snapshot must be wiped", capturedTemp!!.exists())
        }

    @Test
    fun executeSnapshotAndWrite_transientFailure_retriesBelowLimitThenFails() =
        withTempDbAndCache { context, db, cacheDir ->
            val retryResult = LocalAutoBackupWorker.executeSnapshotAndWrite(
                context = context,
                database = db,
                cacheDir = cacheDir,
                runAttemptCount = 2,
                snapshotDb = { _, _, dest -> dest.writeText("sqlite-bytes") },
                writeSnapshot = { _, _ -> Result.failure(IllegalStateException("io error")) },
                onSuccess = {}
            )
            assertEquals(ListenableWorker.Result.retry(), retryResult)

            val failResult = LocalAutoBackupWorker.executeSnapshotAndWrite(
                context = context,
                database = db,
                cacheDir = cacheDir,
                runAttemptCount = 3,
                snapshotDb = { _, _, dest -> dest.writeText("sqlite-bytes") },
                writeSnapshot = { _, _ -> Result.failure(IllegalStateException("io error")) },
                onSuccess = {}
            )
            assertEquals(ListenableWorker.Result.failure(), failResult)
        }

    @Test
    fun executeSnapshotAndWrite_missingCacheDir_returnsRetryWithoutCrash() =
        withTempDbAndCache { context, db, cacheDir ->
            val missingDir = File(cacheDir, "does_not_exist")

            val result = LocalAutoBackupWorker.executeSnapshotAndWrite(
                context = context,
                database = db,
                cacheDir = missingDir,
                runAttemptCount = 0,
                snapshotDb = { _, _, _ -> },
                writeSnapshot = { _, _ -> Result.success(Unit) },
                onSuccess = {}
            )

            assertEquals(ListenableWorker.Result.retry(), result)
        }
}
