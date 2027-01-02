package com.fidluc.moneymanager.data.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.fidluc.moneymanager.data.database.entity.EnvelopeTransactionEntity
import com.fidluc.moneymanager.data.database.entity.JournalEntryEntity
import com.fidluc.moneymanager.data.database.entity.LedgerEntryEntity
import com.fidluc.moneymanager.data.database.entity.TransactionFtsEntity
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.EntryType
import com.fidluc.moneymanager.data.database.model.JournalWithLegs
import com.fidluc.moneymanager.data.database.model.SourceType
import kotlinx.coroutines.flow.Flow
import kotlin.math.abs

/**
 * Core double-entry ledger Data Access Object.
 * Enforces atomic balanced writes (abs(debits - credits) < 0.0001) inside SQLite transactions,
 * full-text search indexing, and soft/hard delete options with clean cascade.
 */
@Dao
interface LedgerDao {

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertJournalEntry(entry: JournalEntryEntity): Long

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertLedgerEntries(entries: List<LedgerEntryEntity>): List<Long>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertEnvelopeTransactions(entries: List<EnvelopeTransactionEntity>): List<Long>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFtsIndex(fts: TransactionFtsEntity)

    @Update
    suspend fun updateJournalEntry(entry: JournalEntryEntity)

    @Query("DELETE FROM ledger_entries WHERE journal_id = :journalId")
    suspend fun deleteLedgerEntriesByJournalId(journalId: Long)

    @Query("SELECT * FROM envelope_transactions WHERE journal_entry_id = :journalId")
    suspend fun getEnvelopeTransactionsByJournalId(journalId: Long): List<EnvelopeTransactionEntity>

    @Query("DELETE FROM envelope_transactions WHERE journal_entry_id = :journalId AND movement_source != 'BACKFILL'")
    suspend fun deleteNonBackfillEnvelopeTransactionsByJournalId(journalId: Long)

    @Query("DELETE FROM envelope_transactions WHERE journal_entry_id = :journalId")
    suspend fun deleteEnvelopeTransactionsByJournalId(journalId: Long)

    @Query("DELETE FROM transactions_fts WHERE rowid = :rowid")
    suspend fun deleteFtsIndex(rowid: Long)

    @Query("DELETE FROM journal_entries WHERE id = :journalId")
    suspend fun deleteJournalEntryById(journalId: Long)

    @Query("UPDATE journal_entries SET is_voided = 1, updated_at = :updatedAt WHERE id = :journalId")
    suspend fun markJournalVoided(
        journalId: Long,
        updatedAt: Long = System.currentTimeMillis()
    )

    @Query("SELECT * FROM journal_entries WHERE id = :journalId LIMIT 1")
    suspend fun getJournalEntryById(journalId: Long): JournalEntryEntity?

    @Query("SELECT * FROM journal_entries WHERE id IN (:ids)")
    suspend fun getJournalEntriesByIds(ids: List<Long>): List<JournalEntryEntity>

    @Query("UPDATE journal_entries SET updated_at = :updatedAt WHERE id IN (:ids)")
    suspend fun touchJournalEntriesByIds(ids: List<Long>, updatedAt: Long)

    @Transaction
    @Query("SELECT * FROM journal_entries WHERE id = :journalId LIMIT 1")
    suspend fun getJournalWithLegsById(journalId: Long): JournalWithLegs?

    @Transaction
    @Query(
        """
        SELECT DISTINCT j.* FROM journal_entries j
        INNER JOIN ledger_entries le ON le.journal_id = j.id
        WHERE j.linked_asset_id = :assetId
          AND le.account_id = :assetAccountId
          AND le.entry_type = 'DEBIT'
          AND j.is_voided = 0
        ORDER BY j.id ASC
        LIMIT 1
    """
    )
    suspend fun getCapitalizationJournalForAccount(
        assetAccountId: Long,
        assetId: Long
    ): JournalWithLegs?

    @Query(
        """
        SELECT COALESCE(SUM(le.amount), 0.0) FROM ledger_entries le
        INNER JOIN journal_entries j ON j.id = le.journal_id
        WHERE le.account_id = :loanAccountId
          AND le.entry_type = 'DEBIT'
          AND j.is_voided = 0
          AND j.reversal_of_id IS NULL
          AND j.id != :excludeJournalId
    """
    )
    suspend fun getPaidPrincipalForLoanAccount(
        loanAccountId: Long,
        excludeJournalId: Long = 0L
    ): Double

    @Query("SELECT * FROM ledger_entries WHERE journal_id = :journalId")
    suspend fun getLedgerEntriesByJournalId(journalId: Long): List<LedgerEntryEntity>

    @Transaction
    @Query("SELECT * FROM journal_entries WHERE id = :journalId LIMIT 1")
    fun observeJournalWithLegs(journalId: Long): Flow<JournalWithLegs?>

    @Transaction
    @Query(
        """
        SELECT * FROM journal_entries
        WHERE linked_parent_journal_id = :parentJournalId AND is_voided = 0
        ORDER BY id ASC
        """
    )
    fun observeLinkedChildTransactions(parentJournalId: Long): Flow<List<JournalWithLegs>>

    @Transaction
    @Query(
        """
        SELECT * FROM journal_entries 
        WHERE is_voided = 0 AND reversal_of_id IS NULL
        ORDER BY timestamp DESC, id DESC 
        LIMIT :limit OFFSET :offset
    """
    )
    fun observeRecentTransactions(limit: Int = 50, offset: Int = 0): Flow<List<JournalWithLegs>>

