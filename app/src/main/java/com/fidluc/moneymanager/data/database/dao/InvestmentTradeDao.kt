package com.fidluc.moneymanager.data.database.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.fidluc.moneymanager.data.database.entity.InvestmentTradeEntity
import com.fidluc.moneymanager.data.database.model.TradeStatus
import kotlinx.coroutines.flow.Flow

/**
 * Data Access Object for investment trades, execution logs, and swing trading P&L tracking.
 */
@Dao
interface InvestmentTradeDao {

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertTrade(trade: InvestmentTradeEntity): Long

    @Update
    suspend fun updateTrade(trade: InvestmentTradeEntity)

    @Query(
        """
        SELECT * FROM investment_trades
        WHERE account_id = :accountId
          AND UPPER(TRIM(intent_tag)) = UPPER(TRIM(:intentTag))
          AND UPPER(TRIM(symbol)) = UPPER(TRIM(:symbol))
          AND UPPER(TRIM(asset_type)) = UPPER(TRIM(:assetType))
        ORDER BY trade_timestamp ASC, id ASC
        """
    )
    suspend fun getTradesForPosition(
        accountId: Long,
        intentTag: String,
        symbol: String,
        assetType: String
    ): List<InvestmentTradeEntity>

    @Query(
        """
        SELECT DISTINCT journal_id FROM investment_trades
        WHERE account_id = :accountId
          AND UPPER(TRIM(intent_tag)) = UPPER(TRIM(:intentTag))
          AND UPPER(TRIM(symbol)) = UPPER(TRIM(:symbol))
          AND UPPER(TRIM(asset_type)) = UPPER(TRIM(:assetType))
          AND journal_id IS NOT NULL
        """
    )
    suspend fun getJournalIdsForPosition(
        accountId: Long,
        intentTag: String,
        symbol: String,
        assetType: String
    ): List<Long>

    @Query(
        """
        UPDATE investment_trades
        SET symbol = :newSymbol, company_name = :newName, asset_type = :newAssetType
        WHERE UPPER(TRIM(symbol)) = UPPER(TRIM(:oldSymbol))
          AND (:originalAssetType IS NULL OR TRIM(:originalAssetType) = '' OR UPPER(TRIM(asset_type)) = UPPER(TRIM(:originalAssetType)))
        """
    )
    suspend fun updateTradeMetadataForSymbol(
        oldSymbol: String,
        newSymbol: String,
        newName: String,
        newAssetType: String,
        originalAssetType: String? = null
    )

    @Query(
        """
        UPDATE investment_trades
        SET symbol = :newSymbol, company_name = :newName, asset_type = :newAssetType
        WHERE account_id = :accountId
          AND UPPER(TRIM(intent_tag)) = UPPER(TRIM(:intentTag))
          AND UPPER(TRIM(symbol)) = UPPER(TRIM(:oldSymbol))
          AND (:originalAssetType IS NULL OR TRIM(:originalAssetType) = '' OR UPPER(TRIM(asset_type)) = UPPER(TRIM(:originalAssetType)))
        """
    )
    suspend fun updateTradeMetadataForPosition(
        accountId: Long,
        intentTag: String,
        oldSymbol: String,
        newSymbol: String,
        newName: String,
        newAssetType: String,
        originalAssetType: String? = null
    )

    @Delete
    suspend fun deleteTrade(trade: InvestmentTradeEntity)

    @Query("SELECT * FROM investment_trades WHERE id = :id LIMIT 1")
    suspend fun getTradeById(id: Long): InvestmentTradeEntity?

    @Query("SELECT * FROM investment_trades WHERE id = :id LIMIT 1")
    fun observeTradeById(id: Long): Flow<InvestmentTradeEntity?>

    @Query("SELECT * FROM investment_trades WHERE journal_id = :journalId LIMIT 1")
    suspend fun getTradeByJournalId(journalId: Long): InvestmentTradeEntity?

    @Query(
        """
        SELECT t.* FROM investment_trades t
        INNER JOIN accounts a ON a.id = t.account_id
        WHERE a.is_active = 1
        ORDER BY COALESCE(t.exit_timestamp, t.trade_timestamp) DESC
    """
    )
    fun observeAllTrades(): Flow<List<InvestmentTradeEntity>>

