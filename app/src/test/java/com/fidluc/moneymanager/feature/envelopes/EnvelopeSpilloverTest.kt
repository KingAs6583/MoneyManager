package com.fidluc.moneymanager.feature.envelopes

import com.fidluc.moneymanager.data.database.entity.EnvelopeTransactionEntity
import com.fidluc.moneymanager.feature.envelopes.components.isSpilloverMovement
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EnvelopeSpilloverTest {

    @Test
    fun isSpilloverMovement_matchesIncomeRulePrefixAndRejectsSuffixOrManualNullJournal() {
        assertTrue(
            isSpilloverMovement(
                movementSource = EnvelopeTransactionEntity.SOURCE_INCOME_RULE,
                journalEntryId = null,
                notes = "Auto-allocation (Spillover): Bonus"
            )
        )
        assertFalse(
            isSpilloverMovement(
                movementSource = EnvelopeTransactionEntity.SOURCE_INCOME_RULE,
                journalEntryId = null,
                notes = "Auto-allocation: Bonus (Spillover)"
            )
        )
        assertFalse(
            isSpilloverMovement(
                movementSource = EnvelopeTransactionEntity.SOURCE_MANUAL,
                journalEntryId = null,
                notes = "Auto-allocation (Spillover): Note"
            )
        )
        assertTrue(
            isSpilloverMovement(
                movementSource = EnvelopeTransactionEntity.SOURCE_MANUAL,
                journalEntryId = 42L,
                notes = "Auto-allocation (Spillover): Legacy"
            )
        )
    }
}
