package com.fidluc.moneymanager.core.data.portability

import android.content.Context
import androidx.room.withTransaction
import androidx.sqlite.db.SupportSQLiteDatabase
import com.fidluc.moneymanager.core.utils.AppLogger
import com.fidluc.moneymanager.data.database.MoneyManagerDatabase
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.JournalEntryEntity
import com.fidluc.moneymanager.data.database.entity.LedgerEntryEntity
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.EntryType
import com.fidluc.moneymanager.data.database.model.SourceType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import kotlin.math.abs

/**
 * Hot SQLite ATTACH diff-and-merge engine for combining an external backup archive
 * into the live Room database without an app restart.
 */
internal object DatabaseMergeEngine {

    private const val TAG = "DatabaseMergeEngine"
    private const val MERGE_BATCH_SIZE = 250

    suspend fun mergeDatabaseFromStream(
        context: Context,
        database: MoneyManagerDatabase,
        inputStream: InputStream,
        password: String? = null,
        onProgress: ((step: String, progress: Float) -> Unit)? = null
    ): DatabaseMergeResult = withContext(Dispatchers.IO) {
        val preview = prepareMergePreview(
            context = context,
            database = database,
            inputStream = inputStream,
            password = password,
            onProgress = onProgress
        )
        try {
            commitPreparedMerge(database = database, preview = preview, onProgress = onProgress)
        } catch (e: Exception) {
            cancelPreparedMerge(preview)
            throw e
        }
    }

    /**
     * Stage 1 (O(1) memory): Buffers/decrypts candidate `.db` once, validates integrity,
     * attaches `backup_db` read-only to compute SQL aggregate counts & export_version relation,
     * then detaches while keeping the prepared temp file until user confirms or cancels.
     */
    suspend fun prepareMergePreview(
        context: Context,
        database: MoneyManagerDatabase,
        inputStream: InputStream,
        password: String? = null,
        onProgress: ((step: String, progress: Float) -> Unit)? = null
    ): DatabaseMergePreview = withContext(Dispatchers.IO) {
        onProgress?.invoke("Buffering candidate file...", 0.10f)
        val tempCandidateFile =
            File(context.cacheDir, "incoming_merge_candidate_${System.currentTimeMillis()}.db")
        FileOutputStream(tempCandidateFile).use { out ->
            inputStream.copyTo(out, BackupCryptoHelper.BUFFER_SIZE)
        }

        if (tempCandidateFile.length() < 32) {
            tempCandidateFile.delete()
            throw IllegalArgumentException("The selected backup file is empty or invalid.")
        }

        val workingSqliteFile = prepareCandidateSqlite(
            context = context,
            tempCandidateFile = tempCandidateFile,
            password = password,
            onProgress = onProgress
        )

        try {
            onProgress?.invoke("Validating SQLite integrity...", 0.50f)
            if (!BackupSqliteValidator.isSQLiteHeaderValid(workingSqliteFile)) {
                throw IllegalArgumentException("The selected file is not a valid SQLite database.")
            }

            val (isIntegrityValid, integrityReason) = BackupSqliteValidator.verifyDatabaseIntegrity(
                workingSqliteFile
            )
            if (!isIntegrityValid) {
                throw IllegalArgumentException("Database verification failed: $integrityReason")
            }

            val archiveFy = BackupSqliteValidator.checkIsFiscalYearArchive(workingSqliteFile)
            if (archiveFy != null) {
                throw IllegalArgumentException(
                    "This file is a Fiscal Year Audit Archive (FY $archiveFy). Merging archived FYs into live books is disabled to prevent balance double-counting; open it in the Read-Only Audit Archive Viewer instead."
                )
            }

            val sdb = database.openHelper.writableDatabase
            val escapedPath = workingSqliteFile.absolutePath.replace("'", "''")
            onProgress?.invoke("Comparing snapshot versions & diffing...", 0.70f)
            sdb.execSQL("ATTACH DATABASE '$escapedPath' AS backup_db;")
            try {
                computeMergePreview(
                    sdb,
                    workingSqliteFile.lastModified(),
                    workingSqliteFile.absolutePath
                )
            } finally {
                detachQuietly(sdb)
            }
        } catch (e: Exception) {
            secureDeleteSessionFile(workingSqliteFile)
            throw e
        }
    }

