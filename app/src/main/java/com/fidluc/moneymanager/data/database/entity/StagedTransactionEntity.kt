package com.fidluc.moneymanager.data.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

enum class StagedDuplicateStatus {
    NONE,
    POSSIBLE_DUPLICATE,
    EXACT_DUPLICATE
}

enum class StagedRowStatus {
    PENDING,
    UNCATEGORIZED,
    CONFIRMED_MOVED,
    DISCARDED
}

/**
 * Sandbox staging table for imported bank statement rows prior to user review and bulk move
 * into the main double-entry ledger.
 */
@Entity(
    tableName = "staged_transactions",
    indices = [
        Index(value = ["batch_id", "status"], name = "index_staged_batch_status"),
        Index(value = ["target_account_id", "timestamp"], name = "index_staged_account_ts"),
        Index(value = ["fingerprint"], name = "index_staged_fingerprint")
    ]
)
data class StagedTransactionEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "id")
    val id: Long = 0L,

    @ColumnInfo(name = "batch_id")
    val batchId: Long,

    @ColumnInfo(name = "target_account_id")
    val targetAccountId: Long,

    @ColumnInfo(name = "timestamp")
    val timestamp: Long,

    @ColumnInfo(name = "description")
    val description: String,

    @ColumnInfo(name = "debit_amount")
    val debitAmount: Double,

    @ColumnInfo(name = "credit_amount")
    val creditAmount: Double,

    @ColumnInfo(name = "balance")
    val balance: Double? = null,

    @ColumnInfo(name = "fingerprint")
    val fingerprint: String,

    @ColumnInfo(name = "duplicate_status", defaultValue = "NONE")
    val duplicateStatus: StagedDuplicateStatus = StagedDuplicateStatus.NONE,

    @ColumnInfo(name = "matched_journal_id")
    val matchedJournalId: Long? = null,

    @ColumnInfo(name = "matched_description")
    val matchedDescription: String? = null,

    @ColumnInfo(name = "suggested_category_id")
    val suggestedCategoryId: Long? = null,

    @ColumnInfo(name = "suggested_category_name", defaultValue = "")
    val suggestedCategoryName: String = "",

    @ColumnInfo(name = "is_selected_for_move", defaultValue = "1")
    val isSelectedForMove: Boolean = true,

    @ColumnInfo(name = "status", defaultValue = "PENDING")
    val status: StagedRowStatus = StagedRowStatus.PENDING,

    @ColumnInfo(name = "created_at")
    val createdAt: Long = System.currentTimeMillis(),

    @ColumnInfo(name = "updated_at")
    val updatedAt: Long = System.currentTimeMillis()
)