    @Transaction
    @Query(
        """
        SELECT j.* FROM journal_entries j
        WHERE j.is_voided = 0 AND j.reversal_of_id IS NULL
          AND EXISTS (
              SELECT 1 FROM ledger_entries l
              WHERE l.journal_id = j.id AND l.account_id = :accountId
          )
        ORDER BY j.timestamp DESC, j.id DESC
        LIMIT :limit OFFSET :offset
    """
    )
    fun observeTransactionsForAccount(
        accountId: Long,
        limit: Int = 50,
        offset: Int = 0
    ): Flow<List<JournalWithLegs>>

    @Transaction
    @Query(
        """
        SELECT j.* FROM journal_entries j
        WHERE j.is_voided = 0
          AND j.reversal_of_id IS NULL
          AND j.timestamp >= :startTime
          AND j.timestamp <= :endTime
          AND EXISTS (
              SELECT 1 FROM ledger_entries l
              WHERE l.journal_id = j.id AND l.account_id = :accountId
          )
        ORDER BY j.timestamp DESC, j.id DESC
    """
    )
    suspend fun getTransactionsForAccountInRange(
        accountId: Long,
        startTime: Long,
        endTime: Long
    ): List<JournalWithLegs>

    @Transaction
    @Query(
        """
        SELECT j.* FROM journal_entries j
        WHERE j.is_voided = 0
          AND j.reversal_of_id IS NULL
          AND EXISTS (
              SELECT 1 FROM ledger_entries l
              WHERE l.journal_id = j.id AND l.account_id = :accountId
          )
        ORDER BY j.timestamp DESC, j.id DESC
        LIMIT :limit OFFSET :offset
    """
    )
    suspend fun getTransactionsForAccountPagedSync(
        accountId: Long,
        limit: Int,
        offset: Int
    ): List<JournalWithLegs>

    @Transaction
    @Query(
        """
        SELECT * FROM journal_entries
        WHERE is_voided = 1
          AND timestamp >= :startTime
          AND timestamp <= :endTime
        ORDER BY timestamp DESC, id DESC
    """
    )
    fun observeVoidedTransactionsForDateRange(
        startTime: Long,
        endTime: Long
    ): Flow<List<JournalWithLegs>>

    @Transaction
    @Query(
        """
        SELECT DISTINCT j.* FROM journal_entries j
        INNER JOIN ledger_entries l ON j.id = l.journal_id
        WHERE l.account_id = :accountId
          AND j.description LIKE 'Opening Balance%'
          AND j.is_voided = 0
          AND j.reversal_of_id IS NULL
        ORDER BY j.timestamp ASC, j.id ASC
        LIMIT 1
    """
    )
    suspend fun getOpeningBalanceTransactionForAccount(accountId: Long): JournalWithLegs?

    @Transaction
    @Query(
        """
        SELECT j.* FROM journal_entries j
        WHERE j.is_voided = 0 AND j.reversal_of_id IS NULL
          AND EXISTS (
              SELECT 1 FROM ledger_entries l
              WHERE l.journal_id = j.id AND l.account_id IN (:accountIds)
          )
        ORDER BY j.timestamp DESC, j.id DESC
        LIMIT :limit OFFSET :offset
    """
    )
    fun observeTransactionsForAccounts(
        accountIds: List<Long>,
        limit: Int = 100,
        offset: Int = 0
    ): Flow<List<JournalWithLegs>>

    @Transaction
    @Query(
        """
        SELECT j.* FROM journal_entries j
        WHERE j.timestamp >= :startTime
          AND j.timestamp <= :endTime
          AND j.is_voided = 0
          AND j.reversal_of_id IS NULL
          AND EXISTS (
              SELECT 1 FROM ledger_entries l
              WHERE l.journal_id = j.id AND l.account_id IN (:accountIds)
          )
        ORDER BY j.timestamp DESC, j.id DESC
        LIMIT :limit OFFSET :offset
    """
    )
    fun observeTransactionsForAccountsInRange(
        accountIds: List<Long>,
        startTime: Long,
        endTime: Long,
        limit: Int = 500,
        offset: Int = 0
    ): Flow<List<JournalWithLegs>>

    @Transaction
    @Query(
        """
        SELECT j.* FROM journal_entries j
        WHERE j.timestamp >= :startTime 
          AND j.timestamp <= :endTime 
          AND j.is_voided = 0
          AND j.reversal_of_id IS NULL
          AND EXISTS (
              SELECT 1 FROM ledger_entries l
              WHERE l.journal_id = j.id AND l.account_id = :accountId
          )
        ORDER BY j.timestamp DESC, j.id DESC
        LIMIT :limit OFFSET :offset
    """
    )
    fun observeTransactionsForAccountInRange(
        accountId: Long,
        startTime: Long,
        endTime: Long,
        limit: Int = 100,
        offset: Int = 0
    ): Flow<List<JournalWithLegs>>

    @Query(
        """
        SELECT COUNT(DISTINCT l.journal_id) FROM ledger_entries l
        CROSS JOIN journal_entries j ON j.id = l.journal_id
        WHERE l.account_id = :accountId
          AND j.timestamp >= :startTime
          AND j.timestamp <= :endTime
          AND j.is_voided = 0
          AND j.reversal_of_id IS NULL
    """
    )
    fun observeLedgerCountForAccountInRange(
        accountId: Long,
        startTime: Long,
        endTime: Long
    ): Flow<Int>

