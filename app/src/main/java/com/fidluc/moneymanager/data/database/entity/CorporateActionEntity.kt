package com.fidluc.moneymanager.data.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.fidluc.moneymanager.data.database.model.CorporateActionType

/**
 * Corporate actions impacting investment holdings (Stock splits, Bonus shares, Dividends, Rights).
 */
@Entity(
    tableName = "corporate_actions",
    foreignKeys = [
        ForeignKey(
            entity = InvestmentPositionEntity::class,
            parentColumns = ["id"],
            childColumns = ["position_id"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = JournalEntryEntity::class,
            parentColumns = ["id"],
            childColumns = ["journal_id"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [
        Index(value = ["position_id"], name = "index_corp_position"),
        Index(value = ["timestamp"], name = "index_corp_timestamp"),
        Index(value = ["journal_id"], name = "index_corp_journal")
    ]
)
data class CorporateActionEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "id")
    val id: Long = 0,

    @ColumnInfo(name = "position_id")
    val positionId: Long,

    @ColumnInfo(name = "action_type")
    val actionType: CorporateActionType,

    @ColumnInfo(name = "timestamp")
    val timestamp: Long,

    @ColumnInfo(name = "ratio_numerator", defaultValue = "1.0")
    val ratioNumerator: Double = 1.0,

    @ColumnInfo(name = "ratio_denominator", defaultValue = "1.0")
    val ratioDenominator: Double = 1.0,

    @ColumnInfo(name = "cash_amount", defaultValue = "0.0")
    val cashAmount: Double = 0.0,

    @ColumnInfo(name = "quantity_delta", defaultValue = "0.0")
    val quantityDelta: Double = 0.0,

    @ColumnInfo(name = "journal_id")
    val journalId: Long? = null,

    @ColumnInfo(name = "notes", defaultValue = "")
    val notes: String = ""
)
