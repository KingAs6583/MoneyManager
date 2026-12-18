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

    @Query("SELECT * FROM account_fiscal_snapshots WHERE account_id = :accountId AND is_closed = 1 ORDER BY fy_end_timestamp DESC LIMIT 1")
    suspend fun getLatestClosedSnapshot(accountId: Long): AccountFiscalSnapshotEntity?

    @Query("SELECT * FROM account_fiscal_snapshots WHERE account_id = :accountId AND is_closed = 1 ORDER BY fy_end_timestamp DESC LIMIT 1")
    fun observeLatestClosedSnapshot(accountId: Long): Flow<AccountFiscalSnapshotEntity?>

    @Query("SELECT * FROM account_fiscal_snapshots WHERE fiscal_year = :fiscalYear ORDER BY account_id ASC")
    fun observeSnapshotsForFiscalYear(fiscalYear: String): Flow<List<AccountFiscalSnapshotEntity>>

    @Query("DELETE FROM account_fiscal_snapshots WHERE account_id = :accountId")
    suspend fun deleteSnapshotsByAccount(accountId: Long)

    @Query("DELETE FROM account_fiscal_snapshots")
    suspend fun clearAllSnapshots()
}
