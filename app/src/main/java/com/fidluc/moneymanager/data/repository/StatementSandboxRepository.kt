package com.fidluc.moneymanager.data.repository

import androidx.room.withTransaction
import com.fidluc.moneymanager.core.data.portability.BankStatementParser
import com.fidluc.moneymanager.core.data.portability.CalendarCandidate
import com.fidluc.moneymanager.core.data.portability.CalendarDayDeduplicator
import com.fidluc.moneymanager.core.data.portability.ExistingLedgerCandidate
import com.fidluc.moneymanager.core.data.portability.ParsedStatementRow
import com.fidluc.moneymanager.core.data.portability.StatementCategoryMatcher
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
import com.fidluc.moneymanager.domain.statements.StatementTriageClassifier
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.util.Locale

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
        if (minTimestamp != null && maxTimestamp != null) {
            val rows = database.ledgerDao().getTransactionsForAccountInRange(
                accountId = accountId,
                startTime = minTimestamp - FUZZY_WINDOW_PADDING_MS,
                endTime = maxTimestamp + FUZZY_WINDOW_PADDING_MS
            )
            return@withContext rows.map { tx ->
                val leg = tx.legs.firstOrNull { it.accountId == accountId }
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
                    referenceNo = tx.journal.referenceNo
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
                        referenceNo = tx.journal.referenceNo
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

    /**
     * Moves all parsed statement rows into the Room Sandbox (`staged_transactions`) with
     * calendar-day + amount + bank deduplication (Ledger & Sandbox) and Guided Triage bucketing.
     */
    suspend fun stageStatementRows(
        targetAccountId: Long,
        fileName: String,
        rows: List<ParsedStatementRow>,
        existingCandidates: List<ExistingLedgerCandidate>,
        isCreditCard: Boolean = false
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
                referenceNo = c.referenceNo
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
                fingerprint = s.fingerprint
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
            .filter { it.type == AccountType.EXPENSE && it.defaultAssetId != null }
            .associate { it.id to it.defaultAssetId!! }
        val learnedRules = database.stagedImportDao().getAllMerchantRules()

        val batchId = database.importBatchDao().insertBatch(
            ImportBatchEntity(
                fileName = fileName,
                sourceName = "STATEMENT_SANDBOX",
                rowCount = rows.size
            )
        )
        val now = System.currentTimeMillis()
        val staged = rows.map { row ->
            val isDebit = row.debitAmount > 0.0 || row.creditAmount == 0.0
            val amount = if (isDebit) row.debitAmount else row.creditAmount
            val dup = dedupIndex.matchRow(
                timestamp = row.timestamp,
                amount = amount,
                isDebit = isDebit,
                description = row.description,
                fingerprint = row.fingerprint,
                referenceNo = row.extractedReference?.let { "REF-${it.take(32)}" }
            )
            val isDup = dup.status != StagedDuplicateStatus.NONE
            val hasRuleMatch = StatementCategoryMatcher.hasLearnedRuleMatch(
                description = row.description,
                isCredit = !isDebit,
                learnedRules = learnedRules
            )
            val triage = StatementTriageClassifier.classifyRow(
                description = row.description,
                debitAmount = row.debitAmount,
                creditAmount = row.creditAmount,
                isCreditCard = isCreditCard,
                formalLoans = formalLoans,
                loanAccounts = loanAccounts,
                hasLearnedRuleMatch = hasRuleMatch
            )

            var suggestedCatId = row.suggestedCategoryId
            var suggestedCatName = row.suggestedCategoryName
            if (suggestedCatId == null &&
                triage.bucket == StagedTriageBucket.EMI_LOAN &&
                triage.matchedLoanCandidate != null
            ) {
                suggestedCatId = triage.matchedLoanCandidate.loanAccountId
                suggestedCatName = "Transfer: ${triage.matchedLoanCandidate.loanName}"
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
                batchId = batchId,
                targetAccountId = targetAccountId,
                timestamp = row.timestamp,
                description = row.description,
                rawDescription = row.rawDescription,
                extractedReference = row.extractedReference,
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
        database.withTransaction {
            for (chunk in staged.chunked(500)) {
                database.stagedImportDao().insertStagedBatch(chunk)
            }
        }
        batchId
    }

    suspend fun hasTriageItemsInBatch(batchId: Long): Boolean = withContext(ioDispatcher) {
        database.stagedImportDao().getPendingByBatch(batchId).any {
            it.triageBucket != StagedTriageBucket.SANDBOX_GENERAL
        }
    }

    enum class LedgerTitleMode(val label: String) {
        CLEAN_CATEGORY_MERCHANT("Category / Transfer"),
        CLEAN_MERCHANT_ONLY("Merchant Name"),
        BANK_NARRATION("Bank Narration")
    }

    fun observeStagedRows(batchId: Long) =
        database.stagedImportDao().observePendingByBatch(batchId).distinctUntilChanged()

    fun observeTriageRows(batchId: Long?) =
        database.stagedImportDao().observeTriageRows(batchId).distinctUntilChanged()

    fun observeSandboxAccountSummaries(batchId: Long?) =
        database.stagedImportDao().observeSandboxAccountSummaries(batchId).distinctUntilChanged()

    fun observePagedSandboxRows(
        batchId: Long?,
        accountIdFilter: Long?,
        categoryIdFilter: Long? = null,
        tabMode: Int,
        filterMode: Int,
        searchQuery: String,
        limit: Int
    ) = database.stagedImportDao().observePagedSandboxRows(
        batchId = batchId,
        accountIdFilter = accountIdFilter,
        categoryIdFilter = categoryIdFilter,
        tabMode = tabMode,
        filterMode = filterMode,
        searchPattern = searchQuery.trim().lowercase(Locale.ROOT).let {
            if (it.isEmpty()) "" else "%$it%"
        },
        limit = limit
    ).distinctUntilChanged()

    fun observeReadyCategoryBreakdown(
        batchId: Long?,
        accountIdFilter: Long?
    ) = database.stagedImportDao().observeReadyCategoryBreakdown(
        batchId = batchId,
        accountIdFilter = accountIdFilter
    ).distinctUntilChanged()

    fun observeUncategorizedForGrouping(
        batchId: Long?,
        accountIdFilter: Long?,
        filterMode: Int,
        searchQuery: String
    ) = database.stagedImportDao().observeUncategorizedForGrouping(
        batchId = batchId,
        accountIdFilter = accountIdFilter,
        filterMode = filterMode,
        searchPattern = searchQuery.trim().lowercase(Locale.ROOT).let {
            if (it.isEmpty()) "" else "%$it%"
        }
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
        accountIdFilter: Long? = null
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
        accountIdFilter = accountIdFilter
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
        useRawDescriptions: Boolean = false,
        rawDetailsByFingerprint: Map<String, Pair<String, String?>> = emptyMap(),
        accountIdFilter: Long? = null,
        titleMode: LedgerTitleMode = LedgerTitleMode.CLEAN_CATEGORY_MERCHANT,
        includeRawInNotesForClassified: Boolean = true,
        includeRawInNotesForUncategorized: Boolean = true
    ): Int = commitDelegate.bulkMoveStagedToLedger(
        batchId = batchId,
        targetAccountId = targetAccountId,
        fallbackExpenseId = fallbackExpenseId,
        fallbackIncomeId = fallbackIncomeId,
        onlyCategorized = onlyCategorized,
        useRawDescriptions = useRawDescriptions,
        rawDetailsByFingerprint = rawDetailsByFingerprint,
        accountIdFilter = accountIdFilter,
        titleMode = titleMode,
        includeRawInNotesForClassified = includeRawInNotesForClassified,
        includeRawInNotesForUncategorized = includeRawInNotesForUncategorized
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
        initialBalance: Double = 0.0
    ): Long = commitDelegate.createInlineAccountWithDomainRecord(
        name = name,
        type = type,
        subType = subType,
        initialBalance = initialBalance
    )
}