    /**
     * Stage 2: Re-attaches the already-validated temp SQLite file and executes the merge
     * in 250-row chunks inside a single atomic Room transaction, then wipes the temp file.
     */
    suspend fun commitPreparedMerge(
        database: MoneyManagerDatabase,
        preview: DatabaseMergePreview,
        onProgress: ((step: String, progress: Float) -> Unit)? = null
    ): DatabaseMergeResult = withContext(Dispatchers.IO) {
        val workingSqliteFile = File(preview.sessionFilePath)
        if (!workingSqliteFile.exists()) {
            throw IllegalStateException("Prepared merge session expired. Please select the backup file again.")
        }

        val sdb = database.openHelper.writableDatabase
        val escapedPath = workingSqliteFile.absolutePath.replace("'", "''")
        onProgress?.invoke("Attaching verified snapshot for merge...", 0.75f)
        sdb.execSQL("ATTACH DATABASE '$escapedPath' AS backup_db;")

        try {
            onProgress?.invoke("Reconciling accounts & updated_at...", 0.80f)
            var newAccountsCreated = 0
            var updatedAccountsCount = 0
            var transactionsImported = 0
            var updatedTransactionsCount = 0
            var duplicatesSkipped = 0

            database.withTransaction {
                val accountReconcile = reconcileAccounts(database, sdb, preview.isSameDevice)
                newAccountsCreated = accountReconcile.newAccountsCount
                updatedAccountsCount = accountReconcile.updatedAccountsCount

                updatedTransactionsCount = updateModifiedJournals(sdb, preview.isSameDevice)

                onProgress?.invoke("Analyzing missing transactions...", 0.85f)
                val (missingJournalIds, skippedCount) = diffMissingJournalIds(
                    sdb,
                    preview.isSameDevice
                )
                duplicatesSkipped = (skippedCount - updatedTransactionsCount).coerceAtLeast(0)

                onProgress?.invoke("Importing ${missingJournalIds.size} transactions...", 0.92f)
                transactionsImported = importMissingJournals(
                    database = database,
                    sdb = sdb,
                    missingJournalIds = missingJournalIds,
                    backupToLiveAccountIdMap = accountReconcile.backupToLiveAccountIdMap
                )
            }

            onProgress?.invoke("Merge complete!", 1.0f)
            DatabaseMergeResult(
                isSuccess = true,
                importedTransactionsCount = transactionsImported,
                updatedTransactionsCount = updatedTransactionsCount,
                skippedDuplicatesCount = duplicatesSkipped,
                newAccountsCount = newAccountsCreated,
                updatedAccountsCount = updatedAccountsCount,
                message = "Merge complete: $transactionsImported new tx, $updatedTransactionsCount updated tx, $newAccountsCreated new accounts, $updatedAccountsCount updated accounts, $duplicatesSkipped skipped."
            )
        } finally {
            cleanupMergeSession(sdb, workingSqliteFile)
        }
    }

    /**
     * Cancels a pending merge preview and securely wipes its decrypted temp file.
     */
    suspend fun cancelPreparedMerge(preview: DatabaseMergePreview) = withContext(Dispatchers.IO) {
        secureDeleteSessionFile(File(preview.sessionFilePath))
    }

