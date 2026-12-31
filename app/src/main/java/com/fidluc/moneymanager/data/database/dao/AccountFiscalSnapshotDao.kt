package com.fidluc.moneymanager.data.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.fidluc.moneymanager.data.database.entity.AccountFiscalSnapshotEntity
import kotlinx.coroutines.flow.Flow

/**
 * Data Access Object for Fiscal Year Closing Balance Snapshots.
 * Enables $O(1)$ pre-computed closed fiscal year lookups and $O(1)$ multi-year comparative queries.
 */
@Dao
interface AccountFiscalSnapshotDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSnapshot(snapshot: AccountFiscalSnapshotEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSnapshots(snapshots: List<AccountFiscalSnapshotEntity>): List<Long>

    @Query("SELECT * FROM account_fiscal_snapshots WHERE account_id = :accountId AND fiscal_year = :fiscalYear LIMIT 1")
    suspend fun getSnapshot(accountId: Long, fiscalYear: String): AccountFiscalSnapshotEntity?

    @Query("SELECT * FROM account_fiscal_snapshots WHERE account_id = :accountId ORDER BY fy_end_timestamp DESC")
    fun observeSnapshotsForAccount(accountId: Long): Flow<List<AccountFiscalSnapshotEntity>>

    @Query("SELECT * FROM account_fiscal_snapshots WHERE is_closed = 1 ORDER BY fy_end_timestamp DESC")
    suspend fun getAllClosedSnapshots(): List<AccountFiscalSnapshotEntity>

    @Query("SELECT * FROM account_fiscal_snapshots WHERE account_id = :accountId AND is_closed = 1 ORDER BY fy_end_timestamp DESC LIMIT 1")
    suspend fun getLatestClosedSnapshot(accountId: Long): AccountFiscalSnapshotEntity?

    @Query(
        """
        SELECT s.* FROM account_fiscal_snapshots s
        INNER JOIN (
            SELECT account_id, MAX(fy_end_timestamp) AS max_end
            FROM account_fiscal_snapshots
            WHERE is_closed = 1 AND fy_end_timestamp < :beforeTimestamp
            GROUP BY account_id
        ) latest
          ON s.account_id = latest.account_id
         AND s.fy_end_timestamp = latest.max_end
        WHERE s.is_closed = 1
        """
    )
    suspend fun getLatestClosedSnapshotsBefore(beforeTimestamp: Long): List<AccountFiscalSnapshotEntity>

    @Query("SELECT * FROM account_fiscal_snapshots WHERE account_id = :accountId AND is_closed = 1 ORDER BY fy_end_timestamp DESC LIMIT 1")
    fun observeLatestClosedSnapshot(accountId: Long): Flow<AccountFiscalSnapshotEntity?>

    @Query("SELECT * FROM account_fiscal_snapshots WHERE fiscal_year = :fiscalYear ORDER BY account_id ASC")
    fun observeSnapshotsForFiscalYear(fiscalYear: String): Flow<List<AccountFiscalSnapshotEntity>>

    @Query("SELECT COUNT(*) FROM account_fiscal_snapshots WHERE fiscal_year = :fiscalYear AND is_closed = 1")
    suspend fun getClosedSnapshotCountForFiscalYear(fiscalYear: String): Int

    @Query("SELECT COUNT(*) FROM account_fiscal_snapshots WHERE fiscal_year = :fiscalYear AND is_pruned = 1")
    suspend fun getPrunedSnapshotCountForFiscalYear(fiscalYear: String): Int

    @Query("DELETE FROM account_fiscal_snapshots WHERE account_id = :accountId")
    suspend fun deleteSnapshotsByAccount(accountId: Long)

    @Query("DELETE FROM account_fiscal_snapshots")
    suspend fun clearAllSnapshots()
}
