package com.fidluc.moneymanager.database

import com.fidluc.moneymanager.data.database.DefaultDataSeeder
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DefaultDataSeederTest : BaseDatabaseTest() {

    @Test
    fun injectProductionDefaults_populatesValidEnumsAndLocalizedCurrency() = runBlocking {
        val sqliteDb = db.openHelper.writableDatabase
        DefaultDataSeeder.injectProductionDefaults(sqliteDb, currencyCode = "USD")

        // 1. Verify Salary has valid INCOME_CATEGORY subtype (no silent fallback to EXPENSE)
        val salary = accountDao.getAccountByName("Salary & Wages") ?: accountDao.getAccountById(3L)
        assertNotNull(salary)
        assertEquals(AccountType.INCOME, salary!!.type)
        assertEquals(AccountSubType.INCOME_CATEGORY, salary.subType)
        assertEquals("USD", salary.currency)

        // 2. Verify Expense Categories have valid EXPENSE_CATEGORY subtype
        val food = accountDao.getAccountByName("Food & Dining") ?: accountDao.getAccountById(4L)
        assertNotNull(food)
        assertEquals(AccountType.EXPENSE, food!!.type)
        assertEquals(AccountSubType.EXPENSE_CATEGORY, food.subType)
        assertEquals("USD", food.currency)

        // 3. Verify Default Bank Account and Cash Account exist
        val bank =
            accountDao.getAccountByName("Primary Bank Account") ?: accountDao.getAccountById(10L)
        assertNotNull(bank)
        assertEquals(10L, bank!!.id)
        assertEquals(AccountType.ASSET, bank.type)
        assertEquals(AccountSubType.BANK, bank.subType)
        assertEquals("USD", bank.currency)

        val cash = accountDao.getAccountByName("Cash Wallet") ?: accountDao.getAccountById(7L)
        assertNotNull(cash)
        assertEquals(7L, cash!!.id)
        assertEquals(AccountSubType.CASH, cash.subType)

        // 4. Verify Neutral Tax Accounts exist with fixed IDs
        val advanceTax = accountDao.getAccountById(8L)
        assertNotNull(advanceTax)
        assertEquals(AccountType.ASSET, advanceTax!!.type)
        assertEquals(AccountSubType.RECEIVABLE, advanceTax.subType)

        val withholdingTax = accountDao.getAccountById(9L)
        assertNotNull(withholdingTax)
        assertEquals(AccountType.ASSET, withholdingTax!!.type)
        assertEquals(AccountSubType.RECEIVABLE, withholdingTax.subType)

        val incomeTaxExpense = accountDao.getAccountById(50L)
        assertNotNull(incomeTaxExpense)
        assertEquals(AccountType.EXPENSE, incomeTaxExpense!!.type)
        assertEquals(AccountSubType.EXPENSE_CATEGORY, incomeTaxExpense.subType)

        // 4. Verify Autoincrement Sequence to avoid ID collision
        val newAccount = AccountEntity(
            name = "Test Savings Account",
            type = AccountType.ASSET,
            subType = AccountSubType.BANK,
            currency = "USD"
        )
        val insertedId = accountDao.insertAccount(newAccount)
        assertTrue(
            "Next autoincrement ID should be > 50 to prevent collision, but was $insertedId",
            insertedId > 50
        )
    }

    @Test
    fun databaseSeeder_afterDefaultDataSeeder_replacesAccount10WithoutCollision() = runBlocking {
        val sqliteDb = db.openHelper.writableDatabase
        DefaultDataSeeder.injectProductionDefaults(sqliteDb)

        val bankBefore = accountDao.getAccountByName("Primary Bank Account")
        assertNotNull(bankBefore)
        assertEquals(10L, bankBefore!!.id)

        // Run DatabaseSeeder - asserts zero UNIQUE constraint collision on Account ID 10
        com.fidluc.moneymanager.data.database.DatabaseSeeder.seedDatabase(sqliteDb)

        val bankAfter = accountDao.getAccountById(10L)
        assertNotNull(bankAfter)
        assertEquals("HDFC Salary Bank", bankAfter!!.name)
    }

    @Test
    fun renamingDefaultAccounts_preservesIdIntegrityForTaxAndBanking() = runBlocking {
        val sqliteDb = db.openHelper.writableDatabase
        DefaultDataSeeder.injectProductionDefaults(sqliteDb, currencyCode = "USD")

        // User renames Primary Bank Account to 'Chase Premier Checking'
        val bank = accountDao.getAccountById(10L)!!
        accountDao.updateAccount(bank.copy(name = "Chase Premier Checking"))

        // User renames Tax Withholding / Receivable to 'IRS W-2 Tax Withheld'
        val tax = accountDao.getAccountById(9L)!!
        accountDao.updateAccount(tax.copy(name = "IRS W-2 Tax Withheld"))

        // ID resolution succeeds regardless of user rename
        assertEquals("Chase Premier Checking", accountDao.getAccountById(10L)?.name)
        assertEquals("IRS W-2 Tax Withheld", accountDao.getAccountById(9L)?.name)
    }
}
