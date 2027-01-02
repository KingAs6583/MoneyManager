package com.fidluc.moneymanager.data.database.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.fidluc.moneymanager.data.database.entity.CorporateActionEntity
import com.fidluc.moneymanager.data.database.entity.InvestmentPositionEntity
import com.fidluc.moneymanager.data.database.model.IntentTag
import com.fidluc.moneymanager.data.database.model.LongTermSummaryTuple
import kotlinx.coroutines.flow.Flow

/**
 * Data Access Object for investment positions, dual intent separation (LONG_TERM vs TRADING),
 * and corporate actions (splits, dividends, bonuses).
 */
@Dao
interface InvestmentDao {

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertPosition(position: InvestmentPositionEntity): Long

    @Update
    suspend fun updatePosition(position: InvestmentPositionEntity)

    @Update
    suspend fun updatePositions(positions: List<InvestmentPositionEntity>)

    @Delete
    suspend fun deletePosition(position: InvestmentPositionEntity)

    @Query("SELECT * FROM investment_positions WHERE id = :id LIMIT 1")
    suspend fun getPositionById(id: Long): InvestmentPositionEntity?

    @Query("SELECT * FROM investment_positions ORDER BY symbol ASC")
    fun observeAllPositions(): Flow<List<InvestmentPositionEntity>>

    @Query("SELECT * FROM investment_positions WHERE intent_tag = :intentTag ORDER BY symbol ASC")
    fun observePositionsByIntent(intentTag: IntentTag): Flow<List<InvestmentPositionEntity>>

    @Query("SELECT * FROM investment_positions WHERE account_id = :accountId ORDER BY symbol ASC")
    fun observePositionsByAccount(accountId: Long): Flow<List<InvestmentPositionEntity>>

    @Query("SELECT * FROM investment_positions WHERE symbol = :symbol")
    suspend fun getPositionsBySymbol(symbol: String): List<InvestmentPositionEntity>

    @Query("SELECT * FROM investment_positions WHERE symbol = :symbol AND account_id = :accountId AND intent_tag = :intentTag LIMIT 1")
    suspend fun getPositionBySymbolAndAccount(
        symbol: String,
        accountId: Long,
        intentTag: IntentTag
    ): InvestmentPositionEntity?

    @Query(
        """
        SELECT COUNT(*) FROM investment_positions
        WHERE account_id = :accountId
          AND intent_tag = :intentTag
          AND UPPER(TRIM(symbol)) = UPPER(TRIM(:symbol))
          AND UPPER(TRIM(asset_type)) = UPPER(TRIM(:assetType))
        """
    )
    suspend fun countPositionsByAccountIntentSymbolAndType(
        accountId: Long,
        intentTag: IntentTag,
        symbol: String,
        assetType: String
    ): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertCorporateAction(action: CorporateActionEntity): Long

    @Query(
        """
        SELECT * FROM corporate_actions 
        WHERE position_id = :positionId 
        ORDER BY timestamp DESC
    """
    )
    fun observeCorporateActions(positionId: Long): Flow<List<CorporateActionEntity>>

    @Transaction
    @Query(
        """
        SELECT ca.* FROM corporate_actions ca
        INNER JOIN investment_positions ip ON ca.position_id = ip.id
        WHERE UPPER(TRIM(ip.symbol)) = UPPER(TRIM(:symbol))
        ORDER BY ca.timestamp DESC
    """
    )
    fun observeCorporateActionsBySymbol(symbol: String): Flow<List<CorporateActionEntity>>

    @Transaction
    @Query(
        """
        SELECT ca.* FROM corporate_actions ca
        INNER JOIN investment_positions ip ON ca.position_id = ip.id
        WHERE UPPER(TRIM(ip.symbol)) = UPPER(TRIM(:symbol))
          AND UPPER(TRIM(ip.asset_type)) = UPPER(TRIM(:assetType))
        ORDER BY ca.timestamp DESC
    """
    )
    fun observeCorporateActionsBySymbolAndAssetType(
        symbol: String,
        assetType: String
    ): Flow<List<CorporateActionEntity>>

