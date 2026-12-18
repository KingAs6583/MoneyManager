package com.fidluc.moneymanager.core.cloud.model

import androidx.compose.runtime.Immutable
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Immutable metadata representing a MoneyManager backup archive stored in Google Drive.
 */
@Immutable
data class DriveBackupMetadata(
    val id: String,
    val name: String,
    val sizeBytes: Long,
    val modifiedTimeEpoch: Long,
    val isEncrypted: Boolean,
    val description: String? = null
) {
    /**
     * Formats bytes into a human-readable string (KB / MB).
     */
    fun formattedSize(): String {
        return when {
            sizeBytes < 1024 -> "$sizeBytes B"
            sizeBytes < 1024 * 1024 -> String.format(
                Locale.getDefault(),
                "%.1f KB",
                sizeBytes / 1024.0
            )

            else -> String.format(Locale.getDefault(), "%.2f MB", sizeBytes / (1024.0 * 1024.0))
        }
    }

    /**
     * Formats epoch timestamp into a user-friendly date string.
     */
    fun formattedDate(): String {
        return SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault()).format(
            Date(
                modifiedTimeEpoch
            )
        )
    }
}
