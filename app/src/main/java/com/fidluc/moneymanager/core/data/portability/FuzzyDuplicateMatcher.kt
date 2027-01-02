package com.fidluc.moneymanager.core.data.portability

import com.fidluc.moneymanager.data.database.entity.StagedDuplicateStatus
import java.util.Locale
import kotlin.math.abs

data class ExistingLedgerCandidate(
    val journalId: Long,
    val timestamp: Long,
    val amount: Double,
    val description: String,
    val fingerprint: String,
    val isDebit: Boolean = true,
    val referenceNo: String = "",
    val isTransferLeg: Boolean = false
)

data class DuplicateMatchResult(
    val status: StagedDuplicateStatus,
    val matchedJournalId: Long? = null,
    val matchedDescription: String? = null,
    val matchedStagedId: Long? = null,
    val isProvenIdentityMatch: Boolean = false
)

/**
 * 2-Tier duplicate detector for imported statement rows:
 * - Tier 1 (EXACT_DUPLICATE): SHA-256 fingerprint match.
 * - Tier 2 (POSSIBLE_DUPLICATE): Same account, timestamp within ±2 days, exact amount (±0.01),
 *   and description token similarity (Jaccard >= 0.45 or normalized prefix/containment).
 */
object FuzzyDuplicateMatcher {

    const val TWO_DAYS_MILLIS = 2L * 24L * 60L * 60L * 1000L
    private const val AMOUNT_EPSILON = 0.01
    private const val MIN_JACCARD = 0.45
    private val nonAlphaNumRegex = Regex("[^a-z0-9\\s]+")
    private val whitespaceRegex = Regex("\\s+")

    fun matchCandidate(
        timestamp: Long,
        amount: Double,
        description: String,
        fingerprint: String,
        existingByFingerprint: Map<String, ExistingLedgerCandidate>,
        existingWindow: List<ExistingLedgerCandidate>,
        isDebit: Boolean? = null,
        referenceNo: String? = null
    ): DuplicateMatchResult {
        existingByFingerprint[fingerprint]?.let { exact ->
            return DuplicateMatchResult(
                status = StagedDuplicateStatus.EXACT_DUPLICATE,
                matchedJournalId = exact.journalId,
                matchedDescription = exact.description,
                isProvenIdentityMatch = true
            )
        }

        val candidateTokens = tokenize(description)
        val candidateNorm = normalizeText(description)
        if (candidateNorm.isEmpty()) return DuplicateMatchResult(StagedDuplicateStatus.NONE)

        var bestMatch: ExistingLedgerCandidate? = null
        var bestScore = -1.0

        for (existing in existingWindow) {
            if (isDebit != null && existing.isDebit != isDebit) continue
            val hasRefConflict = CalendarDayDeduplicator.hasConflictingRef(
                referenceNo,
                existing.referenceNo
            )
            if (hasRefConflict && !existing.isTransferLeg) continue
            if (abs(existing.timestamp - timestamp) > TWO_DAYS_MILLIS) continue
            if (abs(existing.amount - amount) > AMOUNT_EPSILON) continue

            val score = computeDescriptionSimilarity(
                candidateNorm = candidateNorm,
                candidateTokens = candidateTokens,
                existingDescription = existing.description
            )
            val meetsThreshold = score >= MIN_JACCARD || (hasRefConflict && existing.isTransferLeg)
            if (meetsThreshold && score > bestScore) {
                bestScore = score
                bestMatch = existing
            }
        }

        return if (bestMatch != null) {
            DuplicateMatchResult(
                status = StagedDuplicateStatus.POSSIBLE_DUPLICATE,
                matchedJournalId = bestMatch.journalId,
                matchedDescription = bestMatch.description
            )
        } else {
            DuplicateMatchResult(StagedDuplicateStatus.NONE)
        }
    }

    internal fun computeDescriptionSimilarity(
        candidateNorm: String,
        candidateTokens: Set<String>,
        existingDescription: String
    ): Double {
        val existingNorm = normalizeText(existingDescription)
        if (existingNorm.isEmpty()) return 0.0
        if (candidateNorm == existingNorm) return 1.0
        if (candidateNorm.length >= 6 && existingNorm.length >= 6 &&
            (candidateNorm.contains(existingNorm) || existingNorm.contains(candidateNorm))
        ) {
            return 0.75
        }
        val existingTokens = tokenize(existingDescription)
        if (candidateTokens.isEmpty() || existingTokens.isEmpty()) return 0.0
        val intersection = candidateTokens.count { it in existingTokens }
        if (intersection == 0) return 0.0
        val union = (candidateTokens + existingTokens).size
        return intersection.toDouble() / union.toDouble()
    }

    internal fun normalizeText(raw: String): String {
        return raw.lowercase(Locale.ROOT)
            .replace(nonAlphaNumRegex, " ")
            .replace(whitespaceRegex, " ")
            .trim()
    }

    internal fun tokenize(raw: String): Set<String> {
        return normalizeText(raw)
            .split(' ')
            .filter { it.length >= 2 }
            .toSet()
    }
}
