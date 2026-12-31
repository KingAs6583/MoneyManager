package com.fidluc.moneymanager.core.data.portability

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.compose.runtime.Immutable
import androidx.core.database.sqlite.transaction
import androidx.room.withTransaction
import com.fidluc.moneymanager.core.utils.DateUtils
import com.fidluc.moneymanager.core.utils.FinancialMathUtils
import com.fidluc.moneymanager.core.utils.formatFixed
import com.fidluc.moneymanager.data.database.MoneyManagerDatabase
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.AccountFiscalSnapshotEntity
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
import java.io.OutputStream
import java.util.Date
import java.util.Locale

@Immutable
data class ArchiveMetadataInfo(
    val archiveType: String,
    val fiscalYear: String,
    val fyStartMillis: Long,
    val fyEndMillis: Long,
    val exportedAtMillis: Long
)

@Immutable
data class ArchiveAccountBalanceRow(
    val accountId: Long,
    val name: String,
    val type: String,
    val closingBalance: Double
)

@Immutable
data class ArchiveTransactionRow(
    val journalId: Long,
    val timestamp: Long,
    val description: String,
    val amount: Double,
    val kind: String,
    val routingLabel: String,
    val isVoided: Boolean
)

@Immutable
data class ArchiveLoadedData(
    val metadata: ArchiveMetadataInfo,
    val totalIncome: Double,
    val totalExpense: Double,
    val accountBalances: List<ArchiveAccountBalanceRow>,
    val transactions: List<ArchiveTransactionRow>
)

@Immutable
data class FyCloseResult(
    val fiscalYear: String,
    val backupFileName: String,
    val snapshotsSaved: Int,
    val prunedJournalCount: Int,
    val preservedLinkedCount: Int
)

/**
 * Handles Mode A (Fresh Start Reset keeping accounts + mandatory local rollback backup, up to 5 retained),
 * Mode B (Fiscal Year Close, Marked Archive Export, Safe Pruning with local rollback backup),
 * and isolated Read-Only Audit Archive inspection.
 */
object FiscalYearArchiveEngine {

    private const val ARCHIVE_TYPE_FY = "FISCAL_YEAR_AUDIT"
    private const val ARCHIVE_TYPE_FULL = "FULL_BACKUP_SNAPSHOT"
    private const val RO_TEMP_NAME = "audit_archive_readonly.db"

    suspend fun resetTransactionsKeepingAccounts(
        context: Context,
        database: MoneyManagerDatabase
    ): LocalBackupItem = withContext(Dispatchers.IO) {
        // 1. Mandatory local rollback backup (up to 5 retained) BEFORE wiping
        val backup = DatabaseBackupEngine.createQuickBackup(
            context = context,
            database = database,
            password = null
        )
        // 2. Atomic wipe preserving accounts, categories, envelopes, budgets, templates & rules
        val now = System.currentTimeMillis()
        val nextDue = now + 86_400_000L
        database.ledgerDao().resetTransactionsKeepingAccounts(now = now, nextDue = nextDue)

        // 3. Clean up any local receipt files if present
        val receiptsDir = File(context.filesDir, "receipts")
        if (receiptsDir.exists()) {
            receiptsDir.deleteRecursively()
        }
        backup
    }

    private data class FyStateStamp(
        val journalCount: Long,
        val maxJournalId: Long,
        val maxUpdatedAt: Long,
        val voidedCount: Long,
        val accountCount: Long
    )

    private data class FyCloseSnapshotData(
        val snapshots: List<AccountFiscalSnapshotEntity>,
        val carryForwardBalances: List<Pair<AccountEntity, Double>>,
        val protectedIds: Set<Long>,
        val candidateIds: List<Long>,
        val toDelete: List<Long>,
        val preservedCount: Int,
        val stateStamp: FyStateStamp
    )

    private class RetryWalSnapshotException : RuntimeException()

    private fun readFyStateStamp(database: MoneyManagerDatabase, fyEndMillis: Long): FyStateStamp {
        val sdb = database.openHelper.writableDatabase
        var journalCount = 0L
        var maxJournalId = 0L
        var maxUpdatedAt = 0L
        var voidedCount = 0L
        sdb.query(
            "SELECT COUNT(*), COALESCE(MAX(id), 0), COALESCE(MAX(updated_at), 0), COALESCE(SUM(CASE WHEN is_voided = 1 THEN 1 ELSE 0 END), 0) FROM journal_entries WHERE timestamp <= ?",
            arrayOf<Any>(fyEndMillis)
        ).use { c ->
            if (c.moveToFirst()) {
                journalCount = c.getLong(0)
                maxJournalId = c.getLong(1)
                maxUpdatedAt = c.getLong(2)
                voidedCount = c.getLong(3)
            }
        }
        var accountCount = 0L
        sdb.query("SELECT COUNT(*) FROM accounts").use { c ->
            if (c.moveToFirst()) {
                accountCount = c.getLong(0)
            }
        }
        return FyStateStamp(
            journalCount = journalCount,
            maxJournalId = maxJournalId,
            maxUpdatedAt = maxUpdatedAt,
            voidedCount = voidedCount,
            accountCount = accountCount
        )
    }

