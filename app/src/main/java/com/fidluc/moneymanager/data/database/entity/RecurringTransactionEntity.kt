package com.fidluc.moneymanager.data.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.fidluc.moneymanager.data.database.model.RecurrenceFrequency

/**
 * Scheduled recurring transaction rule and bill payment reminder.
 * Groups recurring tasks (subscriptions, SIPs, rent, salary) and payment reminders.
 */
@Entity(
    tableName = "recurring_transactions",
    foreignKeys = [
        ForeignKey(
            entity = AccountEntity::class,
            parentColumns = ["id"],
            childColumns = ["from_account_id"],
            onDelete = ForeignKey.RESTRICT
        ),
        ForeignKey(
            entity = AccountEntity::class,
            parentColumns = ["id"],
            childColumns = ["to_account_id"],
            onDelete = ForeignKey.RESTRICT
        ),
        ForeignKey(
            entity = EnvelopeEntity::class,
            parentColumns = ["id"],
            childColumns = ["envelope_id"],
            onDelete = ForeignKey.SET_NULL
        ),
        ForeignKey(
            entity = DebtLoanEntity::class,
            parentColumns = ["id"],
            childColumns = ["debt_loan_id"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [
        Index(value = ["is_active", "next_due_date"], name = "index_recurring_active_due"),
        Index(value = ["from_account_id"], name = "index_recurring_from_account"),
        Index(value = ["to_account_id"], name = "index_recurring_to_account"),
        Index(value = ["envelope_id"], name = "index_recurring_envelope"),
        Index(value = ["debt_loan_id"], name = "index_recurring_debt_loan")
    ]
)
data class RecurringTransactionEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "id")
    val id: Long = 0,

    @ColumnInfo(name = "title")
    val title: String,

    @ColumnInfo(name = "amount")
    val amount: Double,

    @ColumnInfo(name = "from_account_id")
    val fromAccountId: Long,

    @ColumnInfo(name = "to_account_id")
    val toAccountId: Long,

    @ColumnInfo(name = "envelope_id")
    val envelopeId: Long? = null,

    @ColumnInfo(name = "debt_loan_id")
    val debtLoanId: Long? = null,

    @ColumnInfo(name = "frequency")
    val frequency: RecurrenceFrequency,

    @ColumnInfo(name = "interval", defaultValue = "1")
    val interval: Int = 1,

    @ColumnInfo(name = "next_due_date")
    val nextDueDate: Long,

    @ColumnInfo(name = "last_executed_date")
    val lastExecutedDate: Long? = null,

    @ColumnInfo(name = "auto_post", defaultValue = "0")
    val autoPost: Boolean = false,

    @ColumnInfo(name = "is_reminder_enabled", defaultValue = "1")
    val isReminderEnabled: Boolean = true,

    @ColumnInfo(name = "reminder_days_before", defaultValue = "1")
    val reminderDaysBefore: Int = 1,

    @ColumnInfo(name = "is_active", defaultValue = "1")
    val isActive: Boolean = true,

    @ColumnInfo(name = "notes", defaultValue = "")
    val notes: String = "",

    @ColumnInfo(name = "created_at")
    val createdAt: Long = System.currentTimeMillis(),

    @ColumnInfo(name = "updated_at")
    val updatedAt: Long = System.currentTimeMillis()
)
