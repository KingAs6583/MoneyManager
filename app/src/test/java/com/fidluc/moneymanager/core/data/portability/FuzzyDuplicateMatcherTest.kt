package com.fidluc.moneymanager.core.data.portability

import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.MerchantRuleEntity
import com.fidluc.moneymanager.data.database.entity.StagedDuplicateStatus
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FuzzyDuplicateMatcherTest {

    @Test
    fun matchCandidate_exactAndFuzzyDuplicates_flaggedProperly() {
        val baseTs = 1_760_000_000_000L
        val oneDayLater = baseTs + 24L * 60L * 60L * 1000L
        val existing = listOf(
            ExistingLedgerCandidate(
                journalId = 42L,
                timestamp = baseTs,
                amount = 450.0,
                description = "UPI/SWIGGY ORDER BANGALORE",
                fingerprint = "fp-exact"
            )
        )
        val byFp = existing.associateBy { it.fingerprint }

        val exact = FuzzyDuplicateMatcher.matchCandidate(
            timestamp = baseTs,
            amount = 450.0,
            description = "UPI/SWIGGY ORDER BANGALORE",
            fingerprint = "fp-exact",
            existingByFingerprint = byFp,
            existingWindow = existing
        )
        assertEquals(StagedDuplicateStatus.EXACT_DUPLICATE, exact.status)
        assertEquals(42L, exact.matchedJournalId)

        val fuzzy = FuzzyDuplicateMatcher.matchCandidate(
            timestamp = oneDayLater,
            amount = 450.0,
            description = "SWIGGY ORDER BANGALORE 998877",
            fingerprint = "fp-different",
            existingByFingerprint = byFp,
            existingWindow = existing
        )
        assertEquals(StagedDuplicateStatus.POSSIBLE_DUPLICATE, fuzzy.status)
        assertEquals(42L, fuzzy.matchedJournalId)
    }

    @Test
    fun learnedMerchantRule_takesPriorityOverStaticKeywords_andNullForUnrecognized() {
        val dining = AccountEntity(
            id = 10L,
            name = "Food & Dining",
            type = AccountType.EXPENSE,
            subType = AccountSubType.EXPENSE_CATEGORY
        )
        val business = AccountEntity(
            id = 11L,
            name = "Client Meals",
            type = AccountType.EXPENSE,
            subType = AccountSubType.EXPENSE_CATEGORY
        )
        val rule = MerchantRuleEntity(
            normalizedPattern = StatementCategoryMatcher.extractMerchantPattern("UPI/SWIGGY/998877"),
            categoryId = 11L,
            isExpense = true
        )

        val (catId, catName) = StatementCategoryMatcher.matchCategory(
            description = "UPI/SWIGGY/112233",
            isCredit = false,
            expenseCategories = listOf(dining, business),
            incomeCategories = emptyList(),
            fallbackExpenseId = 10L,
            fallbackIncomeId = 0L,
            learnedRules = listOf(rule),
            allowUnrecognizedNull = true
        )
        assertEquals(11L, catId)
        assertEquals("Client Meals", catName)

        val (unknownId, unknownName) = StatementCategoryMatcher.matchCategory(
            description = "RANDOM UNKNOWN VENDOR XYZ",
            isCredit = false,
            expenseCategories = listOf(dining, business),
            incomeCategories = emptyList(),
            fallbackExpenseId = 10L,
            fallbackIncomeId = 0L,
            learnedRules = listOf(rule),
            allowUnrecognizedNull = true
        )
        assertNull(unknownId)
        assertEquals("Uncategorized", unknownName)
    }
}
