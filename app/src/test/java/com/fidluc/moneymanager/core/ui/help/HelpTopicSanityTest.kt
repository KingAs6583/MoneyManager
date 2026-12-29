package com.fidluc.moneymanager.core.ui.help

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HelpTopicSanityTest {

    @Test
    fun ledgerStream_doesNotContainStaleToggleOrCategoryFilterClaims() {
        val combined = HelpTopic.LEDGER_STREAM.bullets.joinToString(" ")
        assertFalse(combined.contains("Switch between List and Calendar views", ignoreCase = true))
        assertFalse(combined.contains("isolate specific categories", ignoreCase = true))
        assertTrue(combined.contains("3-dot menu", ignoreCase = true))
        assertTrue(combined.contains("Voided", ignoreCase = true))
    }

    @Test
    fun recurringRules_listsAllSixFrequenciesAndManualMode() {
        val combined = HelpTopic.RECURRING_RULES.bullets.joinToString(" ")
        listOf("Daily", "Weekly", "Bi-Weekly", "Monthly", "Quarterly", "Yearly").forEach { freq ->
            assertTrue("Missing frequency $freq in RECURRING_RULES", combined.contains(freq))
        }
        assertTrue(combined.contains("Auto-Post", ignoreCase = true))
        assertTrue(combined.contains("Skip Cycle", ignoreCase = true))
    }

    @Test
    fun savedTemplates_mentionsBookingSheetConfirmation() {
        val combined = HelpTopic.SAVED_TEMPLATES.bullets.joinToString(" ")
        assertFalse(combined.contains("single tap", ignoreCase = true))
        assertTrue(combined.contains("booking sheet", ignoreCase = true))
    }

    @Test
    fun taxCharges_mentionsJournalSplitAndSlabs() {
        val text = HelpTopic.TAX_CHARGES.summary + " " +
                HelpTopic.TAX_CHARGES.bullets.joinToString(" ")
        assertTrue(text.contains("0/5/12/18/28%"))
        assertTrue(text.contains("Multi-Leg Journal", ignoreCase = true))
    }
}
