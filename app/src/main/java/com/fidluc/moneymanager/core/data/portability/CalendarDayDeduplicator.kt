package com.fidluc.moneymanager.core.data.portability

import com.fidluc.moneymanager.core.utils.FinancialMathUtils
import com.fidluc.moneymanager.data.database.entity.StagedDuplicateStatus
import java.util.ArrayDeque
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.roundToLong

data class CalendarCandidate(
    val journalId: Long?,
    val stagedId: Long?,
    val timestamp: Long,
    val amount: Double,
    val isDebit: Boolean,
    val description: String,
    val fingerprint: String,
    val referenceNo: String = "",
    val isTransferLeg: Boolean = false
)

/**
 * Deduplicator checking calendar date (ignoring time-of-day), exact signed amount (in cents),
 * and target account across both committed Ledger entries and pending Sandbox rows.
 * Uses 1-to-1 candidate consumption so multiple legitimate same-day purchases of equal amount
 * are not over-flagged when fewer entries exist in the Ledger/Sandbox.
 */
object CalendarDayDeduplicator {

    private data class DaySignedKey(
        val epochDay: Long,
        val signedCents: Long
    )

    private data class RefSignedKey(
        val normalizedRef: String,
        val signedCents: Long
    )

    private data class MutableCandidateEntry(
        val candidate: CalendarCandidate,
        var consumed: Boolean = false
    )

