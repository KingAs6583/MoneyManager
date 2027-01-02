package com.fidluc.moneymanager.repository

import com.fidluc.moneymanager.core.data.portability.BankStatementParser
import com.fidluc.moneymanager.core.data.portability.ExistingLedgerCandidate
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

    @Test
    fun updateImportedTransactionAndRule_inflowTransfer_replacesExplicitCreditLegWithoutFlippingBank() =
        runTest {
            val unionId = db.accountDao().insertAccount(
                AccountEntity(
                    name = "Union Bank",
                    type = AccountType.ASSET,
                    subType = AccountSubType.BANK
                )
            )
            val iciciId = db.accountDao().insertAccount(
                AccountEntity(
                    name = "ICICI Bank",
                    type = AccountType.ASSET,
                    subType = AccountSubType.BANK
                )
            )
            val kotakId = db.accountDao().insertAccount(
                AccountEntity(
                    name = "Kotak Bank",
                    type = AccountType.ASSET,
                    subType = AccountSubType.BANK
                )
            )
            val journalId = db.ledgerDao().insertBalancedTransaction(
                journal = com.fidluc.moneymanager.data.database.entity.JournalEntryEntity(
                    timestamp = 1_772_389_800_000L,
                    description = "Transfer: ICICI Bank",
                    sourceType = com.fidluc.moneymanager.data.database.model.SourceType.STATEMENT_IMPORT
                ),
                legs = listOf(
                    com.fidluc.moneymanager.data.database.entity.LedgerEntryEntity(
                        journalId = 0,
                        accountId = unionId,
                        amount = 5987.0,
                        entryType = com.fidluc.moneymanager.data.database.model.EntryType.DEBIT
                    ),
                    com.fidluc.moneymanager.data.database.entity.LedgerEntryEntity(
                        journalId = 0,
                        accountId = iciciId,
                        amount = 5987.0,
                        entryType = com.fidluc.moneymanager.data.database.model.EntryType.CREDIT
                    )
                )
            )

            // Even if caller passes isExpense = true, explicit replacedAccountId = iciciId keeps Union DEBIT untouched.
            repository.updateImportedTransactionAndRule(
                journalId = journalId,
                newTitle = "Transfer: Kotak Bank",
                newCategoryId = kotakId,
                isExpense = true,
                saveRule = false,
                rulePattern = "",
                replacedAccountId = iciciId
            )

            val updated = db.ledgerDao().getJournalWithLegsById(journalId)!!
            val debitLeg =
                updated.legs.first { it.entryType == com.fidluc.moneymanager.data.database.model.EntryType.DEBIT }
            val creditLeg =
                updated.legs.first { it.entryType == com.fidluc.moneymanager.data.database.model.EntryType.CREDIT }
            assertEquals(unionId, debitLeg.accountId)
            assertEquals(kotakId, creditLeg.accountId)
            assertEquals(5987.0, debitLeg.amount, 0.001)
            assertEquals(5987.0, creditLeg.amount, 0.001)
        }

    @Test
    fun updateImportedTransactionAndRule_selfTransferAgainstRetainedLeg_throws() = runTest {
        val unionId = db.accountDao().insertAccount(
            AccountEntity(
                name = "Union Bank",
                type = AccountType.ASSET,
                subType = AccountSubType.BANK
            )
        )
        val iciciId = db.accountDao().insertAccount(
            AccountEntity(
                name = "ICICI Bank",
                type = AccountType.ASSET,
                subType = AccountSubType.BANK
            )
        )
        val journalId = db.ledgerDao().insertBalancedTransaction(
            journal = com.fidluc.moneymanager.data.database.entity.JournalEntryEntity(
                timestamp = 1_772_389_800_000L,
                description = "Transfer: ICICI Bank",
                sourceType = com.fidluc.moneymanager.data.database.model.SourceType.STATEMENT_IMPORT
            ),
            legs = listOf(
                com.fidluc.moneymanager.data.database.entity.LedgerEntryEntity(
                    journalId = 0,
                    accountId = unionId,
                    amount = 1000.0,
                    entryType = com.fidluc.moneymanager.data.database.model.EntryType.DEBIT
                ),
                com.fidluc.moneymanager.data.database.entity.LedgerEntryEntity(
                    journalId = 0,
                    accountId = iciciId,
                    amount = 1000.0,
                    entryType = com.fidluc.moneymanager.data.database.model.EntryType.CREDIT
                )
            )
        )

        val failed = runCatching {
            repository.updateImportedTransactionAndRule(
                journalId = journalId,
                newTitle = "Transfer: Union Bank",
                newCategoryId = unionId,
                isExpense = false,
                saveRule = false,
                rulePattern = "",
                replacedAccountId = iciciId
            )
        }.isFailure
        assertTrue(failed)
    }

    @Test
    fun stageStatementRows_reimportAllDuplicates_reusesExistingBatchWithoutCreatingGhostRow() =
        runTest {
            val row1 = ParsedStatementRow(
                timestamp = 1_772_389_800_000L,
                formattedDate = "2026-03-02",
                description = "UPI/COFFEE",
                rawDescription = "UPI/COFFEE/REF1",
                debitAmount = 200.0,
                creditAmount = 0.0,
                balance = 1000.0,
                fingerprint = "fp-batch-1",
                extractedReference = "REF1"
            )
            val firstBatchId = repository.stageStatementRows(
                targetAccountId = bankId,
                fileName = "icici.pdf",
                rows = listOf(row1),
                existingCandidates = emptyList(),
                sourceFormat = "PDF"
            )
            val secondBatchId = repository.stageStatementRows(
                targetAccountId = bankId,
                fileName = "icici.pdf",
                rows = listOf(row1),
                existingCandidates = emptyList(),
                sourceFormat = "PDF"
            )

            assertEquals(firstBatchId, secondBatchId)
            assertEquals(1, db.importBatchDao().observeAllBatches().first().size)
            assertEquals(1, db.stagedImportDao().getPendingByBatch(firstBatchId).size)
        }

    @Test
    fun stageStatementRows_reimportWithNewRowsAndUnusedBatch_reusesUnusedBatchAndUpdatesRowCount() =
        runTest {
            val row1 = ParsedStatementRow(
                timestamp = 1_772_389_800_000L,
                formattedDate = "2026-03-02",
                description = "UPI/COFFEE",
                rawDescription = "UPI/COFFEE/REF1",
                debitAmount = 200.0,
                creditAmount = 0.0,
                balance = 1000.0,
                fingerprint = "fp-unused-1",
                extractedReference = "REF1"
            )
            val row2 = ParsedStatementRow(
                timestamp = 1_772_476_200_000L,
                formattedDate = "2026-03-03",
                description = "UPI/LUNCH",
                rawDescription = "UPI/LUNCH/REF2",
                debitAmount = 350.0,
                creditAmount = 0.0,
                balance = 650.0,
                fingerprint = "fp-unused-2",
                extractedReference = "REF2"
            )
            val firstBatchId = repository.stageStatementRows(
                targetAccountId = bankId,
                fileName = "icici.pdf",
                rows = listOf(row1),
                existingCandidates = emptyList(),
                sourceFormat = "PDF"
            )
            val secondBatchId = repository.stageStatementRows(
                targetAccountId = bankId,
                fileName = "icici.pdf",
                rows = listOf(row1, row2),
                existingCandidates = emptyList(),
                sourceFormat = "PDF"
            )

            assertEquals(firstBatchId, secondBatchId)
            val batches = db.importBatchDao().observeAllBatches().first()
            assertEquals(1, batches.size)
            assertEquals(2, batches.first().rowCount)
            assertEquals(2, db.stagedImportDao().getPendingByBatch(firstBatchId).size)
        }

    @Test
    fun stageStatementRows_reimportWithNewRowsAfterCommit_createsNewBatch() = runTest {
        val row1 = ParsedStatementRow(
            timestamp = 1_772_389_800_000L,
            formattedDate = "2026-03-02",
            description = "UPI/COFFEE",
            rawDescription = "UPI/COFFEE/REF1",
            debitAmount = 200.0,
            creditAmount = 0.0,
            balance = 1000.0,
            fingerprint = "fp-commit-1",
            extractedReference = "REF1"
        )
        val firstBatchId = repository.stageStatementRows(
            targetAccountId = bankId,
            fileName = "icici.pdf",
            rows = listOf(row1),
            existingCandidates = emptyList(),
            sourceFormat = "PDF"
        )
        // Simulate that the first batch already has a committed journal entry linked to it
        db.ledgerDao().insertBalancedTransaction(
            journal = JournalEntryEntity(
                timestamp = 1_772_389_800_000L,
                description = "UPI/COFFEE",
                importBatchId = firstBatchId,
                sourceType = com.fidluc.moneymanager.data.database.model.SourceType.STATEMENT_IMPORT
            ),
            legs = listOf(
                LedgerEntryEntity(
                    journalId = 0L,
                    accountId = diningCatId,
                    amount = 200.0,
                    entryType = EntryType.DEBIT
                ),
                LedgerEntryEntity(
                    journalId = 0L,
                    accountId = bankId,
                    amount = 200.0,
                    entryType = EntryType.CREDIT
                )
            )
        )

        val row2 = ParsedStatementRow(
            timestamp = 1_772_476_200_000L,
            formattedDate = "2026-03-03",
            description = "UPI/DINNER",
            rawDescription = "UPI/DINNER/REF2",
            debitAmount = 500.0,
            creditAmount = 0.0,
            balance = 500.0,
            fingerprint = "fp-commit-2",
            extractedReference = "REF2"
        )
        val secondBatchId = repository.stageStatementRows(
            targetAccountId = bankId,
            fileName = "icici.pdf",
            rows = listOf(row2),
            existingCandidates = emptyList(),
            sourceFormat = "PDF"
        )

        assertTrue(secondBatchId != firstBatchId)
        assertEquals(2, db.importBatchDao().observeAllBatches().first().size)
    }

    @Test
    fun updateMerchantRule_updatesInPlaceAndMergesConflictingPattern() = runTest {
        val travelCatId = db.accountDao().insertAccount(
            AccountEntity(
                name = "Travel",
                type = AccountType.EXPENSE,
                subType = AccountSubType.EXPENSE_CATEGORY
            )
        )
        repository.saveCustomMerchantRule("swiggy", diningCatId, isExpense = true)
        repository.saveCustomMerchantRule("zomato", diningCatId, isExpense = true)
        val initialRules = db.stagedImportDao().getAllMerchantRules()
        val swiggyRule = initialRules.first { it.normalizedPattern == "swiggy" }
        val zomatoRule = initialRules.first { it.normalizedPattern == "zomato" }
        assertEquals(2, initialRules.size)

        // Update swiggy rule in-place to match "  Zomato  " and travelCatId -> merges with zomatoRule
        val updated = repository.updateMerchantRule(
            ruleId = swiggyRule.id,
            pattern = "  Zomato  ",
            categoryId = travelCatId,
            isExpense = true
        )
        assertTrue(updated)

        val afterRules = db.stagedImportDao().getAllMerchantRules()
        assertEquals(1, afterRules.size)
        val merged = afterRules.single()
        assertEquals(swiggyRule.id, merged.id)
        assertEquals("zomato", merged.normalizedPattern)
        assertEquals(travelCatId, merged.categoryId)
        assertEquals(swiggyRule.hitCount + zomatoRule.hitCount, merged.hitCount)
    }

    @Test
    fun commitImportedTransactions_withSelectedStagedIds_commitsOnlySelectedRows() = runTest {
        val baseTs = 1_772_389_800_000L
        val row1 = parsedRow(
            timestamp = baseTs,
            description = "UPI/COFFEE/1",
            debit = 150.0,
            suggestedCatId = diningCatId,
            suggestedCatName = "Dining"
        )
        val row2 = parsedRow(
            timestamp = baseTs + 86_400_000L,
            description = "UPI/LUNCH/2",
            debit = 450.0,
            suggestedCatId = diningCatId,
            suggestedCatName = "Dining"
        )
        val row3 = parsedRow(
            timestamp = baseTs + 172_800_000L,
            description = "UPI/DINNER/3",
            debit = 750.0,
            suggestedCatId = diningCatId,
            suggestedCatName = "Dining"
        )
        val batchId = repository.stageStatementRows(
            targetAccountId = bankId,
            fileName = "selected_commit.csv",
            rows = listOf(row1, row2, row3),
            existingCandidates = emptyList()
        )
        val staged = repository.observeStagedRows(batchId).first()
        assertEquals(3, staged.size)
        val selectedId = staged.first { it.description == "UPI/LUNCH/2" }.id

        val moved = repository.bulkMoveStagedToLedger(
            batchId = batchId,
            targetAccountId = bankId,
            onlyCategorized = true,
            selectedStagedIds = setOf(selectedId)
        )
        assertEquals(1, moved)

        val remaining = repository.observeStagedRows(batchId).first()
        assertEquals(2, remaining.size)
        assertTrue(remaining.none { it.id == selectedId })
    }

    @Test
    fun bulkMoveStagedToLedger_reportsSkippedFilteredOutCountForSelectedRowsOutsideFilter() =
        runTest {
            val baseTs = 1_772_389_800_000L
            val inRangeRow = parsedRow(
                timestamp = baseTs,
                description = "UPI/IN_RANGE/1",
                debit = 200.0,
                suggestedCatId = diningCatId,
                suggestedCatName = "Dining"
            )
            val outOfRangeRow = parsedRow(
                timestamp = baseTs + 5 * 86_400_000L,
                description = "UPI/OUT_RANGE/2",
                debit = 300.0,
                suggestedCatId = diningCatId,
                suggestedCatName = "Dining"
            )
            val batchId = repository.stageStatementRows(
                targetAccountId = bankId,
                fileName = "filtered_selection.csv",
                rows = listOf(inRangeRow, outOfRangeRow),
                existingCandidates = emptyList()
            )
            val staged = repository.observeStagedRows(batchId).first()
            assertEquals(2, staged.size)
            val selectedIds = staged.map { it.id }.toSet()

            var skippedFilteredOut = 0
            val moved = repository.bulkMoveStagedToLedger(
                batchId = batchId,
                targetAccountId = bankId,
                onlyCategorized = true,
                startTimestamp = baseTs,
                endTimestamp = baseTs + 86_400_000L,
                selectedStagedIds = selectedIds,
                onSkippedFilteredOut = { skippedFilteredOut = it }
            )
            assertEquals(1, moved)
            assertEquals(1, skippedFilteredOut)

            // When all explicitly selected rows are outside the active filter, still invokes callback
            val remainingId = repository.observeStagedRows(batchId).first().single().id
            var allSkippedCount = 0
            val movedNone = repository.bulkMoveStagedToLedger(
                batchId = batchId,
                targetAccountId = bankId,
                onlyCategorized = true,
                startTimestamp = baseTs,
                endTimestamp = baseTs + 86_400_000L,
                selectedStagedIds = setOf(remainingId),
                onSkippedFilteredOut = { allSkippedCount = it }
            )
            assertEquals(0, movedNone)
            assertEquals(1, allSkippedCount)
        }

    @Test
    fun stageStatementRows_sameFileAndSourceForDifferentAccount_createsSeparatePendingBatch() =
        runTest {
            val secondBankId = accountDao.insertAccount(
                AccountEntity(
                    name = "ICICI Bank",
                    type = AccountType.ASSET,
                    subType = AccountSubType.BANK
                )
            )
            val baseTs = 1_772_389_800_000L
            val hdfcRow = ParsedStatementRow(
                timestamp = baseTs,
                formattedDate = "2026-03-02",
                description = "UPI/HDFC/COFFEE",
                rawDescription = "UPI/HDFC/COFFEE",
                debitAmount = 150.0,
                creditAmount = 0.0,
                fingerprint = "fp-hdfc-generic-1"
            )
            val iciciRow = ParsedStatementRow(
                timestamp = baseTs,
                formattedDate = "2026-03-02",
                description = "UPI/ICICI/LUNCH",
                rawDescription = "UPI/ICICI/LUNCH",
                debitAmount = 350.0,
                creditAmount = 0.0,
                fingerprint = "fp-icici-generic-1"
            )

            val firstBatchId = repository.stageStatementRows(
                targetAccountId = bankId,
                fileName = "statement.csv",
                rows = listOf(hdfcRow),
                existingCandidates = emptyList(),
                sourceFormat = "CSV"
            )
            val secondBatchId = repository.stageStatementRows(
                targetAccountId = secondBankId,
                fileName = "statement.csv",
                rows = listOf(iciciRow),
                existingCandidates = emptyList(),
                sourceFormat = "CSV"
            )

            assertTrue(firstBatchId != secondBatchId)
            assertEquals(1, repository.observeStagedRows(firstBatchId).first().size)
            assertEquals(1, repository.observeStagedRows(secondBatchId).first().size)
            assertEquals(
                bankId,
                repository.observeStagedRows(firstBatchId).first().single().targetAccountId
            )
            assertEquals(
                secondBankId,
                repository.observeStagedRows(secondBatchId).first().single().targetAccountId
            )
        }

    @Test
    fun stageStatementRows_sameFileAndSourceForSameAccount_reusesPendingBatchAndSkipsExistingFingerprints() =
        runTest {
            val baseTs = 1_772_389_800_000L
            val row1 = ParsedStatementRow(
                timestamp = baseTs,
                formattedDate = "2026-03-02",
                description = "UPI/SWIGGY/1",
                debitAmount = 220.0,
                creditAmount = 0.0,
                fingerprint = "fp-same-acc-1"
            )
            val row2 = ParsedStatementRow(
                timestamp = baseTs + 86_400_000L,
                formattedDate = "2026-03-03",
                description = "UPI/ZOMATO/2",
                debitAmount = 310.0,
                creditAmount = 0.0,
                fingerprint = "fp-same-acc-2"
            )

            val batch1 = repository.stageStatementRows(
                targetAccountId = bankId,
                fileName = "statement.csv",
                rows = listOf(row1),
                existingCandidates = emptyList(),
                sourceFormat = "CSV"
            )
            val batch2 = repository.stageStatementRows(
                targetAccountId = bankId,
                fileName = "statement.csv",
                rows = listOf(row1, row2),
                existingCandidates = emptyList(),
                sourceFormat = "CSV"
            )

            assertEquals(batch1, batch2)
            val staged = repository.observeStagedRows(batch1).first()
            assertEquals(2, staged.size)
            assertEquals(
                setOf("fp-same-acc-1", "fp-same-acc-2"),
                staged.map { it.fingerprint }.toSet()
            )
        }

    @Test
    fun stageStatementRows_reimportOnlyFuzzyDuplicatesAfterCommit_stagesForManualReview() =
        runTest {
            val baseTs = 1_772_389_800_000L
            val initialRow = ParsedStatementRow(
                timestamp = baseTs,
                formattedDate = "2026-03-02",
                description = "NEFT ACME PAYROLL",
                debitAmount = 500.0,
                creditAmount = 0.0,
                fingerprint = "fp-committed-fuzzy-1"
            )
            val committedBatchId = repository.stageStatementRows(
                targetAccountId = bankId,
                fileName = "hdfc_march.csv",
                rows = listOf(initialRow),
                existingCandidates = emptyList(),
                sourceFormat = "CSV"
            )
            val jId = db.ledgerDao().insertBalancedTransaction(
                journal = JournalEntryEntity(
                    timestamp = baseTs,
                    description = "NEFT ACME PAYROLL",
                    importBatchId = committedBatchId,
                    sourceType = com.fidluc.moneymanager.data.database.model.SourceType.STATEMENT_IMPORT
                ),
                legs = listOf(
                    LedgerEntryEntity(
                        journalId = 0L,
                        accountId = diningCatId,
                        amount = 500.0,
                        entryType = EntryType.DEBIT
                    ),
                    LedgerEntryEntity(
                        journalId = 0L,
                        accountId = bankId,
                        amount = 500.0,
                        entryType = EntryType.CREDIT
                    )
                )
            )

            val fuzzyRow = ParsedStatementRow(
                timestamp = baseTs + 86_400_000L, // +1 day settlement lag triggers POSSIBLE_DUPLICATE
                formattedDate = "2026-03-03",
                description = "NEFT ACME PAYROLL",
                debitAmount = 500.0,
                creditAmount = 0.0,
                fingerprint = "fp-fuzzy-reimport-1"
            )
            val existing = listOf(
                ExistingLedgerCandidate(
                    journalId = jId,
                    timestamp = baseTs,
                    amount = 500.0,
                    description = "NEFT ACME PAYROLL",
                    fingerprint = "fp-committed-fuzzy-1",
                    isDebit = true
                )
            )

            val reviewBatchId = repository.stageStatementRows(
                targetAccountId = bankId,
                fileName = "hdfc_march.csv",
                rows = listOf(fuzzyRow),
                existingCandidates = existing,
                sourceFormat = "CSV"
            )

            assertTrue(reviewBatchId != committedBatchId)
            val staged = repository.observeStagedRows(reviewBatchId).first()
            assertEquals(1, staged.size)
            assertEquals(StagedDuplicateStatus.POSSIBLE_DUPLICATE, staged.single().duplicateStatus)
            assertEquals("fp-fuzzy-reimport-1", staged.single().fingerprint)
        }

    @Test
    fun stageStatementRows_reimportMixedExactAndFuzzyDuplicatesAfterCommit_excludesExactAndStagesFuzzyOnly() =
        runTest {
            val baseTs = 1_772_389_800_000L
            val initialRow = ParsedStatementRow(
                timestamp = baseTs,
                formattedDate = "2026-03-02",
                description = "UPI COFFEE ROASTERS",
                debitAmount = 250.0,
                creditAmount = 0.0,
                fingerprint = "fp-committed-exact-1"
            )
            val committedBatchId = repository.stageStatementRows(
                targetAccountId = bankId,
                fileName = "mixed_reimport.csv",
                rows = listOf(initialRow),
                existingCandidates = emptyList(),
                sourceFormat = "CSV"
            )
            val j1 = db.ledgerDao().insertBalancedTransaction(
                journal = JournalEntryEntity(
                    timestamp = baseTs,
                    description = "UPI COFFEE ROASTERS",
                    importBatchId = committedBatchId,
                    sourceType = com.fidluc.moneymanager.data.database.model.SourceType.STATEMENT_IMPORT
                ),
                legs = listOf(
                    LedgerEntryEntity(
                        journalId = 0L,
                        accountId = diningCatId,
                        amount = 250.0,
                        entryType = EntryType.DEBIT
                    ),
                    LedgerEntryEntity(
                        journalId = 0L,
                        accountId = bankId,
                        amount = 250.0,
                        entryType = EntryType.CREDIT
                    )
                )
            )
            val j2 = db.ledgerDao().insertBalancedTransaction(
                journal = JournalEntryEntity(
                    timestamp = baseTs,
                    description = "UPI METRO PASS",
                    sourceType = com.fidluc.moneymanager.data.database.model.SourceType.MANUAL
                ),
                legs = listOf(
                    LedgerEntryEntity(
                        journalId = 0L,
                        accountId = diningCatId,
                        amount = 400.0,
                        entryType = EntryType.DEBIT
                    ),
                    LedgerEntryEntity(
                        journalId = 0L,
                        accountId = bankId,
                        amount = 400.0,
                        entryType = EntryType.CREDIT
                    )
                )
            )

            val exactReimport = initialRow
            val fuzzyReimport = ParsedStatementRow(
                timestamp = baseTs + 86_400_000L,
                formattedDate = "2026-03-03",
                description = "UPI METRO PASS",
                debitAmount = 400.0,
                creditAmount = 0.0,
                fingerprint = "fp-fuzzy-mixed-2"
            )
            val existing = listOf(
                ExistingLedgerCandidate(
                    journalId = j1,
                    timestamp = baseTs,
                    amount = 250.0,
                    description = "UPI COFFEE ROASTERS",
                    fingerprint = "fp-committed-exact-1",
                    isDebit = true
                ),
                ExistingLedgerCandidate(
                    journalId = j2,
                    timestamp = baseTs,
                    amount = 400.0,
                    description = "UPI METRO PASS",
                    fingerprint = "fp-manual-metro-2",
                    isDebit = true
                )
            )

            val reviewBatchId = repository.stageStatementRows(
                targetAccountId = bankId,
                fileName = "mixed_reimport.csv",
                rows = listOf(exactReimport, fuzzyReimport),
                existingCandidates = existing,
                sourceFormat = "CSV"
            )

            assertTrue(reviewBatchId != committedBatchId)
            val staged = repository.observeStagedRows(reviewBatchId).first()
            assertEquals(1, staged.size)
            assertEquals("fp-fuzzy-mixed-2", staged.single().fingerprint)
            assertEquals(StagedDuplicateStatus.POSSIBLE_DUPLICATE, staged.single().duplicateStatus)
        }

    @Test
    fun recheckDuplicates_subPaiseRoundingTransferPeer_matchesConsistentlyWithRoundFiat() =
        runTest {
            val secondBankId = accountDao.insertAccount(
                AccountEntity(
                    name = "ICICI Bank",
                    type = AccountType.ASSET,
                    subType = AccountSubType.BANK
                )
            )
            val baseTs = 1_772_389_800_000L
            // Sub-paise floating drift that FinancialMathUtils.roundFiat normalizes to 1000.01 on both sides
            val outRow = ParsedStatementRow(
                timestamp = baseTs,
                formattedDate = "2026-03-02",
                description = "NEFT TO ICICI",
                debitAmount = 1000.006,
                creditAmount = 0.0,
                fingerprint = "fp-round-out",
                suggestedCategoryId = secondBankId,
                suggestedCategoryName = "ICICI Bank"
            )
            val inRow = ParsedStatementRow(
                timestamp = baseTs + 3_600_000L,
                formattedDate = "2026-03-02",
                description = "NEFT FROM HDFC",
                debitAmount = 0.0,
                creditAmount = 1000.014,
                fingerprint = "fp-round-in",
                suggestedCategoryId = bankId,
                suggestedCategoryName = "HDFC Bank"
            )
            repository.stageStatementRows(
                targetAccountId = bankId,
                fileName = "hdfc_round.csv",
                rows = listOf(outRow),
                existingCandidates = emptyList()
            )
            repository.stageStatementRows(
                targetAccountId = secondBankId,
                fileName = "icici_round.csv",
                rows = listOf(inRow),
                existingCandidates = emptyList()
            )

            val dupCount = repository.recheckPendingDuplicates(batchId = null)
            assertTrue(dupCount >= 1)
            val pending = db.stagedImportDao().getAllPending()
            assertTrue(pending.any { it.duplicateStatus == StagedDuplicateStatus.POSSIBLE_DUPLICATE })
        }

    @Test
    fun stageStatementRows_reimportUnprovenDayAmountMatchAfterCommit_retainsRowForReview() =
        runTest {
            val baseTs = 1_772_389_800_000L
            val originalRow = ParsedStatementRow(
                timestamp = baseTs,
                formattedDate = "2026-03-02",
                description = "ATM WITHDRAWAL",
                rawDescription = "ATM WITHDRAWAL",
                debitAmount = 500.0,
                creditAmount = 0.0,
                fingerprint = "fp-atm-1"
            )
            val firstBatchId = repository.stageStatementRows(
                targetAccountId = bankId,
                fileName = "statement.csv",
                rows = listOf(originalRow),
                existingCandidates = emptyList(),
                sourceFormat = "CSV"
            )
            val committedJournalId = db.ledgerDao().insertBalancedTransaction(
                journal = JournalEntryEntity(
                    timestamp = baseTs,
                    description = "ATM WITHDRAWAL",
                    importBatchId = firstBatchId,
                    sourceType = com.fidluc.moneymanager.data.database.model.SourceType.STATEMENT_IMPORT
                ),
                legs = listOf(
                    LedgerEntryEntity(
                        journalId = 0L,
                        accountId = diningCatId,
                        amount = 500.0,
                        entryType = EntryType.DEBIT
                    ),
                    LedgerEntryEntity(
                        journalId = 0L,
                        accountId = bankId,
                        amount = 500.0,
                        entryType = EntryType.CREDIT
                    )
                )
            )
            // Distinct withdrawal on same calendar day + amount, no reference, different description & fingerprint
            val secondWithdrawal = ParsedStatementRow(
                timestamp = baseTs + 3_600_000L,
                formattedDate = "2026-03-02",
                description = "MEDICAL STORE",
                rawDescription = "MEDICAL STORE",
                debitAmount = 500.0,
                creditAmount = 0.0,
                fingerprint = "fp-med-2"
            )
            val secondBatchId = repository.stageStatementRows(
                targetAccountId = bankId,
                fileName = "statement.csv",
                rows = listOf(secondWithdrawal),
                existingCandidates = listOf(
                    ExistingLedgerCandidate(
                        journalId = committedJournalId,
                        timestamp = baseTs,
                        amount = 500.0,
                        description = "ATM WITHDRAWAL",
                        fingerprint = "fp-atm-1",
                        isDebit = true
                    )
                ),
                sourceFormat = "CSV"
            )

            assertTrue(secondBatchId != firstBatchId)
            val staged = db.stagedImportDao().getPendingByBatch(secondBatchId)
            assertEquals(1, staged.size)
            assertEquals("MEDICAL STORE", staged.single().description)
            assertEquals(StagedDuplicateStatus.EXACT_DUPLICATE, staged.single().duplicateStatus)
        }

    @Test
    fun stageStatementRows_pendingDebitDoesNotExcludeOppositeDirectionCreditWithSameFingerprint() =
        runTest {
            val baseTs = 1_772_389_800_000L
            val sharedFp = "fp-same-dir-collision"
            val debitRow = ParsedStatementRow(
                timestamp = baseTs,
                formattedDate = "2026-03-02",
                description = "UPI/REVERSAL",
                rawDescription = "UPI/REVERSAL",
                debitAmount = 400.0,
                creditAmount = 0.0,
                fingerprint = sharedFp
            )
            val creditRow = ParsedStatementRow(
                timestamp = baseTs,
                formattedDate = "2026-03-02",
                description = "UPI/REVERSAL",
                rawDescription = "UPI/REVERSAL",
                debitAmount = 0.0,
                creditAmount = 400.0,
                fingerprint = sharedFp
            )
            val firstBatchId = repository.stageStatementRows(
                targetAccountId = bankId,
                fileName = "rev.csv",
                rows = listOf(debitRow),
                existingCandidates = emptyList(),
                sourceFormat = "CSV"
            )
            val secondBatchId = repository.stageStatementRows(
                targetAccountId = bankId,
                fileName = "rev.csv",
                rows = listOf(debitRow, creditRow),
                existingCandidates = emptyList(),
                sourceFormat = "CSV"
            )

            assertEquals(firstBatchId, secondBatchId)
            val pending = db.stagedImportDao().getPendingByBatch(firstBatchId)
            assertEquals(2, pending.size)
            assertTrue(pending.any { it.debitAmount == 400.0 && it.creditAmount == 0.0 })
            assertTrue(pending.any { it.debitAmount == 0.0 && it.creditAmount == 400.0 })
        }

    @Test
    fun stageStatementRows_forwardsIsTransferLegForConflictingRefReview() = runTest {
        val baseTs = 1_772_389_800_000L
        val transferRow = ParsedStatementRow(
            timestamp = baseTs,
            formattedDate = "2026-03-02",
            description = "NEFT CR FROM UNION",
            rawDescription = "NEFT CR FROM UNION",
            extractedReference = "B654321",
            debitAmount = 0.0,
            creditAmount = 5000.0,
            fingerprint = "fp-icici-xfer-new"
        )
        val batchId = repository.stageStatementRows(
            targetAccountId = bankId,
            fileName = "icici.csv",
            rows = listOf(transferRow),
            existingCandidates = listOf(
                ExistingLedgerCandidate(
                    journalId = 777L,
                    timestamp = baseTs,
                    amount = 5000.0,
                    description = "Transfer: Union to ICICI",
                    fingerprint = "fp-union-xfer-old",
                    isDebit = false,
                    referenceNo = "REF-A123456",
                    isTransferLeg = true
                )
            ),
            sourceFormat = "CSV"
        )
        val staged = db.stagedImportDao().getPendingByBatch(batchId)
        assertEquals(1, staged.size)
        assertEquals(StagedDuplicateStatus.POSSIBLE_DUPLICATE, staged.single().duplicateStatus)
        assertEquals(777L, staged.single().matchedJournalId)
    }
}