    @Query(
        """
        SELECT COALESCE(SUM(l.amount), 0.0) FROM ledger_entries l
        INNER JOIN journal_entries j ON l.journal_id = j.id
        WHERE l.account_id = :accountId 
          AND l.entry_type = :entryType
          AND j.timestamp >= :startTime 
          AND j.timestamp <= :endTime 
          AND j.is_voided = 0
          AND j.reversal_of_id IS NULL
    """
    )
    fun observeAccountLegTotalInRange(
        accountId: Long,
        entryType: EntryType,
        startTime: Long,
        endTime: Long
    ): Flow<Double>

    @Transaction
    @Query(
        """
        SELECT j.* FROM journal_entries j
        JOIN transactions_fts fts ON j.id = fts.rowid
        WHERE transactions_fts MATCH :query AND j.is_voided = 0 AND j.reversal_of_id IS NULL
        ORDER BY j.timestamp DESC
        LIMIT :limit
    """
    )
    fun searchTransactions(query: String, limit: Int = 50): Flow<List<JournalWithLegs>>

    @Transaction
    @Query(
        """
        SELECT * FROM journal_entries
        WHERE is_voided = 0
          AND reversal_of_id IS NULL
          AND source_type IN ('MANUAL', 'STATEMENT_IMPORT', 'CSV_IMPORT')
        ORDER BY timestamp DESC, id DESC
        LIMIT :limit
        """
    )
    suspend fun getRecentTransactionsForHistory(limit: Int = 2000): List<JournalWithLegs>

    @Transaction
    @Query(
        """
        SELECT DISTINCT j.* FROM journal_entries j
        INNER JOIN ledger_entries le ON le.journal_id = j.id
        INNER JOIN accounts a ON le.account_id = a.id
        WHERE j.linked_asset_id = :assetId
          AND j.is_voided = 0
          AND j.reversal_of_id IS NULL
          AND a.type = 'EXPENSE'
          AND le.entry_type = 'DEBIT'
          AND j.source_type != 'DEPRECIATION'
          AND j.description NOT LIKE 'Acquisition & Capitalization:%'
          AND j.description NOT LIKE 'Disposal (%'
          AND a.name NOT IN (
              'Frictional & Acquisition Expenses',
              'Loss on Asset Disposal',
              'Asset Disposal & Selling Fees'
          )
        ORDER BY j.timestamp DESC
    """
    )
    fun observeTransactionsForAsset(assetId: Long): Flow<List<JournalWithLegs>>

    /**
     * Atomic write operation ensuring the fundamental accounting equation is satisfied:
     * sum(Debits) == sum(Credits) within 0.0001 precision.
     * Also synchronizes envelope allocations and SQLite FTS4 search index.
     */
    @Transaction
    suspend fun insertBalancedTransaction(
        journal: JournalEntryEntity,
        legs: List<LedgerEntryEntity>,
        envelopeAllocations: List<EnvelopeTransactionEntity> = emptyList()
    ): Long {
        require(legs.isNotEmpty()) { "Transaction must have at least one debit and one credit leg." }

        var totalDebits = 0.0
        var totalCredits = 0.0
        for (leg in legs) {
            require(leg.amount.isFinite() && leg.amount > 0.0) {
                "Ledger leg amount must be finite and > 0 (got ${leg.amount})"
            }
            when (leg.entryType) {
                EntryType.DEBIT -> totalDebits += leg.amount
                EntryType.CREDIT -> totalCredits += leg.amount
            }
        }

        require(abs(totalDebits - totalCredits) < 0.0001) {
            "Accounting equation violated: Total Debits ($totalDebits) != Total Credits ($totalCredits)"
        }

        val journalId = insertJournalEntry(journal)

        val legsWithId = ArrayList<LedgerEntryEntity>(legs.size)
        val notesBuilder = StringBuilder()
        for (leg in legs) {
            legsWithId.add(leg.copy(journalId = journalId))
            if (leg.notes.isNotBlank()) {
                notesBuilder.append(leg.notes).append(" ")
            }
        }
        insertLedgerEntries(legsWithId)

        if (envelopeAllocations.isNotEmpty()) {
            val envWithId = ArrayList<EnvelopeTransactionEntity>(envelopeAllocations.size)
            for (env in envelopeAllocations) {
                envWithId.add(env.copy(journalEntryId = journalId))
            }
            insertEnvelopeTransactions(envWithId)
        }

        insertFtsIndex(
            TransactionFtsEntity(
                rowid = journalId,
                description = journal.description,
                referenceNo = journal.referenceNo,
                notes = notesBuilder.toString().trim()
            )
        )

        return journalId
    }

