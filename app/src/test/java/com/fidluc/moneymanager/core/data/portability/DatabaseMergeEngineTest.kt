package com.fidluc.moneymanager.core.data.portability

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.test.core.app.ApplicationProvider
import com.fidluc.moneymanager.data.database.MoneyManagerDatabase
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.EnvelopeEntity
import com.fidluc.moneymanager.data.database.entity.EnvelopeTransactionEntity
import com.fidluc.moneymanager.data.database.entity.ExportMetadataEntity
import com.fidluc.moneymanager.data.database.entity.JournalEntryEntity
import com.fidluc.moneymanager.data.database.entity.LedgerEntryEntity
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.EntryType
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

@RunWith(RobolectricTestRunner::class)
class DatabaseMergeEngineTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun isSQLiteHeaderValid_returnsFalseForNonSQLiteFile() {
        val nonSqliteFile = tempFolder.newFile("dummy.txt")
        FileOutputStream(nonSqliteFile).use { out ->
            out.write("This is plain text file, not SQLite".toByteArray())
        }

        val isValid = BackupSqliteValidator.isSQLiteHeaderValid(nonSqliteFile)
        assertFalse(isValid)
    }

    @Test
    fun isSQLiteHeaderValid_returnsFalseForShortFile() {
        val shortFile = tempFolder.newFile("short.db")
        FileOutputStream(shortFile).use { out ->
            out.write("Short".toByteArray())
        }

        val isValid = BackupSqliteValidator.isSQLiteHeaderValid(shortFile)
        assertFalse(isValid)
    }

    @Test
    fun isSQLiteHeaderValid_returnsTrueForValidHeader() {
        val sqliteHeader = "SQLite format 3\u0000".toByteArray(Charsets.US_ASCII)
        val validFile = tempFolder.newFile("valid_header.db")
        FileOutputStream(validFile).use { out ->
            out.write(sqliteHeader)
            out.write(ByteArray(120)) // Pad to > 100 bytes
        }

        val isValid = BackupSqliteValidator.isSQLiteHeaderValid(validFile)
        assertTrue(isValid)
    }

    @Test
    fun verifyDatabaseIntegrity_failsForInvalidFile() {
        val invalidFile = tempFolder.newFile("corrupt.db")
        FileOutputStream(invalidFile).use { out ->
            out.write(ByteArray(200))
        }

        val (isValid, reason) = BackupSqliteValidator.verifyDatabaseIntegrity(invalidFile)
        assertFalse(isValid)
        assertTrue(reason.isNotEmpty())
    }

    private fun buildFileDb(file: File): MoneyManagerDatabase {
        return Room.databaseBuilder(
            ApplicationProvider.getApplicationContext<Context>(),
            MoneyManagerDatabase::class.java,
            file.absolutePath
        )
            .setJournalMode(RoomDatabase.JournalMode.TRUNCATE)
            .allowMainThreadQueries()
            .build()
    }

    @Test
    fun prepareMergePreview_and_commit_sameDevice_renamesAccountAndUpdatesTransactionByUpdatedAt() =
        runBlocking {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val liveFile = tempFolder.newFile("live.db")
            val backupFile = tempFolder.newFile("backup.db")
            val liveDb = buildFileDb(liveFile)
            val backupDb = buildFileDb(backupFile)
            try {
                // Seed live DB at export_version = 1
                liveDb.exportMetadataDao().upsertMetadata(
                    ExportMetadataEntity(
                        id = 1,
                        deviceId = "device-A",
                        exportVersion = 1L,
                        exportedAt = 1000L
                    )
                )
                val bankId = liveDb.accountDao().insertAccount(
                    AccountEntity(
                        name = "HDFC Old",
                        type = AccountType.ASSET,
                        subType = AccountSubType.BANK,
                        updatedAt = 1000L
                    )
                )
                val catId = liveDb.accountDao().insertAccount(
                    AccountEntity(
                        name = "Food",
                        type = AccountType.EXPENSE,
                        subType = AccountSubType.EXPENSE_CATEGORY,
                        updatedAt = 1000L
                    )
                )
                val jId = liveDb.ledgerDao().insertJournalEntry(
                    JournalEntryEntity(
                        timestamp = 5000L,
                        description = "Lunch Old",
                        createdAt = 1000L,
                        updatedAt = 1000L
                    )
                )
                liveDb.ledgerDao().insertLedgerEntries(
                    listOf(
                        LedgerEntryEntity(
                            journalId = jId,
                            accountId = catId,
                            amount = 100.0,
                            entryType = EntryType.DEBIT
                        ),
                        LedgerEntryEntity(
                            journalId = jId,
                            accountId = bankId,
                            amount = 100.0,
                            entryType = EntryType.CREDIT
                        )
                    )
                )
                val envelopeId = liveDb.envelopeDao().insertEnvelope(
                    EnvelopeEntity(name = "Food Budget")
                )
                liveDb.ledgerDao().insertEnvelopeTransactions(
                    listOf(
                        EnvelopeTransactionEntity(
                            envelopeId = envelopeId,
                            journalEntryId = jId,
                            amount = -100.0,
                            timestamp = 5000L,
                            notes = "Old lunch allocation"
                        )
                    )
                )

                // Seed backup DB from same device at export_version = 2 with renamed account + edited tx + 1 new tx
                backupDb.exportMetadataDao().upsertMetadata(
                    ExportMetadataEntity(
                        id = 1,
                        deviceId = "device-A",
                        exportVersion = 2L,
                        exportedAt = 2000L
                    )
                )
                val bBankId = backupDb.accountDao().insertAccount(
                    AccountEntity(
                        id = bankId,
                        name = "HDFC Salary",
                        type = AccountType.ASSET,
                        subType = AccountSubType.BANK,
                        updatedAt = 2000L
                    )
                )
                val bCatId = backupDb.accountDao().insertAccount(
                    AccountEntity(
                        id = catId,
                        name = "Food",
                        type = AccountType.EXPENSE,
                        subType = AccountSubType.EXPENSE_CATEGORY,
                        updatedAt = 1000L
                    )
                )
                backupDb.ledgerDao().insertJournalEntry(
                    JournalEntryEntity(
                        id = jId,
                        timestamp = 5000L,
                        description = "Lunch Updated",
                        taxAmount = 12.0,
                        frictionalCost = 3.0,
                        createdAt = 1000L,
                        updatedAt = 2000L
                    )
                )
                backupDb.ledgerDao().insertLedgerEntries(
                    listOf(
                        LedgerEntryEntity(
                            journalId = jId,
                            accountId = bCatId,
                            amount = 250.0,
                            entryType = EntryType.DEBIT
                        ),
                        LedgerEntryEntity(
                            journalId = jId,
                            accountId = bBankId,
                            amount = 250.0,
                            entryType = EntryType.CREDIT
                        )
                    )
                )
                val bEnvelopeId = backupDb.envelopeDao().insertEnvelope(
                    EnvelopeEntity(id = envelopeId, name = "Food Budget")
                )
                backupDb.ledgerDao().insertEnvelopeTransactions(
                    listOf(
                        EnvelopeTransactionEntity(
                            envelopeId = bEnvelopeId,
                            journalEntryId = jId,
                            amount = -250.0,
                            timestamp = 5000L,
                            notes = "Updated lunch allocation"
                        )
                    )
                )
                val newJId = backupDb.ledgerDao().insertJournalEntry(
                    JournalEntryEntity(
                        timestamp = 6000L,
                        description = "Coffee",
                        createdAt = 1500L,
                        updatedAt = 1900L
                    )
                )
                backupDb.ledgerDao().insertLedgerEntries(
                    listOf(
                        LedgerEntryEntity(
                            journalId = newJId,
                            accountId = bCatId,
                            amount = 120.0,
                            entryType = EntryType.DEBIT
                        ),
                        LedgerEntryEntity(
                            journalId = newJId,
                            accountId = bBankId,
                            amount = 120.0,
                            entryType = EntryType.CREDIT
                        )
                    )
                )
                DatabaseBackupEngine.checkpointWal(backupDb)
                backupDb.close()

                val preview = FileInputStream(backupFile).use { stream ->
                    DatabaseMergeEngine.prepareMergePreview(context, liveDb, stream)
                }
                assertEquals(BackupVersionRelation.NEWER_BACKUP, preview.versionRelation)
                assertTrue(preview.isSameDevice)
                assertEquals(0, preview.newAccountsCount)
                assertEquals(1, preview.updatedAccountsCount)
                assertEquals(1, preview.newTransactionsCount)
                assertEquals(1, preview.updatedTransactionsCount)
                assertTrue(File(preview.sessionFilePath).exists())

                val result = DatabaseMergeEngine.commitPreparedMerge(liveDb, preview)
                assertTrue(result.isSuccess)
                assertEquals(1, result.updatedAccountsCount)
                assertEquals(1, result.updatedTransactionsCount)
                assertEquals(1, result.importedTransactionsCount)
                assertFalse(File(preview.sessionFilePath).exists())

                val allAccounts = liveDb.accountDao().getAllAccounts()
                assertEquals(2, allAccounts.size) // Renamed in place, no duplicate created
                assertTrue(allAccounts.any { it.id == bankId && it.name == "HDFC Salary" })

                val allTx = liveDb.ledgerDao().getTransactionsForDateRangeSync(0L, 10000L)
                assertEquals(2, allTx.size)
                val updatedLunch = allTx.first { it.journal.id == jId }
                assertEquals("Lunch Updated", updatedLunch.journal.description)
                assertEquals(2000L, updatedLunch.journal.updatedAt)
                assertEquals(12.0, updatedLunch.journal.taxAmount, 0.001)
                assertEquals(3.0, updatedLunch.journal.frictionalCost, 0.001)
                assertEquals(2, updatedLunch.legs.size)
                assertTrue(
                    "Updated journal must replace stale debit/credit legs with 250.0",
                    updatedLunch.legs.all { it.amount == 250.0 }
                )
                val updatedEnvelopeTx = liveDb.ledgerDao().getEnvelopeTransactionsByJournalId(jId)
                assertEquals(1, updatedEnvelopeTx.size)
                assertEquals(-250.0, updatedEnvelopeTx.first().amount, 0.001)
                assertEquals("Updated lunch allocation", updatedEnvelopeTx.first().notes)

                val importedCoffee = allTx.first { it.journal.description == "Coffee" }
                assertEquals(1500L, importedCoffee.journal.createdAt)
                assertEquals(1900L, importedCoffee.journal.updatedAt)
            } finally {
                liveDb.close()
            }
        }

    @Test
    fun prepareMergePreview_olderBackup_and_cancel_wipesTempFile() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val liveFile = tempFolder.newFile("live_older.db")
        val backupFile = tempFolder.newFile("backup_older.db")
        val liveDb = buildFileDb(liveFile)
        val backupDb = buildFileDb(backupFile)
        try {
            liveDb.exportMetadataDao().upsertMetadata(
                ExportMetadataEntity(
                    id = 1,
                    deviceId = "device-A",
                    exportVersion = 5L,
                    exportedAt = 5000L
                )
            )
            backupDb.exportMetadataDao().upsertMetadata(
                ExportMetadataEntity(
                    id = 1,
                    deviceId = "device-A",
                    exportVersion = 2L,
                    exportedAt = 2000L
                )
            )
            DatabaseBackupEngine.checkpointWal(backupDb)
            backupDb.close()

            val preview = FileInputStream(backupFile).use { stream ->
                DatabaseMergeEngine.prepareMergePreview(context, liveDb, stream)
            }
            assertEquals(BackupVersionRelation.OLDER_BACKUP, preview.versionRelation)
            assertTrue(File(preview.sessionFilePath).exists())

            DatabaseMergeEngine.cancelPreparedMerge(preview)
            assertFalse(File(preview.sessionFilePath).exists())
        } finally {
            liveDb.close()
        }
    }

    @Test
    fun verifyDatabaseIntegrity_passesForValidRoomDatabase() {
        val validFile = tempFolder.newFile("valid_room.db")
        val db = buildFileDb(validFile)
        db.openHelper.writableDatabase
        db.close()

        val (isValid, reason) = BackupSqliteValidator.verifyDatabaseIntegrity(validFile)
        assertTrue("Expected valid Room schema to pass, but got: $reason", isValid)
        assertEquals("OK", reason)
    }

    @Test
    fun verifyDatabaseIntegrity_failsWhenRequiredTablesMissing() {
        val partialFile = tempFolder.newFile("partial_tables.db")
        SQLiteDatabase.openOrCreateDatabase(partialFile, null).use { sqlite ->
            sqlite.execSQL("CREATE TABLE accounts (id INTEGER PRIMARY KEY, name TEXT);")
        }

        val (isValid, reason) = BackupSqliteValidator.verifyDatabaseIntegrity(partialFile)
        assertFalse(isValid)
        assertTrue(
            "Expected missing tables error, got: $reason",
            reason.contains("Missing required Room tables")
        )
    }

    @Test
    fun verifyDatabaseIntegrity_failsWhenRequiredColumnsMissing() {
        val validFile = tempFolder.newFile("missing_col.db")
        val db = buildFileDb(validFile)
        db.openHelper.writableDatabase
        db.close()

        // Replace `merchant_rules` with a malformed version missing `normalized_pattern`
        SQLiteDatabase.openDatabase(validFile.absolutePath, null, SQLiteDatabase.OPEN_READWRITE)
            .use { sqlite ->
                sqlite.execSQL("DROP TABLE merchant_rules;")
                sqlite.execSQL("CREATE TABLE merchant_rules (id INTEGER PRIMARY KEY, category_id INTEGER);")
            }

        val (isValid, reason) = BackupSqliteValidator.verifyDatabaseIntegrity(validFile)
        assertFalse(isValid)
        assertTrue(
            "Expected missing columns error for merchant_rules, got: $reason",
            reason.contains("merchant_rules") && reason.contains("normalized_pattern")
        )
    }

    @Test
    fun verifyDatabaseIntegrity_onlyExportMetadataIsOptionalForArchives() {
        val archiveFile = tempFolder.newFile("archive_schema.db")
        val db = buildFileDb(archiveFile)
        try {
            db.openHelper.writableDatabase
        } finally {
            db.close()
        }
        SQLiteDatabase.openDatabase(archiveFile.absolutePath, null, SQLiteDatabase.OPEN_READWRITE)
            .use { it.execSQL("DROP TABLE export_metadata") }

        val (validBackup, backupReason) = BackupSqliteValidator.verifyDatabaseIntegrity(archiveFile)
        assertFalse(validBackup)
        assertTrue(backupReason.contains("export_metadata"))

        val (validArchive, archiveReason) = BackupSqliteValidator.verifyDatabaseIntegrity(
            archiveFile,
            requireExportMetadata = false
        )
        assertTrue(archiveReason, validArchive)

        SQLiteDatabase.openDatabase(archiveFile.absolutePath, null, SQLiteDatabase.OPEN_READWRITE)
            .use { it.execSQL("DROP TABLE merchant_rules") }

        val (validIncompleteArchive, incompleteReason) =
            BackupSqliteValidator.verifyDatabaseIntegrity(archiveFile, requireExportMetadata = false)
        assertFalse(validIncompleteArchive)
        assertTrue(incompleteReason.contains("merchant_rules"))
    }
}
