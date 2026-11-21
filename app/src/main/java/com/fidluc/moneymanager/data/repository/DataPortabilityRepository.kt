package com.fidluc.moneymanager.data.repository

import android.content.Context
import android.content.Intent
import androidx.room.withTransaction
import com.fidluc.moneymanager.core.data.portability.BankStatementParser
import com.fidluc.moneymanager.core.data.portability.CsvReportGenerator
import com.fidluc.moneymanager.core.data.portability.DatabaseBackupEngine
import com.fidluc.moneymanager.core.data.portability.DatabaseMergeResult
import com.fidluc.moneymanager.core.data.portability.DatabaseRestoreResult
import com.fidluc.moneymanager.core.data.portability.LocalBackupItem
import com.fidluc.moneymanager.core.data.portability.ParsedStatementRow
import com.fidluc.moneymanager.data.database.MoneyManagerDatabase
import com.fidluc.moneymanager.data.database.entity.JournalEntryEntity
import com.fidluc.moneymanager.data.database.entity.LedgerEntryEntity
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.EntryType
import com.fidluc.moneymanager.data.database.model.SourceType
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream
import java.io.OutputStream

/**
 * Enterprise repository managing offline data portability, financial statement CSV generation,
 * bank statement ingestion with double-entry allocation, and AES-256 SQLite database snapshots.
 */