    /**
     * Atomically updates an existing balanced transaction in place, preserving journalId,
     * replacing its ledger entries and envelope transactions, and refreshing the FTS index.
     */
    @Transaction
    suspend fun updateBalancedTransaction(
        journalId: Long,
        journal: JournalEntryEntity,
        legs: List<LedgerEntryEntity>,
        envelopeAllocations: List<EnvelopeTransactionEntity> = emptyList()
    ) {
        val existing = getJournalEntryById(journalId)
            ?: throw IllegalArgumentException("Transaction $journalId not found")
        require(!existing.isVoided && existing.reversalOfId == null) {
            "Voided or reversal transactions cannot be edited."
        }
        require(legs.isNotEmpty()) { "Transaction must have at least one debit and one credit leg." }

        var totalDebits = 0.0
        var totalCredits = 0.0
        for (leg in legs) {
            require(leg.amount.isFinite() && leg.amount > 0.0) {
                "Ledger leg amount must be finite and > 0 (got ${leg.amount})"
            }
            when (leg.entryType) {
                EntryType.DEBIT -> totalDebits += leg.amount
                EntryType.CREDIT -> totalCredits += leg.amount
            }
        }

        require(abs(totalDebits - totalCredits) < 0.0001) {
            "Accounting equation violated: Total Debits ($totalDebits) != Total Credits ($totalCredits)"
        }

        updateJournalEntry(journal.copy(id = journalId, updatedAt = System.currentTimeMillis()))

        deleteLedgerEntriesByJournalId(journalId)
        deleteNonBackfillEnvelopeTransactionsByJournalId(journalId)

        val legsWithId = ArrayList<LedgerEntryEntity>(legs.size)
        val notesBuilder = StringBuilder()
        for (leg in legs) {
            legsWithId.add(leg.copy(journalId = journalId))
            if (leg.notes.isNotBlank()) {
                notesBuilder.append(leg.notes).append(" ")
            }
        }
        insertLedgerEntries(legsWithId)

        if (envelopeAllocations.isNotEmpty()) {
            val replaceableAllocations = envelopeAllocations.filter {
                it.movementSource != EnvelopeTransactionEntity.SOURCE_BACKFILL
            }
            if (replaceableAllocations.isNotEmpty()) {
                val envWithId = ArrayList<EnvelopeTransactionEntity>(replaceableAllocations.size)
                for (env in replaceableAllocations) {
                    envWithId.add(env.copy(journalEntryId = journalId))
                }
                insertEnvelopeTransactions(envWithId)
            }
        }

        insertFtsIndex(
            TransactionFtsEntity(
                rowid = journalId,
                description = journal.description,
                referenceNo = journal.referenceNo,
                notes = notesBuilder.toString().trim()
            )
        )
    }

    /**
     * Atomic hard delete: deletes the journal entry (which cascades to ledger_entries
     * and envelope_transactions) and cleans up the FTS index.
     */
    @Transaction
    suspend fun deleteTransaction(journalId: Long) {
        if (findTradeLinkedJournalIds(listOf(journalId)).isNotEmpty()) {
            throw IllegalStateException("Cannot delete a trade-linked journal entry")
        }
        if (findDepreciationLinkedJournalIds(listOf(journalId)).isNotEmpty()) {
            throw IllegalStateException("Cannot delete a depreciation-linked journal entry")
        }
        deleteFtsIndex(journalId)
        deleteJournalEntryById(journalId)
    }

    /**
     * Formal accounting void / reversal: marks the original transaction as voided
     * and posts an inverse reversal entry referencing the original for complete audit retention.
     */
    @Transaction
    suspend fun voidTransaction(journalId: Long, reason: String = "Reversal / Void"): Long {
        if (findTradeLinkedJournalIds(listOf(journalId)).isNotEmpty()) {
            throw IllegalStateException("Cannot void a trade-linked journal entry")
        }
        return voidTransactionInternal(journalId, reason)
    }

    /**
     * Dedicated void path exclusively for [com.fidluc.moneymanager.domain.investment.TradeReversalAndEditEngine],
     * which cancels the linked trade row before reversing the underlying journal entry.
     */
    @Transaction
    suspend fun voidTradeLinkedTransaction(
        journalId: Long,
        reason: String = "Reversal / Void"
    ): Long {
        return voidTransactionInternal(journalId, reason)
    }

    private suspend fun voidTransactionInternal(journalId: Long, reason: String): Long {
        val original = getJournalEntryById(journalId)
            ?: throw IllegalArgumentException("Transaction $journalId not found")
        if (original.isVoided) {
            throw IllegalStateException("Transaction $journalId is already voided")
        }
        if (original.reversalOfId != null) {
            throw IllegalStateException("Cannot void a reversal transaction")
        }
        if (findDepreciationLinkedJournalIds(listOf(journalId)).isNotEmpty()) {
            throw IllegalStateException("Cannot void a depreciation-linked journal entry")
        }
        val originalLegs = getLedgerEntriesByJournalId(journalId)

        markJournalVoided(journalId)

        val reversalJournal = JournalEntryEntity(
            timestamp = System.currentTimeMillis(),
            description = "VOID: ${original.description} ($reason)",
            referenceNo = original.referenceNo,
            sourceType = SourceType.MANUAL,
            isVoided = false,
            reversalOfId = journalId
        )

        val reversalLegs = originalLegs.map { leg ->
            leg.copy(
                id = 0,
                journalId = 0,
                entryType = if (leg.entryType == EntryType.DEBIT) EntryType.CREDIT else EntryType.DEBIT,
                notes = "Reversal of leg ${leg.id}: ${leg.notes}"
            )
        }

        return insertBalancedTransaction(reversalJournal, reversalLegs)
    }

    @Query("SELECT COUNT(*) FROM journal_entries WHERE is_voided = 0 AND reversal_of_id IS NULL")
    fun observeTransactionCount(): Flow<Int>