    private fun computeMergePreview(
        sdb: SupportSQLiteDatabase,
        fallbackTimestamp: Long,
        sessionFilePath: String
    ): DatabaseMergePreview {
        var liveVersion = 0L
        var liveDeviceId: String? = null
        if (tableExists(sdb, "main", "export_metadata")) {
            sdb.query("SELECT device_id, export_version FROM main.export_metadata WHERE id = 1 LIMIT 1")
                .use { c ->
                    if (c.moveToFirst()) {
                        liveDeviceId = if (!c.isNull(0)) c.getString(0) else null
                        liveVersion = if (!c.isNull(1)) c.getLong(1) else 0L
                    }
                }
        }

        val hasBackupMeta = tableExists(sdb, "backup_db", "export_metadata")
        var backupVersion = 0L
        var backupDeviceId: String? = null
        var backupExportedAt = fallbackTimestamp
        if (hasBackupMeta) {
            sdb.query("SELECT device_id, export_version, exported_at FROM backup_db.export_metadata WHERE id = 1 LIMIT 1")
                .use { c ->
                    if (c.moveToFirst()) {
                        backupDeviceId = if (!c.isNull(0)) c.getString(0) else null
                        backupVersion = if (!c.isNull(1)) c.getLong(1) else 0L
                        if (!c.isNull(2) && c.getLong(2) > 0L) backupExportedAt = c.getLong(2)
                    }
                }
        }

        val isSameDevice = !backupDeviceId.isNullOrBlank() && backupDeviceId == liveDeviceId
        val versionRelation = when {
            !hasBackupMeta || backupVersion == 0L -> BackupVersionRelation.LEGACY_UNVERSIONED
            !isSameDevice && !liveDeviceId.isNullOrBlank() -> BackupVersionRelation.DIFFERENT_DEVICE
            backupVersion == liveVersion -> BackupVersionRelation.SAME_SNAPSHOT
            backupVersion < liveVersion -> BackupVersionRelation.OLDER_BACKUP
            else -> BackupVersionRelation.NEWER_BACKUP
        }

        val (newAccountsCount, updatedAccountsCount) = if (isSameDevice) {
            val newAcc = querySingleInt(
                sdb,
                """
                SELECT COUNT(*) FROM backup_db.accounts b
                WHERE NOT EXISTS (
                    SELECT 1 FROM main.accounts m
                    WHERE m.id = b.id
                       OR (LOWER(TRIM(m.name)) = LOWER(TRIM(b.name)) AND m.type = b.type)
                );
                """.trimIndent()
            )
            val updAcc = querySingleInt(
                sdb,
                """
                SELECT COUNT(*) FROM backup_db.accounts b
                INNER JOIN main.accounts m ON (
                    m.id = b.id
                    OR (LOWER(TRIM(m.name)) = LOWER(TRIM(b.name)) AND m.type = b.type)
                )
                WHERE COALESCE(b.updated_at, 0) > COALESCE(m.updated_at, 0);
                """.trimIndent()
            )
            newAcc to updAcc
        } else {
            val newAcc = querySingleInt(
                sdb,
                """
                SELECT COUNT(*) FROM backup_db.accounts b
                WHERE NOT EXISTS (
                    SELECT 1 FROM main.accounts m
                    WHERE LOWER(TRIM(m.name)) = LOWER(TRIM(b.name)) AND m.type = b.type
                );
                """.trimIndent()
            )
            val updAcc = querySingleInt(
                sdb,
                """
                SELECT COUNT(*) FROM backup_db.accounts b
                INNER JOIN main.accounts m
                  ON LOWER(TRIM(m.name)) = LOWER(TRIM(b.name)) AND m.type = b.type
                WHERE COALESCE(b.updated_at, 0) > COALESCE(m.updated_at, 0);
                """.trimIndent()
            )
            newAcc to updAcc
        }

        val totalBackupTx = querySingleInt(sdb, "SELECT COUNT(*) FROM backup_db.journal_entries;")
        val updatedTxCount = if (isSameDevice) {
            querySingleInt(
                sdb,
                """
                SELECT COUNT(*) FROM backup_db.journal_entries b
                INNER JOIN main.journal_entries m
                  ON m.id = b.id AND m.created_at = b.created_at
                WHERE COALESCE(b.updated_at, 0) > COALESCE(m.updated_at, 0);
                """.trimIndent()
            )
        } else 0

        val newTxCount = if (isSameDevice) {
            querySingleInt(
                sdb,
                """
                SELECT COUNT(*) FROM backup_db.journal_entries b
                WHERE NOT EXISTS (
                    SELECT 1 FROM main.journal_entries m
                    WHERE (m.id = b.id AND m.created_at = b.created_at)
                       OR (
                           m.timestamp = b.timestamp
                           AND m.description = b.description
                           AND ABS(m.tax_amount - b.tax_amount) < 0.001
                           AND ABS(m.frictional_cost - b.frictional_cost) < 0.001
                       )
                );
                """.trimIndent()
            )
        } else {
            querySingleInt(
                sdb,
                """
                SELECT COUNT(*) FROM backup_db.journal_entries b
                WHERE NOT EXISTS (
                    SELECT 1 FROM main.journal_entries m
                    WHERE m.timestamp = b.timestamp
                      AND m.description = b.description
                      AND ABS(m.tax_amount - b.tax_amount) < 0.001
                      AND ABS(m.frictional_cost - b.frictional_cost) < 0.001
                );
                """.trimIndent()
            )
        }

        val duplicateTxCount = (totalBackupTx - newTxCount - updatedTxCount).coerceAtLeast(0)
        return DatabaseMergePreview(
            sessionFilePath = sessionFilePath,
            liveExportVersion = liveVersion,
            backupExportVersion = backupVersion,
            backupExportedAt = backupExportedAt,
            isSameDevice = isSameDevice,
            versionRelation = versionRelation,
            newAccountsCount = newAccountsCount,
            updatedAccountsCount = updatedAccountsCount,
            newTransactionsCount = newTxCount,
            updatedTransactionsCount = updatedTxCount,
            duplicateTransactionsCount = duplicateTxCount
        )
    }

