package com.fidluc.moneymanager.feature.statements

import com.fidluc.moneymanager.data.database.dao.StagedSandboxRowTuple
import com.fidluc.moneymanager.data.database.entity.StagedDuplicateStatus
import com.fidluc.moneymanager.data.database.entity.StagedTriageBucket
import com.fidluc.moneymanager.data.database.model.AccountSubType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StatementImportStateMapperTest {

    private fun stagedRow(
        id: Long,
        description: String,
        debit: Double,
        credit: Double
    ) = StagedSandboxRowTuple(
        id = id,
        batchId = 1L,
        targetAccountId = 1L,
        accountName = "HDFC Bank",
        accountSubType = AccountSubType.BANK,
        timestamp = 1_700_000_000_000L + id,
        description = description,
        customTitle = null,
        debitAmount = debit,
        creditAmount = credit,
        fingerprint = "fp_$id",
        duplicateStatus = StagedDuplicateStatus.NONE,
        matchedDescription = null,
        suggestedCategoryId = null,
        suggestedCategoryName = "",
        linkedAssetId = null,
        linkedAssetName = null,
        splitLoanPrincipal = false,
        includeRawInNotes = true,
        isSelectedForMove = true,
        triageBucket = StagedTriageBucket.SANDBOX_GENERAL
    )

    @Test
    fun buildSandboxDescriptionGroups_separatesDebitsAndCreditsForSameMerchant() {
        val rows = listOf(
            stagedRow(1L, "AMAZON PAY INDIA", debit = 1200.0, credit = 0.0),
            stagedRow(2L, "AMAZON PAY INDIA", debit = 800.0, credit = 0.0),
            stagedRow(3L, "AMAZON PAY INDIA", debit = 0.0, credit = 450.0)
        )

        val groups = buildSandboxDescriptionGroups(rows)
        assertEquals(2, groups.size)

        val debitGroup = groups.first { it.isMajorityExpense }
        val creditGroup = groups.first { !it.isMajorityExpense }

        assertEquals(2, debitGroup.rowCount)
        assertEquals(2000.0, debitGroup.totalDebit, 0.001)
        assertEquals(0.0, debitGroup.totalCredit, 0.001)
        assertEquals(listOf(1L, 2L), debitGroup.stagedIds)
        assertTrue(debitGroup.isMajorityExpense)

        assertEquals(1, creditGroup.rowCount)
        assertEquals(0.0, creditGroup.totalDebit, 0.001)
        assertEquals(450.0, creditGroup.totalCredit, 0.001)
        assertEquals(listOf(3L), creditGroup.stagedIds)
        assertFalse(creditGroup.isMajorityExpense)
    }
}