    /**
     * Transactions within a date range for Calendar view and detailed reports.
     */
    @Transaction
    @Query(
        """
        SELECT * FROM journal_entries 
        WHERE is_voided = 0 AND reversal_of_id IS NULL AND timestamp >= :startTime AND timestamp <= :endTime
        ORDER BY timestamp DESC, id DESC
    """
    )
    fun observeTransactionsForDateRange(startTime: Long, endTime: Long): Flow<List<JournalWithLegs>>

    @Transaction
    @Query(
        """
        SELECT * FROM journal_entries 
        WHERE is_voided = 0 AND reversal_of_id IS NULL AND timestamp >= :startTime AND timestamp <= :endTime
        ORDER BY timestamp ASC, id ASC
    """
    )
    suspend fun getTransactionsForDateRangeSync(
        startTime: Long,
        endTime: Long
    ): List<JournalWithLegs>

    @Query(
        """
        SELECT COUNT(*) FROM journal_entries
        WHERE is_voided = 0 AND reversal_of_id IS NULL AND timestamp >= :startTime AND timestamp <= :endTime
    """
    )
    suspend fun countNonVoidedTransactionsBetween(startTime: Long, endTime: Long): Int

    @Transaction
    @Query(
        """
        SELECT * FROM journal_entries
        WHERE is_voided = 0 AND reversal_of_id IS NULL AND timestamp >= :startTime AND timestamp <= :endTime
        ORDER BY timestamp ASC, id ASC
        LIMIT :limit OFFSET :offset
    """
    )
    fun getNonVoidedTransactionsPagedSync(
        startTime: Long,
        endTime: Long,
        limit: Int,
        offset: Int
    ): List<JournalWithLegs>

    @Query("SELECT * FROM journal_entries ORDER BY id ASC")
    suspend fun getAllJournalEntries(): List<JournalEntryEntity>

    @Query("SELECT * FROM ledger_entries ORDER BY id ASC")
    suspend fun getAllLedgerEntries(): List<LedgerEntryEntity>

    @Query("SELECT * FROM envelope_transactions ORDER BY id ASC")
    suspend fun getAllEnvelopeTransactions(): List<EnvelopeTransactionEntity>

    @Query("DELETE FROM envelope_transactions")
    suspend fun deleteAllEnvelopeTransactions()

    @Query("DELETE FROM ledger_entries")
    suspend fun deleteAllLedgerEntries()

    @Query("DELETE FROM journal_entries")
    suspend fun deleteAllJournalEntries()

    @Query("DELETE FROM transactions_fts")
    suspend fun deleteAllFts()

    @Query("SELECT COUNT(*) FROM journal_entries WHERE is_voided = 0 AND reversal_of_id IS NULL")
    suspend fun getTransactionCount(): Int

    @Query("UPDATE journal_entries SET linked_parent_journal_id = :parentJournalId WHERE id = :journalId")
    suspend fun linkJournalToParent(journalId: Long, parentJournalId: Long)

    @Query("SELECT * FROM journal_entries WHERE linked_parent_journal_id = :parentJournalId AND is_voided = 0 ORDER BY id ASC")
    fun observeLinkedChildJournals(parentJournalId: Long): Flow<List<JournalEntryEntity>>

    @Query("SELECT * FROM journal_entries WHERE linked_parent_journal_id = :parentJournalId AND is_voided = 0 ORDER BY id ASC")
    suspend fun getLinkedChildJournals(parentJournalId: Long): List<JournalEntryEntity>

    @Query("SELECT journal_id FROM investment_trades WHERE journal_id IN (:journalIds)")
    suspend fun findTradeLinkedJournalIds(journalIds: List<Long>): List<Long>

    @Query("SELECT executed_journal_id FROM depreciation_schedules WHERE executed_journal_id IN (:journalIds)")
    suspend fun findDepreciationLinkedJournalIds(journalIds: List<Long>): List<Long>

    @Query(
        """
        UPDATE ledger_entries
        SET account_id = :newCategoryId
        WHERE journal_id = :journalId
          AND account_id IN (SELECT id FROM accounts WHERE type = :expectedType)
          AND EXISTS (SELECT 1 FROM journal_entries j WHERE j.id = :journalId AND j.is_voided = 0)
    """
    )
    suspend fun updateCategoryLegForJournal(
        journalId: Long,
        newCategoryId: Long,
        expectedType: AccountType
    ): Int

    @Query(
        """
        UPDATE ledger_entries
        SET account_id = :newCategoryId
        WHERE journal_id = :journalId
          AND journal_id IN (
              SELECT id FROM journal_entries
              WHERE id = :journalId
                AND is_voided = 0
                AND reversal_of_id IS NULL
                AND source_type = 'STATEMENT_IMPORT'
          )
          AND account_id IN (
              SELECT id FROM accounts
              WHERE type = :expectedType
                AND (
                    (type = 'EXPENSE' AND LOWER(name) = 'uncategorized')
                    OR (type = 'INCOME' AND LOWER(name) = 'uncategorized income')
                )
          )
    """
    )
    suspend fun updateBankSuspenseLegForJournal(
        journalId: Long,
        newCategoryId: Long,
        expectedType: AccountType
    ): Int

    @Query(
        """
        SELECT COUNT(DISTINCT j.id)
        FROM ledger_entries l
        JOIN journal_entries j ON l.journal_id = j.id
        WHERE l.account_id = :accountId
          AND j.is_voided = 0
          AND j.reversal_of_id IS NULL
    """
    )
    suspend fun countDirectTransactionsForAccount(accountId: Long): Int

