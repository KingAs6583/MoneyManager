package com.fidluc.moneymanager.core.cloud

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import kotlin.time.Duration.Companion.milliseconds

@RunWith(RobolectricTestRunner::class)
class GoogleDriveBackupManagerTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun disconnectedDriveService_failsClosedWithoutFakeUploadsOrPlaceholderDownloads() =
        runBlocking {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val manager = GoogleDriveBackupManager(context)

            // Even if UI account metadata is set without an active Drive service token
            manager.connectAccount("user@example.com")
            manager.refreshCloudBackups()
            assertTrue(
                "Disconnected Drive service must not fabricate sample cloud backups",
                manager.cloudBackups.value.isEmpty()
            )

            val localBackup = tempFolder.newFile("test_backup.enc").apply {
                writeBytes(byteArrayOf(1, 2, 3, 4))
            }
            val uploadResult = manager.uploadBackup(localBackup, isEncrypted = true)
            assertTrue(
                "Upload must fail when Drive service is disconnected",
                uploadResult.isFailure
            )
            assertTrue(manager.cloudBackups.value.isEmpty())
            assertNull(manager.lastSyncedTimestamp.value)

            val downloadTarget = File(tempFolder.root, "downloaded_backup.enc")
            val downloadResult = manager.downloadBackup("drive_sample_01", downloadTarget)
            assertTrue(
                "Download must fail when Drive service is disconnected",
                downloadResult.isFailure
            )
            assertFalse(
                "Disconnected download must not write placeholder bytes to destinationFile",
                downloadTarget.exists()
            )

            val syncResult = manager.syncCloudBackups()
            assertTrue("Sync must fail when Drive service is disconnected", syncResult.isFailure)

            val deleteResult = manager.deleteBackup("drive_sample_01")
            assertTrue(
                "Delete must fail when Drive service is disconnected",
                deleteResult.isFailure
            )
            assertEquals(0, manager.cloudBackups.value.size)
        }

    @Test
    fun syncCoordinator_blankPassword_cleansTempFileOnFailure() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = com.fidluc.moneymanager.data.database.MoneyManagerDatabase.getInstance(context)
        val liveDbFile =
            context.getDatabasePath(com.fidluc.moneymanager.data.database.MoneyManagerDatabase.DATABASE_NAME)
        liveDbFile.parentFile?.mkdirs()
        if (!liveDbFile.exists()) {
            db.openHelper.writableDatabase
        }
        val repo = com.fidluc.moneymanager.data.repository.DataPortabilityRepository(db)
        val manager = GoogleDriveBackupManager(context)
        val coordinator = GoogleDriveSyncCoordinator(context, manager, repo)

        var errorMsg: String? = null
        val job = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Unconfined)
        coordinator.backupToCloud(
            scope = job,
            password = "   ",
            onProgressUpdate = {},
            onSuccess = {},
            onError = { errorMsg = it }
        )

        // Wait briefly for IO dispatch
        var attempts = 0
        while (errorMsg == null && attempts < 40) {
            kotlinx.coroutines.delay(50.milliseconds)
            attempts++
        }

        assertTrue("Expected failure when Drive is disconnected", errorMsg != null)
        val leftoverTempFiles = context.cacheDir.listFiles()
            ?.filter { it.name.startsWith("mmbackup_") }
            .orEmpty()
        assertTrue(
            "Temporary backup file must be wiped and deleted even on upload failure",
            leftoverTempFiles.isEmpty()
        )
    }
}
