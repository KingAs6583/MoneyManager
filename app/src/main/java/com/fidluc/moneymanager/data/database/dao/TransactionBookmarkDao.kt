package com.fidluc.moneymanager.data.database.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.fidluc.moneymanager.data.database.entity.TransactionBookmarkEntity
import kotlinx.coroutines.flow.Flow

/**
 * Data Access Object for 1-Tap transaction bookmarks and quick entry templates.
 */
@Dao
interface TransactionBookmarkDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBookmark(bookmark: TransactionBookmarkEntity): Long

    @Update
    suspend fun updateBookmark(bookmark: TransactionBookmarkEntity)

    @Update
    suspend fun updateBookmarks(bookmarks: List<TransactionBookmarkEntity>)

    @Query("UPDATE transaction_bookmarks SET order_index = :orderIndex, updated_at = :updatedAt WHERE id = :id")
    suspend fun updateOrderIndex(
        id: Long,
        orderIndex: Int,
        updatedAt: Long = System.currentTimeMillis()
    )

    @Delete
    suspend fun deleteBookmark(bookmark: TransactionBookmarkEntity)

    @Query("DELETE FROM transaction_bookmarks WHERE id = :id")
    suspend fun deleteBookmarkById(id: Long)

    @Query("SELECT * FROM transaction_bookmarks WHERE id = :id LIMIT 1")
    suspend fun getBookmarkById(id: Long): TransactionBookmarkEntity?

    @Query("SELECT * FROM transaction_bookmarks ORDER BY order_index ASC, id DESC")
    fun observeAllBookmarks(): Flow<List<TransactionBookmarkEntity>>

    @Query("SELECT * FROM transaction_bookmarks ORDER BY order_index ASC, id DESC")
    suspend fun getAllBookmarks(): List<TransactionBookmarkEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBookmarks(bookmarks: List<TransactionBookmarkEntity>): List<Long>

    @Query("DELETE FROM transaction_bookmarks")
    suspend fun deleteAllBookmarks()
}
