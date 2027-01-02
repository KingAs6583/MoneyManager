package com.fidluc.moneymanager.feature.portability.components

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
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.core.cloud.model.DriveBackupMetadata
import com.fidluc.moneymanager.core.ui.components.MoneyManagerAlertDialog
import com.fidluc.moneymanager.core.ui.icons.Backup
import com.fidluc.moneymanager.core.ui.icons.FileUpload
import com.fidluc.moneymanager.core.ui.icons.Restore
import com.fidluc.moneymanager.core.ui.privacy.LocalDateFormat
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.core.utils.DateUtils
import com.fidluc.moneymanager.ui.theme.financialColors

/** Enterprise Google Drive Cloud Backup & Restore Card. */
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
    onAutoBackupToggle: (Boolean) -> Unit = {},
    lastSyncedTimestamp: Long? = null
) {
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
            DriveHeader(isConnected = isConnected)
            if (!isConnected) {
                Text(
                    "Automatically back up your encrypted database to Google Drive for secure cloud recovery.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (isBusy) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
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
                    Spacer(Modifier.width(8.dp))
                    Text("Connect Google Drive", fontWeight = FontWeight.Bold)
                }
            } else {
                DriveAccountRow(accountEmail = accountEmail, onDisconnectClick = onDisconnectClick)
                val dateFormatPattern = LocalDateFormat.current
                val lastSyncedLabel = remember(lastSyncedTimestamp, dateFormatPattern) {
                    if (lastSyncedTimestamp == null) "Never synced"
                    else {
                        val sameDay = (System.currentTimeMillis() - lastSyncedTimestamp) < 86400000L
                        if (sameDay) "Last synced today at ${
                            DateUtils.formatDate(
                                lastSyncedTimestamp,
                                "HH:mm"
                            )
                        }"
                        else "Last synced ${
                            DateUtils.formatDateWithTime(
                                lastSyncedTimestamp,
                                dateFormatPattern,
                                "HH:mm"
                            )
                        }"
                    }
                }
                Text(
                    lastSyncedLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 2.dp)
                )
                if (isBusy) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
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
                    Spacer(Modifier.width(8.dp))
                    Text("Backup Now to Drive", fontWeight = FontWeight.Bold)
                }
                CollapsibleDriveBackupList(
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
private fun DriveHeader(isConnected: Boolean) {
    val finColors = MaterialTheme.financialColors
    val formatter = LocalFinancialPrivacyFormatter.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .padding(end = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = if (isConnected) Icons.Default.CheckCircle else Icons.Filled.Backup,
                contentDescription = null,
                tint = if (isConnected) finColors.income else finColors.walletBlue,
                modifier = Modifier.size(22.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                "Google Drive Cloud Backup",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = if (isConnected) finColors.income.copy(alpha = 0.15f) else MaterialTheme.colorScheme.surfaceVariant.copy(
                alpha = 0.6f
            )
        ) {
            Text(
                text = if (isConnected) "Connected" else "Disconnected",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = if (isConnected) finColors.income else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
            )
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
        OutlinedButton(
            onClick = onDisconnectClick,
            shape = RoundedCornerShape(8.dp)
        ) { Text("Disconnect", fontSize = 12.sp) }
    }
}

@Composable
private fun AutoBackupToggleRow(
    isAutoBackupEnabled: Boolean,
    isBusy: Boolean,
    onAutoBackupToggle: (Boolean) -> Unit
) {
    var showUnencryptedWarningDialog by remember { mutableStateOf(false) }

    if (showUnencryptedWarningDialog) {
        MoneyManagerAlertDialog(
            onDismissRequest = { showUnencryptedWarningDialog = false },
            title = { Text("Enable Unencrypted Auto-Backup?") },
            text = {
                Text(
                    "Scheduled daily Google Drive backups run in the background without prompting for a password, so they upload unencrypted .db snapshots. " +
                            "For password-protected AES-256 backups, use manual \"Backup to Drive\"."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showUnencryptedWarningDialog = false
                        onAutoBackupToggle(true)
                    }
                ) {
                    Text("Enable Anyway")
                }
            },
            dismissButton = {
                TextButton(onClick = { showUnencryptedWarningDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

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
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    "Daily Auto-Backup",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Surface(
                    shape = RoundedCornerShape(4.dp),
                    color = MaterialTheme.colorScheme.tertiaryContainer
                ) {
                    Text(
                        "Unencrypted",
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                        fontSize = 11.sp
                    )
                }
            }
            Spacer(Modifier.height(2.dp))
            Text(
                "Syncs an unencrypted snapshot to Drive every 24h when charging and connected",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                lineHeight = 15.sp
            )
        }
        Spacer(Modifier.width(10.dp))
        Switch(
            checked = isAutoBackupEnabled,
            onCheckedChange = { checked ->
                if (checked && !isAutoBackupEnabled) {
                    showUnencryptedWarningDialog = true
                } else {
                    onAutoBackupToggle(checked)
                }
            },
            enabled = !isBusy
        )
    }
}

@Composable
private fun CollapsibleDriveBackupList(
    cloudBackups: List<DriveBackupMetadata>,
    isBusy: Boolean,
    onRefreshClick: () -> Unit,
    onRestoreClick: (DriveBackupMetadata) -> Unit,
    onDeleteClick: (DriveBackupMetadata) -> Unit
) {
    var showAll by remember { mutableStateOf(false) }
    val visible = if (showAll || cloudBackups.size <= 3) cloudBackups else cloudBackups.take(3)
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
                "No backups found on Google Drive. Tap 'Backup Now' above to upload one.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            visible.forEach { item ->
                DriveBackupItemRow(
                    item = item,
                    isBusy = isBusy,
                    onRestoreClick = onRestoreClick,
                    onDeleteClick = onDeleteClick
                )
            }
            if (cloudBackups.size > 3) {
                TextButton(
                    onClick = { showAll = !showAll },
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                ) {
                    Text(if (showAll) "Show less" else "Show ${cloudBackups.size - 3} more")
                }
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
    val formatter = LocalFinancialPrivacyFormatter.current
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
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.name,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = formatter.titleMaxLines,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "${item.formattedDate()} • ${item.formattedSize()}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 11.sp,
                maxLines = formatter.subtitleMaxLines,
                overflow = TextOverflow.Ellipsis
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