    private fun tableExists(
        sdb: SupportSQLiteDatabase,
        dbAlias: String,
        tableName: String
    ): Boolean {
        sdb.query(
            "SELECT 1 FROM $dbAlias.sqlite_master WHERE type='table' AND name=? LIMIT 1;",
            arrayOf(tableName)
        ).use { c ->
            return c.moveToFirst()
        }
    }

    private fun querySingleInt(sdb: SupportSQLiteDatabase, sql: String): Int {
        sdb.query(sql).use { c ->
            return if (c.moveToFirst()) c.getInt(0) else 0
        }
    }

    private fun detachQuietly(sdb: SupportSQLiteDatabase) {
        try {
            sdb.execSQL("DETACH DATABASE backup_db;")
        } catch (e: Exception) {
            AppLogger.w(TAG, "Error detaching backup_db: ${e.message}")
        }
    }

    private fun prepareCandidateSqlite(
        context: Context,
        tempCandidateFile: File,
        password: String?,
        onProgress: ((step: String, progress: Float) -> Unit)?
    ): File {
        if (!BackupCryptoHelper.isEncryptedArchive(tempCandidateFile)) {
            return tempCandidateFile
        }
        if (password.isNullOrBlank()) {
            tempCandidateFile.delete()
            throw IllegalArgumentException("This backup is encrypted with AES-256-GCM. Please enter the password to merge.")
        }
        onProgress?.invoke("Decrypting backup with AES-256-GCM...", 0.25f)
        val decryptedFile = File(context.cacheDir, "decrypted_merge_candidate.db")
        try {
            FileInputStream(tempCandidateFile).use { inStream ->
                FileOutputStream(decryptedFile).use { outStream ->
                    BackupCryptoHelper.decryptStream(
                        inputStream = inStream,
                        outputStream = outStream,
                        password = password,
                        totalBytes = tempCandidateFile.length(),
                        onProgress = { p ->
                            onProgress?.invoke("Decrypting...", 0.25f + (p * 0.20f))
                        }
                    )
                }
            }
        } catch (e: Exception) {
            tempCandidateFile.delete()
            BackupCryptoHelper.secureWipeAndDelete(decryptedFile)
            throw IllegalArgumentException(
                "Decryption failed. Incorrect password or corrupted file.",
                e
            )
        }
        tempCandidateFile.delete()
        return decryptedFile
    }

    private data class AccountReconcileResult(
        val backupToLiveAccountIdMap: Map<Long, Long>,
        val newAccountsCount: Int,
        val updatedAccountsCount: Int
    )

