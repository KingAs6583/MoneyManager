package com.fidluc.moneymanager.core.data.portability

import android.database.sqlite.SQLiteDatabase
import com.fidluc.moneymanager.core.utils.AppLogger
import java.io.File
import java.io.FileInputStream

/**
 * SQLite header and integrity verification utilities for candidate database backups.
 */
internal object BackupSqliteValidator {

    private const val TAG = "BackupSqliteValidator"
    private val SQLITE_HEADER = "SQLite format 3\u0000".toByteArray(Charsets.US_ASCII)

    fun isSQLiteHeaderValid(file: File): Boolean {
        return !(!file.exists() || file.length() < 100) && try {
            FileInputStream(file).use { stream ->
                val header = ByteArray(16)
                if (stream.read(header) != 16) return false
                header.contentEquals(SQLITE_HEADER)
            }
        } catch (_: Exception) {
            false
        }
    }

    fun verifyDatabaseIntegrity(file: File): Pair<Boolean, String> {
        return try {
            // Must use OPEN_READWRITE so SQLite can initialize companion -shm/-wal in cacheDir for WAL-mode files
            val testDb = SQLiteDatabase.openDatabase(
                file.absolutePath,
                null,
                SQLiteDatabase.OPEN_READWRITE
            )
            testDb.use { db ->
                val cursor = db.rawQuery("PRAGMA quick_check;", null)
                val checkResult = cursor.use {
                    if (it.moveToFirst()) it.getString(0) else "error"
                }
                if (!checkResult.trim().equals("ok", ignoreCase = true)) {
                    AppLogger.w(TAG, "PRAGMA quick_check failed: $checkResult")
                    return Pair(false, "SQLite quick_check failed: $checkResult")
                }

                val tableCursor = db.rawQuery(
                    "SELECT name FROM sqlite_master WHERE type='table';",
                    null
                )
                val tableNames = mutableSetOf<String>()
                tableCursor.use {
                    while (it.moveToNext()) {
                        tableNames.add(it.getString(0).lowercase())
                    }
                }
                AppLogger.d(TAG, "Candidate database contains tables: $tableNames")

                val hasAccounts = tableNames.contains("accounts")
                if (!hasAccounts) {
                    AppLogger.w(TAG, "Candidate missing 'accounts' table. Found: $tableNames")
                    return Pair(false, "Missing accounts table. Found: $tableNames")
                }
                Pair(true, "OK")
            }
        } catch (e: Exception) {
            AppLogger.e(TAG, "Candidate database verification failed", e)
            Pair(false, e.localizedMessage ?: "Failed to open SQLite database")
        } finally {
            val wal = File("${file.absolutePath}-wal")
            val shm = File("${file.absolutePath}-shm")
            if (wal.exists()) walFileDelete(wal)
            if (shm.exists()) walFileDelete(shm)
        }
    }

    fun walFileDelete(file: File) {
        try {
            file.delete()
        } catch (_: Exception) {
        }
    }

    /**
     * Checks if the candidate SQLite database carries an internal FY audit archive marker.
     * Returns the fiscal year label (e.g. "2025-2026") if marked as FISCAL_YEAR_AUDIT, or null otherwise.
     */
    fun checkIsFiscalYearArchive(file: File): String? {
        return try {
            val db = SQLiteDatabase.openDatabase(
                file.absolutePath,
                null,
                SQLiteDatabase.OPEN_READONLY
            )
            db.use { sqlite ->
                val hasMeta = sqlite.rawQuery(
                    "SELECT name FROM sqlite_master WHERE type='table' AND name='archive_metadata';",
                    null
                ).use { it.moveToFirst() }
                if (!hasMeta) return null
                sqlite.rawQuery(
                    "SELECT archive_type, fiscal_year FROM archive_metadata LIMIT 1;",
                    null
                ).use { cursor ->
                    if (cursor.moveToFirst()) {
                        val type = cursor.getString(0)
                        val fy = cursor.getString(1)
                        if (type == "FISCAL_YEAR_AUDIT") fy else null
                    } else {
                        null
                    }
                }
            }
        } catch (_: Exception) {
            null
        }
    }
}
