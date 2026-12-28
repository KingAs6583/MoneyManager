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
            COALESCE(SUM(CASE
                WHEN a.type = 'ASSET'
                 AND a.sub_type = 'SECURITY_HOLDING'
                 AND l.entry_type = 'DEBIT'
                 AND j.source_type != 'DEPRECIATION'
                 AND NOT EXISTS (
                     SELECT 1 FROM ledger_entries le_eq
                     INNER JOIN accounts a_eq ON a_eq.id = le_eq.account_id
                     WHERE le_eq.journal_id = j.id AND a_eq.type = 'EQUITY'
                 )
                 AND EXISTS (
                     SELECT 1 FROM ledger_entries le_fund
                     INNER JOIN accounts a_fund ON a_fund.id = le_fund.account_id
                     WHERE le_fund.journal_id = j.id
                       AND a_fund.type = 'ASSET'
                       AND a_fund.sub_type IN ('CASH', 'BANK', 'BROKERAGE')
                       AND le_fund.entry_type = 'CREDIT'
                 )
                THEN l.amount ELSE 0.0 END), 0.0) AS invested_amount,
            COALESCE(SUM(CASE
                WHEN a.type = 'LIABILITY'
                 AND a.sub_type IN ('LOAN', 'CREDIT_CARD')
                 AND l.entry_type = 'DEBIT'
                 AND j.source_type != 'DEPRECIATION'
                 AND NOT EXISTS (
                     SELECT 1 FROM ledger_entries le_eq
                     INNER JOIN accounts a_eq ON a_eq.id = le_eq.account_id
                     WHERE le_eq.journal_id = j.id AND a_eq.type = 'EQUITY'
                 )
                 AND NOT EXISTS (
                     SELECT 1 FROM ledger_entries le_exp
                     INNER JOIN accounts a_exp ON a_exp.id = le_exp.account_id
                     WHERE le_exp.journal_id = j.id
                       AND a_exp.type = 'EXPENSE'
                       AND le_exp.entry_type = 'CREDIT'
                 )
                 AND EXISTS (
                     SELECT 1 FROM ledger_entries le_pay
                     INNER JOIN accounts a_pay ON a_pay.id = le_pay.account_id
                     WHERE le_pay.journal_id = j.id
                       AND a_pay.type = 'ASSET'
                       AND a_pay.sub_type IN ('CASH', 'BANK', 'BROKERAGE')
                       AND le_pay.entry_type = 'CREDIT'
                 )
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
            COALESCE(SUM(CASE
                WHEN LOWER(a.name) LIKE '%advance tax%'
                  OR LOWER(a.name) LIKE '%estimated tax%'
                  OR ((LOWER(a.name) LIKE '%tax%' OR LOWER(a.name) LIKE '%statutory%' OR LOWER(a.name) LIKE '%govt%' OR a.sub_type = 'RECEIVABLE')
                      AND (LOWER(l.notes) LIKE '%advance tax%'
                        OR LOWER(l.notes) LIKE '%estimated tax%'
                        OR LOWER(l.notes) LIKE '%challan 280%'))
                THEN l.amount ELSE 0.0 END), 0.0) AS advanceTaxPaid,
            COALESCE(SUM(CASE
                WHEN NOT (LOWER(a.name) LIKE '%advance tax%'
                  OR LOWER(a.name) LIKE '%estimated tax%'
                  OR ((LOWER(a.name) LIKE '%tax%' OR LOWER(a.name) LIKE '%statutory%' OR LOWER(a.name) LIKE '%govt%' OR a.sub_type = 'RECEIVABLE')
                      AND (LOWER(l.notes) LIKE '%advance tax%'
                        OR LOWER(l.notes) LIKE '%estimated tax%'
                        OR LOWER(l.notes) LIKE '%challan 280%')))
                 AND (LOWER(a.name) LIKE '%tds%'
                  OR LOWER(a.name) LIKE '%withholding%'
                  OR ((LOWER(a.name) LIKE '%tax%' OR LOWER(a.name) LIKE '%statutory%' OR LOWER(a.name) LIKE '%govt%' OR a.sub_type = 'RECEIVABLE')
                      AND (LOWER(l.notes) LIKE '%tds%'
                        OR LOWER(l.notes) LIKE '%tax deducted%'
                        OR LOWER(l.notes) LIKE '%withholding%')))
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
        SELECT a.id AS category_id, a.name AS category_name, a.type AS account_type,
               COALESCE(SUM(
                   CASE WHEN a.type = 'EXPENSE' THEN
                       CASE WHEN l.entry_type = 'DEBIT' THEN l.amount ELSE -l.amount END
                   ELSE
                       CASE WHEN l.entry_type = 'CREDIT' THEN l.amount ELSE -l.amount END
                   END
               ), 0.0) AS total_amount
        FROM ledger_entries l
        INNER JOIN journal_entries j ON l.journal_id = j.id
        INNER JOIN accounts a ON l.account_id = a.id
        WHERE j.is_voided = 0 AND j.reversal_of_id IS NULL
          AND j.timestamp >= :startTime AND j.timestamp <= :endTime
          AND l.account_id != :accountId
          AND a.type IN ('EXPENSE', 'INCOME')
          AND EXISTS (
              SELECT 1 FROM ledger_entries le2
              WHERE le2.journal_id = j.id AND le2.account_id = :accountId
          )
        GROUP BY a.id, a.name, a.type
        HAVING total_amount > 0.0
        ORDER BY total_amount DESC
    """
    )
    fun observeAccountCategorySlicesInRange(
        accountId: Long,
        startTime: Long,
        endTime: Long
    ): Flow<List<AccountCategorySliceTuple>>

    @Query(
        """
        SELECT COALESCE(SUM(MIN(j_totals.debit_on_acc, j_totals.recovery_credit)), 0.0)
        FROM (
            SELECT j.id AS journal_id,
                   COALESCE(SUM(CASE WHEN l.account_id = :accountId AND l.entry_type = 'DEBIT' THEN l.amount ELSE 0.0 END), 0.0) AS debit_on_acc,
                   COALESCE(SUM(CASE WHEN l.entry_type = 'CREDIT' AND (
                       l.posting_tag = 'BAD_DEBT_RECOVERY'
                       OR (l.posting_tag IS NULL AND a.type = 'INCOME' AND LOWER(a.name) LIKE '%bad debt recovery%')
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
}

data class AccountCategorySliceTuple(
    @ColumnInfo(name = "category_id") val categoryId: Long,
    @ColumnInfo(name = "category_name") val categoryName: String,
    @ColumnInfo(name = "account_type") val accountType: String,
    @ColumnInfo(name = "total_amount") val totalAmount: Double
)
