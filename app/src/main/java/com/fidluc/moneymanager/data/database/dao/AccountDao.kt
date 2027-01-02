package com.fidluc.moneymanager.data.database.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.model.AccountBalanceTuple
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.CreditCardUtilizationTuple
import kotlinx.coroutines.flow.Flow

/**
 * High-performance Data Access Object for accounts and native SQLite balance aggregation.
 * All aggregation queries use native COALESCE(SUM(...), 0.0) to prevent loading large
 * transaction graphs into Android heap memory.
 */
@Dao
interface AccountDao {

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAccount(account: AccountEntity): Long

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAccounts(accounts: List<AccountEntity>): List<Long>

    @Update
    suspend fun updateAccount(account: AccountEntity)

    @Query("UPDATE accounts SET currency = :currencyCode, updated_at = :updatedAt WHERE currency != :currencyCode")
    suspend fun updateAllAccountsCurrency(
        currencyCode: String,
        updatedAt: Long = System.currentTimeMillis()
    )

    @Delete
    suspend fun deleteAccount(account: AccountEntity)

    @Query("SELECT * FROM accounts WHERE id = :id LIMIT 1")
    suspend fun getAccountById(id: Long): AccountEntity?

    @Query("SELECT id FROM accounts WHERE id IN (:ids)")
    suspend fun getExistingAccountIds(ids: List<Long>): List<Long>

    @Query("SELECT * FROM accounts WHERE id = :id LIMIT 1")
    fun observeAccountById(id: Long): Flow<AccountEntity?>

    @Query("SELECT * FROM accounts WHERE is_active = 1 ORDER BY type ASC, name ASC")
    fun observeAllActiveAccounts(): Flow<List<AccountEntity>>

    @Query("SELECT * FROM accounts WHERE is_active = 0 ORDER BY type ASC, name ASC")
    fun observeArchivedAccounts(): Flow<List<AccountEntity>>

    @Query("SELECT * FROM accounts ORDER BY id ASC")
    suspend fun getAllAccounts(): List<AccountEntity>

    @Query("SELECT * FROM accounts WHERE name = :name AND is_active = 1 LIMIT 1")
    suspend fun getAccountByName(name: String): AccountEntity?

    @Query("SELECT * FROM accounts WHERE name = :name COLLATE NOCASE AND type = :type ORDER BY (name = :name) DESC, id ASC LIMIT 1")
    suspend fun getAccountByNameAndTypeIncludingArchived(
        name: String,
        type: AccountType
    ): AccountEntity?

    @Query("SELECT * FROM accounts WHERE type = :type AND is_active = 1 ORDER BY name ASC")
    fun observeAccountsByType(type: AccountType): Flow<List<AccountEntity>>

    @Query("SELECT * FROM accounts WHERE parent_id = :parentId AND is_active = 1 ORDER BY name ASC")
    fun observeSubAccounts(parentId: Long): Flow<List<AccountEntity>>

    @Query("SELECT * FROM accounts WHERE id = :accountId OR parent_id = :accountId ORDER BY parent_id IS NOT NULL ASC, name ASC")
    fun observeAccountAndChildrenIncludingArchived(accountId: Long): Flow<List<AccountEntity>>

    /**
     * Native SQLite aggregation for all active account balances without loading ledger records.
     * Respects standard accounting equation:
     * - Assets & Expenses increase with DEBIT, decrease with CREDIT
     * - Liabilities, Equity & Income increase with CREDIT, decrease with DEBIT
     */
    @Query(
        """
        SELECT 
            a.id AS account_id,
            a.name AS account_name,
            a.type AS account_type,
            a.sub_type AS account_sub_type,
            COALESCE(
                SUM(
                    CASE 
                        WHEN j.id IS NOT NULL THEN
                            CASE 
                                WHEN a.type IN ('ASSET', 'EXPENSE') THEN 
                                    CASE WHEN l.entry_type = 'DEBIT' THEN l.amount ELSE -l.amount END
                                ELSE 
                                    CASE WHEN l.entry_type = 'CREDIT' THEN l.amount ELSE -l.amount END
                            END
                        ELSE 0.0
                    END
                ), 0.0
            ) AS current_balance,
            COALESCE(SUM(CASE WHEN j.id IS NOT NULL AND l.entry_type = 'DEBIT' THEN l.amount ELSE 0.0 END), 0.0) AS total_debit,
            COALESCE(SUM(CASE WHEN j.id IS NOT NULL AND l.entry_type = 'CREDIT' THEN l.amount ELSE 0.0 END), 0.0) AS total_credit,
            a.include_in_net_worth AS include_in_net_worth,
            a.display_percentage AS display_percentage
        FROM accounts a
        LEFT JOIN ledger_entries l ON a.id = l.account_id
        LEFT JOIN journal_entries j ON l.journal_id = j.id AND j.is_voided = 0 AND j.reversal_of_id IS NULL
        WHERE a.is_active = 1
        GROUP BY a.id
        ORDER BY a.type ASC, a.name ASC
    """
    )
    fun observeAllAccountBalances(): Flow<List<AccountBalanceTuple>>

