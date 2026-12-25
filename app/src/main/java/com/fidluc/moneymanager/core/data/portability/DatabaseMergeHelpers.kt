package com.fidluc.moneymanager.core.data.portability

import androidx.sqlite.db.SupportSQLiteDatabase
import com.fidluc.moneymanager.core.utils.AppLogger
import com.fidluc.moneymanager.data.database.entity.EnvelopeTransactionEntity
import com.fidluc.moneymanager.data.database.entity.LedgerEntryEntity
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.EntryType
import java.io.File
import kotlin.math.abs

/**
 * Shared SQLite inspection, ledger leg reading, balance validation, and session cleanup
 * helpers for [DatabaseMergeEngine].
 */
internal object DatabaseMergeHelpers {

    private const val TAG = "DatabaseMergeHelpers"

    fun tableExists(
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

    fun querySingleInt(sdb: SupportSQLiteDatabase, sql: String): Int {
        sdb.query(sql).use { c ->
            return if (c.moveToFirst()) c.getInt(0) else 0
        }
    }

    fun detachQuietly(sdb: SupportSQLiteDatabase) {
        try {
            sdb.execSQL("DETACH DATABASE backup_db;")
        } catch (e: Exception) {
            AppLogger.w(TAG, "Error detaching backup_db: ${e.message}")
        }
    }

    fun hasBackupLedgerPostingTag(sdb: SupportSQLiteDatabase): Boolean {
        sdb.query("PRAGMA backup_db.table_info(ledger_entries);").use { c ->
            val nameIdx = c.getColumnIndex("name")
            while (c.moveToNext()) {
                if (nameIdx >= 0 && c.getString(nameIdx).equals("posting_tag", ignoreCase = true)) {
                    return true
                }
            }
        }
        return false
    }

    fun readBackupLedgerLegs(
        sdb: SupportSQLiteDatabase,
        journalIds: List<Long>,
        backupToLiveAccountIdMap: Map<Long, Long>,
        isSameDevice: Boolean = false,
        liveEnvelopeIds: Set<Long> = emptySet(),
        hasPostingTag: Boolean = hasBackupLedgerPostingTag(sdb)
    ): Pair<Map<Long, MutableList<LedgerEntryEntity>>, Map<Long, Int>> {
        val placeholders = journalIds.joinToString(",") { "?" }
        val args = journalIds.map { it.toString() }.toTypedArray()
        val postingTagSelect = if (hasPostingTag) "posting_tag" else "NULL AS posting_tag"
        val chunkLegs = mutableMapOf<Long, MutableList<LedgerEntryEntity>>()
        val backupLegsCountMap = mutableMapOf<Long, Int>()
        sdb.query(
            "SELECT id, journal_id, account_id, envelope_id, amount, entry_type, currency, exchange_rate, $postingTagSelect, notes FROM backup_db.ledger_entries WHERE journal_id IN ($placeholders);",
            args
        ).use { cursor ->
            val jIdIdx = cursor.getColumnIndexOrThrow("journal_id")
            val accIdx = cursor.getColumnIndexOrThrow("account_id")
            val envIdx = cursor.getColumnIndexOrThrow("envelope_id")
            val amtIdx = cursor.getColumnIndexOrThrow("amount")
            val typeIdx = cursor.getColumnIndexOrThrow("entry_type")
            val currIdx = cursor.getColumnIndexOrThrow("currency")
            val rateIdx = cursor.getColumnIndexOrThrow("exchange_rate")
            val postingTagIdx = cursor.getColumnIndex("posting_tag")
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
                    val resolvedEnvelopeId = if (isSameDevice && !cursor.isNull(envIdx)) {
                        cursor.getLong(envIdx).takeIf { it in liveEnvelopeIds }
                    } else {
                        null
                    }
                    val postingTag =
                        if (postingTagIdx >= 0 && !cursor.isNull(postingTagIdx)) {
                            cursor.getString(postingTagIdx)
                        } else {
                            null
                        }
                    chunkLegs.getOrPut(jId) { mutableListOf() }.add(
                        LedgerEntryEntity(
                            id = 0,
                            journalId = 0,
                            accountId = liveAccId,
                            envelopeId = resolvedEnvelopeId,
                            amount = cursor.getDouble(amtIdx),
                            entryType = eType,
                            currency = if (!cursor.isNull(currIdx)) cursor.getString(currIdx) else "INR",
                            exchangeRate = if (!cursor.isNull(rateIdx)) cursor.getDouble(rateIdx) else 1.0,
                            postingTag = postingTag,
                            notes = if (!cursor.isNull(notesIdx)) cursor.getString(notesIdx) else ""
                        )
                    )
                }
            }
        }
        return Pair(chunkLegs, backupLegsCountMap)
    }

    fun readLiveEnvelopeIds(sdb: SupportSQLiteDatabase): Set<Long> {
        if (!tableExists(sdb, "main", "envelopes")) return emptySet()
        val ids = HashSet<Long>()
        sdb.query("SELECT id FROM main.envelopes;").use { cursor ->
            while (cursor.moveToNext()) {
                ids.add(cursor.getLong(0))
            }
        }
        return ids
    }

    fun readBackupEnvelopeTransactions(
        sdb: SupportSQLiteDatabase,
        journalIds: List<Long>,
        liveEnvelopeIds: Set<Long>
    ): Map<Long, MutableList<EnvelopeTransactionEntity>> {
        if (journalIds.isEmpty() || liveEnvelopeIds.isEmpty()) return emptyMap()
        if (!tableExists(sdb, "backup_db", "envelope_transactions")) return emptyMap()

        val placeholders = journalIds.joinToString(",") { "?" }
        val args = journalIds.map { it.toString() }.toTypedArray()
        val result = mutableMapOf<Long, MutableList<EnvelopeTransactionEntity>>()
        sdb.query(
            "SELECT envelope_id, journal_entry_id, amount, transfer_to_envelope_id, timestamp, notes FROM backup_db.envelope_transactions WHERE journal_entry_id IN ($placeholders);",
            args
        ).use { cursor ->
            val envIdx = cursor.getColumnIndexOrThrow("envelope_id")
            val jIdIdx = cursor.getColumnIndexOrThrow("journal_entry_id")
            val amtIdx = cursor.getColumnIndexOrThrow("amount")
            val transferIdx = cursor.getColumnIndexOrThrow("transfer_to_envelope_id")
            val tsIdx = cursor.getColumnIndexOrThrow("timestamp")
            val notesIdx = cursor.getColumnIndexOrThrow("notes")

            while (cursor.moveToNext()) {
                if (cursor.isNull(jIdIdx)) continue
                val jId = cursor.getLong(jIdIdx)
                val envelopeId = cursor.getLong(envIdx)
                if (envelopeId !in liveEnvelopeIds) continue

                val rawTransferTo =
                    if (!cursor.isNull(transferIdx)) cursor.getLong(transferIdx) else null
                val transferToId = rawTransferTo?.takeIf { it in liveEnvelopeIds }

                result.getOrPut(jId) { mutableListOf() }.add(
                    EnvelopeTransactionEntity(
                        id = 0,
                        envelopeId = envelopeId,
                        journalEntryId = null,
                        amount = cursor.getDouble(amtIdx),
                        transferToEnvelopeId = transferToId,
                        timestamp = cursor.getLong(tsIdx),
                        notes = if (!cursor.isNull(notesIdx)) cursor.getString(notesIdx) else ""
                    )
                )
            }
        }
        return result
    }

    fun findJournalsWithUnresolvedEnvelopes(
        sdb: SupportSQLiteDatabase,
        journalIds: List<Long>,
        liveEnvelopeIds: Set<Long>
    ): Set<Long> {
        if (journalIds.isEmpty()) return emptySet()
        val placeholders = journalIds.joinToString(",") { "?" }
        val args = journalIds.map { it.toString() }.toTypedArray()
        val unresolved = HashSet<Long>()

        sdb.query(
            "SELECT journal_id, envelope_id FROM backup_db.ledger_entries WHERE journal_id IN ($placeholders) AND envelope_id IS NOT NULL;",
            args
        ).use { cursor ->
            val jIdIdx = cursor.getColumnIndexOrThrow("journal_id")
            val envIdx = cursor.getColumnIndexOrThrow("envelope_id")
            while (cursor.moveToNext()) {
                if (cursor.getLong(envIdx) !in liveEnvelopeIds) {
                    unresolved.add(cursor.getLong(jIdIdx))
                }
            }
        }

        if (tableExists(sdb, "backup_db", "envelope_transactions")) {
            sdb.query(
                "SELECT journal_entry_id, envelope_id, transfer_to_envelope_id FROM backup_db.envelope_transactions WHERE journal_entry_id IN ($placeholders);",
                args
            ).use { cursor ->
                val jIdIdx = cursor.getColumnIndexOrThrow("journal_entry_id")
                val envIdx = cursor.getColumnIndexOrThrow("envelope_id")
                val transferIdx = cursor.getColumnIndexOrThrow("transfer_to_envelope_id")
                while (cursor.moveToNext()) {
                    if (cursor.isNull(jIdIdx)) continue
                    val jId = cursor.getLong(jIdIdx)
                    val envelopeId = cursor.getLong(envIdx)
                    val transferToId =
                        if (!cursor.isNull(transferIdx)) cursor.getLong(transferIdx) else null
                    if (envelopeId !in liveEnvelopeIds || (transferToId != null && transferToId !in liveEnvelopeIds)) {
                        unresolved.add(jId)
                    }
                }
            }
        }
        return unresolved
    }

    fun areLegsBalanced(
        candidateLegs: List<LedgerEntryEntity>,
        backupLegsCount: Int
    ): Boolean {
        if (candidateLegs.size != backupLegsCount || candidateLegs.isEmpty()) return false
        var totalDebits = 0.0
        var totalCredits = 0.0
        for (leg in candidateLegs) {
            if (!leg.amount.isFinite() || leg.amount <= 0.0) return false
            when (leg.entryType) {
                EntryType.DEBIT -> totalDebits += leg.amount
                EntryType.CREDIT -> totalCredits += leg.amount
            }
        }
        return abs(totalDebits - totalCredits) < 0.0001
    }

    fun parseAccountType(rawType: String): AccountType {
        return try {
            AccountType.valueOf(rawType)
        } catch (_: Exception) {
            AccountType.EXPENSE
        }
    }

    fun computeMergePreview(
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
        var blockingLinkedAssetCount = 0
        val (updatedTxCount, newTxCount) = if (isSameDevice) {
            blockingLinkedAssetCount = querySingleInt(
                sdb,
                """
                SELECT COUNT(*) FROM backup_db.journal_entries b
                INNER JOIN main.journal_entries m
                  ON m.id = b.id AND m.created_at = b.created_at
                WHERE COALESCE(b.updated_at, 0) > COALESCE(m.updated_at, 0)
                  AND (b.linked_asset_id IS NOT NULL OR m.linked_asset_id IS NOT NULL);
                """.trimIndent()
            )
            val hasEnvelopeTxTable = tableExists(sdb, "backup_db", "envelope_transactions")
            val unresolvedEnvelopeTxCheck = if (hasEnvelopeTxTable) {
                """
                  AND NOT EXISTS (
                      SELECT 1 FROM backup_db.envelope_transactions bet
                      WHERE bet.journal_entry_id = b.id
                        AND (
                            bet.envelope_id NOT IN (SELECT id FROM main.envelopes)
                            OR (bet.transfer_to_envelope_id IS NOT NULL AND bet.transfer_to_envelope_id NOT IN (SELECT id FROM main.envelopes))
                        )
                  )
                """.trimIndent()
            } else {
                ""
            }
            val plannedUpdatesCte = """
                planned_updates AS (
                    SELECT b.id, b.timestamp, b.description, b.source_type, b.reference_no, b.tax_amount, b.frictional_cost,
                           COALESCE((SELECT SUM(bl.amount) FROM backup_db.ledger_entries bl WHERE bl.journal_id = b.id AND bl.entry_type = 'DEBIT'), 0.0) AS debit_sum
                    FROM backup_db.journal_entries b
                    INNER JOIN main.journal_entries m
                      ON m.id = b.id AND m.created_at = b.created_at
                    WHERE COALESCE(b.updated_at, 0) > COALESCE(m.updated_at, 0)
                      AND b.linked_asset_id IS NULL
                      AND m.linked_asset_id IS NULL
                      AND NOT EXISTS (
                          SELECT 1 FROM backup_db.ledger_entries bl
                          WHERE bl.journal_id = b.id
                            AND bl.envelope_id IS NOT NULL
                            AND bl.envelope_id NOT IN (SELECT id FROM main.envelopes)
                      )
                      $unresolvedEnvelopeTxCheck
                      AND (SELECT COUNT(*) FROM backup_db.ledger_entries bl WHERE bl.journal_id = b.id) > 0
                      AND NOT EXISTS (
                          SELECT 1 FROM backup_db.ledger_entries bl
                          WHERE bl.journal_id = b.id
                            AND (bl.amount <= 0.0 OR bl.amount != bl.amount)
                      )
                      AND ABS(
                          COALESCE((SELECT SUM(bl.amount) FROM backup_db.ledger_entries bl WHERE bl.journal_id = b.id AND bl.entry_type = 'DEBIT'), 0.0) -
                          COALESCE((SELECT SUM(bl.amount) FROM backup_db.ledger_entries bl WHERE bl.journal_id = b.id AND bl.entry_type = 'CREDIT'), 0.0)
                      ) < 0.0001
                )
            """.trimIndent()
            val upd = querySingleInt(
                sdb,
                """
                WITH $plannedUpdatesCte
                SELECT COUNT(*) FROM planned_updates;
                """.trimIndent()
            )
            val newTx = querySingleInt(
                sdb,
                """
                WITH $plannedUpdatesCte,
                effective_main AS (
                    SELECT m.id, m.created_at,
                           COALESCE(u.timestamp, m.timestamp) AS timestamp,
                           COALESCE(u.description, m.description) AS description,
                           COALESCE(u.source_type, m.source_type) AS source_type,
                           COALESCE(u.reference_no, m.reference_no) AS reference_no,
                           COALESCE(u.tax_amount, m.tax_amount) AS tax_amount,
                           COALESCE(u.frictional_cost, m.frictional_cost) AS frictional_cost,
                           COALESCE(
                               u.debit_sum,
                               (SELECT SUM(ml.amount) FROM main.ledger_entries ml WHERE ml.journal_id = m.id AND ml.entry_type = 'DEBIT'),
                               0.0
                           ) AS debit_sum
                    FROM main.journal_entries m
                    LEFT JOIN planned_updates u ON u.id = m.id
                )
                SELECT COUNT(*) FROM backup_db.journal_entries b
                WHERE b.linked_asset_id IS NULL
                  AND NOT EXISTS (
                      SELECT 1 FROM backup_db.ledger_entries bl
                      WHERE bl.journal_id = b.id
                        AND bl.envelope_id IS NOT NULL
                        AND bl.envelope_id NOT IN (SELECT id FROM main.envelopes)
                  )
                  $unresolvedEnvelopeTxCheck
                  AND (SELECT COUNT(*) FROM backup_db.ledger_entries bl WHERE bl.journal_id = b.id) > 0
                  AND NOT EXISTS (
                      SELECT 1 FROM backup_db.ledger_entries bl
                      WHERE bl.journal_id = b.id
                        AND (bl.amount <= 0.0 OR bl.amount != bl.amount)
                  )
                  AND ABS(
                      COALESCE((SELECT SUM(bl.amount) FROM backup_db.ledger_entries bl WHERE bl.journal_id = b.id AND bl.entry_type = 'DEBIT'), 0.0) -
                      COALESCE((SELECT SUM(bl.amount) FROM backup_db.ledger_entries bl WHERE bl.journal_id = b.id AND bl.entry_type = 'CREDIT'), 0.0)
                  ) < 0.0001
                  AND NOT EXISTS (
                    SELECT 1 FROM effective_main m
                    WHERE (m.id = b.id AND m.created_at = b.created_at)
                       OR (
                           m.timestamp = b.timestamp
                           AND m.description = b.description
                           AND m.source_type = b.source_type
                           AND m.reference_no = b.reference_no
                           AND ABS(m.tax_amount - b.tax_amount) < 0.001
                           AND ABS(m.frictional_cost - b.frictional_cost) < 0.001
                           AND ABS(
                               m.debit_sum -
                               COALESCE((SELECT SUM(bl.amount) FROM backup_db.ledger_entries bl WHERE bl.journal_id = b.id AND bl.entry_type = 'DEBIT'), 0.0)
                           ) < 0.001
                       )
                );
                """.trimIndent()
            )
            upd to newTx
        } else {
            val newTx = querySingleInt(
                sdb,
                """
                SELECT COUNT(*) FROM backup_db.journal_entries b
                WHERE b.linked_asset_id IS NULL
                  AND (SELECT COUNT(*) FROM backup_db.ledger_entries bl WHERE bl.journal_id = b.id) > 0
                  AND NOT EXISTS (
                      SELECT 1 FROM backup_db.ledger_entries bl
                      WHERE bl.journal_id = b.id
                        AND (bl.amount <= 0.0 OR bl.amount != bl.amount)
                  )
                  AND ABS(
                      COALESCE((SELECT SUM(bl.amount) FROM backup_db.ledger_entries bl WHERE bl.journal_id = b.id AND bl.entry_type = 'DEBIT'), 0.0) -
                      COALESCE((SELECT SUM(bl.amount) FROM backup_db.ledger_entries bl WHERE bl.journal_id = b.id AND bl.entry_type = 'CREDIT'), 0.0)
                  ) < 0.0001
                  AND NOT EXISTS (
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
                );
                """.trimIndent()
            )
            0 to newTx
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
            duplicateTransactionsCount = duplicateTxCount,
            blockingLinkedAssetCount = blockingLinkedAssetCount
        )
    }

    fun cleanupMergeSession(sdb: SupportSQLiteDatabase, workingSqliteFile: File) {
        detachQuietly(sdb)
        secureDeleteSessionFile(workingSqliteFile)
    }

    fun secureDeleteSessionFile(workingSqliteFile: File) {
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
