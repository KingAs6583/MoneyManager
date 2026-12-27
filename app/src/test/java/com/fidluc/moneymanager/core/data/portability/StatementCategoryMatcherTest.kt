package com.fidluc.moneymanager.core.data.portability

import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import org.junit.Assert.assertEquals
import org.junit.Test

class StatementCategoryMatcherTest {

    private val expenseCategories = listOf(
        AccountEntity(
            id = 10L,
            name = "Food & Dining",
            type = AccountType.EXPENSE,
            subType = AccountSubType.EXPENSE_CATEGORY
        ),
        AccountEntity(
            id = 11L,
            name = "Transport",
            type = AccountType.EXPENSE,
            subType = AccountSubType.EXPENSE_CATEGORY
        ),
        AccountEntity(
            id = 12L,
            name = "Miscellaneous",
            type = AccountType.EXPENSE,
            subType = AccountSubType.EXPENSE_CATEGORY
        )
    )

    private val incomeCategories = listOf(
        AccountEntity(
            id = 20L,
            name = "Salary",
            type = AccountType.INCOME,
            subType = AccountSubType.INCOME_CATEGORY
        ),
        AccountEntity(
            id = 21L,
            name = "Other Income",
            type = AccountType.INCOME,
            subType = AccountSubType.INCOME_CATEGORY
        )
    )

    @Test
    fun matchCategory_merchantKeywords_resolveExpectedCategories() {
        val (transportId, transportName) = StatementCategoryMatcher.matchCategory(
            description = "UPI/PETROL PUMP STATION",
            isCredit = false,
            expenseCategories = expenseCategories,
            incomeCategories = incomeCategories,
            fallbackExpenseId = 12L,
            fallbackIncomeId = 21L
        )
        assertEquals(11L, transportId)
        assertEquals("Transport", transportName)

        val (salaryId, salaryName) = StatementCategoryMatcher.matchCategory(
            description = "NEFT SALARY NOV 2026",
            isCredit = true,
            expenseCategories = expenseCategories,
            incomeCategories = incomeCategories,
            fallbackExpenseId = 12L,
            fallbackIncomeId = 21L
        )
        assertEquals(20L, salaryId)
        assertEquals("Salary", salaryName)
    }

    @Test
    fun matchCategory_unknownDescription_usesFallback() {
        val (id, name) = StatementCategoryMatcher.matchCategory(
            description = "UNKNOWN VENDOR 9981",
            isCredit = false,
            expenseCategories = expenseCategories,
            incomeCategories = incomeCategories,
            fallbackExpenseId = 12L,
            fallbackIncomeId = 21L
        )
        assertEquals(12L, id)
        assertEquals("Miscellaneous", name)
    }