    @Query(
        """
        UPDATE journal_entries
        SET updated_at = :updatedAt
        WHERE is_voided = 0
          AND reversal_of_id IS NULL
          AND id IN (SELECT journal_id FROM ledger_entries WHERE account_id = :accountId)
    """
    )
    suspend fun touchJournalsForAccount(accountId: Long, updatedAt: Long)

    @Query(
        """
        UPDATE ledger_entries
        SET account_id = :toCategoryId
        WHERE account_id = :fromCategoryId
          AND journal_id IN (
              SELECT id FROM journal_entries WHERE is_voided = 0 AND reversal_of_id IS NULL
          )
    """
    )
    suspend fun reassignLedgerAccount(fromCategoryId: Long, toCategoryId: Long): Int

    @Transaction
    suspend fun reassignCategoryTransactions(
        fromCategoryId: Long,
        toCategoryId: Long,
        updatedAt: Long = System.currentTimeMillis()
    ): Int {
        touchJournalsForAccount(fromCategoryId, updatedAt)
        return reassignLedgerAccount(fromCategoryId, toCategoryId)
    }

    @Transaction
    suspend fun voidTransactionsBulk(journalIds: List<Long>): BulkActionResult {
        if (journalIds.isEmpty()) return BulkActionResult(0, 0)
        var affected = 0
        var skipped = 0
        for (chunk in journalIds.distinct().chunked(250)) {
            val entriesById = getJournalEntriesByIds(chunk).associateBy { it.id }
            val protectedIds =
                (findTradeLinkedJournalIds(chunk) + findDepreciationLinkedJournalIds(chunk)).toSet()
            for (id in chunk) {
                val entry = entriesById[id]
                if (entry == null || entry.isVoided || entry.reversalOfId != null || id in protectedIds) {
                    skipped++
                } else {
                    voidTransaction(id, "Bulk Void")
                    affected++
                }
            }
        }
        return BulkActionResult(affected, skipped)
    }

    @Transaction
    suspend fun deleteTransactionsBulk(journalIds: List<Long>): BulkActionResult {
        if (journalIds.isEmpty()) return BulkActionResult(0, 0)
        var affected = 0
        var skipped = 0
        for (chunk in journalIds.distinct().chunked(250)) {
            val entriesById = getJournalEntriesByIds(chunk).associateBy { it.id }
            val protectedIds =
                (findTradeLinkedJournalIds(chunk) + findDepreciationLinkedJournalIds(chunk)).toSet()
            for (id in chunk) {
                val entry = entriesById[id]
                if (entry == null || id in protectedIds) {
                    skipped++
                } else {
                    deleteTransaction(id)
                    affected++
                }
            }
        }
        return BulkActionResult(affected, skipped)
    }

    @Transaction
    suspend fun recategorizeTransactionsBulk(
        journalIds: List<Long>,
        newCategoryId: Long,
        expectedType: AccountType
    ): BulkActionResult {
        if (journalIds.isEmpty()) return BulkActionResult(0, 0)
        var affected = 0
        var skipped = 0
        val updatedAt = System.currentTimeMillis()
        for (chunk in journalIds.distinct().chunked(250)) {
            val entriesById = getJournalEntriesByIds(chunk).associateBy { it.id }
            val protectedIds =
                (findTradeLinkedJournalIds(chunk) + findDepreciationLinkedJournalIds(chunk)).toSet()
            val touchedIds = ArrayList<Long>(chunk.size)
            for (id in chunk) {
                val entry = entriesById[id]
                if (entry == null || entry.isVoided || entry.reversalOfId != null || id in protectedIds) {
                    skipped++
                } else {
                    val updated = updateCategoryLegForJournal(id, newCategoryId, expectedType)
                    if (updated > 0) {
                        touchedIds.add(id)
                        affected++
                    } else {
                        skipped++
                    }
                }
            }
            if (touchedIds.isNotEmpty()) {
                touchJournalEntriesByIds(touchedIds, updatedAt)
            }
        }
        return BulkActionResult(affected, skipped)
    }

    // --- Mode A: Fresh Start Reset (Keep Accounts) ---

    @Query("DELETE FROM import_batches")
    suspend fun deleteAllImportBatches()

    @Query("DELETE FROM account_fiscal_snapshots")
    suspend fun deleteAllFiscalSnapshots()

    @Query("DELETE FROM debt_loans")
    suspend fun deleteAllDebtLoans()

    @Query("DELETE FROM depreciation_schedules")
    suspend fun deleteAllDepreciationSchedules()

    @Query("DELETE FROM asset_holdings")
    suspend fun deleteAllAssetHoldings()

    @Query("DELETE FROM corporate_actions")
    suspend fun deleteAllCorporateActions()

    @Query("DELETE FROM investment_trades")
    suspend fun deleteAllInvestmentTrades()

    @Query("DELETE FROM investment_positions")
    suspend fun deleteAllInvestmentPositions()

    @Query(
        """
        DELETE FROM accounts
        WHERE sub_type IN ('RECEIVABLE', 'PAYABLE', 'LOAN', 'PHYSICAL_ASSET', 'GOLD')
          AND id NOT IN (SELECT from_account_id FROM recurring_transactions)
          AND id NOT IN (SELECT to_account_id FROM recurring_transactions)
          AND id NOT IN (SELECT from_account_id FROM transaction_bookmarks)
          AND id NOT IN (SELECT to_account_id FROM transaction_bookmarks)
          AND id NOT IN (SELECT tax_account_id FROM transaction_bookmarks WHERE tax_account_id IS NOT NULL)
          AND id NOT IN (SELECT parent_id FROM accounts WHERE parent_id IS NOT NULL)
    """
    )
    suspend fun deleteOrphanedLinkedAccounts()

