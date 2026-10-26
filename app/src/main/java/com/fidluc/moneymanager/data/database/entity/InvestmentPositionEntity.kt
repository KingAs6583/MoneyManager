package com.fidluc.moneymanager.data.database.entity

import androidx.compose.runtime.Immutable
import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.fidluc.moneymanager.data.database.model.IntentTag

/**
 * Investment security holding tagged with dual investment intent (LONG_TERM vs TRADING).
 */
@Entity(
    tableName = "investment_positions",
    foreignKeys = [
        ForeignKey(
            entity = AccountEntity::class,
            parentColumns = ["id"],
            childColumns = ["account_id"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index(value = ["account_id"], name = "index_inv_account"),
        Index(value = ["symbol"], name = "index_inv_symbol"),
        Index(value = ["intent_tag"], name = "index_inv_intent"),
        Index(
            value = ["account_id", "asset_type", "intent_tag"],
            name = "index_inv_account_asset_intent"
        )
    ]
)
@Immutable
data class InvestmentPositionEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "id")
    val id: Long = 0,

    @ColumnInfo(name = "account_id")
    val accountId: Long,

    @ColumnInfo(name = "symbol")
    val symbol: String,

    @ColumnInfo(name = "name")
    val name: String,

    @ColumnInfo(name = "asset_type", defaultValue = "EQUITY")
    val assetType: String = "EQUITY",

    @ColumnInfo(name = "intent_tag", defaultValue = "LONG_TERM")
    val intentTag: IntentTag = IntentTag.LONG_TERM,

    @ColumnInfo(name = "quantity")
    val quantity: Double,

    @ColumnInfo(name = "average_buy_price")
    val averageBuyPrice: Double,

    @ColumnInfo(name = "current_price")
    val currentPrice: Double,

    @ColumnInfo(name = "unrealized_pnl", defaultValue = "0.0")
    val unrealizedPnl: Double = 0.0,

    @ColumnInfo(name = "currency", defaultValue = "INR")
    val currency: String = "INR",

    @ColumnInfo(name = "updated_at")
    val updatedAt: Long = System.currentTimeMillis(),

    @ColumnInfo(name = "notes", defaultValue = "")
    val notes: String = ""
)