    /**
     * Native balance calculation for a single specific account.
     */
    @Query(
        """
        SELECT 
            a.id AS account_id,
            a.name AS account_name,
            a.type AS account_type,
            a.sub_type AS account_sub_type,
            COALESCE(
                SUM(
                    CASE 
                        WHEN j.id IS NOT NULL THEN
                            CASE 
                                WHEN a.type IN ('ASSET', 'EXPENSE') THEN 
                                    CASE WHEN l.entry_type = 'DEBIT' THEN l.amount ELSE -l.amount END
                                ELSE 
                                    CASE WHEN l.entry_type = 'CREDIT' THEN l.amount ELSE -l.amount END
                            END
                        ELSE 0.0
                    END
                ), 0.0
            ) AS current_balance,
            COALESCE(SUM(CASE WHEN j.id IS NOT NULL AND l.entry_type = 'DEBIT' THEN l.amount ELSE 0.0 END), 0.0) AS total_debit,
            COALESCE(SUM(CASE WHEN j.id IS NOT NULL AND l.entry_type = 'CREDIT' THEN l.amount ELSE 0.0 END), 0.0) AS total_credit,
            a.include_in_net_worth AS include_in_net_worth,
            a.display_percentage AS display_percentage
        FROM accounts a
        LEFT JOIN ledger_entries l ON a.id = l.account_id
        LEFT JOIN journal_entries j ON l.journal_id = j.id AND j.is_voided = 0 AND j.reversal_of_id IS NULL
        WHERE a.id = :accountId
        GROUP BY a.id
    """
    )
    fun observeAccountBalanceById(accountId: Long): Flow<AccountBalanceTuple?>

    /**
     * Offline net worth calculation: Total Assets minus Total Liabilities.
     */
    @Query(
        """
        SELECT 
            COALESCE(
                SUM(
                    CASE 
                        WHEN j.id IS NOT NULL THEN
                            CASE 
                                WHEN a.type = 'ASSET' THEN 
                                    CASE WHEN l.entry_type = 'DEBIT' THEN l.amount ELSE -l.amount END
                                WHEN a.type = 'LIABILITY' THEN 
                                    CASE WHEN l.entry_type = 'CREDIT' THEN -l.amount ELSE l.amount END
                                ELSE 0.0
                            END
                        ELSE 0.0
                    END
                ), 0.0
            )
        FROM accounts a
        LEFT JOIN ledger_entries l ON a.id = l.account_id
        LEFT JOIN journal_entries j ON l.journal_id = j.id AND j.is_voided = 0 AND j.reversal_of_id IS NULL
        WHERE a.is_active = 1 AND a.type IN ('ASSET', 'LIABILITY') AND a.include_in_net_worth = 1
    """
    )
    fun observeNetWorth(): Flow<Double>

