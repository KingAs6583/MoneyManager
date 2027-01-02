package com.fidluc.moneymanager.repository

import com.fidluc.moneymanager.core.data.portability.BankStatementParser
import com.fidluc.moneymanager.core.data.portability.ParsedStatementRow
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.JournalEntryEntity
import com.fidluc.moneymanager.data.database.entity.LedgerEntryEntity
import com.fidluc.moneymanager.data.database.entity.StagedDuplicateStatus
import com.fidluc.moneymanager.data.database.entity.StagedRowStatus
import com.fidluc.moneymanager.data.database.entity.StagedTriageBucket
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.EntryType
import com.fidluc.moneymanager.data.repository.StatementSandboxRepository
import com.fidluc.moneymanager.database.BaseDatabaseTest
import com.fidluc.moneymanager.feature.qalab.QaIntegrityAuditor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class StatementSandboxRepositoryTest : BaseDatabaseTest() {

    private lateinit var repository: StatementSandboxRepository
    private var bankId: Long = 0L
    private var diningCatId: Long = 0L
    private var loanAccountId: Long = 0L

    @Before
    override fun setUp() {
        super.setUp()
        repository = StatementSandboxRepository(
            database = db,
            ioDispatcher = Dispatchers.Unconfined
        )
        runBlocking {
            bankId = accountDao.insertAccount(
                AccountEntity(
                    name = "HDFC Bank",
                    type = AccountType.ASSET,
                    subType = AccountSubType.BANK
                )
            )
            diningCatId = accountDao.insertAccount(
                AccountEntity(
                    name = "Dining",
                    type = AccountType.EXPENSE,
                    subType = AccountSubType.EXPENSE_CATEGORY
                )
            )
            loanAccountId = accountDao.insertAccount(
                AccountEntity(
                    name = "Home Loan",
                    type = AccountType.LIABILITY,
                    subType = AccountSubType.LOAN
                )
            )
        }
    }

    private fun parsedRow(
        timestamp: Long = 1_700_000_000_000L,
        description: String = "SWIGGY ORDER 123",
        debit: Double = 450.0,
        credit: Double = 0.0,
        suggestedCatId: Long? = null,
        suggestedCatName: String = "",
        ref: String? = null
    ) = ParsedStatementRow(
        timestamp = timestamp,
        formattedDate = "2023-11-14",
        description = description,
        debitAmount = debit,
        creditAmount = credit,
        fingerprint = BankStatementParser.computeFingerprint(
            bankId,
            timestamp,
            if (debit > 0) debit else credit,
            description,
            ref
        ),
        suggestedCategoryId = suggestedCatId,
        suggestedCategoryName = suggestedCatName,
        extractedReference = ref
    )

    @Test
    fun stageStatementRows_detectsLedgerDuplicateAndMarksUncategorized() = runTest {
        val ts = 1_700_000_000_000L
        ledgerDao.insertBalancedTransaction(
            JournalEntryEntity(description = "SWIGGY ORDER 123", timestamp = ts),
            listOf(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = diningCatId,
                    amount = 450.0,
                    entryType = EntryType.DEBIT
                ),
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = bankId,
                    amount = 450.0,
                    entryType = EntryType.CREDIT
                )
            )
        )
        val candidates = repository.getExistingLedgerCandidates(bankId, ts - 1_000L, ts + 1_000L)
        assertEquals(1, candidates.size)

        val batchId = repository.stageStatementRows(
            targetAccountId = bankId,
            fileName = "hdfc.csv",
            rows = listOf(
                parsedRow(timestamp = ts, description = "SWIGGY ORDER 123", debit = 450.0),
                parsedRow(
                    timestamp = ts + 86_400_000L,
                    description = "AMAZON RETAIL",
                    debit = 1_200.0
                )
            ),
            existingCandidates = candidates
        )

        val staged = repository.observeStagedRows(batchId).first()
        assertEquals(2, staged.size)
        assertEquals(2, repository.getPendingCount())

        val dupRow = staged.first { it.description == "SWIGGY ORDER 123" }
        assertTrue(dupRow.duplicateStatus != StagedDuplicateStatus.NONE)
        assertFalse(dupRow.isSelectedForMove)
        assertEquals(StagedRowStatus.UNCATEGORIZED, dupRow.status)

        val newRow = staged.first { it.description == "AMAZON RETAIL" }
        assertEquals(StagedDuplicateStatus.NONE, newRow.duplicateStatus)
        assertTrue(newRow.isSelectedForMove)

        val deletedDups = repository.deleteDuplicatesInStagedBatch(batchId)
        assertEquals(1, deletedDups)
        assertEquals(1, repository.getPendingCount())
    }

    @Test
    fun overrideStagedCategoryAndUnclassify_learnMerchantRuleAndUpdateStatus() = runTest {
        val batchId = repository.stageStatementRows(
            targetAccountId = bankId,
            fileName = "oct.csv",
            rows = listOf(parsedRow(description = "UPI-STARBUCKS COFFEE", debit = 350.0)),
            existingCandidates = emptyList()
        )
        val row = repository.observeStagedRows(batchId).first().single()

        repository.overrideStagedCategory(
            stagedId = row.id,
            categoryId = diningCatId,
            categoryName = "Dining",
            description = row.description,
            isExpense = true,
            learnRule = true
        )

        val afterOverride = repository.observeStagedRows(batchId).first().single()
        assertEquals(StagedRowStatus.PENDING, afterOverride.status)
        assertEquals(diningCatId, afterOverride.suggestedCategoryId)
        assertEquals(1, repository.getMerchantRules().size)

        repository.unclassifyStagedRows(listOf(row.id))
        val afterUnclassify = repository.observeStagedRows(batchId).first().single()
        assertEquals(StagedRowStatus.UNCATEGORIZED, afterUnclassify.status)
        assertNull(afterUnclassify.suggestedCategoryId)
    }

    @Test
    fun customMerchantRule_saveAndDeleteWorkCorrectly() = runTest {
        repository.saveCustomMerchantRule(
            pattern = "uber",
            categoryId = diningCatId,
            isExpense = true
        )
        val rules = repository.observeMerchantRules().first()
        assertEquals(1, rules.size)
        val ruleId = rules.first().id

        repository.deleteMerchantRule(ruleId)
        assertTrue(repository.getMerchantRules().isEmpty())
    }

    @Test
    fun toggleSelectionMarkCapitalizeAndDiscard_updateStagedRows() = runTest {
        val ts = 1_700_000_000_000L
        val batchId = repository.stageStatementRows(
            targetAccountId = bankId,
            fileName = "assets.csv",
            rows = listOf(
                parsedRow(timestamp = ts, description = "APPLE STORE MACBOOK", debit = 120_000.0),
                parsedRow(timestamp = ts + 1_000L, description = "NOISE ROW", debit = 10.0)
            ),
            existingCandidates = emptyList()
        )
        val rows = repository.observeStagedRows(batchId).first()
        val macRow = rows.first { it.description.contains("APPLE") }
        val noiseRow = rows.first { it.description.contains("NOISE") }

        repository.toggleStagedRowSelection(macRow.id, false)
        assertFalse(
            repository.observeStagedRows(batchId).first()
                .first { it.id == macRow.id }.isSelectedForMove
        )

        repository.markRowAsCapitalizeAsset(macRow.id, "MacBook Pro", ts)
        val capRow = repository.observeStagedRows(batchId).first().first { it.id == macRow.id }
        assertTrue(capRow.suggestedCategoryName.contains("MacBook Pro"))

        repository.discardStagedRows(listOf(noiseRow.id))
        assertEquals(1, repository.getPendingCount())
    }

    @Test
    fun confirmBankChargesAndEmiStages_classifyAndMoveToSandboxGeneral() = runTest {
        val batchId = repository.stageStatementRows(
            targetAccountId = bankId,
            fileName = "triage.csv",
            rows = listOf(
                parsedRow(
                    timestamp = 1_700_000_000_000L,
                    description = "SMS ALERT CHARGES",
                    debit = 25.0
                ),
                parsedRow(
                    timestamp = 1_700_086_400_000L,
                    description = "HDFC HOME LOAN EMI",
                    debit = 25_000.0
                )
            ),
            existingCandidates = emptyList()
        )
        val rows = repository.observeStagedRows(batchId).first()
        val chargeRow = rows.first { it.description.contains("SMS") }
        val emiRow = rows.first { it.description.contains("EMI") }

        val (chargeCatId, chargeCatName) = repository.confirmBankChargesStage(
            stagedIds = listOf(chargeRow.id),
            targetAccountName = "HDFC Bank",
            customCategoryId = null,
            customCategoryName = "",
            saveRule = true,
            keywordPatterns = listOf("SMS ALERT")
        )
        assertTrue(chargeCatId > 0L)
        assertTrue(chargeCatName.isNotBlank())

        repository.confirmEmiStage(
            stagedIds = listOf(emiRow.id),
            loanAccountId = loanAccountId,
            loanAccountName = "Home Loan",
            splitLoanPrincipal = false,
            saveRule = false
        )

        val updated = repository.observeStagedRows(batchId).first()
        assertTrue(updated.all { it.triageBucket == StagedTriageBucket.SANDBOX_GENERAL })
        assertTrue(updated.all { it.status == StagedRowStatus.PENDING })
        assertNotNull(updated.first { it.id == emiRow.id }.suggestedCategoryName)
    }

    @Test
    fun bulkMoveStagedToLedger_commitsBalancedTransactionsAndMaintainsParity() = runTest {
        val ts = 1_700_000_000_000L
        val batchId = repository.stageStatementRows(
            targetAccountId = bankId,
            fileName = "commit.csv",
            rows = listOf(
                parsedRow(
                    timestamp = ts,
                    description = "ZOMATO ORDER",
                    debit = 600.0,
                    suggestedCatId = diningCatId,
                    suggestedCatName = "Dining"
                ),
                parsedRow(
                    timestamp = ts + 10_000L,
                    description = "UNCAT COFFEE",
                    debit = 150.0
                )
            ),
            existingCandidates = emptyList()
        )

        val matchingIds = repository.getPendingIdsMatchingKeyword(
            batchId = batchId,
            accountIdFilter = bankId,
            keyword = "coffee",
            isDebit = true
        )
        assertEquals(1, matchingIds.size)

        val movedOnlyCategorized = repository.bulkMoveStagedToLedger(
            batchId = batchId,
            targetAccountId = bankId,
            onlyCategorized = true
        )
        assertEquals(1, movedOnlyCategorized)
        assertEquals(1, repository.getPendingCount())

        val audit = QaIntegrityAuditor.runLedgerParityAudit(db)
        assertTrue("Ledger parity failed: ${audit.summary}", audit.passed)

        val cleared = repository.resetSandbox(batchId)
        assertEquals(1, cleared)
        assertEquals(0, repository.getPendingCount())
    }

    @Test
    fun bulkMoveStagedToLedger_skipsRowWithMissingAccountWindowGracefully() = runTest {
        val ts = 1_700_000_000_000L
        val batchId = repository.stageStatementRows(
            targetAccountId = bankId,
            fileName = "detached_account.csv",
            rows = listOf(
                parsedRow(
                    timestamp = ts,
                    description = "VALID ROW",
                    debit = 250.0,
                    suggestedCatId = diningCatId,
                    suggestedCatName = "Dining"
                ),
                parsedRow(
                    timestamp = ts + 5_000L,
                    description = "DETACHED ACCOUNT ROW",
                    debit = 100.0,
                    suggestedCatId = diningCatId,
                    suggestedCatName = "Dining"
                )
            ),
            existingCandidates = emptyList()
        )
        val rows = repository.observeStagedRows(batchId).first()
        val detachedRow = rows.first { it.description == "DETACHED ACCOUNT ROW" }

        val sdb = db.openHelper.writableDatabase
        sdb.execSQL("PRAGMA foreign_keys = OFF")
        try {
            sdb.execSQL(
                "UPDATE staged_transactions SET target_account_id = 999999 WHERE id = ?",
                arrayOf<Any>(detachedRow.id)
            )
        } finally {
            sdb.execSQL("PRAGMA foreign_keys = ON")
        }

        var skippedMissingCount = 0
        val moved = repository.bulkMoveStagedToLedger(
            batchId = batchId,
            targetAccountId = bankId,
            onlyCategorized = true,
            onSkippedMissingAccount = { skippedMissingCount = it }
        )
        assertEquals(1, moved)
        assertEquals(1, skippedMissingCount)
        val remaining = repository.observeStagedRows(batchId).first()
        assertEquals(listOf(detachedRow.id), remaining.map { it.id })

        val audit = QaIntegrityAuditor.runLedgerParityAudit(db)
        assertTrue("Ledger parity failed: ${audit.summary}", audit.passed)
    }

    @Test
    fun bulkMoveStagedToLedger_allowsOppositeDirectionAndDistinctDescriptionWithSameTitle() =
        runTest {
            val ts = 1_700_000_000_000L
            val desc = "AMAZON ORDER 123"
            val existingJournal = JournalEntryEntity(timestamp = ts, description = desc)
            ledgerDao.insertBalancedTransaction(
                existingJournal,
                listOf(
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = diningCatId,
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
            // Same timestamp/amount/description, opposite direction (CREDIT/refund vs existing DEBIT/expense)
            val batchId = repository.stageStatementRows(
                targetAccountId = bankId,
                fileName = "refund_and_title.csv",
                rows = listOf(
                    parsedRow(timestamp = ts, description = desc, debit = 0.0, credit = 500.0),
                    parsedRow(
                        timestamp = ts,
                        description = "UNRELATED RAW NARRATION",
                        debit = 500.0,
                        credit = 0.0
                    )
                ),
                existingCandidates = emptyList()
            )
            val rows = repository.observeStagedRows(batchId).first()
            val refundRow = rows.first { it.creditAmount > 0.0 }
            val otherRow = rows.first { it.debitAmount > 0.0 }
            repository.overrideStagedCategory(
                stagedId = refundRow.id,
                categoryId = diningCatId,
                categoryName = "Dining",
                description = refundRow.description,
                isExpense = false,
                learnRule = false
            )
            repository.overrideStagedCategory(
                stagedId = otherRow.id,
                categoryId = diningCatId,
                categoryName = "Dining",
                description = otherRow.description,
                isExpense = true,
                learnRule = false
            )
            // Force same custom_title as existing journal description to prove title-only collision does not reject
            db.openHelper.writableDatabase.execSQL(
                "UPDATE staged_transactions SET custom_title = ? WHERE id = ?",
                arrayOf<Any>(desc, otherRow.id)
            )

            val moved = repository.bulkMoveStagedToLedger(
                batchId = batchId,
                targetAccountId = bankId,
                onlyCategorized = true
            )
            assertEquals(
                "Opposite-direction row and distinct raw-description row sharing custom_title must both commit",
                2,
                moved
            )
            val remaining = repository.observeStagedRows(batchId).first()
            assertTrue(remaining.isEmpty())
        }

    @Test
    fun recheckDuplicates_sameDayFuzzySandboxMatch_keepsLowestIdOnly() = runTest {
        val ts = 1_700_000_000_000L
        // Two same-day, same-amount rows with different fingerprints but >= 0.65 description similarity
        val batchId = repository.stageStatementRows(
            targetAccountId = bankId,
            fileName = "fuzzy_dup_batch.csv",
            rows = listOf(
                parsedRow(
                    timestamp = ts,
                    description = "SWIGGY INSTAMART ORDER BANGALORE",
                    debit = 799.0
                ),
                parsedRow(
                    timestamp = ts,
                    description = "SWIGGY INSTAMART ORDER BANGALORE IN",
                    debit = 799.0
                )
            ),
            existingCandidates = emptyList()
        )
        repository.recheckPendingDuplicates(batchId)
        val rows = repository.observeStagedRows(batchId).first().sortedBy { it.id }
        assertEquals(2, rows.size)
        assertEquals(
            "Lowest-ID row of fuzzy sandbox duplicate pair must stay NONE",
            StagedDuplicateStatus.NONE,
            rows[0].duplicateStatus
        )
        assertTrue(rows[0].isSelectedForMove)
        assertEquals(
            "Higher-ID row of fuzzy sandbox duplicate pair must be EXACT_DUPLICATE",
            StagedDuplicateStatus.EXACT_DUPLICATE,
            rows[1].duplicateStatus
        )
        assertFalse(rows[1].isSelectedForMove)
    }

    @Test
    fun bulkMoveStagedToLedger_zeroAmountRow_marksHandledAndReportsSkippedCount() = runTest {
        val ts = 1_700_000_000_000L
        val batchId = repository.stageStatementRows(
            targetAccountId = bankId,
            fileName = "zero_amount.csv",
            rows = listOf(
                parsedRow(
                    timestamp = ts,
                    description = "VALID ROW",
                    debit = 150.0,
                    suggestedCatId = diningCatId,
                    suggestedCatName = "Dining"
                ),
                parsedRow(
                    timestamp = ts + 1_000L,
                    description = "ZERO AMOUNT ROW",
                    debit = 0.0,
                    credit = 0.0,
                    suggestedCatId = diningCatId,
                    suggestedCatName = "Dining"
                )
            ),
            existingCandidates = emptyList()
        )
        var skippedZeroCount = 0
        val moved = repository.bulkMoveStagedToLedger(
            batchId = batchId,
            targetAccountId = bankId,
            onlyCategorized = true,
            onSkippedZeroAmount = { skippedZeroCount = it }
        )
        assertEquals(1, moved)
        assertEquals(1, skippedZeroCount)
        val remaining = repository.observeStagedRows(batchId).first()
        assertTrue("Zero-amount row must be marked handled, not left pending", remaining.isEmpty())
    }

    @Test
    fun bulkMoveStagedToLedger_crossPageDuplicateInCategoryOnlyMode_blocksSecondPageRow() =
        runTest {
            val baseTs = 1_700_000_000_000L
            val dupRow = parsedRow(
                timestamp = baseTs,
                description = "DUPLICATE COFFEE SHOP",
                debit = 250.0,
                suggestedCatId = diningCatId,
                suggestedCatName = "Dining"
            )
            val rows = buildList(205) {
                add(dupRow)
                for (i in 1..203) {
                    add(
                        parsedRow(
                            timestamp = baseTs + i * 1_000L,
                            description = "UNIQUE MERCHANT $i",
                            debit = 100.0 + i,
                            suggestedCatId = diningCatId,
                            suggestedCatName = "Dining"
                        )
                    )
                }
                // Identical reference-free row on page 2 (index 204 >= 200)
                add(dupRow)
            }
            val batchId = repository.stageStatementRows(
                targetAccountId = bankId,
                fileName = "cross_page_dup.csv",
                rows = rows,
                existingCandidates = emptyList()
            )
            val moved = repository.bulkMoveStagedToLedger(
                batchId = batchId,
                targetAccountId = bankId,
                onlyCategorized = true,
                titleMode = StatementSandboxRepository.LedgerTitleMode.CATEGORY_ONLY,
                useRawDescriptions = false
            )
            assertEquals("Row 204 on page 2 must be blocked as cross-page duplicate", 204, moved)
            val remaining = repository.observeStagedRows(batchId).first()
            assertTrue(remaining.isEmpty())
        }

    @Test
    fun createInlineAccountWithDomainRecord_loanWithInterestRate_storesInterestRate() = runTest {
        val loanAccountId = repository.createInlineAccountWithDomainRecord(
            name = "Test Villa Loan",
            type = AccountType.LIABILITY,
            subType = AccountSubType.LOAN,
            initialBalance = 500_000.0,
            annualInterestRate = 9.5
        )
        val debtLoan = db.debtLoanDao().getDebtLoanByAccountId(loanAccountId)
        assertNotNull(debtLoan)
        assertEquals(9.5, debtLoan!!.interestRate, 0.001)
    }
}
