package com.fidluc.moneymanager.core.data.portability

import com.fidluc.moneymanager.core.utils.DateUtils
import com.fidluc.moneymanager.core.utils.FinancialMathUtils
import com.fidluc.moneymanager.data.database.MoneyManagerDatabase
import com.fidluc.moneymanager.data.database.dao.AccountPeriodFlowTuple
import com.fidluc.moneymanager.data.database.dao.EnvelopePeriodFlowTuple
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.CategorySpendingTuple
import com.fidluc.moneymanager.data.database.model.EntryType
import com.fidluc.moneymanager.data.database.model.EnvelopeType
import com.fidluc.moneymanager.data.database.model.JournalWithLegs
import com.fidluc.moneymanager.data.database.model.PrepaidTaxTotalsTuple
import com.fidluc.moneymanager.domain.investment.SystemTradingAccounts
import com.fidluc.moneymanager.domain.tax.CapitalGainsSummary
import com.fidluc.moneymanager.domain.tax.FiscalYearTaxRunner
import com.fidluc.moneymanager.domain.tax.TaxDeductions
import com.fidluc.moneymanager.domain.tax.TaxPolicyConfig
import com.fidluc.moneymanager.domain.tax.TaxProfileModel
import com.fidluc.moneymanager.domain.tax.UniversalCapitalGainsEngine
import com.fidluc.moneymanager.domain.tax.toFallbackProfile
import com.fidluc.moneymanager.feature.tax.TaxpayerType
import com.fidluc.sheetstream.PredefinedStyle
import com.fidluc.sheetstream.SheetStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.BufferedOutputStream
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * Memory-safe, GC-friendly streaming `.xlsx` workbook generator powered by [SheetStream].
 *
 * Produces:
 * 1. `Summary_Accounts` - Opening Balance, Inflows, Outflows, Net Change, Closing Balance per Asset/Liability account.
 * 2. `Profit_and_Loss` - Income & Expense categories for the period with Excel `SUM` and Net Surplus formulas.
 * 3. `Balance_Sheet` - Closing Asset & Liability balances as of `endTime` with Net Worth formula.
 * 4. Non-empty monthly transaction sheets (`MMM_yyyy`), streamed in 250-row pages from SQLite.
 */
object ExcelWorkbookGenerator {

    private const val PAGE_SIZE = 250

    private data class AccountSummaryRow(
        val name: String,
        val type: AccountType,
        val openingBalance: Double,
        val inflows: Double,
        val outflows: Double,
        val netChange: Double,
        val closingBalance: Double
    )

    private data class EnvelopeSummaryRow(
        val name: String,
        val type: EnvelopeType,
        val openingBalance: Double,
        val allocated: Double,
        val spent: Double,
        val netChange: Double,
        val closingBalance: Double
    )

    private data class MonthSlice(
        val sheetName: String,
        val startMs: Long,
        val endMs: Long
    )

    data class TaxWorkbookExportContext(
        val taxpayerType: TaxpayerType,
        val profileName: String = "",
        val estimatedIncomeTax: Double = 0.0,
        val allowableDeductions: Double = 0.0,
        val standardDeduction: Double? = null,
        val priorYearStcl: Double = 0.0,
        val priorYearLtcl: Double = 0.0,
        val taxProfile: TaxProfileModel? = null,
        val taxPolicyConfig: TaxPolicyConfig = TaxPolicyConfig(),
        val cessOrSurtaxPct: Double? = null,
        val applyCessToCapitalGains: Boolean = true,
        val deductibleOperatingExpenses: Double? = null
    )

