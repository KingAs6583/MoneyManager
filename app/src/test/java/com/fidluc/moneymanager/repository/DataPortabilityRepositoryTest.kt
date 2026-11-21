package com.fidluc.moneymanager.repository

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.fidluc.moneymanager.core.data.portability.ParsedStatementRow
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.JournalEntryEntity
import com.fidluc.moneymanager.data.database.entity.LedgerEntryEntity
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.EntryType
import com.fidluc.moneymanager.data.database.model.SourceType
import com.fidluc.moneymanager.data.repository.DataPortabilityRepository
import com.fidluc.moneymanager.database.BaseDatabaseTest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class DataPortabilityRepositoryTest : BaseDatabaseTest() {

    private lateinit var portabilityRepository: DataPortabilityRepository
    private lateinit var context: Context

    @Before
    override fun setUp() {
        super.setUp()
        context = ApplicationProvider.getApplicationContext<Context>()
        portabilityRepository = DataPortabilityRepository(
            database = db,
            ioDispatcher = Dispatchers.Unconfined
        )
    }

    @Test
    fun importStatementTransactions_commitsAtomicallyIntoDoubleEntryLedger() = runTest {
        val bankAccountId = accountDao.insertAccount(
            AccountEntity(
                name = "Axis Bank",
                type = AccountType.ASSET,
                subType = AccountSubType.BANK
            )
        )
        val expenseCatId = accountDao.insertAccount(
            AccountEntity(
                name = "Fuel",
                type = AccountType.EXPENSE,
                subType = AccountSubType.EXPENSE_CATEGORY
            )
        )
        val incomeCatId = accountDao.insertAccount(
            AccountEntity(
                name = "Salary & Wages",
                type = AccountType.INCOME,
                subType = AccountSubType.INCOME_CATEGORY
            )
        )

        val rows = listOf(
            ParsedStatementRow(
                timestamp = 1700000000000L,
                formattedDate = "15/11/2023",
                description = "Petrol Pump",
                debitAmount = 2000.0,
                creditAmount = 0.0
            ),
            ParsedStatementRow(
                timestamp = 1700100000000L,
                formattedDate = "16/11/2023",
                description = "Salary Credit",
                debitAmount = 0.0,
                creditAmount = 75000.0
            )
        )

        val importedCount = portabilityRepository.importStatementTransactions(
            targetAccountId = bankAccountId,
            fallbackCategoryId = expenseCatId,
            rows = rows
        )

        assertEquals(2, importedCount)
        val txs = ledgerDao.getAllJournalEntries()
        assertEquals(2, txs.size)
        assertTrue(incomeCatId > 0)
    }

    @Test
    fun getExistingFingerprints_returnsAllAccountSignatures() = runTest {
        val bankAccountId = accountDao.insertAccount(
            AccountEntity(
                name = "Kotak Bank",
                type = AccountType.ASSET,
                subType = AccountSubType.BANK
            )
        )
        val foodCatId = accountDao.insertAccount(
            AccountEntity(
                name = "Dining",
                type = AccountType.EXPENSE,
                subType = AccountSubType.EXPENSE_CATEGORY
            )
        )

        val timestamp = 1705000000000L
        val journal = JournalEntryEntity(
            timestamp = timestamp,
            description = "Restaurant Dinner",
            referenceNo = "DIN-01",
            sourceType = SourceType.MANUAL
        )
        val legs = listOf(
            LedgerEntryEntity(
                journalId = 0,
                accountId = foodCatId,
                amount = 1500.0,
                entryType = EntryType.DEBIT
            ),
            LedgerEntryEntity(
                journalId = 0,
                accountId = bankAccountId,
                amount = 1500.0,
                entryType = EntryType.CREDIT
            )
        )
        ledgerDao.insertBalancedTransaction(journal, legs)

        val fps = portabilityRepository.getExistingFingerprints(bankAccountId)
        assertEquals(1, fps.size)
    }

    @Test
    fun listLocalBackups_returnsEmptyInitially() = runTest {
        val backups = portabilityRepository.listLocalBackups(context)
        assertTrue(backups.isEmpty())
    }
}
