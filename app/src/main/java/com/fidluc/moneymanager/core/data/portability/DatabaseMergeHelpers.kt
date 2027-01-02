package com.fidluc.moneymanager.core.data.portability

import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import com.fidluc.moneymanager.data.database.entity.EnvelopeTransactionEntity
import com.fidluc.moneymanager.data.database.entity.LedgerEntryEntity
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.EntryType
import java.io.File
import kotlin.math.abs

/**
 * Minimal read-only query adapter so merge diffing and import helpers can read from
 * standalone `SQLiteDatabase.OPEN_READONLY` connections or Room's `SupportSQLiteDatabase`
 * without ever executing `ATTACH DATABASE` / `DETACH DATABASE` on Room's connection pool.
 */
internal interface MergeDbReader {
    fun query(sql: String, args: Array<String>? = null): Cursor
}

internal class SqliteMergeDbReader(private val db: SQLiteDatabase) : MergeDbReader {
    override fun query(sql: String, args: Array<String>?): Cursor = db.rawQuery(sql, args)
}

internal class SupportMergeDbReader(private val db: SupportSQLiteDatabase) : MergeDbReader {
    override fun query(sql: String, args: Array<String>?): Cursor =
        if (args == null || args.isEmpty()) db.query(sql) else db.query(sql, args)
}

/**
 * Shared SQLite inspection, journal fingerprinting, ledger leg reading, balance validation,
 * and session cleanup helpers for [DatabaseMergeEngine].
 */
internal object DatabaseMergeHelpers {

    internal data class JournalMatchKey(
        val timestamp: Long,
        val description: String,
        val sourceType: String,
        val referenceNo: String
    )

    internal data class JournalFingerprint(
        val id: Long,
        val createdAt: Long,
        val updatedAt: Long,
        val timestamp: Long,
        val description: String,
        val sourceType: String,
        val referenceNo: String,
        val taxAmount: Double,
        val frictionalCost: Double,
        val linkedAssetId: Long?,
        val reversalOfId: Long?,
        val debitSum: Double,
        val creditSum: Double,
        val legCount: Int,
        val hasInvalidLegAmount: Boolean,
        val hasUnresolvedEnvelope: Boolean
    ) {
        val key: JournalMatchKey
            get() = JournalMatchKey(timestamp, description, sourceType, referenceNo)

        val isBalancedValid: Boolean
            get() = legCount > 0 &&
                    !hasInvalidLegAmount &&
                    debitSum.isFinite() &&
                    creditSum.isFinite() &&
                    abs(debitSum - creditSum) < 0.0001

        fun matchesContent(other: JournalFingerprint): Boolean =
            timestamp == other.timestamp &&
                    description == other.description &&
                    sourceType == other.sourceType &&
                    referenceNo == other.referenceNo &&
                    abs(taxAmount - other.taxAmount) < 0.001 &&
                    abs(frictionalCost - other.frictionalCost) < 0.001 &&
                    abs(debitSum - other.debitSum) < 0.001
    }

    private data class LegAggregate(
        val legCount: Int,
        val debitSum: Double,
        val creditSum: Double,
        val hasInvalidAmount: Boolean
    )

    fun openReadOnlyDatabase(file: File): SQLiteDatabase =
        SQLiteDatabase.openDatabase(
            file.absolutePath,
            null,
            SQLiteDatabase.OPEN_READONLY
        )

    fun tableExists(reader: MergeDbReader, tableName: String): Boolean {
        reader.query(
            "SELECT 1 FROM sqlite_master WHERE type='table' AND name=? LIMIT 1;",
            arrayOf(tableName)
        ).use { c ->
            return c.moveToFirst()
        }
    }

    fun querySingleInt(reader: MergeDbReader, sql: String): Int {
        reader.query(sql).use { c ->
            return if (c.moveToFirst()) c.getInt(0) else 0
        }
    }

