package com.fidluc.moneymanager.data.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.fidluc.moneymanager.data.database.model.RuleType

/**
 * Automated formula or percentage allocation rule triggered on incoming income.
 */
@Entity(
    tableName = "envelope_rules",
    foreignKeys = [
        ForeignKey(
            entity = EnvelopeEntity::class,
            parentColumns = ["id"],
            childColumns = ["envelope_id"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = EnvelopeEntity::class,
            parentColumns = ["id"],
            childColumns = ["spillover_envelope_id"],
            onDelete = ForeignKey.SET_NULL
        ),
        ForeignKey(
            entity = AccountEntity::class,
            parentColumns = ["id"],
            childColumns = ["income_category_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(
            value = ["income_category_id", "is_active", "priority"],
            name = "index_rules_category_active"
        ),
        Index(value = ["envelope_id"], name = "index_rules_envelope"),
        Index(value = ["spillover_envelope_id"], name = "index_rules_spillover"),
        Index(value = ["is_active", "priority"], name = "index_rules_active_priority")
    ]
)
data class EnvelopeRuleEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "id")
    val id: Long = 0,

    @ColumnInfo(name = "income_category_id", defaultValue = "0")
    val incomeCategoryId: Long = 0,

    @ColumnInfo(name = "envelope_id")
    val envelopeId: Long,

    @ColumnInfo(name = "rule_type")
    val ruleType: RuleType,

    @ColumnInfo(name = "allocation_value")
    val allocationValue: Double,

    @ColumnInfo(name = "priority", defaultValue = "0")
    val priority: Int = 0,

    @ColumnInfo(name = "spillover_envelope_id")
    val spilloverEnvelopeId: Long? = null,

    @ColumnInfo(name = "is_active", defaultValue = "1")
    val isActive: Boolean = true,

    @ColumnInfo(name = "updated_at")
    val updatedAt: Long = System.currentTimeMillis()
)
