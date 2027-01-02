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

    @Test
    fun calendarDayDeduplicator_ledgerMatchWithoutDescriptionIsExact_sandboxMatchIsPossible() {
        val ts = 1720000000000L
        val ledger = listOf(
            CalendarCandidate(
                journalId = 101L,
                stagedId = null,
                timestamp = ts,
                amount = 250.0,
                isDebit = true,
                description = "Coffee",
                fingerprint = "fp-ledger-coffee"
            )
        )
        val sandbox = listOf(
            CalendarCandidate(
                journalId = null,
                stagedId = 202L,
                timestamp = ts,
                amount = 500.0,
                isDebit = true,
                description = "UPI/UBER/999",
                fingerprint = "fp-sandbox-uber"
            )
        )
        val index = CalendarDayDeduplicator.DedupIndex(
            ledgerCandidates = ledger,
            pendingSandboxCandidates = sandbox
        )

        val ledgerMatch = index.matchRow(
            timestamp = ts + 60_000L,
            amount = 250.0,
            isDebit = true,
            description = "UPI-STARBUCKS-887766",
            fingerprint = "fp-stmt-starbucks"
        )
        assertEquals(StagedDuplicateStatus.EXACT_DUPLICATE, ledgerMatch.status)
        assertEquals(101L, ledgerMatch.matchedJournalId)

        val sandboxDifferentDesc = index.matchRow(
            timestamp = ts + 120_000L,
            amount = 500.0,
            isDebit = true,
            description = "UPI/ZOMATO/444",
            fingerprint = "fp-stmt-zomato"
        )
        assertEquals(StagedDuplicateStatus.NONE, sandboxDifferentDesc.status)

        val sandboxSameMerchantNewRef = index.matchRow(
            timestamp = ts + 180_000L,
            amount = 500.0,
            isDebit = true,
            description = "UPI/UBER/888",
            fingerprint = "fp-stmt-uber-2"
        )
        assertEquals(StagedDuplicateStatus.POSSIBLE_DUPLICATE, sandboxSameMerchantNewRef.status)
    }

    @Test
    fun learnedMerchantRule_withSlashOrHyphenNormalized_matchesRawNarration() {
        val dining = AccountEntity(
            id = 10L,
            name = "Food & Dining",
            type = AccountType.EXPENSE,
            subType = AccountSubType.EXPENSE_CATEGORY
        )
        val rule = MerchantRuleEntity(
            normalizedPattern = "upi swiggy",
            categoryId = 10L,
            isExpense = true
        )
        val (catId, _) = StatementCategoryMatcher.matchCategory(
            description = "UPI/SWIGGY-ORDER123",
            isCredit = false,
            expenseCategories = listOf(dining),
            incomeCategories = emptyList(),
            fallbackExpenseId = 0L,
            fallbackIncomeId = 0L,
            learnedRules = listOf(rule),
            allowUnrecognizedNull = true
        )
        assertEquals(10L, catId)
    }

    @Test
    fun matchCandidate_transferLegWithConflictingRefAndDisjointNarration_preservesPossibleDuplicate() {
        val baseTs = 1_760_000_000_000L
        val transferCandidate = ExistingLedgerCandidate(
            journalId = 99L,
            timestamp = baseTs,
            amount = 5000.0,
            description = "Transfer Union to ICICI",
            fingerprint = "fp-union-transfer",
            isDebit = false,
            referenceNo = "REF-111111",
            isTransferLeg = true
        )
        val result = FuzzyDuplicateMatcher.matchCandidate(
            timestamp = baseTs + 3_600_000L,
            amount = 5000.0,
            description = "NEFT CR 987654",
            fingerprint = "fp-icici-neft",
            existingByFingerprint = emptyMap(),
            existingWindow = listOf(transferCandidate),
            isDebit = false,
            referenceNo = "REF-222222"
        )
        assertEquals(StagedDuplicateStatus.POSSIBLE_DUPLICATE, result.status)
        assertEquals(99L, result.matchedJournalId)
    }
}
