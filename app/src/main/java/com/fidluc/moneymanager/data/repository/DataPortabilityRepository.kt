package com.fidluc.moneymanager.data.repository

import android.content.Context
import android.content.Intent
import com.fidluc.moneymanager.core.data.portability.CsvReportGenerator
import com.fidluc.moneymanager.core.data.portability.DatabaseBackupEngine
import com.fidluc.moneymanager.core.data.portability.DatabaseMergeEngine
import com.fidluc.moneymanager.core.data.portability.DatabaseMergePreview
import com.fidluc.moneymanager.core.data.portability.DatabaseMergeResult
import com.fidluc.moneymanager.core.data.portability.DatabaseRestoreResult
import com.fidluc.moneymanager.core.data.portability.ExcelWorkbookGenerator
import com.fidluc.moneymanager.core.data.portability.LocalBackupItem
import com.fidluc.moneymanager.core.data.portability.ReportType
import com.fidluc.moneymanager.core.utils.FinancialMathUtils
import com.fidluc.moneymanager.core.utils.formatFixed
import com.fidluc.moneymanager.data.database.MoneyManagerDatabase
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.model.AccountBalanceTuple
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.EntryType
import com.fidluc.moneymanager.domain.tax.TaxPolicyConfig
import com.fidluc.moneymanager.domain.tax.TaxProfileModel
import com.fidluc.moneymanager.domain.tax.UniversalCapitalGainsEngine
import com.fidluc.moneymanager.domain.tax.UniversalTaxEngine
import com.fidluc.moneymanager.domain.tax.resolveAllowableDeductions
import com.fidluc.moneymanager.domain.tax.toFallbackProfile
import com.fidluc.moneymanager.domain.tax.toPolicyConfig
import com.fidluc.moneymanager.feature.reports.ReportPreviewSummary
import com.fidluc.moneymanager.feature.tax.TaxpayerType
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
        val analyticsDao = database.ledgerAnalyticsDao()
        val incomeList =
            analyticsDao.observeCategoryIncomeBetween(startTime, endTime).first()
                .map { it.categoryName to it.totalAmount }
                .sortedByDescending { it.second }
        val expenseList =
            analyticsDao.observeCategorySpendingBetween(startTime, endTime).first()

        CsvReportGenerator.generatePnlCsv(
            startTime = startTime,
            endTime = endTime,
            currencySymbol = currencySymbol,
            incomeCategories = incomeList,
            expenseCategories = expenseList
        )
    }

    /**
     * Generates a formal Balance Sheet CSV snapshot strictly as of [asOfTimestamp].
     */
    suspend fun generateBalanceSheetReport(
        asOfTimestamp: Long,
        currencySymbol: String
    ): String = withContext(ioDispatcher) {
        val (accounts, balances) = computeAccountBalancesAsOf(asOfTimestamp)

        CsvReportGenerator.generateBalanceSheetCsv(
            asOfTimestamp = asOfTimestamp,
            currencySymbol = currencySymbol,
            accounts = accounts,
            balances = balances
        )
    }

    private suspend fun computeAccountBalancesAsOf(
        asOfTimestamp: Long
    ): Pair<List<AccountEntity>, List<AccountBalanceTuple>> {
        val allAccounts = database.accountDao().getAllAccounts()
        val closedSnapshots = database.accountFiscalSnapshotDao().getAllClosedSnapshots()

        val cal = java.util.Calendar.getInstance()
        cal.timeInMillis = asOfTimestamp
        val targetYear = cal.get(java.util.Calendar.YEAR)
        val targetDayOfYear = cal.get(java.util.Calendar.DAY_OF_YEAR)

        var matchingFy: String? = null
        for (snap in closedSnapshots) {
            cal.timeInMillis = snap.fyEndTimestamp
            if (cal.get(java.util.Calendar.YEAR) == targetYear &&
                cal.get(java.util.Calendar.DAY_OF_YEAR) == targetDayOfYear
            ) {
                matchingFy = snap.fiscalYear
                break
            }
        }
        if (matchingFy != null) {
            val fySnapshots =
                HashMap<Long, com.fidluc.moneymanager.data.database.entity.AccountFiscalSnapshotEntity>()
            for (snap in closedSnapshots) {
                if (snap.fiscalYear == matchingFy) {
                    fySnapshots[snap.accountId] = snap
                }
            }
            val eligibleAccounts = ArrayList<AccountEntity>(allAccounts.size)
            val balances = ArrayList<AccountBalanceTuple>(allAccounts.size)
            for (acc in allAccounts) {
                if (acc.type != AccountType.ASSET &&
                    acc.type != AccountType.LIABILITY &&
                    acc.type != AccountType.EQUITY
                ) {
                    continue
                }
                val snap = fySnapshots[acc.id] ?: continue
                val bal = snap.closingBalance
                if (acc.isActive || abs(bal) >= 0.01) {
                    eligibleAccounts.add(acc)
                    balances.add(
                        AccountBalanceTuple(
                            accountId = acc.id,
                            accountName = acc.name,
                            accountType = acc.type,
                            accountSubType = acc.subType,
                            currentBalance = bal,
                            totalDebit = snap.totalDebit,
                            totalCredit = snap.totalCredit,
                            includeInNetWorth = acc.includeInNetWorth,
                            displayPercentage = acc.displayPercentage
                        )
                    )
                }
            }
            return eligibleAccounts to balances
        }

        // If closed FY snapshots exist for periods on or after the requested date,
        // historical ledger rows may have been pruned and cannot be reconstructed safely.
        val latestClosedEnd = closedSnapshots.maxOfOrNull { it.fyEndTimestamp }
        if (latestClosedEnd != null && asOfTimestamp < latestClosedEnd) {
            throw IllegalArgumentException(
                "Historical balance sheet for the selected date cannot be reconstructed after fiscal year closing/pruning. Choose a closed fiscal year end date or a date after the latest closed fiscal year."
            )
        }

        val flows = database.ledgerDao()
            .getAccountPeriodFlowsBetween(0L, asOfTimestamp)
            .associateBy { it.accountId }

        val eligibleAccounts = ArrayList<AccountEntity>(allAccounts.size)
        val balances = ArrayList<AccountBalanceTuple>(allAccounts.size)
        for (acc in allAccounts) {
            if (acc.type != AccountType.ASSET &&
                acc.type != AccountType.LIABILITY &&
                acc.type != AccountType.EQUITY
            ) {
                continue
            }
            val flow = flows[acc.id]
            val debit = flow?.totalDebit ?: 0.0
            val credit = flow?.totalCredit ?: 0.0
            val bal = when (acc.type) {
                AccountType.ASSET -> debit - credit
                AccountType.LIABILITY, AccountType.EQUITY -> credit - debit
                AccountType.INCOME, AccountType.EXPENSE -> 0.0
            }
            if (acc.isActive || abs(bal) >= 0.01) {
                eligibleAccounts.add(acc)
                balances.add(
                    AccountBalanceTuple(
                        accountId = acc.id,
                        accountName = acc.name,
                        accountType = acc.type,
                        accountSubType = acc.subType,
                        currentBalance = bal,
                        totalDebit = debit,
                        totalCredit = credit,
                        includeInNetWorth = acc.includeInNetWorth,
                        displayPercentage = acc.displayPercentage
                    )
                )
            }
        }
        return eligibleAccounts to balances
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
            database.ledgerAnalyticsDao().observeCategorySpendingBetween(startTime, endTime).first()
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
        currencySymbol: String,
        config: TaxPolicyConfig = TaxPolicyConfig(),
        profile: TaxProfileModel? = null
    ): String = withContext(ioDispatcher) {
        val trades = database.investmentTradeDao().observeTradesBetween(startTime, endTime).first()
        val prepaid =
            database.ledgerAnalyticsDao().observePrepaidTaxTotalsBetween(startTime, endTime).first()
        val effectiveProfile = profile ?: config.toFallbackProfile()
        val cgSummary = UniversalCapitalGainsEngine.computeCapitalGains(trades, effectiveProfile)
        val stcgPct = formatFixed(effectiveProfile.stcgRate * 100.0, 1)
        val ltcgPct = formatFixed(effectiveProfile.ltcgRate * 100.0, 1)
        val ltcgLabel = if (effectiveProfile.ltcgAnnualExemption > 0.0) {
            "Equity LTCG ($ltcgPct% above $currencySymbol${
                formatFixed(
                    effectiveProfile.ltcgAnnualExemption,
                    0
                )
            } exemption)"
        } else {
            "Equity LTCG ($ltcgPct% flat)"
        }
        CsvReportGenerator.generateTaxCapitalGainsCsv(
            startTime = startTime,
            endTime = endTime,
            currencySymbol = currencySymbol,
            summary = cgSummary,
            advanceTaxPaid = prepaid.advanceTaxPaid,
            tdsWithheld = prepaid.tdsWithheld,
            stcgLabel = "Equity STCG ($stcgPct% flat)",
            ltcgLabel = ltcgLabel
        )
    }

    /**
     * Computes a tax export context matching [com.fidluc.moneymanager.feature.tax.TaxRegimesViewModel]
     * so Fiscal-Year Workbook exports from Financial Reports carry accurate income tax, deductions, and cess.
     */
    suspend fun computeFiscalYearTaxContext(
        startTime: Long,
        endTime: Long,
        taxpayerType: TaxpayerType,
        taxProfile: TaxProfileModel?,
        taxPolicyConfig: TaxPolicyConfig
    ): ExcelWorkbookGenerator.TaxWorkbookExportContext = withContext(ioDispatcher) {
        if (taxProfile == null) {
            return@withContext ExcelWorkbookGenerator.TaxWorkbookExportContext(
                taxpayerType = taxpayerType,
                taxPolicyConfig = taxPolicyConfig,
                cessOrSurtaxPct = taxPolicyConfig.cessOrSurtaxPct,
                applyCessToCapitalGains = taxPolicyConfig.applyCessToCapitalGains
            )
        }
        val analyticsDao = database.ledgerAnalyticsDao()
        val incomeCats = analyticsDao.observeCategoryIncomeBetween(startTime, endTime).first()
        val spendingCats = analyticsDao.observeCategorySpendingBetween(startTime, endTime).first()
        val ytdGross = incomeCats.sumOf { it.totalAmount }
        val trades = database.investmentTradeDao().observeTradesBetween(startTime, endTime).first()
        val prepaid = analyticsDao.observePrepaidTaxTotalsBetween(startTime, endTime).first()
        val effectivePolicy = taxProfile.toPolicyConfig(taxPolicyConfig)
        val allowableDeductions = resolveAllowableDeductions(
            profile = taxProfile,
            policyConfig = effectivePolicy,
            spendingCats = spendingCats,
            incomeCats = incomeCats
        )
        val cgSummary = UniversalCapitalGainsEngine.computeCapitalGains(
            trades = trades,
            profile = taxProfile
        )
        val ytdAssessment = UniversalTaxEngine.calculateTax(
            grossIncome = ytdGross,
            allowableDeductions = allowableDeductions,
            capitalGainsTax = cgSummary.totalCapitalGainsTax,
            prepaidCredits = prepaid.tdsWithheld + prepaid.advanceTaxPaid,
            profile = taxProfile
        )
        val ytdIncomeTaxOnly = if (taxProfile.cessOrSurtaxPct > 0.0) {
            FinancialMathUtils.roundFiat(
                ytdAssessment.taxAfterRebate * (1.0 + taxProfile.cessOrSurtaxPct / 100.0)
            )
        } else {
            FinancialMathUtils.roundFiat(ytdAssessment.taxAfterRebate)
        }
        ExcelWorkbookGenerator.TaxWorkbookExportContext(
            taxpayerType = taxpayerType,
            profileName = taxProfile.displayName,
            estimatedIncomeTax = ytdIncomeTaxOnly,
            allowableDeductions = ytdAssessment.allowableDeductions,
            standardDeduction = taxProfile.standardDeduction,
            taxProfile = taxProfile,
            taxPolicyConfig = effectivePolicy,
            cessOrSurtaxPct = taxProfile.cessOrSurtaxPct,
            applyCessToCapitalGains = taxProfile.applyCessToCapitalGains
        )
    }

    /**
     * Streams a multi-sheet Fiscal-Year `.xlsx` workbook directly into [outputStream].
     */
    suspend fun exportFiscalYearWorkbookXlsx(
        startTime: Long,
        endTime: Long,
        outputStream: OutputStream,
        taxContext: ExcelWorkbookGenerator.TaxWorkbookExportContext? = null
    ): Int = withContext(ioDispatcher) {
        ExcelWorkbookGenerator.generateFiscalYearWorkbook(
            database = database,
            startTime = startTime,
            endTime = endTime,
            outputStream = outputStream,
            taxContext = taxContext
        )
    }

    /**
     * Computes live 3-metric summary totals for the selected report & date range.
     */
    suspend fun computeReportPreview(
        reportType: ReportType,
        startTime: Long,
        endTime: Long,
        taxPolicyConfig: TaxPolicyConfig = TaxPolicyConfig(),
        taxProfile: TaxProfileModel? = null
    ): ReportPreviewSummary = withContext(ioDispatcher) {
        when (reportType) {
            ReportType.PNL -> {
                val income =
                    database.ledgerAnalyticsDao().observeCategoryIncomeBetween(startTime, endTime)
                        .first()
                        .sumOf { it.totalAmount }
                val expenses =
                    database.ledgerAnalyticsDao().observeCategorySpendingBetween(startTime, endTime)
                        .first()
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
                val (_, balances) = computeAccountBalancesAsOf(endTime)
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
                    database.ledgerAnalyticsDao().observePrepaidTaxTotalsBetween(startTime, endTime)
                        .first()
                val effectiveProfile = taxProfile ?: taxPolicyConfig.toFallbackProfile()
                val cg = UniversalCapitalGainsEngine.computeCapitalGains(
                    trades,
                    profile = effectiveProfile
                )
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
                    database.ledgerAnalyticsDao().observeCategorySpendingBetween(startTime, endTime)
                        .first()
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

            ReportType.FISCAL_YEAR_WORKBOOK -> {
                val income =
                    database.ledgerAnalyticsDao().observeCategoryIncomeBetween(startTime, endTime)
                        .first()
                        .sumOf { it.totalAmount }
                val expenses =
                    database.ledgerAnalyticsDao().observeCategorySpendingBetween(startTime, endTime)
                        .first()
                        .sumOf { it.totalAmount }
                val txCount =
                    database.ledgerDao().countNonVoidedTransactionsBetween(startTime, endTime)
                ReportPreviewSummary(
                    title = "Fiscal-Year Excel Package (.xlsx)",
                    metric1Label = "Active Transactions",
                    metric1Override = "$txCount entries",
                    metric2Label = "Total Revenues",
                    metric2Value = income,
                    netLabel = "Net Surplus / (Deficit)",
                    netValue = income - expenses,
                    isNetFavorable = (income - expenses) >= 0.0
                )
            }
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

    suspend fun prepareMergePreview(
        context: Context,
        inputStream: InputStream,
        password: String? = null,
        onProgress: ((step: String, progress: Float) -> Unit)? = null
    ): DatabaseMergePreview = withContext(ioDispatcher) {
        backupMutex.withLock {
            DatabaseMergeEngine.prepareMergePreview(
                context = context,
                database = database,
                inputStream = inputStream,
                password = password,
                onProgress = onProgress
            )
        }
    }

    suspend fun commitPreparedMerge(
        preview: DatabaseMergePreview,
        onProgress: ((step: String, progress: Float) -> Unit)? = null
    ): DatabaseMergeResult = withContext(ioDispatcher) {
        backupMutex.withLock {
            DatabaseMergeEngine.commitPreparedMerge(
                database = database,
                preview = preview,
                onProgress = onProgress
            )
        }
    }

    suspend fun cancelPreparedMerge(preview: DatabaseMergePreview) = withContext(ioDispatcher) {
        DatabaseMergeEngine.cancelPreparedMerge(preview)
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
