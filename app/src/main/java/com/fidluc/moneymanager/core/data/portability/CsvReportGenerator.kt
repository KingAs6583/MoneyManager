package com.fidluc.moneymanager.core.data.portability

import com.fidluc.moneymanager.core.utils.DateUtils
import com.fidluc.moneymanager.core.utils.formatFixed
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.model.AccountBalanceTuple
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.CategorySpendingTuple
import com.fidluc.moneymanager.data.database.model.EntryType
import com.fidluc.moneymanager.data.database.model.JournalWithLegs
import com.fidluc.moneymanager.domain.tax.CapitalGainsSummary
import java.util.Date
import java.util.Locale

/**
 * Enterprise CSV report generator producing audit-compliant P&L, Balance Sheet,
 * Ledger Audit Log, Capital Gains & Tax Summary, and Category Spend exports.
 */
object CsvReportGenerator {

    fun generatePnlCsv(
        startTime: Long,
        endTime: Long,
        currencySymbol: String,
        incomeCategories: List<Pair<String, Double>>,
        expenseCategories: List<CategorySpendingTuple>
    ): String {
        val sb = StringBuilder(1024)
        val dispFmt = DateUtils.getFormatter("dd MMM yyyy", Locale.US)
        val timeFmt = DateUtils.getFormatter("HH:mm:ss", Locale.US)
        val now = Date()

        sb.appendLine("MONEY MANAGER - PROFIT & LOSS STATEMENT")
        sb.appendLine(
            "Reporting Period,${dispFmt.format(Date(startTime))} to ${
                dispFmt.format(
                    Date(
                        endTime
                    )
                )
            }"
        )
        sb.appendLine("Generated On,${dispFmt.format(now)} ${timeFmt.format(now)}")
        sb.appendLine("Base Currency,\"${escapeCsv(currencySymbol)}\"")
        sb.appendLine()

        val safeCurrency = escapeCsv(currencySymbol)
        sb.appendLine("1. OPERATING REVENUES / INCOMES")
        sb.appendLine("Category Name,Transaction Count,\"Total Inflow ($safeCurrency)\"")
        var totalIncome = 0.0
        if (incomeCategories.isEmpty()) {
            sb.appendLine("No income recorded in this period,0,0.00")
        } else {
            for (income in incomeCategories) {
                sb.appendLine("\"${escapeCsv(income.first)}\",-,${formatAmount(income.second)}")
                totalIncome += income.second
            }
        }
        sb.appendLine("TOTAL REVENUES / INCOMES,,${formatAmount(totalIncome)}")
        sb.appendLine()