    private suspend fun reconcileAccounts(
        database: MoneyManagerDatabase,
        sdb: SupportSQLiteDatabase,
        isSameDevice: Boolean
    ): AccountReconcileResult {
        val liveAccountMap = mutableMapOf<Pair<String, AccountType>, Pair<Long, Long>>()
        val liveAccountById = mutableMapOf<Long, Pair<AccountType, Long>>()
        sdb.query("SELECT id, name, type, updated_at FROM accounts;").use { cursor ->
            val idIdx = cursor.getColumnIndexOrThrow("id")
            val nameIdx = cursor.getColumnIndexOrThrow("name")
            val typeIdx = cursor.getColumnIndexOrThrow("type")
            val updatedIdx = cursor.getColumnIndexOrThrow("updated_at")
            while (cursor.moveToNext()) {
                val id = cursor.getLong(idIdx)
                val name = cursor.getString(nameIdx).trim().lowercase()
                val type = parseAccountType(cursor.getString(typeIdx))
                val updatedAt = if (!cursor.isNull(updatedIdx)) cursor.getLong(updatedIdx) else 0L
                liveAccountMap[Pair(name, type)] = id to updatedAt
                if (isSameDevice) {
                    liveAccountById[id] = type to updatedAt
                }
            }
        }

        val backupToLiveAccountIdMap = mutableMapOf<Long, Long>()
        val missingAccountsToInsert = mutableListOf<AccountEntity>()
        var updatedAccountsCount = 0

        sdb.query(
            "SELECT id, name, type, sub_type, currency, is_active, notes, credit_limit, billing_cycle_day, include_in_net_worth, display_percentage, updated_at FROM backup_db.accounts;"
        ).use { cursor ->
            val idIdx = cursor.getColumnIndexOrThrow("id")
            val nameIdx = cursor.getColumnIndexOrThrow("name")
            val typeIdx = cursor.getColumnIndexOrThrow("type")
            val subTypeIdx = cursor.getColumnIndexOrThrow("sub_type")
            val currIdx = cursor.getColumnIndexOrThrow("currency")
            val activeIdx = cursor.getColumnIndexOrThrow("is_active")
            val notesIdx = cursor.getColumnIndexOrThrow("notes")
            val creditLimitIdx = cursor.getColumnIndexOrThrow("credit_limit")
            val billingCycleIdx = cursor.getColumnIndexOrThrow("billing_cycle_day")
            val netWorthIdx = cursor.getColumnIndexOrThrow("include_in_net_worth")
            val dispPercIdx = cursor.getColumnIndexOrThrow("display_percentage")
            val updatedIdx = cursor.getColumnIndexOrThrow("updated_at")

            while (cursor.moveToNext()) {
                val backupId = cursor.getLong(idIdx)
                val name = cursor.getString(nameIdx)
                val type = parseAccountType(cursor.getString(typeIdx))
                val key = Pair(name.trim().lowercase(), type)
                val backupUpdatedAt =
                    if (!cursor.isNull(updatedIdx)) cursor.getLong(updatedIdx) else 0L

                val matchedById =
                    if (isSameDevice) liveAccountById[backupId]?.takeIf { it.first == type } else null
                val existingLive = if (matchedById != null) {
                    backupId to matchedById.second
                } else {
                    liveAccountMap[key]
                }

                if (existingLive != null) {
                    val (existingLiveId, liveUpdatedAt) = existingLive
                    backupToLiveAccountIdMap[backupId] = existingLiveId
                    if (backupUpdatedAt > liveUpdatedAt) {
                        val isActive =
                            if (cursor.isNull(activeIdx) || cursor.getInt(activeIdx) == 1) 1 else 0
                        val notes = if (!cursor.isNull(notesIdx)) cursor.getString(notesIdx) else ""
                        val creditLimit =
                            if (!cursor.isNull(creditLimitIdx)) cursor.getDouble(creditLimitIdx) else 0.0
                        val billingCycleDay =
                            if (!cursor.isNull(billingCycleIdx)) cursor.getInt(billingCycleIdx) else 0
                        val includeInNetWorth =
                            if (cursor.isNull(netWorthIdx) || cursor.getInt(netWorthIdx) == 1) 1 else 0
                        val displayPercentage =
                            if (!cursor.isNull(dispPercIdx)) cursor.getDouble(dispPercIdx) else 100.0
                        sdb.execSQL(
                            "UPDATE accounts SET name = ?, is_active = ?, notes = ?, credit_limit = ?, billing_cycle_day = ?, include_in_net_worth = ?, display_percentage = ?, updated_at = ? WHERE id = ?",
                            arrayOf<Any>(
                                name,
                                isActive,
                                notes,
                                creditLimit,
                                billingCycleDay,
                                includeInNetWorth,
                                displayPercentage,
                                backupUpdatedAt,
                                existingLiveId
                            )
                        )
                        liveAccountMap[key] = existingLiveId to backupUpdatedAt
                        if (isSameDevice) liveAccountById[existingLiveId] = type to backupUpdatedAt
                        updatedAccountsCount++
                    }
                } else {
                    val subType = try {
                        AccountSubType.valueOf(cursor.getString(subTypeIdx))
                    } catch (_: Exception) {
                        when (type) {
                            AccountType.ASSET -> AccountSubType.CASH
                            AccountType.LIABILITY -> AccountSubType.LOAN
                            AccountType.INCOME -> AccountSubType.INCOME_CATEGORY
                            else -> AccountSubType.EXPENSE_CATEGORY
                        }
                    }
                    missingAccountsToInsert.add(
                        AccountEntity(
                            id = 0,
                            parentId = null,
                            name = name,
                            type = type,
                            subType = subType,
                            currency = if (!cursor.isNull(currIdx)) cursor.getString(currIdx) else "INR",
                            isActive = cursor.isNull(activeIdx) || cursor.getInt(activeIdx) == 1,
                            notes = if (!cursor.isNull(notesIdx)) cursor.getString(notesIdx) else "",
                            creditLimit = if (!cursor.isNull(creditLimitIdx)) cursor.getDouble(
                                creditLimitIdx
                            ) else 0.0,
                            billingCycleDay = if (!cursor.isNull(billingCycleIdx)) cursor.getInt(
                                billingCycleIdx
                            ) else 0,
                            includeInNetWorth = cursor.isNull(netWorthIdx) || cursor.getInt(
                                netWorthIdx
                            ) == 1,
                            displayPercentage = if (!cursor.isNull(dispPercIdx)) cursor.getDouble(
                                dispPercIdx
                            ) else 100.0,
                            updatedAt = if (backupUpdatedAt > 0L) backupUpdatedAt else System.currentTimeMillis()
                        )
                    )
                }
            }
        }

        var newAccountsCreated = 0
        for (missingAccount in missingAccountsToInsert) {
            val insertedId = database.accountDao().insertAccount(missingAccount)
            val key = Pair(missingAccount.name.trim().lowercase(), missingAccount.type)
            liveAccountMap[key] = insertedId to missingAccount.updatedAt
            newAccountsCreated++
        }

        sdb.query("SELECT id, name, type FROM backup_db.accounts;").use { cursor ->
            val idIdx = cursor.getColumnIndexOrThrow("id")
            val nameIdx = cursor.getColumnIndexOrThrow("name")
            val typeIdx = cursor.getColumnIndexOrThrow("type")
            while (cursor.moveToNext()) {
                val backupId = cursor.getLong(idIdx)
                if (!backupToLiveAccountIdMap.containsKey(backupId)) {
                    val name = cursor.getString(nameIdx).trim().lowercase()
                    val type = parseAccountType(cursor.getString(typeIdx))
                    liveAccountMap[Pair(name, type)]?.let { (liveId, _) ->
                        backupToLiveAccountIdMap[backupId] = liveId
                    }
                }
            }
        }

        return AccountReconcileResult(
            backupToLiveAccountIdMap,
            newAccountsCreated,
            updatedAccountsCount
        )
    }