    @Test
    fun matchCategory_tier2UserCategoryToken_andAmbiguityAndExclusions() {
        val customExpenses = expenseCategories + listOf(
            AccountEntity(
                id = 13L,
                name = "Swiggy",
                type = AccountType.EXPENSE,
                subType = AccountSubType.EXPENSE_CATEGORY
            ),
            AccountEntity(
                id = 14L,
                name = "Home Rent",
                type = AccountType.EXPENSE,
                subType = AccountSubType.EXPENSE_CATEGORY
            ),
            AccountEntity(
                id = 15L,
                name = "Home Maintenance",
                type = AccountType.EXPENSE,
                subType = AccountSubType.EXPENSE_CATEGORY
            ),
            AccountEntity(
                id = 16L,
                name = "Uncategorized",
                type = AccountType.EXPENSE,
                subType = AccountSubType.EXPENSE_CATEGORY
            )
        )
        val loans = listOf(
            AccountEntity(
                id = 30L,
                name = "HDFC Car Loan",
                type = AccountType.LIABILITY,
                subType = AccountSubType.LOAN
            ),
            AccountEntity(
                id = 31L,
                name = "Ramesh Personal",
                type = AccountType.LIABILITY,
                subType = AccountSubType.PAYABLE
            )
        )
        val brokerages = listOf(
            AccountEntity(
                id = 40L,
                name = "Zerodha",
                type = AccountType.ASSET,
                subType = AccountSubType.BROKERAGE
            ),
            AccountEntity(
                id = 41L,
                name = "Trading Asset: RELIANCE",
                type = AccountType.ASSET,
                subType = AccountSubType.BROKERAGE
            )
        )
        val cashAcc = AccountEntity(
            id = 50L,
            name = "Cash Wallet",
            type = AccountType.ASSET,
            subType = AccountSubType.CASH
        )

        // Unique user category token matches without prior MerchantRule
        val (swiggyId, swiggyName) = StatementCategoryMatcher.matchCategory(
            description = "UPI-SWIGGY-ICIC-UPI",
            isCredit = false,
            expenseCategories = customExpenses,
            incomeCategories = incomeCategories,
            fallbackExpenseId = 12L,
            fallbackIncomeId = 21L,
            allowUnrecognizedNull = true
        )
        assertEquals(13L, swiggyId)
        assertEquals("Swiggy", swiggyName)

        // Ambiguous token ("Home") is skipped
        val (homeId, _) = StatementCategoryMatcher.matchCategory(
            description = "UPI-HOME DECOR-UPI",
            isCredit = false,
            expenseCategories = customExpenses,
            incomeCategories = incomeCategories,
            fallbackExpenseId = 12L,
            fallbackIncomeId = 21L,
            allowUnrecognizedNull = true
        )
        assertEquals(null, homeId)

        // Formal loan matches, personal PAYABLE excluded, individual stock excluded, brokerage matches
        val (loanId, loanName) = StatementCategoryMatcher.matchCategory(
            description = "ACH-HDFC CAR-EMI",
            isCredit = false,
            expenseCategories = customExpenses,
            incomeCategories = incomeCategories,
            fallbackExpenseId = 12L,
            fallbackIncomeId = 21L,
            allowUnrecognizedNull = true,
            formalLoans = loans
        )
        assertEquals(30L, loanId)
        assertEquals("Transfer: HDFC Car Loan", loanName)

        val (personalId, _) = StatementCategoryMatcher.matchCategory(
            description = "UPI-RAMESH-UPI",
            isCredit = false,
            expenseCategories = customExpenses,
            incomeCategories = incomeCategories,
            fallbackExpenseId = 12L,
            fallbackIncomeId = 21L,
            allowUnrecognizedNull = true,
            formalLoans = loans
        )
        assertEquals(null, personalId)

        val (brokId, brokName) = StatementCategoryMatcher.matchCategory(
            description = "UPI-ZERODHA-BROKING",
            isCredit = false,
            expenseCategories = customExpenses,
            incomeCategories = incomeCategories,
            fallbackExpenseId = 12L,
            fallbackIncomeId = 21L,
            allowUnrecognizedNull = true,
            brokerageAccounts = brokerages
        )
        assertEquals(40L, brokId)
        assertEquals("Transfer: Zerodha", brokName)

        val (stockId, _) = StatementCategoryMatcher.matchCategory(
            description = "UPI-RELIANCE-JIO",
            isCredit = false,
            expenseCategories = customExpenses,
            incomeCategories = incomeCategories,
            fallbackExpenseId = 12L,
            fallbackIncomeId = 21L,
            allowUnrecognizedNull = true,
            brokerageAccounts = brokerages
        )
        assertEquals(null, stockId)

        // ATM withdrawal -> Cash Wallet transfer (even if an expense category named "Cash" exists)
        val expensesWithCashWord = customExpenses + AccountEntity(
            id = 99L,
            name = "Cash Expenses",
            type = AccountType.EXPENSE,
            subType = AccountSubType.EXPENSE_CATEGORY
        )
        val (atmId, atmName) = StatementCategoryMatcher.matchCategory(
            description = "ATW-AXIS BANK ATM-MUMBAI",
            isCredit = false,
            expenseCategories = expensesWithCashWord,
            incomeCategories = incomeCategories,
            fallbackExpenseId = 12L,
            fallbackIncomeId = 21L,
            allowUnrecognizedNull = true,
            primaryCashAccount = cashAcc
        )
        assertEquals(50L, atmId)
        assertEquals("Transfer: Cash Wallet", atmName)

        // ATM Fee should NOT be treated as a Cash Wallet transfer
        val (atmFeeId, _) = StatementCategoryMatcher.matchCategory(
            description = "ATM FEE OTHER BANK",
            isCredit = false,
            expenseCategories = expensesWithCashWord,
            incomeCategories = incomeCategories,
            fallbackExpenseId = 12L,
            fallbackIncomeId = 21L,
            allowUnrecognizedNull = true,
            primaryCashAccount = cashAcc
        )
        assertEquals(null, atmFeeId)
    }

    @Test
    fun matchCategory_usesConsistentLedgerHistory_andLearnedRuleOverridesHistory() {
        val historyMap = mapOf(
            ("corner bakery" to true) to 10L
        )
        val historyMatch = StatementCategoryMatcher.matchCategoryWithSource(
            description = "UPI/412345678901/CORNER BAKERY",
            isCredit = false,
            expenseCategories = expenseCategories,
            incomeCategories = incomeCategories,
            fallbackExpenseId = 12L,
            fallbackIncomeId = 21L,
            allowUnrecognizedNull = true,
            historyMap = historyMap
        )
        assertEquals(10L, historyMatch.categoryId)
        assertEquals("Food & Dining", historyMatch.categoryName)
        assertEquals(
            com.fidluc.moneymanager.data.database.model.StatementMatchSource.HISTORY,
            historyMatch.matchSource
        )

        val rule = com.fidluc.moneymanager.data.database.entity.MerchantRuleEntity(
            normalizedPattern = "corner bakery",
            categoryId = 11L,
            isExpense = true
        )
        val ruleOverride = StatementCategoryMatcher.matchCategoryWithSource(
            description = "UPI/CORNER BAKERY",
            isCredit = false,
            expenseCategories = expenseCategories,
            incomeCategories = incomeCategories,
            fallbackExpenseId = 12L,
            fallbackIncomeId = 21L,
            learnedRules = listOf(rule),
            allowUnrecognizedNull = true,
            historyMap = historyMap
        )
        assertEquals(11L, ruleOverride.categoryId)
        assertEquals(
            com.fidluc.moneymanager.data.database.model.StatementMatchSource.LEARNED_RULE,
            ruleOverride.matchSource
        )
    }
}