    /**
     * Surviving dividend income legs whose corporate_actions row was removed (e.g. full-exit CASCADE).
     * Excludes journals still covered by a surviving corporate_actions row to prevent double-counting.
     * Scoped on Room v1 by requiring the symbol to resolve to a single distinct asset_type across
     * investment_positions and investment_trades (and matching [assetType] when provided), preventing
     * cross-assetType leakage when ledger_entries has no asset_type column.
     */
    @Query(
        """
        WITH known AS (
            SELECT UPPER(TRIM(ip.asset_type)) AS asset_type
            FROM investment_positions ip
            WHERE UPPER(TRIM(ip.symbol)) = UPPER(TRIM(:symbol))
            UNION
            SELECT UPPER(TRIM(it.asset_type)) AS asset_type
            FROM investment_trades it
            WHERE UPPER(TRIM(it.symbol)) = UPPER(TRIM(:symbol))
        )
        SELECT COALESCE(SUM(l.amount), 0.0)
        FROM ledger_entries l
        INNER JOIN journal_entries j ON j.id = l.journal_id
        INNER JOIN accounts a ON a.id = l.account_id
        WHERE j.is_voided = 0
          AND j.reversal_of_id IS NULL
          AND a.type = 'INCOME'
          AND l.entry_type = 'CREDIT'
          AND UPPER(TRIM(l.notes)) = UPPER('Gross Dividend from ' || TRIM(:symbol))
          AND NOT EXISTS (
              SELECT 1 FROM corporate_actions ca
              WHERE ca.journal_id = j.id
          )
          AND (SELECT COUNT(DISTINCT known.asset_type) FROM known) = 1
          AND (
              :assetType IS NULL
              OR TRIM(:assetType) = ''
              OR EXISTS (
                  SELECT 1 FROM known
                  WHERE known.asset_type = UPPER(TRIM(:assetType))
              )
          )
    """
    )
    fun observeOrphanedDividendTotalBySymbol(
        symbol: String,
        assetType: String? = null
    ): Flow<Double>

    /**
     * Native portfolio valuation directly in SQLite: sum(quantity * current_price)
     * for active accounts and LONG_TERM positions.
     */
    @Query(
        """
        SELECT COALESCE(SUM(ip.quantity * ip.current_price), 0.0) FROM investment_positions ip
        INNER JOIN accounts a ON a.id = ip.account_id
        WHERE a.is_active = 1 AND ip.intent_tag = 'LONG_TERM'
    """
    )
    fun observeTotalPortfolioValue(): Flow<Double>

    @Query(
        """
        SELECT COALESCE(SUM(ip.quantity * ip.current_price), 0.0) FROM investment_positions ip
        INNER JOIN accounts a ON a.id = ip.account_id
        WHERE a.is_active = 1 AND ip.account_id = :accountId AND ip.intent_tag = 'LONG_TERM'
    """
    )
    fun observeTotalPortfolioValueByAccount(accountId: Long): Flow<Double>

    /**
     * Total cost basis / invested capital: sum(quantity * average_buy_price)
     * for active accounts and LONG_TERM positions.
     */
    @Query(
        """
        SELECT COALESCE(SUM(ip.quantity * ip.average_buy_price), 0.0) FROM investment_positions ip
        INNER JOIN accounts a ON a.id = ip.account_id
        WHERE a.is_active = 1 AND ip.intent_tag = 'LONG_TERM'
    """
    )
    fun observeTotalInvestedAmount(): Flow<Double>

    @Query(
        """
        SELECT COALESCE(SUM(ip.quantity * ip.average_buy_price), 0.0) FROM investment_positions ip
        INNER JOIN accounts a ON a.id = ip.account_id
        WHERE a.is_active = 1 AND ip.account_id = :accountId AND ip.intent_tag = 'LONG_TERM'
    """
    )
    fun observeTotalInvestedAmountByAccount(accountId: Long): Flow<Double>

    /**
     * Native unrealized profit and loss: sum((current_price - average_buy_price) * quantity)
     * for active accounts and LONG_TERM positions.
     */
    @Query(
        """
        SELECT COALESCE(SUM((ip.current_price - ip.average_buy_price) * ip.quantity), 0.0) FROM investment_positions ip
        INNER JOIN accounts a ON a.id = ip.account_id
        WHERE a.is_active = 1 AND ip.intent_tag = 'LONG_TERM'
    """
    )
    fun observeTotalUnrealizedPnl(): Flow<Double>

    @Query(
        """
        SELECT COALESCE(SUM((ip.current_price - ip.average_buy_price) * ip.quantity), 0.0) FROM investment_positions ip
        INNER JOIN accounts a ON a.id = ip.account_id
        WHERE a.is_active = 1 AND ip.account_id = :accountId AND ip.intent_tag = 'LONG_TERM'
    """
    )
    fun observeTotalUnrealizedPnlByAccount(accountId: Long): Flow<Double>

