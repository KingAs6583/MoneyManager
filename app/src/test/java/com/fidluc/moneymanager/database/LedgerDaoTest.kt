package com.fidluc.moneymanager.database

import com.fidluc.moneymanager.core.utils.toFtsQuery
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.EnvelopeEntity
import com.fidluc.moneymanager.data.database.entity.EnvelopeTransactionEntity
import com.fidluc.moneymanager.data.database.entity.JournalEntryEntity
import com.fidluc.moneymanager.data.database.entity.LedgerEntryEntity
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.EntryType
import com.fidluc.moneymanager.data.database.model.SourceType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * Tests for LedgerDao covering double-entry mathematical balancing,
 * multi-legged compound splits, cascade deletions, void/reversal audit trails, and FTS indexing.
 */
class LedgerDaoTest : BaseDatabaseTest() {

    @Test
    fun unbalancedTransaction_throwsIllegalArgumentException() = runTest {
        val cash = accountDao.insertAccount(
            AccountEntity(name = "Cash", type = AccountType.ASSET, subType = AccountSubType.CASH)
        )
        val food = accountDao.insertAccount(
            AccountEntity(
                name = "Dining",
                type = AccountType.EXPENSE,
                subType = AccountSubType.EXPENSE_CATEGORY
            )
        )

        val journal = JournalEntryEntity(
            timestamp = System.currentTimeMillis(),
            description = "Unbalanced Lunch",
            sourceType = SourceType.MANUAL
        )

        // Debits (100) != Credits (90)
        val unbalancedLegs = listOf(
            LedgerEntryEntity(
                journalId = 0,
                accountId = food,
                amount = 100.0,
                entryType = EntryType.DEBIT
            ),
            LedgerEntryEntity(
                journalId = 0,
                accountId = cash,
                amount = 90.0,
                entryType = EntryType.CREDIT
            )
        )

        try {
            ledgerDao.insertBalancedTransaction(journal, unbalancedLegs)
            fail("Expected IllegalArgumentException for unbalanced transaction")
        } catch (e: IllegalArgumentException) {
            assertTrue(e.message?.contains("Accounting equation violated") == true)
        }
    }

    @Test
    fun compoundMultiLeggedTransaction_persistsAllLegsCorrectly() = runTest {
        val bank = accountDao.insertAccount(
            AccountEntity(
                name = "Salary Bank",
                type = AccountType.ASSET,
                subType = AccountSubType.BANK
            )
        )
        val pfAsset = accountDao.insertAccount(
            AccountEntity(
                name = "Provident Fund",
                type = AccountType.ASSET,
                subType = AccountSubType.PHYSICAL_ASSET
            )
        )
        val taxExpense = accountDao.insertAccount(
            AccountEntity(
                name = "Income Tax",
                type = AccountType.EXPENSE,
                subType = AccountSubType.EXPENSE_CATEGORY
            )
        )
        val salaryIncome = accountDao.insertAccount(
            AccountEntity(
                name = "Monthly Salary",
                type = AccountType.INCOME,
                subType = AccountSubType.INCOME_CATEGORY
            )
        )

        // Compound Transaction:
        // Credit: Salary Income ₹100,000
        // Debit: Income Tax Expense ₹10,000
        // Debit: PF Asset ₹10,000
        // Debit: Salary Bank ₹80,000
        // Total Debits = 100,000 == Total Credits = 100,000
        val journal = JournalEntryEntity(
            timestamp = 1000L,
            description = "September Salary Slip",
            referenceNo = "SAL-SEP-2026",
            sourceType = SourceType.MANUAL
        )

        val legs = listOf(
            LedgerEntryEntity(
                journalId = 0,
                accountId = salaryIncome,
                amount = 100000.0,
                entryType = EntryType.CREDIT
            ),
            LedgerEntryEntity(
                journalId = 0,
                accountId = taxExpense,
                amount = 10000.0,
                entryType = EntryType.DEBIT
            ),
            LedgerEntryEntity(
                journalId = 0,
                accountId = pfAsset,
                amount = 10000.0,
                entryType = EntryType.DEBIT
            ),
            LedgerEntryEntity(
                journalId = 0,
                accountId = bank,
                amount = 80000.0,
                entryType = EntryType.DEBIT
            )
        )

        val journalId = ledgerDao.insertBalancedTransaction(journal, legs)
        assertTrue(journalId > 0)

        val savedLegs = ledgerDao.getLedgerEntriesByJournalId(journalId)
        assertEquals(4, savedLegs.size)

        val bankBal = accountDao.observeAccountBalanceById(bank).first()
        val taxBal = accountDao.observeAccountBalanceById(taxExpense).first()
        val pfBal = accountDao.observeAccountBalanceById(pfAsset).first()
        val salaryBal = accountDao.observeAccountBalanceById(salaryIncome).first()

        assertEquals(80000.0, bankBal!!.currentBalance, 0.001)
        assertEquals(10000.0, taxBal!!.currentBalance, 0.001)
        assertEquals(10000.0, pfBal!!.currentBalance, 0.001)
        assertEquals(100000.0, salaryBal!!.currentBalance, 0.001)
    }