    /**
     * High-performance SQLite C++ aggregation for Total Liquid Cash (CASH, BANK).
     * Excludes brokerage, securities, physical assets, loans, and categories.
     */
    @Query(
        """
        SELECT 
            COALESCE(
                SUM(
                    CASE 
                        WHEN j.id IS NOT NULL THEN
                            CASE 
                                WHEN a.type = 'ASSET' THEN 
                                    CASE WHEN l.entry_type = 'DEBIT' THEN l.amount ELSE -l.amount END
                                WHEN a.type = 'LIABILITY' THEN 
                                    CASE WHEN l.entry_type = 'CREDIT' THEN -l.amount ELSE l.amount END
                                ELSE 0.0
                            END
                        ELSE 0.0
                    END
                ), 0.0
            )
        FROM accounts a
        LEFT JOIN ledger_entries l ON a.id = l.account_id
        LEFT JOIN journal_entries j ON l.journal_id = j.id AND j.is_voided = 0 AND j.reversal_of_id IS NULL
        WHERE a.is_active = 1 
          AND a.sub_type IN ('CASH', 'BANK') 
          AND a.include_in_net_worth = 1
    """
    )
    fun observeTotalLiquidCash(): Flow<Double>

    @Query("SELECT * FROM accounts ORDER BY type ASC, name ASC")
    fun observeAllAccountsIncludingArchived(): Flow<List<AccountEntity>>

    @Query("SELECT COUNT(*) FROM accounts")
    suspend fun getAccountCount(): Int

    @Query("SELECT COUNT(*) FROM accounts WHERE is_active = 1")
    fun observeActiveAccountCount(): Flow<Int>

    /**
     * Credit card utilization query: calculates current borrowed balance against credit limit.
     * Returns all active credit cards (used for card management & Debts tab).
     */
    @Query(
        """
        SELECT 
            a.id AS account_id,
            a.name AS account_name,
            a.credit_limit AS credit_limit,
            COALESCE(
                SUM(
                    CASE 
                        WHEN j.id IS NOT NULL THEN
                            CASE WHEN l.entry_type = 'CREDIT' THEN l.amount ELSE -l.amount END
                        ELSE 0.0
                    END
                ), 0.0
            ) AS current_balance,
            a.billing_cycle_day AS billing_cycle_day,
            a.payment_due_day AS payment_due_day
        FROM accounts a
        LEFT JOIN ledger_entries l ON a.id = l.account_id
        LEFT JOIN journal_entries j ON l.journal_id = j.id AND j.is_voided = 0 AND j.reversal_of_id IS NULL
        WHERE a.is_active = 1 AND a.sub_type = 'CREDIT_CARD'
        GROUP BY a.id, a.name, a.credit_limit, a.billing_cycle_day, a.payment_due_day
        ORDER BY a.name ASC
    """
    )
    fun observeCreditCardUtilization(): Flow<List<CreditCardUtilizationTuple>>

    /**
     * Personal credit card utilization query: includes only active credit cards flagged for Net Worth.
     */
    @Query(
        """
        SELECT 
            a.id AS account_id,
            a.name AS account_name,
            a.credit_limit AS credit_limit,
            COALESCE(
                SUM(
                    CASE 
                        WHEN j.id IS NOT NULL THEN
                            CASE WHEN l.entry_type = 'CREDIT' THEN l.amount ELSE -l.amount END
                        ELSE 0.0
                    END
                ), 0.0
            ) AS current_balance,
            a.billing_cycle_day AS billing_cycle_day,
            a.payment_due_day AS payment_due_day
        FROM accounts a
        LEFT JOIN ledger_entries l ON a.id = l.account_id
        LEFT JOIN journal_entries j ON l.journal_id = j.id AND j.is_voided = 0 AND j.reversal_of_id IS NULL
        WHERE a.is_active = 1 AND a.sub_type = 'CREDIT_CARD' AND a.include_in_net_worth = 1
        GROUP BY a.id, a.name, a.credit_limit, a.billing_cycle_day, a.payment_due_day
        ORDER BY a.name ASC
    """
    )
    fun observeNetWorthCreditCardUtilization(): Flow<List<CreditCardUtilizationTuple>>

