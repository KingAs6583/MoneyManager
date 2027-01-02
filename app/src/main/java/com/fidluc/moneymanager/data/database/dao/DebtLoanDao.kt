package com.fidluc.moneymanager.data.database.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.fidluc.moneymanager.data.database.entity.DebtLoanEntity
import com.fidluc.moneymanager.data.database.model.DebtLoanSummaryTuple
import com.fidluc.moneymanager.data.database.model.DebtStatus
import com.fidluc.moneymanager.data.database.model.DebtType
import kotlinx.coroutines.flow.Flow

/**
 * Data Access Object for friend loans, IOUs, personal credit, and EMI obligations.
 * Tied directly to dedicated counterparty accounts for native double-entry ledger settlement.
 */
@Dao
interface DebtLoanDao {

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertDebtLoan(debt: DebtLoanEntity): Long

    @Update
    suspend fun updateDebtLoan(debt: DebtLoanEntity)

    @Delete
    suspend fun deleteDebtLoan(debt: DebtLoanEntity)

    @Query("SELECT * FROM debt_loans WHERE id = :id LIMIT 1")
    suspend fun getDebtLoanById(id: Long): DebtLoanEntity?

    @Query("SELECT * FROM debt_loans WHERE account_id = :accountId LIMIT 1")
    suspend fun getDebtLoanByAccountId(accountId: Long): DebtLoanEntity?

    @Query("SELECT * FROM debt_loans ORDER BY start_date DESC")
    fun observeAllDebts(): Flow<List<DebtLoanEntity>>

    @Query("SELECT * FROM debt_loans WHERE status = :status ORDER BY start_date DESC")
    fun observeDebtsByStatus(status: DebtStatus = DebtStatus.ACTIVE): Flow<List<DebtLoanEntity>>

    @Query("SELECT * FROM debt_loans WHERE debt_type = :debtType AND status = :status ORDER BY start_date DESC")
    fun observeDebtsByType(
        debtType: DebtType,
        status: DebtStatus = DebtStatus.ACTIVE
    ): Flow<List<DebtLoanEntity>>

    @Query("UPDATE debt_loans SET status = :status, updated_at = :updatedAt WHERE id = :id")
    suspend fun updateDebtStatus(
        id: Long,
        status: DebtStatus,
        updatedAt: Long = System.currentTimeMillis()
    )

    /**
     * Native calculation of current outstanding principal for a counterparty account
     * directly from the double-entry ledger.
     */
    @Transaction
    @Query(
        """
        SELECT COALESCE(
            SUM(
                CASE 
                    WHEN j.id IS NOT NULL AND a.type IN ('ASSET', 'EXPENSE') THEN 
                        CASE WHEN l.entry_type = 'DEBIT' THEN l.amount ELSE -l.amount END
                    WHEN j.id IS NOT NULL THEN 
                        CASE WHEN l.entry_type = 'CREDIT' THEN l.amount ELSE -l.amount END
                    ELSE 0.0
                END
            ), 0.0
        )
        FROM accounts a
        LEFT JOIN ledger_entries l ON a.id = l.account_id
        LEFT JOIN journal_entries j ON l.journal_id = j.id AND j.is_voided = 0 AND j.reversal_of_id IS NULL
        WHERE a.id = :accountId
    """
    )
    fun observeOutstandingBalance(accountId: Long): Flow<Double>

    @Transaction
    @Query(
        """
        SELECT COALESCE(
            SUM(
                CASE 
                    WHEN j.id IS NOT NULL AND a.type IN ('ASSET', 'EXPENSE') THEN 
                        CASE WHEN l.entry_type = 'DEBIT' THEN l.amount ELSE -l.amount END
                    WHEN j.id IS NOT NULL THEN 
                        CASE WHEN l.entry_type = 'CREDIT' THEN l.amount ELSE -l.amount END
                    ELSE 0.0
                END
            ), 0.0
        )
        FROM accounts a
        LEFT JOIN ledger_entries l ON a.id = l.account_id
        LEFT JOIN journal_entries j ON l.journal_id = j.id AND j.is_voided = 0 AND j.reversal_of_id IS NULL
        WHERE a.id = :accountId
    """
    )
    suspend fun getOutstandingBalance(accountId: Long): Double

