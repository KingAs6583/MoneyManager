package com.fidluc.moneymanager.database

import com.fidluc.moneymanager.data.database.DatabaseSeeder
import com.fidluc.moneymanager.data.database.entity.LedgerEntryEntity
import com.fidluc.moneymanager.data.database.entity.TransactionBookmarkEntity
import com.fidluc.moneymanager.data.database.model.EntryType
import com.fidluc.moneymanager.data.database.model.IntentTag
import com.fidluc.moneymanager.data.database.model.TradeStatus
import com.fidluc.moneymanager.data.database.model.TradeType
import com.fidluc.moneymanager.data.repository.InvestmentRepository
import com.fidluc.moneymanager.data.repository.TransactionBookmarkRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Verification test suite for [DatabaseSeeder] asserting complete database integrity,
 * multi-broker portfolio aggregation, swing trade metrics, and double-entry ledger balance.
 */
class DatabaseSeederTest : BaseDatabaseTest() {

    private lateinit var investmentRepository: InvestmentRepository

    override fun setUp() {
        super.setUp()
        investmentRepository = InvestmentRepository(
            investmentDao = investmentDao,
            investmentTradeDao = investmentTradeDao,
            ledgerDao = ledgerDao,
            accountDao = accountDao,
            ioDispatcher = Dispatchers.Unconfined
        )
    }

    @Test
    fun seedDatabase_populatesAllAccountsAndBalancesCleanly() = runBlocking {
        // Execute master seed
        DatabaseSeeder.seedDatabase(db.openHelper.writableDatabase)

        // 1. Verify Accounts
        val accounts = accountDao.getAllAccounts()
        assertTrue("Expected at least 25 accounts seeded", accounts.size >= 25)

        val alpha = accountDao.getAccountByName("Alpha Brokerage Vault")
        assertNotNull("Alpha Brokerage Vault account must exist", alpha)

        val prime = accountDao.getAccountByName("Prime Wealth Account")
        assertNotNull("Prime Wealth Account must exist", prime)

        // 2. Verify Double-Entry Balance for EVERY Journal Entry
        val cursor = db.openHelper.writableDatabase.query(
            """
            SELECT journal_id,
                   ROUND(SUM(CASE WHEN entry_type = 'DEBIT' THEN amount ELSE 0 END), 2) AS debits,
                   ROUND(SUM(CASE WHEN entry_type = 'CREDIT' THEN amount ELSE 0 END), 2) AS credits
            FROM ledger_entries
            GROUP BY journal_id
            HAVING ABS(debits - credits) > 0.001
            """.trimIndent()
        )
        val unbalancedCount = cursor.count
        cursor.close()
        assertEquals(
            "Double-entry invariant violated: all journal entries must balance debits == credits",
            0,
            unbalancedCount
        )
    }

    @Test
    fun seedDatabase_populatesMultiBrokerSecuritiesAndAggregatesCorrectly() = runBlocking {
        DatabaseSeeder.seedDatabase(db.openHelper.writableDatabase)

        val positions = investmentDao.observeAllPositions().first()
        assertTrue("Expected at least 7 positions seeded", positions.size >= 7)

        // Verify scrip aggregation combining Alpha + Prime for APEXEN
        val aggregatedList = investmentRepository.observeAggregatedHoldings().first()
        val relianceHolding = aggregatedList.find { it.symbol == "APEXEN" }
        assertNotNull("APEXEN holding must exist in aggregated portfolio", relianceHolding)

        // 30 shares @ 2400 (Alpha) + 20 shares @ 2500 (Prime) = 50 shares @ 2440 weighted average
        assertEquals(50.0, relianceHolding!!.totalQuantity, 0.001)
        assertEquals(2440.0, relianceHolding.weightedAveragePrice, 0.01)
        assertEquals(122000.0, relianceHolding.totalInvestedAmount, 0.01)
        assertEquals(142500.0, relianceHolding.currentMarketValue, 0.01)
        assertEquals(20500.0, relianceHolding.unrealizedPnl, 0.01)
        assertEquals(2, relianceHolding.brokerBadges.size)

        // Verify mutual fund positions
        val mutualFunds =
            investmentDao.observePositionsByAssetType("MUTUAL_FUND", IntentTag.LONG_TERM).first()
        assertEquals(2, mutualFunds.size)
        assertTrue(mutualFunds.any { it.symbol == "FLEXI_CAP_FUND" })
        assertTrue(mutualFunds.any { it.symbol == "MIDCAP_FUND" })
    }