    @Query(
        """
        SELECT COALESCE(
            SUM(
                CASE 
                    WHEN a.type = 'INCOME' THEN 
                        CASE WHEN l.entry_type = 'CREDIT' THEN l.amount ELSE -l.amount END
                    ELSE 
                        CASE WHEN l.entry_type = 'DEBIT' THEN l.amount ELSE -l.amount END
                END
            ), 0.0
        ) 
        FROM ledger_entries l
        JOIN journal_entries j ON l.journal_id = j.id AND j.is_voided = 0 AND j.reversal_of_id IS NULL
        JOIN accounts a ON l.account_id = a.id
        WHERE (l.account_id = :categoryId OR l.account_id IN (SELECT id FROM accounts WHERE parent_id = :categoryId))
          AND j.timestamp BETWEEN :startTime AND :endTime
    """
    )
    fun observeCategorySpendingForPeriod(
        categoryId: Long,
        startTime: Long,
        endTime: Long
    ): Flow<Double>

    @Query(
        """
        SELECT COALESCE(
            SUM(
                CASE WHEN l.entry_type = 'DEBIT' THEN l.amount ELSE -l.amount END
            ), 0.0
        ) 
        FROM ledger_entries l
        JOIN journal_entries j ON l.journal_id = j.id AND j.is_voided = 0 AND j.reversal_of_id IS NULL
        JOIN accounts a ON l.account_id = a.id
        WHERE a.type = 'EXPENSE'
          AND j.timestamp BETWEEN :startTime AND :endTime
    """
    )
    fun observeTotalExpenseForPeriod(startTime: Long, endTime: Long): Flow<Double>

    /**
     * Native C++ SQLite aggregation for period-scoped subcategory balances.
     * Computes individual subcategory spent amounts without loading transaction graphs.
     */
    @Query(
        """
        SELECT 
            a.id AS account_id,
            a.name AS account_name,
            COALESCE(
                SUM(
                    CASE 
                        WHEN j.id IS NOT NULL THEN 
                            CASE 
                                WHEN a.type = 'INCOME' THEN 
                                    CASE WHEN l.entry_type = 'CREDIT' THEN l.amount ELSE -l.amount END
                                ELSE 
                                    CASE WHEN l.entry_type = 'DEBIT' THEN l.amount ELSE -l.amount END
                            END
                        ELSE 0.0 
                    END
                ), 0.0
            ) AS period_spent
        FROM accounts a
        LEFT JOIN ledger_entries l ON a.id = l.account_id
        LEFT JOIN journal_entries j ON l.journal_id = j.id 
            AND j.is_voided = 0 
            AND j.reversal_of_id IS NULL
            AND j.timestamp BETWEEN :startTime AND :endTime
        WHERE a.parent_id = :parentId
        GROUP BY a.id, a.name
        HAVING MAX(a.is_active) = 1 OR ABS(period_spent) > 0.0001
        ORDER BY period_spent DESC, a.name ASC
    """
    )
    fun observeSubcategorySpendingForPeriod(
        parentId: Long,
        startTime: Long,
        endTime: Long
    ): Flow<List<com.fidluc.moneymanager.data.database.model.SubcategorySpendingTuple>>

    @Query("UPDATE accounts SET is_active = 0, updated_at = :now WHERE id = :accountId OR parent_id = :accountId")
    suspend fun archiveAccountWithChildren(accountId: Long, now: Long = System.currentTimeMillis())

    @Query("UPDATE accounts SET is_active = 1, updated_at = :now WHERE id = :accountId OR parent_id = :accountId")
    suspend fun restoreAccountWithChildren(accountId: Long, now: Long = System.currentTimeMillis())

    @Query("UPDATE accounts SET is_active = 1, updated_at = :now WHERE id = :accountId AND is_active = 0")
    suspend fun restoreSingleAccountIfArchived(
        accountId: Long,
        now: Long = System.currentTimeMillis()
    )

    @Transaction
    suspend fun restoreAccountHierarchy(
        accountId: Long,
        parentId: Long?,
        now: Long = System.currentTimeMillis()
    ) {
        if (parentId != null) {
            restoreSingleAccountIfArchived(parentId, now)
            restoreSingleAccountIfArchived(accountId, now)
        } else {
            restoreAccountWithChildren(accountId, now)
        }
    }

    @Query("UPDATE accounts SET default_envelope_id = NULL, updated_at = :updatedAt")
    suspend fun clearDefaultEnvelopes(updatedAt: Long = System.currentTimeMillis())

    @Query("DELETE FROM accounts")
    suspend fun deleteAllAccounts()
}

