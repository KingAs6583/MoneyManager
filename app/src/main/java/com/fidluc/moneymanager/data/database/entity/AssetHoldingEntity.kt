package com.fidluc.moneymanager.data.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.fidluc.moneymanager.data.database.model.AssetCategory
import com.fidluc.moneymanager.data.database.model.AssetStatus
import com.fidluc.moneymanager.data.database.model.DepreciationMethod

/**
 * Capitalized physical asset holding with depreciation parameters and reserve envelope linkage.
 * Sunk costs (frictional expenses like tax, delivery, installation) are tracked separately
 * per The Gold Rule.
 */
@Entity(
    tableName = "asset_holdings",
    foreignKeys = [
        ForeignKey(
            entity = AccountEntity::class,
            parentColumns = ["id"],
            childColumns = ["account_id"],
            onDelete = ForeignKey.RESTRICT
        ),
        ForeignKey(
            entity = EnvelopeEntity::class,
            parentColumns = ["id"],
            childColumns = ["reserve_envelope_id"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [
        Index(value = ["account_id"], name = "index_asset_account"),
        Index(value = ["reserve_envelope_id"], name = "index_asset_reserve_env"),
        Index(value = ["status"], name = "index_asset_status"),
        Index(value = ["asset_name"], name = "index_asset_name")
    ]
)
data class AssetHoldingEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "id")
    val id: Long = 0,

    @ColumnInfo(name = "account_id")
    val accountId: Long,

    @ColumnInfo(name = "asset_name")
    val assetName: String,

    @ColumnInfo(name = "category")
    val category: AssetCategory,

    @ColumnInfo(name = "purchase_date")
    val purchaseDate: Long,

    @ColumnInfo(name = "purchase_cost")
    val purchaseCost: Double,

    @ColumnInfo(name = "frictional_cost", defaultValue = "0.0")
    val frictionalCost: Double = 0.0,

    @ColumnInfo(name = "salvage_value", defaultValue = "0.0")
    val salvageValue: Double = 0.0,

    @ColumnInfo(name = "useful_life_months")
    val usefulLifeMonths: Int,

    @ColumnInfo(name = "depreciation_method")
    val depreciationMethod: DepreciationMethod,

    @ColumnInfo(name = "quantity", defaultValue = "1.0")
    val quantity: Double = 1.0,

    @ColumnInfo(name = "unit", defaultValue = "UNITS")
    val unit: String = "UNITS",

    @ColumnInfo(name = "unit_price", defaultValue = "0.0")
    val unitPrice: Double = 0.0,

    @ColumnInfo(name = "current_market_rate", defaultValue = "0.0")
    val currentMarketRate: Double = 0.0,

    @ColumnInfo(name = "purity", defaultValue = "")
    val purity: String = "",

    @ColumnInfo(name = "status", defaultValue = "ACTIVE")
    val status: AssetStatus = AssetStatus.ACTIVE,

    @ColumnInfo(name = "reserve_envelope_id")
    val reserveEnvelopeId: Long? = null,

    @ColumnInfo(name = "expected_return_rate", defaultValue = "0.0")
    val expectedReturnRate: Double = 0.0,

    @ColumnInfo(name = "opportunity_cost_rate", defaultValue = "0.0")
    val opportunityCostRate: Double = 0.0,

    @ColumnInfo(name = "include_in_net_worth", defaultValue = "1")
    val includeInNetWorth: Boolean = true,

    @ColumnInfo(name = "notes", defaultValue = "")
    val notes: String = "",

    @ColumnInfo(name = "updated_at")
    val updatedAt: Long = System.currentTimeMillis()
)
