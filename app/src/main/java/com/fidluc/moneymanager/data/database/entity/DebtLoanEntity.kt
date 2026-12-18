package com.fidluc.moneymanager.data.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.fidluc.moneymanager.data.database.model.DebtStatus
import com.fidluc.moneymanager.data.database.model.DebtType
import com.fidluc.moneymanager.data.database.model.InterestCalculationType

/**
 * Tracks friend loans, IOUs, personal loans, and formal obligations.
 * Linked directly to a dedicated counterparty AccountEntity (e.g. "Receivable: Alice")
 * for balance aggregation and partial repayment ledger statements.
 * Optionally linked to an AssetHoldingEntity when acting as collateralized financing.
 */
@Entity(
    tableName = "debt_loans",
    foreignKeys = [
        ForeignKey(
            entity = AccountEntity::class,
            parentColumns = ["id"],
            childColumns = ["account_id"],
            onDelete = ForeignKey.RESTRICT
        ),
        ForeignKey(
            entity = AssetHoldingEntity::class,
            parentColumns = ["id"],
            childColumns = ["asset_id"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [
        Index(value = ["account_id"], name = "index_debt_account"),
        Index(
            value = ["counterparty_name"],
            name = "index_debt_counterparty"
        ),
        Index(value = ["status"], name = "index_debt_status"),
        Index(value = ["asset_id"], name = "index_debt_asset")
    ]
)
data class DebtLoanEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "id")
    val id: Long = 0,

    @ColumnInfo(name = "account_id")
    val accountId: Long,

    @ColumnInfo(name = "asset_id")
    val assetId: Long? = null,

    @ColumnInfo(name = "counterparty_name")
    val counterpartyName: String,

    @ColumnInfo(name = "debt_type")
    val debtType: DebtType,

    @ColumnInfo(name = "principal_amount")
    val principalAmount: Double,

    @ColumnInfo(name = "interest_rate", defaultValue = "0.0")
    val interestRate: Double = 0.0,

    @ColumnInfo(name = "interest_type", defaultValue = "'REDUCING'")
    val interestType: InterestCalculationType = InterestCalculationType.REDUCING,

    @ColumnInfo(name = "tenure_months")
    val tenureMonths: Int? = null,

    @ColumnInfo(name = "payment_due_day")
    val paymentDueDay: Int? = null,

    @ColumnInfo(name = "start_date")
    val startDate: Long,

    @ColumnInfo(name = "due_date")
    val dueDate: Long? = null,

    @ColumnInfo(name = "emi_amount")
    val emiAmount: Double? = null,

    @ColumnInfo(name = "status", defaultValue = "ACTIVE")
    val status: DebtStatus = DebtStatus.ACTIVE,

    @ColumnInfo(name = "notes", defaultValue = "")
    val notes: String = "",

    @ColumnInfo(name = "updated_at")
    val updatedAt: Long = System.currentTimeMillis()
)
