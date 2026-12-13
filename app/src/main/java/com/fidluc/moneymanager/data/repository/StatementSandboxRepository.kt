package com.fidluc.moneymanager.data.repository

import androidx.room.withTransaction
import com.fidluc.moneymanager.core.data.portability.BankStatementParser
import com.fidluc.moneymanager.core.data.portability.ExistingLedgerCandidate
import com.fidluc.moneymanager.core.data.portability.FuzzyDuplicateMatcher
import com.fidluc.moneymanager.core.data.portability.ParsedStatementRow
import com.fidluc.moneymanager.core.data.portability.StatementCategoryMatcher
import com.fidluc.moneymanager.core.utils.FinancialMathUtils
import com.fidluc.moneymanager.data.database.MoneyManagerDatabase
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.ImportBatchEntity
import com.fidluc.moneymanager.data.database.entity.JournalEntryEntity
import com.fidluc.moneymanager.data.database.entity.LedgerEntryEntity
import com.fidluc.moneymanager.data.database.entity.MerchantRuleEntity
import com.fidluc.moneymanager.data.database.entity.StagedDuplicateStatus
import com.fidluc.moneymanager.data.database.entity.StagedRowStatus
import com.fidluc.moneymanager.data.database.entity.StagedTransactionEntity
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.EntryType
import com.fidluc.moneymanager.data.database.model.SourceType
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.roundToLong

/**
 * Dedicated repository for Statement Sandbox staging, date-windowed duplicate detection,
 * learned merchant rules, and atomic bulk ledger commits.
 */
