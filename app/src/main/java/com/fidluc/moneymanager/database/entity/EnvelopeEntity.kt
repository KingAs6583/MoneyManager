package com.fidluc.moneymanager.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Virtual budget envelope representing spending intentions and reserve funds
 * overlaid across aggregate liquid cash.
 */
@Entity(
    tableName = "envelopes",
    indices = [
        Index(value = ["name"], unique = true, name = "index_envelopes_name"),
        Index(value = ["order_index"], name = "index_envelopes_order")
    ]
)
data class EnvelopeEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "id")
    val id: Long = 0,

    @ColumnInfo(name = "name")
    val name: String,

    @ColumnInfo(name = "color_hex")
    val colorHex: String,

    @ColumnInfo(name = "icon_name")
    val iconName: String,

    @ColumnInfo(name = "target_monthly_budget", defaultValue = "0.0")
    val targetMonthlyBudget: Double = 0.0,

    @ColumnInfo(name = "cap_amount", defaultValue = "0.0")
    val capAmount: Double = 0.0,

    @ColumnInfo(name = "order_index", defaultValue = "0")
    val orderIndex: Int = 0,

    @ColumnInfo(name = "is_archived", defaultValue = "0")
    val isArchived: Boolean = false,

    @ColumnInfo(name = "created_at")
    val createdAt: Long = System.currentTimeMillis()
)
