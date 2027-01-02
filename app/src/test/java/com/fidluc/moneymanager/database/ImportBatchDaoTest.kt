package com.fidluc.moneymanager.database

import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.ImportBatchEntity
import com.fidluc.moneymanager.data.database.entity.JournalEntryEntity
import com.fidluc.moneymanager.data.database.entity.LedgerEntryEntity
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.EntryType
import com.fidluc.moneymanager.data.database.model.ImportStatus
import com.fidluc.moneymanager.data.database.model.SourceType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Tests for ImportBatchDao covering statement file import batch tracking,
 * and atomic one-tap rollback of imported journal transactions, ledger legs, and FTS indexes.
 */
class ImportBatchDaoTest : BaseDatabaseTest() {

    @Test
    fun importBatch_atomicRollbackWipesAllImportedEntriesAndUpdatesStatus() = runTest {
        val bankId = accountDao.insertAccount(
            AccountEntity(
                name = "Import Bank",
                type = AccountType.ASSET,
                subType = AccountSubType.BANK
            )
        )
        val expenseId = accountDao.insertAccount(
            AccountEntity(
                name = "Import Expense",
                type = AccountType.EXPENSE,
                subType = AccountSubType.EXPENSE_CATEGORY
            )
        )

        // 1. Record an import batch
        val batchId = importBatchDao.insertBatch(
            ImportBatchEntity(
                fileName = "hdfc_oct_statement.csv",
                sourceName = "HDFC Bank Statement",
                importedAt = 1000L,
                rowCount = 2,
                status = ImportStatus.SUCCESS,
                rawConfigJson = "{\"dateCol\":0,\"descCol\":1,\"amountCol\":2}"
            )
        )
        assertTrue(batchId > 0)

        // 2. Insert 2 transactions tagged with this batchId
        val j1 = ledgerDao.insertBalancedTransaction(
            JournalEntryEntity(
                timestamp = 1100L,
                description = "Uber Ride October",
                sourceType = SourceType.STATEMENT_IMPORT,
                importBatchId = batchId
            ),
            listOf(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = expenseId,
                    amount = 350.0,
                    entryType = EntryType.DEBIT
                ),
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = bankId,
                    amount = 350.0,
                    entryType = EntryType.CREDIT
                )
            )
        )

        val j2 = ledgerDao.insertBalancedTransaction(
            JournalEntryEntity(
                timestamp = 1200L,
                description = "Amazon Shopping October",
                sourceType = SourceType.STATEMENT_IMPORT,
                importBatchId = batchId
            ),
            listOf(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = expenseId,
                    amount = 1200.0,
                    entryType = EntryType.DEBIT
                ),
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = bankId,
                    amount = 1200.0,
                    entryType = EntryType.CREDIT
                )
            )
        )

        // Verify transactions and FTS search exist
        assertEquals(2, ledgerDao.observeRecentTransactions().first().size)
        assertEquals(1, ledgerDao.searchTransactions("Uber*").first().size)
        assertEquals(1, ledgerDao.searchTransactions("Amazon*").first().size)

        // 3. User notices a mistake and triggers one-tap rollback
        importBatchDao.rollbackImportBatch(batchId)

        // Verify: all transactions for that batch are deleted
        val recentTx = ledgerDao.observeRecentTransactions().first()
        assertTrue(recentTx.isEmpty())

        // Verify: FTS entries are removed
        assertTrue(ledgerDao.searchTransactions("Uber*").first().isEmpty())
        assertTrue(ledgerDao.searchTransactions("Amazon*").first().isEmpty())

        // Verify: Batch status is marked REVERTED
        val batch = importBatchDao.getBatchById(batchId)
        assertNotNull(batch)
        assertEquals(ImportStatus.REVERTED, batch!!.status)
    }
}