    /**
     * Native balance aggregation for all personal debts and loans directly from the ledger.
     */
    @Transaction
    @Query(
        """
        SELECT 
            d.id,
            d.account_id,
            d.asset_id,
            d.counterparty_name,
            d.debt_type,
            d.principal_amount,
            d.interest_rate,
            d.interest_type,
            d.tenure_months,
            d.payment_due_day,
            d.emi_amount,
            d.start_date,
            d.due_date,
            d.status,
            d.notes,
            ast.asset_name AS asset_name,
            COALESCE(
                SUM(
                    CASE 
                        WHEN j.id IS NOT NULL AND a.type IN ('ASSET', 'EXPENSE') THEN 
                            CASE WHEN l.entry_type = 'DEBIT' THEN l.amount ELSE -l.amount END
                        WHEN j.id IS NOT NULL THEN 
                            CASE WHEN l.entry_type = 'CREDIT' THEN l.amount ELSE -l.amount END
                        ELSE 0.0
                    END
                ), 0.0
            ) AS current_balance,
            MAX(
                CASE
                    WHEN j.id IS NOT NULL AND a.type IN ('ASSET', 'EXPENSE') AND l.entry_type = 'CREDIT' THEN j.timestamp
                    WHEN j.id IS NOT NULL AND a.type NOT IN ('ASSET', 'EXPENSE') AND l.entry_type = 'DEBIT' THEN j.timestamp
                    ELSE NULL
                END
            ) AS last_payment_timestamp
        FROM debt_loans d
        INNER JOIN accounts a ON d.account_id = a.id
        LEFT JOIN asset_holdings ast ON d.asset_id = ast.id
        LEFT JOIN ledger_entries l ON a.id = l.account_id
        LEFT JOIN journal_entries j ON l.journal_id = j.id AND j.is_voided = 0 AND j.reversal_of_id IS NULL
        GROUP BY d.id
        ORDER BY d.start_date DESC
    """
    )
    fun observeDebtLoanSummaries(): Flow<List<DebtLoanSummaryTuple>>

    @Query("SELECT * FROM debt_loans ORDER BY start_date DESC")
    suspend fun getAllDebts(): List<DebtLoanEntity>

    /**
     * Exact SQLite aggregate for total interest paid on a loan across all non-voided
     * repayment journals (never truncated by the 50-row UI history limit).
     */
    @Query(
        """
        SELECT COALESCE(SUM(le.amount), 0.0)
        FROM ledger_entries le
        INNER JOIN journal_entries j ON le.journal_id = j.id
        INNER JOIN accounts a ON le.account_id = a.id
        WHERE j.is_voided = 0
          AND j.reversal_of_id IS NULL
          AND le.entry_type = 'DEBIT'
          AND EXISTS (
              SELECT 1 FROM ledger_entries loan_leg
              WHERE loan_leg.journal_id = j.id AND loan_leg.account_id = :loanAccountId
          )
          AND a.type = 'EXPENSE'
          AND LOWER(a.name) NOT LIKE '%foreclosure%'
          AND LOWER(a.name) NOT LIKE '%frictional%'
          AND LOWER(le.notes) NOT LIKE '%(foreclosure charges)'
          AND LOWER(le.notes) NOT LIKE 'loan foreclosure%'
          AND (
              le.posting_tag = 'LOAN_INTEREST'
              OR (
                  le.posting_tag IS NULL
                  AND (
                      LOWER(a.name) LIKE '%interest%'
                      OR LOWER(le.notes) LIKE '%interest%'
                  )
              )
          )
        """
    )
    fun observeTotalInterestPaidForLoan(loanAccountId: Long): Flow<Double>