    @Query("SELECT * FROM investment_trades ORDER BY COALESCE(exit_timestamp, trade_timestamp) DESC LIMIT :limit OFFSET :offset")
    fun observeTradesPaged(limit: Int, offset: Int): Flow<List<InvestmentTradeEntity>>

    @Query(
        """
        SELECT t.* FROM investment_trades t
        INNER JOIN accounts a ON a.id = t.account_id
        WHERE a.is_active = 1 AND t.account_id = :accountId
        ORDER BY COALESCE(t.exit_timestamp, t.trade_timestamp) DESC
    """
    )
    fun observeTradesByAccount(accountId: Long): Flow<List<InvestmentTradeEntity>>

    @Query(
        """
        SELECT * FROM investment_trades 
        WHERE UPPER(TRIM(symbol)) = UPPER(TRIM(:symbol)) 
        ORDER BY COALESCE(exit_timestamp, trade_timestamp) DESC
    """
    )
    fun observeTradesBySymbol(symbol: String): Flow<List<InvestmentTradeEntity>>

    @Query(
        """
        SELECT * FROM investment_trades 
        WHERE (exit_timestamp IS NOT NULL AND exit_timestamp >= :startTime AND exit_timestamp <= :endTime)
           OR (exit_timestamp IS NULL AND trade_timestamp >= :startTime AND trade_timestamp <= :endTime)
        ORDER BY COALESCE(exit_timestamp, trade_timestamp) DESC
    """
    )
    fun observeTradesBetween(startTime: Long, endTime: Long): Flow<List<InvestmentTradeEntity>>

    @Query(
        """
        SELECT t.* FROM investment_trades t
        INNER JOIN accounts a ON a.id = t.account_id
        WHERE a.is_active = 1 AND t.account_id = :accountId
          AND ((t.exit_timestamp IS NOT NULL AND t.exit_timestamp >= :startTime AND t.exit_timestamp <= :endTime)
            OR (t.exit_timestamp IS NULL AND t.trade_timestamp >= :startTime AND t.trade_timestamp <= :endTime))
        ORDER BY COALESCE(t.exit_timestamp, t.trade_timestamp) DESC
    """
    )
    fun observeTradesByAccountBetween(
        accountId: Long,
        startTime: Long,
        endTime: Long
    ): Flow<List<InvestmentTradeEntity>>

    @Query(
        """
        SELECT COUNT(*) FROM investment_trades t
        INNER JOIN accounts a ON a.id = t.account_id
        WHERE a.is_active = 1 AND t.account_id = :accountId
    """
    )
    fun observeTradeCountByAccount(accountId: Long): Flow<Int>

    @Query(
        """
        SELECT COUNT(*) FROM investment_trades t
        INNER JOIN accounts a ON a.id = t.account_id
        WHERE a.is_active = 1 AND t.account_id = :accountId
          AND ((t.exit_timestamp IS NOT NULL AND t.exit_timestamp >= :startTime AND t.exit_timestamp <= :endTime)
            OR (t.exit_timestamp IS NULL AND t.trade_timestamp >= :startTime AND t.trade_timestamp <= :endTime))
    """
    )
    fun observeTradeCountByAccountBetween(
        accountId: Long,
        startTime: Long,
        endTime: Long
    ): Flow<Int>

    @Query(
        """
        SELECT * FROM investment_trades 
        WHERE intent_tag = 'TRADING' 
        AND (:tradeStatus IS NULL OR trade_status = :tradeStatus)
        ORDER BY COALESCE(exit_timestamp, trade_timestamp) DESC
    """
    )
    fun observeSwingTrades(tradeStatus: TradeStatus? = null): Flow<List<InvestmentTradeEntity>>

    @Query(
        """
        SELECT * FROM investment_trades 
        WHERE account_id = :accountId 
        AND intent_tag = 'TRADING' 
        AND (:tradeStatus IS NULL OR trade_status = :tradeStatus)
        ORDER BY COALESCE(exit_timestamp, trade_timestamp) DESC
    """
    )
    fun observeSwingTradesByAccount(
        accountId: Long,
        tradeStatus: TradeStatus? = null
    ): Flow<List<InvestmentTradeEntity>>

