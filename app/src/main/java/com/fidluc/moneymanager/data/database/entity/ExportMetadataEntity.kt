package com.fidluc.moneymanager.data.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Self-describing snapshot metadata embedded inside the SQLite database file.
 * Tracks monotonic export_version and device_id across local, SAF, and Google Drive backups.
 */
@Entity(tableName = "export_metadata")
data class ExportMetadataEntity(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: Int = 1,

    @ColumnInfo(name = "device_id")
    val deviceId: String,

    @ColumnInfo(name = "export_version", defaultValue = "0")
    val exportVersion: Long = 0L,

    @ColumnInfo(name = "exported_at", defaultValue = "0")
    val exportedAt: Long = 0L,

    @ColumnInfo(name = "app_version_code", defaultValue = "0")
    val appVersionCode: Int = 0
)
