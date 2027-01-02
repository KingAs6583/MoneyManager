package com.fidluc.moneymanager.core.data.portability

import com.fidluc.moneymanager.data.database.entity.StagedDuplicateStatus
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class CalendarDayDeduplicatorTest {

    private val timeZone = TimeZone.getDefault()

    private fun ts(year: Int, month: Int, day: Int, hour: Int, min: Int): Long {
        return Calendar.getInstance(timeZone).apply {
            set(year, month - 1, day, hour, min)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    @Test
    fun matchRow_sameCalendarDateDifferentTimeAndDesc_flagsPossibleDuplicateOneToOne() {
        val morningTs = ts(2026, 6, 15, 9, 15)
        val eveningTs = ts(2026, 6, 15, 21, 45)
        val lateNightTs = ts(2026, 6, 15, 23, 50)

        val ledgerEntry = CalendarCandidate(
            journalId = 10L,
            stagedId = null,
            timestamp = morningTs,
            amount = 150.0,
            isDebit = true,
            description = "Manual Coffee",
            fingerprint = "ledger-fp-1"
        )
        val index = CalendarDayDeduplicator.DedupIndex(
            ledgerCandidates = listOf(ledgerEntry),
            pendingSandboxCandidates = emptyList(),
            timeZone = timeZone
        )

        // First imported transaction on the same calendar date at a completely different time & UPI narration
        // Matches existing Ledger entry on Account + Date + Amount -> EXACT_DUPLICATE
        val firstMatch = index.matchRow(
            timestamp = eveningTs,
            amount = 150.0,
            isDebit = true,
            description = "UPI/STARBUCKS/998812",
            fingerprint = "csv-fp-1"
        )
        assertEquals(StagedDuplicateStatus.EXACT_DUPLICATE, firstMatch.status)
        assertEquals(10L, firstMatch.matchedJournalId)

        // Second legitimate purchase of exact same amount on same date should NOT be over-flagged
        val secondMatch = index.matchRow(
            timestamp = lateNightTs,
            amount = 150.0,
            isDebit = true,
            description = "UPI/BLUE TOKAI/77321",
            fingerprint = "csv-fp-2"
        )
        assertEquals(StagedDuplicateStatus.NONE, secondMatch.status)
    }

    @Test
    fun matchRow_sameCalendarDateSameDescInSandbox_flagsExactDuplicate() {
        val t1 = ts(2026, 7, 1, 10, 0)
        val t2 = ts(2026, 7, 1, 18, 30)

        val pending = CalendarCandidate(
            journalId = null,
            stagedId = 42L,
            timestamp = t1,
            amount = 500.0,
            isDebit = true,
            description = "DMART SUPERMARKET",
            fingerprint = "sandbox-fp-42"
        )
        val index = CalendarDayDeduplicator.DedupIndex(
            ledgerCandidates = emptyList(),
            pendingSandboxCandidates = listOf(pending),
            timeZone = timeZone
        )

        val match = index.matchRow(
            timestamp = t2,
            amount = 500.0,
            isDebit = true,
            description = "DMART SUPERMARKET",
            fingerprint = "csv-fp-new"
        )
        assertEquals(StagedDuplicateStatus.EXACT_DUPLICATE, match.status)

        // Opposite direction (credit vs debit) on same day should not match
        val oppositeDir = index.matchRow(
            timestamp = t2,
            amount = 500.0,
            isDebit = false,
            description = "DMART REFUND",
            fingerprint = "csv-fp-credit"
        )
        assertEquals(StagedDuplicateStatus.NONE, oppositeDir.status)
    }

    @Test
    fun matchRow_fingerprintConsumedOneToOne() {
        val t1 = ts(2026, 8, 10, 12, 0)
        val ledgerEntry = CalendarCandidate(
            journalId = 99L,
            stagedId = null,
            timestamp = t1,
            amount = 250.0,
            isDebit = true,
            description = "Bus Pass",
            fingerprint = "shared-fp-1"
        )
        val index = CalendarDayDeduplicator.DedupIndex(
            ledgerCandidates = listOf(ledgerEntry),
            pendingSandboxCandidates = emptyList(),
            timeZone = timeZone
        )

        val first = index.matchRow(
            timestamp = t1,
            amount = 250.0,
            isDebit = true,
            description = "Bus Pass",
            fingerprint = "shared-fp-1"
        )
        val second = index.matchRow(
            timestamp = t1,
            amount = 250.0,
            isDebit = true,
            description = "Bus Pass",
            fingerprint = "shared-fp-1"
        )
        assertEquals(StagedDuplicateStatus.EXACT_DUPLICATE, first.status)
        assertEquals(99L, first.matchedJournalId)
        assertEquals(StagedDuplicateStatus.NONE, second.status)
    }

    @Test
    fun matchRow_threeIdenticalPendingSandboxRows_allPeersStayVisible() {
        val t1 = ts(2026, 8, 12, 10, 0)
        val r1 = CalendarCandidate(
            journalId = null,
            stagedId = 1L,
            timestamp = t1,
            amount = 150.0,
            isDebit = true,
            description = "COFFEE SHOP",
            fingerprint = "fp-dup"
        )
        val r2 = r1.copy(stagedId = 2L)
        val r3 = r1.copy(stagedId = 3L)
        val index = CalendarDayDeduplicator.DedupIndex(
            ledgerCandidates = emptyList(),
            pendingSandboxCandidates = listOf(r1, r2, r3),
            timeZone = timeZone
        )

        val m1 = index.matchRow(t1, 150.0, true, "COFFEE SHOP", "fp-dup", excludeStagedId = 1L)
        val m2 = index.matchRow(t1, 150.0, true, "COFFEE SHOP", "fp-dup", excludeStagedId = 2L)
        val m3 = index.matchRow(t1, 150.0, true, "COFFEE SHOP", "fp-dup", excludeStagedId = 3L)

        assertEquals(StagedDuplicateStatus.EXACT_DUPLICATE, m1.status)
        assertEquals(StagedDuplicateStatus.EXACT_DUPLICATE, m2.status)
        assertEquals(StagedDuplicateStatus.EXACT_DUPLICATE, m3.status)
    }

    @Test
    fun matchRow_referenceMatchesCrossDateOnlyWhenSignedAmountMatches() {
        val day1 = ts(2026, 9, 1, 10, 0)
        val day10 = ts(2026, 9, 10, 14, 0)

        val ledgerEntry = CalendarCandidate(
            journalId = 50L,
            stagedId = null,
            timestamp = day1,
            amount = 999.0,
            isDebit = true,
            description = "Corner Mart",
            fingerprint = "fp-ref-1",
            referenceNo = "REF-UTR99887766"
        )
        val index = CalendarDayDeduplicator.DedupIndex(
            ledgerCandidates = listOf(ledgerEntry),
            pendingSandboxCandidates = emptyList(),
            timeZone = timeZone
        )

        // Same account + same ref + same signed amount 9 days later -> EXACT_DUPLICATE
        val crossDateSameAmt = index.matchRow(
            timestamp = day10,
            amount = 999.0,
            isDebit = true,
            description = "Totally Different Narration",
            fingerprint = "fp-ref-new",
            referenceNo = "REF-utr99887766"
        )
        assertEquals(StagedDuplicateStatus.EXACT_DUPLICATE, crossDateSameAmt.status)
        assertEquals(50L, crossDateSameAmt.matchedJournalId)

        // Same ref string reused with a DIFFERENT amount -> NOT a duplicate
        val reusedRefDiffAmt = index.matchRow(
            timestamp = day10,
            amount = 1234.0,
            isDebit = true,
            description = "Other Purchase",
            fingerprint = "fp-ref-diff-amt",
            referenceNo = "REF-UTR99887766"
        )
        assertEquals(StagedDuplicateStatus.NONE, reusedRefDiffAmt.status)
    }

    @Test
    fun matchRow_crossBatchSandboxDedupMatchesByReference() {
        val t1 = ts(2026, 10, 1, 9, 0)
        val t5 = ts(2026, 10, 5, 9, 0)
        val staged1 = CalendarCandidate(
            journalId = null,
            stagedId = 7L,
            timestamp = t1,
            amount = 350.0,
            isDebit = true,
            description = "UPI/CAFE",
            fingerprint = "fp-s1",
            referenceNo = "REF-412345678901"
        )
        val index = CalendarDayDeduplicator.DedupIndex(
            ledgerCandidates = emptyList(),
            pendingSandboxCandidates = listOf(staged1),
            timeZone = timeZone
        )
        val duplicate = index.matchRow(
            timestamp = t5,
            amount = 350.0,
            isDebit = true,
            description = "Cafe Order",
            fingerprint = "fp-s2",
            referenceNo = "REF-412345678901",
            excludeStagedId = 8L
        )
        assertEquals(StagedDuplicateStatus.EXACT_DUPLICATE, duplicate.status)
    }

    @Test
    fun matchRow_sameDaySameAmountLedgerDifferentRef_returnsNone() {
        val t1 = ts(2026, 4, 2, 10, 0)
        val t2 = ts(2026, 4, 2, 18, 0)
        val existingLedger = CalendarCandidate(
            journalId = 202L,
            stagedId = null,
            timestamp = t1,
            amount = 1000.0,
            isDebit = true,
            description = "UPI/MERCHANT/S4466210",
            fingerprint = "fp-202",
            referenceNo = "REF-S4466210"
        )
        val index = CalendarDayDeduplicator.DedupIndex(
            ledgerCandidates = listOf(existingLedger),
            pendingSandboxCandidates = emptyList(),
            timeZone = timeZone
        )

        val result = index.matchRow(
            timestamp = t2,
            amount = 1000.0,
            isDebit = true,
            description = "UPI/MERCHANT/A2C377A659",
            fingerprint = "fp-550",
            referenceNo = "REF-A2C377A659"
        )
        assertEquals(StagedDuplicateStatus.NONE, result.status)
    }

    @Test
    fun matchRow_sameDaySameAmountSandboxDifferentRef_returnsNone() {
        val t1 = ts(2026, 6, 18, 11, 0)
        val t2 = ts(2026, 6, 18, 15, 0)
        val pendingSandbox = CalendarCandidate(
            journalId = null,
            stagedId = 551L,
            timestamp = t1,
            amount = 1000.0,
            isDebit = true,
            description = "UPI/FRIEND PAYMENT",
            fingerprint = "fp-551",
            referenceNo = "REF-110042159423"
        )
        val index = CalendarDayDeduplicator.DedupIndex(
            ledgerCandidates = emptyList(),
            pendingSandboxCandidates = listOf(pendingSandbox),
            timeZone = timeZone
        )

        val result = index.matchRow(
            timestamp = t2,
            amount = 1000.0,
            isDebit = true,
            description = "UPI/FRIEND PAYMENT",
            fingerprint = "fp-552",
            referenceNo = "REF-A49096C12C",
            excludeStagedId = 552L
        )
        assertEquals(StagedDuplicateStatus.NONE, result.status)
    }

    @Test
    fun matchRow_fuzzyWindowDifferentRef_returnsNone() {
        val day1 = ts(2026, 5, 10, 12, 0)
        val day2 = ts(2026, 5, 11, 12, 0)
        val existingLedger = CalendarCandidate(
            journalId = 301L,
            stagedId = null,
            timestamp = day1,
            amount = 750.0,
            isDebit = true,
            description = "UPI/SWIGGY ORDER BANGALORE",
            fingerprint = "fp-301",
            referenceNo = "REF-SWIGGY001"
        )
        val index = CalendarDayDeduplicator.DedupIndex(
            ledgerCandidates = listOf(existingLedger),
            pendingSandboxCandidates = emptyList(),
            timeZone = timeZone
        )

        val result = index.matchRow(
            timestamp = day2,
            amount = 750.0,
            isDebit = true,
            description = "UPI/SWIGGY ORDER BANGALORE",
            fingerprint = "fp-302",
            referenceNo = "REF-SWIGGY002"
        )
        assertEquals(StagedDuplicateStatus.NONE, result.status)
    }

    @Test
    fun matchRow_oneSideMissingRef_stillMatchesSameDayAndAmount() {
        val t1 = ts(2026, 7, 15, 9, 0)
        val t2 = ts(2026, 7, 15, 20, 0)
        val manualLedgerEntry = CalendarCandidate(
            journalId = 401L,
            stagedId = null,
            timestamp = t1,
            amount = 450.0,
            isDebit = true,
            description = "Lunch",
            fingerprint = "fp-manual-401",
            referenceNo = ""
        )
        val index = CalendarDayDeduplicator.DedupIndex(
            ledgerCandidates = listOf(manualLedgerEntry),
            pendingSandboxCandidates = emptyList(),
            timeZone = timeZone
        )

        val result = index.matchRow(
            timestamp = t2,
            amount = 450.0,
            isDebit = true,
            description = "UPI/HOTEL/887766",
            fingerprint = "fp-pdf-402",
            referenceNo = "REF-887766"
        )
        assertEquals(StagedDuplicateStatus.EXACT_DUPLICATE, result.status)
        assertEquals(401L, result.matchedJournalId)
    }

    @Test
    fun matchRow_caseInsensitiveRefPrefix_conflictsAndMatchesProperly() {
        val t1 = ts(2026, 8, 1, 10, 0)
        val ledgerEntry = CalendarCandidate(
            journalId = 501L,
            stagedId = null,
            timestamp = t1,
            amount = 1200.0,
            isDebit = true,
            description = "Rent",
            fingerprint = "fp-501",
            referenceNo = "ref-abc123"
        )
        val index = CalendarDayDeduplicator.DedupIndex(
            ledgerCandidates = listOf(ledgerEntry),
            pendingSandboxCandidates = emptyList(),
            timeZone = timeZone
        )

        val conflict = index.matchRow(
            timestamp = t1,
            amount = 1200.0,
            isDebit = true,
            description = "Rent",
            fingerprint = "fp-502",
            referenceNo = "REF-XYZ999"
        )
        assertEquals(StagedDuplicateStatus.NONE, conflict.status)

        val match = index.matchRow(
            timestamp = t1,
            amount = 1200.0,
            isDebit = true,
            description = "Rent Different",
            fingerprint = "fp-503",
            referenceNo = "REF-ABC123"
        )
        assertEquals(StagedDuplicateStatus.EXACT_DUPLICATE, match.status)
        assertEquals(501L, match.matchedJournalId)
        assertEquals(true, match.isProvenIdentityMatch)
    }

    @Test
    fun matchRow_transferLegWithConflictingRef_preservesPossibleDuplicateForReview() {
        val t1 = ts(2026, 9, 5, 10, 0)
        val transferLeg = CalendarCandidate(
            journalId = 601L,
            stagedId = null,
            timestamp = t1,
            amount = 5000.0,
            isDebit = false,
            description = "Transfer: Union to ICICI",
            fingerprint = "fp-transfer-601",
            referenceNo = "REF-A123456",
            isTransferLeg = true
        )
        val index = CalendarDayDeduplicator.DedupIndex(
            ledgerCandidates = listOf(transferLeg),
            pendingSandboxCandidates = emptyList(),
            timeZone = timeZone
        )

        val result = index.matchRow(
            timestamp = t1,
            amount = 5000.0,
            isDebit = false,
            description = "NEFT CR FROM UNION",
            fingerprint = "fp-transfer-602",
            referenceNo = "REF-B654321"
        )
        assertEquals(StagedDuplicateStatus.POSSIBLE_DUPLICATE, result.status)
        assertEquals(601L, result.matchedJournalId)
        assertEquals(false, result.isProvenIdentityMatch)
    }

    @Test
    fun matchRow_dayAndAmountOnlyMatch_setsProvenIdentityFalse() {
        val t1 = ts(2026, 9, 12, 10, 0)
        val ledgerEntry = CalendarCandidate(
            journalId = 701L,
            stagedId = null,
            timestamp = t1,
            amount = 900.0,
            isDebit = true,
            description = "ATM Withdrawal",
            fingerprint = "fp-701",
            referenceNo = ""
        )
        val index = CalendarDayDeduplicator.DedupIndex(
            ledgerCandidates = listOf(ledgerEntry),
            pendingSandboxCandidates = emptyList(),
            timeZone = timeZone
        )

        val result = index.matchRow(
            timestamp = t1,
            amount = 900.0,
            isDebit = true,
            description = "Pharmacy Purchase",
            fingerprint = "fp-702",
            referenceNo = ""
        )
        assertEquals(StagedDuplicateStatus.EXACT_DUPLICATE, result.status)
        assertEquals(701L, result.matchedJournalId)
        assertEquals(false, result.isProvenIdentityMatch)
    }
}