    @Test
    fun deleteTransaction_cascadesCleanlyToLegsAndEnvelopeAllocations() = runTest {
        val bank = accountDao.insertAccount(
            AccountEntity(
                name = "Bank",
                type = AccountType.ASSET,
                subType = AccountSubType.BANK
            )
        )
        val expense = accountDao.insertAccount(
            AccountEntity(
                name = "Gadgets",
                type = AccountType.EXPENSE,
                subType = AccountSubType.EXPENSE_CATEGORY
            )
        )
        val envelope = envelopeDao.insertEnvelope(
            EnvelopeEntity(
                name = "Tech Fund",
                colorHex = "#3B82F6",
                iconName = "laptop"
            )
        )

        val journal = JournalEntryEntity(timestamp = 2000L, description = "Headphones purchase")
        val legs = listOf(
            LedgerEntryEntity(
                journalId = 0,
                accountId = expense,
                amount = 3000.0,
                entryType = EntryType.DEBIT
            ),
            LedgerEntryEntity(
                journalId = 0,
                accountId = bank,
                amount = 3000.0,
                entryType = EntryType.CREDIT
            )
        )
        val envAllocations = listOf(
            EnvelopeTransactionEntity(
                envelopeId = envelope,
                amount = -3000.0,
                timestamp = 2000L,
                notes = "Headphones"
            )
        )

        val journalId = ledgerDao.insertBalancedTransaction(journal, legs, envAllocations)

        // Verify inserted
        assertEquals(2, ledgerDao.getLedgerEntriesByJournalId(journalId).size)
        assertEquals(1, envelopeDao.observeEnvelopeMovementLedger(envelope).first().size)

        // Delete journal entry
        ledgerDao.deleteTransaction(journalId)

        // Cascade verification: all legs and envelope transactions for that journal must be deleted
        assertTrue(ledgerDao.getLedgerEntriesByJournalId(journalId).isEmpty())
        assertTrue(envelopeDao.observeEnvelopeMovementLedger(envelope).first().isEmpty())

        // FTS search must no longer find the deleted transaction
        val searchResults = ledgerDao.searchTransactions("Headphones*").first()
        assertTrue(searchResults.isEmpty())
    }

    @Test
    fun voidTransaction_marksVoidedAndInsertsOffsettingReversal() = runTest {
        val cash = accountDao.insertAccount(
            AccountEntity(
                name = "Cash",
                type = AccountType.ASSET,
                subType = AccountSubType.CASH
            )
        )
        val equity = accountDao.insertAccount(
            AccountEntity(
                name = "Opening Equity",
                type = AccountType.EQUITY,
                subType = AccountSubType.CAPITAL
            )
        )

        val journal =
            JournalEntryEntity(timestamp = 1000L, description = "Accidental Double Deposit")
        val legs = listOf(
            LedgerEntryEntity(
                journalId = 0,
                accountId = cash,
                amount = 500.0,
                entryType = EntryType.DEBIT
            ),
            LedgerEntryEntity(
                journalId = 0,
                accountId = equity,
                amount = 500.0,
                entryType = EntryType.CREDIT
            )
        )
        val journalId = ledgerDao.insertBalancedTransaction(journal, legs)

        // Void the transaction
        val reversalId = ledgerDao.voidTransaction(journalId, reason = "Duplicate entry mistake")
        assertTrue(reversalId > 0)

        // Original transaction must be marked voided
        val original = ledgerDao.getJournalEntryById(journalId)
        assertNotNull(original)
        assertTrue(original!!.isVoided)

        // Reversal transaction must reference the original
        val reversal = ledgerDao.getJournalEntryById(reversalId)
        assertNotNull(reversal)
        assertFalse(reversal!!.isVoided)
        assertEquals(journalId, reversal.reversalOfId)
        assertTrue(reversal.description.startsWith("VOID:"))

        // Net balance of Cash must be 0.0 because the original was voided and reversed
        val cashBal = accountDao.observeAccountBalanceById(cash).first()
        assertEquals(0.0, cashBal!!.currentBalance, 0.001)
    }