    @Test
    fun seedDatabase_populatesSwingTradesAndCalculatesAccuratePnl() = runBlocking {
        DatabaseSeeder.seedDatabase(db.openHelper.writableDatabase)

        val swingTrades = investmentTradeDao.observeSwingTrades().first()
        assertEquals(4, swingTrades.size)

        val winnerTrade = swingTrades.find { it.symbol == "NATSTEEL" }
        assertNotNull(winnerTrade)
        assertEquals(TradeType.SWING, winnerTrade!!.tradeType)
        assertEquals(TradeStatus.CLOSED, winnerTrade.tradeStatus)
        assertEquals(5000.0, winnerTrade.grossPnl, 0.01)
        assertEquals(101.89, winnerTrade.totalCharges, 0.01)
        assertEquals(4898.11, winnerTrade.netPnl, 0.01)

        val loserTrade = swingTrades.find { it.symbol == "DIGIPAY" }
        assertNotNull(loserTrade)
        assertEquals(TradeType.SWING, loserTrade!!.tradeType)
        assertEquals(TradeStatus.CLOSED, loserTrade.tradeStatus)
        assertEquals(-2000.0, loserTrade.grossPnl, 0.01)
        assertEquals(85.50, loserTrade.totalCharges, 0.01)
        assertEquals(-2085.50, loserTrade.netPnl, 0.01)

        val openTrade = swingTrades.find { it.symbol == "NRBK" }
        assertNotNull(openTrade)
        assertEquals(TradeType.SWING, openTrade!!.tradeType)
        assertEquals(TradeStatus.OPEN, openTrade.tradeStatus)
        assertEquals(0.0, openTrade.netPnl, 0.01)

        val cancelledTrade =
            swingTrades.find { it.symbol == "SOFTSYS" && it.tradeStatus == TradeStatus.CANCELLED }
        assertNotNull(cancelledTrade)
        assertEquals(TradeType.SWING, cancelledTrade!!.tradeType)
        assertEquals(TradeStatus.CANCELLED, cancelledTrade.tradeStatus)

        val allTrades = investmentTradeDao.observeAllTrades().first()
        val orderBook = allTrades.filter { it.intentTag == IntentTag.LONG_TERM }
        assertTrue("Expected order book trades for delivery executions", orderBook.size >= 7)
        assertTrue("Expected delivery buy trades", orderBook.any { it.tradeType == TradeType.BUY })
        assertTrue(
            "Expected delivery sell trades",
            orderBook.any { it.tradeType == TradeType.SELL })
    }

