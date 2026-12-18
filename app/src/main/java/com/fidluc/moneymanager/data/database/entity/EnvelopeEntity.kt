package com.fidluc.moneymanager.data.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.fidluc.moneymanager.data.database.model.EnvelopeType
import com.fidluc.moneymanager.data.database.model.RolloverMode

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
    val colorHex: String = "#3B82F6",

    @ColumnInfo(name = "icon_name")
    val iconName: String = "envelope",

    @ColumnInfo(name = "target_monthly_budget", defaultValue = "0.0")
    val targetMonthlyBudget: Double = 0.0,

    @ColumnInfo(name = "cap_amount", defaultValue = "0.0")
    val capAmount: Double = 0.0,

    @ColumnInfo(name = "rollover_mode", defaultValue = "'ACCUMULATE'")
    val rolloverMode: RolloverMode = RolloverMode.ACCUMULATE,

    @ColumnInfo(name = "envelope_type", defaultValue = "'SPENDING'")
    val envelopeType: EnvelopeType = EnvelopeType.SPENDING,

    @ColumnInfo(name = "is_protected", defaultValue = "0")
    val isProtected: Boolean = false,

    @ColumnInfo(name = "order_index", defaultValue = "0")
    val orderIndex: Int = 0,

    @ColumnInfo(name = "is_archived", defaultValue = "0")
    val isArchived: Boolean = false,

    @ColumnInfo(name = "created_at")
    val createdAt: Long = System.currentTimeMillis(),

    @ColumnInfo(name = "updated_at")
    val updatedAt: Long = System.currentTimeMillis()
)
