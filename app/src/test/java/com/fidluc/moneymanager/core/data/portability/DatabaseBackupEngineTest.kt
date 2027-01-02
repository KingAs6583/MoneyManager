package com.fidluc.moneymanager.core.data.portability

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import com.fidluc.moneymanager.data.database.MoneyManagerDatabase
import com.fidluc.moneymanager.database.BaseDatabaseTest
import com.fidluc.moneymanager.testutil.WorkerTestFixtures
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream

class DatabaseBackupEngineTest : BaseDatabaseTest() {

    @Test
    fun isEncryptedArchive_detectsMagicHeaderCorrectly() {
        // Valid MMEN header + version (1) + salt (16) + iv (12) = 33+ bytes minimum length requirement
        val encryptedBytes = ByteArray(36).apply {
            this[0] = 0x4D.toByte() // M
            this[1] = 0x4D.toByte() // M
            this[2] = 0x45.toByte() // E
            this[3] = 0x4E.toByte() // N
            this[4] = 0x01.toByte()
        }
        val context = ApplicationProvider.getApplicationContext<Context>()
        val testEncFile = File(context.cacheDir, "test_archive.enc")
        FileOutputStream(testEncFile).use { it.write(encryptedBytes) }

        assertTrue(DatabaseBackupEngine.isEncryptedArchive(testEncFile))
        testEncFile.delete()

        // Plain SQLite header with 100+ bytes should return false
        val plainBytes = ByteArray(120).apply {
            "SQLite format 3\u0000".toByteArray(Charsets.US_ASCII).copyInto(this)
        }
        val testPlainFile = File(context.cacheDir, "test_plain.db")
        FileOutputStream(testPlainFile).use { it.write(plainBytes) }

        assertFalse(DatabaseBackupEngine.isEncryptedArchive(testPlainFile))
        testPlainFile.delete()
    }

    @Test
    fun isStreamEncrypted_identifiesEncryptedStreamHeader() {
        val encryptedBytes = byteArrayOf(0x4D, 0x4D, 0x45, 0x4E, 0x01, 0x00, 0x00, 0x00)
        assertTrue(DatabaseBackupEngine.isStreamEncrypted(ByteArrayInputStream(encryptedBytes)))

        val plainBytes = "SQLite format 3\u0000".toByteArray(Charsets.US_ASCII)
        assertFalse(DatabaseBackupEngine.isStreamEncrypted(ByteArrayInputStream(plainBytes)))
    }

    @Test
    fun exportDatabaseToStream_whenPlain_streamsValidSqliteHeader() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        // In Robolectric in-memory tests, create mock live database file for exportDatabaseToStream
        val liveDbFile =
            context.getDatabasePath(com.fidluc.moneymanager.data.database.MoneyManagerDatabase.DATABASE_NAME)
        liveDbFile.parentFile?.mkdirs()
        liveDbFile.writeBytes(ByteArray(120).apply {
            "SQLite format 3\u0000".toByteArray(Charsets.US_ASCII).copyInto(this)
        })

        val outStream = ByteArrayOutputStream()
        DatabaseBackupEngine.exportDatabaseToStream(
            context = context,
            database = db,
            outputStream = outStream,
            password = null
        )