    @Test
    fun seedDatabase_populatesAllEnumsAndReconcilesDebtLedgerBalancesCleanly() = runBlocking {
        DatabaseSeeder.seedDatabase(db.openHelper.writableDatabase)
        val sqliteDb = db.openHelper.writableDatabase

        // 1. Verify Asset Categories (All 5 covered)
        val catCursor = sqliteDb.query("SELECT DISTINCT category FROM asset_holdings")
        val categories = mutableSetOf<String>()
        while (catCursor.moveToNext()) {
            categories.add(catCursor.getString(0))
        }
        catCursor.close()
        assertEquals(setOf("ELECTRONICS", "VEHICLE", "GOLD", "REAL_ESTATE", "OTHER"), categories)

        // 2. Verify Depreciation Methods (All 5 covered)
        val depCursor = sqliteDb.query("SELECT DISTINCT depreciation_method FROM asset_holdings")
        val depMethods = mutableSetOf<String>()
        while (depCursor.moveToNext()) {
            depMethods.add(depCursor.getString(0))
        }
        depCursor.close()
        assertEquals(
            setOf("STRAIGHT_LINE", "REDUCING_BALANCE", "SINKING_FUND", "ANNUITY", "NONE"),
            depMethods
        )

        // 3. Verify Asset Statuses (All 3 covered)
        val statusCursor = sqliteDb.query("SELECT DISTINCT status FROM asset_holdings")
        val assetStatuses = mutableSetOf<String>()
        while (statusCursor.moveToNext()) {
            assetStatuses.add(statusCursor.getString(0))
        }
        statusCursor.close()
        assertEquals(setOf("ACTIVE", "DEPRECIATED", "SOLD"), assetStatuses)

        // 4. Verify Debt Types (All 4 covered)
        val debtTypeCursor = sqliteDb.query("SELECT DISTINCT debt_type FROM debt_loans")
        val debtTypes = mutableSetOf<String>()
        while (debtTypeCursor.moveToNext()) {
            debtTypes.add(debtTypeCursor.getString(0))
        }
        debtTypeCursor.close()
        assertEquals(
            setOf("LENT_TO_OTHER", "BORROWED_FROM_OTHER", "FORMAL_LOAN", "CREDIT_CARD"),
            debtTypes
        )

        // 5. Verify Debt Statuses (All 3 covered)
        val debtStatusCursor = sqliteDb.query("SELECT DISTINCT status FROM debt_loans")
        val debtStatuses = mutableSetOf<String>()
        while (debtStatusCursor.moveToNext()) {
            debtStatuses.add(debtStatusCursor.getString(0))
        }
        debtStatusCursor.close()
        assertEquals(setOf("ACTIVE", "SETTLED", "DEFAULTED"), debtStatuses)

        // 6. Verify Envelope Types (All 4 covered)
        val envCursor = sqliteDb.query("SELECT DISTINCT envelope_type FROM envelopes")
        val envTypes = mutableSetOf<String>()
        while (envCursor.moveToNext()) {
            envTypes.add(envCursor.getString(0))
        }
        envCursor.close()
        assertTrue(
            envTypes.containsAll(
                listOf(
                    "SPENDING",
                    "SAVINGS_GOAL",
                    "ASSET_RESERVE",
                    "DEBT_PAYOFF"
                )
            )
        )

        // 7. Verify Exact Rupee Balance on Peer & Formal Debt Accounts
        fun getNetBalance(accountId: Long): Double {
            val cur = sqliteDb.query(
                "SELECT ROUND(COALESCE(SUM(CASE WHEN entry_type = 'DEBIT' THEN amount ELSE -amount END), 0.0), 2) FROM ledger_entries WHERE account_id = $accountId"
            )
            cur.moveToFirst()
            val bal = cur.getDouble(0)
            cur.close()
            return bal
        }

        // Rahul Sharma (Account 19): Disbursed 15k - Repaid 5k + Split share 605 = 10,605 debit balance
        assertEquals(10605.0, getNetBalance(19L), 0.01)

        // Priya Patel (Account 20): Disbursed 8k = 8,000 debit balance
        assertEquals(8000.0, getNetBalance(20L), 0.01)

        // Vikram Singh (Account 21): Disbursed 25k - Repaid 25k = 0.0 balance (SETTLED)
        assertEquals(0.0, getNetBalance(21L), 0.01)

        // Amit Verma (Account 25): Invoiced 12k payable = -12,000 credit balance
        assertEquals(-12000.0, getNetBalance(25L), 0.01)

        // HDFC Auto Loan (Account 24): Disbursed 500k - EMI Principal 9850 = -490,150 credit balance
        assertEquals(-490150.0, getNetBalance(24L), 0.01)

        // OneCard Metal (Account 23): Spend 42,250 = -42,250 credit balance
        assertEquals(-42250.0, getNetBalance(23L), 0.01)
    }

    @Test
    fun resetDatabase_isIdempotentAndReseedsCleanly() = runBlocking {
        // First run
        DatabaseSeeder.seedDatabase(db.openHelper.writableDatabase)
        val initialAccounts = accountDao.getAllAccounts().size

        // Reseed
        db.resetDatabase()
        val reseededAccounts = accountDao.getAllAccounts().size

        assertEquals(initialAccounts, reseededAccounts)
    }