    /**
     * Runs [FiscalYearTaxRunner] and assembles a [TaxWorkbookExportContext] for `.xlsx` exports.
     */
    fun buildWorkbookExportContext(
        taxpayerType: TaxpayerType,
        taxProfile: TaxProfileModel,
        taxPolicyConfig: TaxPolicyConfig,
        incomeCats: List<CategorySpendingTuple>,
        spendingCats: List<CategorySpendingTuple>,
        prepaid: PrepaidTaxTotalsTuple,
        capitalGainsSummary: CapitalGainsSummary,
        userDeductions: TaxDeductions? = null,
        useItemizedDeductions: Boolean = false
    ): TaxWorkbookExportContext {
        val runResult = FiscalYearTaxRunner.run(
            profile = taxProfile,
            policyConfig = taxPolicyConfig,
            incomeCats = incomeCats,
            spendingCats = spendingCats,
            prepaid = prepaid,
            capitalGainsSummary = capitalGainsSummary,
            userDeductions = userDeductions,
            useItemizedDeductions = useItemizedDeductions,
            taxpayerType = taxpayerType
        )
        val tradingExpenseNames = FiscalYearTaxRunner.TRADING_EXPENSE_CATEGORY_NAMES
            .map { it.lowercase(Locale.ROOT) }
            .toSet()
        val filteredDeductibleExpenses = round2(
            spendingCats
                .filterNot { it.categoryName.lowercase(Locale.ROOT) in tradingExpenseNames }
                .sumOf { it.totalAmount }
        )
        return TaxWorkbookExportContext(
            taxpayerType = taxpayerType,
            profileName = taxProfile.displayName,
            estimatedIncomeTax = runResult.ytdIncomeTaxOnly,
            allowableDeductions = runResult.assessment.allowableDeductions,
            standardDeduction = taxProfile.standardDeduction,
            priorYearStcl = userDeductions?.priorYearStcl ?: 0.0,
            priorYearLtcl = userDeductions?.priorYearLtcl ?: 0.0,
            taxProfile = taxProfile,
            taxPolicyConfig = runResult.effectivePolicy,
            cessOrSurtaxPct = taxProfile.cessOrSurtaxPct,
            applyCessToCapitalGains = taxProfile.applyCessToCapitalGains,
            deductibleOperatingExpenses = filteredDeductibleExpenses
        )
    }