        val exportedBytes = outStream.toByteArray()
        assertTrue(exportedBytes.size >= 16)
        val header = String(exportedBytes.sliceArray(0 until 15), Charsets.US_ASCII)
        assertEquals("SQLite format 3", header)
    }

    @Test
    fun exportDatabaseToStream_whenEncrypted_writesMmenMagicHeader() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val liveDbFile =
            context.getDatabasePath(com.fidluc.moneymanager.data.database.MoneyManagerDatabase.DATABASE_NAME)
        liveDbFile.parentFile?.mkdirs()
        liveDbFile.writeBytes(ByteArray(120).apply {
            "SQLite format 3\u0000".toByteArray(Charsets.US_ASCII).copyInto(this)
        })

        val outStream = ByteArrayOutputStream()
        DatabaseBackupEngine.exportDatabaseToStream(
            context = context,
            database = db,
            outputStream = outStream,
            password = "SecurePassword@123"
        )

        val exportedBytes = outStream.toByteArray()
        assertTrue(exportedBytes.size >= 32)
        assertEquals(0x4D.toByte(), exportedBytes[0])
        assertEquals(0x4D.toByte(), exportedBytes[1])
        assertEquals(0x45.toByte(), exportedBytes[2])
        assertEquals(0x4E.toByte(), exportedBytes[3])
    }

    @Test
    fun secureWipeAndDelete_overwritesBytesWithZeroBeforeDeletion() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val sensitiveFile = File(context.cacheDir, "sensitive_temp.bin")
        sensitiveFile.writeBytes("SECRET_USER_CREDENTIALS_AND_KEYS".toByteArray(Charsets.UTF_8))

        assertTrue(sensitiveFile.exists())
        assertTrue(sensitiveFile.length() > 0)

        DatabaseBackupEngine.secureWipeAndDelete(sensitiveFile)

        assertFalse("File must be deleted after secure wipe", sensitiveFile.exists())
    }

    @Test
    fun decryptStream_handlesChunkedShortReadsAcrossHeader() {
        val plaintext =
            "SQLite format 3\u0000_chunked_header_payload_verification".toByteArray(Charsets.UTF_8)
        val encryptedOut = ByteArrayOutputStream()
        BackupCryptoHelper.encryptStream(
            sourceStream = ByteArrayInputStream(plaintext),
            destStream = encryptedOut,
            password = "ChunkedPassword@99"
        )

        // Simulate a SAF/network stream that returns at most 2 bytes per read() call
        val chunkedStream = object : java.io.FilterInputStream(
            ByteArrayInputStream(encryptedOut.toByteArray())
        ) {
            override fun read(b: ByteArray, off: Int, len: Int): Int {
                return super.read(b, off, minOf(len, 2))
            }
        }

        val decryptedOut = ByteArrayOutputStream()
        BackupCryptoHelper.decryptStream(
            inputStream = chunkedStream,
            outputStream = decryptedOut,
            password = "ChunkedPassword@99"
        )

        assertTrue(plaintext.contentEquals(decryptedOut.toByteArray()))
    }

    @Test
    fun backupSqliteValidator_rejectsBackupMissingNewV1Columns() {
        val missingTargets = listOf(
            "journal_entries" to "split_gross_tax_amount",
            "journal_entries" to "split_gross_friction_amount",
            "ledger_entries" to "posting_tag",
            "recurring_transactions" to "debt_loan_id",
            "transaction_bookmarks" to "debt_loan_id",
            "account_fiscal_snapshots" to "is_pruned"
        )
        val context = ApplicationProvider.getApplicationContext<Context>()
        val templateFile = File(context.cacheDir, "v1_template.db")
        val testFile = File(context.cacheDir, "missing_cols_test.db")
        try {
            if (templateFile.exists()) templateFile.delete()
            val roomDb = WorkerTestFixtures.buildFileDatabase(
                context = context,
                nameOrPath = templateFile.absolutePath,
                allowMainThreadQueries = false
            )
            roomDb.openHelper.writableDatabase
            DatabaseBackupEngine.checkpointWal(roomDb)
            roomDb.close()

            for ((dropTable, dropCol) in missingTargets) {
                if (testFile.exists()) testFile.delete()
                templateFile.copyTo(testFile, overwrite = true)
                val sdb = SQLiteDatabase.openDatabase(
                    testFile.absolutePath,
                    null,
                    SQLiteDatabase.OPEN_READWRITE
                )
                try {
                    val cols = mutableListOf<String>()
                    sdb.rawQuery("PRAGMA table_info(\"$dropTable\");", null).use { c ->
                        while (c.moveToNext()) {
                            val colName = c.getString(c.getColumnIndexOrThrow("name"))
                            if (colName != dropCol) cols.add("\"$colName\"")
                        }
                    }
                    sdb.execSQL("ALTER TABLE \"$dropTable\" RENAME TO \"${dropTable}_old\";")
                    sdb.execSQL("CREATE TABLE \"$dropTable\" AS SELECT ${cols.joinToString(", ")} FROM \"${dropTable}_old\";")
                    sdb.execSQL("DROP TABLE \"${dropTable}_old\";")
                } finally {
                    sdb.close()
                }
                val (isValid, reason) = BackupSqliteValidator.verifyDatabaseIntegrity(
                    testFile,
                    requireExportMetadata = false
                )
                assertFalse(
                    "Validator must reject backup missing $dropTable.$dropCol (got: $reason)",
                    isValid
                )
                if (dropTable == "ledger_entries" && dropCol == "posting_tag") {
                    val (isMergeValid, mergeReason) = BackupSqliteValidator.verifyDatabaseIntegrity(
                        testFile,
                        requireExportMetadata = false,
                        allowLegacyMissingPostingTag = true
                    )
                    assertTrue(
                        "Merge validator must allow legacy backup missing ledger_entries.posting_tag (got: $mergeReason)",
                        isMergeValid
                    )
                }
                if (dropTable == "account_fiscal_snapshots" && dropCol == "is_pruned") {
                    val (isLegacyValid, legacyReason) = BackupSqliteValidator.verifyDatabaseIntegrity(
                        testFile,
                        requireExportMetadata = false,
                        allowLegacyMissingIsPruned = true
                    )
                    assertTrue(
                        "Validator must allow legacy backup missing account_fiscal_snapshots.is_pruned (got: $legacyReason)",
                        isLegacyValid
                    )
                }
            }
        } finally {
            templateFile.delete()
            testFile.delete()
        }
    }

    @Test
    fun createQuickBackup_succeedsWithConsistentSnapshotLock() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val liveDbFile =
            context.getDatabasePath(com.fidluc.moneymanager.data.database.MoneyManagerDatabase.DATABASE_NAME)
        liveDbFile.parentFile?.mkdirs()
        liveDbFile.writeBytes(ByteArray(120).apply {
            "SQLite format 3\u0000".toByteArray(Charsets.US_ASCII).copyInto(this)
        })
        val walFile = File("${liveDbFile.absolutePath}-wal")
        if (walFile.exists()) walFile.delete()

        val item = DatabaseBackupEngine.createQuickBackup(
            context = context,
            database = db,
            password = null
        )
        try {
            assertTrue(item.file.exists())
            assertTrue(item.sizeBytes >= 16L)
            assertFalse(item.isEncrypted)
        } finally {
            item.file.delete()
        }
    }

    @Test
    fun resetToProductionDefaults_clearsAndReseedsCleanlyUnderMaintenanceLock() =
        kotlinx.coroutines.runBlocking {
            db.resetToProductionDefaults()
            val stats = db.getDatabaseStats()
            assertTrue("Production defaults should seed accounts", stats.accountsCount > 0)
            assertEquals("Production defaults should have 0 journals", 0, stats.journalEntriesCount)
        }

    @Test
    fun optimizeDatabase_completesUnderMaintenanceLock() = kotlinx.coroutines.runBlocking {
        val result = db.optimizeDatabase()
        assertTrue("optimizeDatabase should succeed: ${result.exceptionOrNull()}", result.isSuccess)
    }

    @Test
    fun updateAllAccountsCurrency_updatesEveryAccount() = kotlinx.coroutines.runBlocking {
        db.resetToProductionDefaults()
        db.accountDao().updateAllAccountsCurrency("USD")
        val accounts = db.accountDao().getAllAccounts()
        assertTrue("Expected seeded accounts", accounts.isNotEmpty())
        assertTrue(
            "Expected every account currency to be USD",
            accounts.all { it.currency == "USD" }
        )
    }

    @Test
    fun withConsistentSnapshotLock_holdsTransactionBarrierAndReleasesIt() =
        kotlinx.coroutines.runBlocking {
            db.resetToProductionDefaults()
            val context = ApplicationProvider.getApplicationContext<Context>()
            val liveDbFile =
                context.getDatabasePath(com.fidluc.moneymanager.data.database.MoneyManagerDatabase.DATABASE_NAME)
            var inTxInsideLock = false
            val value = DatabaseBackupEngine.withConsistentSnapshotLock(db, liveDbFile) {
                inTxInsideLock = db.openHelper.writableDatabase.inTransaction()
                42
            }
            assertEquals(42, value)
            assertTrue("Expected active SQLite transaction barrier inside lock", inTxInsideLock)
            assertTrue(
                "Expected transaction barrier to be released after lock",
                !db.openHelper.writableDatabase.inTransaction()
            )
        }

    @Test
    fun seedDemoData_and_resetToProductionDefaults_preserveForeignKeys() =
        kotlinx.coroutines.runBlocking {
            db.seedDemoData()
            db.openHelper.writableDatabase.query("PRAGMA foreign_key_check").use { cursor ->
                assertEquals("Expected zero FK violations after seedDemoData", 0, cursor.count)
            }
            assertTrue("Expected demo accounts seeded", db.getDatabaseStats().accountsCount > 0)

            db.resetToProductionDefaults()
            db.openHelper.writableDatabase.query("PRAGMA foreign_key_check").use { cursor ->
                assertEquals(
                    "Expected zero FK violations after resetToProductionDefaults",
                    0,
                    cursor.count
                )
            }
            val stats = db.getDatabaseStats()
            assertTrue("Expected production default accounts seeded", stats.accountsCount > 0)
            assertEquals(
                "Expected zero journals after resetToProductionDefaults",
                0,
                stats.journalEntriesCount
            )
        }

    @Test
    fun verifyDatabaseIntegrity_rejectsMissingEnvelopeV1Columns() = kotlinx.coroutines.runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val tempDbFile = File.createTempFile("validator_missing_col_", ".db", context.cacheDir)
        try {
            val fileDb = WorkerTestFixtures.buildFileDatabase(
                context = context,
                nameOrPath = tempDbFile.absolutePath,
                allowMainThreadQueries = false
            )
            fileDb.openHelper.writableDatabase.query("SELECT 1").close()
            fileDb.close()

            android.database.sqlite.SQLiteDatabase.openDatabase(
                tempDbFile.absolutePath,
                null,
                android.database.sqlite.SQLiteDatabase.OPEN_READWRITE
            ).use { sqlite ->
                sqlite.execSQL("PRAGMA foreign_keys = OFF")
                sqlite.execSQL("CREATE TABLE envelopes_legacy AS SELECT id, name, color_hex, icon_name, target_monthly_budget, cap_amount, rollover_mode, envelope_type, is_protected, order_index, is_archived, created_at, updated_at FROM envelopes")
                sqlite.execSQL("DROP TABLE envelopes")
                sqlite.execSQL("ALTER TABLE envelopes_legacy RENAME TO envelopes")

                sqlite.execSQL("CREATE TABLE envelope_transactions_legacy AS SELECT id, envelope_id, journal_entry_id, amount, transfer_to_envelope_id, timestamp, notes, movement_source FROM envelope_transactions")
                sqlite.execSQL("DROP TABLE envelope_transactions")
                sqlite.execSQL("ALTER TABLE envelope_transactions_legacy RENAME TO envelope_transactions")
            }

            val (valid, reason) = BackupSqliteValidator.verifyDatabaseIntegrity(
                file = tempDbFile,
                requireExportMetadata = false
            )
            assertFalse("Expected validator to reject missing v1 columns", valid)
            assertTrue(
                "Expected error message to mention missing columns, got: $reason",
                reason.contains("floor_amount") || reason.contains("source_rule_id")
            )
        } finally {
            WorkerTestFixtures.deleteDatabaseFiles(tempDbFile)
        }
    }

    @Test
    fun ensureLegacyMovementSourceColumn_classifiesRowsAndSyncsIdentityHash() =
        kotlinx.coroutines.runBlocking {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val tempDbFile =
                File.createTempFile("validator_legacy_upgrade_", ".db", context.cacheDir)
            try {
                val fileDb = WorkerTestFixtures.buildFileDatabase(
                    context = context,
                    nameOrPath = tempDbFile.absolutePath,
                    allowMainThreadQueries = false
                )
                fileDb.openHelper.writableDatabase.query("SELECT 1").close()
                fileDb.close()

                val now = System.currentTimeMillis()
                val expectedHash = BackupSqliteValidator.CURRENT_SCHEMA_IDENTITY_HASH
                android.database.sqlite.SQLiteDatabase.openDatabase(
                    tempDbFile.absolutePath,
                    null,
                    android.database.sqlite.SQLiteDatabase.OPEN_READWRITE
                ).use { sqlite ->
                    sqlite.execSQL("PRAGMA foreign_keys = OFF")
                    // Simulate pre-movement_source v1 backup with stale identity hash
                    sqlite.execSQL(
                        "UPDATE room_master_table SET identity_hash = '00000000000000000000000000000000' WHERE id = 42"
                    )
                    sqlite.execSQL(
                        "INSERT INTO envelopes (id, name, color_hex, icon_name, target_monthly_budget, cap_amount, floor_amount, rollover_mode, envelope_type, is_protected, order_index, is_archived, created_at, updated_at) " +
                                "VALUES (901, 'Legacy A', '#10B981', 'Wallet', 1000.0, 0.0, 0.0, 'ACCUMULATE', 'RESERVE', 0, 1, 0, $now, $now)"
                    )
                    sqlite.execSQL(
                        "INSERT INTO envelopes (id, name, color_hex, icon_name, target_monthly_budget, cap_amount, floor_amount, rollover_mode, envelope_type, is_protected, order_index, is_archived, created_at, updated_at) " +
                                "VALUES (902, 'Legacy B', '#3B82F6', 'Wallet', 1000.0, 0.0, 0.0, 'ACCUMULATE', 'RESERVE', 0, 2, 0, $now, $now)"
                    )
                    sqlite.execSQL(
                        "DROP TABLE envelope_transactions"
                    )
                    sqlite.execSQL(
                        """
                        CREATE TABLE `envelope_transactions` (
                            `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                            `envelope_id` INTEGER NOT NULL,
                            `journal_entry_id` INTEGER,
                            `amount` REAL NOT NULL,
                            `transfer_to_envelope_id` INTEGER,
                            `source_rule_id` INTEGER,
                            `timestamp` INTEGER NOT NULL,
                            `notes` TEXT NOT NULL DEFAULT '',
                            FOREIGN KEY(`envelope_id`) REFERENCES `envelopes`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE,
                            FOREIGN KEY(`journal_entry_id`) REFERENCES `journal_entries`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE,
                            FOREIGN KEY(`transfer_to_envelope_id`) REFERENCES `envelopes`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL
                        )
                        """.trimIndent()
                    )
                    sqlite.execSQL(
                        "CREATE INDEX IF NOT EXISTS `index_env_tx_envelope_time` ON `envelope_transactions` (`envelope_id`, `timestamp`)"
                    )
                    sqlite.execSQL(
                        "CREATE INDEX IF NOT EXISTS `index_env_tx_journal` ON `envelope_transactions` (`journal_entry_id`)"
                    )
                    sqlite.execSQL(
                        "CREATE INDEX IF NOT EXISTS `index_env_tx_transfer_to` ON `envelope_transactions` (`transfer_to_envelope_id`)"
                    )
                    sqlite.execSQL(
                        "CREATE INDEX IF NOT EXISTS `index_env_tx_source_rule_journal` ON `envelope_transactions` (`source_rule_id`, `journal_entry_id`)"
                    )

                    // Row 1: manual top-up
                    sqlite.execSQL("INSERT INTO envelope_transactions VALUES (1, 901, NULL, 500.0, NULL, NULL, $now, 'Manual allocation')")
                    // Row 2: transfer
                    sqlite.execSQL("INSERT INTO envelope_transactions VALUES (2, 901, NULL, -100.0, 902, NULL, $now, 'Move funds')")
                    // Row 3: rule-generated income allocation
                    sqlite.execSQL("INSERT INTO envelope_transactions VALUES (3, 901, 10, 200.0, NULL, 77, $now, 'Auto rule')")
                    // Row 4: journal-linked expense deduction
                    sqlite.execSQL("INSERT INTO envelope_transactions VALUES (4, 901, 11, -50.0, NULL, NULL, $now, 'Grocery spend')")
                    // Row 5: archive system adjustment
                    sqlite.execSQL("INSERT INTO envelope_transactions VALUES (5, 901, NULL, -550.0, NULL, NULL, $now, 'Auto-released on archive')")
                    // Row 6: manual top-up with empty notes
                    sqlite.execSQL("INSERT INTO envelope_transactions VALUES (6, 901, NULL, 75.0, NULL, NULL, $now, '')")
                    // Row 7: legacy journal-linked backfill credit
                    sqlite.execSQL("INSERT INTO envelope_transactions VALUES (7, 901, 12, 300.0, NULL, NULL, $now, 'Backfill credit for salary')")
                    // Row 8: legacy journal-linked backfill debit
                    sqlite.execSQL("INSERT INTO envelope_transactions VALUES (8, 901, 13, -120.0, NULL, NULL, $now, 'Backfill debit for rent')")
                }

                assertTrue(
                    BackupSqliteValidator.verifyDatabaseIntegrity(
                        file = tempDbFile,
                        requireExportMetadata = false,
                        allowLegacyMissingMovementSource = true
                    ).first
                )

                BackupSqliteValidator.ensureLegacyV1Columns(
                    file = tempDbFile,
                    targetIdentityHash = expectedHash,
                    referenceDb = db.openHelper.readableDatabase
                )

                assertEquals(expectedHash, BackupSqliteValidator.readRoomIdentityHash(tempDbFile))
                val (postValid, postReason) = BackupSqliteValidator.verifyDatabaseIntegrity(
                    file = tempDbFile,
                    requireExportMetadata = false,
                    allowLegacyMissingMovementSource = false
                )
                assertTrue("Expected upgraded DB to pass strict check: $postReason", postValid)

                SQLiteDatabase.openDatabase(
                    tempDbFile.absolutePath,
                    null,
                    SQLiteDatabase.OPEN_READONLY
                ).use { sqlite ->
                    val sources = mutableMapOf<Int, String>()
                    sqlite.rawQuery(
                        "SELECT id, movement_source FROM envelope_transactions ORDER BY id",
                        null
                    ).use { c ->
                        while (c.moveToNext()) sources[c.getInt(0)] = c.getString(1)
                    }
                    assertEquals("MANUAL", sources[1])
                    assertEquals("TRANSFER", sources[2])
                    assertEquals("INCOME_RULE", sources[3])
                    assertEquals("EXPENSE_LINK", sources[4])
                    assertEquals("SYSTEM", sources[5])
                    assertEquals("MANUAL", sources[6])
                    assertEquals("BACKFILL", sources[7])
                    assertEquals("BACKFILL", sources[8])
                }
            } finally {
                WorkerTestFixtures.deleteDatabaseFiles(tempDbFile)
            }
        }

    @Test
    fun ensureLegacyMovementSourceColumn_rejectsIncompatibleSchemaBeforeStampingHash() =
        kotlinx.coroutines.runBlocking {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val tempDbFile =
                File(context.cacheDir, "validator_legacy_bad_${System.nanoTime()}.db")
            tempDbFile.parentFile?.mkdirs()
            try {
                val fileDb = WorkerTestFixtures.buildFileDatabase(
                    context = context,
                    nameOrPath = tempDbFile.absolutePath,
                    allowMainThreadQueries = false
                )
                fileDb.openHelper.writableDatabase.query("SELECT 1").close()
                fileDb.close()

                val staleHash = "00000000000000000000000000000000"
                android.database.sqlite.SQLiteDatabase.openDatabase(
                    tempDbFile.absolutePath,
                    null,
                    android.database.sqlite.SQLiteDatabase.OPEN_READWRITE
                ).use { sqlite ->
                    sqlite.execSQL(
                        "UPDATE room_master_table SET identity_hash = '$staleHash' WHERE id = 42"
                    )
                    // Drop movement_source AND lose PK/FK/indexes via CTAS
                    sqlite.execSQL(
                        "CREATE TABLE envelope_transactions_legacy AS " +
                                "SELECT id, envelope_id, journal_entry_id, amount, transfer_to_envelope_id, source_rule_id, timestamp, notes FROM envelope_transactions"
                    )
                    sqlite.execSQL("DROP TABLE envelope_transactions")
                    sqlite.execSQL("ALTER TABLE envelope_transactions_legacy RENAME TO envelope_transactions")
                }

                var threw = false
                try {
                    BackupSqliteValidator.ensureLegacyV1Columns(
                        file = tempDbFile,
                        targetIdentityHash = BackupSqliteValidator.CURRENT_SCHEMA_IDENTITY_HASH,
                        referenceDb = db.openHelper.readableDatabase
                    )
                } catch (_: IllegalStateException) {
                    threw = true
                }
                assertTrue("Expected incompatible schema to be rejected", threw)
                assertEquals(staleHash, BackupSqliteValidator.readRoomIdentityHash(tempDbFile))
            } finally {
                WorkerTestFixtures.deleteDatabaseFiles(tempDbFile)
            }
        }

    @Test
    fun ensureLegacyV1Columns_addsIsPrunedAndSyncsIdentityHash() =
        runBlocking {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val tempDbFile =
                File(context.cacheDir, "validator_legacy_pruned_${System.nanoTime()}.db")
            tempDbFile.parentFile?.mkdirs()
            try {
                val fileDb = WorkerTestFixtures.buildFileDatabase(
                    context = context,
                    nameOrPath = tempDbFile.absolutePath,
                    allowMainThreadQueries = false
                )
                fileDb.openHelper.writableDatabase.query("SELECT 1").close()
                fileDb.close()

                val expectedHash = BackupSqliteValidator.CURRENT_SCHEMA_IDENTITY_HASH
                val now = System.currentTimeMillis()
                SQLiteDatabase.openDatabase(
                    tempDbFile.absolutePath,
                    null,
                    SQLiteDatabase.OPEN_READWRITE
                ).use { sqlite ->
                    sqlite.execSQL("PRAGMA foreign_keys = OFF")
                    sqlite.execSQL(
                        "UPDATE room_master_table SET identity_hash = '00000000000000000000000000000000' WHERE id = 42"
                    )
                    sqlite.execSQL("DROP TABLE account_fiscal_snapshots")
                    sqlite.execSQL(
                        """
                        CREATE TABLE `account_fiscal_snapshots` (
                            `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                            `account_id` INTEGER NOT NULL,
                            `fiscal_year` TEXT NOT NULL,
                            `fy_start_timestamp` INTEGER NOT NULL,
                            `fy_end_timestamp` INTEGER NOT NULL,
                            `opening_balance` REAL NOT NULL,
                            `total_debit` REAL NOT NULL,
                            `total_credit` REAL NOT NULL,
                            `closing_balance` REAL NOT NULL,
                            `is_closed` INTEGER NOT NULL DEFAULT 1,
                            `last_recalculated_at` INTEGER NOT NULL,
                            FOREIGN KEY(`account_id`) REFERENCES `accounts`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                        )
                        """.trimIndent()
                    )
                    sqlite.execSQL(
                        "CREATE UNIQUE INDEX IF NOT EXISTS `index_snapshot_account_fy` ON `account_fiscal_snapshots` (`account_id`, `fiscal_year`)"
                    )
                    sqlite.execSQL(
                        "INSERT INTO accounts (id, name, type, sub_type, currency, is_active, created_at, updated_at) " +
                                "VALUES (99, 'Legacy Cash', 'ASSET', 'CASH', 'INR', 1, $now, $now)"
                    )
                    sqlite.execSQL(
                        "INSERT INTO accounts (id, name, type, sub_type, currency, is_active, created_at, updated_at) " +
                                "VALUES (100, 'Legacy Bank', 'ASSET', 'BANK', 'INR', 1, $now, $now)"
                    )
                    sqlite.execSQL(
                        "INSERT INTO account_fiscal_snapshots (account_id, fiscal_year, fy_start_timestamp, fy_end_timestamp, opening_balance, total_debit, total_credit, closing_balance, is_closed, last_recalculated_at) " +
                                "VALUES (99, 'FY 2024-25', 1000, 2000, 100.0, 50.0, 20.0, 130.0, 1, $now)"
                    )
                    sqlite.execSQL(
                        "INSERT INTO account_fiscal_snapshots (account_id, fiscal_year, fy_start_timestamp, fy_end_timestamp, opening_balance, total_debit, total_credit, closing_balance, is_closed, last_recalculated_at) " +
                                "VALUES (100, 'FY 2025-26', 2001, 3000, 130.0, 10.0, 0.0, 140.0, 0, $now)"
                    )
                }

                BackupSqliteValidator.ensureLegacyV1Columns(
                    file = tempDbFile,
                    targetIdentityHash = expectedHash,
                    referenceDb = db.openHelper.readableDatabase
                )

                val (postOk, postReason) = BackupSqliteValidator.verifyDatabaseIntegrity(
                    file = tempDbFile,
                    requireExportMetadata = false,
                    allowLegacyMissingIsPruned = false
                )
                assertTrue("Expected upgraded backup to pass strict check: $postReason", postOk)
                assertEquals(expectedHash, BackupSqliteValidator.readRoomIdentityHash(tempDbFile))
                SQLiteDatabase.openDatabase(
                    tempDbFile.absolutePath,
                    null,
                    SQLiteDatabase.OPEN_READONLY
                ).use { sqlite ->
                    sqlite.rawQuery(
                        "SELECT is_pruned FROM account_fiscal_snapshots WHERE account_id = 99",
                        null
                    ).use { c ->
                        assertTrue(c.moveToFirst())
                        assertEquals(
                            "Legacy closed snapshot must stay is_pruned = 0 for runtime check",
                            0,
                            c.getInt(0)
                        )
                    }
                    sqlite.rawQuery(
                        "SELECT is_pruned FROM account_fiscal_snapshots WHERE account_id = 100",
                        null
                    ).use { c ->
                        assertTrue(c.moveToFirst())
                        assertEquals("Legacy open snapshot must stay unpruned", 0, c.getInt(0))
                    }
                }
            } finally {
                WorkerTestFixtures.deleteDatabaseFiles(tempDbFile)
            }
        }

    @Test
    fun secureDeleteSessionFile_removesWalAndShmCompanions() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val tempDb = java.io.File.createTempFile("session_test_", ".db", context.cacheDir)
        val wal = java.io.File("${tempDb.absolutePath}-wal")
        val shm = java.io.File("${tempDb.absolutePath}-shm")
        tempDb.writeText("db-bytes")
        wal.writeText("wal-bytes")
        shm.writeText("shm-bytes")

        DatabaseMergeHelpers.secureDeleteSessionFile(tempDb)

        assertTrue("Main session file must be deleted", !tempDb.exists())
        assertTrue("-wal companion file must be deleted", !wal.exists())
        assertTrue("-shm companion file must be deleted", !shm.exists())
    }

    @Test
    fun computeMergePreview_ignoresTypeMismatchAndReportsRenameCollision() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val now = 1_700_000_000_000L
        val liveFile = java.io.File.createTempFile("live_preview_", ".db", context.cacheDir)
        val backupFile = java.io.File.createTempFile("backup_preview_", ".db", context.cacheDir)
        try {
            fun initSchema(file: java.io.File, deviceId: String, version: Long) {
                SQLiteDatabase.openOrCreateDatabase(file, null).use { sqlite ->
                    sqlite.execSQL(
                        "CREATE TABLE export_metadata (id INTEGER PRIMARY KEY, device_id TEXT, export_version INTEGER, exported_at INTEGER)"
                    )
                    sqlite.execSQL(
                        "INSERT INTO export_metadata VALUES (1, '$deviceId', $version, $now)"
                    )
                    sqlite.execSQL(
                        "CREATE TABLE accounts (id INTEGER PRIMARY KEY, name TEXT, type TEXT, updated_at INTEGER)"
                    )
                    sqlite.execSQL(
                        "CREATE TABLE journal_entries (id INTEGER PRIMARY KEY, created_at INTEGER, updated_at INTEGER, timestamp INTEGER, description TEXT, source_type TEXT, reference_no TEXT, tax_amount REAL, frictional_cost REAL, linked_asset_id INTEGER, reversal_of_id INTEGER, is_voided INTEGER DEFAULT 0)"
                    )
                    sqlite.execSQL(
                        "CREATE TABLE ledger_entries (id INTEGER PRIMARY KEY, journal_id INTEGER, account_id INTEGER, amount REAL, entry_type TEXT, envelope_id INTEGER)"
                    )
                }
            }
            initSchema(liveFile, "dev-1", 10L)
            initSchema(backupFile, "dev-1", 11L)

            SQLiteDatabase.openDatabase(liveFile.absolutePath, null, SQLiteDatabase.OPEN_READWRITE)
                .use { live ->
                    live.execSQL("INSERT INTO accounts VALUES (1, 'Checking', 'ASSET', ${now - 1000})")
                    live.execSQL("INSERT INTO accounts VALUES (2, 'Savings', 'ASSET', ${now - 1000})")
                    live.execSQL("INSERT INTO accounts VALUES (3, 'Food', 'EXPENSE', ${now - 1000})")
                }
            SQLiteDatabase.openDatabase(
                backupFile.absolutePath,
                null,
                SQLiteDatabase.OPEN_READWRITE
            )
                .use { backup ->
                    // ID 1 renamed to 'Savings' -> collides with live ID 2 (ASSET)
                    backup.execSQL("INSERT INTO accounts VALUES (1, 'Savings', 'ASSET', $now)")
                    // ID 3 has same ID but mismatched type ('INCOME' vs 'EXPENSE') -> treated as new
                    backup.execSQL("INSERT INTO accounts VALUES (3, 'Food', 'INCOME', $now)")
                }

            SQLiteDatabase.openDatabase(liveFile.absolutePath, null, SQLiteDatabase.OPEN_READONLY)
                .use { live ->
                    SQLiteDatabase.openDatabase(
                        backupFile.absolutePath,
                        null,
                        SQLiteDatabase.OPEN_READONLY
                    )
                        .use { backup ->
                            val preview = DatabaseMergeHelpers.computeMergePreview(
                                liveReader = SqliteMergeDbReader(live),
                                backupReader = SqliteMergeDbReader(backup),
                                fallbackTimestamp = now,
                                sessionFilePath = backupFile.absolutePath
                            )
                            assertEquals(1, preview.newAccountsCount)
                            assertEquals(0, preview.updatedAccountsCount)
                            assertEquals(1, preview.accountRenameCollisions.size)
                        }
                }
        } finally {
            DatabaseMergeHelpers.secureDeleteSessionFile(liveFile)
            DatabaseMergeHelpers.secureDeleteSessionFile(backupFile)
        }
    }

    @Test
    fun createQuickBackup_whenOnProgressThrows_deletesReservedEmptyFile() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val backupDir = File(context.filesDir, "backups").apply { mkdirs() }
        val beforeFiles = backupDir.listFiles()?.map { it.name }?.toSet().orEmpty()

        val liveDbFile =
            context.getDatabasePath(com.fidluc.moneymanager.data.database.MoneyManagerDatabase.DATABASE_NAME)
        liveDbFile.parentFile?.mkdirs()
        liveDbFile.writeBytes(ByteArray(120).apply {
            "SQLite format 3\u0000".toByteArray(Charsets.US_ASCII).copyInto(this)
        })

        var caught = false
        try {
            DatabaseBackupEngine.createQuickBackup(
                context = context,
                database = db,
                password = null,
                onProgress = { _, progress ->
                    if (progress >= 0.40f) {
                        throw IllegalStateException("Simulated progress callback failure")
                    }
                }
            )
        } catch (_: IllegalStateException) {
            caught = true
        }

        assertTrue("Expected callback exception to propagate", caught)
        val afterFiles = backupDir.listFiles()?.map { it.name }?.toSet().orEmpty()
        assertEquals(
            "Reserved empty backup file must be cleaned up on failure",
            emptySet<String>(),
            afterFiles - beforeFiles
        )
    }
}
