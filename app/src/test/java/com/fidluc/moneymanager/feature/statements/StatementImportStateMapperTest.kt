package com.fidluc.moneymanager.feature.statements

import com.fidluc.moneymanager.core.data.portability.ParsedStatementRow
import com.fidluc.moneymanager.core.data.portability.StatementImportPreview
import com.fidluc.moneymanager.core.utils.DateUtils
import com.fidluc.moneymanager.data.database.dao.StagedSandboxRowTuple
import com.fidluc.moneymanager.data.database.entity.StagedDuplicateStatus
import com.fidluc.moneymanager.data.database.entity.StagedTriageBucket
import com.fidluc.moneymanager.data.database.model.AccountSubType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale
import java.util.TimeZone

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

    @Test
    fun buildSandboxPreviewUiState_reusesSharedLivePreviewAcrossFilterChanges() {
        val sampleRow = ParsedStatementRow(
            timestamp = 1_700_000_000_000L,
            formattedDate = "14 Nov 2023",
            description = "ACME GROCERY",
            debitAmount = 250.0,
            creditAmount = 0.0,
            balance = 1000.0,
            isDuplicate = false,
            fingerprint = "fp_1"
        )
        val sharedPreview = StatementImportPreview(
            totalRows = 1,
            validRows = listOf(sampleRow),
            newRowsCount = 1,
            duplicateCount = 0,
            totalInflow = 0.0,
            totalOutflow = 250.0
        )
        val resolved = ResolvedLivePreview(hasTriageRows = true, preview = sharedPreview)
        val streams = SandboxDataStreams(
            livePreview = resolved,
            accountSummaries = emptyList(),
            scopedAccountSummaries = emptyList(),
            rawPagedRows = emptyList()
        )

        val stateInitial = buildSandboxPreviewUiState(
            wizard = WizardState(searchQuery = "", activeFilter = SandboxRowFilter.ALL),
            pendingCount = 1,
            stagedData = streams
        )
        val stateAfterSearchAndFilter = buildSandboxPreviewUiState(
            wizard = WizardState(
                searchQuery = "ACME",
                activeFilter = SandboxRowFilter.OUTFLOW,
                selectedStagedIds = setOf(1L)
            ),
            pendingCount = 1,
            stagedData = streams
        )

        assertSame(sharedPreview, stateInitial.livePreview)
        assertSame(stateInitial.livePreview, stateAfterSearchAndFilter.livePreview)
    }

    @Test
    fun dateUtilsFormatDate_matchesDdMmmYyyyLocaleUsAcrossTimeZones() {
        val originalTz = TimeZone.getDefault()
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
            val utcMillis = 1_700_000_000_000L // 2023-11-14 22:13:20 UTC
            assertEquals("14 Nov 2023", DateUtils.formatDate(utcMillis, "dd MMM yyyy", Locale.US))

            TimeZone.setDefault(TimeZone.getTimeZone("Asia/Kolkata"))
            // 2023-11-15 03:43:20 IST
            assertEquals("15 Nov 2023", DateUtils.formatDate(utcMillis, "dd MMM yyyy", Locale.US))
        } finally {
            TimeZone.setDefault(originalTz)
        }
    }
}
