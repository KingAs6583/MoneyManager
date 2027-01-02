package com.fidluc.moneymanager.data.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.fidluc.moneymanager.data.database.model.EntryType

/**
 * Individual debit or credit leg of a double-entry journal transaction.
 * Invariant: Sum of DEBIT legs must equal sum of CREDIT legs for every journalId.
 */
@Entity(
    tableName = "ledger_entries",
    foreignKeys = [
        ForeignKey(
            entity = JournalEntryEntity::class,
            parentColumns = ["id"],
            childColumns = ["journal_id"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = AccountEntity::class,
            parentColumns = ["id"],
            childColumns = ["account_id"],
            onDelete = ForeignKey.RESTRICT
        ),
        ForeignKey(
            entity = EnvelopeEntity::class,
            parentColumns = ["id"],
            childColumns = ["envelope_id"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [
        Index(
            value = ["account_id", "journal_id", "entry_type", "amount"],
            name = "index_ledger_account_journal"
        ),
        Index(
            value = ["journal_id", "entry_type", "account_id", "amount"],
            name = "index_ledger_journal_type"
        ),
        Index(value = ["envelope_id"], name = "index_ledger_envelope")
    ]
)
data class LedgerEntryEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "id")
    val id: Long = 0,

    @ColumnInfo(name = "journal_id")
    val journalId: Long,

    @ColumnInfo(name = "account_id")
    val accountId: Long,

    @ColumnInfo(name = "envelope_id")
    val envelopeId: Long? = null,

    @ColumnInfo(name = "amount")
    val amount: Double,

    @ColumnInfo(name = "entry_type")
    val entryType: EntryType,

    @ColumnInfo(name = "currency", defaultValue = "INR")
    val currency: String = "INR",

    @ColumnInfo(name = "exchange_rate", defaultValue = "1.0")
    val exchangeRate: Double = 1.0,

    @ColumnInfo(name = "notes", defaultValue = "")
    val notes: String = "",

    @ColumnInfo(name = "posting_tag", defaultValue = "NULL")
    val postingTag: String? = null
)

/**
 * Stable machine-readable leg classifications stored in [LedgerEntryEntity.postingTag].
 * Prevents relying on user-editable descriptions, notes, or renamed category names.
 */
object LedgerPostingTags {
    const val LOAN_PRINCIPAL = "LOAN_PRINCIPAL"
    const val LOAN_INTEREST = "LOAN_INTEREST"
    const val LOAN_FORECLOSURE_CHARGE = "LOAN_FORECLOSURE_CHARGE"
    const val LOAN_TOP_UP = "LOAN_TOP_UP"
    const val ASSET_FINANCED_LOAN_PRINCIPAL = "ASSET_FINANCED_LOAN_PRINCIPAL"
    const val BAD_DEBT_WRITE_OFF = "BAD_DEBT_WRITE_OFF"
    const val BAD_DEBT_RECOVERY = "BAD_DEBT_RECOVERY"
    const val BAD_DEBT_RECOVERY_REINSTATEMENT = "BAD_DEBT_RECOVERY_REINSTATEMENT"
}
