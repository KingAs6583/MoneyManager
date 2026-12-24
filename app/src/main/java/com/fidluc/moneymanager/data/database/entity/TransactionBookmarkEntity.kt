package com.fidluc.moneymanager.data.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * 1-Tap entry bookmark template for rapid recurring logging.
 * Stores pre-configured account pairings, categories, envelopes, and amounts.
 */
@Entity(
    tableName = "transaction_bookmarks",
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
            entity = AccountEntity::class,
            parentColumns = ["id"],
            childColumns = ["tax_account_id"],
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
        Index(value = ["from_account_id"], name = "index_bookmark_from_account"),
        Index(value = ["to_account_id"], name = "index_bookmark_to_account"),
        Index(value = ["envelope_id"], name = "index_bookmark_envelope"),
        Index(value = ["tax_account_id"], name = "index_bookmark_tax_account"),
        Index(value = ["debt_loan_id"], name = "index_bookmark_debt_loan")
    ]
)
data class TransactionBookmarkEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "id")
    val id: Long = 0,

    @ColumnInfo(name = "title")
    val title: String,

    @ColumnInfo(name = "amount")
    val amount: Double,

    @ColumnInfo(name = "transaction_type")
    val transactionType: String = "EXPENSE", // EXPENSE, INCOME, TRANSFER

    @ColumnInfo(name = "from_account_id")
    val fromAccountId: Long,

    @ColumnInfo(name = "to_account_id")
    val toAccountId: Long,

    @ColumnInfo(name = "envelope_id")
    val envelopeId: Long? = null,

    @ColumnInfo(name = "has_tax", defaultValue = "0")
    val hasTax: Boolean = false,

    @ColumnInfo(name = "tax_rate", defaultValue = "0.0")
    val taxRate: Double = 0.0,

    @ColumnInfo(name = "tax_mode", defaultValue = "EXCLUSIVE")
    val taxMode: String = "EXCLUSIVE", // EXCLUSIVE, INCLUSIVE

    @ColumnInfo(name = "tax_account_id")
    val taxAccountId: Long? = null,

    @ColumnInfo(name = "debt_loan_id")
    val debtLoanId: Long? = null,

    @ColumnInfo(name = "inherit_tax_from_profile", defaultValue = "0")
    val inheritTaxFromProfile: Boolean = false,

    @ColumnInfo(name = "notes", defaultValue = "")
    val notes: String = "",

    @ColumnInfo(name = "order_index", defaultValue = "0")
    val orderIndex: Int = 0,

    @ColumnInfo(name = "created_at")
    val createdAt: Long = System.currentTimeMillis(),

    @ColumnInfo(name = "updated_at")
    val updatedAt: Long = System.currentTimeMillis()
)
