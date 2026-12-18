package com.fidluc.moneymanager.core.data.portability

import androidx.sqlite.db.SupportSQLiteDatabase
import com.fidluc.moneymanager.core.utils.AppLogger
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

    fun readBackupLedgerLegs(
        sdb: SupportSQLiteDatabase,
        journalIds: List<Long>,
        backupToLiveAccountIdMap: Map<Long, Long>
    ): Pair<Map<Long, MutableList<LedgerEntryEntity>>, Map<Long, Int>> {
        val placeholders = journalIds.joinToString(",") { "?" }
        val args = journalIds.map { it.toString() }.toTypedArray()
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
        return Pair(chunkLegs, backupLegsCountMap)
    }

    fun areLegsBalanced(
        candidateLegs: List<LedgerEntryEntity>,
        backupLegsCount: Int
    ): Boolean {
        if (candidateLegs.size != backupLegsCount || candidateLegs.isEmpty()) return false
        var totalDebits = 0.0
        var totalCredits = 0.0
        for (leg in candidateLegs) {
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

    fun cleanupMergeSession(sdb: SupportSQLiteDatabase, workingSqliteFile: File) {
        detachQuietly(sdb)
        secureDeleteSessionFile(workingSqliteFile)
    }

    fun secureDeleteSessionFile(workingSqliteFile: File) {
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
