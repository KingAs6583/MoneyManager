package com.fidluc.moneymanager.data.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.fidluc.moneymanager.data.database.entity.ImportBatchEntity
import com.fidluc.moneymanager.data.database.model.ImportStatus
import kotlinx.coroutines.flow.Flow

/**
 * Data Access Object for statement file import batches with atomic one-tap rollback.
 */
@Dao
interface ImportBatchDao {

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertBatch(batch: ImportBatchEntity): Long

    @Update
    suspend fun updateBatch(batch: ImportBatchEntity)

    @Query("SELECT * FROM import_batches WHERE id = :id LIMIT 1")
    suspend fun getBatchById(id: Long): ImportBatchEntity?

    @Query("SELECT * FROM import_batches WHERE id = :id LIMIT 1")
    fun observeBatchById(id: Long): Flow<ImportBatchEntity?>

    @Query("SELECT * FROM import_batches ORDER BY imported_at DESC")
    fun observeAllBatches(): Flow<List<ImportBatchEntity>>

    @Query(
        """
        DELETE FROM transactions_fts 
        WHERE rowid IN (SELECT id FROM journal_entries WHERE import_batch_id = :batchId)
    """
    )
    suspend fun deleteFtsForBatch(batchId: Long)

    @Query("DELETE FROM journal_entries WHERE import_batch_id = :batchId")
    suspend fun deleteJournalEntriesByBatchId(batchId: Long)

    @Query("UPDATE import_batches SET status = :status WHERE id = :batchId")
    suspend fun markBatchStatus(batchId: Long, status: ImportStatus)

    /**
     * Atomically rolls back an entire import batch:
     * 1. Removes all entries from FTS full-text search index.
     * 2. Deletes journal entries (cascades to ledger legs and envelope allocations).
     * 3. Updates batch status to REVERTED.
     */
    @Transaction
    suspend fun rollbackImportBatch(batchId: Long) {
        deleteFtsForBatch(batchId)
        deleteJournalEntriesByBatchId(batchId)
        markBatchStatus(batchId, ImportStatus.REVERTED)
    }
}
