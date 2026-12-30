package com.fidluc.moneymanager.feature.qalab.workers

import androidx.work.ListenableWorker
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.IOException

class QaDriveBackupTestWorkerTest {

    @Test
    fun executeDriveSnapshotUpload_createTempFileThrows_returnsFailureWithoutThrowing() = runTest {
        var wipeCalled = false
        val result = QaDriveBackupTestWorker.executeDriveSnapshotUpload(
            startedNs = 1_000L,
            createTempFile = { throw IOException("No space left on device") },
            snapshotToFile = { error("Should not snapshot when temp file creation fails") },
            upload = { _, _ -> Result.success(Unit) },
            wipeFile = { wipeCalled = true }
        )

        assertTrue(result is ListenableWorker.Result.Failure)
        val msg = result.outputData.getString(QaWorkerTestContract.KEY_STATUS_MESSAGE).orEmpty()
        assertTrue("Expected failure message with disk error, got: $msg", msg.contains("No space"))
        assertFalse("wipeFile must not be called when temp file was never created", wipeCalled)
    }

    @Test
    fun executeDriveSnapshotUpload_successAndFailure_alwaysWipeTempFile() = runTest {
        val tempSuccess = File.createTempFile("qa_test_ok_", ".db")
        var wipedOnSuccess: File? = null
        val okResult = QaDriveBackupTestWorker.executeDriveSnapshotUpload(
            startedNs = 1_000L,
            createTempFile = { tempSuccess },
            snapshotToFile = {},
            upload = { _, _ -> Result.success("uploaded") },
            wipeFile = {
                wipedOnSuccess = it
                it.delete()
            }
        )
        assertTrue(okResult is ListenableWorker.Result.Success)
        assertEquals(tempSuccess, wipedOnSuccess)
        assertFalse(tempSuccess.exists())

        val tempFail = File.createTempFile("qa_test_fail_", ".db")
        var wipedOnFail: File? = null
        val failResult = QaDriveBackupTestWorker.executeDriveSnapshotUpload(
            startedNs = 1_000L,
            createTempFile = { tempFail },
            snapshotToFile = {},
            upload = { _, _ -> Result.failure<Unit>(IOException("Upload failed")) },
            wipeFile = {
                wipedOnFail = it
                it.delete()
            }
        )
        assertTrue(failResult is ListenableWorker.Result.Failure)
        assertEquals(tempFail, wipedOnFail)
        assertFalse(tempFail.exists())
    }

    @Test
    fun executeDriveSnapshotUpload_cancellation_isRethrownAndStillWipesTempFile() = runTest {
        val tempFile = File.createTempFile("qa_test_cancel_", ".db")
        var wiped = false
        var threwCancellation = false

        try {
            QaDriveBackupTestWorker.executeDriveSnapshotUpload(
                startedNs = 1_000L,
                createTempFile = { tempFile },
                snapshotToFile = {},
                upload = { _, _ -> throw CancellationException("cancelled") },
                wipeFile = {
                    wiped = true
                    it.delete()
                }
            )
        } catch (_: CancellationException) {
            threwCancellation = true
        }

        assertTrue("CancellationException must be rethrown", threwCancellation)
        assertTrue("Temp file must be wiped even on cancellation", wiped)
        assertFalse(tempFile.exists())
    }
}