    @Test
    fun ftsSearch_matchesDescriptionReferenceNoAndNotes() = runTest {
        val cash = accountDao.insertAccount(
            AccountEntity(
                name = "Cash",
                type = AccountType.ASSET,
                subType = AccountSubType.CASH
            )
        )
        val expense = accountDao.insertAccount(
            AccountEntity(
                name = "Coffee",
                type = AccountType.EXPENSE,
                subType = AccountSubType.EXPENSE_CATEGORY
            )
        )

        ledgerDao.insertBalancedTransaction(
            JournalEntryEntity(
                timestamp = 1000L,
                description = "Blue Tokai Cold Brew",
                referenceNo = "REC-4412"
            ),
            listOf(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = expense,
                    amount = 220.0,
                    entryType = EntryType.DEBIT,
                    notes = "With oat milk and vanilla"
                ),
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = cash,
                    amount = 220.0,
                    entryType = EntryType.CREDIT
                )
            )
        )

        // Search by description keyword
        var results = ledgerDao.searchTransactions("Tokai*").first()
        assertEquals(1, results.size)
        assertEquals("Blue Tokai Cold Brew", results[0].journal.description)

        // Search by reference number using FTS tokenizer
        results = ledgerDao.searchTransactions("REC-4412".toFtsQuery()).first()
        assertEquals(1, results.size)

        // Search by notes keyword
        results = ledgerDao.searchTransactions("oat*").first()
        assertEquals(1, results.size)
    }

    @Test
    fun updateBalancedTransaction_updatesInPlaceAndPreservesJournalId() = runTest {
        val cash = accountDao.insertAccount(
            AccountEntity(
                name = "Cash",
                type = AccountType.ASSET,
                subType = AccountSubType.CASH
            )
        )
        val expense = accountDao.insertAccount(
            AccountEntity(
                name = "Snacks",
                type = AccountType.EXPENSE,
                subType = AccountSubType.EXPENSE_CATEGORY
            )
        )
        val envelope = envelopeDao.insertEnvelope(
            EnvelopeEntity(
                name = "Daily Budget",
                colorHex = "#10B981",
                iconName = "wallet"
            )
        )

        val initialJournal =
            JournalEntryEntity(timestamp = 1000L, description = "Old Snack", referenceNo = "SNK-1")
        val initialLegs = listOf(
            LedgerEntryEntity(
                journalId = 0,
                accountId = expense,
                amount = 100.0,
                entryType = EntryType.DEBIT
            ),
            LedgerEntryEntity(
                journalId = 0,
                accountId = cash,
                amount = 100.0,
                entryType = EntryType.CREDIT
            )
        )
        val initialEnvAlloc = listOf(
            EnvelopeTransactionEntity(
                envelopeId = envelope,
                amount = -100.0,
                timestamp = 1000L,
                notes = "Snack"
            )
        )
        val journalId =
            ledgerDao.insertBalancedTransaction(initialJournal, initialLegs, initialEnvAlloc)

        // Perform in-place update
        val updatedJournal = JournalEntryEntity(
            id = journalId,
            timestamp = 2000L,
            description = "Updated Gourmet Snack",
            referenceNo = "SNK-2"
        )
        val updatedLegs = listOf(
            LedgerEntryEntity(
                journalId = journalId,
                accountId = expense,
                amount = 150.0,
                entryType = EntryType.DEBIT
            ),
            LedgerEntryEntity(
                journalId = journalId,
                accountId = cash,
                amount = 150.0,
                entryType = EntryType.CREDIT
            )
        )
        val updatedEnvAlloc = listOf(
            EnvelopeTransactionEntity(
                envelopeId = envelope,
                journalEntryId = journalId,
                amount = -150.0,
                timestamp = 2000L,
                notes = "Updated Snack"
            )
        )

        ledgerDao.updateBalancedTransaction(journalId, updatedJournal, updatedLegs, updatedEnvAlloc)

        // Verify ID is preserved
        val retrieved = ledgerDao.getJournalEntryById(journalId)
        assertNotNull(retrieved)
        assertEquals("Updated Gourmet Snack", retrieved!!.description)
        assertEquals("SNK-2", retrieved.referenceNo)
        assertEquals(2000L, retrieved.timestamp)

        // Verify legs replaced
        val legs = ledgerDao.getLedgerEntriesByJournalId(journalId)
        assertEquals(2, legs.size)
        assertEquals(150.0, legs[0].amount, 0.001)
        assertEquals(150.0, legs[1].amount, 0.001)

        // Verify envelope transaction replaced
        val envTxs = envelopeDao.observeEnvelopeMovementLedger(envelope).first()
        assertEquals(1, envTxs.size)
        assertEquals(-150.0, envTxs[0].amount, 0.001)

        // Verify FTS updated
        val ftsResults = ledgerDao.searchTransactions("Gourmet*").first()
        assertEquals(1, ftsResults.size)
        assertEquals(journalId, ftsResults[0].journal.id)
    }

    @Test
    fun bulkOperations_voidRecategorizeDeleteAndSignedBalanceBefore() = runTest {
        val bank = accountDao.insertAccount(
            AccountEntity(name = "HDFC", type = AccountType.ASSET, subType = AccountSubType.BANK)
        )
        val card = accountDao.insertAccount(
            AccountEntity(
                name = "OneCard",
                type = AccountType.LIABILITY,
                subType = AccountSubType.CREDIT_CARD
            )
        )
        val food = accountDao.insertAccount(
            AccountEntity(
                name = "Food",
                type = AccountType.EXPENSE,
                subType = AccountSubType.EXPENSE_CATEGORY
            )
        )
        val travel = accountDao.insertAccount(
            AccountEntity(
                name = "Travel",
                type = AccountType.EXPENSE,
                subType = AccountSubType.EXPENSE_CATEGORY
            )
        )

        val j1 = ledgerDao.insertBalancedTransaction(
            JournalEntryEntity(timestamp = 1000L, description = "Breakfast"),
            listOf(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = food,
                    amount = 200.0,
                    entryType = EntryType.DEBIT
                ),
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = bank,
                    amount = 200.0,
                    entryType = EntryType.CREDIT
                )
            )
        )
        val j2 = ledgerDao.insertBalancedTransaction(
            JournalEntryEntity(timestamp = 2000L, description = "Cab"),
            listOf(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = food,
                    amount = 300.0,
                    entryType = EntryType.DEBIT
                ),
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = card,
                    amount = 300.0,
                    entryType = EntryType.CREDIT
                )
            )
        )

        // Signed balance before timestamp=2000L: Bank = -200 (Asset Credit), Card = 0
        assertEquals(
            -200.0,
            ledgerAnalyticsDao.observeAccountSignedBalanceBefore(bank, 2000L).first(),
            0.01
        )
        assertEquals(
            300.0,
            ledgerAnalyticsDao.observeAccountSignedBalanceBefore(card, 3000L).first(),
            0.01
        )

        // Bulk recategorize j1 & j2 from Food -> Travel
        val recat =
            ledgerDao.recategorizeTransactionsBulk(listOf(j1, j2), travel, AccountType.EXPENSE)
        assertEquals(2, recat.affectedCount)
        assertEquals(0, recat.skippedCount)
        assertTrue(ledgerDao.getLedgerEntriesByJournalId(j1).any { it.accountId == travel })

        // Bulk void j1 twice (second call in same list is deduplicated; voiding already-voided skips)
        val voidRes = ledgerDao.voidTransactionsBulk(listOf(j1))
        assertEquals(1, voidRes.affectedCount)
        val voidAgain = ledgerDao.voidTransactionsBulk(listOf(j1, j2))
        assertEquals(1, voidAgain.affectedCount)
        assertEquals(1, voidAgain.skippedCount)

        // Bulk delete j2
        val delRes = ledgerDao.deleteTransactionsBulk(listOf(j2))
        assertEquals(1, delRes.affectedCount)
        assertEquals(null, ledgerDao.getJournalEntryById(j2))
    }

    @Test
    fun countDirectTransactionsForAccount_and_reassignCategoryTransactions_movesActiveAndUpdatesTimestamp() =
        runTest {
            val bank = accountDao.insertAccount(
                AccountEntity(
                    name = "Main Bank",
                    type = AccountType.ASSET,
                    subType = AccountSubType.BANK
                )
            )
            val utilities = accountDao.insertAccount(
                AccountEntity(
                    name = "Utilities",
                    type = AccountType.EXPENSE,
                    subType = AccountSubType.EXPENSE_CATEGORY
                )
            )
            val electricity = accountDao.insertAccount(
                AccountEntity(
                    name = "Electricity",
                    type = AccountType.EXPENSE,
                    subType = AccountSubType.EXPENSE_CATEGORY,
                    parentId = utilities
                )
            )

            val j1 = ledgerDao.insertBalancedTransaction(
                JournalEntryEntity(
                    timestamp = 1000L,
                    updatedAt = 1000L,
                    description = "Bill 1",
                    sourceType = SourceType.MANUAL
                ),
                listOf(
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = utilities,
                        amount = 500.0,
                        entryType = EntryType.DEBIT
                    ),
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = bank,
                        amount = 500.0,
                        entryType = EntryType.CREDIT
                    )
                )
            )
            val j2 = ledgerDao.insertBalancedTransaction(
                JournalEntryEntity(
                    timestamp = 2000L,
                    updatedAt = 2000L,
                    description = "Bill 2",
                    sourceType = SourceType.MANUAL
                ),
                listOf(
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = utilities,
                        amount = 700.0,
                        entryType = EntryType.DEBIT
                    ),
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = bank,
                        amount = 700.0,
                        entryType = EntryType.CREDIT
                    )
                )
            )
            // Voided transaction should be ignored by count and reassignment
            val jVoided = ledgerDao.insertBalancedTransaction(
                JournalEntryEntity(
                    timestamp = 3000L,
                    updatedAt = 3000L,
                    description = "Voided Bill",
                    isVoided = true,
                    sourceType = SourceType.MANUAL
                ),
                listOf(
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = utilities,
                        amount = 200.0,
                        entryType = EntryType.DEBIT
                    ),
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = bank,
                        amount = 200.0,
                        entryType = EntryType.CREDIT
                    )
                )
            )

            assertEquals(2, ledgerDao.countDirectTransactionsForAccount(utilities))
            assertEquals(0, ledgerDao.countDirectTransactionsForAccount(electricity))

            val movedCount = ledgerDao.reassignCategoryTransactions(
                fromCategoryId = utilities,
                toCategoryId = electricity,
                updatedAt = 999999L
            )
            assertEquals(2, movedCount)
            assertEquals(0, ledgerDao.countDirectTransactionsForAccount(utilities))
            assertEquals(2, ledgerDao.countDirectTransactionsForAccount(electricity))

            assertEquals(999999L, ledgerDao.getJournalEntryById(j1)?.updatedAt)
            assertEquals(999999L, ledgerDao.getJournalEntryById(j2)?.updatedAt)
            assertEquals(3000L, ledgerDao.getJournalEntryById(jVoided)?.updatedAt)
        }

    @Test
    fun updateBalancedTransaction_rejectsMissingVoidedAndReversalJournals() = runTest {
        val bank = accountDao.insertAccount(
            AccountEntity(name = "Cash", type = AccountType.ASSET, subType = AccountSubType.CASH)
        )
        val food = accountDao.insertAccount(
            AccountEntity(
                name = "Food",
                type = AccountType.EXPENSE,
                subType = AccountSubType.EXPENSE_CATEGORY
            )
        )
        val legs = listOf(
            LedgerEntryEntity(
                journalId = 0,
                accountId = food,
                amount = 50.0,
                entryType = EntryType.DEBIT
            ),
            LedgerEntryEntity(
                journalId = 0,
                accountId = bank,
                amount = 50.0,
                entryType = EntryType.CREDIT
            )
        )

        // Missing journal
        var missingThrown = false
        try {
            ledgerDao.updateBalancedTransaction(
                999_999L,
                JournalEntryEntity(id = 999_999L, timestamp = 1000L, description = "Ghost"),
                legs
            )
        } catch (_: IllegalArgumentException) {
            missingThrown = true
        }
        assertTrue(missingThrown)

        // Voided + reversal journals
        val origId = ledgerDao.insertBalancedTransaction(
            JournalEntryEntity(timestamp = 1000L, description = "Lunch"),
            legs
        )
        val reversalId = ledgerDao.voidTransaction(origId, "Wrong entry")

        var voidedThrown = false
        try {
            ledgerDao.updateBalancedTransaction(
                origId,
                JournalEntryEntity(id = origId, timestamp = 2000L, description = "Edited Voided"),
                legs.map { it.copy(journalId = origId) }
            )
        } catch (_: IllegalArgumentException) {
            voidedThrown = true
        }
        assertTrue(voidedThrown)

        var reversalThrown = false
        try {
            ledgerDao.updateBalancedTransaction(
                reversalId,
                JournalEntryEntity(
                    id = reversalId,
                    timestamp = 2000L,
                    description = "Edited Reversal"
                ),
                legs.map { it.copy(journalId = reversalId) }
            )
        } catch (_: IllegalArgumentException) {
            reversalThrown = true
        }
        assertTrue(reversalThrown)
    }

    @Test
    fun observeBankUncategorizedRows_multiBankLegsWithExpenseSuspense_prefersCreditBankLeg() =
        runTest {
            val debitBank = accountDao.insertAccount(
                AccountEntity(
                    name = "Union Bank",
                    type = AccountType.ASSET,
                    subType = AccountSubType.BANK
                )
            )
            val creditBank = accountDao.insertAccount(
                AccountEntity(
                    name = "ICICI Bank",
                    type = AccountType.ASSET,
                    subType = AccountSubType.BANK
                )
            )
            val uncatExpense = accountDao.insertAccount(
                AccountEntity(
                    name = "Uncategorized",
                    type = AccountType.EXPENSE,
                    subType = AccountSubType.EXPENSE_CATEGORY
                )
            )

            ledgerDao.insertBalancedTransaction(
                JournalEntryEntity(
                    timestamp = 5000L,
                    description = "Multi-bank expense suspense",
                    sourceType = SourceType.STATEMENT_IMPORT
                ),
                listOf(
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = debitBank,
                        amount = 200.0,
                        entryType = EntryType.DEBIT
                    ),
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = uncatExpense,
                        amount = 300.0,
                        entryType = EntryType.DEBIT
                    ),
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = creditBank,
                        amount = 500.0,
                        entryType = EntryType.CREDIT
                    )
                )
            )

            val rows = ledgerDao.observeBankUncategorizedRows().first()
            assertEquals(1, rows.size)
            assertEquals(creditBank, rows[0].bankAccountId)
            assertEquals("ICICI Bank", rows[0].bankAccountName)
            assertEquals(EntryType.CREDIT, rows[0].bankEntryType)
            assertEquals(300.0, rows[0].amount, 0.001)
            assertEquals(1, rows[0].isExpenseSuspense)
        }

    @Test
    fun observeBankUncategorizedRows_multiBankLegsWithIncomeSuspense_prefersDebitBankLeg() =
        runTest {
            val creditBank = accountDao.insertAccount(
                AccountEntity(
                    name = "HDFC Bank",
                    type = AccountType.ASSET,
                    subType = AccountSubType.BANK
                )
            )
            val debitBank = accountDao.insertAccount(
                AccountEntity(
                    name = "Axis Bank",
                    type = AccountType.ASSET,
                    subType = AccountSubType.BANK
                )
            )
            val uncatIncome = accountDao.insertAccount(
                AccountEntity(
                    name = "Uncategorized Income",
                    type = AccountType.INCOME,
                    subType = AccountSubType.INCOME_CATEGORY
                )
            )

            ledgerDao.insertBalancedTransaction(
                JournalEntryEntity(
                    timestamp = 6000L,
                    description = "Multi-bank income suspense",
                    sourceType = SourceType.STATEMENT_IMPORT
                ),
                listOf(
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = creditBank,
                        amount = 100.0,
                        entryType = EntryType.CREDIT
                    ),
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = uncatIncome,
                        amount = 400.0,
                        entryType = EntryType.CREDIT
                    ),
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = debitBank,
                        amount = 500.0,
                        entryType = EntryType.DEBIT
                    )
                )
            )

            val rows = ledgerDao.observeBankUncategorizedRows().first()
            assertEquals(1, rows.size)
            assertEquals(debitBank, rows[0].bankAccountId)
            assertEquals("Axis Bank", rows[0].bankAccountName)
            assertEquals(EntryType.DEBIT, rows[0].bankEntryType)
            assertEquals(400.0, rows[0].amount, 0.001)
            assertEquals(0, rows[0].isExpenseSuspense)
        }

    @Test
    fun observeBankUncategorizedRows_sameEntryTypeMultipleBankLegs_fallsBackToLowestLegId() =
        runTest {
            val firstBank = accountDao.insertAccount(
                AccountEntity(
                    name = "SBI",
                    type = AccountType.ASSET,
                    subType = AccountSubType.BANK
                )
            )
            val secondBank = accountDao.insertAccount(
                AccountEntity(
                    name = "Kotak",
                    type = AccountType.ASSET,
                    subType = AccountSubType.BANK
                )
            )
            val uncatExpense = accountDao.insertAccount(
                AccountEntity(
                    name = "Uncategorized",
                    type = AccountType.EXPENSE,
                    subType = AccountSubType.EXPENSE_CATEGORY
                )
            )
            val incomeSource = accountDao.insertAccount(
                AccountEntity(
                    name = "Reimbursement",
                    type = AccountType.INCOME,
                    subType = AccountSubType.INCOME_CATEGORY
                )
            )

            // All bank legs share DEBIT entry_type matching the suspense DEBIT leg -> COALESCE fallback picks lowest leg ID
            ledgerDao.insertBalancedTransaction(
                JournalEntryEntity(
                    timestamp = 7000L,
                    description = "Fallback tie-break",
                    sourceType = SourceType.STATEMENT_IMPORT
                ),
                listOf(
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = firstBank,
                        amount = 100.0,
                        entryType = EntryType.DEBIT
                    ),
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = secondBank,
                        amount = 150.0,
                        entryType = EntryType.DEBIT
                    ),
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = uncatExpense,
                        amount = 250.0,
                        entryType = EntryType.DEBIT
                    ),
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = incomeSource,
                        amount = 500.0,
                        entryType = EntryType.CREDIT
                    )
                )
            )

            val rows = ledgerDao.observeBankUncategorizedRows().first()
            assertEquals(1, rows.size)
            assertEquals(firstBank, rows[0].bankAccountId)
            assertEquals("SBI", rows[0].bankAccountName)
        }

    @Test
    fun observeBankUncategorizedRows_includesCashAndCreditCardLegsAlongsideBank() = runTest {
        val bank = accountDao.insertAccount(
            AccountEntity(
                name = "HDFC Bank",
                type = AccountType.ASSET,
                subType = AccountSubType.BANK
            )
        )
        val cash = accountDao.insertAccount(
            AccountEntity(
                name = "Cash Wallet",
                type = AccountType.ASSET,
                subType = AccountSubType.CASH
            )
        )
        val card = accountDao.insertAccount(
            AccountEntity(
                name = "ICICI Card",
                type = AccountType.LIABILITY,
                subType = AccountSubType.CREDIT_CARD
            )
        )
        val uncatExpense = accountDao.insertAccount(
            AccountEntity(
                name = "Uncategorized",
                type = AccountType.EXPENSE,
                subType = AccountSubType.EXPENSE_CATEGORY
            )
        )

        val bankJournal = ledgerDao.insertBalancedTransaction(
            JournalEntryEntity(
                timestamp = 1000L,
                description = "Bank Uncat",
                sourceType = SourceType.STATEMENT_IMPORT
            ),
            listOf(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = uncatExpense,
                    amount = 100.0,
                    entryType = EntryType.DEBIT
                ),
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = bank,
                    amount = 100.0,
                    entryType = EntryType.CREDIT
                )
            )
        )
        val cashJournal = ledgerDao.insertBalancedTransaction(
            JournalEntryEntity(
                timestamp = 2000L,
                description = "Cash Uncat",
                sourceType = SourceType.STATEMENT_IMPORT
            ),
            listOf(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = uncatExpense,
                    amount = 200.0,
                    entryType = EntryType.DEBIT
                ),
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = cash,
                    amount = 200.0,
                    entryType = EntryType.CREDIT
                )
            )
        )
        val cardJournal = ledgerDao.insertBalancedTransaction(
            JournalEntryEntity(
                timestamp = 3000L,
                description = "Card Uncat",
                sourceType = SourceType.STATEMENT_IMPORT
            ),
            listOf(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = uncatExpense,
                    amount = 300.0,
                    entryType = EntryType.DEBIT
                ),
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = card,
                    amount = 300.0,
                    entryType = EntryType.CREDIT
                )
            )
        )

        val rows = ledgerDao.observeBankUncategorizedRows().first()
        assertEquals(
            setOf(bankJournal, cashJournal, cardJournal),
            rows.map { it.journalId }.toSet()
        )
        assertEquals(
            setOf("HDFC Bank", "Cash Wallet", "ICICI Card"),
            rows.map { it.bankAccountName }.toSet()
        )
    }

    @Test
    fun observeBankUncategorizedRows_mixedSuspenseJournal_emitsTypeScopedAmounts() = runTest {
        val bank = accountDao.insertAccount(
            AccountEntity(
                name = "HDFC Bank",
                type = AccountType.ASSET,
                subType = AccountSubType.BANK
            )
        )
        val uncatExpense = accountDao.insertAccount(
            AccountEntity(
                name = "Uncategorized",
                type = AccountType.EXPENSE,
                subType = AccountSubType.EXPENSE_CATEGORY
            )
        )
        val uncatIncome = accountDao.insertAccount(
            AccountEntity(
                name = "Uncategorized Income",
                type = AccountType.INCOME,
                subType = AccountSubType.INCOME_CATEGORY
            )
        )
        val jId = ledgerDao.insertBalancedTransaction(
            JournalEntryEntity(
                timestamp = 5000L,
                description = "Mixed Suspense",
                sourceType = SourceType.STATEMENT_IMPORT
            ),
            listOf(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = uncatExpense,
                    amount = 150.0,
                    entryType = EntryType.DEBIT
                ),
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = bank,
                    amount = 100.0,
                    entryType = EntryType.CREDIT
                ),
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = uncatIncome,
                    amount = 50.0,
                    entryType = EntryType.CREDIT
                )
            )
        )

        val rows = ledgerDao.observeBankUncategorizedRows().first()
            .filter { it.journalId == jId }
        assertEquals(2, rows.size)
        val expenseRow = rows.first { it.isExpenseSuspense == 1 }
        val incomeRow = rows.first { it.isExpenseSuspense == 0 }
        assertEquals(150.0, expenseRow.amount, 0.001)
        assertEquals(50.0, incomeRow.amount, 0.001)
    }

    @Test
    fun observeLedgerCountForAccountInRange_countsDistinctJournalsWhenAccountHasTwoLegs() =
        runTest {
            val bank = accountDao.insertAccount(
                AccountEntity(
                    name = "Main Bank",
                    type = AccountType.ASSET,
                    subType = AccountSubType.BANK
                )
            )
            val food = accountDao.insertAccount(
                AccountEntity(
                    name = "Food",
                    type = AccountType.EXPENSE,
                    subType = AccountSubType.EXPENSE_CATEGORY
                )
            )
            ledgerDao.insertBalancedTransaction(
                JournalEntryEntity(timestamp = 2000L, description = "Self Adjustment"),
                listOf(
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = bank,
                        amount = 100.0,
                        entryType = EntryType.DEBIT
                    ),
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = bank,
                        amount = 100.0,
                        entryType = EntryType.CREDIT
                    )
                )
            )
            ledgerDao.insertBalancedTransaction(
                JournalEntryEntity(timestamp = 2500L, description = "Lunch"),
                listOf(
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = food,
                        amount = 50.0,
                        entryType = EntryType.DEBIT
                    ),
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = bank,
                        amount = 50.0,
                        entryType = EntryType.CREDIT
                    )
                )
            )
            ledgerDao.insertBalancedTransaction(
                JournalEntryEntity(timestamp = 9000L, description = "Out of range"),
                listOf(
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = food,
                        amount = 25.0,
                        entryType = EntryType.DEBIT
                    ),
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = bank,
                        amount = 25.0,
                        entryType = EntryType.CREDIT
                    )
                )
            )

            val count = ledgerDao.observeLedgerCountForAccountInRange(bank, 1000L, 5000L).first()
            assertEquals(2, count)
        }
}