class DataPortabilityRepository(
    private val database: MoneyManagerDatabase,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {

    /**
     * Generates a formal Profit & Loss CSV report.
     */
    suspend fun generatePnlReport(
        startTime: Long,
        endTime: Long,
        currencySymbol: String
    ): String = withContext(ioDispatcher) {
        val txs = database.ledgerDao().getTransactionsForDateRangeSync(startTime, endTime)
        val accounts = database.accountDao().getAllAccounts().associateBy { it.id }

        val incomeMap = mutableMapOf<String, Double>()
        for (tx in txs) {
            for (leg in tx.legs) {
                if (leg.entryType == EntryType.CREDIT) {
                    val acc = accounts[leg.accountId]
                    if (acc != null && acc.type == AccountType.INCOME) {
                        incomeMap[acc.name] = (incomeMap[acc.name] ?: 0.0) + leg.amount
                    }
                }
            }
        }
        val incomeList = incomeMap.toList().sortedByDescending { it.second }
        val expenseList = database.ledgerDao().observeCategorySpendingBetween(startTime, endTime).first()

        CsvReportGenerator.generatePnlCsv(
            startTime = startTime,
            endTime = endTime,
            currencySymbol = currencySymbol,
            incomeCategories = incomeList,
            expenseCategories = expenseList
        )
    }

    /**
     * Generates a formal Balance Sheet CSV snapshot.
     */
    suspend fun generateBalanceSheetReport(
        asOfTimestamp: Long,
        currencySymbol: String
    ): String = withContext(ioDispatcher) {
        val accounts = database.accountDao().getAllAccounts()
        val balances = database.accountDao().observeAllAccountBalances().first()

        CsvReportGenerator.generateBalanceSheetCsv(
            asOfTimestamp = asOfTimestamp,
            currencySymbol = currencySymbol,
            accounts = accounts,
            balances = balances
        )
    }

    /**
     * Generates a line-by-line Ledger Audit Log CSV.
     */
    suspend fun generateLedgerLogReport(
        startTime: Long,
        endTime: Long,
        currencySymbol: String
    ): String = withContext(ioDispatcher) {
        val txs = database.ledgerDao().getTransactionsForDateRangeSync(startTime, endTime)
        val accounts = database.accountDao().getAllAccounts().associate { it.id to it.name }

        CsvReportGenerator.generateLedgerLogCsv(
            transactions = txs,
            accountsMap = accounts,
            currencySymbol = currencySymbol
        )
    }

    /**
     * Gathers all existing fingerprints for an account to prevent duplicate imports.
     */
    suspend fun getExistingFingerprints(accountId: Long): Set<String> = withContext(ioDispatcher) {
        val txs = database.ledgerDao().observeTransactionsForAccount(accountId, limit = 10000, offset = 0).first()
        val set = mutableSetOf<String>()
        for (tx in txs) {
            val amount = tx.legs.firstOrNull { it.accountId == accountId }?.amount ?: 0.0
            val fp = BankStatementParser.computeFingerprint(accountId, tx.journal.timestamp, amount, tx.journal.description)
            set.add(fp)
        }
        set
    }

    /**
     * Atomically commits parsed statement transactions into the double-entry ledger.
     */
    suspend fun importStatementTransactions(
        targetAccountId: Long,
        fallbackCategoryId: Long,
        rows: List<ParsedStatementRow>
    ): Int = withContext(ioDispatcher) {
        val incomeAccount =
            database.accountDao().getAllAccounts().firstOrNull { it.type == AccountType.INCOME }
        val uncategorizedIncomeId = incomeAccount?.id ?: fallbackCategoryId

        database.withTransaction {
            var count = 0
            for (row in rows) {
                if (row.isDuplicate) continue

                if (row.debitAmount > 0.0) {
                    val journal = JournalEntryEntity(
                        timestamp = row.timestamp,
                        description = row.description,
                        referenceNo = "IMPORT-${row.timestamp}",
                        sourceType = SourceType.CSV_IMPORT
                    )
                    val legs = listOf(
                        LedgerEntryEntity(
                            journalId = 0,
                            accountId = fallbackCategoryId,
                            amount = row.debitAmount,
                            entryType = EntryType.DEBIT,
                            notes = "Imported statement debit"
                        ),
                        LedgerEntryEntity(
                            journalId = 0,
                            accountId = targetAccountId,
                            amount = row.debitAmount,
                            entryType = EntryType.CREDIT,
                            notes = "Imported statement debit"
                        )
                    )
                    database.ledgerDao().insertBalancedTransaction(journal, legs)
                    count++
                } else if (row.creditAmount > 0.0) {
                    val journal = JournalEntryEntity(
                        timestamp = row.timestamp,
                        description = row.description,
                        referenceNo = "IMPORT-${row.timestamp}",
                        sourceType = SourceType.CSV_IMPORT
                    )
                    val legs = listOf(
                        LedgerEntryEntity(
                            journalId = 0,
                            accountId = targetAccountId,
                            amount = row.creditAmount,
                            entryType = EntryType.DEBIT,
                            notes = "Imported statement credit"
                        ),
                        LedgerEntryEntity(
                            journalId = 0,
                            accountId = uncategorizedIncomeId,
                            amount = row.creditAmount,
                            entryType = EntryType.CREDIT,
                            notes = "Imported statement credit"
                        )
                    )
                    database.ledgerDao().insertBalancedTransaction(journal, legs)
                    count++
                }
            }
            count
        }
    }

    private val backupMutex = Mutex()

    /**
     * Creates an ultra-fast 1-tap local quick backup inside the sandboxed app storage.
     */
    suspend fun createQuickDatabaseBackup(
        context: Context,
        password: String? = null,
        onProgress: ((step: String, progress: Float) -> Unit)? = null
    ): LocalBackupItem = withContext(ioDispatcher) {
        backupMutex.withLock {
            DatabaseBackupEngine.createQuickBackup(
                context = context,
                database = database,
                password = password,
                onProgress = onProgress
            )
        }
    }

    /**
     * Streams the live SQLite database to an output stream (SAF) with optional AES-256-GCM encryption.
     */
    suspend fun exportDatabaseToStream(
        context: Context,
        outputStream: OutputStream,
        password: String? = null,
        onProgress: ((step: String, progress: Float) -> Unit)? = null
    ) = withContext(ioDispatcher) {
        backupMutex.withLock {
            DatabaseBackupEngine.exportDatabaseToStream(
                context = context,
                database = database,
                outputStream = outputStream,
                password = password,
                onProgress = onProgress
            )
        }
    }

    /**
     * Restores the database from an input stream with pre-flight check, safety rollback snapshot,
     * and automatic atomic replacement.
     */
    suspend fun restoreDatabaseFromStream(
        context: Context,
        inputStream: InputStream,
        password: String? = null,
        onProgress: ((step: String, progress: Float) -> Unit)? = null
    ): DatabaseRestoreResult = withContext(ioDispatcher) {
        backupMutex.withLock {
            DatabaseBackupEngine.restoreDatabaseFromStream(
                context = context,
                database = database,
                inputStream = inputStream,
                password = password,
                onProgress = onProgress
            )
        }
    }

    /**
     * Executes SQLite ATTACH merge between an external backup candidate and the live database.
     * Inserts missing accounts and deduplicated transactions without closing or restarting the app.
     */
    suspend fun mergeDatabaseFromStream(
        context: Context,
        inputStream: InputStream,
        password: String? = null,
        onProgress: ((step: String, progress: Float) -> Unit)? = null
    ): DatabaseMergeResult = withContext(ioDispatcher) {
        backupMutex.withLock {
            DatabaseBackupEngine.mergeDatabaseFromStream(
                context = context,
                database = database,
                inputStream = inputStream,
                password = password,
                onProgress = onProgress
            )
        }
    }

    /**
     * Lists existing local quick backups.
     */
    suspend fun listLocalBackups(context: Context): List<LocalBackupItem> =
        withContext(ioDispatcher) {
            DatabaseBackupEngine.listLocalBackups(context)
        }

    /**
     * Deletes a local quick backup.
     */
    suspend fun deleteLocalBackup(context: Context, fileName: String): Boolean =
        withContext(ioDispatcher) {
            DatabaseBackupEngine.deleteLocalBackup(context, fileName)
        }

    /**
     * Creates an Intent to share a backup file via Android Share Sheet.
     */
    fun createShareIntent(context: Context, backupFile: File): Intent {
        return DatabaseBackupEngine.createShareIntent(context, backupFile)
    }
}