    @Test
    fun seedDatabase_populatesTemplatesAndValidatesTaxConfigurations() = runBlocking {
        DatabaseSeeder.seedDatabase(db.openHelper.writableDatabase)

        val bookmarks: List<TransactionBookmarkEntity> = transactionBookmarkDao.getAllBookmarks()
        assertTrue("Expected at least 14 bookmark templates seeded", bookmarks.size >= 14)

        // 1. Verify Expense with 18% GST Exclusive Tax
        val gstExclusiveTemplate = bookmarks.find { it.title.contains("18% GST") }
        assertNotNull("18% GST Exclusive template must exist", gstExclusiveTemplate)
        assertEquals("EXPENSE", gstExclusiveTemplate!!.transactionType)
        assertTrue(gstExclusiveTemplate.hasTax)
        assertEquals(18.0, gstExclusiveTemplate.taxRate, 0.001)
        assertEquals("EXCLUSIVE", gstExclusiveTemplate.taxMode)
        assertEquals(8L, gstExclusiveTemplate.taxAccountId)

        // 2. Verify Expense with 5% GST Inclusive Tax
        val gstInclusiveTemplate = bookmarks.find { it.title.contains("5% GST") }
        assertNotNull("5% GST Inclusive template must exist", gstInclusiveTemplate)
        assertEquals("EXPENSE", gstInclusiveTemplate!!.transactionType)
        assertTrue(gstInclusiveTemplate.hasTax)
        assertEquals(5.0, gstInclusiveTemplate.taxRate, 0.001)
        assertEquals("INCLUSIVE", gstInclusiveTemplate.taxMode)
        assertEquals(11L, gstInclusiveTemplate.taxAccountId)

        // 3. Verify Income with 10% TDS Withholding Asset
        val tdsIncomeTemplate = bookmarks.find { it.title.contains("10% TDS") }
        assertNotNull("10% TDS Income template must exist", tdsIncomeTemplate)
        assertEquals("INCOME", tdsIncomeTemplate!!.transactionType)
        assertTrue(tdsIncomeTemplate.hasTax)
        assertEquals(10.0, tdsIncomeTemplate.taxRate, 0.001)
        assertEquals("INCLUSIVE", tdsIncomeTemplate.taxMode)
        assertEquals(9L, tdsIncomeTemplate.taxAccountId)

        // 4. Verify Transfer template (ATM Cash Withdrawal)
        val transferTemplate =
            bookmarks.find { it.transactionType == "TRANSFER" && it.title.contains("ATM") }
        assertNotNull("ATM transfer template must exist", transferTemplate)
        assertEquals(10L, transferTemplate!!.fromAccountId)
        assertEquals(7L, transferTemplate.toAccountId)

        // 5. Verify Credit Card Bill Settlement Transfer
        val ccTemplate = bookmarks.find { it.title.contains("Credit Card Bill") }
        assertNotNull("Credit card settlement template must exist", ccTemplate)
        assertEquals("TRANSFER", ccTemplate!!.transactionType)
        assertEquals(10L, ccTemplate.fromAccountId)
        assertEquals(22L, ccTemplate.toAccountId)

        // 6. Verify Mutual Fund SIP Allocation Transfer
        val sipTemplate = bookmarks.find { it.title.contains("Mutual Fund SIP") }
        assertNotNull("Mutual Fund SIP template must exist", sipTemplate)
        assertEquals("TRANSFER", sipTemplate!!.transactionType)
        assertEquals(10L, sipTemplate.fromAccountId)
        assertEquals(14L, sipTemplate.toAccountId)
        assertEquals(6L, sipTemplate.envelopeId)
    }

