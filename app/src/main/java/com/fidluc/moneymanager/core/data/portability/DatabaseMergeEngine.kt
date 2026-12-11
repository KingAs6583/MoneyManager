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
        onProgress?.invoke("Buffering candidate file...", 0.10f)
        val tempCandidateFile = File(context.cacheDir, "incoming_merge_candidate.db")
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

        onProgress?.invoke("Validating SQLite integrity...", 0.50f)
        if (!BackupSqliteValidator.isSQLiteHeaderValid(workingSqliteFile)) {
            workingSqliteFile.delete()
            throw IllegalArgumentException("The selected file is not a valid SQLite database.")
        }

        val (isIntegrityValid, integrityReason) = BackupSqliteValidator.verifyDatabaseIntegrity(
            workingSqliteFile
        )
        if (!isIntegrityValid) {
            workingSqliteFile.delete()
            throw IllegalArgumentException("Database verification failed: $integrityReason")
        }

        val archiveFy = BackupSqliteValidator.checkIsFiscalYearArchive(workingSqliteFile)
        if (archiveFy != null) {
            workingSqliteFile.delete()
            throw IllegalArgumentException(
                "This file is a Fiscal Year Audit Archive (FY $archiveFy). Merging archived FYs into live books is disabled to prevent balance double-counting; open it in the Read-Only Audit Archive Viewer instead."
            )
        }

        val sdb = database.openHelper.writableDatabase
        val escapedPath = workingSqliteFile.absolutePath.replace("'", "''")

        onProgress?.invoke("Attaching candidate database for diffing...", 0.60f)
        sdb.execSQL("ATTACH DATABASE '$escapedPath' AS backup_db;")

        try {
            onProgress?.invoke("Diffing accounts & resolving categories...", 0.70f)
            var newAccountsCreated = 0
            var transactionsImported = 0
            var duplicatesSkipped = 0

            database.withTransaction {
                val (backupToLiveAccountIdMap, createdCount) = reconcileAccounts(database, sdb)
                newAccountsCreated = createdCount

                onProgress?.invoke("Analyzing transactions and matching signatures...", 0.80f)
                val (missingJournalIds, skippedCount) = diffMissingJournalIds(sdb)
                duplicatesSkipped = skippedCount

                onProgress?.invoke("Importing ${missingJournalIds.size} transactions...", 0.90f)
                transactionsImported = importMissingJournals(
                    database = database,
                    sdb = sdb,
                    missingJournalIds = missingJournalIds,
                    backupToLiveAccountIdMap = backupToLiveAccountIdMap
                )
            }

            onProgress?.invoke("Merge complete!", 1.0f)
            DatabaseMergeResult(
                isSuccess = true,
                importedTransactionsCount = transactionsImported,
                skippedDuplicatesCount = duplicatesSkipped,
                newAccountsCount = newAccountsCreated,
                message = "Merge successful: $transactionsImported imported, $duplicatesSkipped duplicates skipped, $newAccountsCreated accounts created."
            )
        } finally {
            cleanupMergeSession(sdb, workingSqliteFile)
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

    private suspend fun reconcileAccounts(
        database: MoneyManagerDatabase,
        sdb: SupportSQLiteDatabase
    ): Pair<Map<Long, Long>, Int> {
        val liveAccountMap = mutableMapOf<Pair<String, AccountType>, Long>()
        sdb.query("SELECT id, name, type FROM accounts;").use { cursor ->
            val idIdx = cursor.getColumnIndexOrThrow("id")
            val nameIdx = cursor.getColumnIndexOrThrow("name")
            val typeIdx = cursor.getColumnIndexOrThrow("type")
            while (cursor.moveToNext()) {
                val id = cursor.getLong(idIdx)
                val name = cursor.getString(nameIdx).trim().lowercase()
                val type = parseAccountType(cursor.getString(typeIdx))
                liveAccountMap[Pair(name, type)] = id
            }
        }

        val backupToLiveAccountIdMap = mutableMapOf<Long, Long>()
        val missingAccountsToInsert = mutableListOf<AccountEntity>()

        sdb.query(
            "SELECT id, name, type, sub_type, currency, is_active, notes, credit_limit, billing_cycle_day, include_in_net_worth, display_percentage FROM backup_db.accounts;"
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

            while (cursor.moveToNext()) {
                val backupId = cursor.getLong(idIdx)
                val name = cursor.getString(nameIdx)
                val type = parseAccountType(cursor.getString(typeIdx))
                val key = Pair(name.trim().lowercase(), type)

                val existingLiveId = liveAccountMap[key]
                if (existingLiveId != null) {
                    backupToLiveAccountIdMap[backupId] = existingLiveId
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
                            ) else 100.0
                        )
                    )
                }
            }
        }

        var newAccountsCreated = 0
        for (missingAccount in missingAccountsToInsert) {
            val insertedId = database.accountDao().insertAccount(missingAccount)
            val key = Pair(missingAccount.name.trim().lowercase(), missingAccount.type)
            liveAccountMap[key] = insertedId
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
                    liveAccountMap[Pair(name, type)]?.let { liveId ->
                        backupToLiveAccountIdMap[backupId] = liveId
                    }
                }
            }
        }

        return Pair(backupToLiveAccountIdMap, newAccountsCreated)
    }

    private fun diffMissingJournalIds(sdb: SupportSQLiteDatabase): Pair<List<Long>, Int> {
        var totalCandidateJournals = 0
        sdb.query("SELECT count(*) FROM backup_db.journal_entries;").use {
            if (it.moveToFirst()) totalCandidateJournals = it.getInt(0)
        }

        val missingJournalIds = mutableListOf<Long>()
        val diffQuery = """
            SELECT b.id FROM backup_db.journal_entries b
            WHERE NOT EXISTS (
                SELECT 1 FROM main.journal_entries m
                WHERE m.timestamp = b.timestamp 
                  AND m.description = b.description
                  AND ABS(m.tax_amount - b.tax_amount) < 0.001
                  AND ABS(m.frictional_cost - b.frictional_cost) < 0.001
            );
        """.trimIndent()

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
        try {
            sdb.execSQL("DETACH DATABASE backup_db;")
        } catch (e: Exception) {
            AppLogger.w(TAG, "Error detaching backup_db: ${e.message}")
        }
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
