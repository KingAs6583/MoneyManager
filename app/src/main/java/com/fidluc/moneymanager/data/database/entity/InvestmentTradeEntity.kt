package com.fidluc.moneymanager.data.database.entity

import androidx.compose.runtime.Immutable
import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.fidluc.moneymanager.data.database.model.IntentTag
import com.fidluc.moneymanager.data.database.model.TradeStatus
import com.fidluc.moneymanager.data.database.model.TradeType

/**
 * Executed trade order, swing position, itemized statutory charges, and net P&L record.
 */
@Entity(
    tableName = "investment_trades",
    foreignKeys = [
        ForeignKey(
            entity = AccountEntity::class,
            parentColumns = ["id"],
            childColumns = ["account_id"],
            onDelete = ForeignKey.RESTRICT
        ),
        ForeignKey(
            entity = JournalEntryEntity::class,
            parentColumns = ["id"],
            childColumns = ["journal_id"],
            onDelete = ForeignKey.SET_NULL
        ),
        ForeignKey(
            entity = AssetHoldingEntity::class,
            parentColumns = ["id"],
            childColumns = ["sinking_fund_asset_id"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [
        Index(value = ["account_id"], name = "index_trade_account"),
        Index(value = ["symbol"], name = "index_trade_symbol"),
        Index(value = ["intent_tag"], name = "index_trade_intent"),
        Index(value = ["trade_timestamp"], name = "index_trade_time"),
        Index(value = ["journal_id"], name = "index_trade_journal"),
        Index(value = ["sinking_fund_asset_id"], name = "index_trade_sinking_asset")
    ]
)
@Immutable
data class InvestmentTradeEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "id")
    val id: Long = 0,

    @ColumnInfo(name = "account_id")
    val accountId: Long,

    @ColumnInfo(name = "symbol")
    val symbol: String,

    @ColumnInfo(name = "company_name")
    val companyName: String,

    @ColumnInfo(name = "asset_type", defaultValue = "EQUITY")
    val assetType: String = "EQUITY",

    @ColumnInfo(name = "intent_tag", defaultValue = "LONG_TERM")
    val intentTag: IntentTag = IntentTag.LONG_TERM,

    @ColumnInfo(name = "trade_type")
    val tradeType: TradeType,

    @ColumnInfo(name = "trade_timestamp")
    val tradeTimestamp: Long = System.currentTimeMillis(),

    @ColumnInfo(name = "exit_timestamp")
    val exitTimestamp: Long? = null,

    @ColumnInfo(name = "quantity")
    val quantity: Double,

    @ColumnInfo(name = "entry_price")
    val entryPrice: Double,

    @ColumnInfo(name = "exit_price", defaultValue = "0.0")
    val exitPrice: Double = 0.0,

    @ColumnInfo(name = "brokerage_fee", defaultValue = "0.0")
    val brokerageFee: Double = 0.0,

    @ColumnInfo(name = "stt", defaultValue = "0.0")
    val stt: Double = 0.0,

    @ColumnInfo(name = "stamp_duty", defaultValue = "0.0")
    val stampDuty: Double = 0.0,

    @ColumnInfo(name = "exchange_turnover_fee", defaultValue = "0.0")
    val exchangeTurnoverFee: Double = 0.0,

    @ColumnInfo(name = "gst", defaultValue = "0.0")
    val gst: Double = 0.0,

    @ColumnInfo(name = "dp_charges", defaultValue = "0.0")
    val dpCharges: Double = 0.0,

    @ColumnInfo(name = "total_charges", defaultValue = "0.0")
    val totalCharges: Double = 0.0,

    @ColumnInfo(name = "gross_pnl", defaultValue = "0.0")
    val grossPnl: Double = 0.0,

    @ColumnInfo(name = "net_pnl", defaultValue = "0.0")
    val netPnl: Double = 0.0,

    @ColumnInfo(name = "trade_status", defaultValue = "CLOSED")
    val tradeStatus: TradeStatus = TradeStatus.CLOSED,

    @ColumnInfo(name = "journal_id")
    val journalId: Long? = null,

    @ColumnInfo(name = "sinking_fund_asset_id")
    val sinkingFundAssetId: Long? = null,

    @ColumnInfo(name = "notes", defaultValue = "")
    val notes: String = ""
)