    suspend fun generateFiscalYearWorkbook(
        database: MoneyManagerDatabase,
        startTime: Long,
        endTime: Long,
        outputStream: OutputStream,
        taxContext: TaxWorkbookExportContext? = null
    ): Int = withContext(Dispatchers.IO) {
        val accountDao = database.accountDao()
        val ledgerDao = database.ledgerDao()

        val allAccounts = accountDao.getAllAccounts()
        val accountById = HashMap<Long, AccountEntity>(allAccounts.size * 2)
        for (acc in allAccounts) {
            accountById[acc.id] = acc
        }

        val openingFlows: Map<Long, AccountPeriodFlowTuple> = if (startTime > 0L) {
            ledgerDao.getAccountPeriodFlowsBetween(0L, startTime - 1L).associateBy { it.accountId }
        } else {
            emptyMap()
        }
        val periodFlows: Map<Long, AccountPeriodFlowTuple> =
            ledgerDao.getAccountPeriodFlowsBetween(startTime, endTime).associateBy { it.accountId }

        val balanceSheetSummaries = ArrayList<AccountSummaryRow>()
        val incomeRows = ArrayList<Pair<String, Double>>()
        val expenseRows = ArrayList<Pair<String, Double>>()

        for (acc in allAccounts) {
            val openFlow = openingFlows[acc.id]
            val periodFlow = periodFlows[acc.id]
            val openDebit = openFlow?.totalDebit ?: 0.0
            val openCredit = openFlow?.totalCredit ?: 0.0
            val periodDebit = periodFlow?.totalDebit ?: 0.0
            val periodCredit = periodFlow?.totalCredit ?: 0.0

            when (acc.type) {
                AccountType.ASSET -> {
                    val opening = round2(openDebit - openCredit)
                    val inflows = round2(periodDebit)
                    val outflows = round2(periodCredit)
                    val netChange = round2(inflows - outflows)
                    val closing = round2(opening + netChange)
                    balanceSheetSummaries.add(
                        AccountSummaryRow(
                            acc.name,
                            acc.type,
                            opening,
                            inflows,
                            outflows,
                            netChange,
                            closing
                        )
                    )
                }

                AccountType.LIABILITY -> {
                    val opening = round2(openCredit - openDebit)
                    val inflows = round2(periodCredit)
                    val outflows = round2(periodDebit)
                    val netChange = round2(inflows - outflows)
                    val closing = round2(opening + netChange)
                    balanceSheetSummaries.add(
                        AccountSummaryRow(
                            acc.name,
                            acc.type,
                            opening,
                            inflows,
                            outflows,
                            netChange,
                            closing
                        )
                    )
                }

                AccountType.INCOME -> {
                    val amount = round2(periodCredit - periodDebit)
                    if (amount != 0.0) incomeRows.add(acc.name to amount)
                }

                AccountType.EXPENSE -> {
                    val amount = round2(periodDebit - periodCredit)
                    if (amount != 0.0) expenseRows.add(acc.name to amount)
                }

                AccountType.EQUITY -> {
                    val opening = round2(openCredit - openDebit)
                    val inflows = round2(periodCredit)
                    val outflows = round2(periodDebit)
                    val netChange = round2(inflows - outflows)
                    val closing = round2(opening + netChange)
                    if (acc.isActive || kotlin.math.abs(closing) >= 0.01 || inflows != 0.0 || outflows != 0.0) {
                        balanceSheetSummaries.add(
                            AccountSummaryRow(
                                acc.name,
                                acc.type,
                                opening,
                                inflows,
                                outflows,
                                netChange,
                                closing
                            )
                        )
                    }
                }
            }
        }

        balanceSheetSummaries.sortWith(compareBy<AccountSummaryRow> { it.type.name }.thenBy { it.name })
        incomeRows.sortByDescending { it.second }
        expenseRows.sortByDescending { it.second }

        val envelopeDao = database.envelopeDao()
        val allEnvelopes = envelopeDao.getAllEnvelopes()
        val envelopeSummaries = ArrayList<EnvelopeSummaryRow>(allEnvelopes.size)
        if (allEnvelopes.isNotEmpty()) {
            val envOpeningFlows: Map<Long, EnvelopePeriodFlowTuple> = if (startTime > 0L) {
                envelopeDao.getEnvelopePeriodFlowsBetween(0L, startTime - 1L)
                    .associateBy { it.envelopeId }
            } else {
                emptyMap()
            }
            val envPeriodFlows: Map<Long, EnvelopePeriodFlowTuple> =
                envelopeDao.getEnvelopePeriodFlowsBetween(startTime, endTime)
                    .associateBy { it.envelopeId }

            for (env in allEnvelopes) {
                val openFlow = envOpeningFlows[env.id]
                val periodFlow = envPeriodFlows[env.id]
                val opening =
                    round2((openFlow?.totalAllocated ?: 0.0) - (openFlow?.totalSpent ?: 0.0))
                val allocated = round2(periodFlow?.totalAllocated ?: 0.0)
                val spent = round2(periodFlow?.totalSpent ?: 0.0)
                val netChange = round2(allocated - spent)
                val closing = round2(opening + netChange)
                if (!env.isArchived || opening != 0.0 || allocated != 0.0 || spent != 0.0) {
                    envelopeSummaries.add(
                        EnvelopeSummaryRow(
                            name = env.name,
                            type = env.envelopeType,
                            openingBalance = opening,
                            allocated = allocated,
                            spent = spent,
                            netChange = netChange,
                            closingBalance = closing
                        )
                    )
                }
            }
        }

        // Pre-scan monthly buckets with O(1) COUNT(*) so empty months are skipped.
        val monthSlices = buildNonEmptyMonthSlices(startTime, endTime) { mStart, mEnd ->
            ledgerDao.countNonVoidedTransactionsBetween(mStart, mEnd) > 0
        }

        val periodTrades =
            database.investmentTradeDao().observeTradesBetween(startTime, endTime).first()
        val prepaidTax =
            database.ledgerAnalyticsDao().observePrepaidTaxTotalsBetween(startTime, endTime).first()
        val effectiveTaxPolicyConfig = taxContext?.taxPolicyConfig ?: TaxPolicyConfig()
        val effectiveProfile = taxContext?.taxProfile ?: effectiveTaxPolicyConfig.toFallbackProfile(
            displayName = taxContext?.profileName.orEmpty().ifBlank { "Export Baseline" },
            standardDeduction = taxContext?.standardDeduction,
            cessOrSurtaxPct = taxContext?.cessOrSurtaxPct,
            applyCessToCapitalGains = taxContext?.applyCessToCapitalGains
        )
        val cgSummary = UniversalCapitalGainsEngine.computeCapitalGains(
            trades = periodTrades,
            profile = effectiveProfile,
            priorYearStcl = taxContext?.priorYearStcl ?: 0.0,
            priorYearLtcl = taxContext?.priorYearLtcl ?: 0.0
        )
        val totalOperatingIncome = round2(incomeRows.sumOf { it.second })
        val totalOperatingExpenses = round2(expenseRows.sumOf { it.second })
        val journalAwareExpenseRows = database.ledgerAnalyticsDao()
            .observeCategorySpendingExcludingTradingIntentBetween(
                startTime = startTime,
                endTime = endTime,
                excludedCategoryNames = FiscalYearTaxRunner.TRADING_EXPENSE_CATEGORY_NAMES
            ).first()
        val businessOperatingExpenses = round2(
            journalAwareExpenseRows.sumOf { it.totalAmount }
        )
        val taxableOperatingIncome = round2(
            incomeRows
                .filterNot {
                    it.first.equals(
                        SystemTradingAccounts.REALIZED_CAPITAL_GAIN,
                        ignoreCase = true
                    )
                }
                .sumOf { it.second } + cgSummary.tradingBusinessGains
        )

        val dateFormatter = DateUtils.getFormatter("yyyy-MM-dd", Locale.US)
        val reusableDate = Date()
        val debitBuilder = StringBuilder(64)
        val creditBuilder = StringBuilder(64)
        var totalExportedTxCount = 0

        BufferedOutputStream(outputStream, 16 * 1024).use { buffered ->
            SheetStream(buffered).use { workbook ->
                // 1. Summary_Accounts
                workbook.sheet("Summary_Accounts") {
                    setColumnWidths(28.0, 14.0, 18.0, 16.0, 16.0, 16.0, 18.0)
                    freezeHeaderRow()
                    headerRow(
                        "Account Name",
                        "Type",
                        "Opening Balance",
                        "Inflows",
                        "Outflows",
                        "Net Change",
                        "Closing Balance"
                    )
                    for (item in balanceSheetSummaries) {
                        row {
                            cell(item.name)
                            cell(item.type.name)
                            cell(item.openingBalance, PredefinedStyle.CURRENCY)
                            cell(item.inflows, PredefinedStyle.INCOME)
                            cell(item.outflows, PredefinedStyle.EXPENSE)
                            cell(item.netChange, PredefinedStyle.CURRENCY)
                            cell(item.closingBalance, PredefinedStyle.CURRENCY)
                        }
                    }
                    if (balanceSheetSummaries.isNotEmpty()) {
                        val lastDataRow = 1 + balanceSheetSummaries.size
                        row {
                            cell("TOTAL", PredefinedStyle.BOLD)
                            cell("", PredefinedStyle.BOLD)
                            formula("SUM(C2:C$lastDataRow)", PredefinedStyle.BOLD)
                            formula("SUM(D2:D$lastDataRow)", PredefinedStyle.BOLD)
                            formula("SUM(E2:E$lastDataRow)", PredefinedStyle.BOLD)
                            formula("SUM(F2:F$lastDataRow)", PredefinedStyle.BOLD)
                            formula("SUM(G2:G$lastDataRow)", PredefinedStyle.BOLD)
                        }
                    }
                }

                // 2. Profit_and_Loss
                workbook.sheet("Profit_and_Loss") {
                    setColumnWidths(34.0, 18.0, 20.0)
                    freezeHeaderRow()
                    headerRow("Category", "Section", "Amount")
                    var currentRow = 1

                    val incomeStart = currentRow + 1
                    for ((catName, amount) in incomeRows) {
                        row {
                            cell(catName)
                            cell("INCOME")
                            cell(amount, PredefinedStyle.INCOME)
                        }
                        currentRow++
                    }
                    val incomeEnd = currentRow
                    val totalIncomeRow = currentRow + 1
                    row {
                        cell("Total Income", PredefinedStyle.BOLD)
                        cell("", PredefinedStyle.BOLD)
                        if (incomeRows.isNotEmpty()) {
                            formula("SUM(C$incomeStart:C$incomeEnd)", PredefinedStyle.BOLD)
                        } else {
                            cell(0.0, PredefinedStyle.BOLD)
                        }
                    }
                    currentRow++

                    val expenseStart = currentRow + 1
                    for ((catName, amount) in expenseRows) {
                        row {
                            cell(catName)
                            cell("EXPENSE")
                            cell(amount, PredefinedStyle.EXPENSE)
                        }
                        currentRow++
                    }
                    val expenseEnd = currentRow
                    val totalExpenseRow = currentRow + 1
                    row {
                        cell("Total Expenses", PredefinedStyle.BOLD)
                        cell("", PredefinedStyle.BOLD)
                        if (expenseRows.isNotEmpty()) {
                            formula("SUM(C$expenseStart:C$expenseEnd)", PredefinedStyle.BOLD)
                        } else {
                            cell(0.0, PredefinedStyle.BOLD)
                        }
                    }

                    row {
                        cell("Net Surplus / (Deficit)", PredefinedStyle.BOLD)
                        cell("", PredefinedStyle.BOLD)
                        formula("C$totalIncomeRow-C$totalExpenseRow", PredefinedStyle.BOLD)
                    }
                }

                // 3. Balance_Sheet
                workbook.sheet("Balance_Sheet") {
                    setColumnWidths(34.0, 18.0, 20.0)
                    freezeHeaderRow()
                    headerRow("Account", "Group", "Closing Balance")
                    var currentRow = 1

                    val assets = balanceSheetSummaries.filter { it.type == AccountType.ASSET }
                    val liabilities =
                        balanceSheetSummaries.filter { it.type == AccountType.LIABILITY }
                    val equities = balanceSheetSummaries.filter { it.type == AccountType.EQUITY }

                    val assetStart = currentRow + 1
                    for (a in assets) {
                        row {
                            cell(a.name)
                            cell("ASSET")
                            cell(a.closingBalance, PredefinedStyle.CURRENCY)
                        }
                        currentRow++
                    }
                    val assetEnd = currentRow
                    val totalAssetRow = currentRow + 1
                    row {
                        cell("Total Assets", PredefinedStyle.BOLD)
                        cell("", PredefinedStyle.BOLD)
                        if (assets.isNotEmpty()) {
                            formula("SUM(C$assetStart:C$assetEnd)", PredefinedStyle.BOLD)
                        } else {
                            cell(0.0, PredefinedStyle.BOLD)
                        }
                    }
                    currentRow++

                    val liabStart = currentRow + 1
                    for (l in liabilities) {
                        row {
                            cell(l.name)
                            cell("LIABILITY")
                            cell(l.closingBalance, PredefinedStyle.CURRENCY)
                        }
                        currentRow++
                    }
                    val liabEnd = currentRow
                    val totalLiabRow = currentRow + 1
                    row {
                        cell("Total Liabilities", PredefinedStyle.BOLD)
                        cell("", PredefinedStyle.BOLD)
                        if (liabilities.isNotEmpty()) {
                            formula("SUM(C$liabStart:C$liabEnd)", PredefinedStyle.BOLD)
                        } else {
                            cell(0.0, PredefinedStyle.BOLD)
                        }
                    }
                    currentRow++

                    val equityStart = currentRow + 1
                    for (e in equities) {
                        row {
                            cell(e.name)
                            cell("EQUITY")
                            cell(e.closingBalance, PredefinedStyle.CURRENCY)
                        }
                        currentRow++
                    }
                    val equityEnd = currentRow
                    row {
                        cell("Total Equity", PredefinedStyle.BOLD)
                        cell("", PredefinedStyle.BOLD)
                        if (equities.isNotEmpty()) {
                            formula("SUM(C$equityStart:C$equityEnd)", PredefinedStyle.BOLD)
                        } else {
                            cell(0.0, PredefinedStyle.BOLD)
                        }
                    }

                    row {
                        cell("Net Worth (Assets - Liabilities)", PredefinedStyle.BOLD)
                        cell("", PredefinedStyle.BOLD)
                        formula("C$totalAssetRow-C$totalLiabRow", PredefinedStyle.BOLD)
                    }
                }

                // 3b. Summary_Envelopes (included when envelopes exist)
                if (envelopeSummaries.isNotEmpty()) {
                    workbook.sheet("Summary_Envelopes") {
                        setColumnWidths(28.0, 14.0, 18.0, 16.0, 16.0, 16.0, 18.0)
                        freezeHeaderRow()
                        headerRow(
                            "Envelope Name",
                            "Type",
                            "Opening Balance",
                            "Allocated",
                            "Spent",
                            "Net Change",
                            "Closing Balance"
                        )
                        for (env in envelopeSummaries) {
                            row {
                                cell(env.name)
                                cell(env.type.name)
                                cell(env.openingBalance, PredefinedStyle.CURRENCY)
                                cell(env.allocated, PredefinedStyle.INCOME)
                                cell(env.spent, PredefinedStyle.EXPENSE)
                                cell(env.netChange, PredefinedStyle.CURRENCY)
                                cell(env.closingBalance, PredefinedStyle.CURRENCY)
                            }
                        }
                        val lastDataRow = 1 + envelopeSummaries.size
                        row {
                            cell("TOTAL", PredefinedStyle.BOLD)
                            cell("", PredefinedStyle.BOLD)
                            formula("SUM(C2:C$lastDataRow)", PredefinedStyle.BOLD)
                            formula("SUM(D2:D$lastDataRow)", PredefinedStyle.BOLD)
                            formula("SUM(E2:E$lastDataRow)", PredefinedStyle.BOLD)
                            formula("SUM(F2:F$lastDataRow)", PredefinedStyle.BOLD)
                            formula("SUM(G2:G$lastDataRow)", PredefinedStyle.BOLD)
                        }
                    }
                }

                // 3c. Tax_and_Annual_PnL
                val effectiveTaxpayerType = taxContext?.taxpayerType ?: TaxpayerType.SALARIED
                val estimatedIncomeTax = round2(taxContext?.estimatedIncomeTax ?: 0.0)
                val allowableDeductions = round2(taxContext?.allowableDeductions ?: 0.0)
                val standardDeduction = round2(taxContext?.standardDeduction ?: 0.0)
                workbook.sheet("Tax_and_Annual_PnL") {
                    setColumnWidths(40.0, 20.0, 22.0)
                    freezeHeaderRow()
                    headerRow("Metric", "Category", "Amount")
                    if (effectiveTaxpayerType == TaxpayerType.SALARIED) {
                        // Personal mode: living expenses are NOT deducted from taxable income
                        row {
                            cell("Total Gross Income")
                            cell("INCOME")
                            cell(taxableOperatingIncome, PredefinedStyle.INCOME)
                        }
                        row {
                            cell(
                                if (standardDeduction > 0.0) {
                                    "Allowable Deductions (incl. Standard)"
                                } else {
                                    "Allowable Tax Deductions"
                                }
                            )
                            cell("DEDUCTIONS")
                            cell(
                                round2(allowableDeductions + standardDeduction),
                                PredefinedStyle.CURRENCY
                            )
                        }
                        row {
                            cell("Estimated Taxable Income", PredefinedStyle.BOLD)
                            cell("TAXABLE_BASE", PredefinedStyle.BOLD)
                            formula("MAX(0,C2-C3)", PredefinedStyle.BOLD)
                        }
                    } else {
                        // Business mode: deductible operating expenses reduce taxable profit
                        row {
                            cell("Total Operating Income")
                            cell("OPERATING_PNL")
                            cell(taxableOperatingIncome, PredefinedStyle.INCOME)
                        }
                        row {
                            cell("Deductible Operating Expenses")
                            cell("OPERATING_PNL")
                            cell(
                                round2(
                                    taxContext?.deductibleOperatingExpenses
                                        ?: businessOperatingExpenses
                                ),
                                PredefinedStyle.EXPENSE
                            )
                        }
                        row {
                            cell("Net Operating Profit (PBT)", PredefinedStyle.BOLD)
                            cell("OPERATING_PNL", PredefinedStyle.BOLD)
                            formula("C2-C3", PredefinedStyle.BOLD)
                        }
                    }
                    row {
                        cell("Estimated Income Tax Liability")
                        cell("INCOME_TAX")
                        cell(estimatedIncomeTax, PredefinedStyle.EXPENSE)
                    }
                    row {
                        cell("Short-Term Capital Gains (STCG)")
                        cell("CAPITAL_GAINS")
                        cell(
                            round2(cgSummary.equityStcg + cgSummary.otherStcg),
                            PredefinedStyle.CURRENCY
                        )
                    }
                    row {
                        cell("Long-Term Capital Gains (LTCG)")
                        cell("CAPITAL_GAINS")
                        cell(
                            round2(cgSummary.equityLtcg + cgSummary.otherLtcg),
                            PredefinedStyle.CURRENCY
                        )
                    }
                    row {
                        val cessPct = (taxContext?.cessOrSurtaxPct ?: 0.0).coerceAtLeast(0.0)
                        val cgTaxWithCess =
                            if (taxContext?.applyCessToCapitalGains != false && cessPct > 0.0) {
                                round2(cgSummary.totalCapitalGainsTax * (1.0 + cessPct / 100.0))
                            } else {
                                round2(cgSummary.totalCapitalGainsTax)
                            }
                        cell("Total Capital Gains Tax")
                        cell("CAPITAL_GAINS")
                        cell(cgTaxWithCess, PredefinedStyle.EXPENSE)
                    }
                    row {
                        cell("TDS / Withholding Tax Paid")
                        cell("PREPAID_TAX")
                        cell(round2(prepaidTax.tdsWithheld), PredefinedStyle.INCOME)
                    }
                    row {
                        cell("Advance / Estimated Tax Paid")
                        cell("PREPAID_TAX")
                        cell(round2(prepaidTax.advanceTaxPaid), PredefinedStyle.INCOME)
                    }
                    row {
                        cell("Total Prepaid Tax Credits", PredefinedStyle.BOLD)
                        cell("PREPAID_TAX", PredefinedStyle.BOLD)
                        formula("SUM(C9:C10)", PredefinedStyle.BOLD)
                    }
                    row {
                        cell("Net Tax Payable / (Refund)", PredefinedStyle.BOLD)
                        cell("TAX_DUE", PredefinedStyle.BOLD)
                        formula("C5+C8-C11", PredefinedStyle.BOLD)
                    }
                    if (effectiveTaxpayerType == TaxpayerType.SALARIED) {
                        row {
                            cell("Personal Living Expenses (Non-Deductible)")
                            cell("PERSONAL_OUTFLOW")
                            cell(totalOperatingExpenses, PredefinedStyle.EXPENSE)
                        }
                        row {
                            cell("Total Ledger Income (incl. Capital Gains)")
                            cell("SUMMARY")
                            cell(totalOperatingIncome, PredefinedStyle.INCOME)
                        }
                        row {
                            cell("Personal Net Cash Surplus After Tax", PredefinedStyle.BOLD)
                            cell("SUMMARY", PredefinedStyle.BOLD)
                            formula("C14-C13-C5-C8", PredefinedStyle.BOLD)
                        }
                    } else {
                        row {
                            cell("Total Ledger Income (incl. Capital Gains)")
                            cell("SUMMARY")
                            cell(totalOperatingIncome, PredefinedStyle.INCOME)
                        }
                        row {
                            cell("Total Ledger Expenses (incl. Trading Charges & Losses)")
                            cell("SUMMARY")
                            cell(totalOperatingExpenses, PredefinedStyle.EXPENSE)
                        }
                        row {
                            cell("Net Profit After Tax (PAT)", PredefinedStyle.BOLD)
                            cell("SUMMARY", PredefinedStyle.BOLD)
                            formula("C13-C14-C5-C8", PredefinedStyle.BOLD)
                        }
                    }
                    row { }
                    row {
                        cell("Disclaimer", PredefinedStyle.BOLD)
                        cell("INFORMATIONAL")
                        cell("Estimated tax figures only; not tax or legal advice. Verify with a qualified tax professional before filing.")
                    }
                }

                // 4. Non-empty Monthly Transaction Sheets (streamed in 250-row pages)
                for (slice in monthSlices) {
                    workbook.sheet(slice.sheetName) {
                        setColumnWidths(14.0, 32.0, 18.0, 24.0, 24.0, 16.0, 24.0)
                        freezeHeaderRow()
                        headerRow(
                            "Date",
                            "Description",
                            "Reference",
                            "Debit Account(s)",
                            "Credit Account(s)",
                            "Amount",
                            "Notes"
                        )
                        streamPaged(
                            PAGE_SIZE,
                            { offset: Int, limit: Int ->
                                ledgerDao.getNonVoidedTransactionsPagedSync(
                                    startTime = slice.startMs,
                                    endTime = slice.endMs,
                                    limit = limit,
                                    offset = offset
                                )
                            }
                        ) { tx: JournalWithLegs ->
                            totalExportedTxCount++
                            reusableDate.time = tx.journal.timestamp
                            val formattedDate = dateFormatter.format(reusableDate)

                            debitBuilder.setLength(0)
                            creditBuilder.setLength(0)
                            var totalDebitAmount = 0.0
                            val distinctNotes = LinkedHashSet<String>()

                            for (leg in tx.legs) {
                                val accName =
                                    accountById[leg.accountId]?.name ?: "#${leg.accountId}"
                                val trimmedNote = leg.notes.trim()
                                if (trimmedNote.isNotEmpty()) {
                                    distinctNotes.add(trimmedNote)
                                }
                                if (leg.entryType == EntryType.DEBIT) {
                                    if (debitBuilder.isNotEmpty()) debitBuilder.append(", ")
                                    debitBuilder.append(accName)
                                    totalDebitAmount += leg.amount
                                } else {
                                    if (creditBuilder.isNotEmpty()) creditBuilder.append(", ")
                                    creditBuilder.append(accName)
                                }
                            }

                            cell(formattedDate, PredefinedStyle.DATE)
                            cell(tx.journal.description)
                            cell(tx.journal.referenceNo)
                            cell(debitBuilder.toString())
                            cell(creditBuilder.toString())
                            cell(round2(totalDebitAmount), PredefinedStyle.CURRENCY)
                            cell(distinctNotes.joinToString(" "))
                        }
                    }
                }
            }
        }
        totalExportedTxCount
    }

    private suspend fun buildNonEmptyMonthSlices(
        startTime: Long,
        endTime: Long,
        hasTransactions: suspend (Long, Long) -> Boolean
    ): List<MonthSlice> {
        if (endTime < startTime) return emptyList()
        val result = ArrayList<MonthSlice>(12)
        val sheetFmt = SimpleDateFormat("MMM_yyyy", Locale.US)
        val cal = Calendar.getInstance()
        cal.timeInMillis = startTime
        cal.set(Calendar.DAY_OF_MONTH, 1)
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)

        while (cal.timeInMillis <= endTime) {
            val monthStart = maxOf(startTime, cal.timeInMillis)
            val sheetName = sheetFmt.format(Date(cal.timeInMillis))
            cal.add(Calendar.MONTH, 1)
            val monthEnd = minOf(endTime, cal.timeInMillis - 1L)
            if (monthEnd >= monthStart && hasTransactions(monthStart, monthEnd)) {
                result.add(MonthSlice(sheetName, monthStart, monthEnd))
            }
        }
        return result
    }

    private fun round2(value: Double): Double = FinancialMathUtils.roundFiat(value)
}
