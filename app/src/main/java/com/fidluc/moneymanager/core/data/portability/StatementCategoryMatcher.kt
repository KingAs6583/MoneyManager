package com.fidluc.moneymanager.core.data.portability

import com.fidluc.moneymanager.data.database.entity.AccountEntity
import java.util.Locale

/**
 * Lightweight offline rule-based category matcher for bank statement descriptions.
 * Matches merchant keywords and category names against active user categories.
 */
object StatementCategoryMatcher {

    private data class KeywordRule(
        val keywords: List<String>,
        val categoryHints: List<String>
    )

    private val expenseRules = listOf(
        KeywordRule(
            keywords = listOf(
                "restaurant",
                "cafe",
                "coffee",
                "pizza",
                "bakery",
                "dining",
                "food",
                "bistro"
            ),
            categoryHints = listOf("food", "dining", "restaurant", "eat")
        ),
        KeywordRule(
            keywords = listOf(
                "supermarket",
                "grocery",
                "groceries",
                "mart",
                "hypermarket",
                "produce"
            ),
            categoryHints = listOf("grocer", "food", "household")
        ),
        KeywordRule(
            keywords = listOf(
                "cab",
                "taxi",
                "metro",
                "rail",
                "train",
                "petrol",
                "diesel",
                "fuel",
                "toll",
                "airline",
                "flight",
                "transit"
            ),
            categoryHints = listOf("transport", "travel", "commute", "fuel")
        ),
        KeywordRule(
            keywords = listOf(
                "shopping",
                "retail",
                "store",
                "apparel",
                "clothing",
                "furniture",
                "ecommerce"
            ),
            categoryHints = listOf("shopping", "lifestyle", "cloth")
        ),
        KeywordRule(
            keywords = listOf(
                "telecom",
                "mobile",
                "electricity",
                "power",
                "gas",
                "water",
                "broadband",
                "internet",
                "bill",
                "recharge"
            ),
            categoryHints = listOf("utilit", "bill", "internet", "phone", "electric")
        ),
        KeywordRule(
            keywords = listOf("rent", "society", "maintenance", "housing"),
            categoryHints = listOf("rent", "housing", "home")
        ),
        KeywordRule(
            keywords = listOf(
                "streaming",
                "music",
                "cinema",
                "movie",
                "ticket",
                "subscription",
                "gaming"
            ),
            categoryHints = listOf("entertain", "subscrip", "media")
        ),
        KeywordRule(
            keywords = listOf(
                "hospital",
                "clinic",
                "pharmacy",
                "doctor",
                "diagnostic",
                "medical"
            ),
            categoryHints = listOf("health", "medical", "medic")
        ),
        KeywordRule(
            keywords = listOf("emi", "loan", "insurance"),
            categoryHints = listOf("emi", "loan", "debt", "insur")
        )
    )

    private val incomeRules = listOf(
        KeywordRule(
            keywords = listOf("salary", "payroll", "stipend", "wages"),
            categoryHints = listOf("salary", "payroll", "income")
        ),
        KeywordRule(
            keywords = listOf("dividend", "int.pd", "interest", "fd int", "savings int"),
            categoryHints = listOf("dividend", "interest", "invest")
        ),
        KeywordRule(
            keywords = listOf("refund", "cashback", "reversal"),
            categoryHints = listOf("refund", "cashback", "other")
        )
    )

    fun matchCategory(
        description: String,
        isCredit: Boolean,
        expenseCategories: List<AccountEntity>,
        incomeCategories: List<AccountEntity>,
        fallbackExpenseId: Long,
        fallbackIncomeId: Long
    ): Pair<Long?, String> {
        val pool = if (isCredit) incomeCategories else expenseCategories
        val fallbackId = if (isCredit) fallbackIncomeId else fallbackExpenseId
        val validFallbackId = fallbackId.takeIf { it > 0L }
        val fallbackName = validFallbackId?.let { id -> pool.firstOrNull { it.id == id }?.name }
            ?: if (isCredit) "Income" else "Uncategorized"

        if (pool.isEmpty()) return validFallbackId to fallbackName

        val normalized = description.lowercase(Locale.ROOT)

        // 1. Direct category name containment
        val directMatch = pool.firstOrNull { cat ->
            cat.name.length >= 3 && normalized.contains(cat.name.lowercase(Locale.ROOT))
        }
        if (directMatch != null) return directMatch.id to directMatch.name

        // 2. Keyword rule lookup
        val rules = if (isCredit) incomeRules else expenseRules
        for (rule in rules) {
            if (rule.keywords.any { normalized.contains(it) }) {
                val matched = pool.firstOrNull { cat ->
                    val catLower = cat.name.lowercase(Locale.ROOT)
                    rule.categoryHints.any { hint -> catLower.contains(hint) }
                }
                if (matched != null) return matched.id to matched.name
            }
        }

        return validFallbackId to fallbackName
    }

    fun applyAutoCategorization(
        preview: StatementImportPreview,
        expenseCategories: List<AccountEntity>,
        incomeCategories: List<AccountEntity>,
        fallbackExpenseId: Long,
        fallbackIncomeId: Long
    ): StatementImportPreview {
        val enrichedRows = preview.validRows.map { row ->
            val isCredit = row.creditAmount > 0.0 && row.debitAmount == 0.0
            val (catId, catName) = matchCategory(
                description = row.description,
                isCredit = isCredit,
                expenseCategories = expenseCategories,
                incomeCategories = incomeCategories,
                fallbackExpenseId = fallbackExpenseId,
                fallbackIncomeId = fallbackIncomeId
            )
            row.copy(
                suggestedCategoryId = catId,
                suggestedCategoryName = catName
            )
        }
        return preview.copy(validRows = enrichedRows)
    }
}