    @Query("UPDATE recurring_transactions SET last_executed_date = :now, next_due_date = :nextDue, updated_at = :now WHERE is_active = 1 AND next_due_date <= :now")
    suspend fun advanceRecurringDueDatesPast(now: Long, nextDue: Long)

    @Query("UPDATE ledger_entries SET account_id = :newAccountId WHERE account_id = :oldAccountId AND journal_id IN (:journalIds)")
    suspend fun reassignLedgerEntryAccountForJournals(
        oldAccountId: Long,
        newAccountId: Long,
        journalIds: List<Long>
    ): Int

    @Query("INSERT INTO transactions_fts(transactions_fts) VALUES('rebuild')")
    suspend fun rebuildFtsIndex()

    @Query("DELETE FROM staged_transactions")
    suspend fun deleteAllStagedTransactions()

    @Transaction
    suspend fun resetTransactionsKeepingAccounts(now: Long, nextDue: Long) {
        deleteAllEnvelopeTransactions()
        deleteAllFts()
        deleteAllLedgerEntries()
        deleteAllJournalEntries()
        deleteAllStagedTransactions()
        deleteAllImportBatches()
        deleteAllFiscalSnapshots()
        deleteAllDebtLoans()
        deleteAllDepreciationSchedules()
        deleteAllAssetHoldings()
        deleteAllCorporateActions()
        deleteAllInvestmentTrades()
        deleteAllInvestmentPositions()
        deleteOrphanedLinkedAccounts()
        advanceRecurringDueDatesPast(now, nextDue)
        rebuildFtsIndex()
    }

    // --- Mode B: Fiscal Year Close & Safe Prune ---

    @Query(
        """
        SELECT l.account_id AS accountId,
               COALESCE(SUM(CASE WHEN l.entry_type = 'DEBIT' THEN l.amount ELSE 0.0 END), 0.0) AS totalDebit,
               COALESCE(SUM(CASE WHEN l.entry_type = 'CREDIT' THEN l.amount ELSE 0.0 END), 0.0) AS totalCredit
        FROM ledger_entries l
        INNER JOIN journal_entries j ON l.journal_id = j.id
        WHERE j.is_voided = 0 AND j.reversal_of_id IS NULL AND j.timestamp >= :startTime AND j.timestamp <= :endTime
        GROUP BY l.account_id
    """
    )
    suspend fun getAccountPeriodFlowsBetween(
        startTime: Long,
        endTime: Long
    ): List<AccountPeriodFlowTuple>

    /**
     * Same as [getAccountPeriodFlowsBetween], excluding synthetic FY carry-forward
     * "Opening Balance (Post FY ...)" entries so consecutive FY closes never double-count
     * balances already represented by the prior closed snapshot.
     */
    @Query(
        """
        SELECT l.account_id AS accountId,
               COALESCE(SUM(CASE WHEN l.entry_type = 'DEBIT' THEN l.amount ELSE 0.0 END), 0.0) AS totalDebit,
               COALESCE(SUM(CASE WHEN l.entry_type = 'CREDIT' THEN l.amount ELSE 0.0 END), 0.0) AS totalCredit
        FROM ledger_entries l
        INNER JOIN journal_entries j ON l.journal_id = j.id
        WHERE j.is_voided = 0
          AND j.reversal_of_id IS NULL
          AND j.timestamp >= :startTime
          AND j.timestamp <= :endTime
          AND NOT (j.source_type = 'MANUAL' AND j.description LIKE 'Opening Balance (Post FY %)')
        GROUP BY l.account_id
    """
    )
    suspend fun getAccountPeriodFlowsExcludingCarryForwardBetween(
        startTime: Long,
        endTime: Long
    ): List<AccountPeriodFlowTuple>

    @Query("SELECT journal_id FROM investment_trades")
    suspend fun getAllTradeJournalIds(): List<Long>

    @Query("SELECT executed_journal_id FROM depreciation_schedules WHERE executed_journal_id IS NOT NULL")
    suspend fun getAllDepreciationJournalIds(): List<Long>

    @Query(
        """
        SELECT DISTINCT le.journal_id
        FROM ledger_entries le
        INNER JOIN journal_entries j ON le.journal_id = j.id
        INNER JOIN accounts a ON le.account_id = a.id
        WHERE le.posting_tag IN ('BAD_DEBT_WRITE_OFF', 'BAD_DEBT_RECOVERY')
           OR (le.posting_tag IS NULL AND a.type = 'EXPENSE'
               AND (LOWER(a.name) = 'bad debt / write-off' OR LOWER(j.description) LIKE 'bad debt write-off:%'))
           OR (le.posting_tag IS NULL AND a.type = 'INCOME'
               AND (LOWER(a.name) = 'bad debt recovery' OR LOWER(j.description) LIKE 'bad debt recovery:%'))
        """
    )
    suspend fun getAllBadDebtJournalIds(): List<Long>

    @Query("SELECT id FROM journal_entries WHERE timestamp <= :endTime")
    suspend fun getJournalIdsUpTo(endTime: Long): List<Long>

