package com.fidluc.moneymanager.data.repository

import androidx.room.withTransaction
import com.fidluc.moneymanager.core.data.portability.BankStatementParser
import com.fidluc.moneymanager.core.data.portability.CalendarCandidate
import com.fidluc.moneymanager.core.data.portability.CalendarDayDeduplicator
import com.fidluc.moneymanager.core.data.portability.ExistingLedgerCandidate
import com.fidluc.moneymanager.core.data.portability.ParsedStatementRow
import com.fidluc.moneymanager.core.data.portability.StatementCategoryMatcher
import com.fidluc.moneymanager.core.utils.FinancialMathUtils
import com.fidluc.moneymanager.data.database.MoneyManagerDatabase
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.ImportBatchEntity
import com.fidluc.moneymanager.data.database.entity.MerchantRuleEntity
import com.fidluc.moneymanager.data.database.entity.StagedDuplicateStatus
import com.fidluc.moneymanager.data.database.entity.StagedRowStatus
import com.fidluc.moneymanager.data.database.entity.StagedTransactionEntity
import com.fidluc.moneymanager.data.database.entity.StagedTriageBucket
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.DebtLoanSummaryTuple
import com.fidluc.moneymanager.data.database.model.EntryType
import com.fidluc.moneymanager.data.database.model.StatementMatchSource
import com.fidluc.moneymanager.domain.statements.StatementTriageClassifier
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.roundToLong

/**
 * Dedicated repository for Statement Sandbox staging, date-windowed duplicate detection,
 * learned merchant rules, and atomic bulk ledger commits.
 */
