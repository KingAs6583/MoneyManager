package com.fidluc.moneymanager.data.repository

import androidx.room.withTransaction
import com.fidluc.moneymanager.core.data.portability.CalendarCandidate
import com.fidluc.moneymanager.core.data.portability.CalendarDayDeduplicator
import com.fidluc.moneymanager.core.data.portability.ExistingLedgerCandidate
import com.fidluc.moneymanager.core.data.portability.StatementCategoryMatcher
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

        val now = System.currentTimeMillis()
        var duplicateCount = 0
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
                    referenceNo = c.referenceNo
                )
            }
            val peerSandbox = database.stagedImportDao().getPendingByAccount(accId).map { s ->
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
                val accRowIds = accRows.mapTo(HashSet()) { it.id }
                val minOutOfBatchIdByKey = HashMap<String, Long>()
                for (peer in peerSandbox) {
                    val peerId = peer.stagedId ?: continue
                    if (peerId !in accRowIds) {
                        val peerDay = CalendarDayDeduplicator.toEpochDay(peer.timestamp)
                        val peerCents =
                            CalendarDayDeduplicator.toSignedCents(peer.amount, peer.isDebit)
                        val key = "$peerDay|$peerCents|${peer.fingerprint}|${peer.description}"
                        val prevMin = minOutOfBatchIdByKey[key]
                        if (prevMin == null || peerId < prevMin) {
                            minOutOfBatchIdByKey[key] = peerId
                        }
                    }
                }
                val seenSandboxDupKeys = HashSet<String>()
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
                    // Keep the lowest-ID row of an identical sandbox group active so all copies aren't dropped
                    val sandboxDupKey = if (match.status == StagedDuplicateStatus.EXACT_DUPLICATE &&
                        match.matchedJournalId == null
                    ) {
                        val day = CalendarDayDeduplicator.toEpochDay(row.timestamp)
                        val cents = CalendarDayDeduplicator.toSignedCents(amount, isDebit)
                        "$day|$cents|${row.fingerprint}|${match.matchedDescription.orEmpty()}"
                    } else {
                        null
                    }
                    val hasEarlierOutOfBatchPeer = sandboxDupKey != null &&
                            (minOutOfBatchIdByKey[sandboxDupKey] ?: Long.MAX_VALUE) < row.id
                    val effectiveStatus =
                        if (sandboxDupKey != null && !hasEarlierOutOfBatchPeer && seenSandboxDupKeys.add(
                                sandboxDupKey
                            )
                        ) {
                            StagedDuplicateStatus.NONE
                        } else {
                            match.status
                        }
                    val shouldSelect =
                        effectiveStatus != StagedDuplicateStatus.EXACT_DUPLICATE && row.isSelectedForMove
                    if (effectiveStatus != StagedDuplicateStatus.NONE) {
                        duplicateCount++
                    }
                    val effectiveMatchedJournalId =
                        if (effectiveStatus == StagedDuplicateStatus.NONE) null else match.matchedJournalId
                    val effectiveMatchedDescription =
                        if (effectiveStatus == StagedDuplicateStatus.NONE) null else match.matchedDescription
                    if (effectiveStatus != row.duplicateStatus ||
                        effectiveMatchedJournalId != row.matchedJournalId ||
                        effectiveMatchedDescription != row.matchedDescription
                    ) {
                        database.stagedImportDao().updateRowDuplicateStatus(
                            id = row.id,
                            duplicateStatus = effectiveStatus,
                            matchedJournalId = effectiveMatchedJournalId,
                            matchedDescription = effectiveMatchedDescription,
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
