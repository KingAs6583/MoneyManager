package com.fidluc.moneymanager.data.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Learned user merchant-to-category override rule.
 * Evaluated before static keyword rules during statement import.
 */
@Entity(
    tableName = "merchant_rules",
    indices = [
        Index(
            value = ["normalized_pattern", "is_expense"],
            unique = true,
            name = "index_merchant_rule_unique"
        )
    ]
)
data class MerchantRuleEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "id")
    val id: Long = 0L,

    @ColumnInfo(name = "normalized_pattern")
    val normalizedPattern: String,

    @ColumnInfo(name = "category_id")
    val categoryId: Long,

    @ColumnInfo(name = "is_expense")
    val isExpense: Boolean,

    @ColumnInfo(name = "hit_count", defaultValue = "1")
    val hitCount: Int = 1,

    @ColumnInfo(name = "updated_at")
    val updatedAt: Long = System.currentTimeMillis()
)
