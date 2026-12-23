package com.fidluc.moneymanager.data.database.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
import com.fidluc.moneymanager.data.database.model.CashDispositionTuple
import com.fidluc.moneymanager.data.database.model.CategoryMonthlyTuple
import com.fidluc.moneymanager.data.database.model.CategorySpendingTuple
import com.fidluc.moneymanager.data.database.model.DailyCashFlowTuple
import com.fidluc.moneymanager.data.database.model.MonthlyAggregationTuple
import com.fidluc.moneymanager.data.database.model.PrepaidTaxTotalsTuple
import com.fidluc.moneymanager.data.database.model.TopExpenseDriverTuple
import kotlinx.coroutines.flow.Flow

/**
 * Analytics, reporting, and SQLite-side aggregation Data Access Object for the ledger.
 * Split from [LedgerDao] to keep core CRUD/transaction writes focused and modular.
 */
@Dao
interface LedgerAnalyticsDao {

    /**
     * Category spending aggregation within a date range (for statistics & reports).
     * Only sums DEBIT legs on EXPENSE accounts.
     */
    @Query(
        """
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
          AND j.is_voided = 0 AND j.reversal_of_id IS NULL
          AND j.timestamp >= :startTime AND j.timestamp <= :endTime
        GROUP BY a.id, a.name, e.target_monthly_budget
        HAVING total_amount > 0.0
        ORDER BY total_amount DESC
    """
    )
    fun observeCategorySpendingBetween(
        startTime: Long,
        endTime: Long
    ): Flow<List<CategorySpendingTuple>>

