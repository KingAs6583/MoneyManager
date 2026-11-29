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
import com.fidluc.moneymanager.core.data.portability.ReportType
import com.fidluc.moneymanager.core.utils.FinancialMathUtils
import com.fidluc.moneymanager.data.database.MoneyManagerDatabase
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.JournalEntryEntity
import com.fidluc.moneymanager.data.database.entity.LedgerEntryEntity
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.EntryType
import com.fidluc.moneymanager.data.database.model.SourceType
import com.fidluc.moneymanager.feature.reports.ReportPreviewSummary
import com.fidluc.moneymanager.feature.tax.engine.CapitalGainsTaxEngine
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import kotlin.math.abs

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
     * Generates a ranked Category Spend Summary CSV.
     */
    suspend fun generateCategorySpendReport(
        startTime: Long,
        endTime: Long,
        currencySymbol: String
    ): String = withContext(ioDispatcher) {
        val expenseList =
            database.ledgerDao().observeCategorySpendingBetween(startTime, endTime).first()
        CsvReportGenerator.generateCategorySpendCsv(
            startTime = startTime,
            endTime = endTime,
            currencySymbol = currencySymbol,
            expenseCategories = expenseList
        )
    }

    /**
     * Generates a Capital Gains & Prepaid Tax Summary CSV.
     */
    suspend fun generateTaxCapitalGainsReport(
        startTime: Long,
        endTime: Long,
        currencySymbol: String
    ): String = withContext(ioDispatcher) {
        val trades = database.investmentTradeDao().observeTradesBetween(startTime, endTime).first()
        val prepaid =
            database.ledgerDao().observePrepaidTaxTotalsBetween(startTime, endTime).first()
        val cgSummary = CapitalGainsTaxEngine.computeCapitalGains(trades)
        CsvReportGenerator.generateTaxCapitalGainsCsv(
            startTime = startTime,
            endTime = endTime,
            currencySymbol = currencySymbol,
            summary = cgSummary,
            advanceTaxPaid = prepaid.advanceTaxPaid,
            tdsWithheld = prepaid.tdsWithheld
        )
    }

    /**
     * Computes live 3-metric summary totals for the selected report & date range.
     */
    suspend fun computeReportPreview(
        reportType: ReportType,
        startTime: Long,
        endTime: Long
    ): ReportPreviewSummary = withContext(ioDispatcher) {
        when (reportType) {
            ReportType.PNL -> {
                val income =
                    database.ledgerDao().observeCategoryIncomeBetween(startTime, endTime).first()
                        .sumOf { it.totalAmount }
                val expenses =
                    database.ledgerDao().observeCategorySpendingBetween(startTime, endTime).first()
                        .sumOf { it.totalAmount }
                ReportPreviewSummary(
                    title = "Income & Expense Statement",
                    metric1Label = "Total Revenues",
                    metric1Value = income,
                    metric2Label = "Total Expenses",
                    metric2Value = expenses,
                    netLabel = "Net Operating Surplus",
                    netValue = income - expenses,
                    isNetFavorable = (income - expenses) >= 0.0
                )
            }

            ReportType.BALANCE_SHEET -> {
                val balances = database.accountDao().observeAllAccountBalances().first()
                val totalAssets = balances.filter { it.accountType == AccountType.ASSET }
                    .sumOf { it.currentBalance }
                val totalLiabilities = balances.filter { it.accountType == AccountType.LIABILITY }
                    .sumOf { it.currentBalance }
                ReportPreviewSummary(
                    title = "Statement of Financial Position",
                    metric1Label = "Total Assets",
                    metric1Value = totalAssets,
                    metric2Label = "Total Liabilities",
                    metric2Value = totalLiabilities,
                    netLabel = "Net Equity / Worth",
                    netValue = totalAssets - totalLiabilities,
                    isNetFavorable = (totalAssets - totalLiabilities) >= 0.0
                )
            }

            ReportType.LEDGER_LOG -> {
                val txs = database.ledgerDao().getTransactionsForDateRangeSync(startTime, endTime)
                val journalCount = txs.size
                val legCount = txs.sumOf { it.legs.size }
                val totalVolume = txs.sumOf { tx ->
                    tx.legs.filter { it.entryType == EntryType.DEBIT }.sumOf { it.amount }
                }
                ReportPreviewSummary(
                    title = "Double-Entry Audit Journal",
                    metric1Label = "Journals",
                    metric1Override = "$journalCount entries",
                    metric2Label = "Ledger Legs",
                    metric2Override = "$legCount legs",
                    netLabel = "Gross Volume",
                    netValue = totalVolume,
                    isNetFavorable = true
                )
            }

            ReportType.TAX_CAPITAL_GAINS -> {
                val trades =
                    database.investmentTradeDao().observeTradesBetween(startTime, endTime).first()
                val prepaid =
                    database.ledgerDao().observePrepaidTaxTotalsBetween(startTime, endTime).first()
                val cg = CapitalGainsTaxEngine.computeCapitalGains(trades)
                val totalGains = cg.totalRealizedGains
                val netDue =
                    cg.totalCapitalGainsTax - (prepaid.advanceTaxPaid + prepaid.tdsWithheld)
                ReportPreviewSummary(
                    title = "Capital Gains & Tax Summary",
                    metric1Label = "Realized Gains",
                    metric1Value = totalGains,
                    metric2Label = "Est. Tax Liability",
                    metric2Value = cg.totalCapitalGainsTax,
                    netLabel = if (netDue < 0.0) "Refund Due" else "Net Tax Payable",
                    netValue = abs(netDue),
                    isNetFavorable = netDue <= 0.0
                )
            }

            ReportType.CATEGORY_SPEND -> {
                val categories =
                    database.ledgerDao().observeCategorySpendingBetween(startTime, endTime).first()
                        .sortedByDescending { it.totalAmount }
                val totalSpend = categories.sumOf { it.totalAmount }
                val topCategory = categories.firstOrNull()?.categoryName ?: "None"
                ReportPreviewSummary(
                    title = "Category Spend Summary",
                    metric1Label = "Top Category",
                    metric1Override = topCategory,
                    metric2Label = "Active Categories",
                    metric2Override = "${categories.size} categories",
                    netLabel = "Total Spent",
                    netValue = totalSpend,
                    isNetFavorable = totalSpend <= 0.0
                )
            }
        }
    }

    /**
     * Gathers all existing fingerprints for an account to prevent duplicate imports.
     */
    suspend fun getExistingFingerprints(accountId: Long): Set<String> = withContext(ioDispatcher) {
        val set = mutableSetOf<String>()
        val pageSize = 2000
        var offset = 0
        while (true) {
            val page = database.ledgerDao()
                .observeTransactionsForAccount(accountId, limit = pageSize, offset = offset)
                .first()
            for (tx in page) {
                val amount = tx.legs.firstOrNull { it.accountId == accountId }?.amount ?: 0.0
                val fp = BankStatementParser.computeFingerprint(
                    accountId,
                    tx.journal.timestamp,
                    amount,
                    tx.journal.description
                )
                set.add(fp)
            }
            if (page.size < pageSize) break
            offset += pageSize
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
        val uncategorizedIncomeId = incomeAccount?.id ?: database.accountDao().insertAccount(
            AccountEntity(
                name = "Uncategorized Income",
                type = AccountType.INCOME,
                subType = AccountSubType.INCOME_CATEGORY
            )
        )

        val eligibleRows = rows.filter { !it.isDuplicate && it.isIncluded }
        var count = 0
        for (chunk in eligibleRows.chunked(100)) {
            database.withTransaction {
                for (row in chunk) {
                    val roundedDebit = FinancialMathUtils.roundFiat(row.debitAmount)
                    val roundedCredit = FinancialMathUtils.roundFiat(row.creditAmount)

                    if (roundedDebit > 0.0) {
                        val debitCategoryId =
                            row.suggestedCategoryId?.takeIf { it > 0L } ?: fallbackCategoryId
                        val journal = JournalEntryEntity(
                            timestamp = row.timestamp,
                            description = row.description,
                            referenceNo = "IMPORT-${row.timestamp}",
                            sourceType = SourceType.CSV_IMPORT
                        )
                        val legs = listOf(
                            LedgerEntryEntity(
                                journalId = 0,
                                accountId = debitCategoryId,
                                amount = roundedDebit,
                                entryType = EntryType.DEBIT,
                                notes = "Imported statement debit"
                            ),
                            LedgerEntryEntity(
                                journalId = 0,
                                accountId = targetAccountId,
                                amount = roundedDebit,
                                entryType = EntryType.CREDIT,
                                notes = "Imported statement debit"
                            )
                        )
                        database.ledgerDao().insertBalancedTransaction(journal, legs)
                        count++
                    } else if (roundedCredit > 0.0) {
                        val creditCategoryId =
                            row.suggestedCategoryId?.takeIf { it > 0L } ?: uncategorizedIncomeId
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
                                amount = roundedCredit,
                                entryType = EntryType.DEBIT,
                                notes = "Imported statement credit"
                            ),
                            LedgerEntryEntity(
                                journalId = 0,
                                accountId = creditCategoryId,
                                amount = roundedCredit,
                                entryType = EntryType.CREDIT,
                                notes = "Imported statement credit"
                            )
                        )
                        database.ledgerDao().insertBalancedTransaction(journal, legs)
                        count++
                    }
                }
            }
        }
        count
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