class StatementSandboxRepository(
    private val database: MoneyManagerDatabase,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {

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
                val amount = tx.legs.firstOrNull { it.accountId == accountId }?.amount ?: 0.0
                ExistingLedgerCandidate(
                    journalId = tx.journal.id,
                    timestamp = tx.journal.timestamp,
                    amount = amount,
                    description = tx.journal.description,
                    fingerprint = BankStatementParser.computeFingerprint(
                        accountId,
                        tx.journal.timestamp,
                        amount,
                        tx.journal.description
                    )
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
                val amount = tx.legs.firstOrNull { it.accountId == accountId }?.amount ?: 0.0
                val fp = BankStatementParser.computeFingerprint(
                    accountId,
                    tx.journal.timestamp,
                    amount,
                    tx.journal.description
                )
                candidates.add(
                    ExistingLedgerCandidate(
                        journalId = tx.journal.id,
                        timestamp = tx.journal.timestamp,
                        amount = amount,
                        description = tx.journal.description,
                        fingerprint = fp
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

    /**
     * Moves all parsed statement rows into the Room Sandbox (`staged_transactions`) with
     * 2-tier duplicate indicators and learned-rule categorization.
     */
    suspend fun stageStatementRows(
        targetAccountId: Long,
        fileName: String,
        rows: List<ParsedStatementRow>,
        existingCandidates: List<ExistingLedgerCandidate>
    ): Long = withContext(ioDispatcher) {
        val byFingerprint = existingCandidates.associateBy { it.fingerprint }
        val batchId = database.importBatchDao().insertBatch(
            ImportBatchEntity(
                fileName = fileName,
                sourceName = "STATEMENT_SANDBOX",
                rowCount = rows.size
            )
        )
        val now = System.currentTimeMillis()
        val staged = rows.map { row ->
            val amount = if (row.debitAmount > 0.0) row.debitAmount else row.creditAmount
            val dup = FuzzyDuplicateMatcher.matchCandidate(
                timestamp = row.timestamp,
                amount = amount,
                description = row.description,
                fingerprint = row.fingerprint,
                existingByFingerprint = byFingerprint,
                existingWindow = existingCandidates
            )
            val isDup = dup.status != StagedDuplicateStatus.NONE
            val rowStatus = if (row.suggestedCategoryId == null) {
                StagedRowStatus.UNCATEGORIZED
            } else {
                StagedRowStatus.PENDING
            }
            StagedTransactionEntity(
                batchId = batchId,
                targetAccountId = targetAccountId,
                timestamp = row.timestamp,
                description = row.description,
                debitAmount = row.debitAmount,
                creditAmount = row.creditAmount,
                balance = row.balance,
                fingerprint = row.fingerprint,
                duplicateStatus = dup.status,
                matchedJournalId = dup.matchedJournalId,
                matchedDescription = dup.matchedDescription,
                suggestedCategoryId = row.suggestedCategoryId,
                suggestedCategoryName = row.suggestedCategoryName,
                isSelectedForMove = !isDup,
                status = rowStatus,
                createdAt = now,
                updatedAt = now
            )
        }
        database.stagedImportDao().insertStagedBatch(staged)
        batchId
    }

    fun observeStagedRows(batchId: Long) =
        database.stagedImportDao().observePendingByBatch(batchId)

    fun observeAllPendingStagedRows() =
        database.stagedImportDao().observeAllPending()

    fun observePendingSandboxCount() =
        database.stagedImportDao().observeAllPendingCount()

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
        learnRule: Boolean = true
    ) = withContext(ioDispatcher) {
        val status =
            if (categoryId == null) StagedRowStatus.UNCATEGORIZED else StagedRowStatus.PENDING
        database.stagedImportDao().updateCategoryOverride(
            id = stagedId,
            categoryId = categoryId,
            categoryName = categoryName,
            status = status
        )
        if (learnRule && categoryId != null) {
            val pattern = StatementCategoryMatcher.extractMerchantPattern(description)
            if (pattern.isNotBlank()) {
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
        }
    }

    suspend fun deleteDuplicatesInStagedBatch(batchId: Long?): Int = withContext(ioDispatcher) {
        if (batchId != null) {
            database.stagedImportDao().deleteDuplicatesInBatch(batchId)
        } else {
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
    suspend fun ensureUncategorizedCategoryIds(): Pair<Long, Long> = withContext(ioDispatcher) {
        val allAccounts = database.accountDao().getAllAccounts()
        val expenseId = allAccounts
            .firstOrNull {
                it.type == AccountType.EXPENSE && it.name.equals(
                    "Uncategorized",
                    ignoreCase = true
                )
            }?.id
            ?: database.accountDao().insertAccount(
                AccountEntity(
                    name = "Uncategorized",
                    type = AccountType.EXPENSE,
                    subType = AccountSubType.EXPENSE_CATEGORY
                )
            )
        val incomeId = allAccounts
            .firstOrNull {
                it.type == AccountType.INCOME && it.name.equals(
                    "Uncategorized Income",
                    ignoreCase = true
                )
            }?.id
            ?: database.accountDao().insertAccount(
                AccountEntity(
                    name = "Uncategorized Income",
                    type = AccountType.INCOME,
                    subType = AccountSubType.INCOME_CATEGORY
                )
            )
        expenseId to incomeId
    }

    /**
     * Atomically bulk-moves selected Sandbox rows into the double-entry ledger.
     * When [onlyCategorized] is true, uncategorized rows remain safely in Sandbox for later review.
     */
    suspend fun bulkMoveStagedToLedger(
        batchId: Long?,
        targetAccountId: Long,
        fallbackExpenseId: Long = 0L,
        fallbackIncomeId: Long = 0L,
        onlyCategorized: Boolean = false,
        useRawDescriptions: Boolean = false,
        rawDetailsByFingerprint: Map<String, Pair<String, String?>> = emptyMap()
    ): Int = withContext(ioDispatcher) {
        val stagedRows = if (batchId != null) {
            database.stagedImportDao().getPendingByBatch(batchId)
        } else {
            database.stagedImportDao().getAllPending()
        }.filter { row ->
            row.isSelectedForMove && (!onlyCategorized || (row.suggestedCategoryId != null && row.suggestedCategoryId > 0L))
        }
        if (stagedRows.isEmpty()) return@withContext 0

        val (defaultUncatExpenseId, defaultUncatIncomeId) = if (onlyCategorized) {
            0L to 0L
        } else {
            ensureUncategorizedCategoryIds()
        }
        val uncategorizedExpenseId = fallbackExpenseId.takeIf { it > 0L } ?: defaultUncatExpenseId
        val uncategorizedIncomeId = fallbackIncomeId.takeIf { it > 0L } ?: defaultUncatIncomeId

        var movedCount = 0
        val now = System.currentTimeMillis()
        val oneDayMs = 86_400_000L

        // Paged commit (200 rows/page) keeps peak RAM flat on low-budget devices
        for (page in stagedRows.chunked(200)) {
            val minTs = page.minOf { it.timestamp }
            val maxTs = page.maxOf { it.timestamp }
            val windowTx = database.ledgerDao().getTransactionsForAccountInRange(
                accountId = targetAccountId,
                startTime = minTs - oneDayMs,
                endTime = maxTs + oneDayMs
            )
            val existingRefOrFp = HashSet<String>(windowTx.size * 2)
            val existingSignedCents = HashMap<Long, MutableList<Long>>(windowTx.size)
            for (tx in windowTx) {
                val ref = tx.journal.referenceNo
                if (ref.startsWith("REF-")) existingRefOrFp.add(ref)
                val leg = tx.legs.firstOrNull { it.accountId == targetAccountId } ?: continue
                val cents = (FinancialMathUtils.roundFiat(leg.amount) * 100.0).roundToLong()
                val signedCents = if (leg.entryType == EntryType.DEBIT) cents else -cents
                existingSignedCents.getOrPut(signedCents) { ArrayList(2) }.add(tx.journal.timestamp)
                existingRefOrFp.add(
                    BankStatementParser.computeFingerprint(
                        targetAccountId,
                        tx.journal.timestamp,
                        leg.amount,
                        tx.journal.description
                    )
                )
            }

            val handledIds = ArrayList<Long>(page.size)
            for (chunk in page.chunked(100)) {
                database.withTransaction {
                    for (row in chunk) {
                        val roundedDebit = FinancialMathUtils.roundFiat(row.debitAmount)
                        val roundedCredit = FinancialMathUtils.roundFiat(row.creditAmount)
                        if (roundedDebit <= 0.0 && roundedCredit <= 0.0) continue

                        val rowTargetAccountId =
                            row.targetAccountId.takeIf { it > 0L } ?: targetAccountId
                        val rawDetails = rawDetailsByFingerprint[row.fingerprint]
                        val finalTitle = if (useRawDescriptions && rawDetails != null) {
                            rawDetails.first.ifBlank { row.description }
                        } else {
                            row.description
                        }
                        val refNo = rawDetails?.second?.let { "REF-${it.take(32)}" }
                            ?: "IMPORT-${row.timestamp}"
                        val signedCents = if (roundedDebit > 0.0) {
                            -(roundedDebit * 100.0).roundToLong()
                        } else {
                            (roundedCredit * 100.0).roundToLong()
                        }

                        // O(1) commit-time duplicate safety net (ref/fingerprint OR +/-1d same signed amount)
                        val isRefOrFpDup = (refNo.startsWith("REF-") && refNo in existingRefOrFp) ||
                                (row.fingerprint in existingRefOrFp)
                        val isDateAmountDup = rowTargetAccountId == targetAccountId &&
                                existingSignedCents[signedCents]?.any { abs(it - row.timestamp) <= oneDayMs } == true
                        if (isRefOrFpDup || isDateAmountDup) {
                            handledIds.add(row.id)
                            continue
                        }

                        val extraNote = buildString {
                            val ref = rawDetails?.second
                            if (!ref.isNullOrBlank()) append(" | Ref: $ref")
                            if (!useRawDescriptions && rawDetails != null && rawDetails.first != row.description) {
                                append(" | Raw: ${rawDetails.first}")
                            }
                        }
                        if (roundedDebit > 0.0) {
                            val catId = row.suggestedCategoryId?.takeIf { it > 0L }
                                ?: uncategorizedExpenseId
                            val journal = JournalEntryEntity(
                                timestamp = row.timestamp,
                                description = finalTitle,
                                referenceNo = refNo,
                                sourceType = SourceType.CSV_IMPORT,
                                importBatchId = row.batchId,
                                updatedAt = now
                            )
                            val debitNote = "Imported statement debit$extraNote"
                            val legs = listOf(
                                LedgerEntryEntity(
                                    journalId = 0,
                                    accountId = catId,
                                    amount = roundedDebit,
                                    entryType = EntryType.DEBIT,
                                    notes = debitNote
                                ),
                                LedgerEntryEntity(
                                    journalId = 0,
                                    accountId = rowTargetAccountId,
                                    amount = roundedDebit,
                                    entryType = EntryType.CREDIT,
                                    notes = debitNote
                                )
                            )
                            database.ledgerDao().insertBalancedTransaction(journal, legs)
                            handledIds.add(row.id)
                            movedCount++
                        } else if (roundedCredit > 0.0) {
                            val catId =
                                row.suggestedCategoryId?.takeIf { it > 0L } ?: uncategorizedIncomeId
                            val journal = JournalEntryEntity(
                                timestamp = row.timestamp,
                                description = finalTitle,
                                referenceNo = refNo,
                                sourceType = SourceType.CSV_IMPORT,
                                importBatchId = row.batchId,
                                updatedAt = now
                            )
                            val creditNote = "Imported statement credit$extraNote"
                            val legs = listOf(
                                LedgerEntryEntity(
                                    journalId = 0,
                                    accountId = rowTargetAccountId,
                                    amount = roundedCredit,
                                    entryType = EntryType.DEBIT,
                                    notes = creditNote
                                ),
                                LedgerEntryEntity(
                                    journalId = 0,
                                    accountId = catId,
                                    amount = roundedCredit,
                                    entryType = EntryType.CREDIT,
                                    notes = creditNote
                                )
                            )
                            database.ledgerDao().insertBalancedTransaction(journal, legs)
                            handledIds.add(row.id)
                            movedCount++
                        }

                        if (refNo.startsWith("REF-")) existingRefOrFp.add(refNo)
                        existingRefOrFp.add(row.fingerprint)
                        existingSignedCents.getOrPut(signedCents) { ArrayList(2) }
                            .add(row.timestamp)
                    }
                }
            }
            if (handledIds.isNotEmpty()) {
                database.stagedImportDao().markMoved(handledIds, now)
            }
        }
        movedCount
    }

    /**
     * Atomically commits parsed statement transactions into the double-entry ledger.
     */
    suspend fun importStatementTransactions(
        targetAccountId: Long,
        fallbackCategoryId: Long,
        rows: List<ParsedStatementRow>
    ): Int = withContext(ioDispatcher) {
        val incomeAccount =
            database.accountDao().getAllAccounts().firstOrNull { it.type == AccountType.INCOME }
        val uncategorizedIncomeId = incomeAccount?.id ?: database.accountDao().insertAccount(
            AccountEntity(
                name = "Uncategorized Income",
                type = AccountType.INCOME,
                subType = AccountSubType.INCOME_CATEGORY
            )
        )

        val eligibleRows = rows.filter { !it.isDuplicate && it.isIncluded }
        var count = 0
        for (chunk in eligibleRows.chunked(100)) {
            database.withTransaction {
                for (row in chunk) {
                    val roundedDebit = FinancialMathUtils.roundFiat(row.debitAmount)
                    val roundedCredit = FinancialMathUtils.roundFiat(row.creditAmount)

                    if (roundedDebit > 0.0) {
                        val debitCategoryId =
                            row.suggestedCategoryId?.takeIf { it > 0L } ?: fallbackCategoryId
                        val journal = JournalEntryEntity(
                            timestamp = row.timestamp,
                            description = row.description,
                            referenceNo = "IMPORT-${row.timestamp}",
                            sourceType = SourceType.CSV_IMPORT
                        )
                        val legs = listOf(
                            LedgerEntryEntity(
                                journalId = 0,
                                accountId = debitCategoryId,
                                amount = roundedDebit,
                                entryType = EntryType.DEBIT,
                                notes = "Imported statement debit"
                            ),
                            LedgerEntryEntity(
                                journalId = 0,
                                accountId = targetAccountId,
                                amount = roundedDebit,
                                entryType = EntryType.CREDIT,
                                notes = "Imported statement debit"
                            )
                        )
                        database.ledgerDao().insertBalancedTransaction(journal, legs)
                        count++
                    } else if (roundedCredit > 0.0) {
                        val creditCategoryId =
                            row.suggestedCategoryId?.takeIf { it > 0L } ?: uncategorizedIncomeId
                        val journal = JournalEntryEntity(
                            timestamp = row.timestamp,
                            description = row.description,
                            referenceNo = "IMPORT-${row.timestamp}",
                            sourceType = SourceType.CSV_IMPORT
                        )
                        val legs = listOf(
                            LedgerEntryEntity(
                                journalId = 0,
                                accountId = targetAccountId,
                                amount = roundedCredit,
                                entryType = EntryType.DEBIT,
                                notes = "Imported statement credit"
                            ),
                            LedgerEntryEntity(
                                journalId = 0,
                                accountId = creditCategoryId,
                                amount = roundedCredit,
                                entryType = EntryType.CREDIT,
                                notes = "Imported statement credit"
                            )
                        )
                        database.ledgerDao().insertBalancedTransaction(journal, legs)
                        count++
                    }
                }
            }
        }
        count
    }
}