    /**
     * Income stream aggregation within a date range (for statistics & reports).
     * Only sums CREDIT legs on INCOME accounts.
     */
    @Query(
        """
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
          AND j.is_voided = 0 AND j.reversal_of_id IS NULL
          AND j.timestamp >= :startTime AND j.timestamp <= :endTime
        GROUP BY a.id, a.name
        HAVING total_amount > 0.0
        ORDER BY total_amount DESC
    """
    )
    fun observeCategoryIncomeBetween(
        startTime: Long,
        endTime: Long
    ): Flow<List<CategorySpendingTuple>>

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
          AND j.is_voided = 0 AND j.reversal_of_id IS NULL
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
          AND j.is_voided = 0 AND j.reversal_of_id IS NULL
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
          AND j.is_voided = 0 AND j.reversal_of_id IS NULL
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
          AND j.is_voided = 0 AND j.reversal_of_id IS NULL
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
          AND j.is_voided = 0 AND j.reversal_of_id IS NULL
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
          AND j.is_voided = 0 AND j.reversal_of_id IS NULL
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
        WHERE j.is_voided = 0 AND j.reversal_of_id IS NULL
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
          AND j.is_voided = 0 AND j.reversal_of_id IS NULL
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
                  OR LOWER(a.name) LIKE '%estimated tax%'
                  OR LOWER(l.notes) LIKE '%advance tax%'
                  OR LOWER(l.notes) LIKE '%estimated tax%'
                  OR LOWER(l.notes) LIKE '%challan 280%'
                THEN l.amount ELSE 0.0 END), 0.0) AS advanceTaxPaid,
            COALESCE(SUM(CASE
                WHEN NOT (LOWER(a.name) LIKE '%advance tax%'
                  OR LOWER(a.name) LIKE '%estimated tax%'
                  OR LOWER(l.notes) LIKE '%advance tax%'
                  OR LOWER(l.notes) LIKE '%estimated tax%'
                  OR LOWER(l.notes) LIKE '%challan 280%')
                 AND (LOWER(a.name) LIKE '%tds%'
                  OR LOWER(a.name) LIKE '%withholding%'
                  OR LOWER(l.notes) LIKE '%tds%'
                  OR LOWER(l.notes) LIKE '%tax deducted%'
                  OR LOWER(l.notes) LIKE '%withholding%')
                THEN l.amount ELSE 0.0 END), 0.0) AS tdsWithheld
        FROM ledger_entries l
        INNER JOIN journal_entries j ON l.journal_id = j.id
        INNER JOIN accounts a ON l.account_id = a.id
        WHERE j.is_voided = 0 AND j.reversal_of_id IS NULL
          AND l.entry_type = 'DEBIT'
          AND (a.type = 'EXPENSE' OR a.sub_type = 'RECEIVABLE')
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
        WHERE j.is_voided = 0 AND j.reversal_of_id IS NULL
          AND l.entry_type = 'DEBIT'
          AND (a.type = 'EXPENSE' OR a.sub_type = 'RECEIVABLE')
          AND j.timestamp >= :startTime AND j.timestamp <= :endTime
          AND (
              LOWER(a.name) LIKE '%advance tax%'
              OR LOWER(a.name) LIKE '%estimated tax%'
              OR LOWER(l.notes) LIKE '%advance tax%'
              OR LOWER(l.notes) LIKE '%estimated tax%'
              OR LOWER(l.notes) LIKE '%challan 280%'
              OR LOWER(a.name) LIKE '%tds%'
              OR LOWER(a.name) LIKE '%withholding%'
              OR LOWER(l.notes) LIKE '%tds%'
              OR LOWER(l.notes) LIKE '%tax deducted%'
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
        WHERE j.is_voided = 0 AND j.reversal_of_id IS NULL
          AND j.source_type = 'DEPRECIATION'
          AND l.entry_type = 'DEBIT'
          AND j.timestamp >= :startTime AND j.timestamp <= :endTime
        """
    )
    fun observeDepreciationTotalBetween(startTime: Long, endTime: Long): Flow<Double>

    /**
     * Daily cash flow breakdown (Income vs Expense) between two timestamps.
     */
    @Transaction
    @Query(
        """
        SELECT 
            strftime('%Y-%m-%d', datetime(j.timestamp / 1000, 'unixepoch', 'localtime')) AS date_key,
            COALESCE(SUM(CASE WHEN a.type = 'INCOME' AND l.entry_type = 'CREDIT' THEN l.amount ELSE 0.0 END), 0.0) AS income_amount,
            COALESCE(SUM(CASE WHEN a.type = 'EXPENSE' AND l.entry_type = 'DEBIT' THEN l.amount ELSE 0.0 END), 0.0) AS expense_amount
        FROM journal_entries j
        INNER JOIN ledger_entries l ON j.id = l.journal_id
        INNER JOIN accounts a ON l.account_id = a.id
        WHERE j.is_voided = 0 AND j.reversal_of_id IS NULL AND j.timestamp >= :startTime AND j.timestamp <= :endTime
        GROUP BY date_key
        ORDER BY date_key ASC
    """
    )
    fun observeDailyCashFlowBetween(startTime: Long, endTime: Long): Flow<List<DailyCashFlowTuple>>

    @Transaction
    @Query(
        """
        SELECT COALESCE(SUM(
            CASE WHEN a.type IN ('ASSET', 'EXPENSE') THEN
                CASE WHEN l.entry_type = 'DEBIT' THEN l.amount ELSE -l.amount END
            ELSE
                CASE WHEN l.entry_type = 'CREDIT' THEN l.amount ELSE -l.amount END
            END
        ), 0.0)
        FROM ledger_entries l
        INNER JOIN journal_entries j ON l.journal_id = j.id
        INNER JOIN accounts a ON l.account_id = a.id
        WHERE l.account_id = :accountId
          AND j.is_voided = 0 AND j.reversal_of_id IS NULL
          AND j.timestamp < :beforeTimestamp
    """
    )
    fun observeAccountSignedBalanceBefore(accountId: Long, beforeTimestamp: Long): Flow<Double>

    @Transaction
    @Query(
        """
        SELECT COALESCE(SUM(
            CASE WHEN a.type IN ('ASSET', 'EXPENSE') THEN
                CASE WHEN l.entry_type = 'DEBIT' THEN l.amount ELSE -l.amount END
            ELSE
                CASE WHEN l.entry_type = 'CREDIT' THEN l.amount ELSE -l.amount END
            END
        ), 0.0)
        FROM ledger_entries l
        INNER JOIN journal_entries j ON l.journal_id = j.id
        INNER JOIN accounts a ON l.account_id = a.id
        WHERE l.account_id = :accountId
          AND j.is_voided = 0 AND j.reversal_of_id IS NULL
          AND (j.timestamp < :beforeTimestamp OR (j.timestamp = :beforeTimestamp AND j.id < :beforeJournalId))
    """
    )
    fun observeAccountSignedBalanceBefore(
        accountId: Long,
        beforeTimestamp: Long,
        beforeJournalId: Long
    ): Flow<Double>
}
