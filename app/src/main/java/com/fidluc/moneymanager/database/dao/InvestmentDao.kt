package com.fidluc.moneymanager.database.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.fidluc.moneymanager.database.entity.CorporateActionEntity
import com.fidluc.moneymanager.database.entity.InvestmentPositionEntity
import com.fidluc.moneymanager.database.model.IntentTag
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

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertCorporateAction(action: CorporateActionEntity): Long

    @Query("""
        SELECT * FROM corporate_actions 
        WHERE position_id = :positionId 
        ORDER BY timestamp DESC
    """)
    fun observeCorporateActions(positionId: Long): Flow<List<CorporateActionEntity>>

    /**
     * Native portfolio valuation directly in SQLite: sum(quantity * current_price).
     */
    @Query("SELECT COALESCE(SUM(quantity * current_price), 0.0) FROM investment_positions")
    fun observeTotalPortfolioValue(): Flow<Double>

    /**
     * Native unrealized profit and loss: sum((current_price - average_buy_price) * quantity).
     */
    @Query("SELECT COALESCE(SUM((current_price - average_buy_price) * quantity), 0.0) FROM investment_positions")
    fun observeTotalUnrealizedPnl(): Flow<Double>
}
