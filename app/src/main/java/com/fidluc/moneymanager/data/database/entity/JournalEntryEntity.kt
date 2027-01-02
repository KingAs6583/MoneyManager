package com.fidluc.moneymanager.data.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.fidluc.moneymanager.data.database.model.SourceType

/**
 * Transaction header representing a single real-world financial event.
 */
@Entity(
    tableName = "journal_entries",
    foreignKeys = [
        ForeignKey(
            entity = ImportBatchEntity::class,
            parentColumns = ["id"],
            childColumns = ["import_batch_id"],
            onDelete = ForeignKey.SET_NULL
        ),
        ForeignKey(
            entity = AssetHoldingEntity::class,
            parentColumns = ["id"],
            childColumns = ["linked_asset_id"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [
        Index(value = ["timestamp"], name = "index_journal_timestamp"),
        Index(
            value = ["is_voided", "reversal_of_id", "timestamp", "id"],
            name = "index_journal_active_timestamp"
        ),
        Index(value = ["import_batch_id"], name = "index_journal_batch"),
        Index(value = ["reversal_of_id"], name = "index_journal_reversal"),
        Index(value = ["linked_asset_id"], name = "index_journal_linked_asset"),
        Index(value = ["linked_parent_journal_id"], name = "index_journal_linked_parent")
    ]
)
data class JournalEntryEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "id")
    val id: Long = 0,

    @ColumnInfo(name = "timestamp")
    val timestamp: Long,

    @ColumnInfo(name = "description")
    val description: String,

    @ColumnInfo(name = "reference_no", defaultValue = "")
    val referenceNo: String = "",

    @ColumnInfo(name = "source_type", defaultValue = "MANUAL")
    val sourceType: SourceType = SourceType.MANUAL,

    @ColumnInfo(name = "payment_rail", defaultValue = "NULL")
    val paymentRail: String? = null,

    @ColumnInfo(name = "bank_narration", defaultValue = "NULL")
    val bankNarration: String? = null,

    @ColumnInfo(name = "is_voided", defaultValue = "0")
    val isVoided: Boolean = false,

    @ColumnInfo(name = "reversal_of_id")
    val reversalOfId: Long? = null,

    @ColumnInfo(name = "import_batch_id")
    val importBatchId: Long? = null,

    @ColumnInfo(name = "linked_asset_id")
    val linkedAssetId: Long? = null,

    @ColumnInfo(name = "linked_parent_journal_id", defaultValue = "NULL")
    val linkedParentJournalId: Long? = null,

    @ColumnInfo(name = "tax_amount", defaultValue = "0.0")
    val taxAmount: Double = 0.0,

    @ColumnInfo(name = "frictional_cost", defaultValue = "0.0")
    val frictionalCost: Double = 0.0,

    @ColumnInfo(name = "split_gross_tax_amount", defaultValue = "NULL")
    val splitGrossTaxAmount: Double? = null,

    @ColumnInfo(name = "split_gross_friction_amount", defaultValue = "NULL")
    val splitGrossFrictionAmount: Double? = null,

    @ColumnInfo(name = "created_at")
    val createdAt: Long = System.currentTimeMillis(),

    @ColumnInfo(name = "updated_at")
    val updatedAt: Long = System.currentTimeMillis()
)

