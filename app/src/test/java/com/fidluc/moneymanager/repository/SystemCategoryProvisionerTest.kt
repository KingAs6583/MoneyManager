package com.fidluc.moneymanager.repository

import com.fidluc.moneymanager.data.database.DefaultDataSeeder
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.repository.SystemCategoryProvisioner
import com.fidluc.moneymanager.database.BaseDatabaseTest
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class SystemCategoryProvisionerTest : BaseDatabaseTest() {

    @Test
    fun ensureSystemCategory_createsParentAndNestsChild() = runBlocking {
        val childId = SystemCategoryProvisioner.ensureSystemCategory(
            accountDao = accountDao,
            parentName = SystemCategoryProvisioner.PARENT_FINANCE_DEBT_EXPENSE,
            childName = "Bad Debt / Write-Off",
            type = AccountType.EXPENSE,
            subType = AccountSubType.EXPENSE_CATEGORY
        )

        val parent =
            accountDao.getAccountByName(SystemCategoryProvisioner.PARENT_FINANCE_DEBT_EXPENSE)
        val child = accountDao.getAccountById(childId)

        assertNotNull(parent)
        assertNotNull(child)
        assertNull(parent!!.parentId)
        assertEquals(parent.id, child!!.parentId)

        // Calling again reuses the exact same child ID without creating duplicates
        val secondId = SystemCategoryProvisioner.ensureSystemCategory(
            accountDao = accountDao,
            parentName = SystemCategoryProvisioner.PARENT_FINANCE_DEBT_EXPENSE,
            childName = "Bad Debt / Write-Off",
            type = AccountType.EXPENSE,
            subType = AccountSubType.EXPENSE_CATEGORY
        )
        assertEquals(childId, secondId)
    }

    @Test
    fun normalizeExistingSystemCategories_reParentsFlatSeededCategoriesWithoutChangingIds() =
        runBlocking {
            val sqliteDb = db.openHelper.writableDatabase
            DefaultDataSeeder.injectProductionDefaults(sqliteDb)

            val flatInterestId = accountDao.insertAccount(
                AccountEntity(
                    name = "Interest Expense",
                    type = AccountType.EXPENSE,
                    subType = AccountSubType.EXPENSE_CATEGORY,
                    parentId = null
                )
            )

            SystemCategoryProvisioner.normalizeExistingSystemCategories(accountDao)

            val financeParent =
                accountDao.getAccountByName(SystemCategoryProvisioner.PARENT_FINANCE_DEBT_EXPENSE)
            val taxParent =
                accountDao.getAccountByName(SystemCategoryProvisioner.PARENT_TAX_STATUTORY_EXPENSE)
            val loanInterestDefault = accountDao.getAccountById(12L)
            val incomeTaxDefault = accountDao.getAccountById(11L)
            val interestExpense = accountDao.getAccountById(flatInterestId)

            assertNotNull(financeParent)
            assertNotNull(taxParent)
            assertEquals(financeParent!!.id, loanInterestDefault?.parentId)
            assertEquals(financeParent.id, interestExpense?.parentId)
            assertEquals(taxParent!!.id, incomeTaxDefault?.parentId)

            // Unused system categories (e.g., Bad Debt Recovery) should not be created eagerly
            assertNull(accountDao.getAccountByName("Bad Debt Recovery"))
        }

    @Test
    fun normalizeExistingSystemCategories_preservesArchivedState() = runBlocking {
        val archivedParentId = accountDao.insertAccount(
            AccountEntity(
                name = SystemCategoryProvisioner.PARENT_FINANCE_DEBT_EXPENSE,
                type = AccountType.EXPENSE,
                subType = AccountSubType.EXPENSE_CATEGORY,
                parentId = null,
                isActive = false
            )
        )
        val archivedChildId = accountDao.insertAccount(
            AccountEntity(
                name = "Interest Expense",
                type = AccountType.EXPENSE,
                subType = AccountSubType.EXPENSE_CATEGORY,
                parentId = null,
                isActive = false
            )
        )

        SystemCategoryProvisioner.normalizeExistingSystemCategories(accountDao)

        val parent = accountDao.getAccountById(archivedParentId)
        val child = accountDao.getAccountById(archivedChildId)
        assertEquals(false, parent?.isActive)
        assertEquals(false, child?.isActive)
        assertEquals(archivedParentId, child?.parentId)
    }
}
