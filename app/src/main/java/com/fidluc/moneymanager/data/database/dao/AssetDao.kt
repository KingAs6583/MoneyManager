package com.fidluc.moneymanager.data.database.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.fidluc.moneymanager.data.database.entity.AssetHoldingEntity
import com.fidluc.moneymanager.data.database.entity.DepreciationScheduleEntity
import com.fidluc.moneymanager.data.database.model.AssetBookValueTuple
import com.fidluc.moneymanager.data.database.model.AssetStatus
import com.fidluc.moneymanager.data.database.model.AssetWithSchedules
import kotlinx.coroutines.flow.Flow

/**
 * Data Access Object for capitalized physical assets, amortization schedules,
 * and net book value aggregations.
 */
@Dao
interface AssetDao {

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAsset(asset: AssetHoldingEntity): Long

    @Update
    suspend fun updateAsset(asset: AssetHoldingEntity)

    @Delete
    suspend fun deleteAsset(asset: AssetHoldingEntity)

    @Query("SELECT * FROM asset_holdings WHERE id = :id LIMIT 1")
    suspend fun getAssetById(id: Long): AssetHoldingEntity?

    @Query("SELECT * FROM asset_holdings WHERE status = :status ORDER BY purchase_date DESC")
    fun observeAssetsByStatus(status: AssetStatus = AssetStatus.ACTIVE): Flow<List<AssetHoldingEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSchedules(schedules: List<DepreciationScheduleEntity>): List<Long>

    @Update
    suspend fun updateSchedule(schedule: DepreciationScheduleEntity)

    @Transaction
    @Query("SELECT * FROM asset_holdings WHERE id = :assetId LIMIT 1")
    fun observeAssetWithSchedules(assetId: Long): Flow<AssetWithSchedules?>

    /**
     * Query pending depreciation schedule periods due on or before a given timestamp
     * that haven't been posted to the double-entry journal yet.
     */
    @Query("""
        SELECT * FROM depreciation_schedules 
        WHERE is_executed = 0 AND period_timestamp <= :upToTimestamp 
        ORDER BY period_timestamp ASC
    """)
    fun observePendingSchedules(upToTimestamp: Long): Flow<List<DepreciationScheduleEntity>>

    @Query("""
        UPDATE depreciation_schedules 
        SET is_executed = 1, executed_journal_id = :journalId 
        WHERE id = :scheduleId
    """)
    suspend fun markScheduleExecuted(scheduleId: Long, journalId: Long)

    @Query("SELECT COALESCE(SUM(depreciation_amount), 0.0) FROM depreciation_schedules WHERE asset_id = :assetId AND is_executed = 1")
    suspend fun getAccumulatedDepreciation(assetId: Long): Double

    /**
     * Native calculation of current net book value (Purchase Cost - Accumulated Depreciation)
     * for all active capitalized assets directly in SQLite.
     */
    @Query("""
        SELECT 
            a.id AS asset_id,
            a.asset_name AS name,
            a.category AS category,
            a.quantity AS quantity,
            a.unit AS unit,
            a.purity AS purity,
            a.purchase_cost AS purchase_cost,
            a.include_in_net_worth AS include_in_net_worth,
            COALESCE(SUM(CASE WHEN ds.is_executed = 1 THEN ds.depreciation_amount ELSE 0.0 END), 0.0) AS accumulated_depreciation,
            (a.purchase_cost - COALESCE(SUM(CASE WHEN ds.is_executed = 1 THEN ds.depreciation_amount ELSE 0.0 END), 0.0)) AS net_book_value,
            (
                SELECT COALESCE(SUM(le.amount), 0.0)
                FROM ledger_entries le
                JOIN journal_entries je ON le.journal_id = je.id
                JOIN accounts acc ON le.account_id = acc.id
                WHERE je.linked_asset_id = a.id 
                  AND acc.type = 'EXPENSE' 
                  AND je.is_voided = 0
                  AND le.entry_type = 'DEBIT'
            ) AS lifetime_maintenance_cost
        FROM asset_holdings a
        LEFT JOIN depreciation_schedules ds ON a.id = ds.asset_id
        WHERE a.status = 'ACTIVE'
        GROUP BY a.id
        ORDER BY a.purchase_date DESC
    """)
    fun observeAssetBookValues(): Flow<List<AssetBookValueTuple>>

    /**
     * Query lifetime maintenance & repair cost for a specific asset directly from SQLite.
     * Computes Total Cost of Ownership (TCO) maintenance component.
     */
    @Query("""
        SELECT COALESCE(SUM(le.amount), 0.0)
        FROM ledger_entries le
        JOIN journal_entries je ON le.journal_id = je.id
        JOIN accounts a ON le.account_id = a.id
        WHERE je.linked_asset_id = :assetId 
          AND a.type = 'EXPENSE' 
          AND je.is_voided = 0
          AND le.entry_type = 'DEBIT'
    """)
    fun observeAssetLifetimeMaintenanceCost(assetId: Long): Flow<Double>
}

