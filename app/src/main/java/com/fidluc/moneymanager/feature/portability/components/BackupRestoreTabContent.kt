package com.fidluc.moneymanager.feature.portability.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
    lastSyncedTimestamp: Long? = null,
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

    var advancedExpanded by remember { mutableStateOf(false) }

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

        SectionLabel("Cloud Backup")

        GoogleDriveBackupCard(
            isConnected = uiState.isDriveConnected,
            accountEmail = uiState.driveAccountEmail,
            isBusy = uiState.isDriveBusy,
            cloudBackups = uiState.driveBackups,
            isAutoBackupEnabled = uiState.isAutoDriveBackupEnabled,
            lastSyncedTimestamp = lastSyncedTimestamp,
            onAutoBackupToggle = onAutoDriveBackupToggle,
            onConnectClick = onConnectGoogleDriveClick,
            onDisconnectClick = onDisconnectGoogleDriveClick,
            onBackupClick = onBackupToGoogleDriveClick,
            onRestoreClick = onRestoreGoogleDriveClick,
            onDeleteClick = onDeleteGoogleDriveClick,
            onRefreshClick = onRefreshGoogleDriveClick
        )

        SectionLabel("Local Snapshots")

        QuickBackupCard(
            isEncryptionEnabled = uiState.isEncryptionEnabled,
            onEncryptionToggle = onEncryptionToggle,
            onQuickBackupClick = onQuickBackupClick
        )

        LocalBackupsListCard(
            localBackups = uiState.localBackups,
            onRefreshBackupsClick = onRefreshBackupsClick,
            onRestoreLocalClick = onRestoreLocalClick,
            onShareLocalClick = onShareLocalClick,
            onDeleteLocalClick = onDeleteLocalClick
        )

        AdvancedSectionHeader(
            expanded = advancedExpanded,
            onClick = { advancedExpanded = !advancedExpanded }
        )

        AnimatedVisibility(visible = advancedExpanded) {
            ExternalFileBackupCard(
                fiscalYearLabel = uiState.fiscalYearLabel,
                onExportDbClick = onExportDbClick,
                onRestoreDbClick = onRestoreDbClick,
                onExportFyDbClick = onExportFyDbClick
            )
        }
    }
}

@Composable
private fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        fontWeight = FontWeight.Bold,
        letterSpacing = 0.8.sp,
        modifier = modifier.padding(horizontal = 4.dp, vertical = 2.dp)
    )
}

@Composable
private fun AdvancedSectionHeader(
    expanded: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            "Advanced",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = FontWeight.SemiBold
        )
        Icon(
            imageVector = if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
            contentDescription = if (expanded) "Collapse" else "Expand",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp)
        )
    }
}
