package com.fidluc.moneymanager.feature.portability.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.fidluc.moneymanager.core.cloud.model.DriveBackupMetadata
import com.fidluc.moneymanager.core.data.portability.LocalBackupItem
import com.fidluc.moneymanager.feature.portability.PortabilityBackupUiState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Tab Content for Database Snapshots, AES-256 Backups, SAF Export, and Local Backup History.
 * Anti-God Object: composes dedicated single-responsibility cards.
 */
@Composable
fun BackupRestoreTabContent(
    modifier: Modifier = Modifier,
    uiState: PortabilityBackupUiState,
    onQuickBackupClick: () -> Unit,
    onExportDbClick: () -> Unit,
    onExportFyDbClick: () -> Unit,
    onRestoreDbClick: () -> Unit,
    onRestoreLocalClick: (LocalBackupItem) -> Unit,
    onShareLocalClick: (LocalBackupItem) -> Unit,
    onDeleteLocalClick: (LocalBackupItem) -> Unit,
    onRefreshBackupsClick: () -> Unit,
    onEncryptionToggle: (Boolean) -> Unit,
    onConnectGoogleDriveClick: () -> Unit = {},
    onDisconnectGoogleDriveClick: () -> Unit = {},
    onBackupToGoogleDriveClick: () -> Unit = {},
    onRestoreGoogleDriveClick: (DriveBackupMetadata) -> Unit = {},
    onDeleteGoogleDriveClick: (DriveBackupMetadata) -> Unit = {},
    onRefreshGoogleDriveClick: () -> Unit = {},
    onAutoDriveBackupToggle: (Boolean) -> Unit = {}
) {
    val lastBackupFormatted = remember(uiState.lastBackupTimestamp) {
        uiState.lastBackupTimestamp?.let { ts ->
            val diffMs = System.currentTimeMillis() - ts
            val diffHours = diffMs / (1000 * 60 * 60)
            when {
                diffHours < 1 -> "Just now"
                diffHours < 24 -> "${diffHours}h ago"
                diffHours < 48 -> "Yesterday"
                else -> SimpleDateFormat("dd MMM", Locale.getDefault()).format(Date(ts))
            }
        } ?: "None yet"
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        VaultOverviewCard(
            activeAccountCount = uiState.activeAccountCount,
            categoryCount = uiState.categoryCount,
            transactionCount = uiState.transactionCount,
            lastBackupFormatted = lastBackupFormatted,
            hasLastBackup = uiState.lastBackupTimestamp != null
        )

        QuickBackupCard(
            isEncryptionEnabled = uiState.isEncryptionEnabled,
            onEncryptionToggle = onEncryptionToggle,
            onQuickBackupClick = onQuickBackupClick
        )

        GoogleDriveBackupCard(
            isConnected = uiState.isDriveConnected,
            accountEmail = uiState.driveAccountEmail,
            isBusy = uiState.isDriveBusy,
            cloudBackups = uiState.driveBackups,
            isAutoBackupEnabled = uiState.isAutoDriveBackupEnabled,
            onAutoBackupToggle = onAutoDriveBackupToggle,
            onConnectClick = onConnectGoogleDriveClick,
            onDisconnectClick = onDisconnectGoogleDriveClick,
            onBackupClick = onBackupToGoogleDriveClick,
            onRestoreClick = onRestoreGoogleDriveClick,
            onDeleteClick = onDeleteGoogleDriveClick,
            onRefreshClick = onRefreshGoogleDriveClick
        )

        LocalBackupsListCard(
            localBackups = uiState.localBackups,
            onRefreshBackupsClick = onRefreshBackupsClick,
            onRestoreLocalClick = onRestoreLocalClick,
            onShareLocalClick = onShareLocalClick,
            onDeleteLocalClick = onDeleteLocalClick
        )

        ExternalFileBackupCard(
            fiscalYearLabel = uiState.fiscalYearLabel,
            onExportDbClick = onExportDbClick,
            onRestoreDbClick = onRestoreDbClick,
            onExportFyDbClick = onExportFyDbClick
        )
    }
}
