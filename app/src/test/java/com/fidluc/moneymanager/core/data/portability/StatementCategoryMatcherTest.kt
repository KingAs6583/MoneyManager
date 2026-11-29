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
        val (foodId, foodName) = StatementCategoryMatcher.matchCategory(
            description = "UPI/SWIGGY BANGALORE",
            isCredit = false,
            expenseCategories = expenseCategories,
            incomeCategories = incomeCategories,
            fallbackExpenseId = 12L,
            fallbackIncomeId = 21L
        )
        assertEquals(10L, foodId)
        assertEquals("Food & Dining", foodName)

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
}