    @Query(
        """
        SELECT COALESCE(SUM(t.net_pnl), 0.0) FROM investment_trades t
        INNER JOIN accounts a ON a.id = t.account_id
        WHERE a.is_active = 1 AND t.intent_tag = 'TRADING' AND t.trade_status = 'CLOSED'
    """
    )
    fun observeTotalRealizedNetPnl(): Flow<Double>

    @Query(
        """
        SELECT COALESCE(SUM(net_pnl), 0.0) FROM investment_trades 
        WHERE account_id = :accountId AND intent_tag = 'TRADING' AND trade_status = 'CLOSED'
    """
    )
    fun observeTotalRealizedNetPnlByAccount(accountId: Long): Flow<Double>

    @Query("SELECT COALESCE(SUM(total_charges), 0.0) FROM investment_trades")
    fun observeTotalChargesPaid(): Flow<Double>

    @Query("SELECT COALESCE(SUM(total_charges), 0.0) FROM investment_trades WHERE account_id = :accountId")
    fun observeTotalChargesPaidByAccount(accountId: Long): Flow<Double>

    @Query(
        """
        SELECT COALESCE(SUM(t.total_charges), 0.0) FROM investment_trades t
        INNER JOIN accounts a ON a.id = t.account_id
        WHERE a.is_active = 1 AND t.intent_tag = 'TRADING' AND t.trade_status = 'CLOSED'
        """
    )
    fun observeTradingChargesPaid(): Flow<Double>

    @Query(
        """
        SELECT COALESCE(SUM(t.total_charges), 0.0) FROM investment_trades t
        INNER JOIN accounts a ON a.id = t.account_id
        WHERE a.is_active = 1 AND t.account_id = :accountId AND t.intent_tag = 'TRADING' AND t.trade_status = 'CLOSED'
        """
    )
    fun observeTradingChargesPaidByAccount(accountId: Long): Flow<Double>

    @Query(
        """
        SELECT COUNT(*) FROM investment_trades t
        INNER JOIN accounts a ON a.id = t.account_id
        WHERE a.is_active = 1 AND t.intent_tag = 'TRADING' AND t.trade_status = 'CLOSED' AND t.net_pnl > 0.005
        """
    )
    fun observeWinningTradesCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM investment_trades WHERE account_id = :accountId AND intent_tag = 'TRADING' AND trade_status = 'CLOSED' AND net_pnl > 0.005")
    fun observeWinningTradesCountByAccount(accountId: Long): Flow<Int>

    @Query(
        """
        SELECT COUNT(*) FROM investment_trades t
        INNER JOIN accounts a ON a.id = t.account_id
        WHERE a.is_active = 1 AND t.intent_tag = 'TRADING' AND t.trade_status = 'CLOSED' AND t.net_pnl < -0.005
        """
    )
    fun observeLosingTradesCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM investment_trades WHERE account_id = :accountId AND intent_tag = 'TRADING' AND trade_status = 'CLOSED' AND net_pnl < -0.005")
    fun observeLosingTradesCountByAccount(accountId: Long): Flow<Int>

    @Query(
        """
        SELECT COUNT(*) FROM investment_trades t
        INNER JOIN accounts a ON a.id = t.account_id
        WHERE a.is_active = 1 AND t.intent_tag = 'TRADING' AND t.trade_status = 'CLOSED'
        """
    )
    fun observeClosedSwingTradesCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM investment_trades WHERE account_id = :accountId AND intent_tag = 'TRADING' AND trade_status = 'CLOSED'")
    fun observeClosedSwingTradesCountByAccount(accountId: Long): Flow<Int>

    @Query("SELECT COUNT(*) FROM investment_trades WHERE intent_tag = 'TRADING' AND trade_status = 'OPEN'")
    fun observeOpenSwingTradesCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM investment_trades WHERE account_id = :accountId AND intent_tag = 'TRADING' AND trade_status = 'OPEN'")
    fun observeOpenSwingTradesCountByAccount(accountId: Long): Flow<Int>

    @Query("SELECT * FROM investment_trades ORDER BY COALESCE(exit_timestamp, trade_timestamp) DESC")
    suspend fun getAllTrades(): List<InvestmentTradeEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTrades(trades: List<InvestmentTradeEntity>): List<Long>

    @Query("DELETE FROM investment_trades")
    suspend fun deleteAllTrades()
}
