package com.fidluc.moneymanager.data.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.fidluc.moneymanager.data.database.model.DebtStatus
import com.fidluc.moneymanager.data.database.model.DebtType

/**
 * Tracks friend loans, IOUs, personal loans, and formal obligations.
 * Linked directly to a dedicated counterparty AccountEntity (e.g. "Receivable: Alice")
 * for balance aggregation and partial repayment ledger statements.
 */
@Entity(
    tableName = "debt_loans",
    foreignKeys = [
        ForeignKey(
            entity = AccountEntity::class,
            parentColumns = ["id"],
            childColumns = ["account_id"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index(value = ["account_id"], name = "index_debt_account"),
        Index(
            value = ["counterparty_name"],
            unique = true,
            name = "index_debt_counterparty_unique"
        ),
        Index(value = ["status"], name = "index_debt_status")
    ]
)
data class DebtLoanEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "id")
    val id: Long = 0,

    @ColumnInfo(name = "account_id")
    val accountId: Long,

    @ColumnInfo(name = "counterparty_name")
    val counterpartyName: String,

    @ColumnInfo(name = "debt_type")
    val debtType: DebtType,

    @ColumnInfo(name = "principal_amount")
    val principalAmount: Double,

    @ColumnInfo(name = "interest_rate", defaultValue = "0.0")
    val interestRate: Double = 0.0,

    @ColumnInfo(name = "start_date")
    val startDate: Long,

    @ColumnInfo(name = "due_date")
    val dueDate: Long? = null,

    @ColumnInfo(name = "emi_amount")
    val emiAmount: Double? = null,

    @ColumnInfo(name = "status", defaultValue = "ACTIVE")
    val status: DebtStatus = DebtStatus.ACTIVE,

    @ColumnInfo(name = "notes", defaultValue = "")
    val notes: String = ""
)
