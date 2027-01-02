package com.fidluc.moneymanager.core.data.portability

import android.content.Context
import androidx.room.Room
import com.fidluc.moneymanager.testutil.WorkerTestFixtures
import androidx.test.core.app.ApplicationProvider
import com.fidluc.moneymanager.data.database.MoneyManagerDatabase
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.EnvelopeEntity
import com.fidluc.moneymanager.data.database.entity.EnvelopeTransactionEntity
import com.fidluc.moneymanager.data.database.entity.JournalEntryEntity
import com.fidluc.moneymanager.data.database.entity.LedgerEntryEntity
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.EntryType
import com.fidluc.moneymanager.data.database.model.EnvelopeType
import com.fidluc.moneymanager.feature.tax.TaxpayerType
import com.fidluc.sheetstream.readSpreadsheet
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.FileOutputStream
import java.util.Calendar
import java.util.zip.ZipFile

@RunWith(RobolectricTestRunner::class)
class ExcelWorkbookGeneratorTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun generateFiscalYearWorkbook_writesSummaryPnlBalanceSheetAndNonEmptyMonthlySheets() =
        runBlocking<Unit> {
            val dbFile = tempFolder.newFile("fy_test.db")
            val db = WorkerTestFixtures.buildFileDatabase(nameOrPath = dbFile.absolutePath)

            try {
                val bankId = db.accountDao().insertAccount(
                    AccountEntity(
                        name = "HDFC Bank",
                        type = AccountType.ASSET,
                        subType = AccountSubType.BANK
                    )
                )
                val salaryId = db.accountDao().insertAccount(
                    AccountEntity(
                        name = "Salary",
                        type = AccountType.INCOME,
                        subType = AccountSubType.INCOME_CATEGORY
                    )
                )
                val foodId = db.accountDao().insertAccount(
                    AccountEntity(
                        name = "Food",
                        type = AccountType.EXPENSE,
                        subType = AccountSubType.EXPENSE_CATEGORY
                    )
                )

                fun ts(year: Int, month: Int, day: Int): Long = Calendar.getInstance().apply {
                    clear()
                    set(year, month, day, 12, 0, 0)
                }.timeInMillis

                // Pre-FY opening transaction (Mar 15, 2025): +1000 into HDFC Bank
                val openJId = db.ledgerDao().insertJournalEntry(
                    JournalEntryEntity(
                        timestamp = ts(2025, Calendar.MARCH, 15),
                        description = "Opening Salary"
                    )
                )
                db.ledgerDao().insertLedgerEntries(
                    listOf(
                        LedgerEntryEntity(
                            journalId = openJId,
                            accountId = bankId,
                            amount = 1000.0,
                            entryType = EntryType.DEBIT
                        ),
                        LedgerEntryEntity(
                            journalId = openJId,
                            accountId = salaryId,
                            amount = 1000.0,
                            entryType = EntryType.CREDIT
                        )
                    )
                )

                // FY April 2025: +5000 Salary
                val aprJId = db.ledgerDao().insertJournalEntry(
                    JournalEntryEntity(
                        timestamp = ts(2025, Calendar.APRIL, 10),
                        description = "April Salary"
                    )
                )
                db.ledgerDao().insertLedgerEntries(
                    listOf(
                        LedgerEntryEntity(
                            journalId = aprJId,
                            accountId = bankId,
                            amount = 5000.0,
                            entryType = EntryType.DEBIT
                        ),
                        LedgerEntryEntity(
                            journalId = aprJId,
                            accountId = salaryId,
                            amount = 5000.0,
                            entryType = EntryType.CREDIT
                        )
                    )
                )

                // FY June 2025: -400 Food
                val junJId = db.ledgerDao().insertJournalEntry(
                    JournalEntryEntity(
                        timestamp = ts(2025, Calendar.JUNE, 5),
                        description = "Dinner"
                    )
                )
                db.ledgerDao().insertLedgerEntries(
                    listOf(
                        LedgerEntryEntity(
                            journalId = junJId,
                            accountId = foodId,
                            amount = 400.0,
                            entryType = EntryType.DEBIT
                        ),
                        LedgerEntryEntity(
                            journalId = junJId,
                            accountId = bankId,
                            amount = 400.0,
                            entryType = EntryType.CREDIT
                        )
                    )
                )

                // Voided transaction in July 2025 (must be excluded)
                val voidJId = db.ledgerDao().insertJournalEntry(
                    JournalEntryEntity(
                        timestamp = ts(2025, Calendar.JULY, 2),
                        description = "Voided Test",
                        isVoided = true
                    )
                )
                db.ledgerDao().insertLedgerEntries(
                    listOf(
                        LedgerEntryEntity(
                            journalId = voidJId,
                            accountId = foodId,
                            amount = 999.0,
                            entryType = EntryType.DEBIT
                        ),
                        LedgerEntryEntity(
                            journalId = voidJId,
                            accountId = bankId,
                            amount = 999.0,
                            entryType = EntryType.CREDIT
                        )
                    )
                )

                val fyStart = ts(2025, Calendar.APRIL, 1) - 12L * 3600L * 1000L
                val fyEnd = ts(2026, Calendar.MARCH, 31) + 12L * 3600L * 1000L
                val outXlsx = tempFolder.newFile("fy_2025_26.xlsx")

                val exportedTxCount = FileOutputStream(outXlsx).use { out ->
                    ExcelWorkbookGenerator.generateFiscalYearWorkbook(db, fyStart, fyEnd, out)
                }
                assertEquals(2, exportedTxCount)

                outXlsx.readSpreadsheet {
                    assertEquals(
                        listOf(
                            "Summary_Accounts",
                            "Profit_and_Loss",
                            "Balance_Sheet",
                            "Tax_and_Annual_PnL",
                            "Apr_2025",
                            "Jun_2025"
                        ),
                        sheetNames
                    )

                    var summaryRowCount = 0
                    var foundHdfcClosing = false
                    val seenRows = mutableListOf<List<String?>>()
                    sheet("Summary_Accounts") {
                        forEachRow { row ->
                            summaryRowCount++
                            val cells = row.toList()
                            seenRows.add(cells)
                            if (cells.getOrNull(0) == "HDFC Bank") {
                                assertEquals(
                                    1000.0,
                                    cells.getOrNull(2)?.toDoubleOrNull() ?: 0.0,
                                    0.01
                                ) // Opening
                                assertEquals(
                                    5000.0,
                                    cells.getOrNull(3)?.toDoubleOrNull() ?: 0.0,
                                    0.01
                                ) // Inflow
                                assertEquals(
                                    400.0,
                                    cells.getOrNull(4)?.toDoubleOrNull() ?: 0.0,
                                    0.01
                                )  // Outflow
                                assertEquals(
                                    4600.0,
                                    cells.getOrNull(5)?.toDoubleOrNull() ?: 0.0,
                                    0.01
                                ) // Net Change
                                assertEquals(
                                    5600.0,
                                    cells.getOrNull(6)?.toDoubleOrNull() ?: 0.0,
                                    0.01
                                ) // Closing
                                foundHdfcClosing = true
                            }
                        }
                    }
                    assertTrue("Expected >= 3 rows, got $seenRows", summaryRowCount >= 3)
                    assertTrue("HDFC Bank row not found in: $seenRows", foundHdfcClosing)

                    var foundAprilSalary = false
                    sheet("Apr_2025") {
                        forEachRow { row ->
                            if (row.toList().getOrNull(1) == "April Salary") {
                                foundAprilSalary = true
                            }
                        }
                    }
                    assertTrue(foundAprilSalary)
                }

                // Verify raw OOXML has no nested <row> tags inside monthly sheets
                ZipFile(outXlsx).use { zip ->
                    for (entryName in listOf(
                        "xl/worksheets/sheet5.xml",
                        "xl/worksheets/sheet6.xml"
                    )) {
                        val xml = zip.getInputStream(zip.getEntry(entryName)).bufferedReader()
                            .use { it.readText() }
                        assertTrue(
                            "Nested <row> tag found in $entryName: $xml",
                            !Regex("<row[^>]*>\\s*<row").containsMatchIn(xml)
                        )
                        assertTrue(
                            "Expected <row r=\"2\"> with <c r=\"A2\" in $entryName",
                            xml.contains("<row r=\"2\"><c r=\"A2\"")
                        )
                    }
                }
            } finally {
                db.close()
            }
        }

    @Test
    fun generateFiscalYearWorkbook_writesSummaryEnvelopesSheetWithOpeningAndClosingBalances() =
        runBlocking<Unit> {
            val dbFile = tempFolder.newFile("fy_env_test.db")
            val db = WorkerTestFixtures.buildFileDatabase(nameOrPath = dbFile.absolutePath)

            try {
                val envId = db.envelopeDao().insertEnvelope(
                    EnvelopeEntity(name = "Groceries", envelopeType = EnvelopeType.SPENDING)
                )
                val voidJId = db.ledgerDao().insertJournalEntry(
                    JournalEntryEntity(
                        timestamp = 1_746_000_000_000L, // May 2025
                        description = "Voided Envelope Spend",
                        isVoided = true
                    )
                )

                fun ts(year: Int, month: Int, day: Int): Long = Calendar.getInstance().apply {
                    clear()
                    set(year, month, day, 12, 0, 0)
                }.timeInMillis

                // Pre-FY opening allocation: +500
                db.envelopeDao().insertEnvelopeTransaction(
                    EnvelopeTransactionEntity(
                        envelopeId = envId,
                        amount = 500.0,
                        timestamp = ts(2025, Calendar.MARCH, 20),
                        notes = "Opening funding"
                    )
                )
                // FY allocation: +1200
                db.envelopeDao().insertEnvelopeTransaction(
                    EnvelopeTransactionEntity(
                        envelopeId = envId,
                        amount = 1200.0,
                        timestamp = ts(2025, Calendar.APRIL, 5),
                        notes = "April budget"
                    )
                )
                // FY spend: -350
                db.envelopeDao().insertEnvelopeTransaction(
                    EnvelopeTransactionEntity(
                        envelopeId = envId,
                        amount = -350.0,
                        timestamp = ts(2025, Calendar.MAY, 12),
                        notes = "Supermarket"
                    )
                )
                // Voided journal-linked spend (must be excluded)
                db.envelopeDao().insertEnvelopeTransaction(
                    EnvelopeTransactionEntity(
                        envelopeId = envId,
                        journalEntryId = voidJId,
                        amount = -999.0,
                        timestamp = ts(2025, Calendar.MAY, 15),
                        notes = "Voided"
                    )
                )

                val fyStart = ts(2025, Calendar.APRIL, 1) - 12L * 3600L * 1000L
                val fyEnd = ts(2026, Calendar.MARCH, 31) + 12L * 3600L * 1000L
                val outXlsx = tempFolder.newFile("fy_env_2025_26.xlsx")

                FileOutputStream(outXlsx).use { out ->
                    ExcelWorkbookGenerator.generateFiscalYearWorkbook(db, fyStart, fyEnd, out)
                }

                outXlsx.readSpreadsheet {
                    assertTrue(
                        "Expected Summary_Envelopes in $sheetNames",
                        sheetNames.contains("Summary_Envelopes")
                    )
                    var foundGroceries = false
                    sheet("Summary_Envelopes") {
                        forEachRow { row ->
                            val cells = row.toList()
                            if (cells.getOrNull(0) == "Groceries") {
                                assertEquals("SPENDING", cells.getOrNull(1))
                                assertEquals(
                                    500.0,
                                    cells.getOrNull(2)?.toDoubleOrNull() ?: 0.0,
                                    0.01
                                )  // Opening
                                assertEquals(
                                    1200.0,
                                    cells.getOrNull(3)?.toDoubleOrNull() ?: 0.0,
                                    0.01
                                ) // Allocated
                                assertEquals(
                                    350.0,
                                    cells.getOrNull(4)?.toDoubleOrNull() ?: 0.0,
                                    0.01
                                )  // Spent
                                assertEquals(
                                    850.0,
                                    cells.getOrNull(5)?.toDoubleOrNull() ?: 0.0,
                                    0.01
                                )  // Net Change
                                assertEquals(
                                    1350.0,
                                    cells.getOrNull(6)?.toDoubleOrNull() ?: 0.0,
                                    0.01
                                ) // Closing
                                foundGroceries = true
                            }
                        }
                    }
                    assertTrue("Groceries row not found in Summary_Envelopes", foundGroceries)
                }

                // Also verify Personal vs Business Tax_and_Annual_PnL sheet output
                val personalXlsx = tempFolder.newFile("fy_personal.xlsx")
                FileOutputStream(personalXlsx).use { out ->
                    ExcelWorkbookGenerator.generateFiscalYearWorkbook(
                        database = db,
                        startTime = fyStart,
                        endTime = fyEnd,
                        outputStream = out,
                        taxContext = ExcelWorkbookGenerator.TaxWorkbookExportContext(
                            taxpayerType = TaxpayerType.SALARIED,
                            profileName = "Personal",
                            estimatedIncomeTax = 12000.0,
                            allowableDeductions = 50000.0
                        )
                    )
                }
                personalXlsx.readSpreadsheet {
                    val labels = mutableListOf<String?>()
                    sheet("Tax_and_Annual_PnL") {
                        forEachRow { row -> labels.add(row.toList().getOrNull(0)) }
                    }
                    assertTrue(labels.contains("Total Gross Income"))
                    assertTrue(labels.contains("Personal Living Expenses (Non-Deductible)"))
                    assertTrue(!labels.contains("Deductible Operating Expenses"))
                }

                val businessXlsx = tempFolder.newFile("fy_business.xlsx")
                FileOutputStream(businessXlsx).use { out ->
                    ExcelWorkbookGenerator.generateFiscalYearWorkbook(
                        database = db,
                        startTime = fyStart,
                        endTime = fyEnd,
                        outputStream = out,
                        taxContext = ExcelWorkbookGenerator.TaxWorkbookExportContext(
                            taxpayerType = TaxpayerType.BUSINESS,
                            profileName = "Business",
                            estimatedIncomeTax = 18000.0,
                            allowableDeductions = 0.0
                        )
                    )
                }
                businessXlsx.readSpreadsheet {
                    val labels = mutableListOf<String?>()
                    sheet("Tax_and_Annual_PnL") {
                        forEachRow { row -> labels.add(row.toList().getOrNull(0)) }
                    }
                    assertTrue(labels.contains("Deductible Operating Expenses"))
                    assertTrue(labels.contains("Net Operating Profit (PBT)"))
                    assertTrue(labels.contains("Net Profit After Tax (PAT)"))
                }
            } finally {
                db.close()
            }
        }

    @Test
    fun generateFiscalYearWorkbook_appliesCessToCapitalGainsWithoutDoubleCounting() =
        runBlocking {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val db = Room.inMemoryDatabaseBuilder(context, MoneyManagerDatabase::class.java)
                .allowMainThreadQueries()
                .build()
            try {
                val cal = Calendar.getInstance().apply {
                    set(2026, Calendar.APRIL, 1, 0, 0, 0)
                    set(Calendar.MILLISECOND, 0)
                }
                val fyStart = cal.timeInMillis
                cal.set(2027, Calendar.MARCH, 31, 23, 59, 59)
                val fyEnd = cal.timeInMillis

                val bankId = db.accountDao().insertAccount(
                    AccountEntity(
                        name = "Main Bank",
                        type = AccountType.ASSET,
                        subType = AccountSubType.BANK
                    )
                )
                db.investmentTradeDao().insertTrade(
                    com.fidluc.moneymanager.data.database.entity.InvestmentTradeEntity(
                        accountId = bankId,
                        symbol = "TESTEQ",
                        companyName = "Test Equity",
                        assetType = "EQUITY",
                        intentTag = com.fidluc.moneymanager.data.database.model.IntentTag.LONG_TERM,
                        tradeType = com.fidluc.moneymanager.data.database.model.TradeType.SELL,
                        tradeTimestamp = fyStart + 86_400_000L,
                        exitTimestamp = fyStart + 10L * 86_400_000L,
                        quantity = 10.0,
                        entryPrice = 100.0,
                        exitPrice = 200.0,
                        grossPnl = 1000.0,
                        netPnl = 1000.0,
                        tradeStatus = com.fidluc.moneymanager.data.database.model.TradeStatus.CLOSED
                    )
                )

                val outFile = tempFolder.newFile("fy_cg_cess.xlsx")
                FileOutputStream(outFile).use { out ->
                    ExcelWorkbookGenerator.generateFiscalYearWorkbook(
                        database = db,
                        startTime = fyStart,
                        endTime = fyEnd,
                        outputStream = out,
                        taxContext = ExcelWorkbookGenerator.TaxWorkbookExportContext(
                            taxpayerType = TaxpayerType.SALARIED,
                            profileName = "India New",
                            estimatedIncomeTax = 1040.0,
                            allowableDeductions = 0.0,
                            taxPolicyConfig = com.fidluc.moneymanager.domain.tax.TaxPolicyConfig(
                                stcgRate = 0.20,
                                ltcgRate = 0.125,
                                cessOrSurtaxPct = 4.0,
                                applyCessToCapitalGains = true
                            ),
                            cessOrSurtaxPct = 4.0,
                            applyCessToCapitalGains = true
                        )
                    )
                }

                outFile.readSpreadsheet {
                    val values = mutableMapOf<String, Double?>()
                    sheet("Tax_and_Annual_PnL") {
                        forEachRow { row ->
                            val cells = row.toList()
                            val label = cells.getOrNull(0)
                            val num = cells.getOrNull(2)?.toDoubleOrNull()
                            if (label != null) values[label] = num
                        }
                    }
                    // C5 = 1040.0 (income tax incl. 4% cess)
                    assertEquals(1040.0, values["Estimated Income Tax Liability"]!!, 0.01)
                    // C8 = 1000 * 0.20 = 200 * 1.04 = 208.0 (CG tax incl. 4% cess)
                    assertEquals(208.0, values["Total Capital Gains Tax"]!!, 0.01)
                }
            } finally {
                db.close()
            }
        }

    @Test
    fun generateFiscalYearWorkbook_includesEquityRowsInBalanceSheet_andPreservesNetWorthFormula() =
        runBlocking {
            val dbFile = tempFolder.newFile("fy_equity_bs.db")
            val db = WorkerTestFixtures.buildFileDatabase(
                nameOrPath = dbFile.absolutePath,
                allowMainThreadQueries = false
            )
            try {
                val fyStart = 1_711_929_600_000L
                val fyEnd = fyStart + 365L * 86_400_000L - 1L
                val bankId = db.accountDao().insertAccount(
                    AccountEntity(
                        name = "Main Bank",
                        type = AccountType.ASSET,
                        subType = AccountSubType.BANK
                    )
                )
                val eqId = db.accountDao().insertAccount(
                    AccountEntity(
                        name = "Opening Balances Equity",
                        type = AccountType.EQUITY,
                        subType = AccountSubType.CAPITAL
                    )
                )
                db.ledgerDao().insertBalancedTransaction(
                    JournalEntryEntity(timestamp = fyStart + 1_000L, description = "Opening"),
                    listOf(
                        LedgerEntryEntity(
                            journalId = 0,
                            accountId = bankId,
                            amount = 50_000.0,
                            entryType = EntryType.DEBIT
                        ),
                        LedgerEntryEntity(
                            journalId = 0,
                            accountId = eqId,
                            amount = 50_000.0,
                            entryType = EntryType.CREDIT
                        )
                    )
                )

                val outFile = tempFolder.newFile("fy_equity_bs.xlsx")
                FileOutputStream(outFile).use { out ->
                    ExcelWorkbookGenerator.generateFiscalYearWorkbook(
                        database = db,
                        startTime = fyStart,
                        endTime = fyEnd,
                        outputStream = out
                    )
                }

                outFile.readSpreadsheet {
                    val rows = mutableListOf<List<String?>>()
                    sheet("Balance_Sheet") {
                        forEachRow { row -> rows.add(row.toList()) }
                    }
                    val equityRow =
                        rows.firstOrNull { it.getOrNull(0) == "Opening Balances Equity" }
                    assertEquals("EQUITY", equityRow?.getOrNull(1))
                    assertEquals(50_000.0, equityRow?.getOrNull(2)?.toDoubleOrNull() ?: 0.0, 0.01)
                    val totalEquityRow = rows.firstOrNull { it.getOrNull(0) == "Total Equity" }
                    assertTrue("Expected Total Equity row", totalEquityRow != null)
                    val netWorthRow =
                        rows.firstOrNull { it.getOrNull(0) == "Net Worth (Assets - Liabilities)" }
                    assertTrue("Expected Net Worth row", netWorthRow != null)
                }
            } finally {
                db.close()
            }
        }

    @Test
    fun generateFiscalYearWorkbook_taxSheetExcludesRealizedCapitalGainAndIncludesTradingGains() =
        runBlocking {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val db = Room.inMemoryDatabaseBuilder(context, MoneyManagerDatabase::class.java)
                .allowMainThreadQueries()
                .build()
            try {
                val cal = Calendar.getInstance().apply {
                    set(2026, Calendar.APRIL, 1, 0, 0, 0)
                    set(Calendar.MILLISECOND, 0)
                }
                val fyStart = cal.timeInMillis
                cal.set(2027, Calendar.MARCH, 31, 23, 59, 59)
                val fyEnd = cal.timeInMillis

                val bankId = db.accountDao().insertAccount(
                    AccountEntity(
                        name = "Main Bank",
                        type = AccountType.ASSET,
                        subType = AccountSubType.BANK
                    )
                )
                val salaryId = db.accountDao().insertAccount(
                    AccountEntity(
                        name = "Salary",
                        type = AccountType.INCOME,
                        subType = AccountSubType.INCOME_CATEGORY
                    )
                )
                val rcgId = db.accountDao().insertAccount(
                    AccountEntity(
                        name = com.fidluc.moneymanager.domain.investment.SystemTradingAccounts.REALIZED_CAPITAL_GAIN,
                        type = AccountType.INCOME,
                        subType = AccountSubType.INCOME_CATEGORY
                    )
                )
                db.ledgerDao().insertBalancedTransaction(
                    JournalEntryEntity(timestamp = fyStart + 1_000L, description = "Salary"),
                    listOf(
                        LedgerEntryEntity(
                            journalId = 0,
                            accountId = bankId,
                            amount = 100_000.0,
                            entryType = EntryType.DEBIT
                        ),
                        LedgerEntryEntity(
                            journalId = 0,
                            accountId = salaryId,
                            amount = 100_000.0,
                            entryType = EntryType.CREDIT
                        )
                    )
                )
                db.ledgerDao().insertBalancedTransaction(
                    JournalEntryEntity(
                        timestamp = fyStart + 2_000L,
                        description = "Stock Sale Gain"
                    ),
                    listOf(
                        LedgerEntryEntity(
                            journalId = 0,
                            accountId = bankId,
                            amount = 15_000.0,
                            entryType = EntryType.DEBIT
                        ),
                        LedgerEntryEntity(
                            journalId = 0,
                            accountId = rcgId,
                            amount = 15_000.0,
                            entryType = EntryType.CREDIT
                        )
                    )
                )
                // Add a TRADING gain of 5,000 which SHOULD be included in taxableOperatingIncome
                db.investmentTradeDao().insertTrade(
                    com.fidluc.moneymanager.data.database.entity.InvestmentTradeEntity(
                        accountId = bankId,
                        symbol = "SWING1",
                        companyName = "Swing Trade Co",
                        assetType = "EQUITY",
                        intentTag = com.fidluc.moneymanager.data.database.model.IntentTag.TRADING,
                        tradeType = com.fidluc.moneymanager.data.database.model.TradeType.SELL,
                        tradeTimestamp = fyStart + 86_400_000L,
                        exitTimestamp = fyStart + 5L * 86_400_000L,
                        quantity = 10.0,
                        entryPrice = 100.0,
                        exitPrice = 600.0,
                        grossPnl = 5_000.0,
                        netPnl = 5_000.0,
                        tradeStatus = com.fidluc.moneymanager.data.database.model.TradeStatus.CLOSED
                    )
                )

                val outFile = tempFolder.newFile("fy_tax_parity.xlsx")
                FileOutputStream(outFile).use { out ->
                    ExcelWorkbookGenerator.generateFiscalYearWorkbook(
                        database = db,
                        startTime = fyStart,
                        endTime = fyEnd,
                        outputStream = out,
                        taxContext = ExcelWorkbookGenerator.TaxWorkbookExportContext(
                            taxpayerType = TaxpayerType.SALARIED,
                            profileName = "India New"
                        )
                    )
                }

                outFile.readSpreadsheet {
                    val taxValues = mutableMapOf<String, Double?>()
                    sheet("Tax_and_Annual_PnL") {
                        forEachRow { row ->
                            val cells = row.toList()
                            val label = cells.getOrNull(0)
                            val num = cells.getOrNull(2)?.toDoubleOrNull()
                            if (label != null) taxValues[label] = num
                        }
                    }
                    // 100,000 salary + 5,000 trading gain (excludes 15,000 Realized Capital Gain)
                    assertEquals(105_000.0, taxValues["Total Gross Income"]!!, 0.01)

                    val pnlRows = mutableListOf<List<String?>>()
                    sheet("Profit_and_Loss") {
                        forEachRow { row -> pnlRows.add(row.toList()) }
                    }
                    // Profit_and_Loss still includes the 15,000 Realized Capital Gain row
                    val rcgRow = pnlRows.firstOrNull {
                        it.getOrNull(0) == com.fidluc.moneymanager.domain.investment.SystemTradingAccounts.REALIZED_CAPITAL_GAIN
                    }
                    assertEquals(15_000.0, rcgRow?.getOrNull(2)?.toDoubleOrNull() ?: 0.0, 0.01)
                }
            } finally {
                db.close()
            }
        }
}
