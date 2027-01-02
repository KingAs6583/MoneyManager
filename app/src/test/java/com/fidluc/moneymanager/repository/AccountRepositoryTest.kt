package com.fidluc.moneymanager.repository

import com.fidluc.moneymanager.data.database.entity.JournalEntryEntity
import com.fidluc.moneymanager.data.database.entity.LedgerEntryEntity
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.EntryType
import com.fidluc.moneymanager.data.repository.AccountRepository
import com.fidluc.moneymanager.database.BaseDatabaseTest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class AccountRepositoryTest : BaseDatabaseTest() {

    private lateinit var accountRepository: AccountRepository

    @Before
    override fun setUp() {
        super.setUp()
        accountRepository = AccountRepository(
            accountDao = accountDao,
            ioDispatcher = Dispatchers.Unconfined
        )
    }

    @Test
    fun createAccount_standardizesNameAndRetrievesByIdAndName() = runTest {
        val id = accountRepository.createAccount(
            name = "  hdfc   savings  ",
            type = AccountType.ASSET,
            subType = AccountSubType.BANK,
            currency = "INR"
        )

        assertTrue(id > 0)
        val byId = accountRepository.getAccountById(id)
        assertNotNull(byId)
        assertEquals("Hdfc Savings", byId?.name)

        val byName = accountRepository.getAccountByName("Hdfc Savings")
        assertNotNull(byName)
        assertEquals(id, byName?.id)
    }

    @Test(expected = IllegalArgumentException::class)
    fun createAccount_duplicateNameThrowsIllegalArgumentException() = runTest {
        accountRepository.createAccount(
            name = "ICICI Bank",
            type = AccountType.ASSET,
            subType = AccountSubType.BANK
        )
        accountRepository.createAccount(
            name = "ICICI Bank",
            type = AccountType.ASSET,
            subType = AccountSubType.BANK
        )
    }

    @Test
    fun updateAccount_trimsNotesUpdatesTimestampAndRejectsDuplicateName() = runTest {
        val id1 = accountRepository.createAccount(
            name = "Cash Wallet",
            type = AccountType.ASSET,
            subType = AccountSubType.CASH
        )
        val id2 = accountRepository.createAccount(
            name = "Primary Bank",
            type = AccountType.ASSET,
            subType = AccountSubType.BANK
        )
        val first = accountRepository.getAccountById(id1)!!
        val originalUpdatedAt = first.updatedAt

        accountRepository.updateAccount(
            first.copy(name = "petty cash", notes = "  Office float  ")
        )
        val updated = accountRepository.getAccountById(id1)!!
        assertEquals("Petty Cash", updated.name)
        assertEquals("Office float", updated.notes)
        assertTrue(updated.updatedAt >= originalUpdatedAt)

        val second = accountRepository.getAccountById(id2)!!
        var threw = false
        try {
            accountRepository.updateAccount(second.copy(name = "Petty Cash"))
        } catch (_: IllegalArgumentException) {
            threw = true
        }
        assertTrue("Expected duplicate name update to throw IllegalArgumentException", threw)
    }

    @Test
    fun archiveAndRestoreAccount_archivesChildrenAndIsolatesStreams() = runTest {
        val parentId = accountRepository.createAccount(
            name = "Food",
            type = AccountType.EXPENSE,
            subType = AccountSubType.EXPENSE_CATEGORY
        )
        val childId = accountRepository.createAccount(
            name = "Groceries",
            type = AccountType.EXPENSE,
            subType = AccountSubType.EXPENSE_CATEGORY,
            parentId = parentId
        )

        val parent = accountRepository.getAccountById(parentId)!!
        accountRepository.archiveAccount(parent)

        assertTrue(accountRepository.observeAllActiveAccounts().first().isEmpty())
        val archived = accountRepository.observeArchivedAccounts().first()
        assertEquals(2, archived.size)
        assertEquals(2, accountRepository.observeAllAccountsIncludingArchived().first().size)

        accountRepository.restoreAccount(accountRepository.getAccountById(parentId)!!)
        val activeAfterRestore = accountRepository.observeAllActiveAccounts().first()
        assertEquals(2, activeAfterRestore.size)

        val childAfterRestore = accountRepository.getAccountById(childId)!!
        assertEquals(true, childAfterRestore.isActive)
    }

    @Test
    fun restoreChild_autoRestoresArchivedParentWithoutRestoringSiblings() = runTest {
        val parentId = accountRepository.createAccount(
            name = "Transport",
            type = AccountType.EXPENSE,
            subType = AccountSubType.EXPENSE_CATEGORY
        )
        val childAId = accountRepository.createAccount(
            name = "Fuel",
            type = AccountType.EXPENSE,
            subType = AccountSubType.EXPENSE_CATEGORY,
            parentId = parentId
        )
        val childBId = accountRepository.createAccount(
            name = "Tolls",
            type = AccountType.EXPENSE,
            subType = AccountSubType.EXPENSE_CATEGORY,
            parentId = parentId
        )

        accountRepository.archiveAccount(accountRepository.getAccountById(parentId)!!)
        accountRepository.restoreAccount(accountRepository.getAccountById(childAId)!!)

        assertEquals(true, accountRepository.getAccountById(parentId)!!.isActive)
        assertEquals(true, accountRepository.getAccountById(childAId)!!.isActive)
        assertEquals(false, accountRepository.getAccountById(childBId)!!.isActive)
    }

    @Test
    fun observeAccountsByTypeAndSubAccounts_filterCorrectly() = runTest {
        val bankId = accountRepository.createAccount(
            name = "Axis Bank",
            type = AccountType.ASSET,
            subType = AccountSubType.BANK
        )
        val foodId = accountRepository.createAccount(
            name = "Food",
            type = AccountType.EXPENSE,
            subType = AccountSubType.EXPENSE_CATEGORY
        )
        accountRepository.createAccount(
            name = "Dining Out",
            type = AccountType.EXPENSE,
            subType = AccountSubType.EXPENSE_CATEGORY,
            parentId = foodId
        )

        val assets = accountRepository.observeAccountsByType(AccountType.ASSET).first()
        assertEquals(1, assets.size)
        assertEquals(bankId, assets.first().id)

        val subs = accountRepository.observeSubAccounts(foodId).first()
        assertEquals(1, subs.size)
        assertEquals("Dining Out", subs.first().name)
        assertNull(accountRepository.getAccountById(9999L))
    }

    @Test
    fun observeHierarchicalTree_aggregatesParentAndChildBalances() = runTest {
        val parentId = accountRepository.createAccount(
            name = "Transport",
            type = AccountType.EXPENSE,
            subType = AccountSubType.EXPENSE_CATEGORY
        )
        val fuelId = accountRepository.createAccount(
            name = "Fuel",
            type = AccountType.EXPENSE,
            subType = AccountSubType.EXPENSE_CATEGORY,
            parentId = parentId
        )
        val bankId = accountRepository.createAccount(
            name = "HDFC Bank",
            type = AccountType.ASSET,
            subType = AccountSubType.BANK
        )

        // Post direct 500 to Transport and 1200 to Fuel
        ledgerDao.insertBalancedTransaction(
            JournalEntryEntity(description = "Transit pass", timestamp = 1_000L),
            listOf(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = parentId,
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
            JournalEntryEntity(description = "Petrol", timestamp = 2_000L),
            listOf(
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = fuelId,
                    amount = 1_200.0,
                    entryType = EntryType.DEBIT
                ),
                LedgerEntryEntity(
                    journalId = 0,
                    accountId = bankId,
                    amount = 1_200.0,
                    entryType = EntryType.CREDIT
                )
            )
        )

        val tree = accountRepository.observeHierarchicalTree(AccountType.EXPENSE).first()
        assertEquals(1, tree.size)
        val root = tree.first()
        assertEquals(parentId, root.accountId)
        assertEquals(500.0, root.directBalance, 0.001)
        assertEquals(1_700.0, root.groupTotalBalance, 0.001)
        assertEquals(1, root.children.size)
        assertEquals(1_200.0, root.children.first().directBalance, 0.001)
    }

    @Test
    fun getOrCreateAdvanceTaxAccount_createsOnceAndReusesExisting() = runTest {
        val first = accountRepository.getOrCreateAdvanceTaxAccount("INR")
        assertEquals("Advance / Estimated Tax", first.name)
        assertEquals(AccountType.ASSET, first.type)
        assertEquals(AccountSubType.RECEIVABLE, first.subType)

        val second = accountRepository.getOrCreateAdvanceTaxAccount("INR")
        assertEquals(first.id, second.id)
    }

    @Test
    fun getOrCreateAdvanceTaxAccount_reusesExistingAdvanceTaxName() = runTest {
        val existingId = accountRepository.createAccount(
            name = "Advance Tax",
            type = AccountType.ASSET,
            subType = AccountSubType.RECEIVABLE
        )

        val resolved = accountRepository.getOrCreateAdvanceTaxAccount("INR")
        assertEquals(existingId, resolved.id)
    }
}