    suspend fun closeFiscalYearAndArchive(
        context: Context,
        database: MoneyManagerDatabase,
        fiscalYearLabel: String,
        fyStartMillis: Long,
        fyEndMillis: Long,
        exportOutputStream: OutputStream,
        password: String? = null,
        pruneAfterExport: Boolean = true,
        onProgress: ((String, Float) -> Unit)? = null,
        onRollbackBackupCreated: ((String) -> Unit)? = null,
        onPruneCommitted: (() -> Unit)? = null
    ): FyCloseResult = withContext(Dispatchers.IO) {
        // Step 1: Mandatory local rollback snapshot (up to 5 retained; acquires its own maintenance lock)
        onProgress?.invoke("Saving local rollback backup (up to 5 retained)...", 0.15f)
        val rollbackBackup = DatabaseBackupEngine.createQuickBackup(
            context = context,
            database = database,
            password = null
        )
        onRollbackBackupCreated?.invoke(rollbackBackup.fileName)

        val liveDb = context.getDatabasePath(MoneyManagerDatabase.DATABASE_NAME)
        val walFile = File("${liveDb.absolutePath}-wal")
        val tempArchive = File.createTempFile("fy_archive_export_", ".db", context.cacheDir)
        try {
            MoneyManagerDatabase.withMaintenanceMutex {
                // Step 2: Capture snapshots, prune targets, state stamp, and live DB copy under
                // one WAL-checkpointed transaction barrier so they share an exact point-in-time state.
                onProgress?.invoke("Computing FY $fiscalYearLabel closing balances...", 0.35f)
                val accountDao = database.accountDao()
                val ledgerDao = database.ledgerDao()
                val snapshotDao = database.accountFiscalSnapshotDao()

                val captured = run {
                    var result: FyCloseSnapshotData? = null
                    val maxAttempts = 3
                    for (attempt in 1..maxAttempts) {
                        DatabaseBackupEngine.checkpointWal(database)
                        try {
                            result = database.withTransaction {
                                if (walFile.exists() && walFile.length() > 0L) {
                                    throw RetryWalSnapshotException()
                                }
                                if (snapshotDao.getPrunedSnapshotCountForFiscalYear(fiscalYearLabel) > 0) {
                                    throw IllegalStateException(
                                        "Fiscal Year $fiscalYearLabel has already been closed and pruned."
                                    )
                                }
                                if (pruneAfterExport &&
                                    snapshotDao.getClosedSnapshotCountForFiscalYear(fiscalYearLabel) > 0
                                ) {
                                    val retainedFlows = ledgerDao
                                        .getAccountPeriodFlowsExcludingCarryForwardBetween(
                                            fyStartMillis,
                                            fyEndMillis
                                        )
                                    val hasRetainedActivity = retainedFlows.any {
                                        it.totalDebit != 0.0 || it.totalCredit != 0.0
                                    }
                                    if (!hasRetainedActivity) {
                                        throw IllegalStateException(
                                            "Fiscal Year $fiscalYearLabel has already been closed and pruned."
                                        )
                                    }
                                }
                                val allAccounts = accountDao.getAllAccounts()
                                val periodFlows = ledgerDao
                                    .getAccountPeriodFlowsExcludingCarryForwardBetween(
                                        fyStartMillis,
                                        fyEndMillis
                                    )
                                    .associateBy { it.accountId }
                                val priorFlows = if (fyStartMillis > 0L) {
                                    ledgerDao.getAccountPeriodFlowsBetween(0L, fyStartMillis - 1L)
                                        .associateBy { it.accountId }
                                } else {
                                    emptyMap()
                                }
                                val latestClosedSnapshots = snapshotDao
                                    .getLatestClosedSnapshotsBefore(fyStartMillis)
                                    .associateBy { it.accountId }
                                val intermediateFlowsCache =
                                    mutableMapOf<Long, Map<Long, com.fidluc.moneymanager.data.database.dao.AccountPeriodFlowTuple>>()

                                val snapshots =
                                    ArrayList<AccountFiscalSnapshotEntity>(allAccounts.size)
                                val carryForwardBalances = ArrayList<Pair<AccountEntity, Double>>()

                                for (account in allAccounts) {
                                    val prevSnapshot = latestClosedSnapshots[account.id]
                                    val opening = when {
                                        prevSnapshot != null -> {
                                            val gapStart = prevSnapshot.fyEndTimestamp + 1L
                                            if (prevSnapshot.fyEndTimestamp < fyStartMillis - 1L) {
                                                val gapFlows =
                                                    intermediateFlowsCache.getOrPut(gapStart) {
                                                        ledgerDao.getAccountPeriodFlowsExcludingCarryForwardBetween(
                                                            gapStart,
                                                            fyStartMillis - 1L
                                                        ).associateBy { it.accountId }
                                                    }
                                                val gap = gapFlows[account.id]
                                                val gapDelta = computeSignedNet(
                                                    account.type,
                                                    gap?.totalDebit ?: 0.0,
                                                    gap?.totalCredit ?: 0.0
                                                )
                                                prevSnapshot.closingBalance + gapDelta
                                            } else {
                                                prevSnapshot.closingBalance
                                            }
                                        }

                                        else -> {
                                            val prior = priorFlows[account.id]
                                            computeSignedNet(
                                                account.type,
                                                prior?.totalDebit ?: 0.0,
                                                prior?.totalCredit ?: 0.0
                                            )
                                        }
                                    }
                                    val flow = periodFlows[account.id]
                                    val debit =
                                        FinancialMathUtils.roundFiat(flow?.totalDebit ?: 0.0)
                                    val credit =
                                        FinancialMathUtils.roundFiat(flow?.totalCredit ?: 0.0)
                                    val periodDelta = computeSignedNet(account.type, debit, credit)
                                    val closing =
                                        FinancialMathUtils.roundFiat(opening + periodDelta)

                                    snapshots.add(
                                        AccountFiscalSnapshotEntity(
                                            accountId = account.id,
                                            fiscalYear = fiscalYearLabel,
                                            fyStartTimestamp = fyStartMillis,
                                            fyEndTimestamp = fyEndMillis,
                                            openingBalance = FinancialMathUtils.roundFiat(opening),
                                            totalDebit = debit,
                                            totalCredit = credit,
                                            closingBalance = closing,
                                            isClosed = true,
                                            isPruned = pruneAfterExport,
                                            lastRecalculatedAt = System.currentTimeMillis()
                                        )
                                    )
                                    if (account.type == AccountType.ASSET || account.type == AccountType.LIABILITY) {
                                        carryForwardBalances.add(
                                            account to if (kotlin.math.abs(closing) >= 0.01) closing else 0.0
                                        )
                                    }
                                }

                                val protectedIds =
                                    (ledgerDao.getAllTradeJournalIds() +
                                            ledgerDao.getAllDepreciationJournalIds() +
                                            ledgerDao.getAllBadDebtJournalIds()).toSet()
                                val candidateIds =
                                    ledgerDao.getJournalIdsBetween(fyStartMillis, fyEndMillis)
                                val toDelete = ArrayList<Long>(candidateIds.size)
                                var preservedCount = 0
                                for (id in candidateIds) {
                                    if (id in protectedIds) preservedCount++ else toDelete.add(id)
                                }
                                val stamp = readFyStateStamp(database, fyEndMillis)
                                liveDb.copyTo(tempArchive, overwrite = true)

                                FyCloseSnapshotData(
                                    snapshots = snapshots,
                                    carryForwardBalances = carryForwardBalances,
                                    protectedIds = protectedIds,
                                    candidateIds = candidateIds,
                                    toDelete = toDelete,
                                    preservedCount = preservedCount,
                                    stateStamp = stamp
                                )
                            }
                            break
                        } catch (_: RetryWalSnapshotException) {
                            if (attempt == maxAttempts) {
                                throw IllegalStateException(
                                    "Database WAL was modified concurrently during Fiscal Year snapshot after $maxAttempts attempts."
                                )
                            }
                            Thread.sleep(25L * attempt)
                        }
                    }
                    result ?: throw IllegalStateException("Failed to capture Fiscal Year snapshot.")
                }

                // Step 3: Transform, stream, and finalize/close the archive BEFORE committing prune.
                onProgress?.invoke("Exporting marked FY Audit Archive...", 0.55f)
                writeAndStreamFyArchive(
                    tempArchive = tempArchive,
                    fiscalYearLabel = fiscalYearLabel,
                    fyStartMillis = fyStartMillis,
                    fyEndMillis = fyEndMillis,
                    snapshots = captured.snapshots,
                    exportOutputStream = exportOutputStream,
                    password = password
                )
                exportOutputStream.flush()
                exportOutputStream.close()

                // Step 4: Verify no intervening writes changed the FY boundary before saving snapshots & pruning
                var prunedCount = 0
                var preservedCount = 0
                if (pruneAfterExport) {
                    onProgress?.invoke("Posting carry-forward opening balances & pruning...", 0.80f)
                    database.withTransaction {
                        if (snapshotDao.getPrunedSnapshotCountForFiscalYear(fiscalYearLabel) > 0) {
                            throw IllegalStateException(
                                "Fiscal Year $fiscalYearLabel has already been closed and archived. No data was pruned."
                            )
                        }
                        val currentStamp = readFyStateStamp(database, fyEndMillis)
                        val freshProtected =
                            (ledgerDao.getAllTradeJournalIds() +
                                    ledgerDao.getAllDepreciationJournalIds() +
                                    ledgerDao.getAllBadDebtJournalIds()).toSet()
                        val freshCandidates =
                            ledgerDao.getJournalIdsBetween(fyStartMillis, fyEndMillis)
                        if (currentStamp != captured.stateStamp ||
                            freshProtected != captured.protectedIds ||
                            freshCandidates != captured.candidateIds
                        ) {
                            throw IllegalStateException(
                                "Concurrent ledger changes were detected during Fiscal Year archive export. No data was pruned; please retry closing the fiscal year."
                            )
                        }
                        snapshotDao.insertSnapshots(captured.snapshots)
                        ledgerDao.pruneJournalEntriesSafely(captured.toDelete)
                        prunedCount = captured.toDelete.size
                        preservedCount = captured.preservedCount

                        if (captured.toDelete.isNotEmpty() && captured.carryForwardBalances.isNotEmpty()) {
                            val remainingFlows =
                                ledgerDao.getAccountPeriodFlowsBetween(0L, fyEndMillis)
                                    .associateBy { it.accountId }
                            val adjustments =
                                captured.carryForwardBalances.mapNotNull { (acc, targetClosing) ->
                                    val remFlow = remainingFlows[acc.id]
                                    val remBal = computeSignedNet(
                                        acc.type,
                                        remFlow?.totalDebit ?: 0.0,
                                        remFlow?.totalCredit ?: 0.0
                                    )
                                    val delta = FinancialMathUtils.roundFiat(targetClosing - remBal)
                                    if (kotlin.math.abs(delta) >= 0.01) acc to delta else null
                                }
                            if (adjustments.isNotEmpty()) {
                                val equityAccountId = ensureOpeningBalanceEquityAccount(accountDao)
                                postOpeningBalanceEntry(
                                    ledgerDao = ledgerDao,
                                    equityAccountId = equityAccountId,
                                    carryForwardBalances = adjustments,
                                    timestamp = fyEndMillis + 1L,
                                    fiscalYearLabel = fiscalYearLabel
                                )
                            }
                        }
                    }
                    onPruneCommitted?.invoke()
                } else {
                    database.withTransaction {
                        if (snapshotDao.getPrunedSnapshotCountForFiscalYear(fiscalYearLabel) > 0) {
                            throw IllegalStateException(
                                "Fiscal Year $fiscalYearLabel has already been closed and pruned. No snapshots were overwritten."
                            )
                        }
                        val currentStamp = readFyStateStamp(database, fyEndMillis)
                        if (currentStamp != captured.stateStamp) {
                            throw IllegalStateException(
                                "Concurrent ledger changes were detected during Fiscal Year archive export. Please retry to refresh snapshots."
                            )
                        }
                        snapshotDao.insertSnapshots(captured.snapshots)
                    }
                }

                onProgress?.invoke("FY $fiscalYearLabel archive complete!", 1.0f)
                FyCloseResult(
                    fiscalYear = fiscalYearLabel,
                    backupFileName = rollbackBackup.fileName,
                    snapshotsSaved = captured.snapshots.size,
                    prunedJournalCount = prunedCount,
                    preservedLinkedCount = preservedCount
                )
            }
        } finally {
            BackupCryptoHelper.secureWipeAndDelete(tempArchive)
            val tempWalFile = File("${tempArchive.absolutePath}-wal")
            val tempShmFile = File("${tempArchive.absolutePath}-shm")
            if (tempWalFile.exists()) BackupCryptoHelper.secureWipeAndDelete(tempWalFile)
            if (tempShmFile.exists()) BackupCryptoHelper.secureWipeAndDelete(tempShmFile)
        }
    }