    private fun updateModifiedJournals(sdb: SupportSQLiteDatabase, isSameDevice: Boolean): Int {
        if (!isSameDevice) return 0
        var updatedCount = 0
        val query = """
            SELECT b.id, b.description, b.reference_no, b.is_voided, b.updated_at
            FROM backup_db.journal_entries b
            INNER JOIN main.journal_entries m
              ON m.id = b.id AND m.created_at = b.created_at
            WHERE COALESCE(b.updated_at, 0) > COALESCE(m.updated_at, 0);
        """.trimIndent()
        sdb.query(query).use { cursor ->
            val idIdx = cursor.getColumnIndexOrThrow("id")
            val descIdx = cursor.getColumnIndexOrThrow("description")
            val refIdx = cursor.getColumnIndexOrThrow("reference_no")
            val voidIdx = cursor.getColumnIndexOrThrow("is_voided")
            val updIdx = cursor.getColumnIndexOrThrow("updated_at")
            while (cursor.moveToNext()) {
                val id = cursor.getLong(idIdx)
                val desc = cursor.getString(descIdx)
                val refNo = if (!cursor.isNull(refIdx)) cursor.getString(refIdx) else ""
                val isVoided = cursor.getInt(voidIdx)
                val updatedAt = cursor.getLong(updIdx)
                sdb.execSQL(
                    "UPDATE journal_entries SET description = ?, reference_no = ?, is_voided = ?, updated_at = ? WHERE id = ?",
                    arrayOf<Any>(desc, refNo, isVoided, updatedAt, id)
                )
                try {
                    sdb.execSQL(
                        "INSERT OR REPLACE INTO transactions_fts (rowid, description, reference_no, notes) VALUES (?, ?, ?, ?);",
                        arrayOf<Any>(id, desc, refNo, "")
                    )
                } catch (_: Exception) {
                }
                updatedCount++
            }
        }
        return updatedCount
    }

