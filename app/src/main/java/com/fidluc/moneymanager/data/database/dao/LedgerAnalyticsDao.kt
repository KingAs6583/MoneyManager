package com.fidluc.moneymanager.data.database.dao

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Query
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
     * Nets CREDIT refunds/reversals against DEBIT expenses.
     */
    @Query(
        """
        SELECT 
            a.id AS category_id,
            a.name AS category_name,
            COALESCE(SUM(CASE WHEN l.entry_type = 'DEBIT' THEN l.amount ELSE -l.amount END), 0.0) AS total_amount,
            COUNT(DISTINCT j.id) AS tx_count,
            COALESCE(e.target_monthly_budget, 0.0) AS budget_target_monthly
        FROM journal_entries j
        INNER JOIN ledger_entries l ON j.id = l.journal_id
        INNER JOIN accounts a ON l.account_id = a.id
        LEFT JOIN envelopes e ON a.default_envelope_id = e.id AND e.is_archived = 0
        WHERE a.type = 'EXPENSE' 
          AND j.is_voided = 0 AND j.reversal_of_id IS NULL
          AND j.timestamp >= :startTime AND j.timestamp <= :endTime
        GROUP BY a.id, a.name, e.target_monthly_budget
        HAVING ABS(total_amount) > 0.0001
        ORDER BY total_amount DESC
    """
    )
    fun observeCategorySpendingBetween(
        startTime: Long,
        endTime: Long
    ): Flow<List<CategorySpendingTuple>>

    /**
     * Income stream aggregation within a date range (for statistics & reports).
     * Nets DEBIT chargebacks/reversals against CREDIT income.
     */
    @Query(
        """
        SELECT 
            a.id AS category_id,
            a.name AS category_name,
            COALESCE(SUM(CASE WHEN l.entry_type = 'CREDIT' THEN l.amount ELSE -l.amount END), 0.0) AS total_amount,
            COUNT(DISTINCT j.id) AS tx_count,
            0.0 AS budget_target_monthly
        FROM journal_entries j
        INNER JOIN ledger_entries l ON j.id = l.journal_id
        INNER JOIN accounts a ON l.account_id = a.id
        WHERE a.type = 'INCOME' 
          AND j.is_voided = 0 AND j.reversal_of_id IS NULL
          AND j.timestamp >= :startTime AND j.timestamp <= :endTime
        GROUP BY a.id, a.name
        HAVING ABS(total_amount) > 0.0001
        ORDER BY total_amount DESC
    """
    )
    fun observeCategoryIncomeBetween(
        startTime: Long,
        endTime: Long
    ): Flow<List<CategorySpendingTuple>>

    /**
     * Monthly spending aggregation for Trends: groups by YYYY-MM, netting refunds.
     */
    @Query(
        """
        SELECT
            strftime('%Y-%m', j.timestamp / 1000, 'unixepoch', 'localtime') AS monthKey,
            COALESCE(SUM(CASE WHEN l.entry_type = 'DEBIT' THEN l.amount ELSE -l.amount END), 0.0) AS total
        FROM journal_entries j
        INNER JOIN ledger_entries l ON j.id = l.journal_id
        INNER JOIN accounts a ON l.account_id = a.id
        WHERE a.type = 'EXPENSE'
          AND j.is_voided = 0 AND j.reversal_of_id IS NULL
          AND j.timestamp >= :startTime AND j.timestamp <= :endTime
        GROUP BY monthKey
        HAVING ABS(total) > 0.0001
        ORDER BY monthKey ASC
    """
    )
    fun observeMonthlySpendingBetween(
        startTime: Long,
        endTime: Long
    ): Flow<List<MonthlyAggregationTuple>>

    /**
     * Monthly income aggregation for Trends: groups by YYYY-MM, netting chargebacks.
     */
    @Query(
        """
        SELECT
            strftime('%Y-%m', j.timestamp / 1000, 'unixepoch', 'localtime') AS monthKey,
            COALESCE(SUM(CASE WHEN l.entry_type = 'CREDIT' THEN l.amount ELSE -l.amount END), 0.0) AS total
        FROM journal_entries j
        INNER JOIN ledger_entries l ON j.id = l.journal_id
        INNER JOIN accounts a ON l.account_id = a.id
        WHERE a.type = 'INCOME'
          AND j.is_voided = 0 AND j.reversal_of_id IS NULL
          AND j.timestamp >= :startTime AND j.timestamp <= :endTime
        GROUP BY monthKey
        HAVING ABS(total) > 0.0001
        ORDER BY monthKey ASC
    """
    )
    fun observeMonthlyIncomeBetween(
        startTime: Long,
        endTime: Long
    ): Flow<List<MonthlyAggregationTuple>>

    /**
     * Scalar total net expense in a date range (avoids full category GROUP BY when inactive).
     */
    @Query(
        """
        SELECT COALESCE(SUM(CASE WHEN l.entry_type = 'DEBIT' THEN l.amount ELSE -l.amount END), 0.0)
        FROM accounts a
        INNER JOIN ledger_entries l ON a.id = l.account_id
        INNER JOIN journal_entries j ON l.journal_id = j.id
        WHERE a.type = 'EXPENSE'
          AND j.is_voided = 0 AND j.reversal_of_id IS NULL
          AND j.timestamp >= :startTime AND j.timestamp <= :endTime
    """
    )
    fun observeTotalExpenseBetween(startTime: Long, endTime: Long): Flow<Double>

    /**
     * Scalar total net expense excluding DEPRECIATION journals so P&L can report
     * operatingExpenses and depreciationCost as strictly disjoint figures.
     */
    @Query(
        """
        SELECT COALESCE(SUM(CASE WHEN l.entry_type = 'DEBIT' THEN l.amount ELSE -l.amount END), 0.0)
        FROM journal_entries j
        INNER JOIN ledger_entries l ON j.id = l.journal_id
        INNER JOIN accounts a ON l.account_id = a.id
        WHERE a.type = 'EXPENSE'
          AND j.is_voided = 0 AND j.reversal_of_id IS NULL
          AND j.source_type != 'DEPRECIATION'
          AND j.timestamp >= :startTime AND j.timestamp <= :endTime
    """
    )
    fun observeOperatingExpenseTotalExcludingDepreciationBetween(
        startTime: Long,
        endTime: Long
    ): Flow<Double>

    /**
     * Scalar total net income in a date range (avoids full category GROUP BY when inactive).
     */
    @Query(
        """
        SELECT COALESCE(SUM(CASE WHEN l.entry_type = 'CREDIT' THEN l.amount ELSE -l.amount END), 0.0)
        FROM accounts a
        INNER JOIN ledger_entries l ON a.id = l.account_id
        INNER JOIN journal_entries j ON l.journal_id = j.id
        WHERE a.type = 'INCOME'
          AND j.is_voided = 0 AND j.reversal_of_id IS NULL
          AND j.timestamp >= :startTime AND j.timestamp <= :endTime
    """
    )
    fun observeTotalIncomeBetween(startTime: Long, endTime: Long): Flow<Double>

    /**
     * Category-by-month net spending/income aggregation for 6-month mini sparklines in Split.
     */
    @Query(
        """
        SELECT
            a.id AS category_id,
            strftime('%Y-%m', j.timestamp / 1000, 'unixepoch', 'localtime') AS monthKey,
            COALESCE(SUM(CASE WHEN l.entry_type = :entryType THEN l.amount ELSE -l.amount END), 0.0) AS total_amount
        FROM accounts a
        INNER JOIN ledger_entries l ON a.id = l.account_id
        INNER JOIN journal_entries j ON l.journal_id = j.id
        WHERE a.type = :accountType
          AND j.is_voided = 0 AND j.reversal_of_id IS NULL
          AND j.timestamp >= :startTime AND j.timestamp <= :endTime
        GROUP BY category_id, monthKey
        HAVING ABS(total_amount) > 0.0001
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
     * Single-category monthly net totals over a range (for CategoryTransactionSheet 12M trend).
     */
    @Query(
        """
        SELECT
            a.id AS category_id,
            strftime('%Y-%m', j.timestamp / 1000, 'unixepoch', 'localtime') AS monthKey,
            COALESCE(SUM(CASE WHEN l.entry_type = :entryType THEN l.amount ELSE -l.amount END), 0.0) AS total_amount
        FROM accounts a
        INNER JOIN ledger_entries l ON a.id = l.account_id
        INNER JOIN journal_entries j ON l.journal_id = j.id
        WHERE a.id = :categoryId
          AND j.is_voided = 0 AND j.reversal_of_id IS NULL
          AND j.timestamp >= :startTime AND j.timestamp <= :endTime
        GROUP BY monthKey
        HAVING ABS(total_amount) > 0.0001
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
     * Period cash disposition (gross cash-funded capital deployed into investments +
     * cash-funded debt principal/card repayments). Excludes opening-balance EQUITY legs,
     * depreciation journals, non-cash corporate actions, and credit-card refunds/cashbacks.
     */
    @Query(
        """
        SELECT
            COALESCE(SUM(
                CASE WHEN has_equity = 0 AND funding_credit_j > 0.0
                     THEN invested_j
                     ELSE 0.0 END
            ), 0.0) AS invested_amount,
            COALESCE(SUM(
                CASE WHEN has_equity = 0 AND debt_debit_j > 0.0 AND funding_credit_j > 0.0
                     THEN MIN(debt_debit_j, funding_credit_j)
                     ELSE 0.0 END
            ), 0.0) AS debt_paid_amount
        FROM (
            SELECT
                j.id AS journal_id,
                MAX(CASE WHEN a.type = 'EQUITY' THEN 1 ELSE 0 END) AS has_equity,
                COALESCE(SUM(CASE
                    WHEN a.type = 'ASSET'
                     AND a.sub_type = 'SECURITY_HOLDING'
                     AND l.entry_type = 'DEBIT'
                    THEN l.amount ELSE 0.0 END), 0.0) AS invested_j,
                COALESCE(SUM(CASE
                    WHEN a.type = 'LIABILITY'
                     AND a.sub_type IN ('LOAN', 'CREDIT_CARD')
                     AND l.entry_type = 'DEBIT'
                    THEN l.amount ELSE 0.0 END), 0.0) AS debt_debit_j,
                COALESCE(SUM(CASE
                    WHEN a.type = 'ASSET'
                     AND a.sub_type IN ('CASH', 'BANK', 'BROKERAGE')
                     AND l.entry_type = 'CREDIT'
                    THEN l.amount ELSE 0.0 END), 0.0) AS funding_credit_j
            FROM (
                SELECT DISTINCT le_t.journal_id
                FROM accounts a_t
                INNER JOIN ledger_entries le_t ON le_t.account_id = a_t.id
                INNER JOIN journal_entries j_t ON j_t.id = le_t.journal_id
                WHERE j_t.is_voided = 0 AND j_t.reversal_of_id IS NULL
                  AND j_t.source_type != 'DEPRECIATION'
                  AND j_t.timestamp >= :startTime AND j_t.timestamp <= :endTime
                  AND (
                      (a_t.type = 'ASSET' AND a_t.sub_type = 'SECURITY_HOLDING')
                      OR (a_t.type = 'LIABILITY' AND a_t.sub_type IN ('LOAN', 'CREDIT_CARD'))
                  )
            ) target_j
            INNER JOIN journal_entries j ON j.id = target_j.journal_id
            INNER JOIN ledger_entries l ON l.journal_id = j.id
            INNER JOIN accounts a ON a.id = l.account_id
            GROUP BY j.id
        )
    """
    )
    fun observeCashDispositionBetween(
        startTime: Long,
        endTime: Long
    ): Flow<CashDispositionTuple>

    /**
     * Monthly signed Net Worth delta (ASSET debits - credits, minus LIABILITY credits - debits)
     * across active accounts included in net worth. Captures opening balances, equity adjustments,
     * and asset revaluations strictly in the month they occur.
     */
    @Query(
        """
        SELECT
            strftime('%Y-%m', j.timestamp / 1000, 'unixepoch', 'localtime') AS monthKey,
            COALESCE(SUM(
                CASE
                    WHEN a.type = 'ASSET' THEN
                        CASE WHEN l.entry_type = 'DEBIT' THEN l.amount ELSE -l.amount END
                    WHEN a.type = 'LIABILITY' THEN
                        CASE WHEN l.entry_type = 'CREDIT' THEN -l.amount ELSE l.amount END
                    ELSE 0.0
                END
            ), 0.0) AS total
        FROM journal_entries j
        INNER JOIN ledger_entries l ON j.id = l.journal_id
        INNER JOIN accounts a ON l.account_id = a.id
        WHERE a.is_active = 1
          AND a.include_in_net_worth = 1
          AND a.type IN ('ASSET', 'LIABILITY')
          AND j.is_voided = 0 AND j.reversal_of_id IS NULL
          AND j.timestamp >= :startTime AND j.timestamp <= :endTime
        GROUP BY monthKey
        HAVING ABS(total) > 0.0001
        ORDER BY monthKey ASC
        """
    )
    fun observeMonthlyNetWorthDeltaBetween(
        startTime: Long,
        endTime: Long
    ): Flow<List<MonthlyAggregationTuple>>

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
            COALESCE(SUM(CASE WHEN is_adv = 1 THEN amount ELSE 0.0 END), 0.0) AS advanceTaxPaid,
            COALESCE(SUM(CASE WHEN is_adv = 0 AND is_tds = 1 THEN amount ELSE 0.0 END), 0.0) AS tdsWithheld
        FROM (
            SELECT
                amount,
                CASE
                    WHEN lname LIKE '%advance tax%'
                      OR lname LIKE '%estimated tax%'
                      OR ((sub_type = 'RECEIVABLE'
                           OR lname LIKE '%tax%'
                           OR lname LIKE '%statutory%'
                           OR lname LIKE '%govt%')
                          AND (lnotes LIKE '%advance tax%'
                            OR lnotes LIKE '%estimated tax%'
                            OR lnotes LIKE '%challan 280%'))
                    THEN 1 ELSE 0
                END AS is_adv,
                CASE
                    WHEN lname LIKE '%tds%'
                      OR lname LIKE '%withholding%'
                      OR lnotes LIKE '%tds%'
                      OR lnotes LIKE '%tax deducted%'
                      OR lnotes LIKE '%withholding%'
                    THEN 1 ELSE 0
                END AS is_tds
            FROM (
                SELECT
                    l.amount AS amount,
                    LOWER(a.name) AS lname,
                    LOWER(COALESCE(l.notes, '')) AS lnotes,
                    a.sub_type AS sub_type
                FROM journal_entries j
                INNER JOIN ledger_entries l ON l.journal_id = j.id
                INNER JOIN accounts a ON l.account_id = a.id
                WHERE j.is_voided = 0 AND j.reversal_of_id IS NULL
                  AND j.timestamp >= :startTime AND j.timestamp <= :endTime
                  AND l.entry_type = 'DEBIT'
                  AND (a.type = 'EXPENSE' OR a.sub_type = 'RECEIVABLE')
            )
            WHERE sub_type = 'RECEIVABLE'
               OR lname LIKE '%tax%'
               OR lname LIKE '%tds%'
               OR lname LIKE '%withholding%'
               OR lname LIKE '%statutory%'
               OR lname LIKE '%govt%'
        )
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
              OR LOWER(a.name) LIKE '%tds%'
              OR LOWER(a.name) LIKE '%withholding%'
              OR ((LOWER(a.name) LIKE '%tax%' OR LOWER(a.name) LIKE '%statutory%' OR LOWER(a.name) LIKE '%govt%' OR a.sub_type = 'RECEIVABLE')
                  AND (LOWER(l.notes) LIKE '%advance tax%'
                    OR LOWER(l.notes) LIKE '%estimated tax%'
                    OR LOWER(l.notes) LIKE '%challan 280%'
                    OR LOWER(l.notes) LIKE '%tds%'
                    OR LOWER(l.notes) LIKE '%tax deducted%'
                    OR LOWER(l.notes) LIKE '%withholding%'))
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
    @Query(
        """
        SELECT
            date(j.timestamp / 1000, 'unixepoch', 'localtime') AS date_key,
            COALESCE(SUM(CASE WHEN a.type = 'INCOME' THEN CASE WHEN l.entry_type = 'CREDIT' THEN l.amount ELSE -l.amount END ELSE 0.0 END), 0.0) AS income_amount,
            COALESCE(SUM(CASE WHEN a.type = 'EXPENSE' THEN CASE WHEN l.entry_type = 'DEBIT' THEN l.amount ELSE -l.amount END ELSE 0.0 END), 0.0) AS expense_amount
        FROM journal_entries j
        INNER JOIN ledger_entries l ON j.id = l.journal_id
        INNER JOIN accounts a ON l.account_id = a.id
        WHERE j.is_voided = 0 AND j.reversal_of_id IS NULL
          AND j.timestamp >= :startTime AND j.timestamp <= :endTime
          AND a.type IN ('INCOME', 'EXPENSE')
        GROUP BY date_key
        ORDER BY date_key ASC
    """
    )
    fun observeDailyCashFlowBetween(startTime: Long, endTime: Long): Flow<List<DailyCashFlowTuple>>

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

    @Query(
        """
        SELECT
            a.id AS category_id,
            a.name AS category_name,
            a.type AS account_type,
            a.sub_type AS account_sub_type,
            CASE
                WHEN a.type IN ('EXPENSE', 'INCOME') THEN 'NET'
                WHEN l.entry_type = 'DEBIT' THEN 'OUT'
                ELSE 'IN'
            END AS direction_key,
            COALESCE(SUM(
                CASE
                    WHEN a.type = 'EXPENSE' THEN
                        CASE WHEN l.entry_type = 'DEBIT' THEN l.amount ELSE -l.amount END
                    WHEN a.type = 'INCOME' THEN
                        CASE WHEN l.entry_type = 'CREDIT' THEN l.amount ELSE -l.amount END
                    ELSE l.amount
                END
            ), 0.0) AS total_amount
        FROM (
            SELECT
                le2.journal_id AS journal_id,
                MAX(CASE WHEN le2.entry_type = 'DEBIT' THEN 1 ELSE 0 END) AS has_debit,
                MAX(CASE WHEN le2.entry_type = 'CREDIT' THEN 1 ELSE 0 END) AS has_credit
            FROM ledger_entries le2
            WHERE le2.account_id = :accountId
            GROUP BY le2.journal_id
        ) acct_j
        CROSS JOIN journal_entries j ON j.id = acct_j.journal_id
        CROSS JOIN ledger_entries l ON l.journal_id = j.id
        INNER JOIN accounts a ON a.id = l.account_id
        WHERE j.is_voided = 0 AND j.reversal_of_id IS NULL
          AND j.timestamp >= :startTime AND j.timestamp <= :endTime
          AND l.account_id != :accountId
          AND (
              a.type IN ('EXPENSE', 'INCOME')
              OR (l.entry_type = 'DEBIT' AND acct_j.has_credit = 1)
              OR (l.entry_type = 'CREDIT' AND acct_j.has_debit = 1)
          )
        GROUP BY a.id, a.name, a.type, a.sub_type, direction_key
        HAVING ABS(total_amount) > 0.0001
        ORDER BY ABS(total_amount) DESC
    """
    )
    fun observeAccountCategorySlicesInRange(
        accountId: Long,
        startTime: Long,
        endTime: Long
    ): Flow<List<AccountCategorySliceTuple>>

    @Query(
        """
        SELECT
            strftime('%Y-%m', j.timestamp / 1000, 'unixepoch', 'localtime') AS month_key,
            COALESCE(SUM(CASE WHEN l.entry_type = 'DEBIT'  THEN l.amount ELSE 0.0 END), 0.0) AS self_debit,
            COALESCE(SUM(CASE WHEN l.entry_type = 'CREDIT' THEN l.amount ELSE 0.0 END), 0.0) AS self_credit
        FROM ledger_entries l
        CROSS JOIN journal_entries j ON l.journal_id = j.id
        WHERE l.account_id = :accountId
          AND j.is_voided = 0 AND j.reversal_of_id IS NULL
          AND j.timestamp >= :startTime AND j.timestamp <= :endTime
        GROUP BY month_key
        ORDER BY month_key ASC
    """
    )
    fun observeAccountMonthlyFlowInRange(
        accountId: Long,
        startTime: Long,
        endTime: Long
    ): Flow<List<AccountMonthlyFlowTuple>>

    @Query(
        """
        SELECT COALESCE(SUM(MIN(j_totals.debit_on_acc, j_totals.recovery_credit)), 0.0)
        FROM (
            SELECT j.id AS journal_id,
                   COALESCE(SUM(CASE WHEN l.account_id = :accountId AND l.entry_type = 'DEBIT' THEN l.amount ELSE 0.0 END), 0.0) AS debit_on_acc,
                   COALESCE(SUM(CASE WHEN l.entry_type = 'CREDIT' AND (
                       l.posting_tag = 'BAD_DEBT_RECOVERY'
                       OR (l.posting_tag IS NULL AND a.type = 'INCOME' AND (
                           LOWER(a.name) LIKE '%bad debt recovery%'
                           OR LOWER(j.description) LIKE 'bad debt recovery:%'
                       ))
                   ) THEN l.amount ELSE 0.0 END), 0.0) AS recovery_credit
            FROM journal_entries j
            INNER JOIN ledger_entries l ON l.journal_id = j.id
            INNER JOIN accounts a ON a.id = l.account_id
            WHERE j.is_voided = 0 AND j.reversal_of_id IS NULL
              AND j.timestamp >= :startTime AND j.timestamp <= :endTime
              AND j.id IN (
                  SELECT DISTINCT le2.journal_id FROM ledger_entries le2
                  WHERE le2.account_id = :accountId
              )
            GROUP BY j.id
            HAVING debit_on_acc > 0.0 AND recovery_credit > 0.0
        ) AS j_totals
    """
    )
    fun observeBadDebtRecoveryReinstatementDebitInRange(
        accountId: Long,
        startTime: Long,
        endTime: Long
    ): Flow<Double>

    /**
     * Category spending aggregation excluding only journals with source_type = 'DEPRECIATION',
     * preserving ordinary expense categories whose names happen to contain "Depreciation".
     */
    @Query(
        """
        SELECT
            a.id AS category_id,
            a.name AS category_name,
            COALESCE(SUM(CASE WHEN l.entry_type = 'DEBIT' THEN l.amount ELSE -l.amount END), 0.0) AS total_amount,
            COUNT(DISTINCT j.id) AS tx_count,
            COALESCE(e.target_monthly_budget, 0.0) AS budget_target_monthly
        FROM journal_entries j
        INNER JOIN ledger_entries l ON j.id = l.journal_id
        INNER JOIN accounts a ON l.account_id = a.id
        LEFT JOIN envelopes e ON a.default_envelope_id = e.id AND e.is_archived = 0
        WHERE a.type = 'EXPENSE'
          AND j.is_voided = 0 AND j.reversal_of_id IS NULL
          AND j.source_type != 'DEPRECIATION'
          AND j.timestamp >= :startTime AND j.timestamp <= :endTime
        GROUP BY a.id, a.name, e.target_monthly_budget
        HAVING ABS(total_amount) > 0.0001
        ORDER BY total_amount DESC
    """
    )
    fun observeCategorySpendingExcludingDepreciationBetween(
        startTime: Long,
        endTime: Long
    ): Flow<List<CategorySpendingTuple>>

    /**
     * Category spending aggregation excluding specified trading expense categories ONLY on
     * journals linked to IntentTag.TRADING trades, so non-trading business brokerage fees
     * remain deductible.
     *
     * Note: On a full swing exit, `investment_trades.journal_id` is updated from the entry
     * journal to the exit journal; excluding unlinked historical entry-charge journals would
     * require a dedicated `entry_journal_id` column in a future schema update.
     */
    @Query(
        """
        SELECT
            a.id AS category_id,
            a.name AS category_name,
            COALESCE(SUM(CASE WHEN l.entry_type = 'DEBIT' THEN l.amount ELSE -l.amount END), 0.0) AS total_amount,
            COUNT(DISTINCT j.id) AS tx_count,
            COALESCE(e.target_monthly_budget, 0.0) AS budget_target_monthly
        FROM journal_entries j
        INNER JOIN ledger_entries l ON j.id = l.journal_id
        INNER JOIN accounts a ON l.account_id = a.id
        LEFT JOIN envelopes e ON a.default_envelope_id = e.id AND e.is_archived = 0
        WHERE a.type = 'EXPENSE'
          AND j.is_voided = 0 AND j.reversal_of_id IS NULL
          AND j.timestamp >= :startTime AND j.timestamp <= :endTime
          AND NOT (
              a.name IN (:excludedCategoryNames)
              AND EXISTS (
                  SELECT 1 FROM investment_trades t
                  WHERE t.journal_id = j.id
                    AND t.intent_tag = 'TRADING'
                    AND t.trade_status IN ('OPEN', 'PARTIAL', 'CLOSED')
                    AND COALESCE(t.exit_timestamp, t.trade_timestamp) >= :startTime
                    AND COALESCE(t.exit_timestamp, t.trade_timestamp) <= :endTime
              )
          )
        GROUP BY a.id, a.name, e.target_monthly_budget
        HAVING ABS(total_amount) > 0.0001
        ORDER BY total_amount DESC
    """
    )
    fun observeCategorySpendingExcludingTradingIntentBetween(
        startTime: Long,
        endTime: Long,
        excludedCategoryNames: List<String>
    ): Flow<List<CategorySpendingTuple>>
}

data class AccountCategorySliceTuple(
    @ColumnInfo(name = "category_id") val categoryId: Long,
    @ColumnInfo(name = "category_name") val categoryName: String,
    @ColumnInfo(name = "account_type") val accountType: String,
    @ColumnInfo(name = "total_amount") val totalAmount: Double,
    @ColumnInfo(name = "account_sub_type") val accountSubType: String = "",
    @ColumnInfo(name = "direction_key") val directionKey: String = "NET"
)

data class AccountMonthlyFlowTuple(
    @ColumnInfo(name = "month_key") val monthKey: String,
    @ColumnInfo(name = "self_debit") val selfDebit: Double,
    @ColumnInfo(name = "self_credit") val selfCredit: Double
)