    /**
     * Computes remaining unrecovered bad-debt write-off for a personal receivable account.
     * Supports both machine-readable posting tags and legacy untagged system category names,
     * capping each journal's write-off contribution at the minimum of the receivable credit leg(s)
     * and the bad-debt expense debit leg(s) so multi-leg partial repayments cannot inflate recovery.
     */
    @Query(
        """
        SELECT
            COALESCE((
                SELECT SUM(MIN(acct_credit, wo_debit))
                FROM (
                    SELECT
                        j.id AS journal_id,
                        SUM(CASE WHEN le.account_id = :accountId AND le.entry_type = 'CREDIT' THEN le.amount ELSE 0.0 END) AS acct_credit,
                        SUM(CASE
                            WHEN le.entry_type = 'DEBIT'
                             AND (
                                 le.posting_tag = 'BAD_DEBT_WRITE_OFF'
                                 OR (le.posting_tag IS NULL
                                     AND a.type = 'EXPENSE'
                                     AND (LOWER(a.name) = 'bad debt / write-off'
                                          OR LOWER(j.description) LIKE 'bad debt write-off:%'))
                             )
                            THEN le.amount ELSE 0.0
                        END) AS wo_debit
                    FROM ledger_entries le
                    INNER JOIN journal_entries j ON le.journal_id = j.id
                    INNER JOIN accounts a ON le.account_id = a.id
                    WHERE j.is_voided = 0 AND j.reversal_of_id IS NULL
                      AND EXISTS (
                          SELECT 1 FROM ledger_entries le2
                          WHERE le2.journal_id = j.id AND le2.account_id = :accountId
                      )
                    GROUP BY j.id
                    HAVING acct_credit > 0.0 AND wo_debit > 0.0
                )
            ), 0.0)
            -
            COALESCE((
                SELECT SUM(rec_leg.amount)
                FROM ledger_entries rec_leg
                INNER JOIN journal_entries j ON rec_leg.journal_id = j.id
                INNER JOIN accounts rec_acc ON rec_leg.account_id = rec_acc.id
                WHERE rec_leg.entry_type = 'CREDIT'
                  AND j.is_voided = 0 AND j.reversal_of_id IS NULL
                  AND EXISTS (
                      SELECT 1 FROM ledger_entries p_leg
                      WHERE p_leg.journal_id = j.id AND p_leg.account_id = :accountId
                  )
                  AND (
                      rec_leg.posting_tag = 'BAD_DEBT_RECOVERY'
                      OR (rec_leg.posting_tag IS NULL
                          AND rec_acc.type = 'INCOME'
                          AND (LOWER(rec_acc.name) = 'bad debt recovery'
                               OR LOWER(j.description) LIKE 'bad debt recovery:%'))
                  )
            ), 0.0)
        """
    )
    fun observeUnrecoveredBadDebtWriteOff(accountId: Long): Flow<Double>

    @Query(
        """
        SELECT
            COALESCE((
                SELECT SUM(MIN(acct_credit, wo_debit))
                FROM (
                    SELECT
                        j.id AS journal_id,
                        SUM(CASE WHEN le.account_id = :accountId AND le.entry_type = 'CREDIT' THEN le.amount ELSE 0.0 END) AS acct_credit,
                        SUM(CASE
                            WHEN le.entry_type = 'DEBIT'
                             AND (
                                 le.posting_tag = 'BAD_DEBT_WRITE_OFF'
                                 OR (le.posting_tag IS NULL
                                     AND a.type = 'EXPENSE'
                                     AND (LOWER(a.name) = 'bad debt / write-off'
                                          OR LOWER(j.description) LIKE 'bad debt write-off:%'))
                             )
                            THEN le.amount ELSE 0.0
                        END) AS wo_debit
                    FROM ledger_entries le
                    INNER JOIN journal_entries j ON le.journal_id = j.id
                    INNER JOIN accounts a ON le.account_id = a.id
                    WHERE j.is_voided = 0 AND j.reversal_of_id IS NULL
                      AND EXISTS (
                          SELECT 1 FROM ledger_entries le2
                          WHERE le2.journal_id = j.id AND le2.account_id = :accountId
                      )
                    GROUP BY j.id
                    HAVING acct_credit > 0.0 AND wo_debit > 0.0
                )
            ), 0.0)
            -
            COALESCE((
                SELECT SUM(rec_leg.amount)
                FROM ledger_entries rec_leg
                INNER JOIN journal_entries j ON rec_leg.journal_id = j.id
                INNER JOIN accounts rec_acc ON rec_leg.account_id = rec_acc.id
                WHERE rec_leg.entry_type = 'CREDIT'
                  AND j.is_voided = 0 AND j.reversal_of_id IS NULL
                  AND EXISTS (
                      SELECT 1 FROM ledger_entries p_leg
                      WHERE p_leg.journal_id = j.id AND p_leg.account_id = :accountId
                  )
                  AND (
                      rec_leg.posting_tag = 'BAD_DEBT_RECOVERY'
                      OR (rec_leg.posting_tag IS NULL
                          AND rec_acc.type = 'INCOME'
                          AND (LOWER(rec_acc.name) = 'bad debt recovery'
                               OR LOWER(j.description) LIKE 'bad debt recovery:%'))
                  )
            ), 0.0)
        """
    )
    suspend fun getUnrecoveredBadDebtWriteOffSync(accountId: Long): Double

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDebtLoans(debts: List<DebtLoanEntity>): List<Long>

    @Query("DELETE FROM debt_loans")
    suspend fun deleteAllDebts()
}
