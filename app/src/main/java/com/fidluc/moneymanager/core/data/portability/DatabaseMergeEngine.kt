package com.fidluc.moneymanager.core.data.portability

import android.content.Context
import androidx.room.withTransaction
import androidx.sqlite.db.SupportSQLiteDatabase
import com.fidluc.moneymanager.core.data.portability.DatabaseMergeHelpers.areLegsBalanced
import com.fidluc.moneymanager.core.data.portability.DatabaseMergeHelpers.cleanupMergeSession
import com.fidluc.moneymanager.core.data.portability.DatabaseMergeHelpers.detachQuietly
import com.fidluc.moneymanager.core.data.portability.DatabaseMergeHelpers.findJournalsWithUnresolvedEnvelopes
import com.fidluc.moneymanager.core.data.portability.DatabaseMergeHelpers.parseAccountType
import com.fidluc.moneymanager.core.data.portability.DatabaseMergeHelpers.querySingleInt
import com.fidluc.moneymanager.core.data.portability.DatabaseMergeHelpers.readBackupEnvelopeTransactions
import com.fidluc.moneymanager.core.data.portability.DatabaseMergeHelpers.readBackupLedgerLegs
import com.fidluc.moneymanager.core.data.portability.DatabaseMergeHelpers.readLiveEnvelopeIds
import com.fidluc.moneymanager.core.data.portability.DatabaseMergeHelpers.secureDeleteSessionFile
import com.fidluc.moneymanager.core.data.portability.DatabaseMergeHelpers.tableExists
import com.fidluc.moneymanager.data.database.MoneyManagerDatabase
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.JournalEntryEntity
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.SourceType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream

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
                file = workingSqliteFile,
                requireExportMetadata = false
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

                updatedTransactionsCount = updateModifiedJournals(
                    database = database,
                    sdb = sdb,
                    isSameDevice = preview.isSameDevice,
                    backupToLiveAccountIdMap = accountReconcile.backupToLiveAccountIdMap
                )

                onProgress?.invoke("Analyzing missing transactions...", 0.85f)
                val (missingJournalIds, skippedCount) = diffMissingJournalIds(
                    sdb,
                    preview.isSameDevice
                )
                duplicatesSkipped = (skippedCount - updatedTransactionsCount).coerceAtLeast(0)

                onProgress?.invoke("Importing ${missingJournalIds.size} transactions...", 0.92f)
                val (imported, skippedLinked) = importMissingJournals(
                    database = database,
                    sdb = sdb,
                    missingJournalIds = missingJournalIds,
                    isSameDevice = preview.isSameDevice,
                    backupToLiveAccountIdMap = accountReconcile.backupToLiveAccountIdMap
                )
                transactionsImported = imported
                duplicatesSkipped += skippedLinked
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
            "SELECT id, name, type, sub_type, currency, is_active, notes, credit_limit, billing_cycle_day, payment_due_day, include_in_net_worth, display_percentage, updated_at FROM backup_db.accounts;"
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
            val paymentDueIdx = cursor.getColumnIndexOrThrow("payment_due_day")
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
                        val paymentDueDay =
                            if (!cursor.isNull(paymentDueIdx)) cursor.getInt(paymentDueIdx) else 0
                        val includeInNetWorth =
                            if (cursor.isNull(netWorthIdx) || cursor.getInt(netWorthIdx) == 1) 1 else 0
                        val displayPercentage =
                            if (!cursor.isNull(dispPercIdx)) cursor.getDouble(dispPercIdx) else 100.0
                        sdb.execSQL(
                            "UPDATE accounts SET name = ?, is_active = ?, notes = ?, credit_limit = ?, billing_cycle_day = ?, payment_due_day = ?, include_in_net_worth = ?, display_percentage = ?, updated_at = ? WHERE id = ?",
                            arrayOf<Any>(
                                name,
                                isActive,
                                notes,
                                creditLimit,
                                billingCycleDay,
                                paymentDueDay,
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
                            paymentDueDay = if (!cursor.isNull(paymentDueIdx)) cursor.getInt(
                                paymentDueIdx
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

    private suspend fun updateModifiedJournals(
        database: MoneyManagerDatabase,
        sdb: SupportSQLiteDatabase,
        isSameDevice: Boolean,
        backupToLiveAccountIdMap: Map<Long, Long>
    ): Int {
        if (!isSameDevice) return 0
        val modifiedRows = mutableListOf<ModifiedJournalRow>()
        val unsupportedLinkedJournalIds = mutableListOf<Long>()
        val query = """
            SELECT b.id, b.timestamp, b.description, b.reference_no, b.source_type,
                   b.is_voided, b.tax_amount, b.frictional_cost, b.updated_at,
                   b.linked_asset_id AS b_linked_asset_id, m.linked_asset_id AS m_linked_asset_id
            FROM backup_db.journal_entries b
            INNER JOIN main.journal_entries m
              ON m.id = b.id AND m.created_at = b.created_at
            WHERE COALESCE(b.updated_at, 0) > COALESCE(m.updated_at, 0);
        """.trimIndent()
        sdb.query(query).use { cursor ->
            val idIdx = cursor.getColumnIndexOrThrow("id")
            val tsIdx = cursor.getColumnIndexOrThrow("timestamp")
            val descIdx = cursor.getColumnIndexOrThrow("description")
            val refIdx = cursor.getColumnIndexOrThrow("reference_no")
            val srcIdx = cursor.getColumnIndexOrThrow("source_type")
            val voidIdx = cursor.getColumnIndexOrThrow("is_voided")
            val taxIdx = cursor.getColumnIndexOrThrow("tax_amount")
            val costIdx = cursor.getColumnIndexOrThrow("frictional_cost")
            val updIdx = cursor.getColumnIndexOrThrow("updated_at")
            val bLinkedIdx = cursor.getColumnIndexOrThrow("b_linked_asset_id")
            val mLinkedIdx = cursor.getColumnIndexOrThrow("m_linked_asset_id")
            while (cursor.moveToNext()) {
                val id = cursor.getLong(idIdx)
                if (!cursor.isNull(bLinkedIdx) || !cursor.isNull(mLinkedIdx)) {
                    unsupportedLinkedJournalIds.add(id)
                }
                modifiedRows.add(
                    ModifiedJournalRow(
                        id = id,
                        timestamp = cursor.getLong(tsIdx),
                        description = cursor.getString(descIdx),
                        referenceNo = if (!cursor.isNull(refIdx)) cursor.getString(refIdx) else "",
                        sourceType = if (!cursor.isNull(srcIdx)) cursor.getString(srcIdx) else SourceType.MANUAL.name,
                        isVoided = cursor.getInt(voidIdx),
                        taxAmount = cursor.getDouble(taxIdx),
                        frictionalCost = cursor.getDouble(costIdx),
                        updatedAt = cursor.getLong(updIdx)
                    )
                )
            }
        }
        if (unsupportedLinkedJournalIds.isNotEmpty()) {
            throw IllegalStateException(
                "Cannot merge modified linked-asset journal(s) (${
                    unsupportedLinkedJournalIds.joinToString(
                        ", "
                    )
                }): asset capitalization and depreciation schedules must be updated via full restore."
            )
        }
        if (modifiedRows.isEmpty()) return 0

        var updatedCount = 0
        val liveEnvelopeIds = readLiveEnvelopeIds(sdb)
        for (chunk in modifiedRows.chunked(MERGE_BATCH_SIZE)) {
            val chunkIds = chunk.map { it.id }
            val (chunkLegs, backupLegsCountMap) = readBackupLedgerLegs(
                sdb = sdb,
                journalIds = chunkIds,
                backupToLiveAccountIdMap = backupToLiveAccountIdMap,
                isSameDevice = true,
                liveEnvelopeIds = liveEnvelopeIds
            )
            val chunkEnvelopes = readBackupEnvelopeTransactions(
                sdb = sdb,
                journalIds = chunkIds,
                liveEnvelopeIds = liveEnvelopeIds
            )
            val unresolvedEnvelopeJournalIds = findJournalsWithUnresolvedEnvelopes(
                sdb = sdb,
                journalIds = chunkIds,
                liveEnvelopeIds = liveEnvelopeIds
            )

            for (row in chunk) {
                if (row.id in unresolvedEnvelopeJournalIds) continue
                val candidateLegs = chunkLegs[row.id] ?: emptyList()
                val backupLegsCount = backupLegsCountMap[row.id] ?: 0
                if (!areLegsBalanced(candidateLegs, backupLegsCount)) continue

                sdb.execSQL(
                    """
                    UPDATE journal_entries
                    SET timestamp = ?, description = ?, reference_no = ?, source_type = ?,
                        is_voided = ?, tax_amount = ?, frictional_cost = ?, updated_at = ?
                    WHERE id = ?
                    """.trimIndent(),
                    arrayOf<Any>(
                        row.timestamp,
                        row.description,
                        row.referenceNo,
                        row.sourceType,
                        row.isVoided,
                        row.taxAmount,
                        row.frictionalCost,
                        row.updatedAt,
                        row.id
                    )
                )
                sdb.execSQL(
                    "DELETE FROM ledger_entries WHERE journal_id = ?;",
                    arrayOf<Any>(row.id)
                )
                database.ledgerDao().insertLedgerEntries(
                    candidateLegs.map { it.copy(journalId = row.id) }
                )
                database.ledgerDao().deleteEnvelopeTransactionsByJournalId(row.id)
                val candidateEnvelopes = chunkEnvelopes[row.id].orEmpty()
                if (candidateEnvelopes.isNotEmpty()) {
                    database.ledgerDao().insertEnvelopeTransactions(
                        candidateEnvelopes.map { it.copy(journalEntryId = row.id) }
                    )
                }
                try {
                    sdb.execSQL(
                        "INSERT OR REPLACE INTO transactions_fts (rowid, description, reference_no, notes) VALUES (?, ?, ?, ?);",
                        arrayOf<Any>(row.id, row.description, row.referenceNo, "")
                    )
                } catch (_: Exception) {
                }
                updatedCount++
            }
        }
        return updatedCount
    }

    private data class ModifiedJournalRow(
        val id: Long,
        val timestamp: Long,
        val description: String,
        val referenceNo: String,
        val sourceType: String,
        val isVoided: Int,
        val taxAmount: Double,
        val frictionalCost: Double,
        val updatedAt: Long
    )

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
        isSameDevice: Boolean,
        backupToLiveAccountIdMap: Map<Long, Long>
    ): Pair<Int, Int> {
        var transactionsImported = 0
        var skippedLinkedCount = 0
        val backupToLiveJournalIdMap = HashMap<Long, Long>(missingJournalIds.size)
        val liveEnvelopeIds = if (isSameDevice) readLiveEnvelopeIds(sdb) else emptySet()
        for (chunk in missingJournalIds.chunked(MERGE_BATCH_SIZE)) {
            val placeholders = chunk.joinToString(",") { "?" }
            val args = chunk.map { it.toString() }.toTypedArray()

            val chunkJournals = mutableMapOf<Long, JournalEntryEntity>()
            val rawReversalOfIds = mutableMapOf<Long, Long>()
            sdb.query(
                "SELECT id, timestamp, description, reference_no, source_type, is_voided, reversal_of_id, linked_asset_id, tax_amount, frictional_cost, created_at, updated_at FROM backup_db.journal_entries WHERE id IN ($placeholders);",
                args
            ).use { cursor ->
                val idIdx = cursor.getColumnIndexOrThrow("id")
                val tsIdx = cursor.getColumnIndexOrThrow("timestamp")
                val descIdx = cursor.getColumnIndexOrThrow("description")
                val refNoIdx = cursor.getColumnIndexOrThrow("reference_no")
                val srcIdx = cursor.getColumnIndexOrThrow("source_type")
                val voidIdx = cursor.getColumnIndexOrThrow("is_voided")
                val reversalIdx = cursor.getColumnIndexOrThrow("reversal_of_id")
                val linkedAssetIdx = cursor.getColumnIndexOrThrow("linked_asset_id")
                val taxIdx = cursor.getColumnIndexOrThrow("tax_amount")
                val costIdx = cursor.getColumnIndexOrThrow("frictional_cost")
                val crAtIdx = cursor.getColumnIndexOrThrow("created_at")
                val updAtIdx = cursor.getColumnIndexOrThrow("updated_at")

                while (cursor.moveToNext()) {
                    val candId = cursor.getLong(idIdx)
                    if (!cursor.isNull(linkedAssetIdx)) {
                        skippedLinkedCount++
                        continue
                    }
                    val srcType = try {
                        SourceType.valueOf(cursor.getString(srcIdx))
                    } catch (_: Exception) {
                        SourceType.MANUAL
                    }
                    if (!cursor.isNull(reversalIdx)) {
                        rawReversalOfIds[candId] = cursor.getLong(reversalIdx)
                    }
                    val createdAt = cursor.getLong(crAtIdx)
                    val rawUpdatedAt =
                        if (!cursor.isNull(updAtIdx)) cursor.getLong(updAtIdx) else 0L
                    val updatedAt = if (rawUpdatedAt > 0L) rawUpdatedAt else createdAt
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
                        createdAt = createdAt,
                        updatedAt = updatedAt
                    )
                }
            }

            val (chunkLegs, backupLegsCountMap) = readBackupLedgerLegs(
                sdb = sdb,
                journalIds = chunk,
                backupToLiveAccountIdMap = backupToLiveAccountIdMap,
                isSameDevice = isSameDevice,
                liveEnvelopeIds = liveEnvelopeIds
            )
            val chunkEnvelopes = if (isSameDevice) {
                readBackupEnvelopeTransactions(
                    sdb = sdb,
                    journalIds = chunk,
                    liveEnvelopeIds = liveEnvelopeIds
                )
            } else {
                emptyMap()
            }

            for (candidateJournalId in chunk) {
                val baseJournal = chunkJournals[candidateJournalId] ?: continue
                val candidateLegs = chunkLegs[candidateJournalId] ?: emptyList()
                val backupLegsCount = backupLegsCountMap[candidateJournalId] ?: 0

                if (areLegsBalanced(candidateLegs, backupLegsCount)) {
                    val rawReversalId = rawReversalOfIds[candidateJournalId]
                    val resolvedReversalId = if (rawReversalId != null) {
                        backupToLiveJournalIdMap[rawReversalId] ?: if (isSameDevice) {
                            val existsMatchingInMain = sdb.query(
                                """
                                SELECT COUNT(*) FROM main.journal_entries m
                                INNER JOIN backup_db.journal_entries b ON b.id = ?
                                WHERE m.id = ?
                                  AND m.timestamp = b.timestamp
                                  AND m.description = b.description
                                  AND ABS(m.tax_amount - b.tax_amount) < 0.001
                                  AND ABS(m.frictional_cost - b.frictional_cost) < 0.001;
                                """.trimIndent(),
                                arrayOf(rawReversalId.toString(), rawReversalId.toString())
                            ).use { c -> c.moveToFirst() && c.getInt(0) > 0 }
                            if (existsMatchingInMain) rawReversalId else null
                        } else null
                    } else null
                    val journal = baseJournal.copy(reversalOfId = resolvedReversalId)
                    val newJournalId = database.ledgerDao().insertJournalEntry(journal)
                    backupToLiveJournalIdMap[candidateJournalId] = newJournalId
                    val legsWithJournalId = candidateLegs.map { it.copy(journalId = newJournalId) }
                    database.ledgerDao().insertLedgerEntries(legsWithJournalId)
                    if (isSameDevice) {
                        val candidateEnvelopes = chunkEnvelopes[candidateJournalId].orEmpty()
                        if (candidateEnvelopes.isNotEmpty()) {
                            database.ledgerDao().insertEnvelopeTransactions(
                                candidateEnvelopes.map { it.copy(journalEntryId = newJournalId) }
                            )
                        }
                    }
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
        return transactionsImported to skippedLinkedCount
    }
}