    @Query("SELECT id FROM journal_entries WHERE timestamp BETWEEN :startTime AND :endTime")
    suspend fun getJournalIdsBetween(startTime: Long, endTime: Long): List<Long>

    @Query(
        """
        SELECT COUNT(DISTINCT j.id)
        FROM accounts asu
        CROSS JOIN ledger_entries ls ON ls.account_id = asu.id
        CROSS JOIN journal_entries j ON j.id = ls.journal_id
        INNER JOIN ledger_entries lb ON lb.journal_id = j.id
        INNER JOIN accounts ab ON ab.id = lb.account_id
        WHERE (
              (asu.type = 'EXPENSE' AND LOWER(asu.name) = 'uncategorized')
              OR (asu.type = 'INCOME' AND LOWER(asu.name) = 'uncategorized income')
          )
          AND j.is_voided = 0
          AND j.reversal_of_id IS NULL
          AND j.source_type = 'STATEMENT_IMPORT'
          AND ab.sub_type IN ('BANK', 'CASH', 'CREDIT_CARD')
        """
    )
    fun observeBankUncategorizedCount(): Flow<Int>

    @Query(
        """
        WITH suspense_legs AS (
            SELECT
                ls_in.journal_id AS journalId,
                asu_in.type AS suspenseType,
                MIN(ls_in.id) AS firstLegId,
                SUM(ls_in.amount) AS totalAmount
            FROM accounts asu_in
            CROSS JOIN ledger_entries ls_in ON ls_in.account_id = asu_in.id
            INNER JOIN journal_entries j_in ON j_in.id = ls_in.journal_id
            WHERE (
                (asu_in.type = 'EXPENSE' AND LOWER(asu_in.name) = 'uncategorized')
                OR (asu_in.type = 'INCOME' AND LOWER(asu_in.name) = 'uncategorized income')
            )
              AND j_in.is_voided = 0
              AND j_in.reversal_of_id IS NULL
              AND j_in.source_type = 'STATEMENT_IMPORT'
            GROUP BY ls_in.journal_id, asu_in.type
        )
        SELECT
            j.id AS journalId,
            j.timestamp AS timestamp,
            j.description AS description,
            j.bank_narration AS bankNarration,
            ab.id AS bankAccountId,
            ab.name AS bankAccountName,
            lb.entry_type AS bankEntryType,
            s.totalAmount AS amount,
            asu.id AS suspenseAccountId,
            CASE WHEN asu.type = 'EXPENSE' THEN 1 ELSE 0 END AS isExpenseSuspense
        FROM suspense_legs s
        INNER JOIN journal_entries j ON j.id = s.journalId
        INNER JOIN ledger_entries ls ON ls.id = s.firstLegId
        INNER JOIN accounts asu ON asu.id = ls.account_id
        INNER JOIN (
            SELECT
                s_ref.journalId AS journalId,
                s_ref.suspenseType AS suspenseType,
                COALESCE(
                    MIN(CASE WHEN lb_in.entry_type != ls_ref.entry_type THEN lb_in.id END),
                    MIN(lb_in.id)
                ) AS firstBankLegId
            FROM suspense_legs s_ref
            INNER JOIN ledger_entries ls_ref ON ls_ref.id = s_ref.firstLegId
            CROSS JOIN ledger_entries lb_in ON lb_in.journal_id = s_ref.journalId
            INNER JOIN accounts ab_in ON ab_in.id = lb_in.account_id
            WHERE ab_in.sub_type IN ('BANK', 'CASH', 'CREDIT_CARD')
            GROUP BY s_ref.journalId, s_ref.suspenseType
        ) b ON b.journalId = j.id AND b.suspenseType = s.suspenseType
        INNER JOIN ledger_entries lb ON lb.id = b.firstBankLegId
        INNER JOIN accounts ab ON ab.id = lb.account_id
        ORDER BY j.timestamp DESC, j.id DESC
        """
    )
    fun observeBankUncategorizedRows(): Flow<List<BankUncategorizedTuple>>

    @Query("UPDATE journal_entries SET updated_at = :updatedAt WHERE id = :journalId")
    suspend fun touchJournalUpdatedAt(journalId: Long, updatedAt: Long)

    @Query("DELETE FROM journal_entries WHERE id IN (:ids)")
    suspend fun deleteJournalEntriesByIds(ids: List<Long>)

    @Query("DELETE FROM transactions_fts WHERE docid IN (:ids)")
    suspend fun deleteFtsByJournalIds(ids: List<Long>)

    @Transaction
    suspend fun pruneJournalEntriesSafely(idsToDelete: List<Long>) {
        if (idsToDelete.isEmpty()) return
        for (chunk in idsToDelete.chunked(250)) {
            deleteFtsByJournalIds(chunk)
            deleteJournalEntriesByIds(chunk)
        }
        rebuildFtsIndex()
    }
}

data class AccountPeriodFlowTuple(
    val accountId: Long,
    val totalDebit: Double,
    val totalCredit: Double
)

data class BankUncategorizedTuple(
    val journalId: Long,
    val timestamp: Long,
    val description: String,
    val bankNarration: String?,
    val bankAccountId: Long,
    val bankAccountName: String,
    val bankEntryType: EntryType,
    val amount: Double,
    val suspenseAccountId: Long,
    val isExpenseSuspense: Int
)

data class BulkActionResult(
    val affectedCount: Int,
    val skippedCount: Int
)