    @Test
    fun seedDatabase_templatesBookCleanlyWithStrictDoubleEntryBalance() = runBlocking {
        DatabaseSeeder.seedDatabase(db.openHelper.writableDatabase)

        val repository = TransactionBookmarkRepository(
            bookmarkDao = transactionBookmarkDao,
            ledgerDao = ledgerDao,
            ioDispatcher = Dispatchers.Unconfined
        )

        val bookmarks: List<TransactionBookmarkEntity> = transactionBookmarkDao.getAllBookmarks()

        // 1. Book the 18% GST Exclusive Template (₹50,000 base + 18% GST = ₹59,000 total)
        val gstTemplate = bookmarks.first { it.title.contains("18% GST") }
        val bookedGstJournalId = repository.bookTemplate(gstTemplate.id)
        assertTrue(bookedGstJournalId > 0)

        val gstEntries: List<LedgerEntryEntity> =
            ledgerDao.getLedgerEntriesByJournalId(bookedGstJournalId)
        assertEquals("Expected 3 balanced legs for exclusive tax expense", 3, gstEntries.size)

        val gstDebitSum = gstEntries.filter { it.entryType == EntryType.DEBIT }.sumOf { it.amount }
        val gstCreditSum =
            gstEntries.filter { it.entryType == EntryType.CREDIT }.sumOf { it.amount }
        assertEquals(
            "Double-entry balance violated for exclusive GST",
            gstDebitSum,
            gstCreditSum,
            0.01
        )
        assertEquals(59000.0, gstCreditSum, 0.01)

        // Verify tax leg posted to Advance Tax Account (ID 8)
        val taxLeg = gstEntries.find { it.accountId == 8L }
        assertNotNull("Tax split must post to tax account 8", taxLeg)
        assertEquals(9000.0, taxLeg!!.amount, 0.01)

        // 2. Book the 10% TDS Withholding Income Template (₹50,000 gross: ₹45,000 net cash + ₹5,000 TDS)
        val tdsTemplate = bookmarks.first { it.title.contains("10% TDS") }
        val bookedTdsJournalId = repository.bookTemplate(tdsTemplate.id)
        assertTrue(bookedTdsJournalId > 0)

        val tdsEntries: List<LedgerEntryEntity> =
            ledgerDao.getLedgerEntriesByJournalId(bookedTdsJournalId)
        assertEquals("Expected 3 balanced legs for TDS income", 3, tdsEntries.size)

        val tdsDebitSum = tdsEntries.filter { it.entryType == EntryType.DEBIT }.sumOf { it.amount }
        val tdsCreditSum =
            tdsEntries.filter { it.entryType == EntryType.CREDIT }.sumOf { it.amount }
        assertEquals(
            "Double-entry balance violated for TDS income",
            tdsDebitSum,
            tdsCreditSum,
            0.01
        )
        assertEquals(50000.0, tdsCreditSum, 0.01)

        // 3. Book the ATM Transfer Template
        val transferTemplate =
            bookmarks.first { it.transactionType == "TRANSFER" && it.title.contains("ATM") }
        val bookedTransferId = repository.bookTemplate(transferTemplate.id)
        assertTrue(bookedTransferId > 0)

        val transferEntries: List<LedgerEntryEntity> =
            ledgerDao.getLedgerEntriesByJournalId(bookedTransferId)
        assertEquals("Expected 2 balanced contra legs for transfer", 2, transferEntries.size)
        val transferDebit = transferEntries.first { it.entryType == EntryType.DEBIT }.amount
        val transferCredit = transferEntries.first { it.entryType == EntryType.CREDIT }.amount
        assertEquals(transferDebit, transferCredit, 0.01)
    }

    @Test
    fun seedDatabase_booksCreditCardSettlementAndSipTemplatesCleanly() = runBlocking {
        DatabaseSeeder.seedDatabase(db.openHelper.writableDatabase)

        val repository = TransactionBookmarkRepository(
            bookmarkDao = transactionBookmarkDao,
            ledgerDao = ledgerDao,
            ioDispatcher = Dispatchers.Unconfined
        )

        val bookmarks: List<TransactionBookmarkEntity> = transactionBookmarkDao.getAllBookmarks()

        // 1. Book Credit Card Bill Settlement Template (₹18,450.50 Bank -> ICICI Credit Card)
        val ccTemplate = bookmarks.first { it.title.contains("Credit Card Bill") }
        val ccJournalId = repository.bookTemplate(ccTemplate.id)
        assertTrue(ccJournalId > 0)

        val ccEntries = ledgerDao.getLedgerEntriesByJournalId(ccJournalId)
        assertEquals("Expected 2 balanced legs for credit card transfer", 2, ccEntries.size)
        val ccDebitLeg = ccEntries.first { it.entryType == EntryType.DEBIT }
        val ccCreditLeg = ccEntries.first { it.entryType == EntryType.CREDIT }
        assertEquals(22L, ccDebitLeg.accountId) // ICICI Credit Card liability reduced
        assertEquals(10L, ccCreditLeg.accountId) // Bank liquid asset reduced
        assertEquals(18450.50, ccDebitLeg.amount, 0.01)
        assertEquals(18450.50, ccCreditLeg.amount, 0.01)

        // 2. Book Mutual Fund SIP Allocation Template (₹5,000 Bank -> Groww Brokerage with Envelope 6)
        val sipTemplate = bookmarks.first { it.title.contains("Mutual Fund SIP") }
        val sipJournalId = repository.bookTemplate(sipTemplate.id)
        assertTrue(sipJournalId > 0)

        val sipEntries = ledgerDao.getLedgerEntriesByJournalId(sipJournalId)
        assertEquals("Expected 2 balanced legs for SIP transfer", 2, sipEntries.size)
        val sipDebit = sipEntries.first { it.entryType == EntryType.DEBIT }
        val sipCredit = sipEntries.first { it.entryType == EntryType.CREDIT }
        assertEquals(14L, sipDebit.accountId) // Groww Brokerage asset increased
        assertEquals(10L, sipCredit.accountId) // Bank liquid asset reduced
        assertEquals(5000.0, sipDebit.amount, 0.01)
        assertEquals(5000.0, sipCredit.amount, 0.01)

        // 3. Book Weekend Dining 5% GST Inclusive Template (₹2,625 total: ₹2,500 base + ₹125 tax)
        val diningTemplate = bookmarks.first { it.title.contains("Weekend Dining") }
        val diningJournalId = repository.bookTemplate(diningTemplate.id)
        assertTrue(diningJournalId > 0)

        val diningEntries = ledgerDao.getLedgerEntriesByJournalId(diningJournalId)
        assertEquals("Expected 3 balanced legs for inclusive GST dining", 3, diningEntries.size)
        val diningDebitSum =
            diningEntries.filter { it.entryType == EntryType.DEBIT }.sumOf { it.amount }
        val diningCreditSum =
            diningEntries.filter { it.entryType == EntryType.CREDIT }.sumOf { it.amount }
        assertEquals(
            "Double-entry balance violated for inclusive dining",
            diningDebitSum,
            diningCreditSum,
            0.01
        )
        assertEquals(2625.0, diningCreditSum, 0.01)

        val diningExpenseLeg = diningEntries.find { it.accountId == 34L }
        assertNotNull(diningExpenseLeg)
        assertEquals(2500.0, diningExpenseLeg!!.amount, 0.01)

        val diningTaxLeg = diningEntries.find { it.accountId == 11L }
        assertNotNull(diningTaxLeg)
        assertEquals(125.0, diningTaxLeg!!.amount, 0.01)
    }