    /**
     * Long-term holdings portfolio valuation, cost basis, and earliest purchase date for CAGR calculation.
     */
    @Query(
        """
        SELECT 
            COALESCE(SUM(ip.quantity * ip.average_buy_price), 0.0) AS totalCostBasis,
            COALESCE(SUM(ip.quantity * ip.current_price), 0.0) AS totalCurrentValue,
            MIN(ip.start_date) AS earliestBuyDate,
            COUNT(*) AS holdingCount
        FROM investment_positions ip
        INNER JOIN accounts a ON a.id = ip.account_id
        WHERE a.is_active = 1
          AND ip.intent_tag = 'LONG_TERM'
          AND ip.quantity > 0
    """
    )
    fun observeLongTermHoldingsSummary(): Flow<LongTermSummaryTuple>

    @Query("SELECT * FROM investment_positions WHERE account_id = :accountId AND intent_tag = :intentTag ORDER BY symbol ASC")
    fun observePositionsByAccountAndIntent(
        accountId: Long,
        intentTag: IntentTag
    ): Flow<List<InvestmentPositionEntity>>

    @Query("SELECT * FROM investment_positions WHERE asset_type = :assetType AND intent_tag = :intentTag ORDER BY symbol ASC")
    fun observePositionsByAssetType(
        assetType: String,
        intentTag: IntentTag
    ): Flow<List<InvestmentPositionEntity>>

    @Query("SELECT * FROM investment_positions WHERE account_id = :accountId AND asset_type = :assetType AND intent_tag = :intentTag ORDER BY symbol ASC")
    fun observePositionsByAccountAndAssetType(
        accountId: Long,
        assetType: String,
        intentTag: IntentTag
    ): Flow<List<InvestmentPositionEntity>>

    @Query(
        """
        SELECT ip.* FROM investment_positions ip
        INNER JOIN accounts a ON ip.account_id = a.id
        WHERE a.is_active = 1
          AND ip.asset_type IN (:assetTypes)
          AND ip.intent_tag = :intentTag
        ORDER BY ip.symbol ASC
        """
    )
    fun observePositionsByAssetTypes(
        assetTypes: List<String>,
        intentTag: IntentTag
    ): Flow<List<InvestmentPositionEntity>>

    @Query(
        """
        SELECT ip.* FROM investment_positions ip
        INNER JOIN accounts a ON ip.account_id = a.id
        WHERE a.is_active = 1
          AND ip.account_id = :accountId
          AND ip.asset_type IN (:assetTypes)
          AND ip.intent_tag = :intentTag
        ORDER BY ip.symbol ASC
        """
    )
    fun observePositionsByAccountAndAssetTypes(
        accountId: Long,
        assetTypes: List<String>,
        intentTag: IntentTag
    ): Flow<List<InvestmentPositionEntity>>

    @Query(
        """
        SELECT COUNT(*) FROM (
            SELECT 1 FROM investment_positions ip
            INNER JOIN accounts a ON ip.account_id = a.id
            WHERE a.is_active = 1
              AND ip.account_id = :accountId
              AND ip.asset_type IN (:assetTypes)
              AND ip.intent_tag = :intentTag
            GROUP BY UPPER(TRIM(ip.symbol)), UPPER(TRIM(ip.asset_type))
        )
        """
    )
    fun observeAggregatedHoldingCountByAccount(
        accountId: Long,
        assetTypes: List<String>,
        intentTag: IntentTag
    ): Flow<Int>

    @Query("SELECT * FROM investment_positions ORDER BY symbol ASC")
    suspend fun getAllPositions(): List<InvestmentPositionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPositions(positions: List<InvestmentPositionEntity>): List<Long>

    @Query("SELECT * FROM corporate_actions ORDER BY timestamp DESC")
    suspend fun getAllCorporateActions(): List<CorporateActionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCorporateActions(actions: List<CorporateActionEntity>): List<Long>

    @Query("DELETE FROM investment_positions")
    suspend fun deleteAllPositions()

    @Query("DELETE FROM corporate_actions")
    suspend fun deleteAllCorporateActions()

    @Transaction
    suspend fun applyPositionUpdatesAndActions(
        positions: List<InvestmentPositionEntity>,
        actions: List<CorporateActionEntity>
    ): Long {
        for (pos in positions) {
            updatePosition(pos)
        }
        var lastId = 0L
        for (action in actions) {
            lastId = insertCorporateAction(action)
        }
        return lastId
    }
}
