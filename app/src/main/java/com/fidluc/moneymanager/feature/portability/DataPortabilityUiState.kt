package com.fidluc.moneymanager.feature.portability

import androidx.compose.runtime.Immutable
import com.fidluc.moneymanager.core.cloud.model.DriveBackupMetadata
import com.fidluc.moneymanager.core.data.portability.BackupProgressUiState
import com.fidluc.moneymanager.core.data.portability.LocalBackupItem
import com.fidluc.moneymanager.core.data.portability.UserFolderBackupItem
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

/**
 * Sliced UI state for Tab 2: Full Database Backup & Disaster Recovery.
 */
@Immutable
data class PortabilityBackupUiState(
    val activeAccountCount: Int = 0,
    val categoryCount: Int = 0,
    val transactionCount: Int = 0,
    val lastBackupTimestamp: Long? = null,
    val localBackups: ImmutableList<LocalBackupItem> = persistentListOf(),
    val backupProgress: BackupProgressUiState = BackupProgressUiState(),
    val isEncryptionEnabled: Boolean = false,
    val fiscalYearLabel: String = "",
    val isDriveConnected: Boolean = false,
    val driveAccountEmail: String? = null,
    val isDriveBusy: Boolean = false,
    val driveBackups: ImmutableList<DriveBackupMetadata> = persistentListOf(),
    val isAutoDriveBackupEnabled: Boolean = false,
    val lastDriveSyncTimestamp: Long? = null,
    val userWorkspaceDisplayPath: String? = null,
    val isLocalAutoBackupEnabled: Boolean = false,
    val lastLocalAutoBackupTimestamp: Long = 0L,
    val userFolderBackups: ImmutableList<UserFolderBackupItem> = persistentListOf()
)