    class DedupIndex(
        ledgerCandidates: List<CalendarCandidate>,
        pendingSandboxCandidates: List<CalendarCandidate>,
        private val timeZone: TimeZone = TimeZone.getDefault()
    ) {
        private val byFingerprint =
            HashMap<String, ArrayDeque<MutableCandidateEntry>>(ledgerCandidates.size + pendingSandboxCandidates.size)
        private val byRefSignedKey =
            HashMap<RefSignedKey, ArrayDeque<MutableCandidateEntry>>(ledgerCandidates.size + pendingSandboxCandidates.size)
        private val byDaySignedKey = HashMap<DaySignedKey, ArrayDeque<MutableCandidateEntry>>()
        private val ledgerFuzzyWindow =
            ArrayList<Pair<ExistingLedgerCandidate, MutableCandidateEntry>>(ledgerCandidates.size)

        init {
            val combined =
                ArrayList<CalendarCandidate>(ledgerCandidates.size + pendingSandboxCandidates.size)
            combined.addAll(ledgerCandidates)
            combined.addAll(pendingSandboxCandidates)

            for (cand in combined) {
                val entry = MutableCandidateEntry(cand)
                if (cand.fingerprint.isNotBlank()) {
                    byFingerprint.getOrPut(cand.fingerprint) { ArrayDeque(2) }
                        .addLast(entry)
                }
                val cents = toSignedCents(cand.amount, cand.isDebit)
                val normalizedRef = normalizeRefKey(cand.referenceNo)
                if (normalizedRef != null && cents != 0L) {
                    byRefSignedKey.getOrPut(RefSignedKey(normalizedRef, cents)) { ArrayDeque(2) }
                        .addLast(entry)
                }
                if (cents != 0L) {
                    val key = DaySignedKey(toEpochDay(cand.timestamp, timeZone), cents)
                    byDaySignedKey.getOrPut(key) { ArrayDeque(2) }
                        .addLast(entry)
                }
                if (cand.journalId != null) {
                    ledgerFuzzyWindow.add(
                        ExistingLedgerCandidate(
                            journalId = cand.journalId,
                            timestamp = cand.timestamp,
                            amount = cand.amount,
                            description = cand.description,
                            fingerprint = cand.fingerprint,
                            isDebit = cand.isDebit,
                            referenceNo = cand.referenceNo,
                            isTransferLeg = cand.isTransferLeg
                        ) to entry
                    )
                }
            }
        }

        fun matchRow(
            timestamp: Long,
            amount: Double,
            isDebit: Boolean,
            description: String,
            fingerprint: String,
            referenceNo: String? = null,
            excludeStagedId: Long? = null
        ): DuplicateMatchResult {
            val signedCents = toSignedCents(amount, isDebit)
            val normalizedRef = normalizeRefKey(referenceNo)
            if (normalizedRef != null && signedCents != 0L) {
                val refEntry = byRefSignedKey[RefSignedKey(normalizedRef, signedCents)]
                    ?.firstOrNull { entry ->
                        val isSameExcludedRow =
                            excludeStagedId != null && entry.candidate.stagedId == excludeStagedId
                        val available = entry.candidate.journalId == null || !entry.consumed
                        available && !isSameExcludedRow
                    }
                if (refEntry != null) {
                    if (refEntry.candidate.journalId != null) {
                        refEntry.consumed = true
                    }
                    val matched = refEntry.candidate
                    return DuplicateMatchResult(
                        status = StagedDuplicateStatus.EXACT_DUPLICATE,
                        matchedJournalId = matched.journalId,
                        matchedDescription = matched.description,
                        matchedStagedId = if (matched.journalId == null) matched.stagedId else null,
                        isProvenIdentityMatch = true
                    )
                }
            }

            val fpExactEntry = byFingerprint[fingerprint]?.firstOrNull { entry ->
                val isSameExcludedRow =
                    excludeStagedId != null && entry.candidate.stagedId == excludeStagedId
                val available = entry.candidate.journalId == null || !entry.consumed
                available && !isSameExcludedRow &&
                        !hasConflictingRef(referenceNo, entry.candidate.referenceNo)
            }
            if (fpExactEntry != null) {
                if (fpExactEntry.candidate.journalId != null) {
                    fpExactEntry.consumed = true
                }
                val fpExact = fpExactEntry.candidate
                return DuplicateMatchResult(
                    status = StagedDuplicateStatus.EXACT_DUPLICATE,
                    matchedJournalId = fpExact.journalId,
                    matchedDescription = fpExact.description,
                    matchedStagedId = if (fpExact.journalId == null) fpExact.stagedId else null,
                    isProvenIdentityMatch = true
                )
            }

            if (signedCents != 0L) {
                val epochDay = toEpochDay(timestamp, timeZone)
                val queue = byDaySignedKey[DaySignedKey(epochDay, signedCents)]
                if (queue != null) {
                    val candNorm = FuzzyDuplicateMatcher.normalizeText(description)
                    val candTokens = FuzzyDuplicateMatcher.tokenize(description)

                    // First prioritize any unconsumed Ledger entry on the exact same calendar day + amount
                    // (account + date + amount -> EXACT_DUPLICATE even if manual app description differs).
                    // For Sandbox-vs-Sandbox rows, require description similarity (>= 0.65 EXACT, >= 0.45 POSSIBLE).
                    var ledgerSameDayMatch: MutableCandidateEntry? = null
                    var transferRefConflictMatch: MutableCandidateEntry? = null
                    var strongMatch: MutableCandidateEntry? = null
                    var fuzzySandboxMatch: MutableCandidateEntry? = null
                    for (entry in queue) {
                        val isSameExcludedRow =
                            excludeStagedId != null && entry.candidate.stagedId == excludeStagedId
                        if (isSameExcludedRow) continue
                        if (hasConflictingRef(referenceNo, entry.candidate.referenceNo)) {
                            // Preserve existing inter-account transfer leg for review when bank refs differ.
                            if (entry.candidate.isTransferLeg &&
                                entry.candidate.journalId != null &&
                                !entry.consumed &&
                                transferRefConflictMatch == null
                            ) {
                                transferRefConflictMatch = entry
                            }
                            continue
                        }
                        if (entry.candidate.journalId != null) {
                            if (entry.consumed) continue
                            ledgerSameDayMatch = entry
                            break
                        }
                        val existingNorm =
                            FuzzyDuplicateMatcher.normalizeText(entry.candidate.description)
                        val sim = FuzzyDuplicateMatcher.computeDescriptionSimilarity(
                            candidateNorm = candNorm,
                            candidateTokens = candTokens,
                            existingDescription = entry.candidate.description
                        )
                        if (candNorm.isNotEmpty() && (candNorm == existingNorm || sim >= 0.65)) {
                            strongMatch = entry
                            break
                        }
                        if (candNorm.isNotEmpty() && sim >= 0.45 && fuzzySandboxMatch == null) {
                            fuzzySandboxMatch = entry
                        }
                    }

                    val exactMatch = ledgerSameDayMatch ?: strongMatch
                    if (exactMatch != null) {
                        if (exactMatch.candidate.journalId != null) {
                            exactMatch.consumed = true
                        }
                        return DuplicateMatchResult(
                            status = StagedDuplicateStatus.EXACT_DUPLICATE,
                            matchedJournalId = exactMatch.candidate.journalId,
                            matchedDescription = exactMatch.candidate.description,
                            matchedStagedId = if (exactMatch.candidate.journalId == null) exactMatch.candidate.stagedId else null,
                            isProvenIdentityMatch = false
                        )
                    }

                    if (transferRefConflictMatch != null) {
                        transferRefConflictMatch.consumed = true
                        return DuplicateMatchResult(
                            status = StagedDuplicateStatus.POSSIBLE_DUPLICATE,
                            matchedJournalId = transferRefConflictMatch.candidate.journalId,
                            matchedDescription = "Transfer ref differs · ${transferRefConflictMatch.candidate.description}",
                            matchedStagedId = null,
                            isProvenIdentityMatch = false
                        )
                    }

                    if (fuzzySandboxMatch != null) {
                        return DuplicateMatchResult(
                            status = StagedDuplicateStatus.POSSIBLE_DUPLICATE,
                            matchedJournalId = fuzzySandboxMatch.candidate.journalId,
                            matchedDescription = "Same date & amt in Sandbox · ${fuzzySandboxMatch.candidate.description}",
                            matchedStagedId = if (fuzzySandboxMatch.candidate.journalId == null) fuzzySandboxMatch.candidate.stagedId else null,
                            isProvenIdentityMatch = false
                        )
                    }
                }
            }

            // Secondary ±2 day settlement-lag fuzzy match against unconsumed committed Ledger entries
            if (ledgerFuzzyWindow.isNotEmpty()) {
                val availableWindow = ArrayList<ExistingLedgerCandidate>(ledgerFuzzyWindow.size)
                for ((existing, entry) in ledgerFuzzyWindow) {
                    if (!entry.consumed && existing.isDebit == isDebit) {
                        availableWindow.add(existing)
                    }
                }
                if (availableWindow.isNotEmpty()) {
                    val fuzzy = FuzzyDuplicateMatcher.matchCandidate(
                        timestamp = timestamp,
                        amount = amount,
                        description = description,
                        fingerprint = "",
                        existingByFingerprint = emptyMap(),
                        existingWindow = availableWindow,
                        isDebit = isDebit,
                        referenceNo = referenceNo
                    )
                    if (fuzzy.status != StagedDuplicateStatus.NONE) {
                        ledgerFuzzyWindow.firstOrNull { (existing, entry) ->
                            !entry.consumed &&
                                    existing.journalId == fuzzy.matchedJournalId &&
                                    existing.isDebit == isDebit &&
                                    abs(existing.amount - amount) <= 0.01
                        }?.second?.consumed = true
                        return fuzzy
                    }
                }
            }

            return DuplicateMatchResult(StagedDuplicateStatus.NONE)
        }

        private fun markConsumed(candidate: CalendarCandidate, timeZone: TimeZone) {
            if (candidate.journalId == null) return
            val signedCents = toSignedCents(candidate.amount, candidate.isDebit)
            val key = DaySignedKey(toEpochDay(candidate.timestamp, timeZone), signedCents)
            val queue = byDaySignedKey[key] ?: return
            for (entry in queue) {
                if (!entry.consumed &&
                    entry.candidate.journalId == candidate.journalId &&
                    entry.candidate.stagedId == candidate.stagedId &&
                    entry.candidate.fingerprint == candidate.fingerprint
                ) {
                    entry.consumed = true
                    break
                }
            }
        }
    }

    internal fun hasConflictingRef(rawA: String?, rawB: String?): Boolean {
        val a = normalizeRefKey(rawA) ?: return false
        val b = normalizeRefKey(rawB) ?: return false
        return a != b
    }

    private fun normalizeRefKey(raw: String?): String? {
        if (raw.isNullOrBlank() || !raw.startsWith("REF-", ignoreCase = true)) return null
        return raw.substring(4).trim().uppercase(java.util.Locale.ROOT)
            .takeIf { it.isNotEmpty() }
    }

    fun toEpochDay(timestampMs: Long, timeZone: TimeZone = TimeZone.getDefault()): Long {
        return Math.floorDiv(timestampMs + timeZone.getOffset(timestampMs), 86_400_000L)
    }

    fun toSignedCents(amount: Double, isDebit: Boolean): Long {
        val cents = (FinancialMathUtils.roundFiat(abs(amount)) * 100.0).roundToLong()
        return if (isDebit) -cents else cents
    }
}
