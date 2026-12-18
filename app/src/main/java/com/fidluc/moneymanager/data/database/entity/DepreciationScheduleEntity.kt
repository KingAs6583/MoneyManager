package com.fidluc.moneymanager.data.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Pre-calculated amortization schedule for a capitalized physical asset.
 * When the user confirms posting for a period, executedJournalId links to the posted
 * double-entry journal record.
 */
@Entity(
    tableName = "depreciation_schedules",
    foreignKeys = [
        ForeignKey(
            entity = AssetHoldingEntity::class,
            parentColumns = ["id"],
            childColumns = ["asset_id"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = JournalEntryEntity::class,
            parentColumns = ["id"],
            childColumns = ["executed_journal_id"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [
        Index(
            value = ["asset_id", "period_index"],
            unique = true,
            name = "index_deprec_asset_period"
        ),
        Index(value = ["period_timestamp"], name = "index_deprec_timestamp"),
        Index(value = ["is_executed"], name = "index_deprec_executed"),
        Index(value = ["executed_journal_id"], name = "index_deprec_journal")
    ]
)
data class DepreciationScheduleEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "id")
    val id: Long = 0,

    @ColumnInfo(name = "asset_id")
    val assetId: Long,

    @ColumnInfo(name = "period_index")
    val periodIndex: Int,

    @ColumnInfo(name = "period_timestamp")
    val periodTimestamp: Long,

    @ColumnInfo(name = "depreciation_amount")
    val depreciationAmount: Double,

    @ColumnInfo(name = "accumulated_depreciation")
    val accumulatedDepreciation: Double,

    @ColumnInfo(name = "book_value")
    val bookValue: Double,

    @ColumnInfo(name = "is_executed", defaultValue = "0")
    val isExecuted: Boolean = false,

    @ColumnInfo(name = "executed_journal_id")
    val executedJournalId: Long? = null
)
