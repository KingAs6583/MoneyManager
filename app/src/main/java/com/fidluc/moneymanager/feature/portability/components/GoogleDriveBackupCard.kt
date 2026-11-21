package com.fidluc.moneymanager.feature.portability.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.core.cloud.GoogleDriveConfig
import com.fidluc.moneymanager.core.cloud.model.DriveBackupMetadata
import com.fidluc.moneymanager.core.ui.icons.Backup
import com.fidluc.moneymanager.core.ui.icons.FileUpload
import com.fidluc.moneymanager.core.ui.icons.Restore
import com.fidluc.moneymanager.ui.theme.financialColors

/**
 * Enterprise Google Drive Cloud Backup & Restore Card.
 * Anti-God Object: strictly manages cloud authentication state and snapshot synchronization.
 */
@Composable
fun GoogleDriveBackupCard(
    isConnected: Boolean,
    accountEmail: String?,
    isBusy: Boolean,
    cloudBackups: List<DriveBackupMetadata>,
    onConnectClick: () -> Unit,
    onDisconnectClick: () -> Unit,
    onBackupClick: () -> Unit,
    onRestoreClick: (DriveBackupMetadata) -> Unit,
    onDeleteClick: (DriveBackupMetadata) -> Unit,
    onRefreshClick: () -> Unit,
    modifier: Modifier = Modifier,
    isAutoBackupEnabled: Boolean = false,
    onAutoBackupToggle: (Boolean) -> Unit = {}
) {
    val finColors = MaterialTheme.financialColors
    val isConfigured = GoogleDriveConfig.isConfigured

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            DriveHeader(isConnected = isConnected, isConfigured = isConfigured)

            if (!isConfigured) {
                GcpConfigNotice()
            } else {
                Text(
                    text = "Store encrypted database backups in a private 'MoneyManager Backups' folder on your personal Google Drive for multi-device disaster recovery.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (isBusy) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            if (!isConnected) {
                Button(
                    onClick = onConnectClick,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(
                        Icons.Filled.Backup,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Connect Google Drive", fontWeight = FontWeight.Bold)
                }
            } else {
                DriveAccountRow(accountEmail = accountEmail, onDisconnectClick = onDisconnectClick)
                AutoBackupToggleRow(
                    isAutoBackupEnabled = isAutoBackupEnabled,
                    isBusy = isBusy,
                    onAutoBackupToggle = onAutoBackupToggle
                )

                Button(
                    onClick = onBackupClick,
                    enabled = !isBusy,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(
                        Icons.Filled.FileUpload,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Backup Now to Google Drive", fontWeight = FontWeight.Bold)
                }

                DriveBackupsListSection(
                    cloudBackups = cloudBackups,
                    isBusy = isBusy,
                    onRefreshClick = onRefreshClick,
                    onRestoreClick = onRestoreClick,
                    onDeleteClick = onDeleteClick
                )
            }
        }
    }
}

@Composable
private fun DriveHeader(isConnected: Boolean, isConfigured: Boolean) {
    val finColors = MaterialTheme.financialColors
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = if (isConnected) Icons.Default.CheckCircle else Icons.Filled.Backup,
                contentDescription = null,
                tint = if (isConnected) finColors.income else finColors.walletBlue,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                "Google Drive Cloud Backup",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        }
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = if (isConnected) finColors.income.copy(alpha = 0.15f)
            else if (!isConfigured) finColors.gold.copy(alpha = 0.15f)
            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
        ) {
            Text(
                text = if (isConnected) "Connected" else if (!isConfigured) "Setup Mode" else "Disconnected",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = if (isConnected) finColors.income else if (!isConfigured) finColors.gold else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }
    }
}

@Composable
private fun GcpConfigNotice() {
    val finColors = MaterialTheme.financialColors
    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = finColors.gold.copy(alpha = 0.12f)),
        border = BorderStroke(1.dp, finColors.gold.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                Icons.Default.Info,
                contentDescription = null,
                tint = finColors.gold,
                modifier = Modifier.size(18.dp)
            )
            Column {
                Text(
                    "GCP Credentials Pending",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = finColors.gold
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "To activate live uploads, create your OAuth 2.0 Client ID in Google Cloud Console and register it in GoogleDriveConfig.kt. Running in local preview mode.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    lineHeight = 16.sp
                )
            }
        }
    }
}

@Composable
private fun DriveAccountRow(accountEmail: String?, onDisconnectClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                "Connected Account",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = accountEmail ?: "Google Account",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        OutlinedButton(onClick = onDisconnectClick, shape = RoundedCornerShape(8.dp)) {
            Text("Disconnect", fontSize = 12.sp)
        }
    }
}

@Composable
private fun AutoBackupToggleRow(
    isAutoBackupEnabled: Boolean,
    isBusy: Boolean,
    onAutoBackupToggle: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                "Daily Auto-Backup",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = "Syncs a fresh snapshot to Drive every 24h when charging and connected",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                lineHeight = 15.sp
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        Switch(
            checked = isAutoBackupEnabled,
            onCheckedChange = onAutoBackupToggle,
            enabled = !isBusy
        )
    }
}

@Composable
private fun DriveBackupsListSection(
    cloudBackups: List<DriveBackupMetadata>,
    isBusy: Boolean,
    onRefreshClick: () -> Unit,
    onRestoreClick: (DriveBackupMetadata) -> Unit,
    onDeleteClick: (DriveBackupMetadata) -> Unit
) {
    val finColors = MaterialTheme.financialColors
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            "Cloud Backups (${cloudBackups.size})",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold
        )
        IconButton(onClick = onRefreshClick, enabled = !isBusy, modifier = Modifier.size(28.dp)) {
            Icon(
                Icons.Default.Refresh,
                contentDescription = "Refresh cloud backups",
                modifier = Modifier.size(18.dp)
            )
        }
    }

    if (cloudBackups.isEmpty()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f))
                .padding(14.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "No backups found on Google Drive. Tap 'Backup Now' above to upload one.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            cloudBackups.forEach { item ->
                DriveBackupItemRow(
                    item = item,
                    isBusy = isBusy,
                    onRestoreClick = onRestoreClick,
                    onDeleteClick = onDeleteClick
                )
            }
        }
    }
}

@Composable
private fun DriveBackupItemRow(
    item: DriveBackupMetadata,
    isBusy: Boolean,
    onRestoreClick: (DriveBackupMetadata) -> Unit,
    onDeleteClick: (DriveBackupMetadata) -> Unit
) {
    val finColors = MaterialTheme.financialColors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = if (item.isEncrypted) Icons.Default.Lock else Icons.Filled.Backup,
            contentDescription = null,
            tint = if (item.isEncrypted) finColors.income else finColors.walletBlue,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.name,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "${item.formattedDate()} • ${item.formattedSize()}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 11.sp
            )
        }
        IconButton(onClick = { onRestoreClick(item) }, enabled = !isBusy) {
            Icon(
                Icons.Filled.Restore,
                contentDescription = "Restore from Drive",
                tint = finColors.walletBlue,
                modifier = Modifier.size(20.dp)
            )
        }
        IconButton(onClick = { onDeleteClick(item) }, enabled = !isBusy) {
            Icon(
                Icons.Default.Delete,
                contentDescription = "Delete from Drive",
                tint = finColors.rose,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}
