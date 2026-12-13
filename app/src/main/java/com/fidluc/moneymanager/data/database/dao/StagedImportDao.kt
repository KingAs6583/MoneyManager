package com.fidluc.moneymanager.data.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.fidluc.moneymanager.data.database.entity.MerchantRuleEntity
import com.fidluc.moneymanager.data.database.entity.StagedRowStatus
import com.fidluc.moneymanager.data.database.entity.StagedTransactionEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface StagedImportDao {

    @Query(
        """
        SELECT * FROM staged_transactions
        WHERE batch_id = :batchId AND status IN ('PENDING', 'UNCATEGORIZED')
        ORDER BY timestamp DESC, id ASC
        """
    )
    fun observePendingByBatch(batchId: Long): Flow<List<StagedTransactionEntity>>

    @Query(
        """
        SELECT * FROM staged_transactions
        WHERE batch_id = :batchId AND status IN ('PENDING', 'UNCATEGORIZED')
        ORDER BY timestamp DESC, id ASC
        """
    )
    suspend fun getPendingByBatch(batchId: Long): List<StagedTransactionEntity>

    @Query("SELECT COUNT(*) FROM staged_transactions WHERE status IN ('PENDING', 'UNCATEGORIZED')")
    fun observeAllPendingCount(): Flow<Int>

    @Query(
        """
        SELECT * FROM staged_transactions
        WHERE status IN ('PENDING', 'UNCATEGORIZED')
        ORDER BY timestamp DESC, id ASC
        """
    )
    fun observeAllPending(): Flow<List<StagedTransactionEntity>>

    @Query(
        """
        SELECT * FROM staged_transactions
        WHERE status IN ('PENDING', 'UNCATEGORIZED')
        ORDER BY timestamp DESC, id ASC
        """
    )
    suspend fun getAllPending(): List<StagedTransactionEntity>

    @Query(
        """
        DELETE FROM staged_transactions
        WHERE status IN ('PENDING', 'UNCATEGORIZED')
          AND duplicate_status IN ('EXACT_DUPLICATE', 'POSSIBLE_DUPLICATE')
        """
    )
    suspend fun deleteAllPendingDuplicates(): Int

    @Query(
        """
        DELETE FROM staged_transactions
        WHERE batch_id = :batchId
          AND status IN ('PENDING', 'UNCATEGORIZED')
        """
    )
    suspend fun deletePendingByBatch(batchId: Long): Int

    @Query(
        """
        DELETE FROM staged_transactions
        WHERE status IN ('PENDING', 'UNCATEGORIZED')
        """
    )
    suspend fun deleteAllPending(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertStagedBatch(rows: List<StagedTransactionEntity>)

    @Query(
        """
        UPDATE staged_transactions
        SET suggested_category_id = :categoryId,
            suggested_category_name = :categoryName,
            status = :status,
            updated_at = :updatedAt
        WHERE id = :id
        """
    )
    suspend fun updateCategoryOverride(
        id: Long,
        categoryId: Long?,
        categoryName: String,
        status: StagedRowStatus,
        updatedAt: Long = System.currentTimeMillis()
    )

    @Query(
        """
        UPDATE staged_transactions
        SET is_selected_for_move = :isSelected,
            updated_at = :updatedAt
        WHERE id = :id
        """
    )
    suspend fun updateSelection(
        id: Long,
        isSelected: Boolean,
        updatedAt: Long = System.currentTimeMillis()
    )

    @Query(
        """
        DELETE FROM staged_transactions
        WHERE batch_id = :batchId
          AND duplicate_status IN ('EXACT_DUPLICATE', 'POSSIBLE_DUPLICATE')
        """
    )
    suspend fun deleteDuplicatesInBatch(batchId: Long): Int

    @Query(
        """
        UPDATE staged_transactions
        SET status = 'CONFIRMED_MOVED',
            updated_at = :updatedAt
        WHERE id IN (:ids)
        """
    )
    suspend fun markMoved(ids: List<Long>, updatedAt: Long = System.currentTimeMillis())

    @Query("SELECT * FROM merchant_rules ORDER BY hit_count DESC, updated_at DESC")
    suspend fun getAllMerchantRules(): List<MerchantRuleEntity>

    @Query(
        """
        SELECT * FROM merchant_rules
        WHERE normalized_pattern = :pattern AND is_expense = :isExpense
        LIMIT 1
        """
    )
    suspend fun findMerchantRule(pattern: String, isExpense: Boolean): MerchantRuleEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMerchantRule(rule: MerchantRuleEntity)
}