    fun hasLedgerPostingTag(reader: MergeDbReader): Boolean {
        reader.query("PRAGMA table_info(ledger_entries);").use { c ->
            val nameIdx = c.getColumnIndex("name")
            while (c.moveToNext()) {
                if (nameIdx >= 0 && c.getString(nameIdx).equals("posting_tag", ignoreCase = true)) {
                    return true
                }
            }
        }
        return false
    }

    fun readJournalColumns(reader: MergeDbReader): Set<String> {
        val cols = mutableSetOf<String>()
        reader.query("PRAGMA table_info(journal_entries);").use { cursor ->
            val nameIdx = cursor.getColumnIndex("name")
            while (cursor.moveToNext()) {
                if (nameIdx >= 0 && !cursor.isNull(nameIdx)) {
                    cols.add(cursor.getString(nameIdx))
                }
            }
        }
        return cols
    }

    fun readLedgerLegs(
        backupReader: MergeDbReader,
        journalIds: List<Long>,
        backupToLiveAccountIdMap: Map<Long, Long>,
        isSameDevice: Boolean = false,
        liveEnvelopeIds: Set<Long> = emptySet(),
        hasPostingTag: Boolean = hasLedgerPostingTag(backupReader)
    ): Pair<Map<Long, MutableList<LedgerEntryEntity>>, Map<Long, Int>> {
        val placeholders = journalIds.joinToString(",") { "?" }
        val args = journalIds.map { it.toString() }.toTypedArray()
        val postingTagSelect = if (hasPostingTag) "posting_tag" else "NULL AS posting_tag"
        val chunkLegs = mutableMapOf<Long, MutableList<LedgerEntryEntity>>()
        val backupLegsCountMap = mutableMapOf<Long, Int>()
        backupReader.query(
            "SELECT id, journal_id, account_id, envelope_id, amount, entry_type, currency, exchange_rate, $postingTagSelect, notes FROM ledger_entries WHERE journal_id IN ($placeholders);",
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

    fun readLiveEnvelopeIds(liveReader: MergeDbReader): Set<Long> {
        if (!tableExists(liveReader, "envelopes")) return emptySet()
        val ids = HashSet<Long>()
        liveReader.query("SELECT id FROM envelopes;").use { cursor ->
            while (cursor.moveToNext()) {
                ids.add(cursor.getLong(0))
            }
        }
        return ids
    }

    fun readLiveEnvelopeRuleIds(liveReader: MergeDbReader): Set<Long> {
        if (!tableExists(liveReader, "envelope_rules")) return emptySet()
        val ids = HashSet<Long>()
        liveReader.query("SELECT id FROM envelope_rules;").use { cursor ->
            while (cursor.moveToNext()) {
                ids.add(cursor.getLong(0))
            }
        }
        return ids
    }

    private fun hasColumn(reader: MergeDbReader, tableName: String, columnName: String): Boolean {
        reader.query("PRAGMA table_info($tableName);").use { c ->
            val nameIdx = c.getColumnIndex("name")
            if (nameIdx < 0) return false
            while (c.moveToNext()) {
                if (c.getString(nameIdx) == columnName) return true
            }
        }
        return false
    }

    fun readBackupEnvelopeTransactions(
        backupReader: MergeDbReader,
        journalIds: List<Long>,
        liveEnvelopeIds: Set<Long>,
        liveEnvelopeRuleIds: Set<Long> = emptySet()
    ): Map<Long, MutableList<EnvelopeTransactionEntity>> {
        if (journalIds.isEmpty() || liveEnvelopeIds.isEmpty()) return emptyMap()
        if (!tableExists(backupReader, "envelope_transactions")) return emptyMap()

        val placeholders = journalIds.joinToString(",") { "?" }
        val args = journalIds.map { it.toString() }.toTypedArray()
        val result = mutableMapOf<Long, MutableList<EnvelopeTransactionEntity>>()
        val hasMovementSource = hasColumn(backupReader, "envelope_transactions", "movement_source")
        val hasSourceRuleId = hasColumn(backupReader, "envelope_transactions", "source_rule_id")
        val selectCols = buildString {
            append("envelope_id, journal_entry_id, amount, transfer_to_envelope_id, timestamp, notes")
            if (hasSourceRuleId) append(", source_rule_id")
            if (hasMovementSource) append(", movement_source")
        }
        backupReader.query(
            "SELECT $selectCols FROM envelope_transactions WHERE journal_entry_id IN ($placeholders);",
            args
        ).use { cursor ->
            val envIdx = cursor.getColumnIndexOrThrow("envelope_id")
            val jIdIdx = cursor.getColumnIndexOrThrow("journal_entry_id")
            val amtIdx = cursor.getColumnIndexOrThrow("amount")
            val transferIdx = cursor.getColumnIndexOrThrow("transfer_to_envelope_id")
            val tsIdx = cursor.getColumnIndexOrThrow("timestamp")
            val notesIdx = cursor.getColumnIndexOrThrow("notes")
            val sourceRuleIdx = if (hasSourceRuleId) cursor.getColumnIndex("source_rule_id") else -1
            val sourceIdx = if (hasMovementSource) cursor.getColumnIndex("movement_source") else -1

            while (cursor.moveToNext()) {
                if (cursor.isNull(jIdIdx)) continue
                val jId = cursor.getLong(jIdIdx)
                val envelopeId = cursor.getLong(envIdx)
                if (envelopeId !in liveEnvelopeIds) continue

                val rawTransferTo =
                    if (!cursor.isNull(transferIdx)) cursor.getLong(transferIdx) else null
                val transferToId = rawTransferTo?.takeIf { it in liveEnvelopeIds }
                val rawSourceRuleId =
                    if (sourceRuleIdx >= 0 && !cursor.isNull(sourceRuleIdx)) {
                        cursor.getLong(sourceRuleIdx)
                    } else {
                        null
                    }
                val resolvedSourceRuleId = rawSourceRuleId?.takeIf { it in liveEnvelopeRuleIds }

                result.getOrPut(jId) { mutableListOf() }.add(
                    EnvelopeTransactionEntity(
                        id = 0,
                        envelopeId = envelopeId,
                        journalEntryId = null,
                        amount = cursor.getDouble(amtIdx),
                        transferToEnvelopeId = transferToId,
                        sourceRuleId = resolvedSourceRuleId,
                        timestamp = cursor.getLong(tsIdx),
                        notes = if (!cursor.isNull(notesIdx)) cursor.getString(notesIdx) else "",
                        movementSource = if (sourceIdx >= 0 && !cursor.isNull(sourceIdx)) {
                            cursor.getString(sourceIdx) ?: EnvelopeTransactionEntity.SOURCE_SYSTEM
                        } else {
                            EnvelopeTransactionEntity.SOURCE_SYSTEM
                        }
                    )
                )
            }
        }
        return result
    }

    fun findJournalsWithUnresolvedEnvelopes(
        backupReader: MergeDbReader,
        journalIds: List<Long>,
        liveEnvelopeIds: Set<Long>
    ): Set<Long> {
        if (journalIds.isEmpty()) return emptySet()
        val placeholders = journalIds.joinToString(",") { "?" }
        val args = journalIds.map { it.toString() }.toTypedArray()
        val unresolved = HashSet<Long>()

        backupReader.query(
            "SELECT journal_id, envelope_id FROM ledger_entries WHERE journal_id IN ($placeholders) AND envelope_id IS NOT NULL;",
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

        if (tableExists(backupReader, "envelope_transactions")) {
            backupReader.query(
                "SELECT journal_entry_id, envelope_id, transfer_to_envelope_id FROM envelope_transactions WHERE journal_entry_id IN ($placeholders);",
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

    private fun findAllJournalsWithUnresolvedEnvelopes(
        backupReader: MergeDbReader,
        liveEnvelopeIds: Set<Long>
    ): Set<Long> {
        val unresolved = HashSet<Long>()
        backupReader.query(
            "SELECT journal_id, envelope_id FROM ledger_entries WHERE envelope_id IS NOT NULL;"
        ).use { cursor ->
            val jIdIdx = cursor.getColumnIndexOrThrow("journal_id")
            val envIdx = cursor.getColumnIndexOrThrow("envelope_id")
            while (cursor.moveToNext()) {
                if (cursor.getLong(envIdx) !in liveEnvelopeIds) {
                    unresolved.add(cursor.getLong(jIdIdx))
                }
            }
        }
        if (tableExists(backupReader, "envelope_transactions")) {
            backupReader.query(
                "SELECT journal_entry_id, envelope_id, transfer_to_envelope_id FROM envelope_transactions WHERE journal_entry_id IS NOT NULL;"
            ).use { cursor ->
                val jIdIdx = cursor.getColumnIndexOrThrow("journal_entry_id")
                val envIdx = cursor.getColumnIndexOrThrow("envelope_id")
                val transferIdx = cursor.getColumnIndexOrThrow("transfer_to_envelope_id")
                while (cursor.moveToNext()) {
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

    fun loadJournalFingerprints(
        reader: MergeDbReader,
        unresolvedEnvelopeJournalIds: Set<Long> = emptySet()
    ): List<JournalFingerprint> {
        val legAggregates = HashMap<Long, LegAggregate>()
        reader.query(
            """
            SELECT journal_id,
                   COUNT(*) AS leg_count,
                   COALESCE(SUM(CASE WHEN entry_type = 'DEBIT' THEN amount ELSE 0.0 END), 0.0) AS debit_sum,
                   COALESCE(SUM(CASE WHEN entry_type = 'CREDIT' THEN amount ELSE 0.0 END), 0.0) AS credit_sum,
                   MAX(CASE WHEN amount <= 0.0 OR amount != amount THEN 1 ELSE 0 END) AS has_invalid_amt
            FROM ledger_entries
            GROUP BY journal_id;
            """.trimIndent()
        ).use { cursor ->
            while (cursor.moveToNext()) {
                val jId = cursor.getLong(0)
                val count = cursor.getInt(1)
                val debitSum = if (cursor.isNull(2)) Double.NaN else cursor.getDouble(2)
                val creditSum = if (cursor.isNull(3)) Double.NaN else cursor.getDouble(3)
                val hasInvalid =
                    cursor.getInt(4) == 1 || !debitSum.isFinite() || !creditSum.isFinite()
                legAggregates[jId] = LegAggregate(
                    legCount = count,
                    debitSum = debitSum,
                    creditSum = creditSum,
                    hasInvalidAmount = hasInvalid
                )
            }
        }

        val fingerprints = mutableListOf<JournalFingerprint>()
        reader.query(
            """
            SELECT id, created_at, updated_at, timestamp, description, source_type, reference_no,
                   tax_amount, frictional_cost, linked_asset_id, reversal_of_id
            FROM journal_entries;
            """.trimIndent()
        ).use { cursor ->
            val idIdx = cursor.getColumnIndexOrThrow("id")
            val crIdx = cursor.getColumnIndexOrThrow("created_at")
            val updIdx = cursor.getColumnIndexOrThrow("updated_at")
            val tsIdx = cursor.getColumnIndexOrThrow("timestamp")
            val descIdx = cursor.getColumnIndexOrThrow("description")
            val srcIdx = cursor.getColumnIndexOrThrow("source_type")
            val refIdx = cursor.getColumnIndexOrThrow("reference_no")
            val taxIdx = cursor.getColumnIndexOrThrow("tax_amount")
            val costIdx = cursor.getColumnIndexOrThrow("frictional_cost")
            val linkedIdx = cursor.getColumnIndexOrThrow("linked_asset_id")
            val revIdx = cursor.getColumnIndexOrThrow("reversal_of_id")

            while (cursor.moveToNext()) {
                val id = cursor.getLong(idIdx)
                val agg = legAggregates[id]
                fingerprints.add(
                    JournalFingerprint(
                        id = id,
                        createdAt = cursor.getLong(crIdx),
                        updatedAt = if (cursor.isNull(updIdx)) 0L else cursor.getLong(updIdx),
                        timestamp = cursor.getLong(tsIdx),
                        description = if (cursor.isNull(descIdx)) "" else cursor.getString(descIdx),
                        sourceType = if (cursor.isNull(srcIdx)) "" else cursor.getString(srcIdx),
                        referenceNo = if (cursor.isNull(refIdx)) "" else cursor.getString(refIdx),
                        taxAmount = if (cursor.isNull(taxIdx)) 0.0 else cursor.getDouble(taxIdx),
                        frictionalCost = if (cursor.isNull(costIdx)) 0.0 else cursor.getDouble(
                            costIdx
                        ),
                        linkedAssetId = if (cursor.isNull(linkedIdx)) null else cursor.getLong(
                            linkedIdx
                        ),
                        reversalOfId = if (cursor.isNull(revIdx)) null else cursor.getLong(revIdx),
                        debitSum = agg?.debitSum ?: 0.0,
                        creditSum = agg?.creditSum ?: 0.0,
                        legCount = agg?.legCount ?: 0,
                        hasInvalidLegAmount = agg?.hasInvalidAmount ?: false,
                        hasUnresolvedEnvelope = id in unresolvedEnvelopeJournalIds
                    )
                )
            }
        }
        return fingerprints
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

    private data class AccountKeyRow(
        val id: Long,
        val normalizedName: String,
        val type: String,
        val updatedAt: Long
    )

    private fun loadAccountRows(reader: MergeDbReader): List<AccountKeyRow> {
        val rows = mutableListOf<AccountKeyRow>()
        reader.query("SELECT id, name, type, updated_at FROM accounts;").use { c ->
            val idIdx = c.getColumnIndexOrThrow("id")
            val nameIdx = c.getColumnIndexOrThrow("name")
            val typeIdx = c.getColumnIndexOrThrow("type")
            val updIdx = c.getColumnIndexOrThrow("updated_at")
            while (c.moveToNext()) {
                rows.add(
                    AccountKeyRow(
                        id = c.getLong(idIdx),
                        normalizedName = (if (c.isNull(nameIdx)) "" else c.getString(nameIdx)).trim()
                            .lowercase(),
                        type = if (c.isNull(typeIdx)) "" else c.getString(typeIdx),
                        updatedAt = if (c.isNull(updIdx)) 0L else c.getLong(updIdx)
                    )
                )
            }
        }
        return rows
    }

    fun computeMergePreview(
        liveReader: MergeDbReader,
        backupReader: MergeDbReader,
        fallbackTimestamp: Long,
        sessionFilePath: String
    ): DatabaseMergePreview {
        var liveVersion = 0L
        var liveDeviceId: String? = null
        if (tableExists(liveReader, "export_metadata")) {
            liveReader.query("SELECT device_id, export_version FROM export_metadata WHERE id = 1 LIMIT 1")
                .use { c ->
                    if (c.moveToFirst()) {
                        liveDeviceId = if (!c.isNull(0)) c.getString(0) else null
                        liveVersion = if (!c.isNull(1)) c.getLong(1) else 0L
                    }
                }
        }

        val hasBackupMeta = tableExists(backupReader, "export_metadata")
        var backupVersion = 0L
        var backupDeviceId: String? = null
        var backupExportedAt = fallbackTimestamp
        if (hasBackupMeta) {
            backupReader.query("SELECT device_id, export_version, exported_at FROM export_metadata WHERE id = 1 LIMIT 1")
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

        val liveAccounts = loadAccountRows(liveReader)
        val backupAccounts = loadAccountRows(backupReader)
        val liveAccById = liveAccounts.associateBy { it.id }
        val liveAccByNameType = liveAccounts.groupBy { it.normalizedName to it.type }

        var newAccountsCount = 0
        var updatedAccountsCount = 0
        val accountRenameCollisions = mutableListOf<String>()
        for (b in backupAccounts) {
            val key = b.normalizedName to b.type
            val matchedById =
                if (isSameDevice) liveAccById[b.id]?.takeIf { it.type == b.type } else null
            val collisionCandidates = liveAccByNameType[key].orEmpty()
            val existingLive = matchedById ?: collisionCandidates.firstOrNull()
            if (existingLive == null) {
                newAccountsCount++
            } else if (b.updatedAt > existingLive.updatedAt) {
                val collision = collisionCandidates.firstOrNull { it.id != existingLive.id }
                if (matchedById != null && collision != null) {
                    accountRenameCollisions.add(
                        "Backup account '${b.normalizedName}' (ID ${b.id}) collides with live account ID ${collision.id} of type ${b.type}"
                    )
                } else {
                    updatedAccountsCount++
                }
            }
        }

        val liveEnvelopeIds = if (isSameDevice) readLiveEnvelopeIds(liveReader) else emptySet()
        val unresolvedBackupEnvelopeIds = if (isSameDevice) {
            findAllJournalsWithUnresolvedEnvelopes(backupReader, liveEnvelopeIds)
        } else {
            emptySet()
        }

        val liveFingerprints = loadJournalFingerprints(liveReader)
        val backupFingerprints = loadJournalFingerprints(backupReader, unresolvedBackupEnvelopeIds)
        val totalBackupTx = backupFingerprints.size

        var blockingLinkedAssetCount = 0
        val updatedTxCount: Int
        val newTxCount: Int

        if (isSameDevice) {
            val liveById = liveFingerprints.associateBy { it.id }
            val plannedUpdatesById = HashMap<Long, JournalFingerprint>()
            for (b in backupFingerprints) {
                val m = liveById[b.id] ?: continue
                if (m.createdAt != b.createdAt || b.updatedAt <= m.updatedAt) continue
                if (b.linkedAssetId != null || m.linkedAssetId != null) {
                    blockingLinkedAssetCount++
                    continue
                }
                if (!b.hasUnresolvedEnvelope && b.isBalancedValid) {
                    plannedUpdatesById[b.id] = b
                }
            }
            updatedTxCount = plannedUpdatesById.size

            val effectiveMain = liveFingerprints.map { m ->
                val upd = plannedUpdatesById[m.id]
                if (upd != null) {
                    m.copy(
                        timestamp = upd.timestamp,
                        description = upd.description,
                        sourceType = upd.sourceType,
                        referenceNo = upd.referenceNo,
                        taxAmount = upd.taxAmount,
                        frictionalCost = upd.frictionalCost,
                        debitSum = upd.debitSum
                    )
                } else {
                    m
                }
            }
            val effectiveMainById = effectiveMain.associateBy { it.id }
            val effectiveMainByKey = effectiveMain.groupBy { it.key }

            newTxCount = backupFingerprints.count { b ->
                b.linkedAssetId == null &&
                        !b.hasUnresolvedEnvelope &&
                        b.isBalancedValid &&
                        effectiveMainById[b.id]?.createdAt != b.createdAt &&
                        effectiveMainByKey[b.key]?.any { it.matchesContent(b) } != true
            }
        } else {
            val liveByKey = liveFingerprints.groupBy { it.key }
            updatedTxCount = 0
            newTxCount = backupFingerprints.count { b ->
                b.linkedAssetId == null &&
                        b.isBalancedValid &&
                        liveByKey[b.key]?.any { it.matchesContent(b) } != true
            }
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
            blockingLinkedAssetCount = blockingLinkedAssetCount,
            accountRenameCollisions = accountRenameCollisions
        )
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
