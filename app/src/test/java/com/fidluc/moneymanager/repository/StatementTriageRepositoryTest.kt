package com.fidluc.moneymanager.repository

import com.fidluc.moneymanager.core.data.portability.ParsedStatementRow
import com.fidluc.moneymanager.data.database.DefaultDataSeeder
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.DebtLoanEntity
import com.fidluc.moneymanager.data.database.entity.JournalEntryEntity
import com.fidluc.moneymanager.data.database.entity.LedgerEntryEntity
import com.fidluc.moneymanager.data.database.entity.StagedDuplicateStatus
import com.fidluc.moneymanager.data.database.entity.StagedTriageBucket
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.DebtStatus
import com.fidluc.moneymanager.data.database.model.DebtType
import com.fidluc.moneymanager.data.database.model.EntryType
import com.fidluc.moneymanager.data.database.model.InterestCalculationType
import com.fidluc.moneymanager.data.database.model.SourceType
import com.fidluc.moneymanager.data.repository.StatementSandboxRepository
import com.fidluc.moneymanager.data.repository.SystemCategoryProvisioner
import com.fidluc.moneymanager.database.BaseDatabaseTest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class StatementTriageRepositoryTest : BaseDatabaseTest() {

    private lateinit var sandboxRepository: StatementSandboxRepository

    @Before
    override fun setUp() {
        super.setUp()
        DefaultDataSeeder.injectProductionDefaults(
            db.openHelper.writableDatabase,
            currencyCode = "INR"
        )
        sandboxRepository = StatementSandboxRepository(
            database = db,
            ioDispatcher = Dispatchers.Unconfined
        )
    }

    @Test
    fun stageAndConfirmTriageBuckets_provisionsHierarchyAndSplitsLoanEmi() = runTest {
        val bankId = accountDao.insertAccount(
            AccountEntity(
                name = "HDFC Bank",
                type = AccountType.ASSET,
                subType = AccountSubType.BANK
            )
        )
        val loanAccId = accountDao.insertAccount(
            AccountEntity(
                name = "Car Loan",
                type = AccountType.LIABILITY,
                subType = AccountSubType.LOAN
            )
        )
        val equityOpeningId = 1L
        ledgerDao.insertBalancedTransaction(
            JournalEntryEntity(
                timestamp = 1700000000000L,
                description = "Car Loan Opening",
                sourceType = SourceType.MANUAL
            ),
            listOf(
                LedgerEntryEntity(
                    journalId = 0L,
                    accountId = equityOpeningId,
                    amount = 500_000.0,
                    entryType = EntryType.DEBIT
                ),
                LedgerEntryEntity(
                    journalId = 0L,
                    accountId = loanAccId,
                    amount = 500_000.0,
                    entryType = EntryType.CREDIT
                )
            )
        )
        db.debtLoanDao().insertDebtLoan(
            DebtLoanEntity(
                accountId = loanAccId,
                counterpartyName = "HDFC Auto Loan",
                debtType = DebtType.FORMAL_LOAN,
                principalAmount = 500_000.0,
                interestRate = 12.0,
                interestType = InterestCalculationType.REDUCING,
                tenureMonths = 36,
                emiAmount = 16607.0,
                startDate = 1700000000000L,
                status = DebtStatus.ACTIVE
            )
        )

        val rows = listOf(
            ParsedStatementRow(
                1710000000000L,
                "10 Mar 2026",
                "SMS ALERT CHARGE Q1",
                23.60,
                0.0,
                fingerprint = "fp-sms"
            ),
            ParsedStatementRow(
                1710086400000L,
                "11 Mar 2026",
                "NACH HDFC AUTO LOAN EMI",
                16607.0,
                0.0,
                fingerprint = "fp-emi"
            ),
            ParsedStatementRow(
                1710172800000L,
                "12 Mar 2026",
                "BESCOM ELECTRICITY BILL",
                1450.0,
                0.0,
                fingerprint = "fp-elec"
            ),
            ParsedStatementRow(
                1710259200000L,
                "13 Mar 2026",
                "ACH DIV INFOSYS LTD",
                0.0,
                1200.0,
                fingerprint = "fp-div"
            ),
            ParsedStatementRow(
                1710345600000L,
                "14 Mar 2026",
                "UPI/FRIEND AMIT/5512",
                500.0,
                0.0,
                fingerprint = "fp-p2p"
            )
        )

        val batchId = sandboxRepository.stageStatementRows(
            targetAccountId = bankId,
            fileName = "march.csv",
            rows = rows,
            existingCandidates = emptyList()
        )
        val staged = db.stagedImportDao().getPendingByBatch(batchId)
        assertEquals(5, staged.size)
        assertEquals(
            StagedTriageBucket.BANK_CHARGES,
            staged.first { it.fingerprint == "fp-sms" }.triageBucket
        )
        assertEquals(
            StagedTriageBucket.EMI_LOAN,
            staged.first { it.fingerprint == "fp-emi" }.triageBucket
        )
        assertEquals(
            StagedTriageBucket.UTILITIES,
            staged.first { it.fingerprint == "fp-elec" }.triageBucket
        )
        assertEquals(
            StagedTriageBucket.INCOME,
            staged.first { it.fingerprint == "fp-div" }.triageBucket
        )
        assertEquals(
            StagedTriageBucket.SANDBOX_GENERAL,
            staged.first { it.fingerprint == "fp-p2p" }.triageBucket
        )

        val smsRow = staged.first { it.fingerprint == "fp-sms" }
        val (chargeId, chargeName) = sandboxRepository.confirmBankChargesStage(
            stagedIds = listOf(smsRow.id),
            targetAccountName = "HDFC Bank",
            customCategoryId = null,
            customCategoryName = "",
            saveRule = true,
            keywordPatterns = listOf("sms alert charge")
        )
        assertEquals("HDFC Bank Charges", chargeName)
        val chargeAcc = accountDao.getAccountById(chargeId)!!
        assertNotNull(chargeAcc.parentId)
        assertEquals(
            SystemCategoryProvisioner.PARENT_BANK_CARD_CHARGES,
            accountDao.getAccountById(chargeAcc.parentId!!)!!.name
        )

        val emiRow = staged.first { it.fingerprint == "fp-emi" }
        sandboxRepository.confirmEmiStage(
            stagedIds = listOf(emiRow.id),
            loanAccountId = loanAccId,
            loanAccountName = "Car Loan",
            splitLoanPrincipal = true,
            saveRule = true,
            keywordPatterns = listOf("hdfc auto loan")
        )

        val elecRow = staged.first { it.fingerprint == "fp-elec" }
        sandboxRepository.confirmProvisionedGroups(
            selections = listOf(
                StatementSandboxRepository.CategoryProvisionSelection(
                    stagedIds = listOf(elecRow.id),
                    parentName = SystemCategoryProvisioner.PARENT_HOUSING_UTILITIES,
                    subCategoryName = "Electricity",
                    isExpense = true,
                    keywordPatterns = listOf("bescom")
                )
            ),
            saveRule = true
        )
        val elecAcc = accountDao.getAccountByName("Electricity")!!
        assertEquals(5L, elecAcc.parentId)

        val divRow = staged.first { it.fingerprint == "fp-div" }
        sandboxRepository.confirmProvisionedGroups(
            selections = listOf(
                StatementSandboxRepository.CategoryProvisionSelection(
                    stagedIds = listOf(divRow.id),
                    parentName = SystemCategoryProvisioner.PARENT_PASSIVE_INCOME,
                    subCategoryName = "Dividend Income",
                    isExpense = false
                )
            ),
            saveRule = false
        )

        // Move categorized only: 4 classified commit, P2P stays safely in Sandbox
        val moved = sandboxRepository.bulkMoveStagedToLedger(
            batchId = batchId,
            targetAccountId = bankId,
            onlyCategorized = true
        )
        assertEquals(4, moved)

        // Verify the P2P row stayed safely in Sandbox
        val remaining = db.stagedImportDao().getPendingByBatch(batchId)
        assertEquals(1, remaining.size)
        assertEquals("fp-p2p", remaining.first().fingerprint)

        // Verify EMI produced a 3-leg split entry (Principal + Interest + Bank)
        val bankTxs =
            ledgerDao.getTransactionsForAccountInRange(bankId, 1700000000000L, 1720000000000L)
        val emiTx = bankTxs.first {
            it.journal.description.contains("Car Loan") || it.legs.any { leg -> leg.accountId == loanAccId }
        }
        assertEquals(3, emiTx.legs.size)
        val principalLeg = emiTx.legs.first { it.accountId == loanAccId }
        val interestLeg =
            emiTx.legs.first { it.accountId == 12L } // Loan Interest & Finance Charges
        assertEquals(5000.0, interestLeg.amount, 0.01) // 500,000 * 12% / 12
        assertEquals(11607.0, principalLeg.amount, 0.01)
    }

    @Test
    fun saveCustomRuleForDematAccount_reappliesAndRecheckDuplicatesFlagsAcrossBatches() = runTest {
        val bankId = accountDao.insertAccount(
            AccountEntity(
                name = "SBI Bank",
                type = AccountType.ASSET,
                subType = AccountSubType.BANK
            )
        )
        val dematId = accountDao.insertAccount(
            AccountEntity(
                name = "Zerodha Demat",
                type = AccountType.ASSET,
                subType = AccountSubType.BROKERAGE
            )
        )

        val rowsBatch1 = listOf(
            ParsedStatementRow(
                1715000000000L,
                "06 May 2026",
                "UPI/ZERODHA BROKING/991",
                5000.0,
                0.0,
                fingerprint = "fp-b1"
            )
        )
        val batch1 = sandboxRepository.stageStatementRows(bankId, "b1.csv", rowsBatch1, emptyList())

        sandboxRepository.saveCustomMerchantRule("zerodha", dematId, isExpense = true)
        val matched = sandboxRepository.rerunAutoMatch(
            batchId = batch1,
            expenseCategories = emptyList(),
            incomeCategories = emptyList(),
            allTransferAccounts = listOf(
                AccountEntity(
                    id = dematId,
                    name = "Zerodha Demat",
                    type = AccountType.ASSET,
                    subType = AccountSubType.BROKERAGE
                )
            ),
            overrideWithLearnedRules = true
        )
        assertEquals(1, matched)
        val staged1 = db.stagedImportDao().getPendingByBatch(batch1).first()
        assertEquals(dematId, staged1.suggestedCategoryId)
        assertTrue(staged1.suggestedCategoryName.contains("Zerodha Demat"))

        // Second overlapping batch on exact same calendar day & amount with matching merchant tokens
        val rowsBatch2 = listOf(
            ParsedStatementRow(
                1715003600000L,
                "06 May 2026",
                "UPI/ZERODHA BROKING/882",
                5000.0,
                0.0,
                fingerprint = "fp-b2"
            )
        )
        val batch2 = sandboxRepository.stageStatementRows(bankId, "b2.csv", rowsBatch2, emptyList())
        val staged2 = db.stagedImportDao().getPendingByBatch(batch2).first()
        assertEquals(StagedDuplicateStatus.POSSIBLE_DUPLICATE, staged2.duplicateStatus)

        val dupsAfterRecheck = sandboxRepository.recheckPendingDuplicates(batch2)
        assertEquals(1, dupsAfterRecheck)
    }

    @Test
    fun multiAccountSandbox_summariesPaginatedQueriesAndTitleNotesCommit() = runTest {
        val bankId = accountDao.insertAccount(
            AccountEntity(
                name = "HDFC Bank",
                type = AccountType.ASSET,
                subType = AccountSubType.BANK
            )
        )
        val cardId = accountDao.insertAccount(
            AccountEntity(
                name = "SBI Card",
                type = AccountType.LIABILITY,
                subType = AccountSubType.CREDIT_CARD
            )
        )
        val diningCatId = accountDao.getAccountById(4L)!!.id // Seeded 'Food & Dining'

        val bankRows = listOf(
            ParsedStatementRow(
                timestamp = 1720000000000L,
                formattedDate = "03 Jul 2026",
                description = "UPI/SWIGGY/9988/ORDER123",
                debitAmount = 420.0,
                creditAmount = 0.0,
                fingerprint = "fp-hdfc-1",
                suggestedCategoryId = diningCatId,
                suggestedCategoryName = "Food & Dining"
            ),
            ParsedStatementRow(
                timestamp = 1720086400000L,
                formattedDate = "04 Jul 2026",
                description = "UPI/AMIT/NOISYBANKNOTE",
                debitAmount = 700.0,
                creditAmount = 0.0,
                fingerprint = "fp-hdfc-2",
                suggestedCategoryId = null,
                suggestedCategoryName = "Uncategorized"
            )
        )
        val cardRows = listOf(
            ParsedStatementRow(
                timestamp = 1720172800000L,
                formattedDate = "05 Jul 2026",
                description = "CRED CASHBACK REWARD",
                debitAmount = 0.0,
                creditAmount = 180.0,
                fingerprint = "fp-sbi-1",
                suggestedCategoryId = null,
                suggestedCategoryName = "Uncategorized"
            ),
            ParsedStatementRow(
                timestamp = 1720259200000L,
                formattedDate = "06 Jul 2026",
                description = "DINNER BISTRO POS",
                debitAmount = 1200.0,
                creditAmount = 0.0,
                fingerprint = "fp-sbi-2",
                suggestedCategoryId = diningCatId,
                suggestedCategoryName = "Food & Dining"
            )
        )

        sandboxRepository.stageStatementRows(
            bankId,
            "hdfc.csv",
            bankRows,
            emptyList(),
            isCreditCard = false
        )
        sandboxRepository.stageStatementRows(
            cardId,
            "sbi.csv",
            cardRows,
            emptyList(),
            isCreditCard = true
        )

        // Verify Cashback on Credit Card entered INCOME bucket
        val cardPending = db.stagedImportDao().getPendingByAccount(cardId)
        val cbRow = cardPending.first { it.fingerprint == "fp-sbi-1" }
        assertEquals(StagedTriageBucket.INCOME, cbRow.triageBucket)

        // Confirm Account-level SQL GROUP BY summaries
        val summaries = sandboxRepository.observeSandboxAccountSummaries(null).first()
        assertEquals(2, summaries.size)
        val hdfcSum = summaries.first { it.accountId == bankId }
        val sbiSum = summaries.first { it.accountId == cardId }
        assertEquals(2, hdfcSum.totalCount)
        assertEquals(1, hdfcSum.readyCount)
        assertEquals(1, hdfcSum.uncategorizedCount)
        assertEquals(420.0, hdfcSum.readyOutflow, 0.01)
        assertEquals(2, sbiSum.totalCount)
        assertEquals(1, sbiSum.readyCount)
        assertEquals(1200.0, sbiSum.readyOutflow, 0.01)

        // Verify Ready category breakdown SQL query & unclassify reset
        val breakdown = sandboxRepository.observeReadyCategoryBreakdown(null, null).first()
        assertEquals(1, breakdown.size)
        assertEquals(diningCatId, breakdown.first().categoryId)
        assertEquals(2, breakdown.first().rowCount)

        // Verify SQL LIMIT + Ready tab + Account filter
        val readyAll = sandboxRepository.observePagedSandboxRows(
            null,
            null,
            tabMode = 0,
            filterMode = 0,
            searchQuery = "",
            limit = 10
        ).first()
        assertEquals(2, readyAll.size)
        val readyPagedLimit1 = sandboxRepository.observePagedSandboxRows(
            null,
            null,
            tabMode = 0,
            filterMode = 0,
            searchQuery = "",
            limit = 1
        ).first()
        assertEquals(1, readyPagedLimit1.size)
        val readyCardOnly = sandboxRepository.observePagedSandboxRows(
            null,
            cardId,
            tabMode = 0,
            filterMode = 0,
            searchQuery = "",
            limit = 10
        ).first()
        assertEquals(1, readyCardOnly.size)
        assertEquals("SBI Card", readyCardOnly.first().accountName)

        // Set custom title & suppress noisy notes on Uncategorized Amit row
        val amitRow =
            db.stagedImportDao().getPendingByAccount(bankId).first { it.fingerprint == "fp-hdfc-2" }
        sandboxRepository.overrideBatchClassification(
            stagedIds = listOf(amitRow.id),
            categoryId = null,
            categoryName = "Uncategorized",
            customTitle = "Amit Dinner Split",
            updateCustomTitle = true,
            includeRawInNotes = false,
            updateIncludeRaw = true
        )

        // Multi-account atomic Ready commit using MERCHANT_AND_CATEGORY + raw bank narration separated from notes
        val movedReady = sandboxRepository.bulkMoveStagedToLedger(
            batchId = null,
            targetAccountId = bankId,
            onlyCategorized = true,
            accountIdFilter = null,
            titleMode = StatementSandboxRepository.LedgerTitleMode.MERCHANT_AND_CATEGORY,
            includeRawInNotesForClassified = true
        )
        assertEquals(2, movedReady)

        // Verify HDFC Bank got clean "Merchant · Category" title, STATEMENT_IMPORT source, bankNarration, and empty leg.notes
        val hdfcLedger =
            ledgerDao.getTransactionsForAccountInRange(bankId, 1719000000000L, 1721000000000L)
        assertEquals(1, hdfcLedger.size)
        val hdfcTx = hdfcLedger.first()
        assertEquals("Swiggy · Food & Dining", hdfcTx.journal.description)
        assertEquals(
            com.fidluc.moneymanager.data.database.model.SourceType.STATEMENT_IMPORT,
            hdfcTx.journal.sourceType
        )
        assertEquals("UPI/SWIGGY/9988/ORDER123", hdfcTx.journal.bankNarration)
        assertTrue(hdfcTx.legs.all { it.notes.isEmpty() })

        // Verify SBI Card got its own row under SBI Card ledger
        val sbiLedger =
            ledgerDao.getTransactionsForAccountInRange(cardId, 1719000000000L, 1721000000000L)
        assertEquals(1, sbiLedger.size)
        assertTrue(sbiLedger.first().journal.description.endsWith("Food & Dining"))

        // Verify bank_narration is NOT indexed in transactions_fts
        val ftsRawHits = ledgerDao.searchTransactions("ORDER123").first()
        assertTrue(ftsRawHits.isEmpty())

        // Move Remaining Uncategorized for HDFC only: Amit row keeps Custom Title & null bankNarration (opt-out)
        val movedUncat = sandboxRepository.bulkMoveStagedToLedger(
            batchId = null,
            targetAccountId = bankId,
            onlyCategorized = false,
            accountIdFilter = bankId,
            includeRawInNotesForUncategorized = true
        )
        assertEquals(1, movedUncat)
        val hdfcLedgerAfter =
            ledgerDao.getTransactionsForAccountInRange(bankId, 1719000000000L, 1721000000000L)
        val amitTx = hdfcLedgerAfter.first { it.journal.description == "Amit Dinner Split" }
        assertEquals(null, amitTx.journal.bankNarration)
        assertTrue(amitTx.legs.all { it.notes.isEmpty() })
    }

    @Test
    fun bulkMoveStagedToLedger_creditRepaymentSettlesLentReceivable_andPreservesDefaulted() =
        runTest {
            val bankId = accountDao.insertAccount(
                AccountEntity(
                    name = "HDFC Bank",
                    type = AccountType.ASSET,
                    subType = AccountSubType.BANK
                )
            )
            val debtLoanRepository = com.fidluc.moneymanager.data.repository.DebtLoanRepository(
                debtLoanDao = db.debtLoanDao(),
                accountDao = accountDao,
                ledgerDao = ledgerDao,
                database = db
            )
            val lentId = debtLoanRepository.createLoanWithLedgerEntry(
                counterpartyName = "Rohan",
                debtType = com.fidluc.moneymanager.data.database.model.DebtType.LENT_TO_OTHER,
                amount = 2_000.0,
                bankAccountId = bankId
            )
            val lentLoan = debtLoanRepository.getDebtLoanById(lentId)!!
            val defaultedId = debtLoanRepository.createLoanWithLedgerEntry(
                counterpartyName = "Vikram",
                debtType = com.fidluc.moneymanager.data.database.model.DebtType.LENT_TO_OTHER,
                amount = 1_500.0,
                bankAccountId = bankId
            )
            val defaultedLoan = debtLoanRepository.getDebtLoanById(defaultedId)!!
            db.debtLoanDao().updateDebtStatus(
                defaultedId,
                com.fidluc.moneymanager.data.database.model.DebtStatus.DEFAULTED
            )

            val rows = listOf(
                ParsedStatementRow(
                    timestamp = 1722000000000L,
                    formattedDate = "26 Jul 2026",
                    description = "UPI/ROHAN/REPAY",
                    debitAmount = 0.0,
                    creditAmount = 2_000.0,
                    fingerprint = "fp-credit-rohan",
                    suggestedCategoryId = lentLoan.accountId,
                    suggestedCategoryName = "Lent: Rohan"
                ),
                ParsedStatementRow(
                    timestamp = 1722003600000L,
                    formattedDate = "26 Jul 2026",
                    description = "UPI/VIKRAM/REPAY",
                    debitAmount = 0.0,
                    creditAmount = 1_500.0,
                    fingerprint = "fp-credit-vikram",
                    suggestedCategoryId = defaultedLoan.accountId,
                    suggestedCategoryName = "Lent: Vikram"
                )
            )
            val batchId =
                sandboxRepository.stageStatementRows(bankId, "repay.csv", rows, emptyList())
            val moved = sandboxRepository.bulkMoveStagedToLedger(
                batchId = batchId,
                targetAccountId = bankId,
                onlyCategorized = true
            )
            assertEquals(2, moved)
            assertEquals(
                com.fidluc.moneymanager.data.database.model.DebtStatus.SETTLED,
                debtLoanRepository.getDebtLoanById(lentId)?.status
            )
            assertEquals(
                com.fidluc.moneymanager.data.database.model.DebtStatus.DEFAULTED,
                debtLoanRepository.getDebtLoanById(defaultedId)?.status
            )
        }

    @Test
    fun auditFixes_historyStripsCategory_unclassifyClearsSource_searchRef_forceCheckDup_reusedRef_attachMetadata() =
        runTest {
            val bankId = accountDao.insertAccount(
                AccountEntity(
                    name = "Audit Bank",
                    type = AccountType.ASSET,
                    subType = AccountSubType.BANK
                )
            )
            val foodId = accountDao.insertAccount(
                AccountEntity(
                    name = "Audit Food",
                    type = AccountType.EXPENSE,
                    subType = AccountSubType.EXPENSE_CATEGORY
                )
            )
            val miscId = accountDao.insertAccount(
                AccountEntity(
                    name = "Audit Shopping",
                    type = AccountType.EXPENSE,
                    subType = AccountSubType.EXPENSE_CATEGORY
                )
            )

            // 1. History loader strips trailing " · Category" when bankNarration is null
            ledgerDao.insertBalancedTransaction(
                JournalEntryEntity(
                    timestamp = 1720000000000L,
                    description = "Corner Bakery · Audit Food",
                    sourceType = com.fidluc.moneymanager.data.database.model.SourceType.STATEMENT_IMPORT,
                    bankNarration = null
                ),
                listOf(
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = foodId,
                        amount = 250.0,
                        entryType = EntryType.DEBIT
                    ),
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = bankId,
                        amount = 250.0,
                        entryType = EntryType.CREDIT
                    )
                )
            )
            val historyMap = sandboxRepository.loadLedgerHistoryMap()
            assertEquals(foodId, historyMap["corner bakery" to true])

            // 2. Manual ledger entry (no ref) for attachMetadata test & reused-ref commit test
            val manualId = ledgerDao.insertBalancedTransaction(
                JournalEntryEntity(
                    timestamp = 1720100000000L,
                    description = "Team Lunch",
                    referenceNo = "",
                    sourceType = com.fidluc.moneymanager.data.database.model.SourceType.MANUAL
                ),
                listOf(
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = foodId,
                        amount = 600.0,
                        entryType = EntryType.DEBIT,
                        notes = "My note"
                    ),
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = bankId,
                        amount = 600.0,
                        entryType = EntryType.CREDIT
                    )
                )
            )
            ledgerDao.insertBalancedTransaction(
                JournalEntryEntity(
                    timestamp = 1720100000000L,
                    description = "Vendor A",
                    referenceNo = "REF-SHARED999",
                    sourceType = com.fidluc.moneymanager.data.database.model.SourceType.STATEMENT_IMPORT
                ),
                listOf(
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = miscId,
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

            // 3. Stage batch with rule-matched row, ref-searchable row, reused-ref-diff-amount row, and manual-dup row
            val existing = sandboxRepository.getExistingLedgerCandidates(
                bankId,
                1719900000000L,
                1720300000000L
            )
            val batchId = sandboxRepository.stageStatementRows(
                targetAccountId = bankId,
                fileName = "audit.csv",
                rows = listOf(
                    ParsedStatementRow(
                        timestamp = 1720200000000L,
                        formattedDate = "05 Jul 2024",
                        description = "UPI-CAFE-111",
                        rawDescription = "RAW_UNIQUE_TOKEN_ABC",
                        extractedReference = "UTR777666555",
                        debitAmount = 180.0,
                        creditAmount = 0.0,
                        fingerprint = "fp-audit-1",
                        suggestedCategoryId = foodId,
                        suggestedCategoryName = "Food & Dining",
                        matchSource = com.fidluc.moneymanager.data.database.model.StatementMatchSource.HISTORY
                    ),
                    ParsedStatementRow(
                        timestamp = 1720100000000L,
                        formattedDate = "04 Jul 2024",
                        description = "Vendor B",
                        rawDescription = "VENDOR B REUSED REF",
                        extractedReference = "SHARED999",
                        debitAmount = 222.0,
                        creditAmount = 0.0,
                        fingerprint = "fp-audit-2",
                        suggestedCategoryId = miscId,
                        suggestedCategoryName = "Shopping"
                    ),
                    ParsedStatementRow(
                        timestamp = 1720100000000L,
                        formattedDate = "04 Jul 2024",
                        description = "UPI/CORNER CAFE/9911223344",
                        rawDescription = "UPI/CORNER CAFE/9911223344",
                        extractedReference = "9911223344",
                        paymentRail = "UPI",
                        debitAmount = 600.0,
                        creditAmount = 0.0,
                        fingerprint = "fp-audit-3",
                        suggestedCategoryId = foodId,
                        suggestedCategoryName = "Food & Dining"
                    )
                ),
                existingCandidates = existing
            )

            // Search matches extracted_reference and raw_description
            val refHits = sandboxRepository.observePagedSandboxRows(
                batchId,
                bankId,
                null,
                0,
                0,
                "utr777666",
                20
            ).first()
            assertEquals(1, refHits.size)
            val rawHits = sandboxRepository.observePagedSandboxRows(
                batchId,
                bankId,
                null,
                0,
                0,
                "raw_unique_token",
                20
            ).first()
            assertEquals(1, rawHits.size)

            // Unclassify clears stale match_source to NONE
            val cafeRow = db.stagedImportDao().getPendingByBatch(batchId)
                .first { it.fingerprint == "fp-audit-1" }
            assertEquals(
                com.fidluc.moneymanager.data.database.model.StatementMatchSource.HISTORY,
                cafeRow.matchSource
            )
            sandboxRepository.unclassifyStagedRows(listOf(cafeRow.id))
            val cafeAfter = db.stagedImportDao().getStagedById(cafeRow.id)!!
            assertEquals(
                com.fidluc.moneymanager.data.database.model.StatementMatchSource.NONE,
                cafeAfter.matchSource
            )

            // Manual batch override without saveRule clears match_source to NONE
            sandboxRepository.overrideBatchClassification(
                stagedIds = listOf(cafeRow.id),
                categoryId = miscId,
                categoryName = "Shopping",
                saveRule = false
            )
            assertEquals(
                com.fidluc.moneymanager.data.database.model.StatementMatchSource.NONE,
                db.stagedImportDao().getStagedById(cafeRow.id)!!.matchSource
            )

            // Attach metadata from matched manual-dup row to existing manual entry
            val dupRow = db.stagedImportDao().getPendingByBatch(batchId)
                .first { it.fingerprint == "fp-audit-3" }
            assertEquals(manualId, dupRow.matchedJournalId)
            val attached = sandboxRepository.attachMetadataToMatchedLedgerRow(dupRow.id)
            assertTrue(attached)
            val enrichedManual = ledgerDao.getJournalWithLegsById(manualId)!!
            assertEquals("Team Lunch", enrichedManual.journal.description)
            assertEquals("REF-9911223344", enrichedManual.journal.referenceNo)
            assertEquals("UPI", enrichedManual.journal.paymentRail)
            assertEquals("UPI/CORNER CAFE/9911223344", enrichedManual.journal.bankNarration)
            assertEquals("My note", enrichedManual.legs.first { it.accountId == foodId }.notes)
            assertEquals(
                com.fidluc.moneymanager.data.database.entity.StagedRowStatus.DISCARDED,
                db.stagedImportDao().getStagedById(dupRow.id)!!.status
            )

            // Reused ref with DIFFERENT amount (222 vs 100) MUST still commit
            val moved = sandboxRepository.bulkMoveStagedToLedger(
                batchId = batchId,
                targetAccountId = bankId,
                onlyCategorized = true
            )
            assertEquals(2, moved)
            val allBankTx =
                ledgerDao.getTransactionsForAccountInRange(bankId, 1719900000000L, 1720300000000L)
            assertTrue(allBankTx.any { it.journal.referenceNo == "REF-SHARED999" && it.legs.any { l -> l.amount == 222.0 } })

            // Force-checked same-day EXACT_DUPLICATE (different ref/fp) MUST be respected on commit
            val forceBatchId = sandboxRepository.stageStatementRows(
                targetAccountId = bankId,
                fileName = "force.csv",
                rows = listOf(
                    ParsedStatementRow(
                        timestamp = 1720100000000L,
                        formattedDate = "04 Jul 2024",
                        description = "Second Coffee",
                        rawDescription = "SECOND COFFEE",
                        extractedReference = null,
                        debitAmount = 600.0,
                        creditAmount = 0.0,
                        fingerprint = "fp-force-dup",
                        suggestedCategoryId = foodId,
                        suggestedCategoryName = "Audit Food"
                    )
                ),
                existingCandidates = sandboxRepository.getExistingLedgerCandidates(
                    bankId,
                    1720000000000L,
                    1720200000000L
                )
            )
            val forceRow = db.stagedImportDao().getPendingByBatch(forceBatchId).first()
            assertEquals(
                com.fidluc.moneymanager.data.database.entity.StagedDuplicateStatus.EXACT_DUPLICATE,
                forceRow.duplicateStatus
            )
            sandboxRepository.toggleStagedRowSelection(forceRow.id, true)
            val forceMoved = sandboxRepository.bulkMoveStagedToLedger(
                batchId = forceBatchId,
                targetAccountId = bankId,
                onlyCategorized = true
            )
            assertEquals(1, forceMoved)
        }

    @Test
    fun pr14Fixes_attachMetadataAndRuleEditPreserveEnvelopes_selfTransferRejected_andRefNormalized() =
        runTest {
            val bankId = accountDao.insertAccount(
                AccountEntity(
                    name = "Primary Bank",
                    type = AccountType.ASSET,
                    subType = AccountSubType.BANK
                )
            )
            val savingsId = accountDao.insertAccount(
                AccountEntity(
                    name = "Savings Bank",
                    type = AccountType.ASSET,
                    subType = AccountSubType.BANK
                )
            )
            val foodId = accountDao.insertAccount(
                AccountEntity(
                    name = "Dining",
                    type = AccountType.EXPENSE,
                    subType = AccountSubType.EXPENSE_CATEGORY
                )
            )
            val travelId = accountDao.insertAccount(
                AccountEntity(
                    name = "Travel",
                    type = AccountType.EXPENSE,
                    subType = AccountSubType.EXPENSE_CATEGORY
                )
            )
            val envId = db.envelopeDao().insertEnvelope(
                com.fidluc.moneymanager.data.database.entity.EnvelopeEntity(name = "Living Budget")
            )

            val manualId = ledgerDao.insertBalancedTransaction(
                JournalEntryEntity(
                    timestamp = 1720100000000L,
                    description = "Manual Lunch",
                    sourceType = SourceType.MANUAL
                ),
                listOf(
                    LedgerEntryEntity(
                        journalId = 0L,
                        accountId = foodId,
                        amount = 450.0,
                        entryType = EntryType.DEBIT,
                        notes = "Keep note"
                    ),
                    LedgerEntryEntity(
                        journalId = 0L,
                        accountId = bankId,
                        amount = 450.0,
                        entryType = EntryType.CREDIT
                    )
                ),
                listOf(
                    com.fidluc.moneymanager.data.database.entity.EnvelopeTransactionEntity(
                        envelopeId = envId,
                        amount = -450.0,
                        timestamp = 1720100000000L,
                        notes = "Envelope allocation"
                    )
                )
            )

            val formattedRefId = ledgerDao.insertBalancedTransaction(
                JournalEntryEntity(
                    timestamp = 1720050000000L,
                    description = "Existing Ref Tx",
                    referenceNo = "REF- 123456",
                    sourceType = SourceType.STATEMENT_IMPORT
                ),
                listOf(
                    LedgerEntryEntity(
                        journalId = 0L,
                        accountId = foodId,
                        amount = 300.0,
                        entryType = EntryType.DEBIT
                    ),
                    LedgerEntryEntity(
                        journalId = 0L,
                        accountId = bankId,
                        amount = 300.0,
                        entryType = EntryType.CREDIT
                    )
                )
            )
            assertTrue(formattedRefId > 0L)

            val batchId = sandboxRepository.stageStatementRows(
                targetAccountId = bankId,
                fileName = "pr14.csv",
                rows = listOf(
                    ParsedStatementRow(
                        timestamp = 1720100000000L,
                        formattedDate = "04 Jul 2024",
                        description = "Lunch Place",
                        rawDescription = "UPI/LUNCH PLACE/5566778899",
                        extractedReference = "5566778899",
                        paymentRail = "UPI",
                        debitAmount = 450.0,
                        creditAmount = 0.0,
                        fingerprint = "fp-pr14-attach",
                        suggestedCategoryId = foodId,
                        suggestedCategoryName = "Dining"
                    ),
                    ParsedStatementRow(
                        timestamp = 1720250000000L,
                        formattedDate = "06 Jul 2024",
                        description = "Formatted Ref Dup",
                        rawDescription = "UPI/LUNCH PLACE/123456",
                        extractedReference = "123456",
                        debitAmount = 300.0,
                        creditAmount = 0.0,
                        fingerprint = "fp-pr14-refdup",
                        suggestedCategoryId = foodId,
                        suggestedCategoryName = "Dining"
                    )
                ),
                existingCandidates = sandboxRepository.getExistingLedgerCandidates(
                    bankId,
                    1720000000000L,
                    1720300000000L
                )
            )

            // 1. allowRawNarration = false attaches ref/rail, omits bankNarration, preserves envelope
            val attachRow = db.stagedImportDao().getPendingByBatch(batchId)
                .first { it.fingerprint == "fp-pr14-attach" }
            assertEquals(manualId, attachRow.matchedJournalId)
            assertTrue(
                sandboxRepository.attachMetadataToMatchedLedgerRow(
                    stagedId = attachRow.id,
                    allowRawNarration = false
                )
            )
            val afterAttach = ledgerDao.getJournalWithLegsById(manualId)!!
            assertEquals("REF-5566778899", afterAttach.journal.referenceNo)
            assertEquals("UPI", afterAttach.journal.paymentRail)
            assertEquals(null, afterAttach.journal.bankNarration)
            assertEquals(1, ledgerDao.getEnvelopeTransactionsByJournalId(manualId).size)

            // 2. updateImportedTransactionAndRule rejects self-transfer and preserves envelopes
            var rejectedSelfTransfer = false
            try {
                sandboxRepository.updateImportedTransactionAndRule(
                    journalId = manualId,
                    newTitle = "Invalid Self Transfer",
                    newCategoryId = bankId,
                    isExpense = true,
                    saveRule = false,
                    rulePattern = ""
                )
            } catch (_: IllegalArgumentException) {
                rejectedSelfTransfer = true
            }
            assertTrue(rejectedSelfTransfer)

            sandboxRepository.updateImportedTransactionAndRule(
                journalId = manualId,
                newTitle = "Updated Lunch",
                newCategoryId = travelId,
                isExpense = true,
                saveRule = false,
                rulePattern = ""
            )
            assertEquals(1, ledgerDao.getEnvelopeTransactionsByJournalId(manualId).size)
            assertEquals(
                "Updated Lunch",
                ledgerDao.getJournalWithLegsById(manualId)!!.journal.description
            )

            // 3. Commit-time dedup normalizes "REF- 123456" vs "123456" with same signed amount
            val dupRow = db.stagedImportDao().getPendingByBatch(batchId)
                .first { it.fingerprint == "fp-pr14-refdup" }
            sandboxRepository.toggleStagedRowSelection(dupRow.id, false)
            val moved = sandboxRepository.bulkMoveStagedToLedger(
                batchId = batchId,
                targetAccountId = bankId,
                onlyCategorized = true
            )
            assertEquals(0, moved)
            assertTrue(savingsId > 0L)
        }
}
