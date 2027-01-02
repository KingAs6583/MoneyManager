package com.fidluc.moneymanager.core.data.portability

import android.content.Context
import com.fidluc.moneymanager.testutil.WorkerTestFixtures
import androidx.test.core.app.ApplicationProvider
import com.fidluc.moneymanager.data.database.MoneyManagerDatabase
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.InvestmentPositionEntity
import com.fidluc.moneymanager.data.database.entity.InvestmentTradeEntity
import com.fidluc.moneymanager.data.database.entity.JournalEntryEntity
import com.fidluc.moneymanager.data.database.entity.LedgerEntryEntity
import com.fidluc.moneymanager.data.database.entity.RecurringTransactionEntity
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.EntryType
import com.fidluc.moneymanager.data.database.model.IntentTag
import com.fidluc.moneymanager.data.database.model.RecurrenceFrequency
import com.fidluc.moneymanager.data.database.model.TradeType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [34])
class FiscalYearArchiveEngineTest {

    private lateinit var context: Context
    private lateinit var fileDb: MoneyManagerDatabase

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getDatabasePath(MoneyManagerDatabase.DATABASE_NAME).delete()
        File(context.filesDir, "backups").deleteRecursively()
        fileDb = WorkerTestFixtures.buildFileDatabase(
            context = context,
            nameOrPath = MoneyManagerDatabase.DATABASE_NAME
        )
    }

    @After
    fun tearDown() {
        fileDb.close()
        context.getDatabasePath(MoneyManagerDatabase.DATABASE_NAME).delete()
        File(context.filesDir, "backups").deleteRecursively()
        FiscalYearArchiveEngine.cleanupReadOnlyTempFiles(context)
    }

    @Test
    fun resetTransactionsKeepingAccounts_createsBackupWipesLedgerAndPreservesAccounts() = runTest {
        val accountDao = fileDb.accountDao()
        val ledgerDao = fileDb.ledgerDao()
        val recurringDao = fileDb.recurringTransactionDao()

        val bankId = accountDao.insertAccount(
            AccountEntity(
                name = "HDFC Bank",
                type = AccountType.ASSET,
                subType = AccountSubType.BANK
            )
        )
        val foodId = accountDao.insertAccount(
            AccountEntity(
                name = "Food",
                type = AccountType.EXPENSE,
                subType = AccountSubType.EXPENSE_CATEGORY
            )
        )
        val friendId = accountDao.insertAccount(
            AccountEntity(
                name = "Lent: Rahul",
                type = AccountType.ASSET,
                subType = AccountSubType.RECEIVABLE
            )
        )

        ledgerDao.insertBalancedTransaction(
            JournalEntryEntity(timestamp = 1_000_000L, description = "Lunch"),
            listOf(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = foodId,
                    amount = 500.0,
                    entryType = EntryType.DEBIT
                ),
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = bankId,
                    amount = 500.0,
                    entryType = EntryType.CREDIT
                )
            )
        )
        val pastDue = System.currentTimeMillis() - 100_000L
        val ruleId = recurringDao.insertRecurring(
            RecurringTransactionEntity(
                title = "Rent",
                amount = 10000.0,
                fromAccountId = bankId,
                toAccountId = foodId,
                frequency = RecurrenceFrequency.MONTHLY,
                nextDueDate = pastDue
            )
        )

        val backup = FiscalYearArchiveEngine.resetTransactionsKeepingAccounts(context, fileDb)
        assertTrue(backup.file.exists())
        assertEquals(0, ledgerDao.getTransactionCount())

        val remainingAccounts = accountDao.observeAllActiveAccounts().first()
        assertTrue(remainingAccounts.any { it.id == bankId })
        assertTrue(remainingAccounts.any { it.id == foodId })
        assertFalse(
            "Orphaned RECEIVABLE account should be deleted",
            remainingAccounts.any { it.id == friendId })

        val updatedRule = recurringDao.getRecurringById(ruleId)!!
        assertTrue(
            "Recurring due date should advance past now",
            updatedRule.nextDueDate > System.currentTimeMillis()
        )
    }

    @Test
    fun closeFyArchive_postsOpeningPrunesAndBlocksMerge() =
        runTest {
            val accountDao = fileDb.accountDao()
            val ledgerDao = fileDb.ledgerDao()
            val snapshotDao = fileDb.accountFiscalSnapshotDao()

            val bankId = accountDao.insertAccount(
                AccountEntity(
                    name = "ICICI Bank",
                    type = AccountType.ASSET,
                    subType = AccountSubType.BANK
                )
            )
            val salaryId = accountDao.insertAccount(
                AccountEntity(
                    name = "Salary",
                    type = AccountType.INCOME,
                    subType = AccountSubType.INCOME_CATEGORY
                )
            )
            val foodId = accountDao.insertAccount(
                AccountEntity(
                    name = "Groceries",
                    type = AccountType.EXPENSE,
                    subType = AccountSubType.EXPENSE_CATEGORY
                )
            )
            val brokerId = accountDao.insertAccount(
                AccountEntity(
                    name = "Zerodha",
                    type = AccountType.ASSET,
                    subType = AccountSubType.BROKERAGE
                )
            )

            val fyStart = 1_700_000_000_000L
            val fyEnd = 1_710_000_000_000L

            // Salary +10,000, Groceries -2,500 => Closing Bank = 7,500
            ledgerDao.insertBalancedTransaction(
                JournalEntryEntity(timestamp = fyStart + 10_000L, description = "Monthly Salary"),
                listOf(
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = bankId,
                        amount = 10000.0,
                        entryType = EntryType.DEBIT
                    ),
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = salaryId,
                        amount = 10000.0,
                        entryType = EntryType.CREDIT
                    )
                )
            )
            ledgerDao.insertBalancedTransaction(
                JournalEntryEntity(timestamp = fyStart + 20_000L, description = "Supermarket"),
                listOf(
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = foodId,
                        amount = 2500.0,
                        entryType = EntryType.DEBIT
                    ),
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = bankId,
                        amount = 2500.0,
                        entryType = EntryType.CREDIT
                    )
                )
            )

            // Trade-linked journal inside FY (must be preserved when pruning)
            val tradeJournalId = ledgerDao.insertBalancedTransaction(
                JournalEntryEntity(timestamp = fyStart + 30_000L, description = "Buy INFY"),
                listOf(
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = brokerId,
                        amount = 1000.0,
                        entryType = EntryType.DEBIT
                    ),
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = bankId,
                        amount = 1000.0,
                        entryType = EntryType.CREDIT
                    )
                )
            )
            val posId = fileDb.investmentDao().insertPosition(
                InvestmentPositionEntity(
                    accountId = brokerId,
                    symbol = "INFY",
                    name = "Infosys",
                    assetType = "EQUITY",
                    intentTag = IntentTag.LONG_TERM,
                    quantity = 1.0,
                    averageBuyPrice = 1000.0,
                    currentPrice = 1000.0
                )
            )
            fileDb.investmentTradeDao().insertTrade(
                InvestmentTradeEntity(
                    accountId = brokerId,
                    journalId = tradeJournalId,
                    symbol = "INFY",
                    companyName = "Infosys",
                    tradeType = TradeType.BUY,
                    intentTag = IntentTag.LONG_TERM,
                    quantity = 1.0,
                    entryPrice = 1000.0,
                    tradeTimestamp = fyStart + 30_000L
                )
            )

            val outBytes = ByteArrayOutputStream()
            val result = FiscalYearArchiveEngine.closeFiscalYearAndArchive(
                context = context,
                database = fileDb,
                fiscalYearLabel = "2024-25",
                fyStartMillis = fyStart,
                fyEndMillis = fyEnd,
                exportOutputStream = outBytes,
                password = null,
                pruneAfterExport = true
            )

            assertEquals("2024-25", result.fiscalYear)
            assertEquals(2, result.prunedJournalCount) // Salary + Supermarket pruned
            assertEquals(1, result.preservedLinkedCount) // Trade journal preserved

            // Bank closing balance snapshot = 10,000 - 2,500 - 1,000 = 6,500
            val bankSnapshot = snapshotDao.getSnapshot(bankId, "2024-25")
            assertNotNull(bankSnapshot)
            assertEquals(6500.0, bankSnapshot!!.closingBalance, 0.01)

            // Verify trade journal still exists + Opening Balance entry posted at fyEnd + 1
            assertNotNull(ledgerDao.getJournalEntryById(tradeJournalId))
            val bankBalanceAfterPrune =
                fileDb.ledgerAnalyticsDao()
                    .observeAccountSignedBalanceBefore(bankId, Long.MAX_VALUE).first()
            assertEquals(6500.0, bankBalanceAfterPrune, 0.01)

            val archiveBytes = outBytes.toByteArray()
            assertTrue(archiveBytes.isNotEmpty())

            // Verify Read-Only Audit Viewer reads the exported archive
            val loaded = FiscalYearArchiveEngine.loadArchiveForReadOnlyView(
                context = context,
                inputStream = ByteArrayInputStream(archiveBytes),
                password = null
            )
            assertEquals("FISCAL_YEAR_AUDIT", loaded.metadata.archiveType)
            assertEquals("2024-25", loaded.metadata.fiscalYear)
            assertEquals(3, loaded.transactions.size)

            // Verify Full Restore rejects the FY Audit Archive
            var restoreBlocked = false
            var restoreError: String? = null
            try {
                DatabaseBackupEngine.restoreDatabaseFromStream(
                    context = context,
                    database = fileDb,
                    inputStream = ByteArrayInputStream(archiveBytes),
                    password = null
                )
            } catch (e: IllegalArgumentException) {
                restoreError = e.message
                restoreBlocked = e.message?.contains("Fiscal Year Audit Archive") == true
            }
            assertTrue(
                "Full Restore must block FY Audit Archive (error=$restoreError)",
                restoreBlocked
            )

            // Verify Smart Merge rejects the FY Audit Archive
            var mergeBlocked = false
            try {
                DatabaseMergeEngine.mergeDatabaseFromStream(
                    context = context,
                    database = fileDb,
                    inputStream = ByteArrayInputStream(archiveBytes),
                    password = null
                )
            } catch (e: IllegalArgumentException) {
                mergeBlocked = e.message?.contains("Fiscal Year Audit Archive") == true
            }
            assertTrue("Smart Merge must block FY Audit Archive", mergeBlocked)
        }

    @Test
    fun loadArchiveForReadOnlyView_netsContraIncomeAndExpenseLegs() =
        kotlinx.coroutines.runBlocking {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val dbName = "test_contra_fy_archive.db"
            context.deleteDatabase(dbName)
            val archiveDb = WorkerTestFixtures.buildFileDatabase(
                context = context,
                nameOrPath = dbName
            )

            try {
                val accountDao = archiveDb.accountDao()
                val ledgerDao = archiveDb.ledgerDao()
                val bankId = accountDao.insertAccount(
                    AccountEntity(
                        name = "Bank",
                        type = AccountType.ASSET,
                        subType = AccountSubType.BANK
                    )
                )
                val salaryId = accountDao.insertAccount(
                    AccountEntity(
                        name = "Salary",
                        type = AccountType.INCOME,
                        subType = AccountSubType.INCOME_CATEGORY
                    )
                )
                val expenseId = accountDao.insertAccount(
                    AccountEntity(
                        name = "Shopping",
                        type = AccountType.EXPENSE,
                        subType = AccountSubType.EXPENSE_CATEGORY
                    )
                )

                // Income 1000 - Income reversal 200 = 800 net income
                ledgerDao.insertBalancedTransaction(
                    JournalEntryEntity(timestamp = 1_700_000_001_000L, description = "Salary"),
                    listOf(
                        LedgerEntryEntity(
                            journalId = 0,
                            accountId = bankId,
                            amount = 1000.0,
                            entryType = EntryType.DEBIT
                        ),
                        LedgerEntryEntity(
                            journalId = 0,
                            accountId = salaryId,
                            amount = 1000.0,
                            entryType = EntryType.CREDIT
                        )
                    )
                )
                ledgerDao.insertBalancedTransaction(
                    JournalEntryEntity(
                        timestamp = 1_700_000_002_000L,
                        description = "Salary Reversal"
                    ),
                    listOf(
                        LedgerEntryEntity(
                            journalId = 0,
                            accountId = salaryId,
                            amount = 200.0,
                            entryType = EntryType.DEBIT
                        ),
                        LedgerEntryEntity(
                            journalId = 0,
                            accountId = bankId,
                            amount = 200.0,
                            entryType = EntryType.CREDIT
                        )
                    )
                )
                // Expense 500 - Expense refund 150 = 350 net expense
                ledgerDao.insertBalancedTransaction(
                    JournalEntryEntity(timestamp = 1_700_000_003_000L, description = "Order"),
                    listOf(
                        LedgerEntryEntity(
                            journalId = 0,
                            accountId = expenseId,
                            amount = 500.0,
                            entryType = EntryType.DEBIT
                        ),
                        LedgerEntryEntity(
                            journalId = 0,
                            accountId = bankId,
                            amount = 500.0,
                            entryType = EntryType.CREDIT
                        )
                    )
                )
                ledgerDao.insertBalancedTransaction(
                    JournalEntryEntity(
                        timestamp = 1_700_000_004_000L,
                        description = "Order Refund"
                    ),
                    listOf(
                        LedgerEntryEntity(
                            journalId = 0,
                            accountId = bankId,
                            amount = 150.0,
                            entryType = EntryType.DEBIT
                        ),
                        LedgerEntryEntity(
                            journalId = 0,
                            accountId = expenseId,
                            amount = 150.0,
                            entryType = EntryType.CREDIT
                        )
                    )
                )
                DatabaseBackupEngine.checkpointWal(archiveDb)
                archiveDb.close()

                val archiveBytes = context.getDatabasePath(dbName).readBytes()
                val loaded = FiscalYearArchiveEngine.loadArchiveForReadOnlyView(
                    context = context,
                    inputStream = ByteArrayInputStream(archiveBytes),
                    password = null
                )

                assertEquals(800.0, loaded.totalIncome, 0.01)
                assertEquals(350.0, loaded.totalExpense, 0.01)
            } finally {
                context.deleteDatabase(dbName)
            }
        }

    @Test
    fun closeFiscalYearAndArchive_excludesCrossYearVoidingReversalFromExpenseTotal() = runTest {
        val bankId = fileDb.accountDao().insertAccount(
            AccountEntity(name = "Bank", type = AccountType.ASSET, subType = AccountSubType.BANK)
        )
        val expenseId = fileDb.accountDao().insertAccount(
            AccountEntity(
                name = "Shopping",
                type = AccountType.EXPENSE,
                subType = AccountSubType.EXPENSE_CATEGORY
            )
        )
        val start = 1_700_000_000_000L
        val end = start + 10_000L

        suspend fun recordExpense(
            journal: JournalEntryEntity,
            amount: Double,
            debit: Long = expenseId,
            credit: Long = bankId
        ): Long = fileDb.ledgerDao().insertBalancedTransaction(
            journal,
            listOf(
                LedgerEntryEntity(
                    journalId = 0, accountId = debit, amount = amount, entryType = EntryType.DEBIT
                ),
                LedgerEntryEntity(
                    journalId = 0, accountId = credit, amount = amount, entryType = EntryType.CREDIT
                )
            )
        )

        val originalId = recordExpense(
            JournalEntryEntity(
                timestamp = start - 1,
                description = "Voided order",
                isVoided = true
            ),
            amount = 70.0
        )
        val reversalId = recordExpense(
            JournalEntryEntity(
                timestamp = start,
                description = "Void reversal",
                reversalOfId = originalId
            ),
            amount = 70.0,
            debit = bankId,
            credit = expenseId
        )
        val inYearId = recordExpense(
            JournalEntryEntity(timestamp = end, description = "In-year order"),
            amount = 200.0
        )
        recordExpense(
            JournalEntryEntity(timestamp = end + 1, description = "Next-year order"),
            amount = 90.0
        )

        val archive = ByteArrayOutputStream()
        FiscalYearArchiveEngine.closeFiscalYearAndArchive(
            context = context,
            database = fileDb,
            fiscalYearLabel = "2024-25",
            fyStartMillis = start,
            fyEndMillis = end,
            exportOutputStream = archive,
            pruneAfterExport = false
        )

        val loaded = FiscalYearArchiveEngine.loadArchiveForReadOnlyView(
            context = context,
            inputStream = ByteArrayInputStream(archive.toByteArray()),
            password = null
        )
        assertTrue(loaded.transactions.map { it.journalId }
            .containsAll(listOf(reversalId, inYearId)))
        assertEquals(200.0, loaded.totalExpense, 0.01)
    }

    @Test
    fun exportLoadedArchiveToCsv_quotesArchiveTypeAndFiscalYearMetadata() = runTest {
        val data = ArchiveLoadedData(
            metadata = ArchiveMetadataInfo(
                archiveType = "AUDIT, \"PRO\"",
                fiscalYear = "FY 2024, \"25\"",
                fyStartMillis = 0L,
                fyEndMillis = 1L,
                exportedAtMillis = 0L
            ),
            totalIncome = 1000.0,
            totalExpense = 0.0,
            accountBalances = emptyList(),
            transactions = listOf(
                ArchiveTransactionRow(
                    journalId = 1L,
                    timestamp = 1_700_000_000_000L,
                    description = "Salary",
                    amount = 1000.0,
                    kind = "INCOME",
                    routingLabel = "Bank",
                    isVoided = false
                )
            )
        )
        val out = ByteArrayOutputStream()
        FiscalYearArchiveEngine.exportLoadedArchiveToCsv(data, out)
        val lines = out.toString(Charsets.UTF_8.name()).trim().lines()
        assertEquals(2, lines.size)
        assertTrue(lines[1].startsWith("\"AUDIT, \"\"PRO\"\"\",\"FY 2024, \"\"25\"\"\","))
    }

    @Test
    fun loadArchiveForReadOnlyView_invalidArchive_cleansUpTempFiles() = runTest {
        var threw = false
        try {
            FiscalYearArchiveEngine.loadArchiveForReadOnlyView(
                context = context,
                inputStream = "NOT_A_SQLITE_FILE".byteInputStream()
            )
        } catch (_: IllegalArgumentException) {
            threw = true
        }
        assertTrue(threw)
        assertTrue(!File(context.cacheDir, "audit_archive_raw.tmp").exists())
        assertTrue(!File(context.cacheDir, "audit_archive_readonly.db").exists())
    }

    @Test
    fun closeFyArchive_retainsBadDebtJournals() =
        runTest {
            val accountDao = fileDb.accountDao()
            val ledgerDao = fileDb.ledgerDao()
            val debtLoanDao = fileDb.debtLoanDao()

            val bankId = accountDao.insertAccount(
                AccountEntity(
                    name = "Bank",
                    type = AccountType.ASSET,
                    subType = AccountSubType.BANK
                )
            )
            val receivableId = accountDao.insertAccount(
                AccountEntity(
                    name = "Lent: Rahul",
                    type = AccountType.ASSET,
                    subType = AccountSubType.RECEIVABLE
                )
            )
            val foodId = accountDao.insertAccount(
                AccountEntity(
                    name = "Food",
                    type = AccountType.EXPENSE,
                    subType = AccountSubType.EXPENSE_CATEGORY
                )
            )
            val writeOffId = accountDao.insertAccount(
                AccountEntity(
                    name = "Bad Debt / Write-Off",
                    type = AccountType.EXPENSE,
                    subType = AccountSubType.EXPENSE_CATEGORY
                )
            )
            val recoveryId = accountDao.insertAccount(
                AccountEntity(
                    name = "Bad Debt Recovery",
                    type = AccountType.INCOME,
                    subType = AccountSubType.INCOME_CATEGORY
                )
            )
            debtLoanDao.insertDebtLoan(
                com.fidluc.moneymanager.data.database.entity.DebtLoanEntity(
                    accountId = receivableId,
                    counterpartyName = "Rahul",
                    debtType = com.fidluc.moneymanager.data.database.model.DebtType.LENT_TO_OTHER,
                    principalAmount = 5000.0,
                    startDate = 1_700_000_001_000L
                )
            )

            val fyStart = 1_700_000_000_000L
            val fyEnd = 1_710_000_000_000L

            // Initial lending: Debit Receivable 5,000, Credit Bank 5,000 (pruned)
            ledgerDao.insertBalancedTransaction(
                JournalEntryEntity(timestamp = fyStart + 1_000L, description = "Lent Rahul"),
                listOf(
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = receivableId,
                        amount = 5000.0,
                        entryType = EntryType.DEBIT
                    ),
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = bankId,
                        amount = 5000.0,
                        entryType = EntryType.CREDIT
                    )
                )
            )
            // Normal expense (pruned)
            val normalExpenseId = ledgerDao.insertBalancedTransaction(
                JournalEntryEntity(timestamp = fyStart + 2_000L, description = "Lunch"),
                listOf(
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = foodId,
                        amount = 400.0,
                        entryType = EntryType.DEBIT
                    ),
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = bankId,
                        amount = 400.0,
                        entryType = EntryType.CREDIT
                    )
                )
            )
            // Tagged bad debt write-off 3,000 (retained)
            val writeOffJournalId = ledgerDao.insertBalancedTransaction(
                JournalEntryEntity(
                    timestamp = fyStart + 3_000L,
                    description = "Bad Debt Write-Off: Rahul"
                ),
                listOf(
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = writeOffId,
                        amount = 3000.0,
                        entryType = EntryType.DEBIT,
                        postingTag = com.fidluc.moneymanager.data.database.entity.LedgerPostingTags.BAD_DEBT_WRITE_OFF
                    ),
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = receivableId,
                        amount = 3000.0,
                        entryType = EntryType.CREDIT
                    )
                )
            )
            // Tagged partial bad debt recovery 1,200 (retained; matches PersonalDebtLedgerDelegate 4-leg pattern)
            val recoveryJournalId = ledgerDao.insertBalancedTransaction(
                JournalEntryEntity(
                    timestamp = fyStart + 4_000L,
                    description = "Bad Debt Recovery: Rahul"
                ),
                listOf(
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = receivableId,
                        amount = 1200.0,
                        entryType = EntryType.DEBIT
                    ),
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = recoveryId,
                        amount = 1200.0,
                        entryType = EntryType.CREDIT,
                        postingTag = com.fidluc.moneymanager.data.database.entity.LedgerPostingTags.BAD_DEBT_RECOVERY
                    ),
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = bankId,
                        amount = 1200.0,
                        entryType = EntryType.DEBIT
                    ),
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = receivableId,
                        amount = 1200.0,
                        entryType = EntryType.CREDIT
                    )
                )
            )

            val outBytes = ByteArrayOutputStream()
            val result = FiscalYearArchiveEngine.closeFiscalYearAndArchive(
                context = context,
                database = fileDb,
                fiscalYearLabel = "2024-25",
                fyStartMillis = fyStart,
                fyEndMillis = fyEnd,
                exportOutputStream = outBytes,
                password = null,
                pruneAfterExport = true
            )

            assertEquals(2, result.prunedJournalCount)
            assertEquals(2, result.preservedLinkedCount)
            org.junit.Assert.assertNull(ledgerDao.getJournalEntryById(normalExpenseId))
            assertNotNull(ledgerDao.getJournalEntryById(writeOffJournalId))
            assertNotNull(ledgerDao.getJournalEntryById(recoveryJournalId))

            // Unrecovered write-off must remain 3,000 - 1,200 = 1,800
            assertEquals(1800.0, debtLoanDao.getUnrecoveredBadDebtWriteOffSync(receivableId), 0.01)

            // Carry-forward balances must not double-count retained journals
            val bankBalAfter =
                fileDb.ledgerAnalyticsDao()
                    .observeAccountSignedBalanceBefore(bankId, Long.MAX_VALUE).first()
            val receivableBalAfter =
                fileDb.ledgerAnalyticsDao()
                    .observeAccountSignedBalanceBefore(receivableId, Long.MAX_VALUE).first()
            assertEquals(-4200.0, bankBalAfter, 0.01) // -5000 - 400 + 1200
            assertEquals(2000.0, receivableBalAfter, 0.01) // +5000 - 3000
        }

    @Test
    fun closeFyArchive_deletesOrphanedEnvelopeTransactionsForPrunedJournals() = runTest {
        val bankId = fileDb.accountDao().insertAccount(
            AccountEntity(name = "Bank", type = AccountType.ASSET, subType = AccountSubType.BANK)
        )
        val expId = fileDb.accountDao().insertAccount(
            AccountEntity(
                name = "Groceries",
                type = AccountType.EXPENSE,
                subType = AccountSubType.EXPENSE_CATEGORY
            )
        )
        val envId = fileDb.envelopeDao().insertEnvelope(
            com.fidluc.moneymanager.data.database.entity.EnvelopeEntity(
                name = "Food",
                targetMonthlyBudget = 5000.0
            )
        )
        val fyStart = 1_700_000_000_000L
        val fyEnd = fyStart + 10_000L

        val oldJournalId = fileDb.ledgerDao().insertBalancedTransaction(
            JournalEntryEntity(timestamp = fyStart - 500L, description = "Old year grocery"),
            listOf(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = expId,
                    amount = 100.0,
                    entryType = EntryType.DEBIT
                ),
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = bankId,
                    amount = 100.0,
                    entryType = EntryType.CREDIT
                )
            )
        )
        fileDb.ledgerDao().insertEnvelopeTransactions(
            listOf(
                com.fidluc.moneymanager.data.database.entity.EnvelopeTransactionEntity(
                    envelopeId = envId,
                    journalEntryId = oldJournalId,
                    amount = -100.0,
                    timestamp = fyStart - 500L,
                    notes = "Old grocery",
                    movementSource = com.fidluc.moneymanager.data.database.entity.EnvelopeTransactionEntity.SOURCE_EXPENSE_LINK
                )
            )
        )

        val inYearJournalId = fileDb.ledgerDao().insertBalancedTransaction(
            JournalEntryEntity(timestamp = fyStart + 500L, description = "In-year grocery"),
            listOf(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = expId,
                    amount = 200.0,
                    entryType = EntryType.DEBIT
                ),
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = bankId,
                    amount = 200.0,
                    entryType = EntryType.CREDIT
                )
            )
        )
        fileDb.ledgerDao().insertEnvelopeTransactions(
            listOf(
                com.fidluc.moneymanager.data.database.entity.EnvelopeTransactionEntity(
                    envelopeId = envId,
                    journalEntryId = inYearJournalId,
                    amount = -200.0,
                    timestamp = fyStart + 500L,
                    notes = "In-year grocery",
                    movementSource = com.fidluc.moneymanager.data.database.entity.EnvelopeTransactionEntity.SOURCE_EXPENSE_LINK
                )
            )
        )

        val outBytes = ByteArrayOutputStream()
        FiscalYearArchiveEngine.closeFiscalYearAndArchive(
            context = context,
            database = fileDb,
            fiscalYearLabel = "2024-25",
            fyStartMillis = fyStart,
            fyEndMillis = fyEnd,
            exportOutputStream = outBytes,
            password = null,
            pruneAfterExport = false
        )

        val archiveFile = File.createTempFile("fy_orphan_check_", ".db", context.cacheDir)
        try {
            archiveFile.writeBytes(outBytes.toByteArray())
            android.database.sqlite.SQLiteDatabase.openDatabase(
                archiveFile.absolutePath,
                null,
                android.database.sqlite.SQLiteDatabase.OPEN_READONLY
            ).use { sqlite ->
                val orphanCount = sqlite.rawQuery(
                    """
                    SELECT COUNT(*) FROM envelope_transactions
                    WHERE journal_entry_id IS NOT NULL
                      AND journal_entry_id NOT IN (SELECT id FROM journal_entries)
                    """.trimIndent(),
                    null
                ).use { c -> if (c.moveToFirst()) c.getInt(0) else -1 }
                assertEquals(
                    "Expected zero orphaned envelope_transactions in FY archive",
                    0,
                    orphanCount
                )

                val keptCount = sqlite.rawQuery(
                    "SELECT COUNT(*) FROM envelope_transactions WHERE journal_entry_id = ?",
                    arrayOf(inYearJournalId.toString())
                ).use { c -> if (c.moveToFirst()) c.getInt(0) else -1 }
                assertEquals("Expected in-year envelope_transaction to remain", 1, keptCount)
            }
        } finally {
            archiveFile.delete()
        }
    }

    @Test
    fun exportWithoutPrune_allowsSubsequentPrune_andBlocksSecondPrune() = runTest {
        val accountDao = fileDb.accountDao()
        val ledgerDao = fileDb.ledgerDao()
        val bankId = accountDao.insertAccount(
            AccountEntity(
                name = "HDFC",
                type = AccountType.ASSET,
                subType = AccountSubType.BANK
            )
        )
        val salaryId = accountDao.insertAccount(
            AccountEntity(
                name = "Salary",
                type = AccountType.INCOME,
                subType = AccountSubType.INCOME_CATEGORY
            )
        )
        val fyStart = 1_711_929_600_000L // 2024-04-01 UTC
        val fyEnd = 1_743_465_599_000L // 2025-03-31 UTC
        ledgerDao.insertBalancedTransaction(
            JournalEntryEntity(timestamp = fyStart + 10_000L, description = "FY Salary"),
            listOf(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = bankId,
                    amount = 5000.0,
                    entryType = EntryType.DEBIT
                ),
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = salaryId,
                    amount = 5000.0,
                    entryType = EntryType.CREDIT
                )
            )
        )

        // 1. Export without pruning -> isPruned must be false
        FiscalYearArchiveEngine.closeFiscalYearAndArchive(
            context = context,
            database = fileDb,
            fiscalYearLabel = "2024-25",
            fyStartMillis = fyStart,
            fyEndMillis = fyEnd,
            exportOutputStream = ByteArrayOutputStream(),
            password = null,
            pruneAfterExport = false
        )
        assertEquals(
            0,
            fileDb.accountFiscalSnapshotDao().getPrunedSnapshotCountForFiscalYear("2024-25")
        )

        // 2. Subsequent archive with pruning MUST succeed and mark isPruned = true
        FiscalYearArchiveEngine.closeFiscalYearAndArchive(
            context = context,
            database = fileDb,
            fiscalYearLabel = "2024-25",
            fyStartMillis = fyStart,
            fyEndMillis = fyEnd,
            exportOutputStream = ByteArrayOutputStream(),
            password = null,
            pruneAfterExport = true
        )
        assertTrue(
            fileDb.accountFiscalSnapshotDao().getPrunedSnapshotCountForFiscalYear("2024-25") > 0
        )

        // 3. Second prune attempt MUST be rejected
        var secondPruneRejected = false
        try {
            FiscalYearArchiveEngine.closeFiscalYearAndArchive(
                context = context,
                database = fileDb,
                fiscalYearLabel = "2024-25",
                fyStartMillis = fyStart,
                fyEndMillis = fyEnd,
                exportOutputStream = ByteArrayOutputStream(),
                password = null,
                pruneAfterExport = true
            )
        } catch (e: IllegalStateException) {
            secondPruneRejected =
                e.message?.contains("already been closed", ignoreCase = true) == true
        }
        assertTrue("Second prune attempt must be rejected", secondPruneRejected)
    }

    @Test
    fun closeFiscalYearAndArchive_exportOnlyOnPrunedFy_throwsAndPreservesIsPruned() =
        kotlinx.coroutines.runBlocking {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val accountDao = fileDb.accountDao()
            val ledgerDao = fileDb.ledgerDao()
            val snapshotDao = fileDb.accountFiscalSnapshotDao()
            val bankId = accountDao.insertAccount(
                AccountEntity(
                    name = "Archive ExportOnly Bank",
                    type = AccountType.ASSET,
                    subType = AccountSubType.BANK
                )
            )
            val salaryId = accountDao.insertAccount(
                AccountEntity(
                    name = "Archive ExportOnly Salary",
                    type = AccountType.INCOME,
                    subType = AccountSubType.INCOME_CATEGORY
                )
            )
            val fyStart = 1_711_929_600_000L // 2024-04-01 UTC
            val fyEnd = 1_743_465_599_000L // 2025-03-31 UTC
            ledgerDao.insertBalancedTransaction(
                JournalEntryEntity(timestamp = fyStart + 10_000L, description = "FY Salary"),
                listOf(
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = bankId,
                        amount = 5000.0,
                        entryType = EntryType.DEBIT
                    ),
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = salaryId,
                        amount = 5000.0,
                        entryType = EntryType.CREDIT
                    )
                )
            )

            // 1. Export without pruning twice succeeds (unpruned closed FY can be re-exported).
            repeat(2) {
                FiscalYearArchiveEngine.closeFiscalYearAndArchive(
                    context = context,
                    database = fileDb,
                    fiscalYearLabel = "2024-25",
                    fyStartMillis = fyStart,
                    fyEndMillis = fyEnd,
                    exportOutputStream = ByteArrayOutputStream(),
                    password = null,
                    pruneAfterExport = false
                )
            }
            assertEquals(0, snapshotDao.getPrunedSnapshotCountForFiscalYear("2024-25"))

            // 2. Prune the FY.
            FiscalYearArchiveEngine.closeFiscalYearAndArchive(
                context = context,
                database = fileDb,
                fiscalYearLabel = "2024-25",
                fyStartMillis = fyStart,
                fyEndMillis = fyEnd,
                exportOutputStream = ByteArrayOutputStream(),
                password = null,
                pruneAfterExport = true
            )
            val prunedSnapshotBefore = snapshotDao.getSnapshot(bankId, "2024-25")
            assertNotNull(prunedSnapshotBefore)
            assertTrue(prunedSnapshotBefore!!.isPruned)
            assertEquals(5000.0, prunedSnapshotBefore.closingBalance, 0.01)

            // 3. Export-only close on an already-pruned FY MUST be rejected without overwriting snapshots.
            var rejected = false
            try {
                FiscalYearArchiveEngine.closeFiscalYearAndArchive(
                    context = context,
                    database = fileDb,
                    fiscalYearLabel = "2024-25",
                    fyStartMillis = fyStart,
                    fyEndMillis = fyEnd,
                    exportOutputStream = ByteArrayOutputStream(),
                    password = null,
                    pruneAfterExport = false
                )
            } catch (e: IllegalStateException) {
                rejected = e.message?.contains("already been closed", ignoreCase = true) == true
            }
            assertTrue("Export-only close on pruned FY must be rejected", rejected)
            val prunedSnapshotAfter = snapshotDao.getSnapshot(bankId, "2024-25")
            assertNotNull(prunedSnapshotAfter)
            assertTrue(prunedSnapshotAfter!!.isPruned)
            assertEquals(5000.0, prunedSnapshotAfter.closingBalance, 0.01)
        }
}
