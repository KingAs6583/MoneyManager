package com.fidluc.moneymanager.core.data.portability

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.test.core.app.ApplicationProvider
import com.fidluc.moneymanager.data.database.MoneyManagerDatabase
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.AssetHoldingEntity
import com.fidluc.moneymanager.data.database.entity.EnvelopeEntity
import com.fidluc.moneymanager.data.database.entity.EnvelopeTransactionEntity
import com.fidluc.moneymanager.data.database.entity.ExportMetadataEntity
import com.fidluc.moneymanager.data.database.entity.JournalEntryEntity
import com.fidluc.moneymanager.data.database.entity.LedgerEntryEntity
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.AssetCategory
import com.fidluc.moneymanager.data.database.model.DepreciationMethod
import com.fidluc.moneymanager.data.database.model.EntryType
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
                            amount = 250.0,
                            entryType = EntryType.DEBIT
                        ),
                        LedgerEntryEntity(
                            journalId = jId,
                            accountId = bankId,
                            amount = 250.0,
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
                        createdAt = 2000L,
                        updatedAt = 2000L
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
                assertEquals(2000L, importedCoffee.journal.updatedAt)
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
    fun commitMerge_sameDevice_skipsModifiedJournalWithUnresolvedEnvelopeReference() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val liveFile = tempFolder.newFile("live_unresolved_env.db")
        val backupFile = tempFolder.newFile("unresolved_env_merge.db")
        val liveDb = buildFileDb(liveFile)
        val backupDb = buildFileDb(backupFile)
        try {
            val bankId = liveDb.accountDao().insertAccount(
                AccountEntity(
                    name = "HDFC Bank",
                    type = AccountType.ASSET,
                    subType = AccountSubType.BANK
                )
            )
            val catId = liveDb.accountDao().insertAccount(
                AccountEntity(
                    name = "Food",
                    type = AccountType.EXPENSE,
                    subType = AccountSubType.EXPENSE_CATEGORY
                )
            )
            val liveEnvId = liveDb.envelopeDao().insertEnvelope(
                EnvelopeEntity(name = "Food Budget")
            )
            val jId = liveDb.ledgerDao().insertJournalEntry(
                JournalEntryEntity(
                    timestamp = 5000L,
                    description = "Lunch",
                    createdAt = 1000L,
                    updatedAt = 1000L
                )
            )
            liveDb.ledgerDao().insertLedgerEntries(
                listOf(
                    LedgerEntryEntity(
                        journalId = jId,
                        accountId = catId,
                        envelopeId = liveEnvId,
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
            liveDb.ledgerDao().insertEnvelopeTransactions(
                listOf(
                    EnvelopeTransactionEntity(
                        envelopeId = liveEnvId,
                        journalEntryId = jId,
                        amount = -100.0,
                        timestamp = 5000L,
                        notes = "Original"
                    )
                )
            )
            liveDb.exportMetadataDao().upsertMetadata(
                ExportMetadataEntity(
                    id = 1,
                    deviceId = "device-A",
                    exportVersion = 1L,
                    exportedAt = 1000L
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
            val bBankId = backupDb.accountDao().insertAccount(
                AccountEntity(
                    id = bankId,
                    name = "HDFC Bank",
                    type = AccountType.ASSET,
                    subType = AccountSubType.BANK
                )
            )
            val bCatId = backupDb.accountDao().insertAccount(
                AccountEntity(
                    id = catId,
                    name = "Food",
                    type = AccountType.EXPENSE,
                    subType = AccountSubType.EXPENSE_CATEGORY
                )
            )
            val missingEnvId = backupDb.envelopeDao().insertEnvelope(
                EnvelopeEntity(id = liveEnvId + 99L, name = "Deleted Envelope")
            )
            backupDb.ledgerDao().insertJournalEntry(
                JournalEntryEntity(
                    id = jId,
                    timestamp = 5000L,
                    description = "Lunch Updated",
                    createdAt = 1000L,
                    updatedAt = 2000L
                )
            )
            backupDb.ledgerDao().insertLedgerEntries(
                listOf(
                    LedgerEntryEntity(
                        journalId = jId,
                        accountId = bCatId,
                        envelopeId = missingEnvId,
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
            backupDb.ledgerDao().insertEnvelopeTransactions(
                listOf(
                    EnvelopeTransactionEntity(
                        envelopeId = missingEnvId,
                        journalEntryId = jId,
                        amount = -250.0,
                        timestamp = 5000L,
                        notes = "Missing env"
                    )
                )
            )
            DatabaseBackupEngine.checkpointWal(backupDb)
            backupDb.close()

            val preview = FileInputStream(backupFile).use { stream ->
                DatabaseMergeEngine.prepareMergePreview(context, liveDb, stream)
            }
            val result = DatabaseMergeEngine.commitPreparedMerge(liveDb, preview)
            assertTrue(result.isSuccess)
            assertEquals(0, result.updatedTransactionsCount)

            val allTx = liveDb.ledgerDao().getTransactionsForDateRangeSync(0L, 10000L)
            val liveJournal = allTx.first { it.journal.id == jId }
            assertEquals("Lunch", liveJournal.journal.description)
            assertEquals(1000L, liveJournal.journal.updatedAt)
            assertEquals(100.0, liveJournal.legs.first().amount, 0.01)

            val liveEnvTxs = liveDb.ledgerDao().getEnvelopeTransactionsByJournalId(jId)
            assertEquals(1, liveEnvTxs.size)
            assertEquals(-100.0, liveEnvTxs.first().amount, 0.01)
            assertEquals("Original", liveEnvTxs.first().notes)
        } finally {
            liveDb.close()
        }
    }

    @Test
    fun commitMerge_sameDevice_importsMissingJournalEnvelopeTransactions() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val liveFile = tempFolder.newFile("live_missing_journal_env.db")
        val backupFile = tempFolder.newFile("missing_journal_env.db")
        val liveDb = buildFileDb(liveFile)
        val backupDb = buildFileDb(backupFile)
        try {
            val bankId = liveDb.accountDao().insertAccount(
                AccountEntity(
                    name = "HDFC Bank",
                    type = AccountType.ASSET,
                    subType = AccountSubType.BANK
                )
            )
            val catId = liveDb.accountDao().insertAccount(
                AccountEntity(
                    name = "Food",
                    type = AccountType.EXPENSE,
                    subType = AccountSubType.EXPENSE_CATEGORY
                )
            )
            val envId = liveDb.envelopeDao().insertEnvelope(
                EnvelopeEntity(name = "Food Budget")
            )
            liveDb.exportMetadataDao().upsertMetadata(
                ExportMetadataEntity(
                    id = 1,
                    deviceId = "device-A",
                    exportVersion = 1L,
                    exportedAt = 1000L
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
            val bBankId = backupDb.accountDao().insertAccount(
                AccountEntity(
                    id = bankId,
                    name = "HDFC Bank",
                    type = AccountType.ASSET,
                    subType = AccountSubType.BANK
                )
            )
            val bCatId = backupDb.accountDao().insertAccount(
                AccountEntity(
                    id = catId,
                    name = "Food",
                    type = AccountType.EXPENSE,
                    subType = AccountSubType.EXPENSE_CATEGORY
                )
            )
            val bEnvId = backupDb.envelopeDao().insertEnvelope(
                EnvelopeEntity(id = envId, name = "Food Budget")
            )
            val backupJId = backupDb.ledgerDao().insertJournalEntry(
                JournalEntryEntity(
                    id = 42L,
                    timestamp = 6000L,
                    description = "Dinner",
                    createdAt = 2000L,
                    updatedAt = 2000L
                )
            )
            backupDb.ledgerDao().insertLedgerEntries(
                listOf(
                    LedgerEntryEntity(
                        journalId = backupJId,
                        accountId = bCatId,
                        envelopeId = bEnvId,
                        amount = 300.0,
                        entryType = EntryType.DEBIT
                    ),
                    LedgerEntryEntity(
                        journalId = backupJId,
                        accountId = bBankId,
                        amount = 300.0,
                        entryType = EntryType.CREDIT
                    )
                )
            )
            backupDb.ledgerDao().insertEnvelopeTransactions(
                listOf(
                    EnvelopeTransactionEntity(
                        envelopeId = bEnvId,
                        journalEntryId = backupJId,
                        amount = -300.0,
                        timestamp = 6000L,
                        notes = "Dinner envelope"
                    )
                )
            )
            DatabaseBackupEngine.checkpointWal(backupDb)
            backupDb.close()

            val preview = FileInputStream(backupFile).use { stream ->
                DatabaseMergeEngine.prepareMergePreview(context, liveDb, stream)
            }
            val result = DatabaseMergeEngine.commitPreparedMerge(liveDb, preview)
            assertTrue(result.isSuccess)
            assertEquals(1, result.importedTransactionsCount)

            val allJournals = liveDb.ledgerDao().getTransactionsForDateRangeSync(0L, 10000L)
            assertEquals(1, allJournals.size)
            val liveJId = allJournals.first().journal.id
            val importedEnvTxs = liveDb.ledgerDao().getEnvelopeTransactionsByJournalId(liveJId)
            assertEquals(1, importedEnvTxs.size)
            assertEquals(envId, importedEnvTxs.first().envelopeId)
            assertEquals(-300.0, importedEnvTxs.first().amount, 0.01)
            assertEquals("Dinner envelope", importedEnvTxs.first().notes)
        } finally {
            liveDb.close()
        }
    }

    @Test
    fun commitPreparedMerge_sameDeviceReversalFallback_rejectsUnrelatedJournalWithMatchingId() =
        runBlocking {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val liveFile = tempFolder.newFile("live_rev.db")
            val backupFile = tempFolder.newFile("backup_rev.db")
            val liveDb = buildFileDb(liveFile)
            val backupDb = buildFileDb(backupFile)
            try {
                liveDb.exportMetadataDao().upsertMetadata(
                    ExportMetadataEntity(
                        id = 1,
                        deviceId = "device-A",
                        exportVersion = 1L,
                        exportedAt = 1000L
                    )
                )
                backupDb.exportMetadataDao().upsertMetadata(
                    ExportMetadataEntity(
                        id = 1,
                        deviceId = "device-A",
                        exportVersion = 2L,
                        exportedAt = 5000L
                    )
                )

                val lBank = liveDb.accountDao().insertAccount(
                    AccountEntity(
                        name = "Bank",
                        type = AccountType.ASSET,
                        subType = AccountSubType.BANK
                    )
                )
                val lFood = liveDb.accountDao().insertAccount(
                    AccountEntity(
                        name = "Food",
                        type = AccountType.EXPENSE,
                        subType = AccountSubType.EXPENSE_CATEGORY
                    )
                )
                val unrelatedLiveId = liveDb.ledgerDao().insertBalancedTransaction(
                    JournalEntryEntity(timestamp = 1000L, description = "Unrelated Live Row"),
                    listOf(
                        LedgerEntryEntity(
                            journalId = 0,
                            accountId = lFood,
                            amount = 50.0,
                            entryType = EntryType.DEBIT
                        ),
                        LedgerEntryEntity(
                            journalId = 0,
                            accountId = lBank,
                            amount = 50.0,
                            entryType = EntryType.CREDIT
                        )
                    )
                )

                val bBank = backupDb.accountDao().insertAccount(
                    AccountEntity(
                        name = "Bank",
                        type = AccountType.ASSET,
                        subType = AccountSubType.BANK
                    )
                )
                val bFood = backupDb.accountDao().insertAccount(
                    AccountEntity(
                        name = "Food",
                        type = AccountType.EXPENSE,
                        subType = AccountSubType.EXPENSE_CATEGORY
                    )
                )
                val bAsset = backupDb.accountDao().insertAccount(
                    AccountEntity(
                        name = "Asset",
                        type = AccountType.ASSET,
                        subType = AccountSubType.PHYSICAL_ASSET
                    )
                )
                val assetId = backupDb.assetDao().insertAsset(
                    AssetHoldingEntity(
                        accountId = bAsset,
                        assetName = "Skipped Asset",
                        category = AssetCategory.OTHER,
                        purchaseDate = 2000L,
                        purchaseCost = 500.0,
                        usefulLifeMonths = 0,
                        depreciationMethod = DepreciationMethod.NONE
                    )
                )
                // Backup journal with same ID as unrelatedLiveId, skipped during merge (linkedAssetId != null)
                val bOrigId = backupDb.ledgerDao().insertBalancedTransaction(
                    JournalEntryEntity(
                        id = unrelatedLiveId,
                        timestamp = 2000L,
                        description = "Original Backup Asset Purchase",
                        linkedAssetId = assetId
                    ),
                    listOf(
                        LedgerEntryEntity(
                            journalId = 0,
                            accountId = bAsset,
                            amount = 500.0,
                            entryType = EntryType.DEBIT
                        ),
                        LedgerEntryEntity(
                            journalId = 0,
                            accountId = bBank,
                            amount = 500.0,
                            entryType = EntryType.CREDIT
                        )
                    )
                )
                // Reversal journal pointing to bOrigId
                backupDb.ledgerDao().insertBalancedTransaction(
                    JournalEntryEntity(
                        timestamp = 3000L,
                        description = "Reversal Entry",
                        reversalOfId = bOrigId
                    ),
                    listOf(
                        LedgerEntryEntity(
                            journalId = 0,
                            accountId = bBank,
                            amount = 100.0,
                            entryType = EntryType.DEBIT
                        ),
                        LedgerEntryEntity(
                            journalId = 0,
                            accountId = bFood,
                            amount = 100.0,
                            entryType = EntryType.CREDIT
                        )
                    )
                )
                DatabaseBackupEngine.checkpointWal(backupDb)
                backupDb.close()

                val preview = FileInputStream(backupFile).use { stream ->
                    DatabaseMergeEngine.prepareMergePreview(context, liveDb, stream)
                }
                val result = DatabaseMergeEngine.commitPreparedMerge(liveDb, preview)
                assertTrue(result.isSuccess)
                assertEquals(1, result.importedTransactionsCount)

                val allTx = liveDb.ledgerDao().getTransactionsForDateRangeSync(0L, 10000L)
                val importedReversal =
                    allTx.first { it.journal.description == "Reversal Entry" }.journal
                assertNull(
                    "Reversal must NOT link to unrelated live journal with colliding ID",
                    importedReversal.reversalOfId
                )
            } finally {
                liveDb.close()
            }
        }

    @Test
    fun secureDeleteSessionFile_wipesAndDeletesSessionFiles() {
        val dir = tempFolder.newFolder("session_wipe")
        val dbFile = File(dir, "session.db").apply { writeText("SENSITIVE_DATA_12345") }
        val walFile = File(dir, "session.db-wal").apply { writeText("WAL_DATA") }
        val shmFile = File(dir, "session.db-shm").apply { writeText("SHM_DATA") }

        DatabaseMergeHelpers.secureDeleteSessionFile(dbFile)

        assertFalse(dbFile.exists())
        assertFalse(walFile.exists())
        assertFalse(shmFile.exists())
    }

    @Test
    fun commitPreparedMerge_sameDevice_preservesPostingTagParentIdAndDefaults() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val liveDbFile = tempFolder.newFile("live_meta.db")
        val backupFile = tempFolder.newFile("backup_meta.db")
        val liveDb = buildFileDb(liveDbFile)
        val backupDb = buildFileDb(backupFile)
        try {
            liveDb.exportMetadataDao().upsertMetadata(
                ExportMetadataEntity(
                    id = 1,
                    deviceId = "device-A",
                    exportVersion = 1L,
                    exportedAt = 1000L
                )
            )
            backupDb.exportMetadataDao().upsertMetadata(
                ExportMetadataEntity(
                    id = 1,
                    deviceId = "device-A",
                    exportVersion = 2L,
                    exportedAt = 5000L
                )
            )
            val envId = liveDb.envelopeDao().insertEnvelope(
                EnvelopeEntity(
                    name = "Bills",
                    colorHex = "#10B981",
                    iconName = "receipt"
                )
            )
            backupDb.envelopeDao().insertEnvelope(
                EnvelopeEntity(
                    id = envId,
                    name = "Bills",
                    colorHex = "#10B981",
                    iconName = "receipt"
                )
            )
            val parentId = liveDb.accountDao().insertAccount(
                AccountEntity(
                    name = "Utilities",
                    type = AccountType.EXPENSE,
                    subType = AccountSubType.EXPENSE_CATEGORY,
                    updatedAt = 1000L
                )
            )
            val liveChildId = liveDb.accountDao().insertAccount(
                AccountEntity(
                    name = "Electricity",
                    type = AccountType.EXPENSE,
                    subType = AccountSubType.EXPENSE_CATEGORY,
                    parentId = null,
                    defaultEnvelopeId = null,
                    updatedAt = 1000L
                )
            )
            val liveBankId = liveDb.accountDao().insertAccount(
                AccountEntity(
                    name = "HDFC Bank",
                    type = AccountType.ASSET,
                    subType = AccountSubType.BANK,
                    updatedAt = 1000L
                )
            )
            // Mirror IDs on backup with newer updatedAt, parentId, defaultEnvelopeId, and a posting_tag leg
            backupDb.accountDao().insertAccount(
                AccountEntity(
                    id = parentId,
                    name = "Utilities",
                    type = AccountType.EXPENSE,
                    subType = AccountSubType.EXPENSE_CATEGORY,
                    updatedAt = 1000L
                )
            )
            backupDb.accountDao().insertAccount(
                AccountEntity(
                    id = liveChildId,
                    name = "Electricity",
                    type = AccountType.EXPENSE,
                    subType = AccountSubType.EXPENSE_CATEGORY,
                    parentId = parentId,
                    defaultEnvelopeId = envId,
                    updatedAt = 5000L
                )
            )
            backupDb.accountDao().insertAccount(
                AccountEntity(
                    id = liveBankId,
                    name = "HDFC Bank",
                    type = AccountType.ASSET,
                    subType = AccountSubType.BANK,
                    updatedAt = 1000L
                )
            )
            backupDb.ledgerDao().insertBalancedTransaction(
                JournalEntryEntity(timestamp = 4000L, description = "Tagged Top-Up"),
                listOf(
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = liveBankId,
                        amount = 500.0,
                        entryType = EntryType.DEBIT,
                        postingTag = com.fidluc.moneymanager.data.database.entity.LedgerPostingTags.LOAN_TOP_UP
                    ),
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = liveChildId,
                        amount = 500.0,
                        entryType = EntryType.CREDIT,
                        postingTag = com.fidluc.moneymanager.data.database.entity.LedgerPostingTags.LOAN_TOP_UP
                    )
                )
            )
            DatabaseBackupEngine.checkpointWal(backupDb)
            backupDb.close()

            val preview = FileInputStream(backupFile).use { stream ->
                DatabaseMergeEngine.prepareMergePreview(context, liveDb, stream)
            }
            val result = DatabaseMergeEngine.commitPreparedMerge(liveDb, preview)
            assertTrue(result.isSuccess)

            val updatedChild = liveDb.accountDao().getAccountById(liveChildId)!!
            assertEquals(parentId, updatedChild.parentId)
            assertEquals(envId, updatedChild.defaultEnvelopeId)

            val imported = liveDb.ledgerDao().getTransactionsForDateRangeSync(0L, 10000L)
                .first { it.journal.description == "Tagged Top-Up" }
            assertTrue(
                imported.legs.all {
                    it.postingTag == com.fidluc.moneymanager.data.database.entity.LedgerPostingTags.LOAN_TOP_UP
                }
            )
        } finally {
            liveDb.close()
        }
    }

    @Test
    fun commitPreparedMerge_sameDevice_renameCollisionThrows() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val liveDbFile = tempFolder.newFile("live_collision.db")
        val backupFile = tempFolder.newFile("backup_collision.db")
        val liveDb = buildFileDb(liveDbFile)
        val backupDb = buildFileDb(backupFile)
        try {
            liveDb.exportMetadataDao().upsertMetadata(
                ExportMetadataEntity(
                    id = 1,
                    deviceId = "device-A",
                    exportVersion = 1L,
                    exportedAt = 1000L
                )
            )
            backupDb.exportMetadataDao().upsertMetadata(
                ExportMetadataEntity(
                    id = 1,
                    deviceId = "device-A",
                    exportVersion = 2L,
                    exportedAt = 5000L
                )
            )
            val acc1 = liveDb.accountDao().insertAccount(
                AccountEntity(
                    name = "Savings",
                    type = AccountType.ASSET,
                    subType = AccountSubType.BANK,
                    updatedAt = 1000L
                )
            )
            liveDb.accountDao().insertAccount(
                AccountEntity(
                    name = "Primary",
                    type = AccountType.ASSET,
                    subType = AccountSubType.BANK,
                    updatedAt = 1000L
                )
            )
            // Backup renames acc1 to "Primary", colliding with live acc2
            backupDb.accountDao().insertAccount(
                AccountEntity(
                    id = acc1,
                    name = "Primary",
                    type = AccountType.ASSET,
                    subType = AccountSubType.BANK,
                    updatedAt = 5000L
                )
            )
            DatabaseBackupEngine.checkpointWal(backupDb)
            backupDb.close()

            val preview = FileInputStream(backupFile).use { stream ->
                DatabaseMergeEngine.prepareMergePreview(context, liveDb, stream)
            }
            var thrown: IllegalStateException? = null
            try {
                DatabaseMergeEngine.commitPreparedMerge(liveDb, preview)
            } catch (e: IllegalStateException) {
                thrown = e
            }
            assertTrue(
                "Expected IllegalStateException for rename collision, got: ${thrown?.message}",
                thrown?.message?.contains("rename collision", ignoreCase = true) == true
            )
        } finally {
            liveDb.close()
        }
    }

    @Test
    fun prepareMergePreview_and_commit_walMode_preservesRoomModificationLog() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val liveDbFile = tempFolder.newFile("live_wal.db")
        val backupFile = tempFolder.newFile("backup_wal.db")
        val liveDb = Room.databaseBuilder(
            context,
            MoneyManagerDatabase::class.java,
            liveDbFile.absolutePath
        )
            .setJournalMode(RoomDatabase.JournalMode.WRITE_AHEAD_LOGGING)
            .allowMainThreadQueries()
            .build()
        val backupDb = buildFileDb(backupFile)
        try {
            liveDb.exportMetadataDao().upsertMetadata(
                ExportMetadataEntity(
                    id = 1,
                    deviceId = "device-W",
                    exportVersion = 1L,
                    exportedAt = 1000L
                )
            )
            val liveBank = liveDb.accountDao().insertAccount(
                AccountEntity(
                    name = "Cash",
                    type = AccountType.ASSET,
                    subType = AccountSubType.CASH,
                    updatedAt = 1000L
                )
            )
            val liveExp = liveDb.accountDao().insertAccount(
                AccountEntity(
                    name = "Snacks",
                    type = AccountType.EXPENSE,
                    subType = AccountSubType.EXPENSE_CATEGORY,
                    updatedAt = 1000L
                )
            )

            backupDb.exportMetadataDao().upsertMetadata(
                ExportMetadataEntity(
                    id = 1,
                    deviceId = "device-W",
                    exportVersion = 2L,
                    exportedAt = 2000L
                )
            )
            val bBank = backupDb.accountDao().insertAccount(
                AccountEntity(
                    id = liveBank,
                    name = "Cash",
                    type = AccountType.ASSET,
                    subType = AccountSubType.CASH,
                    updatedAt = 1000L
                )
            )
            val bExp = backupDb.accountDao().insertAccount(
                AccountEntity(
                    id = liveExp,
                    name = "Snacks",
                    type = AccountType.EXPENSE,
                    subType = AccountSubType.EXPENSE_CATEGORY,
                    updatedAt = 1000L
                )
            )
            val jId = backupDb.ledgerDao().insertJournalEntry(
                JournalEntryEntity(
                    timestamp = 5000L,
                    description = "Tea",
                    createdAt = 2000L,
                    updatedAt = 2000L
                )
            )
            backupDb.ledgerDao().insertLedgerEntries(
                listOf(
                    LedgerEntryEntity(
                        journalId = jId,
                        accountId = bExp,
                        amount = 30.0,
                        entryType = EntryType.DEBIT
                    ),
                    LedgerEntryEntity(
                        journalId = jId,
                        accountId = bBank,
                        amount = 30.0,
                        entryType = EntryType.CREDIT
                    )
                )
            )
            DatabaseBackupEngine.checkpointWal(backupDb)
            backupDb.close()

            // Trigger Room InvalidationTracker setup on the live connection.
            liveDb.invalidationTracker.refreshVersionsAsync()
            val modLogExistsBefore = liveDb.openHelper.writableDatabase
                .query("SELECT 1 FROM sqlite_temp_master WHERE type='table' AND name='room_table_modification_log';")
                .use { it.moveToFirst() }
            if (modLogExistsBefore) {
                val modLogBefore = liveDb.openHelper.writableDatabase
                    .query("SELECT COUNT(*) FROM room_table_modification_log;")
                    .use { c -> if (c.moveToFirst()) c.getInt(0) else -1 }
                assertTrue("Expected room_table_modification_log before merge", modLogBefore >= 0)
            }

            val preview = FileInputStream(backupFile).use { stream ->
                DatabaseMergeEngine.prepareMergePreview(context, liveDb, stream)
            }
            assertEquals(1, preview.newTransactionsCount)

            // Verify temp invalidation table is still readable after preview
            if (modLogExistsBefore) {
                val modLogAfterPreview = liveDb.openHelper.writableDatabase
                    .query("SELECT COUNT(*) FROM room_table_modification_log;")
                    .use { c -> if (c.moveToFirst()) c.getInt(0) else -1 }
                assertTrue(
                    "Expected room_table_modification_log after preview",
                    modLogAfterPreview >= 0
                )
            }

            val result = DatabaseMergeEngine.commitPreparedMerge(liveDb, preview)
            assertTrue(result.isSuccess)
            assertEquals(1, result.importedTransactionsCount)

            // Verify temp invalidation table is still readable after commit
            if (modLogExistsBefore) {
                val modLogAfterCommit = liveDb.openHelper.writableDatabase
                    .query("SELECT COUNT(*) FROM room_table_modification_log;")
                    .use { c -> if (c.moveToFirst()) c.getInt(0) else -1 }
                assertTrue(
                    "Expected room_table_modification_log after commit",
                    modLogAfterCommit >= 0
                )
            }

            // Verify Room queries still succeed after WAL-mode merge
            val mergedDescriptions =
                liveDb.ledgerDao().getAllJournalEntries().map { it.description }
            assertTrue("Expected merged transaction 'Tea' in live DB", "Tea" in mergedDescriptions)
        } finally {
            liveDb.close()
        }
    }

    @Test
    fun merge_sameDevice_preservesValidSourceRuleId_andNullsDeletedRuleId() =
        kotlinx.coroutines.runBlocking {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val liveFile = tempFolder.newFile("live_rule_lineage.db")
            val backupFile = tempFolder.newFile("backup_rule_lineage.db")

            val liveDb = Room.databaseBuilder(
                context,
                MoneyManagerDatabase::class.java,
                liveFile.absolutePath
            ).build()
            val backupDb = Room.databaseBuilder(
                context,
                MoneyManagerDatabase::class.java,
                backupFile.absolutePath
            ).build()
            try {
                val sharedDevice = "device-rule-test"
                liveDb.exportMetadataDao().upsertMetadata(
                    com.fidluc.moneymanager.data.database.entity.ExportMetadataEntity(
                        id = 1,
                        deviceId = sharedDevice,
                        exportVersion = 1,
                        exportedAt = 1000L,
                        appVersionCode = 1
                    )
                )
                backupDb.exportMetadataDao().upsertMetadata(
                    com.fidluc.moneymanager.data.database.entity.ExportMetadataEntity(
                        id = 1,
                        deviceId = sharedDevice,
                        exportVersion = 2,
                        exportedAt = 2000L,
                        appVersionCode = 1
                    )
                )

                val lBank = liveDb.accountDao().insertAccount(
                    AccountEntity(
                        name = "Bank",
                        type = AccountType.ASSET,
                        subType = AccountSubType.BANK,
                        updatedAt = 1000L
                    )
                )
                val lIncome = liveDb.accountDao().insertAccount(
                    AccountEntity(
                        name = "Salary",
                        type = AccountType.INCOME,
                        subType = AccountSubType.INCOME_CATEGORY,
                        updatedAt = 1000L
                    )
                )
                val lEnv = liveDb.envelopeDao()
                    .insertEnvelope(EnvelopeEntity(name = "Living", targetMonthlyBudget = 1000.0))
                val lValidRule = liveDb.envelopeDao().insertEnvelopeRule(
                    com.fidluc.moneymanager.data.database.entity.EnvelopeRuleEntity(
                        incomeCategoryId = lIncome,
                        envelopeId = lEnv,
                        ruleType = com.fidluc.moneymanager.data.database.model.RuleType.PERCENTAGE,
                        allocationValue = 50.0
                    )
                )

                val bBank = backupDb.accountDao().insertAccount(
                    AccountEntity(
                        id = lBank,
                        name = "Bank",
                        type = AccountType.ASSET,
                        subType = AccountSubType.BANK,
                        updatedAt = 1000L
                    )
                )
                val bIncome = backupDb.accountDao().insertAccount(
                    AccountEntity(
                        id = lIncome,
                        name = "Salary",
                        type = AccountType.INCOME,
                        subType = AccountSubType.INCOME_CATEGORY,
                        updatedAt = 1000L
                    )
                )
                val bEnv = backupDb.envelopeDao().insertEnvelope(
                    EnvelopeEntity(
                        id = lEnv,
                        name = "Living",
                        targetMonthlyBudget = 1000.0
                    )
                )
                val bValidRule = backupDb.envelopeDao().insertEnvelopeRule(
                    com.fidluc.moneymanager.data.database.entity.EnvelopeRuleEntity(
                        id = lValidRule,
                        incomeCategoryId = bIncome,
                        envelopeId = bEnv,
                        ruleType = com.fidluc.moneymanager.data.database.model.RuleType.PERCENTAGE,
                        allocationValue = 50.0
                    )
                )
                val bDeletedRule = backupDb.envelopeDao().insertEnvelopeRule(
                    com.fidluc.moneymanager.data.database.entity.EnvelopeRuleEntity(
                        id = 999L,
                        incomeCategoryId = bIncome,
                        envelopeId = bEnv,
                        ruleType = com.fidluc.moneymanager.data.database.model.RuleType.PERCENTAGE,
                        allocationValue = 10.0
                    )
                )

                val jId = backupDb.ledgerDao().insertBalancedTransaction(
                    JournalEntryEntity(
                        timestamp = 5000L,
                        description = "Paycheck",
                        createdAt = 2000L,
                        updatedAt = 2000L
                    ),
                    listOf(
                        LedgerEntryEntity(
                            journalId = 0,
                            accountId = bBank,
                            amount = 1000.0,
                            entryType = EntryType.DEBIT
                        ),
                        LedgerEntryEntity(
                            journalId = 0,
                            accountId = bIncome,
                            amount = 1000.0,
                            entryType = EntryType.CREDIT
                        )
                    )
                )
                backupDb.ledgerDao().insertEnvelopeTransactions(
                    listOf(
                        EnvelopeTransactionEntity(
                            envelopeId = bEnv,
                            journalEntryId = jId,
                            amount = 500.0,
                            sourceRuleId = bValidRule,
                            timestamp = 5000L,
                            notes = "Valid rule",
                            movementSource = EnvelopeTransactionEntity.SOURCE_INCOME_RULE
                        ),
                        EnvelopeTransactionEntity(
                            envelopeId = bEnv,
                            journalEntryId = jId,
                            amount = 100.0,
                            sourceRuleId = bDeletedRule,
                            timestamp = 5000L,
                            notes = "Deleted rule",
                            movementSource = EnvelopeTransactionEntity.SOURCE_INCOME_RULE
                        )
                    )
                )
                DatabaseBackupEngine.checkpointWal(backupDb)
                backupDb.close()

                val result = FileInputStream(backupFile).use { stream ->
                    DatabaseMergeEngine.mergeDatabaseFromStream(context, liveDb, stream)
                }
                assertTrue(result.isSuccess)
                val mergedEnvTxs = liveDb.openHelper.readableDatabase.query(
                    "SELECT notes, source_rule_id FROM envelope_transactions WHERE envelope_id = ?",
                    arrayOf<Any>(lEnv)
                ).use { cursor ->
                    buildList {
                        while (cursor.moveToNext()) {
                            add(
                                cursor.getString(0) to if (cursor.isNull(1)) null else cursor.getLong(
                                    1
                                )
                            )
                        }
                    }
                }
                val validTx = mergedEnvTxs.first { it.first == "Valid rule" }
                val deletedTx = mergedEnvTxs.first { it.first == "Deleted rule" }
                assertEquals(lValidRule, validTx.second)
                assertNull("Expected deleted rule ID to be nulled on merge", deletedTx.second)
            } finally {
                liveDb.close()
            }
        }
}
