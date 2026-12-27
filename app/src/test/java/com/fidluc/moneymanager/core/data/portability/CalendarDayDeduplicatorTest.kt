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
}
