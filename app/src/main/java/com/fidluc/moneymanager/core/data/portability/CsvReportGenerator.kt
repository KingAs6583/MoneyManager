package com.fidluc.moneymanager.core.data.portability

import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.model.AccountBalanceTuple
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.CategorySpendingTuple
import com.fidluc.moneymanager.data.database.model.EntryType
import com.fidluc.moneymanager.data.database.model.JournalWithLegs
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Enterprise CSV report generator producing audit-compliant P&L, Balance Sheet,
 * and Ledger Audit Log exports formatted for spreadsheet software (Excel, Google Sheets).
 */
object CsvReportGenerator {

    private fun getDateFormat(): SimpleDateFormat =
        SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())

    private fun getTimeFormat(): SimpleDateFormat =
        SimpleDateFormat("HH:mm:ss", Locale.getDefault())

    private fun getDisplayDateFormat(): SimpleDateFormat =
        SimpleDateFormat("dd MMM yyyy", Locale.getDefault())

    /**
     * Generates a formal Profit & Loss (Income & Expense) Statement CSV.
     */
    fun generatePnlCsv(
        startTime: Long,
        endTime: Long,
        currencySymbol: String,
        incomeCategories: List<Pair<String, Double>>,
        expenseCategories: List<CategorySpendingTuple>
    ): String {
        val sb = StringBuilder()
        val displayDateFormat = getDisplayDateFormat()
        val timeFormat = getTimeFormat()

        // 1. Title & Metadata Header
        sb.appendLine("MONEY MANAGER - PROFIT & LOSS STATEMENT")
        sb.appendLine("Reporting Period,${displayDateFormat.format(Date(startTime))} to ${displayDateFormat.format(Date(endTime))}")
        sb.appendLine("Generated On,${displayDateFormat.format(Date())} ${timeFormat.format(Date())}")
        sb.appendLine("Base Currency,$currencySymbol")
        sb.appendLine()

        // 2. Operating Income Section
        sb.appendLine("1. OPERATING REVENUES / INCOMES")
        sb.appendLine("Category Name,Transaction Count,Total Inflow ($currencySymbol)")
        var totalIncome = 0.0
        if (incomeCategories.isEmpty()) {
            sb.appendLine("No income recorded in this period,0,0.00")
        } else {
            for (income in incomeCategories) {
                sb.appendLine("\"${escapeCsv(income.first)}\",-,${formatAmount(income.second)}")
                totalIncome += income.second
            }
        }
        sb.appendLine("TOTAL REVENUES / INCOMES,,\"${formatAmount(totalIncome)}\"")
        sb.appendLine()

        // 3. Operating Expenses Section
        sb.appendLine("2. OPERATING EXPENSES & OUTFLOWS")
        sb.appendLine("Category Name,Transaction Count,Total Outflow ($currencySymbol)")
        var totalExpenses = 0.0
        if (expenseCategories.isEmpty()) {
            sb.appendLine("No expenses recorded in this period,0,0.00")
        } else {
            for (exp in expenseCategories) {
                sb.appendLine("\"${escapeCsv(exp.categoryName)}\",${exp.transactionCount},${formatAmount(exp.totalAmount)}")
                totalExpenses += exp.totalAmount
            }
        }
        sb.appendLine("TOTAL EXPENSES & OUTFLOWS,,\"${formatAmount(totalExpenses)}\"")
        sb.appendLine()

        // 4. Net Operating Surplus / Deficit & Savings Rate
        val netSurplus = totalIncome - totalExpenses
        val savingsRate = if (totalIncome > 0.0) (netSurplus / totalIncome * 100.0) else if (totalExpenses > 0.0) -100.0 else 0.0

        sb.appendLine("3. SUMMARY & KEY PERFORMANCE INDICATORS")
        sb.appendLine("Net Operating Surplus / (Deficit),,\"${formatAmount(netSurplus)}\"")
        sb.appendLine("Savings Rate (Net / Income),,\"${String.format(Locale.US, "%.1f", savingsRate)}%\"")

        return sb.toString()
    }

    /**
     * Generates a formal Balance Sheet (Assets & Liabilities Snapshot) CSV.
     */
    fun generateBalanceSheetCsv(
        asOfTimestamp: Long,
        currencySymbol: String,
        accounts: List<AccountEntity>,
        balances: List<AccountBalanceTuple>
    ): String {
        val sb = StringBuilder()
        val balanceMap = balances.associateBy { it.accountId }
        val displayDateFormat = getDisplayDateFormat()
        val timeFormat = getTimeFormat()

        sb.appendLine("MONEY MANAGER - BALANCE SHEET STATEMENT")
        sb.appendLine("As of Date,${displayDateFormat.format(Date(asOfTimestamp))}")
        sb.appendLine("Generated On,${displayDateFormat.format(Date())} ${timeFormat.format(Date())}")
        sb.appendLine("Accounting Standard,Double-Entry Ledger (Assets = Liabilities + Equity)")
        sb.appendLine()

        // 1. ASSETS
        sb.appendLine("1. ASSETS (What You Own & Receivables)")
        sb.appendLine("Account / Asset Name,Sub-Type,Balance ($currencySymbol)")

        var totalAssets = 0.0
        val assetAccounts = accounts.filter { it.type == AccountType.ASSET }
        for (acc in assetAccounts) {
            val bal = balanceMap[acc.id]?.currentBalance ?: 0.0
            sb.appendLine("\"${escapeCsv(acc.name)}\",${acc.subType},${formatAmount(bal)}")
            totalAssets += bal
        }
        sb.appendLine("TOTAL ASSETS,,\"${formatAmount(totalAssets)}\"")
        sb.appendLine()

        // 2. LIABILITIES
        sb.appendLine("2. LIABILITIES (What You Owe & Payables)")
        sb.appendLine("Account / Liability Name,Sub-Type,Outstanding Balance ($currencySymbol)")

        var totalLiabilities = 0.0
        val liabilityAccounts = accounts.filter { it.type == AccountType.LIABILITY }
        for (acc in liabilityAccounts) {
            val bal = balanceMap[acc.id]?.currentBalance ?: 0.0
            sb.appendLine("\"${escapeCsv(acc.name)}\",${acc.subType},${formatAmount(bal)}")
            totalLiabilities += bal
        }
        sb.appendLine("TOTAL LIABILITIES,,\"${formatAmount(totalLiabilities)}\"")
        sb.appendLine()

        // 3. NET WORTH / EQUITY
        val netWorth = totalAssets - totalLiabilities
        sb.appendLine("3. EQUITY & NET WORTH")
        sb.appendLine("Total Real Worth (Assets - Liabilities),,\"${formatAmount(netWorth)}\"")

        return sb.toString()
    }

    /**
     * Generates a comprehensive line-by-line Ledger Audit Log CSV.
     */
    fun generateLedgerLogCsv(
        transactions: List<JournalWithLegs>,
        accountsMap: Map<Long, String>,
        currencySymbol: String
    ): String {
        val sb = StringBuilder()
        val dateFormat = getDateFormat()
        val timeFormat = getTimeFormat()

        // Header
        sb.appendLine("Transaction ID,Date,Time,Description,Transaction Type,Debit Account (Receiver/Expense),Credit Account (Giver/Funding),Amount ($currencySymbol),Tax Amount,Frictional Cost,Reference No,Linked Asset ID,Notes")

        for (tx in transactions) {
            val journal = tx.journal
            val dateStr = dateFormat.format(Date(journal.timestamp))
            val timeStr = timeFormat.format(Date(journal.timestamp))

            val debitLegs = tx.legs.filter { it.entryType == EntryType.DEBIT }
            val creditLegs = tx.legs.filter { it.entryType == EntryType.CREDIT }

            val debitAccountName = debitLegs.joinToString(" | ") { accountsMap[it.accountId] ?: "Account #${it.accountId}" }
            val creditAccountName = creditLegs.joinToString(" | ") { accountsMap[it.accountId] ?: "Account #${it.accountId}" }
            val totalAmount = debitLegs.sumOf { it.amount }

            val notes = tx.legs.firstOrNull { it.notes.isNotBlank() }?.notes ?: ""

            sb.append(journal.id).append(",")
            sb.append(dateStr).append(",")
            sb.append(timeStr).append(",")
            sb.append("\"${escapeCsv(journal.description)}\",")
            sb.append(journal.sourceType.name).append(",")
            sb.append("\"${escapeCsv(debitAccountName)}\",")
            sb.append("\"${escapeCsv(creditAccountName)}\",")
            sb.append(formatAmount(totalAmount)).append(",")
            sb.append(formatAmount(journal.taxAmount)).append(",")
            sb.append(formatAmount(journal.frictionalCost)).append(",")
            sb.append("\"${escapeCsv(journal.referenceNo)}\",")
            sb.append(journal.linkedAssetId ?: "").append(",")
            sb.append("\"${escapeCsv(notes)}\"")
            sb.appendLine()
        }

        return sb.toString()
    }

    private fun escapeCsv(text: String): String {
        return text.replace("\"", "\"\"")
    }

    private fun formatAmount(amount: Double): String {
        return String.format(Locale.US, "%.2f", amount)
    }
}
