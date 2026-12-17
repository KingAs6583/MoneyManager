package com.fidluc.moneymanager.database

import com.fidluc.moneymanager.core.utils.LocaleCurrencyHelper
import com.fidluc.moneymanager.data.database.DefaultDataSeeder
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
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

        // 3. Verify Default Liquid Asset is Cash Wallet only (No Primary Bank Account forced)
        val cash = accountDao.getAccountByName("Cash Wallet") ?: accountDao.getAccountById(7L)
        assertNotNull(cash)
        assertEquals(7L, cash!!.id)
        assertEquals(AccountSubType.CASH, cash.subType)

        val bankByName = accountDao.getAccountByName("Primary Bank Account")
        assertNull("No default Primary Bank Account should be forced upon the user", bankByName)
        val account10 = accountDao.getAccountById(10L)
        assertNull("Account ID 10 should be free for user-created bank accounts", account10)

        // 4. Verify Neutral Tax Accounts exist with fixed IDs
        val advanceTax = accountDao.getAccountById(8L)
        assertNotNull(advanceTax)
        assertEquals(AccountType.ASSET, advanceTax!!.type)
        assertEquals(AccountSubType.RECEIVABLE, advanceTax.subType)

        val withholdingTax = accountDao.getAccountById(9L)
        assertNotNull(withholdingTax)
        assertEquals(AccountType.ASSET, withholdingTax!!.type)
        assertEquals(AccountSubType.RECEIVABLE, withholdingTax.subType)

        val incomeTaxExpense = accountDao.getAccountById(11L)
        assertNotNull(incomeTaxExpense)
        assertEquals(AccountType.EXPENSE, incomeTaxExpense!!.type)
        assertEquals(AccountSubType.EXPENSE_CATEGORY, incomeTaxExpense.subType)
        assertEquals(55L, incomeTaxExpense.parentId)

        val loanInterest = accountDao.getAccountById(12L)
        assertNotNull(loanInterest)
        assertEquals(AccountType.EXPENSE, loanInterest!!.type)
        assertEquals(AccountSubType.EXPENSE_CATEGORY, loanInterest.subType)
        assertEquals(56L, loanInterest.parentId)

        // 4b. Verify grouped parent & starter subcategories (Utilities + Passive Income)
        assertEquals("Tax & Statutory", accountDao.getAccountById(55L)?.name)
        assertEquals("Finance & Debt", accountDao.getAccountById(56L)?.name)
        assertEquals("Investment & Passive Income", accountDao.getAccountById(57L)?.name)
        assertEquals(57L, accountDao.getAccountById(58L)?.parentId)
        assertEquals(57L, accountDao.getAccountById(59L)?.parentId)
        assertEquals(57L, accountDao.getAccountById(60L)?.parentId)
        assertEquals(5L, accountDao.getAccountById(61L)?.parentId)
        assertEquals(5L, accountDao.getAccountById(62L)?.parentId)
        assertEquals(5L, accountDao.getAccountById(63L)?.parentId)

        // 5. Verify Autoincrement Sequence is clean, contiguous, and zero-gap
        val newAccount = AccountEntity(
            name = "Test Savings Account",
            type = AccountType.ASSET,
            subType = AccountSubType.BANK,
            currency = "USD"
        )
        val insertedId = accountDao.insertAccount(newAccount)
        assertEquals(
            "Next autoincrement ID should be 64 for contiguous packing (no gaps), but was $insertedId",
            64L,
            insertedId
        )

        // 6. Verify Starter Templates exist in production defaults (all cash-safe, no bank dependency)
        val starterTemplates = transactionBookmarkDao.getAllBookmarks()
        assertEquals(3, starterTemplates.size)
        assertTrue(starterTemplates.any { it.transactionType == "EXPENSE" && it.title == "Cash Food & Dining" })
        assertTrue(starterTemplates.any { it.transactionType == "EXPENSE" && it.title == "Cash Groceries" })
        assertTrue(starterTemplates.any { it.transactionType == "INCOME" && it.title == "Cash Salary Receipt" })
    }

    @Test
    fun databaseSeeder_afterDefaultDataSeeder_seedsCleanlyWithoutCollision() = runBlocking {
        val sqliteDb = db.openHelper.writableDatabase
        DefaultDataSeeder.injectProductionDefaults(sqliteDb)

        // Run DatabaseSeeder - asserts zero constraint collision
        com.fidluc.moneymanager.data.database.DatabaseSeeder.seedDatabase(sqliteDb)

        val bankAfter = accountDao.getAccountById(10L)
        assertNotNull(bankAfter)
    }

    @Test
    fun renamingDefaultAccounts_preservesIdIntegrityForTaxAndCash() = runBlocking {
        val sqliteDb = db.openHelper.writableDatabase
        DefaultDataSeeder.injectProductionDefaults(sqliteDb, currencyCode = "USD")

        // User renames Cash Wallet to 'Everyday Physical Cash'
        val cash = accountDao.getAccountById(7L)!!
        accountDao.updateAccount(cash.copy(name = "Everyday Physical Cash"))

        // User renames Tax Withholding / Receivable to 'IRS W-2 Tax Withheld'
        val tax = accountDao.getAccountById(9L)!!
        accountDao.updateAccount(tax.copy(name = "IRS W-2 Tax Withheld"))

        // ID resolution succeeds regardless of user rename
        assertEquals("Everyday Physical Cash", accountDao.getAccountById(7L)?.name)
        assertEquals("IRS W-2 Tax Withheld", accountDao.getAccountById(9L)?.name)
    }

    @Test
    fun localeCurrencyHelper_resolvesStandardCurrenciesAndSymbolsAccurately() {
        assertEquals("$", LocaleCurrencyHelper.getSymbolForCurrencyCode("USD"))
        assertEquals("€", LocaleCurrencyHelper.getSymbolForCurrencyCode("EUR"))
        assertEquals("£", LocaleCurrencyHelper.getSymbolForCurrencyCode("GBP"))
        assertEquals("₹", LocaleCurrencyHelper.getSymbolForCurrencyCode("INR"))

        assertEquals("USD", LocaleCurrencyHelper.getCurrencyCodeForSymbol("$"))
        assertEquals("EUR", LocaleCurrencyHelper.getCurrencyCodeForSymbol("€"))
        assertEquals("GBP", LocaleCurrencyHelper.getCurrencyCodeForSymbol("£"))
        assertEquals("INR", LocaleCurrencyHelper.getCurrencyCodeForSymbol("₹"))
    }
}
