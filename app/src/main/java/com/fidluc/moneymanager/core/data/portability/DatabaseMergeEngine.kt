package com.fidluc.moneymanager.core.data.portability

import android.content.Context
import androidx.room.withTransaction
import androidx.sqlite.db.SupportSQLiteDatabase
import com.fidluc.moneymanager.core.data.portability.DatabaseMergeHelpers.areLegsBalanced
import com.fidluc.moneymanager.core.data.portability.DatabaseMergeHelpers.cleanupMergeSession
import com.fidluc.moneymanager.core.data.portability.DatabaseMergeHelpers.computeMergePreview
import com.fidluc.moneymanager.core.data.portability.DatabaseMergeHelpers.detachQuietly
import com.fidluc.moneymanager.core.data.portability.DatabaseMergeHelpers.findJournalsWithUnresolvedEnvelopes
import com.fidluc.moneymanager.core.data.portability.DatabaseMergeHelpers.parseAccountType
import com.fidluc.moneymanager.core.data.portability.DatabaseMergeHelpers.readBackupEnvelopeTransactions
import com.fidluc.moneymanager.core.data.portability.DatabaseMergeHelpers.readBackupLedgerLegs
import com.fidluc.moneymanager.core.data.portability.DatabaseMergeHelpers.readLiveEnvelopeIds
import com.fidluc.moneymanager.core.data.portability.DatabaseMergeHelpers.secureDeleteSessionFile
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
            File.createTempFile("mc_", ".db", context.cacheDir)
        BackupCryptoHelper.copyStreamBounded(
            inputStream = inputStream,
            destFile = tempCandidateFile
        )

        if (tempCandidateFile.length() < 32) {
            secureDeleteSessionFile(tempCandidateFile)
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
            val txSummary = database.withTransaction {
                val accountReconcile = reconcileAccounts(database, sdb, preview.isSameDevice)
                val pendingReversalBackfills = mutableListOf<Pair<Long, Long>>()
                val pendingLinkedParentBackfills = mutableListOf<Pair<Long, Long>>()
                val (backupToLiveJournalIdMap, exactBackupJournalIds) =
                    buildDuplicateJournalIdMapWithExact(sdb, preview.isSameDevice)
                val updateResult = updateModifiedJournals(
                    database = database,
                    sdb = sdb,
                    isSameDevice = preview.isSameDevice,
                    backupToLiveAccountIdMap = accountReconcile.backupToLiveAccountIdMap,
                    backupToLiveJournalIdMap = backupToLiveJournalIdMap,
                    exactBackupJournalIds = exactBackupJournalIds,
                    pendingReversalBackfills = pendingReversalBackfills,
                    pendingLinkedParentBackfills = pendingLinkedParentBackfills
                )
                val updatedTransactionsCount = updateResult.first
                val skippedUnresolvedEnvelopes = updateResult.second

                onProgress?.invoke("Analyzing missing transactions...", 0.85f)
                val (missingJournalIds, skippedCount) = diffMissingJournalIds(
                    sdb,
                    preview.isSameDevice
                )
                val baseDuplicatesSkipped =
                    (skippedCount - updatedTransactionsCount).coerceAtLeast(0)

                onProgress?.invoke("Importing ${missingJournalIds.size} transactions...", 0.92f)
                val (imported, skippedLinked) = importMissingJournals(
                    database = database,
                    sdb = sdb,
                    missingJournalIds = missingJournalIds,
                    isSameDevice = preview.isSameDevice,
                    backupToLiveAccountIdMap = accountReconcile.backupToLiveAccountIdMap,
                    backupToLiveJournalIdMap = backupToLiveJournalIdMap,
                    exactBackupJournalIds = exactBackupJournalIds,
                    pendingReversalBackfills = pendingReversalBackfills,
                    pendingLinkedParentBackfills = pendingLinkedParentBackfills
                )

                MergeTransactionSummary(
                    newAccountsCreated = accountReconcile.newAccountsCount,
                    updatedAccountsCount = accountReconcile.updatedAccountsCount,
                    transactionsImported = imported,
                    updatedTransactionsCount = updatedTransactionsCount,
                    skippedUnresolvedEnvelopes = skippedUnresolvedEnvelopes,
                    duplicatesSkipped = baseDuplicatesSkipped + skippedLinked
                )
            }

            val unresolvedSuffix = if (txSummary.skippedUnresolvedEnvelopes > 0) {
                " (${txSummary.skippedUnresolvedEnvelopes} unresolved envelopes)"
            } else {
                ""
            }
            onProgress?.invoke("Merge complete!", 1.0f)
            DatabaseMergeResult(
                isSuccess = true,
                importedTransactionsCount = txSummary.transactionsImported,
                updatedTransactionsCount = txSummary.updatedTransactionsCount,
                skippedDuplicatesCount = txSummary.duplicatesSkipped,
                newAccountsCount = txSummary.newAccountsCreated,
                updatedAccountsCount = txSummary.updatedAccountsCount,
                message = "Merge complete: ${txSummary.transactionsImported} new tx, ${txSummary.updatedTransactionsCount} updated tx, ${txSummary.newAccountsCreated} new accounts, ${txSummary.updatedAccountsCount} updated accounts, ${txSummary.duplicatesSkipped} skipped$unresolvedSuffix."
            )
        } finally {
            cleanupMergeSession(sdb, workingSqliteFile)
        }
    }

    private data class MergeTransactionSummary(
        val newAccountsCreated: Int,
        val updatedAccountsCount: Int,
        val transactionsImported: Int,
        val updatedTransactionsCount: Int,
        val skippedUnresolvedEnvelopes: Int,
        val duplicatesSkipped: Int
    )

    /**
     * Cancels a pending merge preview and securely wipes its decrypted temp file.
     */
    suspend fun cancelPreparedMerge(preview: DatabaseMergePreview) = withContext(Dispatchers.IO) {
        secureDeleteSessionFile(File(preview.sessionFilePath))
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
            secureDeleteSessionFile(tempCandidateFile)
            throw IllegalArgumentException("This backup is encrypted with AES-256-GCM. Please enter the password to merge.")
        }
        onProgress?.invoke("Decrypting backup with AES-256-GCM...", 0.25f)
        val decryptedFile =
            File.createTempFile("decrypted_merge_candidate_", ".db", context.cacheDir)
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
            secureDeleteSessionFile(tempCandidateFile)
            BackupCryptoHelper.secureWipeAndDelete(decryptedFile)
            throw IllegalArgumentException(
                "Decryption failed. Incorrect password or corrupted file.",
                e
            )
        }
        secureDeleteSessionFile(tempCandidateFile)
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
        val liveEnvelopeIds = readLiveEnvelopeIds(sdb)
        val liveAssetHoldingIds =
            if (DatabaseMergeHelpers.tableExists(sdb, "main", "asset_holdings")) {
                val ids = HashSet<Long>()
                sdb.query("SELECT id FROM main.asset_holdings;").use { c ->
                    while (c.moveToNext()) ids.add(c.getLong(0))
                }
                ids
            } else {
                emptySet()
            }
        val liveAccountMap = mutableMapOf<Pair<String, AccountType>, Pair<Long, Long>>()
        val liveAccountById = mutableMapOf<Long, Triple<String, AccountType, Long>>()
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
                    liveAccountById[id] = Triple(name, type, updatedAt)
                }
            }
        }

        val backupToLiveAccountIdMap = mutableMapOf<Long, Long>()
        val backupParentIdByBackupId = mutableMapOf<Long, Long>()
        val missingAccountsToInsert = mutableListOf<AccountEntity>()
        val newlyInsertedBackupIds = mutableListOf<Long>()
        val updatedBackupIds = mutableListOf<Long>()
        var updatedAccountsCount = 0

        sdb.query(
            "SELECT id, parent_id, default_envelope_id, default_asset_id, name, type, sub_type, currency, is_active, notes, credit_limit, billing_cycle_day, payment_due_day, include_in_net_worth, display_percentage, updated_at FROM backup_db.accounts;"
        ).use { cursor ->
            val idIdx = cursor.getColumnIndexOrThrow("id")
            val parentIdx = cursor.getColumnIndex("parent_id")
            val defaultEnvIdx = cursor.getColumnIndex("default_envelope_id")
            val defaultAssetIdx = cursor.getColumnIndex("default_asset_id")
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
                if (parentIdx >= 0 && !cursor.isNull(parentIdx)) {
                    backupParentIdByBackupId[backupId] = cursor.getLong(parentIdx)
                }
                val defaultEnvelopeId =
                    if (isSameDevice && defaultEnvIdx >= 0 && !cursor.isNull(defaultEnvIdx)) {
                        cursor.getLong(defaultEnvIdx).takeIf { it in liveEnvelopeIds }
                    } else null
                val defaultAssetId =
                    if (isSameDevice && defaultAssetIdx >= 0 && !cursor.isNull(defaultAssetIdx)) {
                        cursor.getLong(defaultAssetIdx).takeIf { it in liveAssetHoldingIds }
                    } else null
                val name = cursor.getString(nameIdx)
                val type = parseAccountType(cursor.getString(typeIdx))
                val key = Pair(name.trim().lowercase(), type)
                val backupUpdatedAt =
                    if (!cursor.isNull(updatedIdx)) cursor.getLong(updatedIdx) else 0L

                val matchedById =
                    if (isSameDevice) liveAccountById[backupId]?.takeIf { it.second == type } else null
                val existingLive = if (matchedById != null) {
                    backupId to matchedById.third
                } else {
                    liveAccountMap[key]
                }

                if (existingLive != null) {
                    val (existingLiveId, liveUpdatedAt) = existingLive
                    backupToLiveAccountIdMap[backupId] = existingLiveId
                    if (backupUpdatedAt > liveUpdatedAt) {
                        val collision = liveAccountMap[key]
                        if (matchedById != null && collision != null && collision.first != existingLiveId) {
                            throw IllegalStateException(
                                "Account rename collision during merge: cannot rename account '$name' (ID $existingLiveId) because live account ID ${collision.first} already uses that name and type."
                            )
                        }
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
                        if (isSameDevice) {
                            sdb.execSQL(
                                "UPDATE accounts SET name = ?, is_active = ?, notes = ?, credit_limit = ?, billing_cycle_day = ?, payment_due_day = ?, include_in_net_worth = ?, display_percentage = ?, default_envelope_id = ?, default_asset_id = ?, updated_at = ? WHERE id = ?",
                                arrayOf<Any?>(
                                    name,
                                    isActive,
                                    notes,
                                    creditLimit,
                                    billingCycleDay,
                                    paymentDueDay,
                                    includeInNetWorth,
                                    displayPercentage,
                                    defaultEnvelopeId,
                                    defaultAssetId,
                                    backupUpdatedAt,
                                    existingLiveId
                                )
                            )
                        } else {
                            sdb.execSQL(
                                "UPDATE accounts SET name = ?, is_active = ?, notes = ?, credit_limit = ?, billing_cycle_day = ?, payment_due_day = ?, include_in_net_worth = ?, display_percentage = ?, updated_at = ? WHERE id = ?",
                                arrayOf<Any?>(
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
                        }
                        if (matchedById != null && matchedById.first != key.first) {
                            liveAccountMap.remove(Pair(matchedById.first, type))
                        }
                        liveAccountMap[key] = existingLiveId to backupUpdatedAt
                        if (isSameDevice) {
                            liveAccountById[existingLiveId] =
                                Triple(key.first, type, backupUpdatedAt)
                        }
                        updatedBackupIds.add(backupId)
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
                    newlyInsertedBackupIds.add(backupId)
                    missingAccountsToInsert.add(
                        AccountEntity(
                            id = 0,
                            parentId = null,
                            defaultEnvelopeId = defaultEnvelopeId,
                            defaultAssetId = defaultAssetId,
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
        for (i in missingAccountsToInsert.indices) {
            val missingAccount = missingAccountsToInsert[i]
            val backupId = newlyInsertedBackupIds[i]
            val insertedId = database.accountDao().insertAccount(missingAccount)
            backupToLiveAccountIdMap[backupId] = insertedId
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

        // Second-pass hierarchy fixup for both newly inserted and updated existing accounts
        val hierarchyFixupIds =
            LinkedHashSet<Long>(newlyInsertedBackupIds.size + updatedBackupIds.size)
        hierarchyFixupIds.addAll(newlyInsertedBackupIds)
        hierarchyFixupIds.addAll(updatedBackupIds)
        for (backupId in hierarchyFixupIds) {
            val liveChildId = backupToLiveAccountIdMap[backupId] ?: continue
            val backupParentId = backupParentIdByBackupId[backupId]
            if (backupParentId == null) {
                if (backupId in updatedBackupIds) {
                    sdb.execSQL(
                        "UPDATE accounts SET parent_id = NULL WHERE id = ?;",
                        arrayOf<Any>(liveChildId)
                    )
                }
                continue
            }
            val liveParentId = backupToLiveAccountIdMap[backupParentId] ?: continue
            if (liveParentId != liveChildId) {
                sdb.execSQL(
                    "UPDATE accounts SET parent_id = ? WHERE id = ?;",
                    arrayOf<Any>(liveParentId, liveChildId)
                )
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
        backupToLiveAccountIdMap: Map<Long, Long>,
        backupToLiveJournalIdMap: Map<Long, Long>,
        exactBackupJournalIds: Set<Long>,
        pendingReversalBackfills: MutableList<Pair<Long, Long>>,
        pendingLinkedParentBackfills: MutableList<Pair<Long, Long>>
    ): Pair<Int, Int> {
        if (!isSameDevice) return 0 to 0
        val modifiedRows = mutableListOf<ModifiedJournalRow>()
        val unsupportedLinkedJournalIds = mutableListOf<Long>()
        val backupJournalColumns = readBackupJournalColumns(sdb)
        val splitGrossTaxExpr = if ("split_gross_tax_amount" in backupJournalColumns) {
            "b.split_gross_tax_amount"
        } else {
            "NULL AS split_gross_tax_amount"
        }
        val splitGrossFrictionExpr = if ("split_gross_friction_amount" in backupJournalColumns) {
            "b.split_gross_friction_amount"
        } else {
            "NULL AS split_gross_friction_amount"
        }
        val query = """
            SELECT b.id, b.timestamp, b.description, b.reference_no, b.source_type,
                   b.is_voided, b.tax_amount, b.frictional_cost,
                   $splitGrossTaxExpr, $splitGrossFrictionExpr,
                   b.updated_at,
                   b.reversal_of_id AS b_reversal_of_id,
                   b.linked_parent_journal_id AS b_linked_parent_journal_id,
                   m.reversal_of_id AS m_reversal_of_id,
                   m.linked_parent_journal_id AS m_linked_parent_journal_id,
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
            val splitGrossTaxIdx = cursor.getColumnIndex("split_gross_tax_amount")
            val splitGrossFrictionIdx = cursor.getColumnIndex("split_gross_friction_amount")
            val updIdx = cursor.getColumnIndexOrThrow("updated_at")
            val bRevIdx = cursor.getColumnIndex("b_reversal_of_id")
            val bLinkedParentIdx = cursor.getColumnIndex("b_linked_parent_journal_id")
            val mRevIdx = cursor.getColumnIndex("m_reversal_of_id")
            val mLinkedParentIdx = cursor.getColumnIndex("m_linked_parent_journal_id")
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
                        splitGrossTaxAmount = if (splitGrossTaxIdx >= 0 && !cursor.isNull(
                                splitGrossTaxIdx
                            )
                        ) cursor.getDouble(splitGrossTaxIdx) else null,
                        splitGrossFrictionAmount = if (splitGrossFrictionIdx >= 0 && !cursor.isNull(
                                splitGrossFrictionIdx
                            )
                        ) cursor.getDouble(splitGrossFrictionIdx) else null,
                        updatedAt = cursor.getLong(updIdx),
                        rawReversalOfId = if (bRevIdx >= 0 && !cursor.isNull(bRevIdx)) cursor.getLong(
                            bRevIdx
                        ) else null,
                        rawLinkedParentJournalId = if (bLinkedParentIdx >= 0 && !cursor.isNull(
                                bLinkedParentIdx
                            )
                        ) cursor.getLong(bLinkedParentIdx) else null,
                        existingReversalOfId = if (mRevIdx >= 0 && !cursor.isNull(mRevIdx)) cursor.getLong(
                            mRevIdx
                        ) else null,
                        existingLinkedParentJournalId = if (mLinkedParentIdx >= 0 && !cursor.isNull(
                                mLinkedParentIdx
                            )
                        ) cursor.getLong(mLinkedParentIdx) else null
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
        if (modifiedRows.isEmpty()) return 0 to 0

        var updatedCount = 0
        var skippedUnresolvedCount = 0
        val liveEnvelopeIds = readLiveEnvelopeIds(sdb)
        val hasPostingTag = DatabaseMergeHelpers.hasBackupLedgerPostingTag(sdb)
        for (chunk in modifiedRows.chunked(MERGE_BATCH_SIZE)) {
            val chunkIds = chunk.map { it.id }
            val (chunkLegs, backupLegsCountMap) = readBackupLedgerLegs(
                sdb = sdb,
                journalIds = chunkIds,
                backupToLiveAccountIdMap = backupToLiveAccountIdMap,
                isSameDevice = true,
                liveEnvelopeIds = liveEnvelopeIds,
                hasPostingTag = hasPostingTag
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
                if (row.id in unresolvedEnvelopeJournalIds) {
                    skippedUnresolvedCount++
                    continue
                }
                val candidateLegs = chunkLegs[row.id] ?: emptyList()
                val backupLegsCount = backupLegsCountMap[row.id] ?: 0
                if (!areLegsBalanced(candidateLegs, backupLegsCount)) continue

                val resolvedReversalId =
                    if (row.rawReversalOfId != null && row.rawReversalOfId in exactBackupJournalIds) {
                        backupToLiveJournalIdMap[row.rawReversalOfId]
                    } else {
                        resolveExactSameDeviceJournalId(
                            sdb,
                            row.rawReversalOfId,
                            isSameDevice = true
                        )
                    }
                val resolvedLinkedParentId =
                    if (row.rawLinkedParentJournalId != null && row.rawLinkedParentJournalId in exactBackupJournalIds) {
                        backupToLiveJournalIdMap[row.rawLinkedParentJournalId]
                    } else {
                        resolveExactSameDeviceJournalId(
                            sdb,
                            row.rawLinkedParentJournalId,
                            isSameDevice = true
                        )
                    }
                if (resolvedReversalId == null && row.rawReversalOfId != null) {
                    pendingReversalBackfills.add(row.id to row.rawReversalOfId)
                }
                if (resolvedLinkedParentId == null && row.rawLinkedParentJournalId != null) {
                    pendingLinkedParentBackfills.add(row.id to row.rawLinkedParentJournalId)
                }
                val finalReversalId =
                    if (row.rawReversalOfId != null && resolvedReversalId == null) {
                        row.existingReversalOfId
                    } else {
                        resolvedReversalId
                    }
                val finalLinkedParentId =
                    if (row.rawLinkedParentJournalId != null && resolvedLinkedParentId == null) {
                        row.existingLinkedParentJournalId
                    } else {
                        resolvedLinkedParentId
                    }
                sdb.execSQL(
                    """
                    UPDATE journal_entries
                    SET timestamp = ?, description = ?, reference_no = ?, source_type = ?,
                        is_voided = ?, tax_amount = ?, frictional_cost = ?,
                        split_gross_tax_amount = ?, split_gross_friction_amount = ?,
                        updated_at = ?, reversal_of_id = ?, linked_parent_journal_id = ?
                    WHERE id = ?
                    """.trimIndent(),
                    arrayOf<Any?>(
                        row.timestamp,
                        row.description,
                        row.referenceNo,
                        row.sourceType,
                        row.isVoided,
                        row.taxAmount,
                        row.frictionalCost,
                        row.splitGrossTaxAmount,
                        row.splitGrossFrictionAmount,
                        row.updatedAt,
                        finalReversalId,
                        finalLinkedParentId,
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
                    val mergedNotes = candidateLegs.asSequence()
                        .map { it.notes.trim() }
                        .filter { it.isNotEmpty() }
                        .distinct()
                        .joinToString(" ")
                    sdb.execSQL(
                        "INSERT OR REPLACE INTO transactions_fts (rowid, description, reference_no, notes) VALUES (?, ?, ?, ?);",
                        arrayOf<Any>(row.id, row.description, row.referenceNo, mergedNotes)
                    )
                } catch (_: Exception) {
                }
                updatedCount++
            }
        }
        return updatedCount to skippedUnresolvedCount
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
        val splitGrossTaxAmount: Double? = null,
        val splitGrossFrictionAmount: Double? = null,
        val updatedAt: Long,
        val rawReversalOfId: Long? = null,
        val rawLinkedParentJournalId: Long? = null,
        val existingReversalOfId: Long? = null,
        val existingLinkedParentJournalId: Long? = null
    )

    private fun readBackupJournalColumns(sdb: SupportSQLiteDatabase): Set<String> {
        val cols = mutableSetOf<String>()
        sdb.query("PRAGMA backup_db.table_info(journal_entries);").use { cursor ->
            val nameIdx = cursor.getColumnIndex("name")
            while (cursor.moveToNext()) {
                if (nameIdx >= 0 && !cursor.isNull(nameIdx)) {
                    cols.add(cursor.getString(nameIdx))
                }
            }
        }
        return cols
    }

    private fun buildDuplicateJournalIdMap(
        sdb: SupportSQLiteDatabase,
        isSameDevice: Boolean
    ): MutableMap<Long, Long> = buildDuplicateJournalIdMapWithExact(sdb, isSameDevice).first

    private fun buildDuplicateJournalIdMapWithExact(
        sdb: SupportSQLiteDatabase,
        isSameDevice: Boolean
    ): Pair<MutableMap<Long, Long>, MutableSet<Long>> {
        val map = HashMap<Long, Long>()
        val exactMatchBackupIds = mutableSetOf<Long>()
        val contentCandidatesByBackupId = mutableMapOf<Long, MutableSet<Long>>()
        val matchQuery = if (isSameDevice) {
            """
            SELECT b.id, m.id,
                   CASE WHEN m.id = b.id AND m.created_at = b.created_at THEN 1 ELSE 0 END AS is_exact
            FROM backup_db.journal_entries b
            INNER JOIN main.journal_entries m
              ON (m.id = b.id AND m.created_at = b.created_at)
              OR (
                  m.timestamp = b.timestamp
                  AND m.description = b.description
                  AND m.source_type = b.source_type
                  AND m.reference_no = b.reference_no
                  AND ABS(m.tax_amount - b.tax_amount) < 0.001
                  AND ABS(m.frictional_cost - b.frictional_cost) < 0.001
                  AND ABS(
                      COALESCE((SELECT SUM(ml.amount) FROM main.ledger_entries ml WHERE ml.journal_id = m.id AND ml.entry_type = 'DEBIT'), 0.0) -
                      COALESCE((SELECT SUM(bl.amount) FROM backup_db.ledger_entries bl WHERE bl.journal_id = b.id AND bl.entry_type = 'DEBIT'), 0.0)
                  ) < 0.001
              )
            ORDER BY is_exact DESC, m.id;
            """.trimIndent()
        } else {
            """
            SELECT b.id, m.id, 0 AS is_exact
            FROM backup_db.journal_entries b
            INNER JOIN main.journal_entries m
              ON m.timestamp = b.timestamp
             AND m.description = b.description
             AND m.source_type = b.source_type
             AND m.reference_no = b.reference_no
             AND ABS(m.tax_amount - b.tax_amount) < 0.001
             AND ABS(m.frictional_cost - b.frictional_cost) < 0.001
             AND ABS(
                 COALESCE((SELECT SUM(ml.amount) FROM main.ledger_entries ml WHERE ml.journal_id = m.id AND ml.entry_type = 'DEBIT'), 0.0) -
                 COALESCE((SELECT SUM(bl.amount) FROM backup_db.ledger_entries bl WHERE bl.journal_id = b.id AND bl.entry_type = 'DEBIT'), 0.0)
             ) < 0.001
            ORDER BY m.id;
            """.trimIndent()
        }
        sdb.query(matchQuery).use { cursor ->
            while (cursor.moveToNext()) {
                val backupId = cursor.getLong(0)
                val liveId = cursor.getLong(1)
                val isExact = cursor.getInt(2) == 1
                if (isExact) {
                    if (exactMatchBackupIds.add(backupId)) {
                        map[backupId] = liveId
                    }
                } else if (backupId !in exactMatchBackupIds) {
                    contentCandidatesByBackupId.getOrPut(backupId) { mutableSetOf() }.add(liveId)
                }
            }
        }
        // Only resolve content-only matches when unambiguous (single matching live journal).
        for ((backupId, liveIds) in contentCandidatesByBackupId) {
            if (backupId !in exactMatchBackupIds && liveIds.size == 1) {
                map[backupId] = liveIds.first()
            }
        }
        return map to exactMatchBackupIds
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
                       AND m.source_type = b.source_type
                       AND m.reference_no = b.reference_no
                       AND ABS(m.tax_amount - b.tax_amount) < 0.001
                       AND ABS(m.frictional_cost - b.frictional_cost) < 0.001
                       AND ABS(
                           COALESCE((SELECT SUM(ml.amount) FROM main.ledger_entries ml WHERE ml.journal_id = m.id AND ml.entry_type = 'DEBIT'), 0.0) -
                           COALESCE((SELECT SUM(bl.amount) FROM backup_db.ledger_entries bl WHERE bl.journal_id = b.id AND bl.entry_type = 'DEBIT'), 0.0)
                       ) < 0.001
                   )
            )
            ORDER BY CASE WHEN b.reversal_of_id IS NULL THEN 0 ELSE 1 END, b.id;
            """.trimIndent()
        } else {
            """
            SELECT b.id FROM backup_db.journal_entries b
            WHERE NOT EXISTS (
                SELECT 1 FROM main.journal_entries m
                WHERE m.timestamp = b.timestamp 
                  AND m.description = b.description
                  AND m.source_type = b.source_type
                  AND m.reference_no = b.reference_no
                  AND ABS(m.tax_amount - b.tax_amount) < 0.001
                  AND ABS(m.frictional_cost - b.frictional_cost) < 0.001
                  AND ABS(
                      COALESCE((SELECT SUM(ml.amount) FROM main.ledger_entries ml WHERE ml.journal_id = m.id AND ml.entry_type = 'DEBIT'), 0.0) -
                      COALESCE((SELECT SUM(bl.amount) FROM backup_db.ledger_entries bl WHERE bl.journal_id = b.id AND bl.entry_type = 'DEBIT'), 0.0)
                  ) < 0.001
            )
            ORDER BY CASE WHEN b.reversal_of_id IS NULL THEN 0 ELSE 1 END, b.id;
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
        backupToLiveAccountIdMap: Map<Long, Long>,
        backupToLiveJournalIdMap: MutableMap<Long, Long>,
        exactBackupJournalIds: MutableSet<Long>,
        pendingReversalBackfills: MutableList<Pair<Long, Long>>,
        pendingLinkedParentBackfills: MutableList<Pair<Long, Long>>
    ): Pair<Int, Int> {
        var transactionsImported = 0
        var skippedLinkedCount = 0
        val liveEnvelopeIds = if (isSameDevice) readLiveEnvelopeIds(sdb) else emptySet()
        val hasPostingTag = DatabaseMergeHelpers.hasBackupLedgerPostingTag(sdb)
        val backupJournalColumns = readBackupJournalColumns(sdb)
        val splitGrossTaxExpr = if ("split_gross_tax_amount" in backupJournalColumns) {
            "split_gross_tax_amount"
        } else {
            "NULL AS split_gross_tax_amount"
        }
        val splitGrossFrictionExpr =
            if ("split_gross_friction_amount" in backupJournalColumns) {
                "split_gross_friction_amount"
            } else {
                "NULL AS split_gross_friction_amount"
            }
        for (chunk in missingJournalIds.chunked(MERGE_BATCH_SIZE)) {
            val placeholders = chunk.joinToString(",") { "?" }
            val args = chunk.map { it.toString() }.toTypedArray()

            val chunkJournals = mutableMapOf<Long, JournalEntryEntity>()
            val rawReversalOfIds = mutableMapOf<Long, Long>()
            val rawLinkedParentIds = mutableMapOf<Long, Long>()
            sdb.query(
                "SELECT id, timestamp, description, reference_no, source_type, is_voided, reversal_of_id, linked_asset_id, linked_parent_journal_id, tax_amount, frictional_cost, $splitGrossTaxExpr, $splitGrossFrictionExpr, created_at, updated_at FROM backup_db.journal_entries WHERE id IN ($placeholders);",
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
                val linkedParentIdx = cursor.getColumnIndex("linked_parent_journal_id")
                val taxIdx = cursor.getColumnIndexOrThrow("tax_amount")
                val costIdx = cursor.getColumnIndexOrThrow("frictional_cost")
                val splitGrossTaxIdx = cursor.getColumnIndex("split_gross_tax_amount")
                val splitGrossFrictionIdx = cursor.getColumnIndex("split_gross_friction_amount")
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
                    if (linkedParentIdx >= 0 && !cursor.isNull(linkedParentIdx)) {
                        rawLinkedParentIds[candId] = cursor.getLong(linkedParentIdx)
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
                        linkedParentJournalId = null,
                        taxAmount = cursor.getDouble(taxIdx),
                        frictionalCost = cursor.getDouble(costIdx),
                        splitGrossTaxAmount = if (splitGrossTaxIdx >= 0 && !cursor.isNull(
                                splitGrossTaxIdx
                            )
                        ) cursor.getDouble(splitGrossTaxIdx) else null,
                        splitGrossFrictionAmount = if (splitGrossFrictionIdx >= 0 && !cursor.isNull(
                                splitGrossFrictionIdx
                            )
                        ) cursor.getDouble(splitGrossFrictionIdx) else null,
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
                liveEnvelopeIds = liveEnvelopeIds,
                hasPostingTag = hasPostingTag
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

            val unresolvedEnvelopeJournalIds = if (isSameDevice) {
                findJournalsWithUnresolvedEnvelopes(
                    sdb = sdb,
                    journalIds = chunk,
                    liveEnvelopeIds = liveEnvelopeIds
                )
            } else {
                emptySet()
            }

            for (candidateJournalId in chunk) {
                if (isSameDevice && candidateJournalId in unresolvedEnvelopeJournalIds) {
                    skippedLinkedCount++
                    continue
                }
                val baseJournal = chunkJournals[candidateJournalId] ?: continue
                val candidateLegs = chunkLegs[candidateJournalId] ?: emptyList()
                val backupLegsCount = backupLegsCountMap[candidateJournalId] ?: 0

                if (areLegsBalanced(candidateLegs, backupLegsCount)) {
                    val rawReversalId = rawReversalOfIds[candidateJournalId]
                    val rawLinkedParentId = rawLinkedParentIds[candidateJournalId]
                    val resolvedReversalId =
                        if (rawReversalId != null && rawReversalId in exactBackupJournalIds) {
                            backupToLiveJournalIdMap[rawReversalId]
                        } else {
                            resolveExactSameDeviceJournalId(sdb, rawReversalId, isSameDevice)
                        }
                    val resolvedLinkedParentId =
                        if (rawLinkedParentId != null && rawLinkedParentId in exactBackupJournalIds) {
                            backupToLiveJournalIdMap[rawLinkedParentId]
                        } else {
                            resolveExactSameDeviceJournalId(sdb, rawLinkedParentId, isSameDevice)
                        }
                    val journal = baseJournal.copy(
                        reversalOfId = resolvedReversalId,
                        linkedParentJournalId = resolvedLinkedParentId
                    )
                    val newJournalId = database.ledgerDao().insertJournalEntry(journal)
                    backupToLiveJournalIdMap[candidateJournalId] = newJournalId
                    exactBackupJournalIds.add(candidateJournalId)
                    if (resolvedReversalId == null && rawReversalId != null) {
                        pendingReversalBackfills.add(newJournalId to rawReversalId)
                    }
                    if (resolvedLinkedParentId == null && rawLinkedParentId != null) {
                        pendingLinkedParentBackfills.add(newJournalId to rawLinkedParentId)
                    }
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
                        val mergedNotes = legsWithJournalId
                            .mapNotNull { it.notes.takeIf(String::isNotBlank) }
                            .distinct()
                            .joinToString(" ")
                        sdb.execSQL(
                            "INSERT OR REPLACE INTO transactions_fts (rowid, description, reference_no, notes) VALUES (?, ?, ?, ?);",
                            arrayOf<Any>(
                                newJournalId,
                                journal.description,
                                journal.referenceNo,
                                mergedNotes
                            )
                        )
                    } catch (_: Exception) {
                    }
                    transactionsImported++
                }
            }
        }

        // Second-pass link backfill after all chunks complete and backupToLiveJournalIdMap is full
        for ((liveJournalId, rawReversalId) in pendingReversalBackfills) {
            val resolved = resolveBackupJournalId(
                sdb = sdb,
                rawId = rawReversalId,
                backupToLiveJournalIdMap = backupToLiveJournalIdMap,
                isSameDevice = isSameDevice
            )
            if (resolved != null && resolved != liveJournalId) {
                sdb.execSQL(
                    "UPDATE journal_entries SET reversal_of_id = ? WHERE id = ?;",
                    arrayOf<Any>(resolved, liveJournalId)
                )
            }
        }
        for ((liveJournalId, rawLinkedParentId) in pendingLinkedParentBackfills) {
            val resolved = resolveBackupJournalId(
                sdb = sdb,
                rawId = rawLinkedParentId,
                backupToLiveJournalIdMap = backupToLiveJournalIdMap,
                isSameDevice = isSameDevice
            )
            if (resolved != null && resolved != liveJournalId) {
                sdb.execSQL(
                    "UPDATE journal_entries SET linked_parent_journal_id = ? WHERE id = ?;",
                    arrayOf<Any>(resolved, liveJournalId)
                )
            }
        }
        return transactionsImported to skippedLinkedCount
    }

    private fun resolveExactSameDeviceJournalId(
        sdb: SupportSQLiteDatabase,
        rawId: Long?,
        isSameDevice: Boolean
    ): Long? {
        if (rawId == null || !isSameDevice) return null
        val existsMatchingInMain = sdb.query(
            """
            SELECT COUNT(*) FROM main.journal_entries m
            INNER JOIN backup_db.journal_entries b ON b.id = ?
            WHERE m.id = b.id
              AND m.created_at = b.created_at;
            """.trimIndent(),
            arrayOf(rawId.toString())
        ).use { c -> c.moveToFirst() && c.getInt(0) > 0 }
        return if (existsMatchingInMain) rawId else null
    }

    private fun resolveBackupJournalId(
        sdb: SupportSQLiteDatabase,
        rawId: Long?,
        backupToLiveJournalIdMap: Map<Long, Long>,
        isSameDevice: Boolean
    ): Long? {
        if (rawId == null) return null
        backupToLiveJournalIdMap[rawId]?.let { return it }
        return resolveExactSameDeviceJournalId(sdb, rawId, isSameDevice)
    }
}
