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
import com.fidluc.moneymanager.data.database.model.CashDispositionTuple
import com.fidluc.moneymanager.data.database.model.CategoryMonthlyTuple
import com.fidluc.moneymanager.data.database.model.CategorySpendingTuple
import com.fidluc.moneymanager.data.database.model.DailyCashFlowTuple
import com.fidluc.moneymanager.data.database.model.EntryType
import com.fidluc.moneymanager.data.database.model.JournalWithLegs
import com.fidluc.moneymanager.data.database.model.MonthlyAggregationTuple
import com.fidluc.moneymanager.data.database.model.PrepaidTaxTotalsTuple
import com.fidluc.moneymanager.data.database.model.SourceType
import com.fidluc.moneymanager.data.database.model.TopExpenseDriverTuple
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

    @Query("DELETE FROM envelope_transactions WHERE journal_entry_id = :journalId")
    suspend fun deleteEnvelopeTransactionsByJournalId(journalId: Long)

    @Query("DELETE FROM transactions_fts WHERE rowid = :rowid")
    suspend fun deleteFtsIndex(rowid: Long)

    @Query("DELETE FROM journal_entries WHERE id = :journalId")
    suspend fun deleteJournalEntryById(journalId: Long)

    @Query("UPDATE journal_entries SET is_voided = 1 WHERE id = :journalId")
    suspend fun markJournalVoided(journalId: Long)

    @Query("SELECT * FROM journal_entries WHERE id = :journalId LIMIT 1")
    suspend fun getJournalEntryById(journalId: Long): JournalEntryEntity?

    @Query("SELECT * FROM ledger_entries WHERE journal_id = :journalId")
    suspend fun getLedgerEntriesByJournalId(journalId: Long): List<LedgerEntryEntity>

    @Transaction
    @Query("SELECT * FROM journal_entries WHERE id = :journalId LIMIT 1")
    fun observeJournalWithLegs(journalId: Long): Flow<JournalWithLegs?>

    @Transaction
    @Query("""
        SELECT * FROM journal_entries 
        WHERE is_voided = 0 
        ORDER BY timestamp DESC, id DESC 
        LIMIT :limit OFFSET :offset
    """)
    fun observeRecentTransactions(limit: Int = 50, offset: Int = 0): Flow<List<JournalWithLegs>>

    @Transaction
    @Query("""
        SELECT DISTINCT j.* FROM journal_entries j
        INNER JOIN ledger_entries l ON j.id = l.journal_id
        WHERE l.account_id = :accountId AND j.is_voided = 0
        ORDER BY j.timestamp DESC, j.id DESC
        LIMIT :limit OFFSET :offset
    """)
    fun observeTransactionsForAccount(accountId: Long, limit: Int = 50, offset: Int = 0): Flow<List<JournalWithLegs>>

    @Transaction
    @Query(
        """
        SELECT DISTINCT j.* FROM journal_entries j
        INNER JOIN ledger_entries l ON j.id = l.journal_id
        WHERE l.account_id = :accountId 
          AND j.description LIKE 'Opening Balance%' 
          AND j.is_voided = 0
        ORDER BY j.timestamp ASC, j.id ASC
        LIMIT 1
    """
    )
    suspend fun getOpeningBalanceTransactionForAccount(accountId: Long): JournalWithLegs?

    @Transaction
    @Query("""
        SELECT DISTINCT j.* FROM journal_entries j
        INNER JOIN ledger_entries l ON j.id = l.journal_id
        WHERE l.account_id IN (:accountIds) AND j.is_voided = 0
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
        SELECT DISTINCT j.* FROM journal_entries j
        INNER JOIN ledger_entries l ON j.id = l.journal_id
        WHERE l.account_id = :accountId 
          AND j.timestamp >= :startTime 
          AND j.timestamp <= :endTime 
          AND j.is_voided = 0
        ORDER BY j.timestamp DESC, j.id DESC
        LIMIT :limit OFFSET :offset
    """)
    fun observeTransactionsForAccountInRange(
        accountId: Long,
        startTime: Long,
        endTime: Long,
        limit: Int = 100,
        offset: Int = 0
    ): Flow<List<JournalWithLegs>>

    @Query("""
        SELECT COALESCE(SUM(l.amount), 0.0) FROM ledger_entries l
        INNER JOIN journal_entries j ON l.journal_id = j.id
        WHERE l.account_id = :accountId 
          AND l.entry_type = :entryType
          AND j.timestamp >= :startTime 
          AND j.timestamp <= :endTime 
          AND j.is_voided = 0
    """)
    fun observeAccountLegTotalInRange(
        accountId: Long,
        entryType: EntryType,
        startTime: Long,
        endTime: Long
    ): Flow<Double>

    @Transaction
    @Query("""
        SELECT j.* FROM journal_entries j
        JOIN transactions_fts fts ON j.id = fts.rowid
        WHERE transactions_fts MATCH :query AND j.is_voided = 0
        ORDER BY j.timestamp DESC
        LIMIT :limit
    """)
    fun searchTransactions(query: String, limit: Int = 50): Flow<List<JournalWithLegs>>

    @Transaction
    @Query("""
        SELECT * FROM journal_entries 
        WHERE linked_asset_id = :assetId AND is_voided = 0 
        ORDER BY timestamp DESC
    """)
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
        require(legs.isNotEmpty()) { "Transaction must have at least one debit and one credit leg." }

        var totalDebits = 0.0
        var totalCredits = 0.0
        for (leg in legs) {
            when (leg.entryType) {
                EntryType.DEBIT -> totalDebits += leg.amount
                EntryType.CREDIT -> totalCredits += leg.amount
            }
        }

        require(abs(totalDebits - totalCredits) < 0.0001) {
            "Accounting equation violated: Total Debits ($totalDebits) != Total Credits ($totalCredits)"
        }

        updateJournalEntry(journal.copy(id = journalId))

        deleteLedgerEntriesByJournalId(journalId)
        deleteEnvelopeTransactionsByJournalId(journalId)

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
    }

    /**
     * Atomic hard delete: deletes the journal entry (which cascades to ledger_entries
     * and envelope_transactions) and cleans up the FTS index.
     */
    @Transaction
    suspend fun deleteTransaction(journalId: Long) {
        deleteFtsIndex(journalId)
        deleteJournalEntryById(journalId)
    }

    /**
     * Formal accounting void / reversal: marks the original transaction as voided
     * and posts an inverse reversal entry referencing the original for complete audit retention.
     */
    @Transaction
    suspend fun voidTransaction(journalId: Long, reason: String = "Reversal / Void"): Long {
        val original = getJournalEntryById(journalId)
            ?: throw IllegalArgumentException("Transaction $journalId not found")
        if (original.isVoided) {
            throw IllegalStateException("Transaction $journalId is already voided")
        }
        if (original.reversalOfId != null) {
            throw IllegalStateException("Cannot void a reversal transaction")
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

    @Query("SELECT COUNT(*) FROM journal_entries WHERE is_voided = 0")
    fun observeTransactionCount(): Flow<Int>

    /**
     * Category spending aggregation within a date range (for statistics & reports).
     * Only sums DEBIT legs on EXPENSE accounts.
     */
    @Query("""
        SELECT 
            a.id AS category_id,
            a.name AS category_name,
            COALESCE(SUM(l.amount), 0.0) AS total_amount,
            COUNT(DISTINCT j.id) AS tx_count,
            COALESCE(e.target_monthly_budget, 0.0) AS budget_target_monthly
        FROM accounts a
        LEFT JOIN envelopes e ON a.default_envelope_id = e.id
        INNER JOIN ledger_entries l ON a.id = l.account_id
        INNER JOIN journal_entries j ON l.journal_id = j.id
        WHERE a.type = 'EXPENSE' 
          AND l.entry_type = 'DEBIT' 
          AND j.is_voided = 0
          AND j.timestamp >= :startTime AND j.timestamp <= :endTime
        GROUP BY a.id, a.name, e.target_monthly_budget
        HAVING total_amount > 0.0
        ORDER BY total_amount DESC
    """)
    fun observeCategorySpendingBetween(startTime: Long, endTime: Long): Flow<List<CategorySpendingTuple>>

    /**
     * Income stream aggregation within a date range (for statistics & reports).
     * Only sums CREDIT legs on INCOME accounts.
     */
    @Query("""
        SELECT 
            a.id AS category_id,
            a.name AS category_name,
            COALESCE(SUM(l.amount), 0.0) AS total_amount,
            COUNT(DISTINCT j.id) AS tx_count,
            0.0 AS budget_target_monthly
        FROM accounts a
        INNER JOIN ledger_entries l ON a.id = l.account_id
        INNER JOIN journal_entries j ON l.journal_id = j.id
        WHERE a.type = 'INCOME' 
          AND l.entry_type = 'CREDIT' 
          AND j.is_voided = 0
          AND j.timestamp >= :startTime AND j.timestamp <= :endTime
        GROUP BY a.id, a.name
        HAVING total_amount > 0.0
        ORDER BY total_amount DESC
    """)
    fun observeCategoryIncomeBetween(startTime: Long, endTime: Long): Flow<List<CategorySpendingTuple>>

    /**
     * Monthly spending aggregation for Trends: groups by YYYY-MM.
     */
    @Query(
        """
        SELECT 
            strftime('%Y-%m', datetime(j.timestamp / 1000, 'unixepoch', 'localtime')) AS monthKey,
            COALESCE(SUM(l.amount), 0.0) AS total
        FROM accounts a
        INNER JOIN ledger_entries l ON a.id = l.account_id
        INNER JOIN journal_entries j ON l.journal_id = j.id
        WHERE a.type = 'EXPENSE' 
          AND l.entry_type = 'DEBIT' 
          AND j.is_voided = 0
          AND j.timestamp >= :startTime AND j.timestamp <= :endTime
        GROUP BY monthKey
        ORDER BY monthKey ASC
    """
    )
    fun observeMonthlySpendingBetween(
        startTime: Long,
        endTime: Long
    ): Flow<List<MonthlyAggregationTuple>>

    /**
     * Monthly income aggregation for Trends: groups by YYYY-MM.
     */
    @Query(
        """
        SELECT 
            strftime('%Y-%m', datetime(j.timestamp / 1000, 'unixepoch', 'localtime')) AS monthKey,
            COALESCE(SUM(l.amount), 0.0) AS total
        FROM accounts a
        INNER JOIN ledger_entries l ON a.id = l.account_id
        INNER JOIN journal_entries j ON l.journal_id = j.id
        WHERE a.type = 'INCOME' 
          AND l.entry_type = 'CREDIT' 
          AND j.is_voided = 0
          AND j.timestamp >= :startTime AND j.timestamp <= :endTime
        GROUP BY monthKey
        ORDER BY monthKey ASC
    """
    )
    fun observeMonthlyIncomeBetween(
        startTime: Long,
        endTime: Long
    ): Flow<List<MonthlyAggregationTuple>>

    /**
     * Scalar total expense in a date range (avoids full category GROUP BY when inactive).
     */
    @Query(
        """
        SELECT COALESCE(SUM(l.amount), 0.0)
        FROM accounts a
        INNER JOIN ledger_entries l ON a.id = l.account_id
        INNER JOIN journal_entries j ON l.journal_id = j.id
        WHERE a.type = 'EXPENSE'
          AND l.entry_type = 'DEBIT'
          AND j.is_voided = 0
          AND j.timestamp >= :startTime AND j.timestamp <= :endTime
    """
    )
    fun observeTotalExpenseBetween(startTime: Long, endTime: Long): Flow<Double>

    /**
     * Scalar total income in a date range (avoids full category GROUP BY when inactive).
     */
    @Query(
        """
        SELECT COALESCE(SUM(l.amount), 0.0)
        FROM accounts a
        INNER JOIN ledger_entries l ON a.id = l.account_id
        INNER JOIN journal_entries j ON l.journal_id = j.id
        WHERE a.type = 'INCOME'
          AND l.entry_type = 'CREDIT'
          AND j.is_voided = 0
          AND j.timestamp >= :startTime AND j.timestamp <= :endTime
    """
    )
    fun observeTotalIncomeBetween(startTime: Long, endTime: Long): Flow<Double>

    /**
     * Category-by-month spending aggregation for 6-month mini sparklines in Split.
     */
    @Query(
        """
        SELECT
            a.id AS category_id,
            strftime('%Y-%m', datetime(j.timestamp / 1000, 'unixepoch', 'localtime')) AS monthKey,
            COALESCE(SUM(l.amount), 0.0) AS total_amount
        FROM accounts a
        INNER JOIN ledger_entries l ON a.id = l.account_id
        INNER JOIN journal_entries j ON l.journal_id = j.id
        WHERE a.type = :accountType
          AND l.entry_type = :entryType
          AND j.is_voided = 0
          AND j.timestamp >= :startTime AND j.timestamp <= :endTime
        GROUP BY a.id, monthKey
        ORDER BY monthKey ASC
    """
    )
    fun observeCategoryMonthlyTotalsBetween(
        accountType: String,
        entryType: String,
        startTime: Long,
        endTime: Long
    ): Flow<List<CategoryMonthlyTuple>>

    /**
     * Single-category monthly totals over a range (for CategoryTransactionSheet 12M trend).
     */
    @Query(
        """
        SELECT
            a.id AS category_id,
            strftime('%Y-%m', datetime(j.timestamp / 1000, 'unixepoch', 'localtime')) AS monthKey,
            COALESCE(SUM(l.amount), 0.0) AS total_amount
        FROM accounts a
        INNER JOIN ledger_entries l ON a.id = l.account_id
        INNER JOIN journal_entries j ON l.journal_id = j.id
        WHERE a.id = :categoryId
          AND l.entry_type = :entryType
          AND j.is_voided = 0
          AND j.timestamp >= :startTime AND j.timestamp <= :endTime
        GROUP BY monthKey
        ORDER BY monthKey ASC
    """
    )
    fun observeSingleCategoryMonthlyTotalsBetween(
        categoryId: Long,
        entryType: String,
        startTime: Long,
        endTime: Long
    ): Flow<List<CategoryMonthlyTuple>>

    /**
     * Period cash disposition (capital deployed into investments + debt principal paid).
     */
    @Query(
        """
        SELECT
            COALESCE(SUM(CASE
                WHEN a.type = 'ASSET' AND a.sub_type = 'SECURITY_HOLDING' AND l.entry_type = 'DEBIT'
                THEN l.amount ELSE 0.0 END), 0.0) AS invested_amount,
            COALESCE(SUM(CASE
                WHEN a.type = 'LIABILITY' AND a.sub_type IN ('LOAN', 'CREDIT_CARD') AND l.entry_type = 'DEBIT'
                THEN l.amount ELSE 0.0 END), 0.0) AS debt_paid_amount
        FROM accounts a
        INNER JOIN ledger_entries l ON a.id = l.account_id
        INNER JOIN journal_entries j ON l.journal_id = j.id
        WHERE j.is_voided = 0
          AND j.reversal_of_id IS NULL
          AND j.timestamp >= :startTime AND j.timestamp <= :endTime
    """
    )
    fun observeCashDispositionBetween(
        startTime: Long,
        endTime: Long
    ): Flow<CashDispositionTuple>

    /**
     * Largest single expense transaction in a period (spike driver for expanded Trends rows).
     */
    @Query(
        """
        SELECT
            j.id AS journal_id,
            j.description AS description,
            l.amount AS amount,
            j.timestamp AS timestamp
        FROM ledger_entries l
        INNER JOIN accounts a ON l.account_id = a.id
        INNER JOIN journal_entries j ON l.journal_id = j.id
        WHERE a.type = 'EXPENSE'
          AND l.entry_type = 'DEBIT'
          AND j.is_voided = 0
          AND j.timestamp >= :startTime AND j.timestamp <= :endTime
        ORDER BY l.amount DESC
        LIMIT 1
    """
    )
    fun observeTopSingleExpenseBetween(
        startTime: Long,
        endTime: Long
    ): Flow<TopExpenseDriverTuple?>

    /**
     * SQLite-side aggregation of Advance Tax & TDS debit legs for a fiscal range,
     * avoiding full-year JournalWithLegs heap allocation.
     */
    @Query(
        """
        SELECT
            COALESCE(SUM(CASE
                WHEN LOWER(a.name) LIKE '%advance tax%'
                  OR LOWER(j.description) LIKE '%advance tax%'
                  OR LOWER(l.notes) LIKE '%advance tax%'
                  OR LOWER(j.description) LIKE '%estimated tax%'
                  OR LOWER(l.notes) LIKE '%estimated tax%'
                  OR LOWER(j.description) LIKE '%challan 280%'
                THEN l.amount ELSE 0.0 END), 0.0) AS advanceTaxPaid,
            COALESCE(SUM(CASE
                WHEN NOT (LOWER(a.name) LIKE '%advance tax%'
                  OR LOWER(j.description) LIKE '%advance tax%'
                  OR LOWER(l.notes) LIKE '%advance tax%'
                  OR LOWER(j.description) LIKE '%estimated tax%'
                  OR LOWER(l.notes) LIKE '%estimated tax%'
                  OR LOWER(j.description) LIKE '%challan 280%')
                 AND (LOWER(a.name) LIKE '%tds%'
                  OR LOWER(a.name) LIKE '%withholding%'
                  OR LOWER(j.description) LIKE '%tds%'
                  OR LOWER(l.notes) LIKE '%tds%'
                  OR LOWER(l.notes) LIKE '%tax deducted%'
                  OR LOWER(j.description) LIKE '%withholding%'
                  OR LOWER(l.notes) LIKE '%withholding%')
                THEN l.amount ELSE 0.0 END), 0.0) AS tdsWithheld
        FROM ledger_entries l
        INNER JOIN journal_entries j ON l.journal_id = j.id
        INNER JOIN accounts a ON l.account_id = a.id
        WHERE j.is_voided = 0
          AND l.entry_type = 'DEBIT'
          AND j.timestamp >= :startTime AND j.timestamp <= :endTime
        """
    )
    fun observePrepaidTaxTotalsBetween(
        startTime: Long,
        endTime: Long
    ): Flow<PrepaidTaxTotalsTuple>

    /**
     * Bounded recent Advance Tax & TDS payment entries for a fiscal range (LIMIT 10).
     */
    @Query(
        """
        SELECT
            j.id AS journal_id,
            j.description AS description,
            l.amount AS amount,
            j.timestamp AS timestamp
        FROM ledger_entries l
        INNER JOIN journal_entries j ON l.journal_id = j.id
        INNER JOIN accounts a ON l.account_id = a.id
        WHERE j.is_voided = 0
          AND l.entry_type = 'DEBIT'
          AND j.timestamp >= :startTime AND j.timestamp <= :endTime
          AND (
              LOWER(a.name) LIKE '%advance tax%'
              OR LOWER(j.description) LIKE '%advance tax%'
              OR LOWER(l.notes) LIKE '%advance tax%'
              OR LOWER(j.description) LIKE '%estimated tax%'
              OR LOWER(l.notes) LIKE '%estimated tax%'
              OR LOWER(a.name) LIKE '%tds%'
              OR LOWER(a.name) LIKE '%withholding%'
              OR LOWER(j.description) LIKE '%tds%'
              OR LOWER(l.notes) LIKE '%tds%'
              OR LOWER(l.notes) LIKE '%tax deducted%'
              OR LOWER(j.description) LIKE '%withholding%'
              OR LOWER(l.notes) LIKE '%withholding%'
          )
        ORDER BY j.timestamp DESC
        LIMIT :limit
        """
    )
    fun observeRecentTaxPaymentsBetween(
        startTime: Long,
        endTime: Long,
        limit: Int = 10
    ): Flow<List<TopExpenseDriverTuple>>

    /**
     * Scalar depreciation cost in a fiscal range (avoids loading full-year JournalWithLegs).
     */
    @Query(
        """
        SELECT COALESCE(SUM(l.amount), 0.0)
        FROM ledger_entries l
        INNER JOIN journal_entries j ON l.journal_id = j.id
        WHERE j.is_voided = 0
          AND j.source_type = 'DEPRECIATION'
          AND l.entry_type = 'DEBIT'
          AND j.timestamp >= :startTime AND j.timestamp <= :endTime
        """
    )
    fun observeDepreciationTotalBetween(startTime: Long, endTime: Long): Flow<Double>

    /**
     * Transactions within a date range for Calendar view and detailed reports.
     */
    @Transaction
    @Query("""
        SELECT * FROM journal_entries 
        WHERE is_voided = 0 AND timestamp >= :startTime AND timestamp <= :endTime
        ORDER BY timestamp DESC, id DESC
    """)
    fun observeTransactionsForDateRange(startTime: Long, endTime: Long): Flow<List<JournalWithLegs>>

    @Transaction
    @Query("""
        SELECT * FROM journal_entries 
        WHERE is_voided = 0 AND timestamp >= :startTime AND timestamp <= :endTime
        ORDER BY timestamp ASC, id ASC
    """)
    suspend fun getTransactionsForDateRangeSync(startTime: Long, endTime: Long): List<JournalWithLegs>

    @Query("SELECT * FROM journal_entries ORDER BY id ASC")
    suspend fun getAllJournalEntries(): List<JournalEntryEntity>

    @Query("SELECT * FROM ledger_entries ORDER BY id ASC")
    suspend fun getAllLedgerEntries(): List<LedgerEntryEntity>

    @Query("SELECT * FROM envelope_transactions ORDER BY id ASC")
    suspend fun getAllEnvelopeTransactions(): List<EnvelopeTransactionEntity>

    /**
     * Daily cash flow breakdown (Income vs Expense) between two timestamps.
     */
    @Transaction
    @Query("""
        SELECT 
            strftime('%Y-%m-%d', datetime(j.timestamp / 1000, 'unixepoch', 'localtime')) AS date_key,
            COALESCE(SUM(CASE WHEN a.type = 'INCOME' AND l.entry_type = 'CREDIT' THEN l.amount ELSE 0.0 END), 0.0) AS income_amount,
            COALESCE(SUM(CASE WHEN a.type = 'EXPENSE' AND l.entry_type = 'DEBIT' THEN l.amount ELSE 0.0 END), 0.0) AS expense_amount
        FROM journal_entries j
        INNER JOIN ledger_entries l ON j.id = l.journal_id
        INNER JOIN accounts a ON l.account_id = a.id
        WHERE j.is_voided = 0 AND j.timestamp >= :startTime AND j.timestamp <= :endTime
        GROUP BY date_key
        ORDER BY date_key ASC
    """)
    fun observeDailyCashFlowBetween(startTime: Long, endTime: Long): Flow<List<DailyCashFlowTuple>>

    @Query("DELETE FROM envelope_transactions")
    suspend fun deleteAllEnvelopeTransactions()

    @Query("DELETE FROM ledger_entries")
    suspend fun deleteAllLedgerEntries()

    @Query("DELETE FROM journal_entries")
    suspend fun deleteAllJournalEntries()

    @Query("DELETE FROM transactions_fts")
    suspend fun deleteAllFts()

    @Query("SELECT COUNT(*) FROM journal_entries WHERE is_voided = 0")
    suspend fun getTransactionCount(): Int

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
    """
    )
    suspend fun updateCategoryLegForJournal(
        journalId: Long,
        newCategoryId: Long,
        expectedType: AccountType
    ): Int

    @Transaction
    suspend fun voidTransactionsBulk(journalIds: List<Long>): BulkActionResult {
        if (journalIds.isEmpty()) return BulkActionResult(0, 0)
        var affected = 0
        var skipped = 0
        for (chunk in journalIds.distinct().chunked(250)) {
            val protectedIds =
                (findTradeLinkedJournalIds(chunk) + findDepreciationLinkedJournalIds(chunk)).toSet()
            for (id in chunk) {
                val entry = getJournalEntryById(id)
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
            val protectedIds =
                (findTradeLinkedJournalIds(chunk) + findDepreciationLinkedJournalIds(chunk)).toSet()
            for (id in chunk) {
                val entry = getJournalEntryById(id)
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
        for (chunk in journalIds.distinct().chunked(250)) {
            val protectedIds =
                (findTradeLinkedJournalIds(chunk) + findDepreciationLinkedJournalIds(chunk)).toSet()
            for (id in chunk) {
                val entry = getJournalEntryById(id)
                if (entry == null || entry.isVoided || entry.reversalOfId != null || id in protectedIds) {
                    skipped++
                } else {
                    val updated = updateCategoryLegForJournal(id, newCategoryId, expectedType)
                    if (updated > 0) affected++ else skipped++
                }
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

    @Query("DELETE FROM accounts WHERE sub_type IN ('RECEIVABLE', 'PAYABLE', 'LOAN', 'PHYSICAL_ASSET', 'GOLD')")
    suspend fun deleteOrphanedLinkedAccounts()

    @Query("UPDATE recurring_transactions SET last_executed_date = :now, next_due_date = :nextDue WHERE is_active = 1 AND next_due_date <= :now")
    suspend fun advanceRecurringDueDatesPast(now: Long, nextDue: Long)

    @Query("INSERT INTO transactions_fts(transactions_fts) VALUES('rebuild')")
    suspend fun rebuildFtsIndex()

    @Transaction
    suspend fun resetTransactionsKeepingAccounts(now: Long, nextDue: Long) {
        deleteAllEnvelopeTransactions()
        deleteAllFts()
        deleteAllLedgerEntries()
        deleteAllJournalEntries()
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
        WHERE j.is_voided = 0 AND j.timestamp >= :startTime AND j.timestamp <= :endTime
        GROUP BY l.account_id
    """
    )
    suspend fun getAccountPeriodFlowsBetween(
        startTime: Long,
        endTime: Long
    ): List<AccountPeriodFlowTuple>

    @Query("SELECT journal_id FROM investment_trades")
    suspend fun getAllTradeJournalIds(): List<Long>

    @Query("SELECT executed_journal_id FROM depreciation_schedules WHERE executed_journal_id IS NOT NULL")
    suspend fun getAllDepreciationJournalIds(): List<Long>

    @Query("SELECT id FROM journal_entries WHERE timestamp <= :endTime")
    suspend fun getJournalIdsUpTo(endTime: Long): List<Long>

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

    @Transaction
    @Query(
        """
        SELECT COALESCE(SUM(
            CASE WHEN a.type = 'ASSET' THEN
                CASE WHEN l.entry_type = 'DEBIT' THEN l.amount ELSE -l.amount END
            ELSE
                CASE WHEN l.entry_type = 'CREDIT' THEN l.amount ELSE -l.amount END
            END
        ), 0.0)
        FROM ledger_entries l
        INNER JOIN journal_entries j ON l.journal_id = j.id
        INNER JOIN accounts a ON l.account_id = a.id
        WHERE l.account_id = :accountId
          AND j.is_voided = 0
          AND j.timestamp < :beforeTimestamp
    """
    )
    fun observeAccountSignedBalanceBefore(accountId: Long, beforeTimestamp: Long): Flow<Double>
}

data class AccountPeriodFlowTuple(
    val accountId: Long,
    val totalDebit: Double,
    val totalCredit: Double
)

data class BulkActionResult(
    val affectedCount: Int,
    val skippedCount: Int
)
