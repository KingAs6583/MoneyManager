package com.fidluc.moneymanager.testutil

import android.content.Context
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.test.core.app.ApplicationProvider
import com.fidluc.moneymanager.data.database.MoneyManagerDatabase
import kotlinx.coroutines.test.runTest
import java.io.File

/**
 * Shared Robolectric fixtures for WorkManager backup worker tests.
 */
internal object WorkerTestFixtures {

    fun withTempDbAndCache(
        cacheDirPrefix: String = "worker_test_",
        block: suspend (Context, MoneyManagerDatabase, File) -> Unit
    ) = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, MoneyManagerDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val cacheDir = File(context.cacheDir, "${cacheDirPrefix}${System.nanoTime()}").apply {
            deleteRecursively()
            mkdirs()
        }
        try {
            block(context, db, cacheDir)
        } finally {
            db.close()
            cacheDir.deleteRecursively()
        }
    }

    fun buildFileDatabase(
        context: Context = ApplicationProvider.getApplicationContext(),
        nameOrPath: String,
        journalMode: RoomDatabase.JournalMode = RoomDatabase.JournalMode.TRUNCATE,
        allowMainThreadQueries: Boolean = true
    ): MoneyManagerDatabase = Room.databaseBuilder(
        context,
        MoneyManagerDatabase::class.java,
        nameOrPath
    )
        .setJournalMode(journalMode)
        .apply { if (allowMainThreadQueries) allowMainThreadQueries() }
        .build()

    fun deleteDatabaseFiles(dbFile: File) {
        dbFile.delete()
        File("${dbFile.absolutePath}-wal").delete()
        File("${dbFile.absolutePath}-shm").delete()
        File("${dbFile.absolutePath}-journal").delete()
    }

    fun withFileDbAndCache(
        cacheDirName: String = "worker_file_test_cache_${System.nanoTime()}",
        createBackupsDir: Boolean = false,
        block: suspend (Context, MoneyManagerDatabase, File, File) -> Unit
    ) = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbFile = context.getDatabasePath(MoneyManagerDatabase.DATABASE_NAME).apply {
            parentFile?.mkdirs()
        }
        val fileDb = buildFileDatabase(
            context = context,
            nameOrPath = MoneyManagerDatabase.DATABASE_NAME
        )
        val cacheDir = File(context.cacheDir, cacheDirName).apply {
            deleteRecursively()
            mkdirs()
        }
        val backupsDir = File(context.filesDir, "backups").apply {
            if (createBackupsDir) {
                deleteRecursively()
                mkdirs()
            }
        }
        try {
            fileDb.openHelper.writableDatabase
            block(context, fileDb, cacheDir, backupsDir)
        } finally {
            fileDb.close()
            deleteDatabaseFiles(dbFile)
            cacheDir.deleteRecursively()
            if (createBackupsDir) {
                backupsDir.deleteRecursively()
            }
        }
    }
}
