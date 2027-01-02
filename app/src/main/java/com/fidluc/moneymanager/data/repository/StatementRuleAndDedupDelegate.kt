package com.fidluc.moneymanager.data.repository

import androidx.room.withTransaction
import com.fidluc.moneymanager.core.data.portability.CalendarCandidate
import com.fidluc.moneymanager.core.data.portability.CalendarDayDeduplicator
import com.fidluc.moneymanager.core.data.portability.ExistingLedgerCandidate
import com.fidluc.moneymanager.core.data.portability.StatementCategoryMatcher
import com.fidluc.moneymanager.core.utils.FinancialMathUtils
import com.fidluc.moneymanager.data.database.MoneyManagerDatabase
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.MerchantRuleEntity
import com.fidluc.moneymanager.data.database.entity.StagedDuplicateStatus
import com.fidluc.moneymanager.data.database.entity.StagedRowStatus
import com.fidluc.moneymanager.data.database.entity.StagedTriageBucket
import com.fidluc.moneymanager.data.database.model.AccountSubType
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

/**
 * Internal delegate handling Statement Sandbox learned merchant rules, auto-matching,
 * and calendar-day duplicate re-checks.
 */
internal class StatementRuleAndDedupDelegate(
    private val database: MoneyManagerDatabase,
    private val ioDispatcher: CoroutineDispatcher
) {
    private companion object {
        val multiSpaceRegex = Regex("\\s+")
        const val PAIRED_PEER_MARKER_PREFIX = "[PairedPeer #"
    }

    fun normalizeExplicitPattern(raw: String): String {
        return raw.trim()
            .lowercase(Locale.ROOT)
            .replace(multiSpaceRegex, " ")
    }

    suspend fun upsertMerchantRuleInternal(
        pattern: String,
        categoryId: Long,
        isExpense: Boolean
    ) {
        val existing = database.stagedImportDao().findMerchantRule(pattern, isExpense)
        database.stagedImportDao().upsertMerchantRule(
            MerchantRuleEntity(
                id = existing?.id ?: 0L,
                normalizedPattern = pattern,
                categoryId = categoryId,
                isExpense = isExpense,
                hitCount = (existing?.hitCount ?: 0) + 1,
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun saveCustomMerchantRule(
        pattern: String,
        categoryId: Long,
        isExpense: Boolean,
        applyToBothDirections: Boolean = false
    ) = withContext(ioDispatcher) {
        val clean = normalizeExplicitPattern(pattern)
        if (clean.isNotBlank() && categoryId > 0L) {
            if (applyToBothDirections) {
                database.withTransaction {
                    upsertMerchantRuleInternal(clean, categoryId, isExpense = true)
                    upsertMerchantRuleInternal(clean, categoryId, isExpense = false)
                }
            } else {
                upsertMerchantRuleInternal(clean, categoryId, isExpense)
            }
        }
    }

    /**
     * Updates an existing merchant rule in-place by [ruleId], preserving its [MerchantRuleEntity.hitCount].
     * If another rule already owns the target ([pattern], [isExpense]) key, merges hit counts and removes
     * the conflicting row so rule lookup stays deterministic without schema changes.
     */
    suspend fun updateMerchantRule(
        ruleId: Long,
        pattern: String,
        categoryId: Long,
        isExpense: Boolean
    ): Boolean = withContext(ioDispatcher) {
        val clean = normalizeExplicitPattern(pattern)
        if (ruleId <= 0L || clean.isBlank() || categoryId <= 0L) return@withContext false
        val dao = database.stagedImportDao()
        database.withTransaction {
            val existing = dao.findMerchantRuleById(ruleId) ?: return@withTransaction false
            val conflicting = dao.findMerchantRule(clean, isExpense)
            val mergedHitCount = if (conflicting != null && conflicting.id != ruleId) {
                dao.deleteMerchantRuleById(conflicting.id)
                existing.hitCount + conflicting.hitCount
            } else {
                existing.hitCount
            }
            dao.upsertMerchantRule(
                existing.copy(
                    normalizedPattern = clean,
                    categoryId = categoryId,
                    isExpense = isExpense,
                    hitCount = mergedHitCount,
                    updatedAt = System.currentTimeMillis()
                )
            )
            true
        }
    }

    suspend fun recheckPendingDuplicates(
        batchId: Long?,
        loadLedgerCandidates: suspend (accountId: Long, minTimestamp: Long, maxTimestamp: Long) -> List<ExistingLedgerCandidate>
    ): Int = withContext(ioDispatcher) {
        val pending = if (batchId != null) {
            database.stagedImportDao().getPendingByBatch(batchId)
        } else {
            database.stagedImportDao().getAllPending()
        }
        if (pending.isEmpty()) return@withContext 0

        val allPendingForTransferCheck = database.stagedImportDao().getAllPending()
        val transferPeersByKey = allPendingForTransferCheck.groupBy { peer ->
            val peerIsDebit = peer.debitAmount > 0.0 || peer.creditAmount == 0.0
            val peerAmount = if (peerIsDebit) peer.debitAmount else peer.creditAmount
            peerIsDebit to (FinancialMathUtils.roundFiat(abs(peerAmount)) * 100.0).roundToLong()
        }
        val twoDaysMs = 2L * 86_400_000L
        val now = System.currentTimeMillis()
        var duplicateCount = 0
        val consumedSandboxPeerIds = HashSet<Long>()
        allPendingForTransferCheck.forEach { row ->
            if (row.matchedDescription?.startsWith(PAIRED_PEER_MARKER_PREFIX) == true) {
                consumedSandboxPeerIds.add(row.id)
            }
        }
        val byAccount = pending.groupBy { it.targetAccountId }
        for ((accId, accRows) in byAccount) {
            val minTs = accRows.minOf { it.timestamp }
            val maxTs = accRows.maxOf { it.timestamp }
            val ledgerCandidates = loadLedgerCandidates(accId, minTs, maxTs).map { c ->
                CalendarCandidate(
                    journalId = c.journalId,
                    stagedId = null,
                    timestamp = c.timestamp,
                    amount = c.amount,
                    isDebit = c.isDebit,
                    description = c.description,
                    fingerprint = c.fingerprint,
                    referenceNo = c.referenceNo,
                    isTransferLeg = c.isTransferLeg
                )
            }
            val peerSandbox = database.stagedImportDao().getPendingByAccount(accId)
                .sortedBy { it.id }
                .map { s ->
                val isDebit = s.debitAmount > 0.0 || s.creditAmount == 0.0
                CalendarCandidate(
                    journalId = null,
                    stagedId = s.id,
                    timestamp = s.timestamp,
                    amount = if (isDebit) s.debitAmount else s.creditAmount,
                    isDebit = isDebit,
                    description = s.description,
                    fingerprint = s.fingerprint,
                    referenceNo = s.extractedReference?.takeIf { it.isNotBlank() }
                        ?.let { "REF-$it" }.orEmpty()
                )
            }
            val dedupIndex = CalendarDayDeduplicator.DedupIndex(
                ledgerCandidates = ledgerCandidates,
                pendingSandboxCandidates = peerSandbox
            )
            database.withTransaction {
                val processedAsKeptIds = HashSet<Long>()
                val consumedTransferJournalIds = HashSet<Long>()
                for (row in accRows.sortedBy { it.id }) {
                    val isDebit = row.debitAmount > 0.0 || row.creditAmount == 0.0
                    val amount = if (isDebit) row.debitAmount else row.creditAmount
                    val match = dedupIndex.matchRow(
                        timestamp = row.timestamp,
                        amount = amount,
                        isDebit = isDebit,
                        description = row.description,
                        fingerprint = row.fingerprint,
                        referenceNo = row.extractedReference?.takeIf { it.isNotBlank() }
                            ?.let { "REF-$it" },
                        excludeStagedId = row.id
                    )
                    // Keep the lowest-ID row of an identical or fuzzy-matched sandbox group active
                    // so all copies aren't dropped, using the matched peer's staged row ID directly.
                    var effectiveStatus =
                        if (match.status == StagedDuplicateStatus.EXACT_DUPLICATE &&
                            match.matchedJournalId == null
                        ) {
                            val matchedPeerId = match.matchedStagedId
                            when {
                                matchedPeerId != null && matchedPeerId > row.id && matchedPeerId !in processedAsKeptIds -> {
                                    processedAsKeptIds.add(row.id)
                                    StagedDuplicateStatus.NONE
                                }

                                matchedPeerId != null && matchedPeerId < row.id -> {
                                    StagedDuplicateStatus.EXACT_DUPLICATE
                                }

                                else -> {
                                    processedAsKeptIds.add(row.id)
                                    StagedDuplicateStatus.NONE
                                }
                            }
                        } else {
                            match.status
                        }
                    var effectiveMatchedJournalId =
                        if (effectiveStatus == StagedDuplicateStatus.NONE) null else match.matchedJournalId
                    var effectiveMatchedDescription =
                        if (effectiveStatus == StagedDuplicateStatus.NONE) null else match.matchedDescription

                    // Cross-account transfer check (±2 days for NEFT/IMPS settlement lag):
                    // never auto-drop; flag as POSSIBLE_DUPLICATE for user review.
                    if (effectiveStatus == StagedDuplicateStatus.NONE && amount > 0.0) {
                        val ledgerTransferHit = ledgerCandidates.firstOrNull { cand ->
                            val jId = cand.journalId ?: return@firstOrNull false
                            jId !in consumedTransferJournalIds &&
                                    cand.isTransferLeg &&
                                    cand.isDebit == isDebit &&
                                    kotlin.math.abs(cand.amount - amount) < 0.01 &&
                                    kotlin.math.abs(cand.timestamp - row.timestamp) <= twoDaysMs
                        }
                        val amountCents =
                            (FinancialMathUtils.roundFiat(abs(amount)) * 100.0).roundToLong()
                        val sandboxTransferHit = if (ledgerTransferHit == null) {
                            val oppositeIsDebit = !isDebit
                            val candidatePeers = buildList {
                                transferPeersByKey[oppositeIsDebit to amountCents]?.let(::addAll)
                                transferPeersByKey[oppositeIsDebit to (amountCents - 1L)]?.let(::addAll)
                                transferPeersByKey[oppositeIsDebit to (amountCents + 1L)]?.let(::addAll)
                            }
                            candidatePeers.firstOrNull { peer ->
                                if (peer.id in consumedSandboxPeerIds || row.id in consumedSandboxPeerIds) return@firstOrNull false
                                if (peer.targetAccountId == accId) return@firstOrNull false
                                val linksAccounts = peer.suggestedCategoryId == accId ||
                                        row.suggestedCategoryId == peer.targetAccountId
                                if (!linksAccounts) return@firstOrNull false
                                val peerIsDebit = peer.debitAmount > 0.0 || peer.creditAmount == 0.0
                                val peerAmount =
                                    if (peerIsDebit) peer.debitAmount else peer.creditAmount
                                peerIsDebit != isDebit &&
                                        kotlin.math.abs(peerAmount - amount) < 0.01 &&
                                        kotlin.math.abs(peer.timestamp - row.timestamp) <= twoDaysMs
                            }
                        } else {
                            null
                        }
                        when {
                            ledgerTransferHit != null -> {
                                ledgerTransferHit.journalId?.let { consumedTransferJournalIds.add(it) }
                                effectiveStatus = StagedDuplicateStatus.POSSIBLE_DUPLICATE
                                effectiveMatchedJournalId = ledgerTransferHit.journalId
                                effectiveMatchedDescription =
                                    "Possible transfer match in ledger: ${ledgerTransferHit.description}"
                            }

                            sandboxTransferHit != null && row.id > sandboxTransferHit.id -> {
                                // Flag only the higher-ID leg so one representative stays unflagged for commit.
                                consumedSandboxPeerIds.add(sandboxTransferHit.id)
                                consumedSandboxPeerIds.add(row.id)
                                effectiveStatus = StagedDuplicateStatus.POSSIBLE_DUPLICATE
                                effectiveMatchedJournalId = null
                                effectiveMatchedDescription =
                                    "$PAIRED_PEER_MARKER_PREFIX${sandboxTransferHit.id}] Possible transfer match in another account's Sandbox: ${sandboxTransferHit.description}"
                                val freshPeer = database.stagedImportDao()
                                    .getStagedById(sandboxTransferHit.id) ?: sandboxTransferHit
                                database.stagedImportDao().updateRowDuplicateStatus(
                                    id = freshPeer.id,
                                    duplicateStatus = freshPeer.duplicateStatus,
                                    matchedJournalId = freshPeer.matchedJournalId,
                                    matchedDescription = "$PAIRED_PEER_MARKER_PREFIX${row.id}]",
                                    isSelectedForMove = freshPeer.isSelectedForMove,
                                    updatedAt = now
                                )
                            }
                        }
                    }

                    val isExistingPairedDupLeg = effectiveStatus == StagedDuplicateStatus.NONE &&
                            row.duplicateStatus == StagedDuplicateStatus.POSSIBLE_DUPLICATE &&
                            row.matchedDescription?.startsWith(PAIRED_PEER_MARKER_PREFIX) == true &&
                            row.matchedDescription.contains("] Possible transfer match")
                    if (isExistingPairedDupLeg) {
                        effectiveStatus = StagedDuplicateStatus.POSSIBLE_DUPLICATE
                        effectiveMatchedJournalId = row.matchedJournalId
                        effectiveMatchedDescription = row.matchedDescription
                    }
                    val shouldSelect =
                        effectiveStatus != StagedDuplicateStatus.EXACT_DUPLICATE && row.isSelectedForMove
                    if (effectiveStatus != StagedDuplicateStatus.NONE) {
                        duplicateCount++
                    }
                    val hasSurvivingPeerMarker = effectiveStatus == StagedDuplicateStatus.NONE &&
                            row.matchedDescription?.startsWith(PAIRED_PEER_MARKER_PREFIX) == true
                    val finalMatchedDescription = if (hasSurvivingPeerMarker) {
                        row.matchedDescription
                    } else {
                        effectiveMatchedDescription
                    }
                    if (effectiveStatus != row.duplicateStatus ||
                        effectiveMatchedJournalId != row.matchedJournalId ||
                        finalMatchedDescription != row.matchedDescription
                    ) {
                        database.stagedImportDao().updateRowDuplicateStatus(
                            id = row.id,
                            duplicateStatus = effectiveStatus,
                            matchedJournalId = effectiveMatchedJournalId,
                            matchedDescription = finalMatchedDescription,
                            isSelectedForMove = shouldSelect,
                            updatedAt = now
                        )
                    }
                }
            }
        }
        duplicateCount
    }

    suspend fun rerunAutoMatch(
        batchId: Long?,
        expenseCategories: List<AccountEntity>,
        incomeCategories: List<AccountEntity>,
        formalLoans: List<AccountEntity> = emptyList(),
        brokerageAccounts: List<AccountEntity> = emptyList(),
        primaryBankAccount: AccountEntity? = null,
        primaryCashAccount: AccountEntity? = null,
        allTransferAccounts: List<AccountEntity> = emptyList(),
        overrideWithLearnedRules: Boolean = false,
        accountIdFilter: Long? = null,
        historyMap: Map<Pair<String, Boolean>, Long> = emptyMap()
    ): Int = withContext(ioDispatcher) {
        val rawPending = if (batchId != null) {
            database.stagedImportDao().getPendingByBatch(batchId)
        } else {
            database.stagedImportDao().getAllPending()
        }
        val allPending = if (accountIdFilter != null) {
            rawPending.filter { it.targetAccountId == accountIdFilter }
        } else {
            rawPending
        }
        val pending = if (overrideWithLearnedRules) {
            allPending
        } else {
            allPending.filter { it.suggestedCategoryId == null || it.suggestedCategoryId <= 0L }
        }
        if (pending.isEmpty()) return@withContext 0

        val creditCardAccountIds = database.accountDao().getAllAccounts()
            .filter { it.subType == AccountSubType.CREDIT_CARD }
            .mapTo(HashSet()) { it.id }

        val rules = database.stagedImportDao().getAllMerchantRules()
            .sortedByDescending { it.normalizedPattern.trim().length }
        val batchIndex = StatementCategoryMatcher.CategoryMatcherIndex(
            expenseCategories = expenseCategories,
            incomeCategories = incomeCategories,
            formalLoans = formalLoans,
            brokerageAccounts = brokerageAccounts,
            learnedRules = rules,
            historyMap = historyMap
        )
        val categoryDefaultAssetMap = expenseCategories.mapNotNull { cat ->
            cat.defaultAssetId?.let { cat.id to it }
        }.toMap()
        var matchedCount = 0
        val now = System.currentTimeMillis()
        database.withTransaction {
            for (row in pending) {
                val isExp = row.debitAmount > 0.0 || row.creditAmount == 0.0
                val isCreditCard = row.targetAccountId in creditCardAccountIds
                val hasLearnedRule = StatementCategoryMatcher.hasLearnedRuleMatch(
                    description = row.description,
                    isCredit = !isExp,
                    learnedRules = rules,
                    batchIndex = batchIndex,
                    rawDescription = row.rawDescription
                )
                if (overrideWithLearnedRules && !hasLearnedRule && (row.suggestedCategoryId
                        ?: 0L) > 0L
                ) {
                    continue
                }
                val match = StatementCategoryMatcher.matchCategoryWithSource(
                    description = row.description,
                    rawDescription = row.rawDescription,
                    isCredit = !isExp,
                    expenseCategories = expenseCategories,
                    incomeCategories = incomeCategories,
                    fallbackExpenseId = 0L,
                    fallbackIncomeId = 0L,
                    learnedRules = rules,
                    allowUnrecognizedNull = true,
                    isCreditCard = isCreditCard,
                    formalLoans = formalLoans,
                    brokerageAccounts = brokerageAccounts,
                    primaryCashAccount = primaryCashAccount,
                    primaryBankAccount = primaryBankAccount,
                    allTransferAccounts = allTransferAccounts,
                    batchIndex = batchIndex,
                    historyMap = historyMap
                )
                if (match.categoryId != null && match.categoryId > 0L) {
                    val targetBucket =
                        if (hasLearnedRule) StagedTriageBucket.SANDBOX_GENERAL else row.triageBucket
                    val effectiveAssetId = row.linkedAssetId
                        ?: if (isExp) categoryDefaultAssetMap[match.categoryId] else null
                    database.stagedImportDao().updateBatchClassificationWithTriage(
                        ids = listOf(row.id),
                        categoryId = match.categoryId,
                        categoryName = match.categoryName,
                        linkedAssetId = effectiveAssetId,
                        triageBucket = targetBucket,
                        splitLoanPrincipal = row.splitLoanPrincipal,
                        status = StagedRowStatus.PENDING,
                        matchSource = match.matchSource,
                        updatedAt = now
                    )
                    matchedCount++
                }
            }
        }
        matchedCount
    }
}