    private fun diffMissingJournalIds(
        sdb: SupportSQLiteDatabase,
        isSameDevice: Boolean
    ): Pair<List<Long>, Int> {
        var totalCandidateJournals = 0
        sdb.query("SELECT count(*) FROM backup_db.journal_entries;").use {
            if (it.moveToFirst()) totalCandidateJournals = it.getInt(0)
        }

        val missingJournalIds = mutableListOf<Long>()
        val diffQuery = if (isSameDevice) {
            """
            SELECT b.id FROM backup_db.journal_entries b
            WHERE NOT EXISTS (
                SELECT 1 FROM main.journal_entries m
                WHERE (m.id = b.id AND m.created_at = b.created_at)
                   OR (
                       m.timestamp = b.timestamp
                       AND m.description = b.description
                       AND ABS(m.tax_amount - b.tax_amount) < 0.001
                       AND ABS(m.frictional_cost - b.frictional_cost) < 0.001
                   )
            );
            """.trimIndent()
        } else {
            """
            SELECT b.id FROM backup_db.journal_entries b
            WHERE NOT EXISTS (
                SELECT 1 FROM main.journal_entries m
                WHERE m.timestamp = b.timestamp 
                  AND m.description = b.description
                  AND ABS(m.tax_amount - b.tax_amount) < 0.001
                  AND ABS(m.frictional_cost - b.frictional_cost) < 0.001
            );
            """.trimIndent()
        }

        sdb.query(diffQuery).use { cursor ->
            while (cursor.moveToNext()) {
                missingJournalIds.add(cursor.getLong(0))
            }
        }

        val duplicatesSkipped = totalCandidateJournals - missingJournalIds.size
        return Pair(missingJournalIds, duplicatesSkipped)
    }

