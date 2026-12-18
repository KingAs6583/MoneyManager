package com.fidluc.moneymanager.data.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.fidluc.moneymanager.data.database.entity.ExportMetadataEntity

/**
 * DAO for managing the singleton [ExportMetadataEntity] row embedded in every database snapshot.
 */
@Dao
interface ExportMetadataDao {

    @Query("SELECT * FROM export_metadata WHERE id = 1 LIMIT 1")
    suspend fun getMetadata(): ExportMetadataEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMetadata(metadata: ExportMetadataEntity)

    @Transaction
    suspend fun bumpExportVersion(
        deviceId: String,
        exportedAt: Long,
        appVersionCode: Int
    ): ExportMetadataEntity {
        val current = getMetadata()
        val resolvedDeviceId = current?.deviceId?.takeIf { it.isNotBlank() } ?: deviceId
        val nextVersion = (current?.exportVersion ?: 0L) + 1L
        val updated = ExportMetadataEntity(
            id = 1,
            deviceId = resolvedDeviceId,
            exportVersion = nextVersion,
            exportedAt = exportedAt,
            appVersionCode = appVersionCode
        )
        upsertMetadata(updated)
        return updated
    }
}