class StatementSandboxRepository(
    private val database: MoneyManagerDatabase,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {
    private val commitDelegate = StatementLedgerCommitDelegate(database, ioDispatcher)
    private val ruleAndDedupDelegate = StatementRuleAndDedupDelegate(database, ioDispatcher)

    companion object {
        private const val FUZZY_WINDOW_PADDING_MS = 3L * 24L * 60L * 60L * 1000L
    }

    /**
     * Loads existing ledger candidates for 2-tier exact + fuzzy duplicate detection.
     * When [minTimestamp] and [maxTimestamp] are provided, bounds the query to a ±3-day window
     * to avoid loading years of unrelated history into memory.
     */
    suspend fun getExistingLedgerCandidates(
        accountId: Long,
        minTimestamp: Long? = null,
        maxTimestamp: Long? = null
    ): List<ExistingLedgerCandidate> = withContext(ioDispatcher) {
        val accountTypesById = database.accountDao().getAllAccounts()
            .associate { it.id to it.type }
        if (minTimestamp != null && maxTimestamp != null) {
            val rows = database.ledgerDao().getTransactionsForAccountInRange(
                accountId = accountId,
                startTime = minTimestamp - FUZZY_WINDOW_PADDING_MS,
                endTime = maxTimestamp + FUZZY_WINDOW_PADDING_MS
            )
            return@withContext rows.map { tx ->
                val leg = tx.legs.firstOrNull { it.accountId == accountId }
                val counterpartyType = tx.legs.firstOrNull { it.accountId != accountId }
                    ?.let { accountTypesById[it.accountId] }
                val isTransferLeg = counterpartyType == AccountType.ASSET ||
                        counterpartyType == AccountType.LIABILITY
                val amount = leg?.amount ?: 0.0
                val isDebit = leg?.entryType == EntryType.CREDIT
                val ledgerRef = tx.journal.referenceNo
                    .takeIf { it.startsWith("REF-") }
                    ?.removePrefix("REF-")
                ExistingLedgerCandidate(
                    journalId = tx.journal.id,
                    timestamp = tx.journal.timestamp,
                    amount = amount,
                    description = tx.journal.description,
                    fingerprint = BankStatementParser.computeFingerprint(
                        accountId,
                        tx.journal.timestamp,
                        amount,
                        tx.journal.description,
                        ledgerRef
                    ),
                    isDebit = isDebit,
                    referenceNo = tx.journal.referenceNo,
                    isTransferLeg = isTransferLeg
                )
            }
        }

        val candidates = mutableListOf<ExistingLedgerCandidate>()
        val pageSize = 2000
        var offset = 0
        while (true) {
            val page = database.ledgerDao()
                .observeTransactionsForAccount(accountId, limit = pageSize, offset = offset)
                .first()
            for (tx in page) {
                val leg = tx.legs.firstOrNull { it.accountId == accountId }
                val counterpartyType = tx.legs.firstOrNull { it.accountId != accountId }
                    ?.let { accountTypesById[it.accountId] }
                val isTransferLeg = counterpartyType == AccountType.ASSET ||
                        counterpartyType == AccountType.LIABILITY
                val amount = leg?.amount ?: 0.0
                val isDebit = leg?.entryType == EntryType.CREDIT
                val ledgerRef = tx.journal.referenceNo
                    .takeIf { it.startsWith("REF-") }
                    ?.removePrefix("REF-")
                val fp = BankStatementParser.computeFingerprint(
                    accountId,
                    tx.journal.timestamp,
                    amount,
                    tx.journal.description,
                    ledgerRef
                )
                candidates.add(
                    ExistingLedgerCandidate(
                        journalId = tx.journal.id,
                        timestamp = tx.journal.timestamp,
                        amount = amount,
                        description = tx.journal.description,
                        fingerprint = fp,
                        isDebit = isDebit,
                        referenceNo = tx.journal.referenceNo,
                        isTransferLeg = isTransferLeg
                    )
                )
            }
            if (page.size < pageSize) break
            offset += pageSize
        }
        candidates
    }

    suspend fun getMerchantRules(): List<MerchantRuleEntity> = withContext(ioDispatcher) {
        database.stagedImportDao().getAllMerchantRules()
    }

    fun observeMerchantRules(): Flow<List<MerchantRuleEntity>> =
        database.stagedImportDao().observeAllMerchantRules().distinctUntilChanged()

    fun observeFormalLoanSummaries(): Flow<List<DebtLoanSummaryTuple>> =
        database.debtLoanDao().observeDebtLoanSummaries().distinctUntilChanged()

    suspend fun deleteMerchantRule(ruleId: Long) = withContext(ioDispatcher) {
        database.stagedImportDao().deleteMerchantRuleById(ruleId)
    }

    suspend fun saveCustomMerchantRule(
        pattern: String,
        categoryId: Long,
        isExpense: Boolean,
        applyToBothDirections: Boolean = false
    ) = ruleAndDedupDelegate.saveCustomMerchantRule(
        pattern,
        categoryId,
        isExpense,
        applyToBothDirections
    )

    suspend fun updateMerchantRule(
        ruleId: Long,
        pattern: String,
        categoryId: Long,
        isExpense: Boolean
    ): Boolean = ruleAndDedupDelegate.updateMerchantRule(
        ruleId = ruleId,
        pattern = pattern,
        categoryId = categoryId,
        isExpense = isExpense
    )

    suspend fun getPendingCount(): Int = withContext(ioDispatcher) {
        database.stagedImportDao().getPendingCount()
    }

    suspend fun getPendingIdsMatchingKeyword(
        batchId: Long?,
        accountIdFilter: Long?,
        keyword: String,
        isDebit: Boolean
    ): List<Long> = withContext(ioDispatcher) {
        val needle = keyword.trim().lowercase()
        if (needle.isEmpty()) return@withContext emptyList()
        database.stagedImportDao().getPendingKeywordCandidates(
            batchId = batchId,
            accountIdFilter = accountIdFilter,
            isDebit = isDebit
        ).filter { row ->
            row.description.lowercase().contains(needle) ||
                    row.customTitle?.lowercase()?.contains(needle) == true
        }.map { it.id }
    }

    private fun normalizeExplicitPattern(raw: String): String =
        ruleAndDedupDelegate.normalizeExplicitPattern(raw)

    private fun pendingExclusionKey(
        fingerprint: String,
        debitAmount: Double,
        creditAmount: Double
    ): String {
        val roundedDebit = FinancialMathUtils.roundFiat(debitAmount)
        val roundedCredit = FinancialMathUtils.roundFiat(creditAmount)
        val signedCents = if (roundedDebit > 0.0) {
            -(roundedDebit * 100.0).roundToLong()
        } else {
            (roundedCredit * 100.0).roundToLong()
        }
        return "$signedCents|$fingerprint"
    }

    /**
     * Builds a passive merchant -> account lookup from the most recent [limit] non-voided,
     * non-reversal MANUAL & STATEMENT_IMPORT journal entries. Excludes Uncategorized buckets and
     * drops any merchant key that maps to more than one distinct category/account.
     */
    suspend fun loadLedgerHistoryMap(limit: Int = 2000): Map<Pair<String, Boolean>, Long> =
        withContext(ioDispatcher) {
            val allAccounts = database.accountDao().getAllAccounts().associateBy { it.id }
            val recent = database.ledgerDao().getRecentTransactionsForHistory(limit)
            val resolvedByKey = HashMap<Pair<String, Boolean>, Long>()
            val conflictedKeys = HashSet<Pair<String, Boolean>>()

            for (tx in recent) {
                if (tx.legs.size < 2) continue
                val text = tx.journal.bankNarration?.takeIf { it.isNotBlank() }
                    ?: tx.journal.description.substringBefore(" · ").trim()
                val pattern = StatementCategoryMatcher.extractMerchantPattern(text)
                if (pattern.isBlank()) continue

                val expenseLeg =
                    tx.legs.firstOrNull { allAccounts[it.accountId]?.type == AccountType.EXPENSE }
                val incomeLeg =
                    tx.legs.firstOrNull { allAccounts[it.accountId]?.type == AccountType.INCOME }
                val (categoryId, isExpense) = when {
                    expenseLeg != null -> expenseLeg.accountId to true
                    incomeLeg != null -> incomeLeg.accountId to false
                    else -> continue
                }
                val catName =
                    allAccounts[categoryId]?.name?.trim()?.lowercase(Locale.ROOT).orEmpty()
                if (catName.isEmpty() ||
                    catName == "uncategorized" ||
                    catName == "uncategorized income" ||
                    catName == "uncategorized refund"
                ) {
                    continue
                }

                val key = pattern to isExpense
                if (key in conflictedKeys) continue
                val existing = resolvedByKey[key]
                if (existing == null) {
                    resolvedByKey[key] = categoryId
                } else if (existing != categoryId) {
                    resolvedByKey.remove(key)
                    conflictedKeys.add(key)
                }
            }
            resolvedByKey
        }

    /**
     * Moves all parsed statement rows into the Room Sandbox (`staged_transactions`) with
     * calendar-day + ref + amount + bank deduplication (Ledger & Sandbox) and Guided Triage bucketing.
     */
    suspend fun stageStatementRows(
        targetAccountId: Long,
        fileName: String,
        rows: List<ParsedStatementRow>,
        existingCandidates: List<ExistingLedgerCandidate>,
        isCreditCard: Boolean = false,
        sourceFormat: String = "CSV"
    ): Long = withContext(ioDispatcher) {
        val pendingSameAccount = database.stagedImportDao().getPendingByAccount(targetAccountId)
        val ledgerCalCandidates = existingCandidates.map { c ->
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
        val sandboxCalCandidates = pendingSameAccount.map { s ->
            val isDebit = s.debitAmount > 0.0 || s.creditAmount == 0.0
            CalendarCandidate(
                journalId = null,
                stagedId = s.id,
                timestamp = s.timestamp,
                amount = if (isDebit) s.debitAmount else s.creditAmount,
                isDebit = isDebit,
                description = s.description,
                fingerprint = s.fingerprint,
                referenceNo = s.extractedReference?.takeIf { it.isNotBlank() }?.let { "REF-$it" }
                    .orEmpty()
            )
        }
        val dedupIndex = CalendarDayDeduplicator.DedupIndex(
            ledgerCandidates = ledgerCalCandidates,
            pendingSandboxCandidates = sandboxCalCandidates
        )

        val formalLoans = database.debtLoanDao().getAllDebts()
        val allAccounts = database.accountDao().getAllAccounts()
        val loanAccounts = allAccounts.filter { it.subType == AccountSubType.LOAN && it.isActive }
        val categoryDefaultAssetMap = allAccounts
            .filter { it.type == AccountType.EXPENSE }
            .mapNotNull { account -> account.defaultAssetId?.let { account.id to it } }
            .toMap()
        val learnedRules = database.stagedImportDao().getAllMerchantRules()

        val normalizedSource = sourceFormat.ifBlank { "CSV" }.uppercase(Locale.ROOT)
        val now = System.currentTimeMillis()
        val provenIdentityFlags = BooleanArray(rows.size)
        val staged = rows.mapIndexed { index, row ->
            val isDebit = row.debitAmount > 0.0 || row.creditAmount == 0.0
            val amount = if (isDebit) row.debitAmount else row.creditAmount
            val dup = dedupIndex.matchRow(
                timestamp = row.timestamp,
                amount = amount,
                isDebit = isDebit,
                description = row.description,
                fingerprint = row.fingerprint,
                referenceNo = row.extractedReference?.takeIf { it.isNotBlank() }?.let { "REF-$it" }
            )
            provenIdentityFlags[index] = dup.isProvenIdentityMatch
            val isDup = dup.status != StagedDuplicateStatus.NONE
            val hasRuleMatch = StatementCategoryMatcher.hasLearnedRuleMatch(
                description = row.description,
                rawDescription = row.rawDescription,
                isCredit = !isDebit,
                learnedRules = learnedRules
            )
            val triage = StatementTriageClassifier.classifyRow(
                description = row.description,
                rawDescription = row.rawDescription,
                debitAmount = row.debitAmount,
                creditAmount = row.creditAmount,
                isCreditCard = isCreditCard,
                formalLoans = formalLoans,
                loanAccounts = loanAccounts,
                hasLearnedRuleMatch = hasRuleMatch
            )

            var suggestedCatId = row.suggestedCategoryId
            var suggestedCatName = row.suggestedCategoryName
            var matchSource = row.matchSource
            if (suggestedCatId == null &&
                triage.bucket == StagedTriageBucket.EMI_LOAN &&
                triage.matchedLoanCandidate != null
            ) {
                suggestedCatId = triage.matchedLoanCandidate.loanAccountId
                suggestedCatName = "Transfer: ${triage.matchedLoanCandidate.loanName}"
                matchSource = StatementMatchSource.LOAN_EMI
            }

            val rowStatus = if (suggestedCatId == null) {
                StagedRowStatus.UNCATEGORIZED
            } else {
                StagedRowStatus.PENDING
            }
            val defaultAssetId = if (suggestedCatId != null && row.debitAmount > 0.0) {
                categoryDefaultAssetMap[suggestedCatId]
            } else {
                null
            }
            StagedTransactionEntity(
                batchId = 0L,
                targetAccountId = targetAccountId,
                timestamp = row.timestamp,
                description = row.description,
                rawDescription = row.rawDescription,
                extractedReference = row.extractedReference,
                extractedMerchant = row.extractedMerchant,
                paymentRail = row.paymentRail,
                matchSource = matchSource,
                narrationQuality = row.narrationQuality,
                debitAmount = row.debitAmount,
                creditAmount = row.creditAmount,
                balance = row.balance,
                fingerprint = row.fingerprint,
                duplicateStatus = dup.status,
                matchedJournalId = dup.matchedJournalId,
                matchedDescription = dup.matchedDescription,
                suggestedCategoryId = suggestedCatId,
                suggestedCategoryName = suggestedCatName,
                linkedAssetId = defaultAssetId,
                triageBucket = triage.bucket,
                splitLoanPrincipal = row.splitLoanPrincipal,
                isSelectedForMove = !isDup,
                status = rowStatus,
                createdAt = now,
                updatedAt = now
            )
        }
        val newNonDupCount = staged.count { it.duplicateStatus == StagedDuplicateStatus.NONE }
        val nonProvenOrNonExactRows = staged.filterIndexed { index, row ->
            row.duplicateStatus != StagedDuplicateStatus.EXACT_DUPLICATE ||
                    !provenIdentityFlags[index]
        }
        val existingPendingKeys = pendingSameAccount.mapTo(HashSet()) { pending ->
            pendingExclusionKey(
                fingerprint = pending.fingerprint,
                debitAmount = pending.debitAmount,
                creditAmount = pending.creditAmount
            )
        }
        database.withTransaction {
            val latestBatch = database.importBatchDao()
                .findLatestBatchByFileSourceAndAccount(fileName, normalizedSource, targetAccountId)
            val latestLinkedCount = latestBatch?.let {
                database.importBatchDao().countLinkedJournals(it.id)
            } ?: 0

            val resolvedBatchId: Long
            val rowsToInsert: List<StagedTransactionEntity>
            when {
                // Case A1: Re-import where every row is a proven identity exact duplicate
                newNonDupCount == 0 && nonProvenOrNonExactRows.isEmpty() && latestBatch != null -> {
                    resolvedBatchId = latestBatch.id
                    rowsToInsert = if (latestLinkedCount == 0) {
                        staged.filter { row ->
                            pendingExclusionKey(
                                fingerprint = row.fingerprint,
                                debitAmount = row.debitAmount,
                                creditAmount = row.creditAmount
                            ) !in existingPendingKeys
                        }
                    } else {
                        emptyList()
                    }
                }
                // Case B: Re-import with new or fuzzy rows onto an unused batch (same file + source + account)
                latestBatch != null && latestLinkedCount == 0 -> {
                    resolvedBatchId = latestBatch.id
                    val toInsert = staged.filter { row ->
                        pendingExclusionKey(
                            fingerprint = row.fingerprint,
                            debitAmount = row.debitAmount,
                            creditAmount = row.creditAmount
                        ) !in existingPendingKeys
                    }
                    database.importBatchDao().updateBatch(
                        latestBatch.copy(
                            rowCount = maxOf(latestBatch.rowCount, rows.size),
                            importedAt = now
                        )
                    )
                    rowsToInsert = toInsert
                }
                // Case C / A2: Fresh import, committed previous batch with new rows,
                // or committed batch containing non-exact or unproven day+amount matches for review
                else -> {
                    resolvedBatchId = database.importBatchDao().insertBatch(
                        ImportBatchEntity(
                            fileName = fileName,
                            sourceName = normalizedSource,
                            rowCount = rows.size
                        )
                    )
                    rowsToInsert = if (newNonDupCount > 0 || latestBatch == null) {
                        staged
                    } else {
                        nonProvenOrNonExactRows
                    }
                }
            }

            if (rowsToInsert.isNotEmpty()) {
                val assigned = rowsToInsert.map { it.copy(batchId = resolvedBatchId) }
                for (chunk in assigned.chunked(500)) {
                    database.stagedImportDao().insertStagedBatch(chunk)
                }
            }
            resolvedBatchId
        }
    }

    suspend fun hasTriageItemsInBatch(batchId: Long): Boolean = withContext(ioDispatcher) {
        database.stagedImportDao().getPendingByBatch(batchId).any {
            it.triageBucket != StagedTriageBucket.SANDBOX_GENERAL
        }
    }

    enum class LedgerTitleMode(val label: String) {
        MERCHANT_AND_CATEGORY("Merchant · Category"),
        MERCHANT_ONLY("Merchant Only"),
        CATEGORY_ONLY("Category Only"),
        BANK_NARRATION("Bank Narration")
    }

    fun observeStagedRows(batchId: Long) =
        database.stagedImportDao().observePendingByBatch(batchId).distinctUntilChanged()

    fun observeTriageRows(batchId: Long?) =
        database.stagedImportDao().observeTriageRows(batchId).distinctUntilChanged()

    fun observeSandboxAccountSummaries(
        batchId: Long?,
        startTimestamp: Long? = null,
        endTimestamp: Long? = null
    ) = database.stagedImportDao().observeSandboxAccountSummaries(
        batchId = batchId,
        startTimestamp = startTimestamp,
        endTimestamp = endTimestamp
    ).distinctUntilChanged()

    fun observePagedSandboxRows(
        batchId: Long?,
        accountIdFilter: Long?,
        categoryIdFilter: Long? = null,
        tabMode: Int,
        filterMode: Int,
        searchQuery: String,
        limit: Int,
        startTimestamp: Long? = null,
        endTimestamp: Long? = null
    ) = database.stagedImportDao().observePagedSandboxRows(
        batchId = batchId,
        accountIdFilter = accountIdFilter,
        categoryIdFilter = categoryIdFilter,
        tabMode = tabMode,
        filterMode = filterMode,
        searchPattern = searchQuery.trim().lowercase(Locale.ROOT).let {
            if (it.isEmpty()) "" else "%$it%"
        },
        limit = limit,
        startTimestamp = startTimestamp,
        endTimestamp = endTimestamp
    ).distinctUntilChanged()

    fun observeReadyCategoryBreakdown(
        batchId: Long?,
        accountIdFilter: Long?,
        startTimestamp: Long? = null,
        endTimestamp: Long? = null
    ) = database.stagedImportDao().observeReadyCategoryBreakdown(
        batchId = batchId,
        accountIdFilter = accountIdFilter,
        startTimestamp = startTimestamp,
        endTimestamp = endTimestamp
    ).distinctUntilChanged()

    fun observeUncategorizedForGrouping(
        batchId: Long?,
        accountIdFilter: Long?,
        filterMode: Int,
        searchQuery: String,
        startTimestamp: Long? = null,
        endTimestamp: Long? = null
    ) = database.stagedImportDao().observeUncategorizedForGrouping(
        batchId = batchId,
        accountIdFilter = accountIdFilter,
        filterMode = filterMode,
        searchPattern = searchQuery.trim().lowercase(Locale.ROOT).let {
            if (it.isEmpty()) "" else "%$it%"
        },
        startTimestamp = startTimestamp,
        endTimestamp = endTimestamp
    ).distinctUntilChanged()

    suspend fun unclassifyStagedRows(stagedIds: List<Long>) = withContext(ioDispatcher) {
        if (stagedIds.isEmpty()) return@withContext
        val now = System.currentTimeMillis()
        database.withTransaction {
            for (chunk in stagedIds.chunked(500)) {
                database.stagedImportDao().unclassifyStagedRows(chunk, now)
            }
        }
    }

    fun observeAllPendingStagedRows() =
        database.stagedImportDao().observeAllPending().distinctUntilChanged()

    fun observePendingSandboxCount() =
        database.stagedImportDao().observeAllPendingCount().distinctUntilChanged()

    fun observeActiveCapitalAssets() =
        database.assetDao()
            .observeAssetsByStatus(com.fidluc.moneymanager.data.database.model.AssetStatus.ACTIVE)
            .distinctUntilChanged()

    suspend fun updateBulkIncludeRawInNotes(
        batchId: Long?,
        accountIdFilter: Long?,
        readyOnly: Boolean,
        includeRawInNotes: Boolean
    ) = withContext(ioDispatcher) {
        database.stagedImportDao().updateBulkIncludeRawInNotes(
            batchId = batchId,
            accountIdFilter = accountIdFilter,
            readyOnly = readyOnly,
            includeRawInNotes = includeRawInNotes,
            updatedAt = System.currentTimeMillis()
        )
    }

    suspend fun resetSandboxForAccount(batchId: Long?, accountId: Long?): Int =
        withContext(ioDispatcher) {
            when {
                batchId != null -> database.stagedImportDao().deletePendingByBatch(batchId)
                accountId != null -> database.stagedImportDao().deletePendingByAccount(accountId)
                else -> database.stagedImportDao().deleteAllPending()
            }
        }

    suspend fun resetUncategorizedSandbox(batchId: Long?, accountId: Long?): Int =
        withContext(ioDispatcher) {
            database.stagedImportDao().deletePendingUncategorized(batchId, accountId)
        }

    suspend fun toggleStagedRowSelection(stagedId: Long, isSelected: Boolean) =
        withContext(ioDispatcher) {
            database.stagedImportDao().updateSelection(stagedId, isSelected)
        }

    suspend fun overrideStagedCategory(
        stagedId: Long,
        categoryId: Long?,
        categoryName: String,
        description: String,
        isExpense: Boolean,
        learnRule: Boolean = true,
        linkedAssetId: Long? = null
    ) = withContext(ioDispatcher) {
        val status =
            if (categoryId == null) StagedRowStatus.UNCATEGORIZED else StagedRowStatus.PENDING
        val effectiveAssetId = linkedAssetId ?: if (categoryId != null && isExpense) {
            database.accountDao().getAccountById(categoryId)?.defaultAssetId
        } else {
            null
        }
        database.stagedImportDao().updateRowClassification(
            id = stagedId,
            categoryId = categoryId,
            categoryName = categoryName,
            linkedAssetId = effectiveAssetId,
            status = status
        )
        if (learnRule && categoryId != null) {
            val pattern = StatementCategoryMatcher.extractMerchantPattern(description)
            if (pattern.isNotBlank()) {
                upsertMerchantRuleInternal(pattern, categoryId, isExpense)
            }
        }
    }

    suspend fun markRowAsCapitalizeAsset(
        stagedId: Long,
        assetName: String,
        purchaseDate: Long
    ) = withContext(ioDispatcher) {
        val cleanName = assetName.trim()
        if (cleanName.isEmpty()) return@withContext
        database.stagedImportDao().updateRowCapitalizeAsset(
            id = stagedId,
            assetName = cleanName,
            purchaseDate = purchaseDate,
            categoryName = "Capitalize Asset: $cleanName",
            updatedAt = System.currentTimeMillis()
        )
    }

    suspend fun overrideBatchClassification(
        stagedIds: List<Long>,
        categoryId: Long?,
        categoryName: String,
        linkedAssetId: Long? = null,
        keywordPattern: String? = null,
        saveRule: Boolean = false,
        isExpense: Boolean = true,
        triageBucket: StagedTriageBucket? = null,
        splitLoanPrincipal: Boolean = false,
        customTitle: String? = null,
        updateCustomTitle: Boolean = false,
        includeRawInNotes: Boolean = true,
        updateIncludeRaw: Boolean = false
    ) = withContext(ioDispatcher) {
        if (stagedIds.isEmpty()) return@withContext
        val status =
            if (categoryId == null) StagedRowStatus.UNCATEGORIZED else StagedRowStatus.PENDING
        val effectiveAssetId = linkedAssetId ?: if (categoryId != null && isExpense) {
            database.accountDao().getAccountById(categoryId)?.defaultAssetId
        } else {
            null
        }
        val now = System.currentTimeMillis()
        val normalizedTitle = customTitle?.trim()?.takeIf { it.isNotEmpty() }
        database.withTransaction {
            for (chunk in stagedIds.chunked(500)) {
                database.stagedImportDao().updateBatchClassificationFull(
                    ids = chunk,
                    categoryId = categoryId,
                    categoryName = categoryName,
                    updateCustomTitle = updateCustomTitle,
                    customTitle = normalizedTitle,
                    updateIncludeRaw = updateIncludeRaw,
                    includeRawInNotes = includeRawInNotes,
                    linkedAssetId = effectiveAssetId,
                    triageBucket = triageBucket,
                    splitLoanPrincipal = splitLoanPrincipal,
                    status = status,
                    matchSource = when {
                        categoryId == null -> StatementMatchSource.NONE
                        saveRule -> StatementMatchSource.LEARNED_RULE
                        else -> StatementMatchSource.NONE
                    },
                    updateMatchSource = true,
                    updatedAt = now
                )
            }
            if (saveRule && categoryId != null && !keywordPattern.isNullOrBlank()) {
                val normalized = normalizeExplicitPattern(keywordPattern)
                if (normalized.isNotBlank()) {
                    upsertMerchantRuleInternal(normalized, categoryId, isExpense)
                }
            }
        }
    }

    suspend fun confirmBankChargesStage(
        stagedIds: List<Long>,
        targetAccountName: String,
        customCategoryId: Long?,
        customCategoryName: String,
        saveRule: Boolean,
        keywordPatterns: List<String> = emptyList()
    ): Pair<Long, String> = withContext(ioDispatcher) {
        if (stagedIds.isEmpty()) return@withContext (customCategoryId ?: 0L) to customCategoryName
        val (resolvedId, resolvedName) = if (customCategoryId != null && customCategoryId > 0L) {
            customCategoryId to customCategoryName
        } else {
            SystemCategoryProvisioner.ensureBankChargeSubCategory(
                accountDao = database.accountDao(),
                targetAccountName = targetAccountName
            )
        }
        val now = System.currentTimeMillis()
        database.withTransaction {
            for (chunk in stagedIds.chunked(500)) {
                database.stagedImportDao().updateBatchClassificationWithTriage(
                    ids = chunk,
                    categoryId = resolvedId,
                    categoryName = resolvedName,
                    linkedAssetId = null,
                    triageBucket = StagedTriageBucket.SANDBOX_GENERAL,
                    splitLoanPrincipal = false,
                    status = StagedRowStatus.PENDING,
                    updatedAt = now
                )
            }
            if (saveRule) {
                for (pat in keywordPatterns.distinct()) {
                    val norm = normalizeExplicitPattern(pat)
                    if (norm.isNotBlank()) {
                        upsertMerchantRuleInternal(norm, resolvedId, isExpense = true)
                    }
                }
            }
        }
        resolvedId to resolvedName
    }

    suspend fun confirmEmiStage(
        stagedIds: List<Long>,
        loanAccountId: Long,
        loanAccountName: String,
        splitLoanPrincipal: Boolean,
        saveRule: Boolean,
        keywordPatterns: List<String> = emptyList()
    ) = withContext(ioDispatcher) {
        if (stagedIds.isEmpty() || loanAccountId <= 0L) return@withContext
        val label = if (loanAccountName.startsWith("Transfer:", ignoreCase = true)) {
            loanAccountName
        } else {
            "Transfer: $loanAccountName"
        }
        val now = System.currentTimeMillis()
        database.withTransaction {
            for (chunk in stagedIds.chunked(500)) {
                database.stagedImportDao().updateBatchClassificationWithTriage(
                    ids = chunk,
                    categoryId = loanAccountId,
                    categoryName = label,
                    linkedAssetId = null,
                    triageBucket = StagedTriageBucket.SANDBOX_GENERAL,
                    splitLoanPrincipal = splitLoanPrincipal,
                    status = StagedRowStatus.PENDING,
                    updatedAt = now
                )
            }
            if (saveRule) {
                for (pat in keywordPatterns.distinct()) {
                    val norm = normalizeExplicitPattern(pat)
                    if (norm.isNotBlank()) {
                        upsertMerchantRuleInternal(norm, loanAccountId, isExpense = true)
                    }
                }
            }
        }
    }

    data class CategoryProvisionSelection(
        val stagedIds: List<Long>,
        val parentName: String,
        val subCategoryName: String,
        val existingCategoryId: Long? = null,
        val existingCategoryName: String = "",
        val isExpense: Boolean = true,
        val keywordPatterns: List<String> = emptyList()
    )

    suspend fun confirmProvisionedGroups(
        selections: List<CategoryProvisionSelection>,
        saveRule: Boolean
    ): Int = withContext(ioDispatcher) {
        var totalUpdated = 0
        val now = System.currentTimeMillis()
        for (sel in selections) {
            if (sel.stagedIds.isEmpty()) continue
            val (catId, catName) = if (sel.existingCategoryId != null && sel.existingCategoryId > 0L) {
                sel.existingCategoryId to sel.existingCategoryName
            } else if (!sel.isExpense && sel.parentName.equals(
                    SystemCategoryProvisioner.PARENT_SALARY_WAGES,
                    ignoreCase = true
                )
            ) {
                SystemCategoryProvisioner.ensureSalarySubCategory(
                    accountDao = database.accountDao(),
                    employerOrLabel = sel.subCategoryName
                )
            } else if (!sel.isExpense) {
                SystemCategoryProvisioner.ensurePassiveIncomeSubCategory(
                    accountDao = database.accountDao(),
                    subCategoryName = sel.subCategoryName
                )
            } else {
                SystemCategoryProvisioner.ensureUtilitySubCategory(
                    accountDao = database.accountDao(),
                    subCategoryName = sel.subCategoryName
                )
            }

            database.withTransaction {
                for (chunk in sel.stagedIds.chunked(500)) {
                    database.stagedImportDao().updateBatchClassificationWithTriage(
                        ids = chunk,
                        categoryId = catId,
                        categoryName = catName,
                        linkedAssetId = null,
                        triageBucket = StagedTriageBucket.SANDBOX_GENERAL,
                        splitLoanPrincipal = false,
                        status = StagedRowStatus.PENDING,
                        updatedAt = now
                    )
                }
                if (saveRule) {
                    for (pat in sel.keywordPatterns.distinct()) {
                        val norm = normalizeExplicitPattern(pat)
                        if (norm.isNotBlank()) {
                            upsertMerchantRuleInternal(norm, catId, isExpense = sel.isExpense)
                        }
                    }
                }
            }
            totalUpdated += sel.stagedIds.size
        }
        totalUpdated
    }

    suspend fun moveBucketToSandbox(stagedIds: List<Long>) = withContext(ioDispatcher) {
        if (stagedIds.isEmpty()) return@withContext
        val now = System.currentTimeMillis()
        database.withTransaction {
            for (chunk in stagedIds.chunked(500)) {
                database.stagedImportDao().updateTriageBucket(
                    ids = chunk,
                    triageBucket = StagedTriageBucket.SANDBOX_GENERAL,
                    updatedAt = now
                )
            }
        }
    }

    suspend fun recheckPendingDuplicates(batchId: Long?): Int =
        ruleAndDedupDelegate.recheckPendingDuplicates(batchId) { accId, minTs, maxTs ->
            getExistingLedgerCandidates(
                accountId = accId,
                minTimestamp = minTs,
                maxTimestamp = maxTs
            )
        }

    suspend fun discardStagedRows(stagedIds: List<Long>) = withContext(ioDispatcher) {
        if (stagedIds.isEmpty()) return@withContext
        val now = System.currentTimeMillis()
        database.withTransaction {
            for (chunk in stagedIds.chunked(500)) {
                database.stagedImportDao().markDiscarded(chunk, now)
            }
        }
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
        historyMap: Map<Pair<String, Boolean>, Long>? = null
    ): Int = ruleAndDedupDelegate.rerunAutoMatch(
        batchId = batchId,
        expenseCategories = expenseCategories,
        incomeCategories = incomeCategories,
        formalLoans = formalLoans,
        brokerageAccounts = brokerageAccounts,
        primaryBankAccount = primaryBankAccount,
        primaryCashAccount = primaryCashAccount,
        allTransferAccounts = allTransferAccounts,
        overrideWithLearnedRules = overrideWithLearnedRules,
        accountIdFilter = accountIdFilter,
        historyMap = historyMap ?: loadLedgerHistoryMap()
    )

    private suspend fun upsertMerchantRuleInternal(
        pattern: String,
        categoryId: Long,
        isExpense: Boolean
    ) = ruleAndDedupDelegate.upsertMerchantRuleInternal(pattern, categoryId, isExpense)

    suspend fun deleteDuplicatesInStagedBatch(
        batchId: Long?,
        accountIdFilter: Long? = null
    ): Int = withContext(ioDispatcher) {
        when {
            batchId != null && accountIdFilter != null ->
                database.stagedImportDao()
                    .deleteDuplicatesInBatchForAccount(batchId, accountIdFilter)

            batchId != null ->
                database.stagedImportDao().deleteDuplicatesInBatch(batchId)

            accountIdFilter != null ->
                database.stagedImportDao().deleteAllPendingDuplicatesForAccount(accountIdFilter)

            else ->
                database.stagedImportDao().deleteAllPendingDuplicates()
        }
    }

    suspend fun resetSandbox(batchId: Long?): Int = withContext(ioDispatcher) {
        if (batchId != null) {
            database.stagedImportDao().deletePendingByBatch(batchId)
        } else {
            database.stagedImportDao().deleteAllPending()
        }
    }

    /**
     * Ensures default "Uncategorized" Expense and "Uncategorized Income" categories exist in Room.
     */
    suspend fun ensureUncategorizedCategoryIds(): Pair<Long, Long> =
        commitDelegate.ensureUncategorizedCategoryIds()

    suspend fun bulkMoveStagedToLedger(
        batchId: Long?,
        targetAccountId: Long,
        fallbackExpenseId: Long = 0L,
        fallbackIncomeId: Long = 0L,
        onlyCategorized: Boolean = false,
        onlyUncategorized: Boolean = false,
        useRawDescriptions: Boolean = false,
        rawDetailsByFingerprint: Map<String, Pair<String, String?>> = emptyMap(),
        accountIdFilter: Long? = null,
        titleMode: LedgerTitleMode = LedgerTitleMode.MERCHANT_AND_CATEGORY,
        includeRawInNotesForClassified: Boolean = true,
        includeRawInNotesForUncategorized: Boolean = true,
        onSkippedMissingAccount: ((Int) -> Unit)? = null,
        onSkippedZeroAmount: ((Int) -> Unit)? = null,
        onSkippedFilteredOut: ((Int) -> Unit)? = null,
        startTimestamp: Long? = null,
        endTimestamp: Long? = null,
        selectedStagedIds: Set<Long>? = null
    ): Int = commitDelegate.bulkMoveStagedToLedger(
        batchId = batchId,
        targetAccountId = targetAccountId,
        fallbackExpenseId = fallbackExpenseId,
        fallbackIncomeId = fallbackIncomeId,
        onlyCategorized = onlyCategorized,
        onlyUncategorized = onlyUncategorized,
        useRawDescriptions = useRawDescriptions,
        rawDetailsByFingerprint = rawDetailsByFingerprint,
        accountIdFilter = accountIdFilter,
        titleMode = titleMode,
        includeRawInNotesForClassified = includeRawInNotesForClassified,
        includeRawInNotesForUncategorized = includeRawInNotesForUncategorized,
        onSkippedMissingAccount = onSkippedMissingAccount,
        onSkippedZeroAmount = onSkippedZeroAmount,
        onSkippedFilteredOut = onSkippedFilteredOut,
        startTimestamp = startTimestamp,
        endTimestamp = endTimestamp,
        selectedStagedIds = selectedStagedIds
    )

    suspend fun importStatementTransactions(
        targetAccountId: Long,
        fallbackCategoryId: Long,
        rows: List<ParsedStatementRow>
    ): Int = commitDelegate.importStatementTransactions(
        targetAccountId = targetAccountId,
        fallbackCategoryId = fallbackCategoryId,
        rows = rows
    )

    suspend fun createInlineAccountWithDomainRecord(
        name: String,
        type: AccountType,
        subType: AccountSubType,
        initialBalance: Double = 0.0,
        annualInterestRate: Double = 0.0
    ): Long = commitDelegate.createInlineAccountWithDomainRecord(
        name = name,
        type = type,
        subType = subType,
        initialBalance = initialBalance,
        annualInterestRate = annualInterestRate
    )

    fun observeImportBatchById(batchId: Long): Flow<ImportBatchEntity?> =
        database.importBatchDao().observeBatchById(batchId).distinctUntilChanged()

    /**
     * Updates a committed STATEMENT_IMPORT transaction's title and category/transfer account
     * in place (preserving sourceType, importBatchId, paymentRail, bankNarration, and referenceNo)
     * and optionally saves a MerchantRuleEntity for future imports.
     */
    suspend fun updateImportedTransactionAndRule(
        journalId: Long,
        newTitle: String,
        newCategoryId: Long,
        isExpense: Boolean,
        saveRule: Boolean,
        rulePattern: String,
        replacedAccountId: Long? = null
    ) = withContext(ioDispatcher) {
        database.withTransaction {
            val existing = database.ledgerDao().getJournalWithLegsById(journalId)
                ?: return@withTransaction
            val allAccounts = database.accountDao().getAllAccounts().associateBy { it.id }
            val updatedLegs = if (existing.legs.size == 2) {
                val categoryLegIndex = replacedAccountId?.let { targetId ->
                    existing.legs.indexOfFirst { it.accountId == targetId }.takeIf { it >= 0 }
                } ?: existing.legs.indexOfFirst { leg ->
                    val accType = allAccounts[leg.accountId]?.type
                    accType == AccountType.EXPENSE || accType == AccountType.INCOME
                }.takeIf { it >= 0 } ?: existing.legs.indexOfFirst { leg ->
                    if (isExpense) leg.entryType == EntryType.DEBIT else leg.entryType == EntryType.CREDIT
                }.takeIf { it >= 0 } ?: 0
                val counterpartyLegIndex = if (categoryLegIndex == 0) 1 else 0
                val counterpartyAccountId = existing.legs[counterpartyLegIndex].accountId
                require(newCategoryId != counterpartyAccountId) {
                    "Cannot transfer an account to itself."
                }
                existing.legs.mapIndexed { idx, leg ->
                    if (idx == categoryLegIndex) leg.copy(accountId = newCategoryId) else leg
                }
            } else {
                existing.legs
            }
            val updatedJournal = existing.journal.copy(
                description = newTitle.trim().ifBlank { existing.journal.description },
                updatedAt = System.currentTimeMillis()
            )
            val existingAllocations =
                database.ledgerDao().getEnvelopeTransactionsByJournalId(journalId)
            database.ledgerDao().updateBalancedTransaction(
                journalId = journalId,
                journal = updatedJournal,
                legs = updatedLegs,
                envelopeAllocations = existingAllocations
            )
            if (saveRule && rulePattern.isNotBlank()) {
                val normalized = normalizeExplicitPattern(rulePattern)
                if (normalized.isNotBlank()) {
                    upsertMerchantRuleInternal(normalized, newCategoryId, isExpense)
                }
            }
        }
    }

    /**
     * Attaches missing bank metadata (referenceNo, paymentRail, bankNarration) from a flagged
     * duplicate staged row onto its matched existing Ledger transaction without altering the
     * user's manual title, category, legs, or notes. Marks the staged row DISCARDED.
     */
    suspend fun attachMetadataToMatchedLedgerRow(
        stagedId: Long,
        allowRawNarration: Boolean = true
    ): Boolean =
        withContext(ioDispatcher) {
            val staged =
                database.stagedImportDao().getStagedById(stagedId) ?: return@withContext false
            val matchedJournalId = staged.matchedJournalId ?: return@withContext false
            database.withTransaction {
                val existing = database.ledgerDao().getJournalWithLegsById(matchedJournalId)
                    ?: return@withTransaction false

                val now = System.currentTimeMillis()
                val candidateRef = staged.extractedReference?.trim()?.takeIf { it.isNotEmpty() }
                    ?.let { "REF-$it" }
                val nextRef = if (existing.journal.referenceNo.isBlank() && candidateRef != null) {
                    candidateRef
                } else {
                    existing.journal.referenceNo
                }
                val nextRail =
                    if (existing.journal.paymentRail.isNullOrBlank() && !staged.paymentRail.isNullOrBlank()) {
                        staged.paymentRail
                    } else {
                        existing.journal.paymentRail
                    }
                val rawCandidate =
                    (staged.rawDescription ?: staged.description).trim().takeIf { it.isNotEmpty() }
                val nextNarration = if (
                    allowRawNarration &&
                    staged.includeRawInNotes &&
                    existing.journal.bankNarration.isNullOrBlank() &&
                    rawCandidate != null
                ) {
                    rawCandidate
                } else {
                    existing.journal.bankNarration
                }

                val updatedJournal = existing.journal.copy(
                    referenceNo = nextRef,
                    paymentRail = nextRail,
                    bankNarration = nextNarration,
                    updatedAt = now
                )
                val existingAllocations =
                    database.ledgerDao().getEnvelopeTransactionsByJournalId(matchedJournalId)
                database.ledgerDao().updateBalancedTransaction(
                    journalId = matchedJournalId,
                    journal = updatedJournal,
                    legs = existing.legs,
                    envelopeAllocations = existingAllocations
                )
                database.stagedImportDao().markDiscarded(listOf(stagedId), now)
                true
            }
        }
}
