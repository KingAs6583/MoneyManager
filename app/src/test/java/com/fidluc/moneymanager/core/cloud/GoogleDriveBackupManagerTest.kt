package com.fidluc.moneymanager.core.cloud

import android.content.Context
import android.content.ContextWrapper
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.fidluc.moneymanager.core.data.portability.BackupProgressUiState
import com.fidluc.moneymanager.data.database.MoneyManagerDatabase
import com.fidluc.moneymanager.data.repository.DataPortabilityRepository
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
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
    fun syncCoordinator_blankPassword_stagesPlainBackupAndCleansUpAfterUploadFailure() =
        runBlocking {
            val fixtureContext = isolatedContext()
            val databaseFile = fixtureContext.getDatabasePath(MoneyManagerDatabase.DATABASE_NAME)
            // The exporter reads this file; Room uses an independent in-memory database for metadata.
            databaseFile.writeBytes("SQLite format 3\u0000".toByteArray())
            var stagedFiles = emptyList<String>()

            val error = runDisconnectedBackup(fixtureContext, password = "   ") { progress ->
                if (progress.progress == 0.6f) {
                    stagedFiles = fixtureContext.cacheDir.list().orEmpty().toList()
                    assertEquals("Uploading database to Google Drive...", progress.currentStep)
                }
            }

            assertEquals("Cloud backup upload failed: Google Drive service not connected", error)
            assertEquals(1, stagedFiles.size)
            assertTrue(
                "Unexpected plain backup filename: ${stagedFiles.single()}",
                stagedFiles.single().matches(Regex("mmbackup_[0-9]{8}_[0-9]{4}\\.db"))
            )
            assertTrue(fixtureContext.cacheDir.list().orEmpty().isEmpty())
        }

    @Test
    fun syncCoordinator_removesStagedFileIfExportFailsBeforeUpload() = runBlocking {
        val fixtureContext = isolatedContext()
        var stagedFileSeen = false

        val error = runDisconnectedBackup(fixtureContext, password = null) { progress ->
            if (progress.currentStep == "Cloud: Stamping export version & flushing WAL...") {
                stagedFileSeen = fixtureContext.cacheDir.list().orEmpty().isNotEmpty()
            }
        }

        assertTrue(
            "Expected a staged file before the missing database was detected",
            stagedFileSeen
        )
        assertEquals("Cloud backup failed: Live database file does not exist", error)
        assertTrue(fixtureContext.cacheDir.list().orEmpty().isEmpty())
    }

    private fun isolatedContext(): Context {
        val application = ApplicationProvider.getApplicationContext<Context>()
        val cache = tempFolder.newFolder("cache")
        return object : ContextWrapper(application) {
            override fun getCacheDir(): File = cache
            override fun getDatabasePath(name: String): File = File(tempFolder.root, name)
        }
    }

    private suspend fun runDisconnectedBackup(
        context: Context,
        password: String?,
        onProgress: (BackupProgressUiState) -> Unit
    ): String {
        val db = Room.inMemoryDatabaseBuilder(
            context.applicationContext,
            MoneyManagerDatabase::class.java
        ).build()
        return try {
            withTimeout(5_000) {
                coroutineScope {
                    val result = CompletableDeferred<String>()
                    GoogleDriveSyncCoordinator(
                        context,
                        GoogleDriveBackupManager(context),
                        DataPortabilityRepository(db)
                    ).backupToCloud(
                        scope = this,
                        password = password,
                        onProgressUpdate = onProgress,
                        onSuccess = { result.completeExceptionally(AssertionError(it)) },
                        onError = { result.complete(it) }
                    )
                    result.await()
                }
            }
        } finally {
            db.close()
        }
    }
}
