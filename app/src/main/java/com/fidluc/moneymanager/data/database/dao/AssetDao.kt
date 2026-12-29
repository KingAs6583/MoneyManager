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
import com.fidluc.moneymanager.data.database.model.SinkingFundBasketSummaryTuple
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

    @Query("SELECT * FROM asset_holdings WHERE account_id = :accountId LIMIT 1")
    suspend fun getAssetByAccountId(accountId: Long): AssetHoldingEntity?

    @Query("SELECT * FROM asset_holdings WHERE account_id = :accountId LIMIT 1")
    fun observeAssetByAccountId(accountId: Long): Flow<AssetHoldingEntity?>

    @Query(
        """
        SELECT ah.* FROM asset_holdings ah
        LEFT JOIN accounts a ON a.id = ah.account_id
        WHERE ah.status = 'ACTIVE' AND (ah.account_id IS NULL OR a.is_active = 1)
        ORDER BY ah.purchase_date DESC
        """
    )
    fun observeActiveUnarchivedAssets(): Flow<List<AssetHoldingEntity>>

    @Query("SELECT * FROM asset_holdings WHERE status = :status ORDER BY purchase_date DESC")
    fun observeAssetsByStatus(status: AssetStatus = AssetStatus.ACTIVE): Flow<List<AssetHoldingEntity>>

    @Query("SELECT * FROM asset_holdings WHERE status != 'ACTIVE' ORDER BY purchase_date DESC")
    fun observeDisposedAssets(): Flow<List<AssetHoldingEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSchedules(schedules: List<DepreciationScheduleEntity>): List<Long>

    @Transaction
    @Query("SELECT * FROM asset_holdings WHERE id = :assetId LIMIT 1")
    fun observeAssetWithSchedules(assetId: Long): Flow<AssetWithSchedules?>

    @Query("SELECT * FROM asset_holdings WHERE reserve_envelope_id = :envelopeId AND status = 'ACTIVE' LIMIT 1")
    fun observeAssetByReserveEnvelopeId(envelopeId: Long): Flow<AssetHoldingEntity?>

    @Transaction
    @Query("SELECT * FROM asset_holdings WHERE reserve_envelope_id = :envelopeId AND status = 'ACTIVE' LIMIT 1")
    fun observeAssetWithSchedulesByReserveEnvelopeId(envelopeId: Long): Flow<AssetWithSchedules?>

    /**
     * Query pending depreciation schedule periods due on or before a given timestamp
     * that haven't been posted to the double-entry journal yet.
     */
    @Query(
        """
        SELECT ds.* FROM depreciation_schedules ds
        INNER JOIN asset_holdings a ON a.id = ds.asset_id
        WHERE ds.is_executed = 0
          AND ds.period_timestamp <= :upToTimestamp
          AND a.status = 'ACTIVE'
        ORDER BY ds.period_timestamp ASC
    """
    )
    fun observePendingSchedules(upToTimestamp: Long): Flow<List<DepreciationScheduleEntity>>

    @Query("SELECT * FROM depreciation_schedules WHERE id = :scheduleId LIMIT 1")
    suspend fun getScheduleById(scheduleId: Long): DepreciationScheduleEntity?

    @Query(
        """
        UPDATE depreciation_schedules 
        SET is_executed = 1, executed_journal_id = :journalId 
        WHERE id = :scheduleId
    """
    )
    suspend fun markScheduleExecuted(scheduleId: Long, journalId: Long)

    @Query("UPDATE depreciation_schedules SET period_timestamp = period_timestamp - :shiftMs WHERE is_executed = 0")
    suspend fun shiftPendingDepreciationDatesBack(shiftMs: Long): Int

    @Query("SELECT COALESCE(SUM(depreciation_amount), 0.0) FROM depreciation_schedules WHERE asset_id = :assetId AND is_executed = 1")
    suspend fun getAccumulatedDepreciation(assetId: Long): Double

    @Query("SELECT COUNT(*) FROM depreciation_schedules WHERE asset_id = :assetId AND is_executed = 1")
    suspend fun getExecutedScheduleCount(assetId: Long): Int

    @Query("DELETE FROM depreciation_schedules WHERE asset_id = :assetId AND is_executed = 0")
    suspend fun deletePendingSchedulesByAssetId(assetId: Long)

    /**
     * Native calculation of current net book value (Purchase Cost - Accumulated Depreciation)
     * for all active capitalized assets directly in SQLite.
     */
    @Query(
        """
        WITH dep_totals AS (
            SELECT
                asset_id,
                SUM(depreciation_amount) AS accumulated_depreciation
            FROM depreciation_schedules
            WHERE is_executed = 1
            GROUP BY asset_id
        ),
        maintenance_totals AS (
            SELECT
                je.linked_asset_id AS asset_id,
                SUM(le.amount) AS lifetime_maintenance_cost
            FROM journal_entries je
            INNER JOIN ledger_entries le ON le.journal_id = je.id
            INNER JOIN accounts acc ON acc.id = le.account_id
            WHERE je.linked_asset_id IS NOT NULL
              AND je.is_voided = 0
              AND je.reversal_of_id IS NULL
              AND je.source_type != 'DEPRECIATION'
              AND je.description NOT LIKE 'Acquisition & Capitalization:%'
              AND je.description NOT LIKE 'Disposal (%'
              AND acc.type = 'EXPENSE'
              AND acc.name NOT IN (
                  'Frictional & Acquisition Expenses',
                  'Loss on Asset Disposal',
                  'Asset Disposal & Selling Fees'
              )
              AND le.entry_type = 'DEBIT'
            GROUP BY je.linked_asset_id
        )
        SELECT 
            a.id AS asset_id,
            a.asset_name AS name,
            a.category AS category,
            a.quantity AS quantity,
            a.unit AS unit,
            a.purity AS purity,
            a.purchase_cost AS purchase_cost,
            a.unit_price AS unit_price,
            a.current_market_rate AS current_market_rate,
            a.include_in_net_worth AS include_in_net_worth,
            COALESCE(dt.accumulated_depreciation, 0.0) AS accumulated_depreciation,
            (a.purchase_cost - COALESCE(dt.accumulated_depreciation, 0.0)) AS net_book_value,
            COALESCE(mt.lifetime_maintenance_cost, 0.0) AS lifetime_maintenance_cost
        FROM asset_holdings a
        LEFT JOIN accounts acc_main ON acc_main.id = a.account_id
        LEFT JOIN dep_totals dt ON a.id = dt.asset_id
        LEFT JOIN maintenance_totals mt ON a.id = mt.asset_id
        WHERE a.status = 'ACTIVE'
          AND (a.account_id IS NULL OR acc_main.is_active = 1)
        ORDER BY a.purchase_date DESC
    """
    )
    fun observeAssetBookValues(): Flow<List<AssetBookValueTuple>>

    /**
     * Lightweight single-asset book value query for detail screens so they avoid observing
     * the entire capital-assets list and hierarchical account tree.
     */
    @Query(
        """
        WITH dep_totals AS (
            SELECT
                asset_id,
                SUM(depreciation_amount) AS accumulated_depreciation
            FROM depreciation_schedules
            WHERE is_executed = 1 AND asset_id = :assetId
            GROUP BY asset_id
        ),
        maintenance_totals AS (
            SELECT
                je.linked_asset_id AS asset_id,
                SUM(le.amount) AS lifetime_maintenance_cost
            FROM journal_entries je
            INNER JOIN ledger_entries le ON le.journal_id = je.id
            INNER JOIN accounts acc ON acc.id = le.account_id
            WHERE je.linked_asset_id = :assetId
              AND je.is_voided = 0
              AND je.reversal_of_id IS NULL
              AND je.source_type != 'DEPRECIATION'
              AND je.description NOT LIKE 'Acquisition & Capitalization:%'
              AND je.description NOT LIKE 'Disposal (%'
              AND acc.type = 'EXPENSE'
              AND acc.name NOT IN (
                  'Frictional & Acquisition Expenses',
                  'Loss on Asset Disposal',
                  'Asset Disposal & Selling Fees'
              )
              AND le.entry_type = 'DEBIT'
            GROUP BY je.linked_asset_id
        )
        SELECT 
            a.id AS asset_id,
            a.asset_name AS name,
            a.category AS category,
            a.quantity AS quantity,
            a.unit AS unit,
            a.purity AS purity,
            a.purchase_cost AS purchase_cost,
            a.unit_price AS unit_price,
            a.current_market_rate AS current_market_rate,
            a.include_in_net_worth AS include_in_net_worth,
            COALESCE(dt.accumulated_depreciation, 0.0) AS accumulated_depreciation,
            (a.purchase_cost - COALESCE(dt.accumulated_depreciation, 0.0)) AS net_book_value,
            COALESCE(mt.lifetime_maintenance_cost, 0.0) AS lifetime_maintenance_cost
        FROM asset_holdings a
        LEFT JOIN accounts acc_main ON acc_main.id = a.account_id
        LEFT JOIN dep_totals dt ON a.id = dt.asset_id
        LEFT JOIN maintenance_totals mt ON a.id = mt.asset_id
        WHERE a.id = :assetId
          AND a.status = 'ACTIVE'
          AND (a.account_id IS NULL OR acc_main.is_active = 1)
        LIMIT 1
    """
    )
    fun observeAssetBookValueById(assetId: Long): Flow<AssetBookValueTuple?>

    /**
     * Query lifetime maintenance & repair cost for a specific asset directly from SQLite.
     * Computes Total Cost of Ownership (TCO) maintenance component.
     */
    @Query(
        """
        SELECT COALESCE(SUM(le.amount), 0.0)
        FROM journal_entries je
        INNER JOIN ledger_entries le ON le.journal_id = je.id
        INNER JOIN accounts a ON le.account_id = a.id
        WHERE je.linked_asset_id = :assetId 
          AND a.type = 'EXPENSE' 
          AND je.is_voided = 0
          AND je.reversal_of_id IS NULL
          AND je.source_type != 'DEPRECIATION'
          AND je.description NOT LIKE 'Acquisition & Capitalization:%'
          AND je.description NOT LIKE 'Disposal (%'
          AND a.name NOT IN (
              'Frictional & Acquisition Expenses',
              'Loss on Asset Disposal',
              'Asset Disposal & Selling Fees'
          )
          AND le.entry_type = 'DEBIT'
    """
    )
    fun observeAssetLifetimeMaintenanceCost(assetId: Long): Flow<Double>

    /**
     * Observe the earmarked Sinking Fund investment basket summary for a given physical asset.
     */
    @Query(
        """
        SELECT 
            COALESCE(SUM(quantity * current_price), 0.0) AS total_current_value,
            COALESCE(SUM(quantity * average_buy_price), 0.0) AS total_invested_amount,
            COALESCE(SUM(unrealized_pnl), 0.0) AS total_unrealized_pnl,
            COUNT(*) AS holding_count
        FROM investment_positions
        WHERE sinking_fund_asset_id = :assetId AND quantity > 0
    """
    )
    fun observeSinkingFundBasket(assetId: Long): Flow<SinkingFundBasketSummaryTuple>

    @Query("SELECT * FROM asset_holdings ORDER BY id ASC")
    suspend fun getAllAssets(): List<AssetHoldingEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAssets(assets: List<AssetHoldingEntity>): List<Long>

    @Query("SELECT * FROM depreciation_schedules ORDER BY period_timestamp ASC")
    suspend fun getAllDepreciationSchedules(): List<DepreciationScheduleEntity>

    @Query("DELETE FROM depreciation_schedules")
    suspend fun deleteAllDepreciationSchedules()

    @Query("DELETE FROM asset_holdings")
    suspend fun deleteAllAssets()
}