    @Test
    fun seedDatabase_populatesCorporateActionsAndDepreciationSchedules() = runBlocking {
        DatabaseSeeder.seedDatabase(db.openHelper.writableDatabase)

        val sqliteDb = db.openHelper.writableDatabase

        // 1. Verify Corporate Actions
        val corpCursor = sqliteDb.query("SELECT action_type FROM corporate_actions")
        val corpActions = mutableListOf<String>()
        while (corpCursor.moveToNext()) {
            corpActions.add(corpCursor.getString(0))
        }
        corpCursor.close()

        assertTrue("Expected at least 3 corporate actions", corpActions.size >= 3)
        assertTrue(corpActions.contains("DIVIDEND"))
        assertTrue(corpActions.contains("STOCK_SPLIT"))
        assertTrue(corpActions.contains("BONUS_SHARES"))

        // 2. Verify Depreciation Schedules
        val depCursor = sqliteDb.query("SELECT COUNT(*) FROM depreciation_schedules")
        depCursor.moveToFirst()
        val depCount = depCursor.getInt(0)
        depCursor.close()
        assertTrue("Expected at least 4 depreciation schedules", depCount >= 4)

        // 3. Verify Debt & Loans
        val debtCursor = sqliteDb.query("SELECT COUNT(*) FROM debt_loans")
        debtCursor.moveToFirst()
        val debtCount = debtCursor.getInt(0)
        debtCursor.close()
        assertTrue("Expected at least 4 debt/loan records", debtCount >= 4)

        // 4. Verify Financial Goals
        val goalsCursor = sqliteDb.query("SELECT COUNT(*) FROM financial_goals")
        goalsCursor.moveToFirst()
        val goalsCount = goalsCursor.getInt(0)
        goalsCursor.close()
        assertTrue("Expected at least 2 financial goals", goalsCount >= 2)
    }

    @Test
    fun seedDatabase_populatesStagedTransactionsAndMerchantRules() = runBlocking {
        DatabaseSeeder.seedDatabase(db.openHelper.writableDatabase)
        val sqliteDb = db.openHelper.writableDatabase

        val stagedCursor = sqliteDb.query("SELECT COUNT(*) FROM staged_transactions")
        stagedCursor.moveToFirst()
        val stagedCount = stagedCursor.getInt(0)
        stagedCursor.close()
        assertTrue("Expected at least 4 staged transactions seeded", stagedCount >= 4)

        val rulesCursor = sqliteDb.query("SELECT COUNT(*) FROM merchant_rules")
        rulesCursor.moveToFirst()
        val rulesCount = rulesCursor.getInt(0)
        rulesCursor.close()
        assertTrue("Expected at least 5 merchant rules seeded", rulesCount >= 5)
    }
}