    private fun writeAndStreamFyArchive(
        tempArchive: File,
        fiscalYearLabel: String,
        fyStartMillis: Long,
        fyEndMillis: Long,
        snapshots: List<AccountFiscalSnapshotEntity>,
        exportOutputStream: OutputStream,
        password: String?
    ) {
        SQLiteDatabase.openDatabase(
            tempArchive.absolutePath,
            null,
            SQLiteDatabase.OPEN_READWRITE
        ).use { db ->
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS archive_metadata (
                    archive_type TEXT NOT NULL,
                    fiscal_year TEXT NOT NULL,
                    fy_start INTEGER NOT NULL,
                    fy_end INTEGER NOT NULL,
                    exported_at INTEGER NOT NULL
                );
                """.trimIndent()
            )
            db.execSQL("DELETE FROM archive_metadata;")
            db.execSQL(
                """
                INSERT INTO archive_metadata (archive_type, fiscal_year, fy_start, fy_end, exported_at) VALUES (?, ?, ?, ?, ?);
                """.trimIndent(),
                arrayOf<Any>(
                    ARCHIVE_TYPE_FY,
                    fiscalYearLabel,
                    fyStartMillis,
                    fyEndMillis,
                    System.currentTimeMillis()
                )
            )
            if (snapshots.isNotEmpty()) {
                db.transaction {
                    for (snap in snapshots) {
                        execSQL(
                            """
                            INSERT OR REPLACE INTO account_fiscal_snapshots (
                                account_id, fiscal_year, fy_start_timestamp, fy_end_timestamp,
                                opening_balance, total_debit, total_credit, closing_balance,
                                is_closed, is_pruned, last_recalculated_at
                            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?);
                            """.trimIndent(),
                            arrayOf<Any>(
                                snap.accountId,
                                snap.fiscalYear,
                                snap.fyStartTimestamp,
                                snap.fyEndTimestamp,
                                snap.openingBalance,
                                snap.totalDebit,
                                snap.totalCredit,
                                snap.closingBalance,
                                if (snap.isClosed) 1 else 0,
                                if (snap.isPruned) 1 else 0,
                                snap.lastRecalculatedAt
                            )
                        )
                    }
                }
            }
            db.execSQL(
                """
                DELETE FROM envelope_transactions
                WHERE journal_entry_id IN (
                    SELECT id FROM journal_entries
                    WHERE (timestamp < ? OR timestamp > ?)
                      AND NOT (
                          is_voided = 1
                          AND id IN (
                              SELECT reversal_of_id FROM journal_entries
                              WHERE timestamp BETWEEN ? AND ?
                                AND reversal_of_id IS NOT NULL
                          )
                      )
                );
                """.trimIndent(),
                arrayOf<Any>(fyStartMillis, fyEndMillis, fyStartMillis, fyEndMillis)
            )
            db.execSQL(
                """
                DELETE FROM ledger_entries
                WHERE journal_id IN (
                    SELECT id FROM journal_entries
                    WHERE (timestamp < ? OR timestamp > ?)
                      AND NOT (
                          is_voided = 1
                          AND id IN (
                              SELECT reversal_of_id FROM journal_entries
                              WHERE timestamp BETWEEN ? AND ?
                                AND reversal_of_id IS NOT NULL
                          )
                      )
                );
                """.trimIndent(),
                arrayOf<Any>(fyStartMillis, fyEndMillis, fyStartMillis, fyEndMillis)
            )
            db.execSQL(
                """
                DELETE FROM journal_entries
                WHERE (timestamp < ? OR timestamp > ?)
                  AND NOT (
                      is_voided = 1
                      AND id IN (
                          SELECT reversal_of_id FROM journal_entries
                          WHERE timestamp BETWEEN ? AND ?
                            AND reversal_of_id IS NOT NULL
                      )
                  );
                """.trimIndent(),
                arrayOf<Any>(fyStartMillis, fyEndMillis, fyStartMillis, fyEndMillis)
            )
            db.execSQL("INSERT INTO transactions_fts(transactions_fts) VALUES('rebuild');")
            db.execSQL("VACUUM;")
        }

        if (!password.isNullOrBlank()) {
            FileInputStream(tempArchive).use { input ->
                BackupCryptoHelper.encryptStream(
                    sourceStream = input,
                    destStream = exportOutputStream,
                    password = password,
                    totalBytes = tempArchive.length(),
                    onProgress = {}
                )
            }
        } else {
            FileInputStream(tempArchive).use { input ->
                BackupCryptoHelper.copyStream(
                    sourceStream = input,
                    destStream = exportOutputStream,
                    totalBytes = tempArchive.length(),
                    onProgress = {}
                )
            }
        }
    }

    suspend fun loadArchiveForReadOnlyView(
        context: Context,
        inputStream: InputStream,
        password: String? = null
    ): ArchiveLoadedData = withContext(Dispatchers.IO) {
        val tempRaw = File.createTempFile("audit_archive_raw_", ".tmp", context.cacheDir)
        val targetDb = File.createTempFile("audit_archive_ro_", ".db", context.cacheDir)
        try {
            BackupCryptoHelper.copyStreamBounded(
                inputStream = inputStream,
                destFile = tempRaw
            )
            if (BackupCryptoHelper.isEncryptedArchive(tempRaw)) {
                if (password.isNullOrBlank()) {
                    throw IllegalArgumentException("ENCRYPTED_PASSWORD_REQUIRED")
                }
                FileInputStream(tempRaw).use { inStream ->
                    FileOutputStream(targetDb).use { outStream ->
                        BackupCryptoHelper.decryptStream(
                            inputStream = inStream,
                            outputStream = outStream,
                            password = password,
                            totalBytes = tempRaw.length(),
                            onProgress = {}
                        )
                    }
                }
            } else {
                tempRaw.copyTo(targetDb, overwrite = true)
            }

            if (!BackupSqliteValidator.isSQLiteHeaderValid(targetDb)) {
                throw IllegalArgumentException("Selected file is not a valid SQLite database.")
            }

            SQLiteDatabase.openDatabase(
                targetDb.absolutePath,
                null,
                SQLiteDatabase.OPEN_READONLY
            ).use { db ->
                readArchiveContents(db)
            }
        } catch (e: Exception) {
            BackupCryptoHelper.secureWipeAndDelete(targetDb)
            throw e
        } finally {
            BackupCryptoHelper.secureWipeAndDelete(tempRaw)
            BackupCryptoHelper.secureWipeAndDelete(targetDb)
            val walFile = File("${targetDb.absolutePath}-wal")
            val shmFile = File("${targetDb.absolutePath}-shm")
            if (walFile.exists()) BackupCryptoHelper.secureWipeAndDelete(walFile)
            if (shmFile.exists()) BackupCryptoHelper.secureWipeAndDelete(shmFile)
        }
    }

    fun cleanupReadOnlyTempFiles(context: Context) {
        BackupCryptoHelper.secureWipeAndDelete(File(context.cacheDir, RO_TEMP_NAME))
        val walFile = File(context.cacheDir, "$RO_TEMP_NAME-wal")
        val shmFile = File(context.cacheDir, "$RO_TEMP_NAME-shm")
        if (walFile.exists()) BackupCryptoHelper.secureWipeAndDelete(walFile)
        if (shmFile.exists()) BackupCryptoHelper.secureWipeAndDelete(shmFile)
    }

    suspend fun exportLoadedArchiveToCsv(
        data: ArchiveLoadedData,
        outputStream: OutputStream
    ) = withContext(Dispatchers.IO) {
        val dateFmt = DateUtils.getFormatter("yyyy-MM-dd HH:mm", Locale.US)
        outputStream.bufferedWriter().use { writer ->
            writer.appendLine("ArchiveType,FiscalYear,Date,Description,Type,Routing,Amount,Voided")
            for (row in data.transactions) {
                val safeArchiveType =
                    "\"${CsvReportGenerator.escapeCsv(data.metadata.archiveType)}\""
                val safeFiscalYear = "\"${CsvReportGenerator.escapeCsv(data.metadata.fiscalYear)}\""
                val safeDesc = "\"${CsvReportGenerator.escapeCsv(row.description)}\""
                val safeRouting = "\"${CsvReportGenerator.escapeCsv(row.routingLabel)}\""
                writer.appendLine(
                    "$safeArchiveType,$safeFiscalYear,${
                        dateFmt.format(
                            Date(
                                row.timestamp
                            )
                        )
                    },$safeDesc,${row.kind},$safeRouting,${
                        formatFixed(
                            row.amount,
                            2
                        )
                    },${row.isVoided}"
                )
            }
        }
    }

    private fun readArchiveContents(db: SQLiteDatabase): ArchiveLoadedData {
        val hasMeta = db.rawQuery(
            "SELECT name FROM sqlite_master WHERE type='table' AND name='archive_metadata';",
            null
        ).use { it.moveToFirst() }

        val metadata = if (hasMeta) {
            db.rawQuery(
                "SELECT archive_type, fiscal_year, fy_start, fy_end, exported_at FROM archive_metadata LIMIT 1;",
                null
            ).use { c ->
                if (c.moveToFirst()) {
                    ArchiveMetadataInfo(
                        archiveType = c.getString(0),
                        fiscalYear = c.getString(1),
                        fyStartMillis = c.getLong(2),
                        fyEndMillis = c.getLong(3),
                        exportedAtMillis = c.getLong(4)
                    )
                } else {
                    ArchiveMetadataInfo(ARCHIVE_TYPE_FULL, "Full Backup", 0L, 0L, 0L)
                }
            }
        } else {
            ArchiveMetadataInfo(ARCHIVE_TYPE_FULL, "Full Backup", 0L, 0L, 0L)
        }

        val hasSnapshotsTable = metadata.archiveType == ARCHIVE_TYPE_FY && db.rawQuery(
            "SELECT name FROM sqlite_master WHERE type='table' AND name='account_fiscal_snapshots';",
            null
        ).use { it.moveToFirst() }
        val snapshotClosingByAccount = HashMap<Long, Double>()
        if (hasSnapshotsTable) {
            db.rawQuery(
                "SELECT account_id, closing_balance FROM account_fiscal_snapshots WHERE fiscal_year = ?;",
                arrayOf(metadata.fiscalYear)
            ).use { sc ->
                while (sc.moveToNext()) {
                    snapshotClosingByAccount[sc.getLong(0)] = sc.getDouble(1)
                }
            }
        }

        val balances = mutableListOf<ArchiveAccountBalanceRow>()
        db.rawQuery(
            """
            SELECT a.id, a.name, a.type,
                   COALESCE(SUM(CASE WHEN j.id IS NOT NULL THEN
                       CASE WHEN a.type = 'ASSET' THEN
                           CASE WHEN l.entry_type = 'DEBIT' THEN l.amount ELSE -l.amount END
                       ELSE
                           CASE WHEN l.entry_type = 'CREDIT' THEN l.amount ELSE -l.amount END
                       END
                   ELSE 0.0 END), 0.0) AS bal
            FROM accounts a
            LEFT JOIN ledger_entries l ON a.id = l.account_id
            LEFT JOIN journal_entries j
              ON l.journal_id = j.id
             AND j.is_voided = 0
             AND NOT EXISTS (
                 SELECT 1 FROM journal_entries orig
                 WHERE orig.id = j.reversal_of_id AND orig.is_voided = 1
             )
            WHERE a.type IN ('ASSET', 'LIABILITY')
            GROUP BY a.id
            ORDER BY a.type ASC, a.name ASC
            """.trimIndent(),
            null
        ).use { c ->
            while (c.moveToNext()) {
                val accountId = c.getLong(0)
                val closingBalance = snapshotClosingByAccount[accountId] ?: c.getDouble(3)
                balances.add(
                    ArchiveAccountBalanceRow(
                        accountId = accountId,
                        name = c.getString(1),
                        type = c.getString(2),
                        closingBalance = closingBalance
                    )
                )
            }
        }

        var totalIncome = 0.0
        var totalExpense = 0.0
        db.rawQuery(
            """
            SELECT COALESCE(SUM(CASE WHEN a.type = 'INCOME' THEN CASE WHEN l.entry_type = 'CREDIT' THEN l.amount ELSE -l.amount END ELSE 0.0 END), 0.0),
                   COALESCE(SUM(CASE WHEN a.type = 'EXPENSE' THEN CASE WHEN l.entry_type = 'DEBIT' THEN l.amount ELSE -l.amount END ELSE 0.0 END), 0.0)
            FROM ledger_entries l
            INNER JOIN journal_entries j ON l.journal_id = j.id
            INNER JOIN accounts a ON l.account_id = a.id
            WHERE j.is_voided = 0
              AND NOT EXISTS (
                  SELECT 1 FROM journal_entries orig
                  WHERE orig.id = j.reversal_of_id
                    AND orig.is_voided = 1
              )
            """.trimIndent(),
            null
        ).use { c ->
            if (c.moveToFirst()) {
                totalIncome = c.getDouble(0)
                totalExpense = c.getDouble(1)
            }
        }

        val txs = mutableListOf<ArchiveTransactionRow>()
        db.rawQuery(
            """
            SELECT j.id, j.timestamp, j.description, j.is_voided,
                   MAX(CASE WHEN l.entry_type = 'DEBIT' THEN a.name ELSE '' END) AS debit_acc,
                   MAX(CASE WHEN l.entry_type = 'CREDIT' THEN a.name ELSE '' END) AS credit_acc,
                   CASE MAX(CASE WHEN a.type = 'EXPENSE' THEN 3
                                 WHEN a.type = 'INCOME' THEN 2
                                 ELSE 1 END)
                       WHEN 3 THEN 'EXPENSE'
                       WHEN 2 THEN 'INCOME'
                       ELSE 'TRANSFER'
                   END AS kind,
                   COALESCE(SUM(CASE WHEN l.entry_type = 'DEBIT' THEN l.amount ELSE 0.0 END), 0.0) AS amt
            FROM journal_entries j
            INNER JOIN ledger_entries l ON j.id = l.journal_id
            INNER JOIN accounts a ON l.account_id = a.id
            GROUP BY j.id
            ORDER BY j.timestamp DESC
            """.trimIndent(),
            null
        ).use { c ->
            while (c.moveToNext()) {
                val debitName = c.getString(4)
                val creditName = c.getString(5)
                txs.add(
                    ArchiveTransactionRow(
                        journalId = c.getLong(0),
                        timestamp = c.getLong(1),
                        description = c.getString(2),
                        isVoided = c.getInt(3) == 1,
                        routingLabel = "$creditName -> $debitName",
                        kind = c.getString(6),
                        amount = c.getDouble(7)
                    )
                )
            }
        }

        return ArchiveLoadedData(
            metadata = metadata,
            totalIncome = totalIncome,
            totalExpense = totalExpense,
            accountBalances = balances,
            transactions = txs
        )
    }

    private fun computeSignedNet(type: AccountType, debit: Double, credit: Double): Double =
        when (type) {
            AccountType.ASSET, AccountType.EXPENSE -> debit - credit
            AccountType.LIABILITY, AccountType.EQUITY, AccountType.INCOME -> credit - debit
        }

    private suspend fun ensureOpeningBalanceEquityAccount(
        accountDao: com.fidluc.moneymanager.data.database.dao.AccountDao
    ): Long {
        val equityAccounts = accountDao.getAllAccounts()
            .filter { it.type == AccountType.EQUITY }
        val existing = equityAccounts.firstOrNull {
            it.name.equals("Opening Balances Equity", ignoreCase = true)
        } ?: equityAccounts.firstOrNull {
            it.name.equals("Opening Balances", ignoreCase = true)
        }
        if (existing != null) return existing.id
        return accountDao.insertAccount(
            AccountEntity(
                name = "Opening Balances Equity",
                type = AccountType.EQUITY,
                subType = AccountSubType.CAPITAL,
                includeInNetWorth = false
            )
        )
    }

    private suspend fun postOpeningBalanceEntry(
        ledgerDao: com.fidluc.moneymanager.data.database.dao.LedgerDao,
        equityAccountId: Long,
        carryForwardBalances: List<Pair<AccountEntity, Double>>,
        timestamp: Long,
        fiscalYearLabel: String
    ) {
        val legs = mutableListOf<LedgerEntryEntity>()
        var netEquityCredit = 0.0
        for ((account, closing) in carryForwardBalances) {
            val absAmount = FinancialMathUtils.roundFiat(kotlin.math.abs(closing))
            if (absAmount < 0.01) continue
            val isDebit = when (account.type) {
                AccountType.ASSET -> closing > 0.0
                AccountType.LIABILITY -> closing < 0.0
                else -> true
            }
            legs.add(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = account.id,
                    amount = absAmount,
                    entryType = if (isDebit) EntryType.DEBIT else EntryType.CREDIT,
                    notes = "Carry-forward from FY $fiscalYearLabel"
                )
            )
            netEquityCredit += if (isDebit) absAmount else -absAmount
        }
        val roundedOffset = FinancialMathUtils.roundFiat(kotlin.math.abs(netEquityCredit))
        if (roundedOffset >= 0.01) {
            legs.add(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = equityAccountId,
                    amount = roundedOffset,
                    entryType = if (netEquityCredit > 0) EntryType.CREDIT else EntryType.DEBIT,
                    notes = "Balancing equity for FY $fiscalYearLabel carry-forward"
                )
            )
        }
        if (legs.size >= 2) {
            ledgerDao.insertBalancedTransaction(
                journal = JournalEntryEntity(
                    timestamp = timestamp,
                    description = "Opening Balance (Post FY $fiscalYearLabel)",
                    sourceType = SourceType.MANUAL
                ),
                legs = legs
            )
        }
    }
}
