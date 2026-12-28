package com.fidluc.moneymanager.data.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Audit log recording envelope allocations, spending deductions, and inter-bucket transfers.
 */
@Entity(
    tableName = "envelope_transactions",
    foreignKeys = [
        ForeignKey(
            entity = EnvelopeEntity::class,
            parentColumns = ["id"],
            childColumns = ["envelope_id"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = JournalEntryEntity::class,
            parentColumns = ["id"],
            childColumns = ["journal_entry_id"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = EnvelopeEntity::class,
            parentColumns = ["id"],
            childColumns = ["transfer_to_envelope_id"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [
        Index(value = ["envelope_id", "timestamp"], name = "index_env_tx_envelope_time"),
        Index(value = ["journal_entry_id"], name = "index_env_tx_journal"),
        Index(value = ["transfer_to_envelope_id"], name = "index_env_tx_transfer_to"),
        Index(
            value = ["source_rule_id", "journal_entry_id"],
            name = "index_env_tx_source_rule_journal"
        )
    ]
)
data class EnvelopeTransactionEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "id")
    val id: Long = 0,

    @ColumnInfo(name = "envelope_id")
    val envelopeId: Long,

    @ColumnInfo(name = "journal_entry_id")
    val journalEntryId: Long? = null,

    @ColumnInfo(name = "amount")
    val amount: Double,

    @ColumnInfo(name = "transfer_to_envelope_id")
    val transferToEnvelopeId: Long? = null,

    @ColumnInfo(name = "source_rule_id")
    val sourceRuleId: Long? = null,

    @ColumnInfo(name = "timestamp")
    val timestamp: Long,

    @ColumnInfo(name = "notes", defaultValue = "")
    val notes: String = "",

    @ColumnInfo(name = "movement_source", defaultValue = "SYSTEM")
    val movementSource: String = SOURCE_MANUAL
) {
    companion object {
        const val SOURCE_MANUAL = "MANUAL"
        const val SOURCE_BACKFILL = "BACKFILL"
        const val SOURCE_INCOME_RULE = "INCOME_RULE"
        const val SOURCE_EXPENSE_LINK = "EXPENSE_LINK"
        const val SOURCE_TRANSFER = "TRANSFER"
        const val SOURCE_SYSTEM = "SYSTEM"
    }
}