        sb.appendLine("2. OPERATING EXPENSES & OUTFLOWS")
        sb.appendLine("Category Name,Transaction Count,\"Total Outflow ($safeCurrency)\"")
        var totalExpenses = 0.0
        if (expenseCategories.isEmpty()) {
            sb.appendLine("No expenses recorded in this period,0,0.00")
        } else {
            for (exp in expenseCategories) {
                sb.appendLine(
                    "\"${escapeCsv(exp.categoryName)}\",${exp.transactionCount},${
                        formatAmount(
                            exp.totalAmount
                        )
                    }"
                )
                totalExpenses += exp.totalAmount
            }
        }
        sb.appendLine("TOTAL EXPENSES & OUTFLOWS,,${formatAmount(totalExpenses)}")
        sb.appendLine()

        val netSurplus = totalIncome - totalExpenses
        val savingsRate =
            if (totalIncome > 0.0) (netSurplus / totalIncome * 100.0) else if (totalExpenses > 0.0) -100.0 else 0.0
        sb.appendLine("3. SUMMARY & KEY PERFORMANCE INDICATORS")
        sb.appendLine("Net Operating Surplus / (Deficit),,${formatAmount(netSurplus)}")
        sb.appendLine("Savings Rate (Net / Income),,\"${formatFixed(savingsRate, 1)}%\"")
        return sb.toString()
    }

    fun generateBalanceSheetCsv(
        asOfTimestamp: Long,
        currencySymbol: String,
        accounts: List<AccountEntity>,
        balances: List<AccountBalanceTuple>
    ): String {
        val sb = StringBuilder(1024)
        val balanceMap = balances.associateBy { it.accountId }
        val dispFmt = DateUtils.getFormatter("dd MMM yyyy", Locale.US)
        val timeFmt = DateUtils.getFormatter("HH:mm:ss", Locale.US)
        val now = Date()

        sb.appendLine("MONEY MANAGER - BALANCE SHEET STATEMENT")
        sb.appendLine("As of Date,${dispFmt.format(Date(asOfTimestamp))}")
        sb.appendLine("Generated On,${dispFmt.format(now)} ${timeFmt.format(now)}")
        val safeCurrency = escapeCsv(currencySymbol)
        sb.appendLine("Base Currency,\"$safeCurrency\"")
        sb.appendLine("Accounting Standard,Double-Entry Ledger (Assets = Liabilities + Equity)")
        sb.appendLine()

        sb.appendLine("1. ASSETS (What You Own & Receivables)")
        sb.appendLine("Account / Asset Name,Sub-Type,\"Balance ($safeCurrency)\"")
        var totalAssets = 0.0
        for (acc in accounts) {
            if (acc.type != AccountType.ASSET) continue
            val bal = balanceMap[acc.id]?.currentBalance ?: 0.0
            sb.appendLine("\"${escapeCsv(acc.name)}\",${acc.subType},${formatAmount(bal)}")
            totalAssets += bal
        }
        sb.appendLine("TOTAL ASSETS,,${formatAmount(totalAssets)}")
        sb.appendLine()

        sb.appendLine("2. LIABILITIES (What You Owe & Payables)")
        sb.appendLine("Account / Liability Name,Sub-Type,\"Outstanding Balance ($safeCurrency)\"")
        var totalLiabilities = 0.0
        for (acc in accounts) {
            if (acc.type != AccountType.LIABILITY) continue
            val bal = balanceMap[acc.id]?.currentBalance ?: 0.0
            sb.appendLine("\"${escapeCsv(acc.name)}\",${acc.subType},${formatAmount(bal)}")
            totalLiabilities += bal
        }
        sb.appendLine("TOTAL LIABILITIES,,${formatAmount(totalLiabilities)}")
        sb.appendLine()

        sb.appendLine("3. EQUITY (Opening Balances & Capital)")
        sb.appendLine("Account / Equity Name,Sub-Type,\"Balance ($safeCurrency)\"")
        var totalEquity = 0.0
        for (acc in accounts) {
            if (acc.type != AccountType.EQUITY) continue
            val bal = balanceMap[acc.id]?.currentBalance ?: 0.0
            sb.appendLine("\"${escapeCsv(acc.name)}\",${acc.subType},${formatAmount(bal)}")
            totalEquity += bal
        }
        sb.appendLine("TOTAL EQUITY,,${formatAmount(totalEquity)}")
        sb.appendLine()

        sb.appendLine("4. SUMMARY & NET WORTH (Assets - Liabilities)")
        sb.appendLine("Total Real Worth (Assets - Liabilities),,${formatAmount(totalAssets - totalLiabilities)}")
        return sb.toString()
    }

    fun generateLedgerLogCsv(
        transactions: List<JournalWithLegs>,
        accountsMap: Map<Long, String>,
        currencySymbol: String
    ): String {
        val sb = StringBuilder(transactions.size * 128 + 256)
        val dFmt = DateUtils.getFormatter("yyyy-MM-dd", Locale.US)
        val tFmt = DateUtils.getFormatter("HH:mm:ss", Locale.US)
        val reusableDate = Date()

        val safeCurrency = escapeCsv(currencySymbol)
        sb.appendLine("Transaction ID,Date,Time,Description,Transaction Type,Debit Account (Receiver/Expense),Credit Account (Giver/Funding),\"Amount ($safeCurrency)\",Tax Amount,Frictional Cost,Reference No,Linked Asset ID,Notes")

        for (tx in transactions) {
            val journal = tx.journal
            reusableDate.time = journal.timestamp
            val dateStr = dFmt.format(reusableDate)
            val timeStr = tFmt.format(reusableDate)

            val debitAccountName = tx.legs
                .filter { it.entryType == EntryType.DEBIT }
                .joinToString(" | ") { accountsMap[it.accountId] ?: "Account #${it.accountId}" }
            val creditAccountName = tx.legs
                .filter { it.entryType == EntryType.CREDIT }
                .joinToString(" | ") { accountsMap[it.accountId] ?: "Account #${it.accountId}" }
            val totalAmount = tx.legs
                .filter { it.entryType == EntryType.DEBIT }
                .sumOf { it.amount }
            val notes = tx.legs.asSequence()
                .map { it.notes.trim() }
                .filter { it.isNotEmpty() }
                .distinct()
                .joinToString(" ")

            sb.append(journal.id).append(',')
            sb.append(dateStr).append(',')
            sb.append(timeStr).append(',')
            sb.append('"').append(escapeCsv(journal.description)).append("\",")
            sb.append(journal.sourceType.name).append(',')
            sb.append('"').append(escapeCsv(debitAccountName)).append("\",")
            sb.append('"').append(escapeCsv(creditAccountName)).append("\",")
            sb.append(formatAmount(totalAmount)).append(',')
            sb.append(formatAmount(journal.taxAmount)).append(',')
            sb.append(formatAmount(journal.frictionalCost)).append(',')
            sb.append('"').append(escapeCsv(journal.referenceNo)).append("\",")
            sb.append(journal.linkedAssetId ?: "").append(',')
            sb.append('"').append(escapeCsv(notes)).append('"')
            sb.appendLine()
        }

        return sb.toString()
    }

    fun generateCategorySpendCsv(
        startTime: Long,
        endTime: Long,
        currencySymbol: String,
        expenseCategories: List<CategorySpendingTuple>
    ): String {
        val sb = StringBuilder(512 + expenseCategories.size * 64)
        val dispFmt = DateUtils.getFormatter("dd MMM yyyy", Locale.US)
        val timeFmt = DateUtils.getFormatter("HH:mm:ss", Locale.US)
        val now = Date()
        val totalSpend = expenseCategories.sumOf { it.totalAmount }

        sb.appendLine("MONEY MANAGER - CATEGORY SPEND SUMMARY")
        sb.appendLine(
            "Reporting Period,${dispFmt.format(Date(startTime))} to ${
                dispFmt.format(
                    Date(
                        endTime
                    )
                )
            }"
        )
        sb.appendLine("Generated On,${dispFmt.format(now)} ${timeFmt.format(now)}")
        val safeCurrency = escapeCsv(currencySymbol)
        sb.appendLine("Base Currency,\"$safeCurrency\"")
        sb.appendLine()
        sb.appendLine("Category Name,Transaction Count,\"Total Spent ($safeCurrency)\",Share (%)")

        if (expenseCategories.isEmpty()) {
            sb.appendLine("No expenses recorded in this period,0,0.00,0.0%")
        } else {
            for (cat in expenseCategories.sortedByDescending { it.totalAmount }) {
                val sharePct = if (totalSpend > 0.0) (cat.totalAmount / totalSpend) * 100.0 else 0.0
                sb.appendLine(
                    "\"${escapeCsv(cat.categoryName)}\",${cat.transactionCount},${formatAmount(cat.totalAmount)},${
                        formatFixed(
                            sharePct,
                            1
                        )
                    }%"
                )
            }
        }
        sb.appendLine("TOTAL SPENT,,${formatAmount(totalSpend)},100.0%")
        return sb.toString()
    }

    fun generateTaxCapitalGainsCsv(
        startTime: Long,
        endTime: Long,
        currencySymbol: String,
        summary: CapitalGainsSummary,
        advanceTaxPaid: Double,
        tdsWithheld: Double,
        stcgLabel: String = "Equity STCG (20% flat)",
        ltcgLabel: String = "Equity LTCG (12.5% above 1.25L exemption)"
    ): String {
        val sb = StringBuilder(768)
        val dispFmt = DateUtils.getFormatter("dd MMM yyyy", Locale.US)
        val timeFmt = DateUtils.getFormatter("HH:mm:ss", Locale.US)
        val now = Date()
        val totalPrepaid = advanceTaxPaid + tdsWithheld
        val netDue = summary.totalCapitalGainsTax - totalPrepaid

        sb.appendLine("MONEY MANAGER - CAPITAL GAINS & TAX SUMMARY")
        sb.appendLine(
            "Reporting Period,${dispFmt.format(Date(startTime))} to ${
                dispFmt.format(
                    Date(
                        endTime
                    )
                )
            }"
        )
        sb.appendLine("Generated On,${dispFmt.format(now)} ${timeFmt.format(now)}")
        val safeCurrency = escapeCsv(currencySymbol)
        sb.appendLine("Base Currency,\"$safeCurrency\"")
        sb.appendLine()
        sb.appendLine("Tax Head,\"Realized Gain / Credit ($safeCurrency)\",\"Estimated Tax ($safeCurrency)\"")
        sb.appendLine(
            "\"${escapeCsv("$stcgLabel (incl. Other STCG tax)")}\",${formatAmount(summary.equityStcg)},${
                formatAmount(
                    summary.stcgTax
                )
            }"
        )
        sb.appendLine(
            "\"${escapeCsv("$ltcgLabel (incl. Other LTCG tax)")}\",${formatAmount(summary.equityLtcg)},${
                formatAmount(
                    summary.ltcgTax
                )
            }"
        )
        sb.appendLine(
            "\"Other / Trading Gains (taxed in STCG/LTCG or slab rates)\",${formatAmount(summary.tradingBusinessGains + summary.otherStcg + summary.otherLtcg)},0.00"
        )
        sb.appendLine(
            "Total Capital Gains Liability,${formatAmount(summary.totalRealizedGains)},${
                formatAmount(
                    summary.totalCapitalGainsTax
                )
            }"
        )
        sb.appendLine()
        sb.appendLine("Prepaid Tax Credits,\"Amount ($safeCurrency)\"")
        sb.appendLine("Advance Tax Paid,${formatAmount(advanceTaxPaid)}")
        sb.appendLine("TDS Withheld,${formatAmount(tdsWithheld)}")
        sb.appendLine("Total Prepaid Credits,${formatAmount(totalPrepaid)}")
        sb.appendLine("Net Tax Payable / (Refund Due),${formatAmount(netDue)}")
        return sb.toString()
    }

    /**
     * Escapes quotes and neutralizes CSV formula injection triggers (=, +, -, @, tab, CR, LF),
     * including values prefixed with leading whitespace.
     */
    internal fun escapeCsv(text: String): String {
        val firstNonWhitespace = text.trimStart().firstOrNull()
        val firstRaw = text.firstOrNull()
        val dangerousLeading = charArrayOf('=', '+', '-', '@', '\t', '\r', '\n')
        val neutralized =
            if ((firstRaw != null && firstRaw in dangerousLeading) ||
                (firstNonWhitespace != null && firstNonWhitespace in charArrayOf(
                    '=',
                    '+',
                    '-',
                    '@'
                ))
            ) {
                "'$text"
            } else {
                text
            }
        return neutralized.replace("\"", "\"\"")
    }

    private fun formatAmount(amount: Double): String = formatFixed(amount, 2)
}