    private suspend fun importMissingJournals(
        database: MoneyManagerDatabase,
        sdb: SupportSQLiteDatabase,
        missingJournalIds: List<Long>,
        backupToLiveAccountIdMap: Map<Long, Long>
    ): Int {
        var transactionsImported = 0
        for (chunk in missingJournalIds.chunked(MERGE_BATCH_SIZE)) {
            val placeholders = chunk.joinToString(",") { "?" }
            val args = chunk.map { it.toString() }.toTypedArray()

            val chunkJournals = mutableMapOf<Long, JournalEntryEntity>()
            sdb.query(
                "SELECT id, timestamp, description, reference_no, source_type, is_voided, tax_amount, frictional_cost, created_at FROM backup_db.journal_entries WHERE id IN ($placeholders);",
                args
            ).use { cursor ->
                val idIdx = cursor.getColumnIndexOrThrow("id")
                val tsIdx = cursor.getColumnIndexOrThrow("timestamp")
                val descIdx = cursor.getColumnIndexOrThrow("description")
                val refNoIdx = cursor.getColumnIndexOrThrow("reference_no")
                val srcIdx = cursor.getColumnIndexOrThrow("source_type")
                val voidIdx = cursor.getColumnIndexOrThrow("is_voided")
                val taxIdx = cursor.getColumnIndexOrThrow("tax_amount")
                val costIdx = cursor.getColumnIndexOrThrow("frictional_cost")
                val crAtIdx = cursor.getColumnIndexOrThrow("created_at")

                while (cursor.moveToNext()) {
                    val candId = cursor.getLong(idIdx)
                    val srcType = try {
                        SourceType.valueOf(cursor.getString(srcIdx))
                    } catch (_: Exception) {
                        SourceType.MANUAL
                    }
                    chunkJournals[candId] = JournalEntryEntity(
                        id = 0,
                        timestamp = cursor.getLong(tsIdx),
                        description = cursor.getString(descIdx),
                        referenceNo = cursor.getString(refNoIdx),
                        sourceType = srcType,
                        isVoided = cursor.getInt(voidIdx) == 1,
                        reversalOfId = null,
                        importBatchId = null,
                        linkedAssetId = null,
                        taxAmount = cursor.getDouble(taxIdx),
                        frictionalCost = cursor.getDouble(costIdx),
                        createdAt = cursor.getLong(crAtIdx)
                    )
                }
            }

            val chunkLegs = mutableMapOf<Long, MutableList<LedgerEntryEntity>>()
            val backupLegsCountMap = mutableMapOf<Long, Int>()
            sdb.query(
                "SELECT id, journal_id, account_id, amount, entry_type, currency, exchange_rate, notes FROM backup_db.ledger_entries WHERE journal_id IN ($placeholders);",
                args
            ).use { cursor ->
                val jIdIdx = cursor.getColumnIndexOrThrow("journal_id")
                val accIdx = cursor.getColumnIndexOrThrow("account_id")
                val amtIdx = cursor.getColumnIndexOrThrow("amount")
                val typeIdx = cursor.getColumnIndexOrThrow("entry_type")
                val currIdx = cursor.getColumnIndexOrThrow("currency")
                val rateIdx = cursor.getColumnIndexOrThrow("exchange_rate")
                val notesIdx = cursor.getColumnIndexOrThrow("notes")

                while (cursor.moveToNext()) {
                    val jId = cursor.getLong(jIdIdx)
                    backupLegsCountMap[jId] = (backupLegsCountMap[jId] ?: 0) + 1
                    val liveAccId = backupToLiveAccountIdMap[cursor.getLong(accIdx)]
                    if (liveAccId != null) {
                        val eType = try {
                            EntryType.valueOf(cursor.getString(typeIdx))
                        } catch (_: Exception) {
                            EntryType.DEBIT
                        }
                        chunkLegs.getOrPut(jId) { mutableListOf() }.add(
                            LedgerEntryEntity(
                                id = 0,
                                journalId = 0,
                                accountId = liveAccId,
                                envelopeId = null,
                                amount = cursor.getDouble(amtIdx),
                                entryType = eType,
                                currency = if (!cursor.isNull(currIdx)) cursor.getString(currIdx) else "INR",
                                exchangeRate = if (!cursor.isNull(rateIdx)) cursor.getDouble(rateIdx) else 1.0,
                                notes = if (!cursor.isNull(notesIdx)) cursor.getString(notesIdx) else ""
                            )
                        )
                    }
                }
            }

            for (candidateJournalId in chunk) {
                val journal = chunkJournals[candidateJournalId] ?: continue
                val candidateLegs = chunkLegs[candidateJournalId] ?: emptyList()
                val backupLegsCount = backupLegsCountMap[candidateJournalId] ?: 0

                var totalDebits = 0.0
                var totalCredits = 0.0
                for (leg in candidateLegs) {
                    when (leg.entryType) {
                        EntryType.DEBIT -> totalDebits += leg.amount
                        EntryType.CREDIT -> totalCredits += leg.amount
                    }
                }

                val isBalanced = candidateLegs.size == backupLegsCount &&
                        candidateLegs.isNotEmpty() &&
                        abs(totalDebits - totalCredits) < 0.0001

                if (isBalanced) {
                    val newJournalId = database.ledgerDao().insertJournalEntry(journal)
                    val legsWithJournalId = candidateLegs.map { it.copy(journalId = newJournalId) }
                    database.ledgerDao().insertLedgerEntries(legsWithJournalId)
                    try {
                        sdb.execSQL(
                            "INSERT OR REPLACE INTO transactions_fts (rowid, description, reference_no, notes) VALUES (?, ?, ?, ?);",
                            arrayOf<Any>(newJournalId, journal.description, journal.referenceNo, "")
                        )
                    } catch (_: Exception) {
                    }
                    transactionsImported++
                }
            }
        }
        return transactionsImported
    }

    private fun parseAccountType(rawType: String): AccountType {
        return try {
            AccountType.valueOf(rawType)
        } catch (_: Exception) {
            AccountType.EXPENSE
        }
    }

    private fun cleanupMergeSession(sdb: SupportSQLiteDatabase, workingSqliteFile: File) {
        detachQuietly(sdb)
        secureDeleteSessionFile(workingSqliteFile)
    }

    private fun secureDeleteSessionFile(workingSqliteFile: File) {
        BackupSqliteValidator.walFileDelete(workingSqliteFile)
        BackupCryptoHelper.secureWipeAndDelete(workingSqliteFile)
        val wal = File("${workingSqliteFile.absolutePath}-wal")
        val shm = File("${workingSqliteFile.absolutePath}-shm")
        if (wal.exists()) {
            BackupCryptoHelper.secureWipeAndDelete(wal)
            BackupSqliteValidator.walFileDelete(wal)
        }
        if (shm.exists()) {
            BackupCryptoHelper.secureWipeAndDelete(shm)
            BackupSqliteValidator.walFileDelete(shm)
        }
    }
}
