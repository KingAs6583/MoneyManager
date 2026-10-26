package com.fidluc.moneymanager.data.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.fidluc.moneymanager.data.database.model.ImportStatus

/**
 * Tracks batch CSV/Excel statement file imports to support atomic one-tap rollback.
 */
@Entity(
    tableName = "import_batches",
    indices = [
        Index(value = ["imported_at"], name = "index_import_batch_time")
    ]
)
data class ImportBatchEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "id")
    val id: Long = 0,

    @ColumnInfo(name = "file_name")
    val fileName: String,

    @ColumnInfo(name = "source_name")
    val sourceName: String,

    @ColumnInfo(name = "imported_at")
    val importedAt: Long = System.currentTimeMillis(),

    @ColumnInfo(name = "row_count")
    val rowCount: Int,

    @ColumnInfo(name = "status", defaultValue = "SUCCESS")
    val status: ImportStatus = ImportStatus.SUCCESS,

    @ColumnInfo(name = "raw_config_json", defaultValue = "")
    val rawConfigJson: String = ""
)
