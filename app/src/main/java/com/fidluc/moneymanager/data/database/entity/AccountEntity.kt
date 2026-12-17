package com.fidluc.moneymanager.data.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.isInternalSecurityAccount

/**
 * Master Chart of Accounts entity representing physical bank accounts,
 * cash wallets, credit cards, loans, physical assets, and category hierarchies.
 */
@Entity(
    tableName = "accounts",
    foreignKeys = [
        ForeignKey(
            entity = AccountEntity::class,
            parentColumns = ["id"],
            childColumns = ["parent_id"],
            onDelete = ForeignKey.RESTRICT
        ),
        ForeignKey(
            entity = EnvelopeEntity::class,
            parentColumns = ["id"],
            childColumns = ["default_envelope_id"],
            onDelete = ForeignKey.SET_NULL
        ),
        ForeignKey(
            entity = AssetHoldingEntity::class,
            parentColumns = ["id"],
            childColumns = ["default_asset_id"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [
        Index(value = ["type", "is_active"], name = "index_accounts_type_active"),
        Index(value = ["parent_id"], name = "index_accounts_parent"),
        Index(value = ["default_envelope_id"], name = "index_accounts_default_envelope"),
        Index(value = ["default_asset_id"], name = "index_accounts_default_asset"),
        Index(value = ["type", "name"], unique = true, name = "index_accounts_type_name_unique")
    ]
)
data class AccountEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "id")
    val id: Long = 0,

    @ColumnInfo(name = "parent_id")
    val parentId: Long? = null,

    @ColumnInfo(name = "default_envelope_id")
    val defaultEnvelopeId: Long? = null,

    @ColumnInfo(name = "default_asset_id")
    val defaultAssetId: Long? = null,

    @ColumnInfo(name = "name")
    val name: String,

    @ColumnInfo(name = "type")
    val type: AccountType,

    @ColumnInfo(name = "sub_type")
    val subType: AccountSubType,

    @ColumnInfo(name = "currency", defaultValue = "INR")
    val currency: String = "INR",

    @ColumnInfo(name = "is_active", defaultValue = "1")
    val isActive: Boolean = true,

    @ColumnInfo(name = "notes", defaultValue = "")
    val notes: String = "",

    @ColumnInfo(name = "credit_limit", defaultValue = "0.0")
    val creditLimit: Double = 0.0,

    @ColumnInfo(name = "billing_cycle_day", defaultValue = "0")
    val billingCycleDay: Int = 0,

    @ColumnInfo(name = "payment_due_day", defaultValue = "0")
    val paymentDueDay: Int = 0,

    @ColumnInfo(name = "include_in_net_worth", defaultValue = "1")
    val includeInNetWorth: Boolean = true,

    @ColumnInfo(name = "display_percentage", defaultValue = "100.0")
    val displayPercentage: Double = 100.0,

    @ColumnInfo(name = "created_at")
    val createdAt: Long = System.currentTimeMillis(),

    @ColumnInfo(name = "updated_at")
    val updatedAt: Long = System.currentTimeMillis()
)

fun AccountEntity.isInternalSecurityAccount(): Boolean =
    isInternalSecurityAccount(subType = subType, name = name)
