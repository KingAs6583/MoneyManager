package com.fidluc.moneymanager.data.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Dedicated savings and financial goal entity.
 * Optionally linked to a virtual envelope so envelope funding tracks directly toward goal completion.
 */
@Entity(
    tableName = "financial_goals",
    foreignKeys = [
        ForeignKey(
            entity = EnvelopeEntity::class,
            parentColumns = ["id"],
            childColumns = ["envelope_id"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [
        Index(value = ["is_completed"], name = "index_goals_completed"),
        Index(value = ["envelope_id"], name = "index_goals_envelope")
    ]
)
data class GoalEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "id")
    val id: Long = 0,

    @ColumnInfo(name = "name")
    val name: String,

    @ColumnInfo(name = "target_amount")
    val targetAmount: Double,

    @ColumnInfo(name = "saved_amount", defaultValue = "0.0")
    val savedAmount: Double = 0.0,

    @ColumnInfo(name = "target_date")
    val targetDate: Long? = null,

    @ColumnInfo(name = "envelope_id")
    val envelopeId: Long? = null,

    @ColumnInfo(name = "icon_name", defaultValue = "flag")
    val iconName: String = "flag",

    @ColumnInfo(name = "color_hex", defaultValue = "#10B981")
    val colorHex: String = "#10B981",

    @ColumnInfo(name = "is_completed", defaultValue = "0")
    val isCompleted: Boolean = false,

    @ColumnInfo(name = "notes", defaultValue = "")
    val notes: String = "",

    @ColumnInfo(name = "created_at")
    val createdAt: Long = System.currentTimeMillis(),

    @ColumnInfo(name = "updated_at")
    val updatedAt: Long = System.currentTimeMillis()
) {
    val progressPercentage: Double
        get() = if (targetAmount > 0.0) ((savedAmount / targetAmount) * 100.0).coerceIn(
            0.0,
            100.0
        ) else 0.0

    val remainingAmount: Double
        get() = (targetAmount - savedAmount).coerceAtLeast(0.0)
}
